# Focus Habit (Android)

Native Kotlin/Compose habit tracker, the Android side of the web app
[`sito8943/habbit-tracker`](https://github.com/sito8943/habbit-tracker).

## Features

- Habits with name, colour and a Font Awesome icon (≈1,400, searchable in English and Spanish).
- **Do** habits and **Quit** habits (days clean, relapses).
- Frequencies: every day, some weekdays, every N days, N per week, N per month.
- Optional goal: N times in total, or N days in a row without it.
- Today: day strip, collapsible progress (n/m, %, perfect-days streak, 4-row heatmap),
  "due today" vs "other days", celebration when the day is complete.
- Habit detail: 6-month grid, streak and best streak, weekday bars, goal progress, edit/delete.
- Calendar with month navigation; week starting Sunday or Monday.
- Settings: account, sync, password, language (system/Español/English), theme (system/light/dark), week start.
- Offline-first: everything lives on the phone (Room); an account is optional.

## Account and sync

- **Account**: the Sito account (sito-auth), the same one as Sito Notas and Sito Wallet. Sign in,
  create an account, forgot password (finished on the notes web), change password. "Continue without
  account" keeps everything on the phone; installs from before 0.3 start as guests.
- **Server**: `servers/habits` (`https://api.habits.sito8943.com`). Contract: [`docs/sync-api.md`](docs/sync-api.md).
- **Sync** (same design as Sito Notas): Room is the local truth. Pull by cursor (server `updatedAt`)
  then push creates/updates/deletes/restores; pending local rows are never overwritten. It runs after
  local changes (1.5 s debounce), on sign-in, when the app comes to the foreground and with
  "Sync now". Guest data uploads to the first account that signs in; another account asks first.
  Signing out keeps the data on the phone.
- The web app (`habbit-tracker`) still uses Supabase and will move to this server later.

## Build

Requires **JDK 17** (the code targets Java 17; Gradle itself runs on the JDK pinned in
`gradle/gradle-daemon-jvm.properties`, which Gradle downloads when missing) and **SitoKit cloned next to
this repo** (`../SitoKit`): clone it first, the app builds against it as a composite build.

```bash
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug        # debug, installs as com.sito8943.focushabit.debug
./gradlew dist                      # production APK -> dist/FocusHabit-<version>.apk
```

`dist` builds the release variant: R8 minify + resource shrinking, trimmed META-INF,
no dependency-info blob, signed with the release key. `dist/` and `*.apk` are gitignored.

Local, never committed:

- `keystore.properties` + `focushabit-release.jks`: release signing. **Back them up**: an APK
  signed with another key cannot update an installed one (uninstall = local data lost).
- `local.properties`: `sdk.dir` and optional backend URLs (`focushabit.{debug,release}.{apiUrl,authUrl}`,
  see `local.properties.example`). Debug defaults: emulator host `10.0.2.2`, habits `:8085`, auth `:8081`.

## Architecture

Single `:app` module, same conventions as SitoWallet (`../SitoWallet/ARCHITECTURE_RULES.md`).
Network client, sito-auth session, sign-in screen, sync coordinator and the settings cells come
from **SitoKit** (`../SitoKit`, included as a composite build in `settings.gradle.kts`; clone it next
to this repo). Change the kit and bump every app together (`../SitoKit/README.md`).

| Package | Role |
|---|---|
| `core/model` | Habit, frequency, `HabitSchedule` (due days, streaks, goals) |
| `core/data` | Room (local source of truth, migrations), `HabitRepository` |
| SitoKit `network`, `auth` | JSON client with silent refresh, sito-auth session (Keystore-encrypted, prefs `focushabit.encrypted_session`) |
| `core/sync` | Pull/push engine and the Room side of the account switch (`HabitsAccountData`); SitoKit `sync-core` decides when to sync |
| `core/icons` | Font Awesome 7 Free solid font + catalog (`tools/fontawesome`) |
| `core/settings` | App settings, sync cursors |
| `core/di` | `AppContainer`, the only construction root (no Hilt) |
| `feature/*` | Today, calendar, habit detail, habit form, categories, settings (auth screen: SitoKit `ui`) |
| `ui/patterns`, `ui/theme` | Reusable UI, brand colours, Bebas Neue + Roboto |

## Differences from the web (on purpose)

- Dates use the phone's local day (the web uses UTC).
- Streaks stay alive until the day ends (the web resets to 0 every morning).
- Deleting a habit soft-deletes its logs first (the web leaves them alive).
- Account and sync against `servers/habits`; the web is still on Supabase with the 4-character code.
- Habits can have an optional end date, and an "at least N of these days each week" frequency (`weekdays_min`); the web has neither yet.

## Credits

Icons: Font Awesome Free (CC BY 4.0). Fonts: Bebas Neue, Roboto (SIL OFL 1.1).
