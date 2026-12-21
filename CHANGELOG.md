# Changelog

## 0.7.2

- `daf9f8a` refactor(util): use kit runCatchingNonCancel (kit catches `Exception`, not `Throwable`: Errors such as OOM now propagate)
- `c9e2200` refactor(sync): use kit ServerTime
- `0bfa88b` refactor(sync): import kit ServerTime in SyncPull
- `a54a3ea` docs(plans): mark ServerTime-into-SitoKit step done

## 0.7.1

- `24c97a9` fix(data): log unreadable stored dates and times instead of coercing silently
- `7caf6a8` feat(util): add cancel-safe runCatchingNonCancel helper
- `c7fdc42` docs(readme): name JDK 17 and the ../SitoKit prerequisite
- `01e0dde` docs(claude): search SitoKit and core/util before writing a helper
- `054b2fb` build(detekt): add detekt 1.23.8 with config and baseline
- `7a814d2` ci: add checks workflow building against SitoKit
- `cddd430` build(lint): baseline the 9 existing lint errors so CI can run lint
- `aacc89f` docs(plans): mark code-health steps 1, 2, 4-7 done
- `847615e` docs(plans): add UI states plan and archive finished plan

## 0.7.0

- `1ad63d0` feat(brand): thinner Focus Habit logo
- `6cd85b2` docs: shared rules live in the sito-android skill
- `e3e712f` style(theme): add FocusShapes (4/8/12/16/16 dp)
- `c1974c3` style(ui): soft-cornered cards, week chips and fields (12/8 dp)
- `111a9f4` style(ui): no pills in buttons, segmented rows, nav indicator, badge, bars
- `56da880` feat(sync): report sync phase and fail partial passes via kit SyncReporter
- `5abfdcb` fix(form): keep input and offer retry when saving a habit fails
- `4288968` feat(ui): empty states with actions, loading skeleton, detail not-found, 2-line names

## 0.6.0

- `fa6ceff` feat(sync): send baseUpdatedAt, server wins on conflict

## 0.5.0

- `b99df60` chore: "Focus Habit Dev" launcher label on debug builds
- `c2040b5` chore: add concise CLAUDE.md and read-deny settings
- `bc22841` chore: point CLAUDE.md to shared sito skills
- `910f8d9` feat: habit end date and "at least N of these days" frequency
- `c20037c` docs: sync contract for endDate and weekdays_min

## 0.4.0

- `e7ba4c8` build: include SitoKit as a composite build
- `db4b4a1` refactor(network): use SitoKit's RestClient and API errors
- `852ed17` refactor(auth): use SitoKit's session, AuthApi, AuthViewModel and AuthScreen
- `fe1a256` refactor(sync): use SitoKit's SyncCoordinator, AccountGuard and VersionClock
- `4aa965e` refactor(settings): SitoKit cells for account, sync, security and preferences
- `74e474d` build: drop the direct OkHttp dependency
- `e668903` docs: SitoKit in the architecture table

## 0.3.0

- `f68e86f` docs: sync API contract
- `c00c887` feat: sito-auth session and REST client
- `eab14a1` feat: sign in with the Sito account
- `fe3afb1` refactor!: retire the recovery code and the Supabase sync
- `2de92e1` feat(data): sync columns and Room migration 5 to 6
- `d4602eb` fix: debug habits API on port 8085 and server edge cases in the contract
- `268f3ba` feat(sync): account sync against servers/habits
- `0ab31dd` feat(settings): account, sync and security sections
- `49374cd` docs: account and habits server instead of Supabase
- `98dcc26` feat: Focus Habit logo on the sign-in screen

## 0.2.1

- `ec5deb9` feat: make the selected category chip stand out
- `b77c8d0` feat: select a category created from the habit form

## 0.2.0

- `ce20644` fix: N-per-week habits ignored the week start setting
- `8b292e3` feat: optional time of day for habits
- `51d50af` feat: show the next due day in the habit detail
- `5579ba4` feat: optional category for habits
- `b214df6` feat: sort and filter habits in Today
- `79924d7` feat: remember the Today sort and filters
- `ecc8a83` refactor: store categories in their own table
- `055417b` feat: categories screen with CRUD and suggestions
- `d57d01b` feat: group Today by category and show it on habits
- `44434cf` feat: sticky day strip that shrinks on scroll
- `1d049dd` feat: translate suggested categories with the app language

## 0.1.1

- `501d83c` fix: habit form reopened with the previous habit and Save disabled

## 0.1.0

- `bad8ebe` feat: Focus Habit Android app (Kotlin + Compose)
- `fcaa04a` feat: brand colours, Roboto/Alice fonts, navy logo; fix add form under keyboard
- `ee5b995` feat: Today redesign and habit detail
- `1fa3018` fix: no sync banner in local-only builds
- `5d77be5` feat: pill bottom bar, greeting, day-complete celebration
- `5dca5bf` fix: compact add form and day strip opening on today
- `3a2171c` feat: habit form with icon, kind, frequency and goal; Font Awesome UI icons
- `f482cf0` fix: bottom bar filling the screen; dark-mode container colours
- `e325d2e` feat: Bebas Neue for titles (closest free match to the logo's F)
- `cca7dec` feat: no logo in the header; launcher logo sized like SitoWallet's
- `4ec2dd4` fix: Bebas titles centred with icons; today always ringed in gold
- `55d91d5` fix: "Back to today" as a tonal button; colour before icon in the form
- `59c9124` feat: collapsible progress with a 4-row GitHub-style heatmap
- `0abe5cf` feat: settings screen (language, theme, week start, recovery code, about)
- `eed2497` build: production dist task, sync off by default; docs and roadmap
