# Code health plan — FocusHabit (Android)

Date: 2026-12-21

Status: **in progress** (steps 1, 2, 4-7 done in 0.7.1; step 3 pending)

Summary: Small, clean app (47 main Kotlin files): no TODO/FIXME at all, no empty catches, jscpd finds 4 clones (0.68%). The real risks are quiet fallbacks when stored data does not parse, copies of sync code that live in SitoNotas too, and no automated guard (no lint rules, no CI). Read was grep + targeted ranges; test code and Compose UI call sites were not reviewed.

## Top gaps

1. Corrupt stored dates are silently coerced: `startDate` falls back to `createdAt`, then to `LocalDate.MIN`; `endDate`/`time` become `null`, with no log or UI state (`core/data/HabitRepository.kt:170-173`; logs rows dropped the same way at `:84`).
2. Server date parsing is duplicated: `core/sync/ServerTime.kt` is a near-copy of SitoNotas `core/sync/ServerTime.kt` (only the KDoc differs); two more local parsers return `null` on failure (`core/sync/SyncApi.kt:111`, `ServerTime.kt:23`). Same sync file set as SitoNotas (`SyncEngine/SyncPull/SyncPush/SyncStateStore/SyncApi`, 40-490 differing lines each), so it is shared by design, not yet in the kit.
3. No guard: no detekt/ktlint, no CI workflow; nothing stops an empty catch or an untracked TODO from landing.
4. Agent docs (`CLAUDE.md`, 24 lines) have no "search SitoKit/utils before writing a helper" line.
5. `runCatching` (6 uses) catches `CancellationException` when used in suspend code (not verified per call site); SitoNotas already has `runCatchingNonCancel` (`feature/sharing/ShareNoteViewModel.kt:196`).

## Checklist

| # | Check | Status | Evidence | Fix |
|---|-------|--------|----------|-----|
| 1 | TODO/FIXME/HACK/XXX with ticket or date | OK | 0 matches in `*.kt`, `*.kts`, `*.xml` outside build dirs | Keep 0; enforce with detekt `ForbiddenComment` |
| 2 | Wrong abstraction (boolean flags) | OK | Only `rowPending` has 2 Boolean params (`core/sync/SyncPull.kt:193`); no positional `true, false, null` calls | None |
| 3 | Duplicated helpers | Partial | jscpd: 4 clones, 50 lines (0.68%). `ServerTime.kt` near-copy of SitoNotas; sync files mirror SitoNotas | Move `ServerTime` (identical in 2 apps) to SitoKit `sync-core`; leave the rest until a 3rd copy |
| 4 | Silent fake success | Partial | `HabitRepository.kt:84,170-173` coercion to `MIN`/`null`; `ui/theme/Theme.kt:48` bad color → `Brand.Green` (cosmetic); no mock/fake data in main code; "fallback" hits are sync retry logic (`SyncPush.kt:198-280`) | Log + count unreadable rows; surface "N items could not be read" |
| 5 | Errors surface to UI | Not verified | Sync failures handled in `SyncPush`; per-screen save/load failure paths not read | Audit ViewModels with the UI-states plan |
| 6 | Lint guard | Missing | No detekt/ktlint/`lint.xml`; only default Android lint | detekt rules (see Steps) |
| 7 | One-command setup | Partial | Wrapper 9.4.1, `libs.versions.toml`, `local.properties.example`, README lists `./gradlew` commands and mentions SitoKit; JDK 17 is only `sourceCompatibility` (`app/build.gradle.kts:87`), no toolchain, README does not name the JDK | Add `jvmToolchain(17)` or a README line "JDK 17"; README: clone `../SitoKit` first |
| 8 | CI | Missing | No `.github/workflows/` | Workflow (see Steps) |
| 9 | Agent docs | Partial | `CLAUDE.md` 24 lines (short, OK); no search-before-write rule | Add one line: search `../SitoKit` and `core/` before writing a helper |

## Steps

1. ~~**Step 1 (S)**: log and surface unreadable habit rows/dates instead of coercing (`HabitRepository.kt:84,170-173`); add a test with a bad date. Files: `core/data/HabitRepository.kt`, a unit test.~~ **Done.** Unreadable log rows are logged and dropped; bad `end_date`/`time` become `null`; bad `start_date` falls back to the created day, then to the `LocalDate.MIN` "unknown start" marker that `Schedule` and the form already handle. Every case logs table, column and row id. No UI counter yet (needs a model change).
2. ~~**Step 2 (S)**: replace plain `runCatching` in suspend paths with a cancel-safe helper (kit or local). Files: 6 call sites (`grep runCatching`).~~ **Done.** No `runCatching` was in a suspend path (the 6 uses were date parsing and a theme colour), so no call site changed; `runCatchingNonCancel` now comes from the kit (`dev.sito8943.kit.network`).
3. ~~**Step 3 (M)**: move `ServerTime` to SitoKit; update FocusHabit and SitoNotas.~~ **Done.** SitoKit 0.2.0 has `dev.sito8943.kit.network.ServerTime`; FocusHabit imports it and its local copy is deleted. `runCatchingNonCancel` moved to the kit too (catches `Exception`, not `Throwable`).
4. ~~**Step 4 (S)**: README: JDK 17, "clone `../SitoKit` first"; add `jvmToolchain(17)`. Files: `README.md`, `app/build.gradle.kts`.~~ **Done.** README names JDK 17 and `../SitoKit`; `jvmToolchain` not added because Gradle's JVM is pinned to 21 in `gradle/gradle-daemon-jvm.properties`.
5. ~~**Step 5 (S)**: add the search-before-write line to `CLAUDE.md`.~~ **Done.** 
6. ~~**Step 6 (M)**: add detekt (`io.gitlab.arturbosch.detekt`, pinned in `libs.versions.toml`) with `config/detekt.yml` enabling `EmptyCatchBlock`, `SwallowedException`, `ForbiddenComment` (values `TODO:`, `FIXME:`, `HACK:`, `XXX:`; allow `TODO(#123)`); generate a baseline for existing hits. Files: `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `config/detekt.yml`. Per the "plan means note only" rule this plan does not install it.~~ **Done.** detekt 1.23.8 (works with Kotlin 2.3.21); baseline of 239 hits.
7. ~~**Step 7 (M)**: add `.github/workflows/ci.yml` (checkout, `actions/setup-java` Temurin 17, `gradle/actions/setup-gradle`, `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lint`, then `npx jscpd@4 --min-lines 10 --threshold 3 app/src/main`). Files: `.github/workflows/ci.yml`.~~ **Done.** CI needs the `SITOKIT_TOKEN` secret (without it the job warns and skips); Java 21 because of the daemon pin.
