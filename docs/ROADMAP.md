# Roadmap

## Next weekend (2026-11-28 / 29)

Order matters: feedback first, it can change what the rest should be.

### 1. Feedback from the first real user

She uses `FocusHabit-0.1.0.apk` (local-only) during the week.

- [ ] Short session: what she used, what confused her, what she missed. Write it down here.
- [ ] Check her real data looks right: streaks, "other days", quit habits, goals.
- [ ] Fix what blocks daily use before anything new. Release as 0.1.x.

### 2. Backend: account + habits server

Done on the app side (`feat/account-sync`): sito-auth account, `servers/habits`, sync like Sito Notas
(contract: `docs/sync-api.md`). The 4-character recovery code and Supabase are gone.

- [ ] Device test against the real servers: first sign-in uploads the guest data, a second phone
      downloads it, mark/unmark the same day on both, delete a habit and a category.
- [ ] Release 0.3.0 (Room 5 → 6 migration: back up the phone before installing).
- [ ] Web (`habbit-tracker`): move from Supabase to sito-auth + `servers/habits` (later). Until then
      the web and the app do not share data.

### 3. Reminders (local notifications)

No server needed.

- [ ] Per habit: optional reminder time (and days, following its frequency).
- [ ] `AlarmManager` exact/inexact alarm → notification with "Done" action (marks today).
- [ ] `POST_NOTIFICATIONS` permission (Android 13+) asked when enabling the first reminder.
- [ ] Re-schedule on boot (`BOOT_COMPLETED`) and after time/zone changes.
- [ ] Settings: global on/off, quiet hours.
- [ ] Room migration v2 → v3 for reminder fields (with its test).

### 4. Smaller items

- [ ] Room migration test (Robolectric `MigrationTestHelper`) for 1 → 2.
- [ ] Release flow like SitoWallet: version branch, CHANGELOG with hashes, `chore(release)`.
- [ ] Bebas Neue for big numbers (streak, %) if it looks better.
- [ ] Home-screen widget with today's habits (later).
