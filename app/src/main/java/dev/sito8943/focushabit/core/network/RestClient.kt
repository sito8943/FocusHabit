package dev.sito8943.focushabit.core.network

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * Minimal JSON client, ported from SitoNotas (itself from SitoWallet). Two
 * instances: one for sito-auth and one for the habits API, sharing the same
 * session.
 *
 * On a 401 in an authenticated call it refreshes the token silently and
 * retries once. If the refresh cannot reach the server the session is NOT
 * closed: a `NetworkException` comes out and the token stays saved.
 *
 * No Retrofit: a handful of verbs on a handful of endpoints.
 */
class RestClient(
    private val baseUrl: String,
    // @PublishedApi: the inline functions below serialize with it.
    @PublishedApi internal val json: Json,
    /**
     * Deferred on purpose: `SessionRepository` needs this same client to call
     * `/auth/refresh`, so it cannot exist before it.
     */
    private val tokens: () -> AuthTokenSupplier,
) {

    private val client = OkHttpClient.Builder()
        // A hung request (wrong host, firewall) must not leave the UI loading forever.
        .callTimeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    suspend inline fun <reified T> get(path: String, auth: Boolean = false): T =
        request(path, HttpMethod.GET, null, auth)

    suspend inline fun <reified T, reified B> post(
        path: String,
        body: B,
        auth: Boolean = false,
    ): T = request(path, HttpMethod.POST, encode(body), auth)

    suspend inline fun <reified T, reified B> patch(
        path: String,
        body: B,
        auth: Boolean = true,
    ): T = request(path, HttpMethod.PATCH, encode(body), auth)

    /** `DELETE` with a body: the backends delete in batches with `[id, id...]`. */
    suspend inline fun <reified T, reified B> delete(
        path: String,
        body: B,
        auth: Boolean = true,
    ): T = request(path, HttpMethod.DELETE, encode(body), auth)

    /** For `204 No Content` endpoints such as `/auth/sign-out`. */
    suspend inline fun <reified B> postForUnit(
        path: String,
        body: B?,
        auth: Boolean = false,
    ) {
        request<Unit>(path, HttpMethod.POST, body?.let { encode(it) }, auth)
    }

    @PublishedApi
    internal inline fun <reified B> encode(body: B): String = json.encodeToString(body)

    @PublishedApi
    internal suspend inline fun <reified T> request(
        path: String,
        method: HttpMethod,
        body: String?,
        auth: Boolean,
    ): T {
        val raw = execute(path, method, body, auth, allowRefresh = true)
        return when {
            // 204 and endpoints without a body.
            T::class == Unit::class -> Unit as T
            raw.isBlank() -> throw ApiException(status = 200, message = "Empty response for $path")
            else -> json.decodeFromString(raw)
        }
    }

    /** @return the body as text, empty for a 204. */
    @PublishedApi
    internal suspend fun execute(
        path: String,
        method: HttpMethod,
        body: String?,
        auth: Boolean,
        allowRefresh: Boolean,
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Accept", "application/json")

        if (auth) {
            tokens().accessToken()?.let { builder.header("Authorization", "Bearer $it") }
        }

        val requestBody = body?.toRequestBody(JSON_MEDIA_TYPE)
        when (method) {
            HttpMethod.GET -> builder.get()
            HttpMethod.POST -> builder.post(requestBody ?: EMPTY_BODY)
            HttpMethod.PATCH -> builder.patch(requestBody ?: EMPTY_BODY)
            HttpMethod.DELETE -> if (requestBody == null) builder.delete() else builder.delete(requestBody)
        }

        val response = try {
            client.newCall(builder.build()).await()
        } catch (error: IOException) {
            // No URL in the message: it may carry query values.
            throw NetworkException("Request to ${path.substringBefore('?')} failed: ${error.javaClass.simpleName}", error)
        }

        response.use {
            val text = it.body.string()

            if (!it.isSuccessful) {
                // Expired or revoked access token -> one silent refresh and one
                // retry. Only for authenticated calls, never while retrying.
                if (it.code == HTTP_UNAUTHORIZED && auth && allowRefresh) {
                    when (tokens().refresh()) {
                        RefreshOutcome.REFRESHED ->
                            return@withContext execute(path, method, body, auth, allowRefresh = false)

                        // The server rejected the refresh token: no way back.
                        RefreshOutcome.REJECTED -> tokens().onSessionExpired()

                        // Could not ask. The session stays and a network error
                        // comes out, which is what really happened.
                        RefreshOutcome.UNREACHABLE -> throw NetworkException(
                            "Could not renew the session for ${path.substringBefore('?')}: no answer",
                        )
                    }
                }
                throw ApiException(status = it.code, body = text.ifBlank { null })
            }

            if (it.code == HTTP_NO_CONTENT) "" else text
        }
    }

    private companion object {
        const val REQUEST_TIMEOUT_SECONDS = 20L
        const val CONNECT_TIMEOUT_SECONDS = 10L
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_NO_CONTENT = 204
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val EMPTY_BODY = ByteArray(0).toRequestBody(null)
    }
}

@PublishedApi
internal enum class HttpMethod { GET, POST, PATCH, DELETE }

/** OkHttp callback to coroutines, with cancellation. */
private suspend fun Call.await(): Response =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) = continuation.resume(response)

            override fun onFailure(call: Call, e: IOException) {
                if (!continuation.isCancelled) continuation.resumeWithException(e)
            }
        })
    }
