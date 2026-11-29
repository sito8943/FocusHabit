# Focus Habit (Android) - Agent Instructions

Native Android habit tracker, offline-first.

## Stack
- Kotlin 2.3.21, AGP 9.2.0, KSP 2.3.11, Java 17; Jetpack Compose (BOM 2026.06.00) + Material3.
- Room 2.8.4, DataStore. SitoKit (`../SitoKit`, composite build, not published): network/auth/sync/ui.
- minSdk 26, target 36, compile 37. appId `com.sito8943.focushabit`. One Gradle module (`app`).

## Commands
- Verify: `./gradlew :app:testDebugUnitTest :app:assembleDebug -q 2>&1 | tail -40`
- Compile only: `./gradlew :app:compileDebugKotlin -q 2>&1 | tail -40`
- Single test: `./gradlew :app:testDebugUnitTest --tests "dev.sito8943.focushabit.<Class>" -q 2>&1 | tail -40`
- Production APK: `./gradlew dist 2>&1 | tail -40` (-> `dist/FocusHabit-<version>.apk`, gitignored).

## Structure (`app/src/main/java/dev/sito8943/focushabit/`)
- `core/{data,di,icons,model,settings,sync}` Room, manual `AppContainer`, icons, settings, sync.
- `feature/{today,habit,calendar,categories,form,settings}` screens + ViewModels.
- `ui/{MainScreen,patterns,theme}` UI.
- `docs/sync-api.md` backend contract; `docs/ROADMAP.md`; `tools/fontawesome` icon build script.

## Conventions
- Product spec = web app `sito8943/habbit-tracker` (local: `~/Documents/HSCode/HS Ecole/React Web/habbit-tracker`). Intentional differences listed in README.md.
- Conventions = `../SitoWallet/ARCHITECTURE_RULES.md` (Room as local truth, `AppContainer`, no Hilt, StateFlow ViewModels, minimal dependencies, explicit failures).
- Backend = `servers/habits` (data) + sito-auth (account shared with SitoNotas/SitoWallet). Contract is `docs/sync-api.md`: change it together with the server, never one side only. Sync design follows SitoNotas (`../SitoNotas/PROJECT_CONTEXT.md`, "Sync design").
- Web app still uses Supabase and will migrate to the new server: keep nothing Supabase-compatible here.
- Room schema changes need a `Migration`; never `fallbackToDestructiveMigration`.
- Never commit `local.properties`, `keystore.properties` or `*.jks`.
- Backend URLs: `local.properties` keys `focushabit.{debug,release}.{apiUrl,authUrl}` (see `local.properties.example`); cleartext only in debug manifest.
- Kit changes must keep SitoNotas/SitoWallet building (SitoKit/README.md).

## Don't read
- `build/`, `app/build/`, `.gradle/`, `.kotlin/`, `dist/`, `*.apk`, `*.jks`, `keystore.properties`, `local.properties`, `gradle/wrapper`, images.
