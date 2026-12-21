# FocusHabit: no pills, soft-cornered squares

Status: **done** (2026-12-18, FocusHabit v0.7.0: `c1974c3` cards/chips/fields, `111a9f4` buttons, segmented, nav, badge, bars).

## Goal

Nothing stretched is a pill. The app has few real pills already (most shapes are 12-20 dp), so this is a **small change**: one theme block plus about 20 edits in 12 files. Most of the pill look comes from Material 3 defaults, not from explicit shapes, because `Theme.kt` defines no `Shapes`.

Rule (from `sito-skills/sito-web/SKILL.md` §4, adapted to dp):

- 4 dp: tiny/inline icon buttons. 6 dp: kbd-like.
- 8 dp: controls (inputs, chips, tabs, nav items, small buttons, segmented buttons, highlights).
- 12 dp: cards, tiles, popovers, inner panels, images, skeletons, notices.
- 16 dp: page panels, floating bars (bottom nav bar included), banners, dialogs, sheets.
- Stretched shapes never get `CircleShape`, `RoundedCornerShape(50)`, 50 percent or 24 dp or more. `CircleShape` only for true circles (equal width and height).

Inherited from SitoKit (changed in parallel by another agent, **not planned here**): `SettingsSegmentedRow`, `KitTextField` (to `shapes.small`) and the `AuthScreen` buttons. FocusHabit gets them by bumping the SitoKit version. Note: `focusSettingsStyle()` in `SettingsScreen.kt:177` is FocusHabit's own (see table).

## Theme change (`ui/theme/Theme.kt`)

Add to `MaterialTheme(...)`:

```kotlin
private val FocusShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),   // tiny icon buttons, tooltips
    small      = RoundedCornerShape(8.dp),   // Button, TextButton, chips, segmented, fields, badges
    medium     = RoundedCornerShape(12.dp),  // cards, tiles, menus, notices
    large      = RoundedCornerShape(16.dp),  // floating bars, banners, FAB, date picker
    extraLarge = RoundedCornerShape(16.dp),  // AlertDialog, ModalBottomSheet (default 28 dp is too round)
)
```

**Correction:** Material3 maps the `CornerFull` token straight to `CircleShape`, not to a theme slot, so `Shapes` does NOT fix `Button`/`FilledTonalButton`/`TextButton`, `SegmentedButton` or `Badge`: they need an explicit `shape` (see step 5). What the theme fixes at once: `FilterChip`/`AssistChip` (already 8 dp, stays), `SegmentedButton` end caps (the base shape is full; the row also needs an explicit shape, see step 3), `Badge` (full to 8 dp, but see risks), `AlertDialog`, `DatePickerDialog`, `ModalBottomSheet` (28 dp to 16 dp).

Not fixed by the theme: `NavigationBarItem` indicator (pill; needs `indicatorShape`), `LinearProgressIndicator` (`StrokeCap.Round`), and explicit shapes in the table.

## Audit table

`keep` = true circle or already right. `change` = edit needed.

| file:line | element | current shape | keep/change | target |
|---|---|---|---|---|
| ui/theme/Theme.kt | MaterialTheme | no `Shapes` (M3 defaults) | change | `FocusShapes` above |
| ui/MainScreen.kt:191 | NavigationBar (bottom bar, full width) | M3 default, no shape | keep | flat full-width bar, no radius needed |
| ui/MainScreen.kt:196 | centre "+" button (52 dp, equal w/h) | CircleShape | keep | true circle |
| ui/MainScreen.kt:359 | NavigationBarItem indicator | M3 pill (`indicatorColor` only) | change | `indicatorShape = shapes.small` (8 dp) |
| ui/MainScreen.kt:443 | sync status banner `Surface` | none (rectangular) | keep | |
| ui/patterns/Patterns.kt:42 | `FocusCard` | RoundedCornerShape(20) | change | 12 dp (`shapes.medium`); it is the card used everywhere (padding is 20, so padding is at least radius) |
| ui/patterns/Patterns.kt:95 | dot | CircleShape | keep | true circle |
| ui/patterns/CompactTextField.kt:57,61 | field background and border | RoundedCornerShape(12) | change | 8 dp (`shapes.small`), same as KitTextField |
| ui/patterns/HabitTile.kt:30 | habit icon tile (size x 0.28) | RoundedCornerShape(size*0.28) = about 12 dp at 44 | keep | 12 dp tile; replace the formula with `shapes.medium` for consistency |
| ui/patterns/Heatmap.kt:101-102 | heatmap cell and ring | RoundedCornerShape(3) | keep | tiny cell, under 4 dp is fine |
| ui/patterns/Celebration.kt:97 | day-complete card | RoundedCornerShape(28) | change | 16 dp (`shapes.large`) |
| feature/settings/SettingsScreen.kt:177 | `focusSettingsStyle` shape | RoundedCornerShape(20) | change | 12 dp (cards) |
| feature/calendar/CalendarScreen.kt:140 | day cell `Surface` | RoundedCornerShape(12) | keep | 12 dp |
| feature/calendar/CalendarScreen.kt:163 | legend dot (12 dp) | CircleShape | keep | true circle |
| feature/form/HabitFormScreen.kt:107-111 | save `Button` | RoundedCornerShape(12) | change | 8 dp (small button) or drop the override and use the theme |
| feature/form/HabitFormScreen.kt:144-149 | `SegmentedButton` (habit kind) | `itemShape(...)` (full end caps) | change | `itemShape(index, count, baseShape = shapes.small)` |
| feature/form/HabitFormScreen.kt:232,280,307,316,541 | `TextButton`s | M3 default (full) | change (theme) | 8 dp via theme |
| feature/form/HabitFormScreen.kt:243,304 | `AlertDialog`, `DatePickerDialog` | 28 dp default | change (theme) | 16 dp via theme |
| feature/form/HabitFormScreen.kt:333,551,564 | `FilterChip` | M3 default (8 dp) | keep | 8 dp |
| feature/form/HabitFormScreen.kt:395 | weekday toggles (weight(1f) x 40 dp, stretched) | `clip(CircleShape)` | **change** | `shapes.small` (8 dp). Stretched, so this is a pill today |
| feature/form/HabitFormScreen.kt:473 | icon picker cell (44 dp) | RoundedCornerShape(12) | keep | 12 dp tile |
| feature/form/HabitFormScreen.kt:487-497 | colour swatch (32 dp, equal) | CircleShape | keep | true circle (swatch) |
| feature/today/HabitListOptionsSheet.kt:46 | `Badge` filter count | M3 default (full) | keep | the count is about 16 dp square and round; fine, but if it grows to 2 digits use 4 dp (see risks) |
| feature/today/HabitListOptionsSheet.kt:65 | `ModalBottomSheet` | 28 dp top corners | change (theme) | 16 dp via `extraLarge` |
| feature/today/HabitListOptionsSheet.kt:87,114,141 | `FilterChip` | default 8 dp | keep | 8 dp |
| feature/today/HabitListOptionsSheet.kt:98-103 | `SegmentedButton` (status) | `itemShape(...)` full caps | change | `baseShape = shapes.small` |
| feature/today/HabitListOptionsSheet.kt:78 | `TextButton` (reset) | default | change (theme) | 8 dp |
| feature/categories/CategoriesScreen.kt:117 | `AssistChip` | default (8 dp) | keep | 8 dp |
| feature/categories/CategoriesScreen.kt:143,197 | `AlertDialog`, `ModalBottomSheet` | 28 dp | change (theme) | 16 dp |
| feature/categories/CategoriesScreen.kt:164 | category row `Surface` | RoundedCornerShape(16) | change | 12 dp (card) |
| feature/categories/CategoriesScreen.kt:229 | save `Button` | M3 default (full) | change (theme) | 8 dp |
| feature/habit/HabitDetailScreen.kt:217-220 | primary `Button` | RoundedCornerShape(16) | change | 8 dp (button), or keep 16 only if the user wants a big CTA (see risks) |
| feature/habit/HabitDetailScreen.kt:252 | `AlertDialog` | 28 dp | change (theme) | 16 dp |
| feature/habit/HabitDetailScreen.kt:198-203 | `LinearProgressIndicator` (10 dp) | `StrokeCap.Round` | change | `StrokeCap.Butt` plus `.clip(RoundedCornerShape(4.dp))` on the modifier (progress bar = thin bar) |
| feature/habit/HabitDetailScreen.kt:316 | 7-day bar chart bars | RoundedCornerShape(50) | **change** | 4 dp (thin bars) |
| feature/today/TodayScreen.kt:256 | "back to today" `FilledTonalButton` | M3 default (full) = visible pill | **change** (theme) | 8 dp |
| feature/today/TodayScreen.kt:137 | sticky header `Surface` | none | keep | |
| feature/today/TodayScreen.kt:321 | week strip day chip | RoundedCornerShape(16) | change | 8 dp (it is a chip/tab-like control; at 16 dp a narrow tile looks pill-like) |
| feature/today/TodayScreen.kt:369 | clickable header row clip | RoundedCornerShape(12) | keep | 12 dp |
| feature/today/TodayScreen.kt:434 | habit row card | RoundedCornerShape(16) | change | 12 dp (card) |
| feature/today/TodayScreen.kt:532 | check box ripple clip (48 dp) | RoundedCornerShape(12) | keep | square |
| feature/today/TodayScreen.kt:543,574-575 | check box fill and border (30 dp) | RoundedCornerShape(8) | keep | 8 dp |

Counts: **about 22 keep, about 20 change** (about 8 of the changes are covered by the theme alone, with no per-site edit).

## Steps (in order, each small and verifiable)

0. **Before shots.** On a device or emulator capture: Today (list, week strip, "back to today" button), habit form (kind segmented row, weekday toggles, save button, a dialog), habit detail (bar chart, progress bar, delete dialog), categories (sheet and row), list options sheet, bottom bar, Settings. Light and dark. Keep them in `plans/shots/` (untracked).
1. **Theme.** Add `FocusShapes` and pass `shapes = FocusShapes` in `Theme.kt`. Compile, then compare shots: buttons, dialogs and sheets should change with no other edit.
2. **Card radius.** `FocusCard` 20 to 12 (`Patterns.kt:42`), `focusSettingsStyle` 20 to 12, `Celebration` 28 to 16, category row 16 to 12, habit row card 16 to 12 (`TodayScreen.kt:434`). Check padding is not under the radius in the shots.
3. **Pills and stretched shapes.**
   - Weekday toggles `HabitFormScreen.kt:395` to `shapes.small`.
   - Bar chart bars `HabitDetailScreen.kt:316` to 4 dp.
   - Progress bar `HabitDetailScreen.kt:198-203` to `Butt` plus 4 dp clip.
   - Week-strip chips `TodayScreen.kt:321` to 8 dp.
   - Both `SegmentedButton` rows: set `baseShape`.
4. **Controls.** Nav indicator (`indicatorShape`), save and primary buttons (`HabitFormScreen.kt:111`, `HabitDetailScreen.kt:220`), `CompactTextField` 12 to 8, `HabitTile` formula to `shapes.medium`.
5. **Button shape (required).** Every `Button`/`FilledTonalButton`/`OutlinedButton`/`TextButton` gets `shape = MaterialTheme.shapes.small` (8 dp), large full-width CTAs included. If that means more than a handful of call sites, add thin wrappers in `ui/elements` instead of repeating it.
6. **Grep gate.** Zero results for `RoundedCornerShape\(50`, `percent` shapes, `CircleShape` on elements with `weight(`/`fillMaxWidth`; the remaining `CircleShape` are only MainScreen:196, Patterns:95, Calendar:163, HabitForm:487-497.
7. **After shots**, same screens, light and dark, side by side with step 0.
8. **Compile and test** (commands from the `sito-android` skill, run from `FocusHabit/`): `./gradlew :app:compileDebugKotlin`, then `./gradlew :app:testDebugUnitTest`, then `./gradlew :app:assembleDebug`. Run on the device for the final look.
9. CHANGELOG entry (`style: no pills ...`) and a version per `sito-release`.

## Decisions (2026-12-18, user)

- Bottom bar: full width, no radius, as today. Active-tab indicator follows the rule for nav items: 8 dp.
- Week-strip day chips and weekday toggles: follow the rule, 8 dp.
- Buttons, all sizes including large full-width CTAs: 8 dp, same as the web (`--sito-ui-radius-pill` = `var(--radius-lg)`, 8 px). `HabitDetailScreen:220` (16 dp) and `HabitFormScreen:111` (12 dp) go to 8 dp.

## Decisions, round 2 (2026-12-18, user)

- Badges: always a 4 dp square (a badge is a stretched shape once it has 2 digits); replace M3 `Badge` with a small `Box` where needed.

## Risks and open questions

- **Nav indicator API (unverified):** `NavigationBarItem` may not take an `indicatorShape` in the Material3 version from BOM 2026.06.00; check the signature first. Fallback: `indicatorColor = Color.Transparent` and draw the 8 dp highlight behind the icon with `Modifier.background(color, shape)` (same as the SitoNotas plan).

- ~~Resolved above.~~ **The "pill bottom bar" is already gone.** Commit `5d77be5` ("feat: pill bottom bar, greeting, day-complete celebration", `CHANGELOG.md:67`) added it, but `f482cf0` ("fix: bottom bar filling the screen") and the current code use a full-width Material `NavigationBar` like SitoWallet. So there is no pill bar to change; only the active-tab **indicator** is a pill. Confirm with the user and the wife that an 8 dp indicator is fine.
- The week-strip day chips (16 dp, narrow) and the weekday toggles were probably designed as soft "pills" on purpose. Ask before changing the look; the rule says 8 dp.
- Primary buttons: `HabitDetailScreen:220` uses 16 dp as a large CTA. Rule says small buttons 8 dp; 16 dp is for floating bars. Decide: 8 dp, or 12 dp for large full-width CTAs.
- `Badge` count: with two digits it becomes a stretched shape; M3 draws it as a pill. If the count can pass 9, use a 4 dp `Box` instead of `Badge`.
- `FocusCard` 20 to 12 changes the whole app's feel (cards appear everywhere); review all screens, not just the touched ones.
- Theme `extraLarge` also changes `DatePickerDialog` and menus; check them on a device.
- SitoKit (SettingsSegmentedRow, KitTextField, AuthScreen) is a composite build: its no-pill changes apply as soon as they are merged to SitoKit `main`; do that first, or Settings and Auth will still show pills.
- Dark mode: only radii change, no colour risk, but check shadows (`shadowElevation = 1.dp`) still look right with smaller radii.

## Estimated size

- Files: 12 (`Theme.kt`, `MainScreen.kt`, `Patterns.kt`, `CompactTextField.kt`, `HabitTile.kt`, `Celebration.kt`, `SettingsScreen.kt`, `HabitFormScreen.kt`, `HabitListOptionsSheet.kt`, `CategoriesScreen.kt`, `HabitDetailScreen.kt`, `TodayScreen.kt`).
- About 20 line edits plus one new `Shapes` block.
- About 2-3 hours with screenshots, 1 hour of it on before/after and device checks.
