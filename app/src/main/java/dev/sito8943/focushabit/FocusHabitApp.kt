package dev.sito8943.focushabit

import android.app.Application
import dev.sito8943.focushabit.core.auth.SessionState
import dev.sito8943.focushabit.core.di.AppContainer
import dev.sito8943.focushabit.core.icons.FaIcons

class FocusHabitApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        FaIcons.init(this)
        container = AppContainer(this)
        // Encrypted session read before the first frame: the first screen is known.
        container.sessionRepository.restore()
        adoptLegacyInstall()
        // Sync lives with the process, not a screen: rotating or changing the
        // language must not cut it halfway.
        container.syncCoordinator.start()
    }

    /**
     * Installs from before accounts (0.2.x and older) already have habits on
     * the phone: they go on as guests instead of landing on the sign-in
     * screen. They can sign in from Settings and their data uploads then.
     * The retired recovery-code preference exists in every install that ever
     * started; it is removed here, so this runs once.
     */
    private fun adoptLegacyInstall() {
        val legacy = getSharedPreferences(LEGACY_PREFS, MODE_PRIVATE)
        if (!legacy.contains(LEGACY_CODE_KEY)) return
        val session = container.sessionRepository
        if (session.state.value !is SessionState.Authenticated && !session.loginAnswered()) {
            session.continueAsGuest()
        }
        legacy.edit().remove(LEGACY_CODE_KEY).apply()
    }

    private companion object {
        const val LEGACY_PREFS = "focus_habit"
        const val LEGACY_CODE_KEY = "habit-sync-code"
    }
}
