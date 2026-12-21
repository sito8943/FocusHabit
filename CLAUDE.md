# Focus Habit (Android) - Agent Instructions

Before changing code: load skill `sito-android` (releases: `sito-release`). This file only holds what is specific to this repo; it wins over the skill.

Native Android habit tracker, offline-first.

## Identity
- appId `com.sito8943.focushabit`.
- Single test: `./gradlew :app:testDebugUnitTest --tests "dev.sito8943.focushabit.<Class>" -q 2>&1 | tail -40`
- Production APK: `./gradlew dist 2>&1 | tail -40` (-> `dist/FocusHabit-<version>.apk`, gitignored).

## Structure (`app/src/main/java/dev/sito8943/focushabit/`)
- `core/{data,di,icons,model,settings,sync}` Room, manual `AppContainer`, icons, settings, sync.
- `feature/{today,habit,calendar,categories,form,settings}` screens + ViewModels.
- `ui/{MainScreen,patterns,theme}` UI.
- `docs/sync-api.md` backend contract; `docs/ROADMAP.md`; `tools/fontawesome` icon build script.

## Specifics
- UI: shared rules "Shapes: no pills" and "UI states" in the `sito-android` skill; this app's audits and steps in `plans/PLAN-no-pills.md` and `plans/ui-states.md`.
- Product spec = web app `sito8943/habbit-tracker` (local: `~/Documents/HSCode/HS Ecole/React Web/habbit-tracker`). Intentional differences listed in README.md.
- Conventions = the `sito-android` skill (shared rules live there only).
- Search SitoKit (`../SitoKit`) and `core/util` before writing a helper.
- Backend = `servers/habits` (data) + sito-auth (account shared with SitoNotas/SitoWallet). Contract is `docs/sync-api.md`: change it together with the server, never one side only. Sync design follows SitoNotas (`../SitoNotas/PROJECT_CONTEXT.md`, "Sync design").
- Web app still uses Supabase and will migrate to the new server: keep nothing Supabase-compatible here.
- Backend URLs: `local.properties` keys `focushabit.{debug,release}.{apiUrl,authUrl}` (see `local.properties.example`).
