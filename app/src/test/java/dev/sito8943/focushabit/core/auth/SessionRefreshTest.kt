package dev.sito8943.focushabit.core.auth

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.sito8943.focushabit.core.network.NetworkException
import dev.sito8943.focushabit.core.network.RefreshOutcome
import dev.sito8943.focushabit.core.network.RestClient
import dev.sito8943.focushabit.feature.auth.data.AuthApi
import java.net.InetSocketAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Que le pasa a la sesion cuando el refresco falla.
 *
 * Nace de esto: en la web, "recordarme" se cae sola de vez en cuando porque el
 * navegador pierde la conexion y el cliente lo interpreta como sesion caducada.
 * Aqui pasaba lo mismo: `performRefresh` envolvia la llamada en
 * `runCatching { }.getOrDefault(false)`, asi que un `NetworkException` por estar
 * sin cobertura llegaba a `RestClient` con la misma cara que un token rechazado,
 * y `RestClient` borraba la sesion.
 *
 * La diferencia importa porque las dos salidas son opuestas: un token muerto no
 * se recupera, y un tunel se acaba.
 *
 * Se prueba la cadena entera --repositorio, `AuthApi`, `RestClient`, socket--
 * porque el fallo vivia justo en las costuras entre esas piezas: un doble de
 * `AuthApi` habria dejado pasar exactamente este bug.
 */
class SessionRefreshTest {

    private lateinit var server: HttpServer
    private lateinit var session: SessionRepository
    private lateinit var store: FakeSessionStore

    /** Que hace `/auth/refresh` en cada prueba. */
    private var onRefresh: (HttpExchange) -> Unit = { it.reply(200, TOKENS_OK) }

    /** Cuantas veces se llamo, para comprobar el single-flight y el reintento. */
    private var refreshCalls = 0
    private var protectedCalls = 0

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/auth/refresh") { exchange ->
            refreshCalls++
            exchange.requestBody.readBytes()
            onRefresh(exchange)
        }
        server.createContext("/protegido") { exchange ->
            protectedCalls++
            // 401 la primera vez, 200 despues: es el caso real de un token de
            // acceso caducado que el refresco arregla.
            if (protectedCalls == 1) exchange.reply(401, "") else exchange.reply(200, "{}")
        }
        server.start()

        store = FakeSessionStore(SIGNED_IN)
        val client = RestClient(
            baseUrl = "http://127.0.0.1:${server.address.port}",
            json = Json { ignoreUnknownKeys = true },
            tokens = { session },
        )
        session = SessionRepository(
            store = store,
            api = { AuthApi(client) },
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
        session.restore()
        this.client = client
    }

    private lateinit var client: RestClient

    @After
    fun tearDown() = server.stop(0)

    // --- El bug ---------------------------------------------------------

    /**
     * Sin red la sesion se queda donde esta. Es el caso que echaba a la usuaria
     * de su cuenta por meterse en un ascensor.
     */
    @Test
    fun `un fallo de red no cierra la sesion`() = runBlocking {
        onRefresh = { it.close() } // conexion cortada sin respuesta

        assertEquals(RefreshOutcome.UNREACHABLE, session.refresh())

        assertTrue(session.state.value is SessionState.Authenticated)
        assertEquals("La sesion no se toca", 0, store.clears)
    }

    /**
     * Y el 401 que dispara el refresco tampoco: sale un error de red, que es lo
     * que de verdad ocurrio, y el token sigue guardado para el siguiente intento.
     */
    @Test
    fun `un 401 con el servidor caido sale como error de red, no como logout`() = runBlocking {
        onRefresh = { it.close() }

        assertThrows(NetworkException::class.java) {
            runBlocking { client.get<Map<String, String>>("/protegido", auth = true) }
        }

        assertTrue(session.state.value is SessionState.Authenticated)
        assertEquals(0, store.clears)
    }

    /** Un 500 tampoco dice nada del token: el backend esta roto, no la sesion. */
    @Test
    fun `un 500 en el refresco conserva la sesion`() = runBlocking {
        onRefresh = { it.reply(503, "gateway") }

        assertEquals(RefreshOutcome.UNREACHABLE, session.refresh())

        assertTrue(session.state.value is SessionState.Authenticated)
        assertEquals(0, store.clears)
    }

    // --- Lo que si tiene que cerrar la sesion ---------------------------

    /**
     * Un NO explicito del servidor: el token esta muerto y no vuelve.
     *
     * `refresh` solo informa; quien tira la sesion es `RestClient` llamando a
     * `onSessionExpired`. La decision vive en un unico sitio a proposito, y por
     * eso aqui la sesion sigue en pie: lo que se comprueba es el veredicto.
     */
    @Test
    fun `un refresh token rechazado da REJECTED`() = runBlocking {
        onRefresh = { it.reply(401, "invalid_token") }

        assertEquals(RefreshOutcome.REJECTED, session.refresh())
    }

    @Test
    fun `un 401 con refresh rechazado devuelve al login`() = runBlocking {
        onRefresh = { it.reply(401, "invalid_token") }

        assertThrows(Exception::class.java) {
            runBlocking { client.get<Map<String, String>>("/protegido", auth = true) }
        }

        assertEquals(SessionState.Guest, session.state.value)
        assertEquals(1, store.clears)
    }

    /** Sin refresh token no hay nada que esperar: tener red no lo va a traer. */
    @Test
    fun `sin refresh token se rechaza sin llamar al servidor`() = runBlocking {
        store = FakeSessionStore(SIGNED_IN.copy(refreshToken = null))
        session = SessionRepository(
            store = store,
            api = { AuthApi(client) },
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
        session.restore()

        assertEquals(RefreshOutcome.REJECTED, session.refresh())
        assertEquals(0, refreshCalls)
    }

    // --- El camino feliz ------------------------------------------------

    @Test
    fun `un refresco correcto guarda el token nuevo y reintenta la peticion`() = runBlocking {
        client.get<Map<String, String>>("/protegido", auth = true)

        assertEquals("401, refresco, reintento", 2, protectedCalls)
        assertEquals(1, refreshCalls)
        val saved = (session.state.value as SessionState.Authenticated).session
        assertEquals("acceso-nuevo", saved.accessToken)
        assertEquals("refresco-nuevo", saved.refreshToken)
        assertEquals(saved, store.saved)
    }

    /**
     * El backend rota el refresh token, asi que dos refrescos en paralelo se
     * invalidarian entre si y provocarian un cierre de sesion falso: la rafaga
     * tiene que compartir un solo refresco.
     */
    @Test
    fun `varias peticiones a la vez comparten un solo refresco`() = runBlocking {
        // El servidor tarda, asi que las tres llamadas se solapan de verdad: sin
        // single-flight aqui saldrian tres peticiones.
        onRefresh = { exchange ->
            Thread.sleep(SLOW_SERVER_MILLIS)
            exchange.reply(200, TOKENS_OK)
        }

        val results = listOf(
            async(Dispatchers.IO) { session.refresh() },
            async(Dispatchers.IO) { session.refresh() },
            async(Dispatchers.IO) { session.refresh() },
        ).awaitAll()

        assertTrue(results.all { it == RefreshOutcome.REFRESHED })
        assertEquals("Un solo canje del refresh token", 1, refreshCalls)
    }

    private fun HttpExchange.reply(status: Int, body: String) {
        val bytes = body.toByteArray()
        sendResponseHeaders(status, if (bytes.isEmpty()) -1L else bytes.size.toLong())
        if (bytes.isNotEmpty()) responseBody.use { it.write(bytes) }
        close()
    }

    private class FakeSessionStore(private var current: AuthSession?) : SessionStore {
        var saved: AuthSession? = null
        var clears = 0
        private var answered = false

        override fun load(): SessionLoadResult =
            current?.let { SessionLoadResult.Loaded(it) } ?: SessionLoadResult.Missing

        override fun save(session: AuthSession) {
            saved = session
            current = session
        }

        override fun clear() {
            clears++
            current = null
        }

        override fun loginAnswered(): Boolean = answered

        override fun markLoginAnswered() {
            answered = true
        }
    }

    private companion object {
        val SIGNED_IN = AuthSession(
            userId = 1000L,
            username = "claudia",
            email = "claudia@example.com",
            accessToken = "acceso-viejo",
            refreshToken = "refresco-viejo",
        )
        const val SLOW_SERVER_MILLIS = 300L
        const val TOKENS_OK =
            """{"id":1000,"token":"acceso-nuevo","refreshToken":"refresco-nuevo"}"""
    }
}
