# UI states plan — Focus Habit (Android)

Date: 2026-12-17

Summary: offline-first Room makes toggles instantly "optimistic" and loading rare, so the main gaps are sync: one bare status, a raw error message with no retry, and no partial-failure count. Empty states are plain text without actions. The old recovery code is gone (`docs/ROADMAP.md`); password change and sign-in live in SitoKit.

## Top gaps

1. Sync is a single status: no phase ("pulling", "pushing 12 of 40"), no result counts; `PushResult.waiting` and `PullResult.skippedPending` are computed but never shown.
2. Failed sync shows raw `status.message` in a banner without Retry, without a failed-item count and without an error ID (`MainScreen.kt:440-449`, `SitoKit AccountSettings.kt:207-212`).
3. Habit form save has no failure path: `saving=true` is never reset and exceptions are not caught (`HabitFormViewModel.kt:99-123`).
4. Empty states are text only: no "Create habit" button, no-match does not say which filter nor offer Clear, "nothing due" is not a "done" moment (`TodayScreen.kt:157-174`).
5. Loading shows nothing (no skeleton): `loading=true` only hides the empty text; Detail returns blank while loading (`HabitDetailScreen.kt:69`).
6. Overflow: names use `maxLines=1` + ellipsis only; long unbroken text never wraps to 2 lines (`TodayScreen.kt:250,447`).
7. Error semantics: form end-date error is red text only, no icon/error semantics (`HabitFormScreen.kt:289-293`).

## Checklist

| # | Check | Status | Evidence | Fix |
|---|---|---|---|---|
| 1 | Shell stays while loading | Has | Scaffold/top bar always drawn (`MainScreen.kt:178-221`) | none |
| 2 | Delayed spinner | Partial | `SyncButton` spinner at once (`MainScreen.kt:428-436`) | Delay 500 ms, min 200 ms |
| 3 | Long ops say what they do | Missing | `SyncStatus.Syncing` is a bare object (`SyncStatus.kt:8`) | Add phase + counts |
| 4 | Skeletons | Missing | none in `feature/` | Row-shaped placeholders on first Room emit |
| 5 | Optimistic toggles | Has | `HabitRepository.toggleLog` writes Room, UI follows flow (`HabitRepository.kt:145`) | none (cannot fail except DB error; `TodayViewModel.toggle` has no catch) |
| 6 | Refetch keeps old data | Has | StateFlow keeps last state; sync does not reset UI | none |
| 7 | Empty states | Partial | `TodayScreen.kt:157-174`, `CategoriesScreen.kt:93` text only | (a) button, (b) filter + Clear, (c) done message |
| 8 | null vs empty | Partial | `loading` flag exists (`TodayViewModel.kt:59`); Detail uses null habit for both loading and deleted | Separate Loading/NotFound |
| 9 | Plain errors + Retry + ID | Missing | `SyncBanner` raw message, no action | Message by cause, Retry, error ID + copy |
| 10 | Partial failures | Missing | `waiting`/`skippedPending` unused in UI; `SyncCoordinator.kt:103-148` one Result | `SyncStatus.PartialFailure(failed, total)` + persistent marker |
| 11 | Submit buttons | Partial | SitoKit actions have `loading`; form save only `saving` flag | Spinner in Save button, stable width |
| 12 | Failed save keeps values | Missing | `HabitFormViewModel.kt:99` no catch, no error state | `error` in state, banner at top, retry |
| 13 | Validate on blur/submit | Partial | end-date error shown live (`HabitFormScreen.kt:287`) | Show after blur/submit |
| 14 | Not color only / a11y | Partial | contentDescription used (`HabitFormScreen.kt:476,489`); errors color only | Icon + `error()` semantics |
| 15 | Imperfect data | Partial | icon null handled via `HabitTile.kt`; not verified for all | Verify fallback icon |
| 16 | Big numbers | N/A | small counts | none |
| 17 | Overflow | Partial | `maxLines=1`, Ellipsis (`TodayScreen.kt:250,345,447`) | `maxLines=2` for names, `weight(1f)` already used |
| 18 | Plurals | Has | 10+ plurals (`strings.xml:36-171`); `today_*` strings fixed text | Check `%d` outside plurals (not verified) |

## Reuse first (SitoKit)

- `SyncStatus`/`SyncCoordinator`/`SyncSection`/`syncStatusText` belong to `mobile/SitoKit` and serve SitoNotas and SitoWallet. Propose once there: `SyncStatus.Syncing(phase, done, total)`, `SyncStatus.PartialFailure(failed, total)`, a `SyncBanner` composable with Retry and error ID, and a `DelayedVisibility(500, 200)` helper. Per the kit rule, build and test all three apps before merging.
- Empty state and skeleton composables are app-level patterns; add `EmptyState` (headline, hint, one action) and `ErrorState` to `ui/` in SitoKit, used here from `ui/patterns`.

## Work items

1. (L, SitoKit) Sync progress and partial failure. Files: `SyncStatus.kt`, `SyncCoordinator.kt`, `AccountSettings.kt` (`syncStatusText`), kit strings. App: `SyncEngine.kt`, `SyncPush.kt`, `SyncPull.kt` report counts. Accept: Settings and banner show "Sending 12 of 40", then "3 changes failed" with Retry; marker persists until fixed. Test: SyncCoordinator unit test with a fake sync that throws midway; `SyncEngine` test with failing items.
2. (M, SitoKit) Shared `SyncBanner` with Retry + error ID, replacing `MainScreen.kt:440`. Accept: raw exception text never shown; Copy puts the ID on the clipboard.
3. (S) Form save failure. Files: `HabitFormViewModel.kt`, `HabitFormScreen.kt`, strings en/es. Accept: failure resets `saving`, keeps values, shows error on top with one-tap retry. Test: fake repository throwing.
4. (S) Empty states. Files: `TodayScreen.kt:157`, `CategoriesScreen.kt:93`, strings. Accept: first use has one "New habit" button; no-match names active filters + Clear (`HabitListOptions` reset); nothing due uses the done tone. Test: Compose test per state.
5. (S) Loading skeleton + Detail loading/not-found. Files: `TodayScreen.kt`, `HabitDetailViewModel.kt`, `HabitDetailScreen.kt:69`. Accept: row-shaped placeholders after 200-500 ms of loading, no layout jump.
6. (S) Delayed sync spinner. Files: `MainScreen.kt` `SyncButton`. Accept: no spinner for syncs under 500 ms; at least 200 ms once shown.
7. (S) Overflow and error semantics. Files: `TodayScreen.kt`, `HabitFormScreen.kt`. Accept: names clamp at 2 lines; end-date error has icon and `error()` semantics.

Not verified: Calendar and Categories loading, Android localized strings in `values-es`, how `HabitTile` handles unknown icon names.
