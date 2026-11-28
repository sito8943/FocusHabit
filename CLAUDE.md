# Focus Habit (Android) — Agent Instructions

- Product spec = the web app `sito8943/habbit-tracker` (local clone:
  `~/Documents/HSCode/HS Ecole/React Web/habbit-tracker`). Intentional differences are listed in README.md.
- Conventions = `../SitoWallet/ARCHITECTURE_RULES.md` (Room as local truth, `AppContainer`, no Hilt,
  StateFlow ViewModels, minimal dependencies, explicit failures).
- Backend = `servers/habits` (data) + sito-auth (account shared with SitoNotas/SitoWallet). The contract is
  `docs/sync-api.md`: change it together with the server, never on one side only. Sync design follows
  SitoNotas (`../SitoNotas/PROJECT_CONTEXT.md`, "Sync design").
- The web app still uses Supabase and will be migrated to the new server later: do not keep anything
  Supabase-compatible here.
- Room schema changes need a `Migration`; never `fallbackToDestructiveMigration`.
- Never commit `local.properties`, `keystore.properties` or `*.jks`.
- Verify with `./gradlew :app:testDebugUnitTest :app:assembleDebug`; production APK with `./gradlew dist`.
- Backend URLs: `local.properties` keys `focushabit.{debug,release}.{apiUrl,authUrl}` (see
  `local.properties.example`); cleartext only in the debug manifest.
