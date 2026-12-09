# Haps (هاپس)

Offline-first Persian (RTL, Jalali) daily planner for Android — Kotlin, Jetpack Compose (own "clay" theme on top of Material 3), Room.
Package: `com.haps.app` · minSdk 26 · v0.3.0

## Build
The APK is built by GitHub Actions (`.github/workflows/android.yml`): unit tests → `assembleDebug` → artifact `haps-debug-apk`.
Nothing needs to be installed locally. Download the APK from the workflow run's *Artifacts* section.

## Progress rule
Daily progress = completed ÷ total activities (skipped stay in the total; empty day = 0%).

## Data model (v2)
- `activities` — one row per planned block; `ruleId`/`ruleOverride` link a row to its weekly series.
- `recurrence_rules` — weekly repeat rules (weekday bitmask, from/until, skipped days). Occurrences are materialized
  lazily into `activities` around the dates the user views, so status/progress work on real rows.
- `time_entries` — what actually happened (timer / manual logs), split at midnight.
- Room migration `1 -> 2` keeps all existing data.

## UI (v0.4 — Home + planner tabs; planner below is unchanged)
Day feel (v0.12): custom code-drawn icon set (HapsIcons.kt, no emoji), past-hours veil + now chip on the timeline. Palette v0.13: deep green 1E8E47 + coloured service tiles.
Palette (v0.11): brand colour is now Duolingo green 58CC02 (edge 58A700); blue 1CB0F6 stays as study category colour.
Bottom bar (v0.10, floating pill with shadow): Duolingo-style emoji icons + labels, active tab in blue-outlined box.
Stats (v0.9): category overview + per-category report (totals, daily bars, tap a day for exact spans, sleep bedtime/wake averages); editor has labelled category picker.
Palette (v0.8): Duolingo-exact — Macaw blue 1CB0F6 / edge 1899D6, neutrals E5E5E5 / F7F7F7 / 3C3C3C, Feather green 58CC02 for done.
Stats tab (v0.7): day/week, planned vs done vs real time per category.
Timeline blocks (v0.6): chunky Duolingo-style (pastel face + category-colour lip), green done check.
Planner header (v0.5): title + prev/next, day|month|year segmented control, week strip on the day view.
Bottom bar: Home (greeting, today ring, next task / running timer, services grid) · Planner.

The whole app is a single screen; there are no tabs.
- **Header**: previous / next · title · day-night switch · zoom-out button (tap the title works too).
- **One view you zoom between**: day (24 h timeline) → month (grid, each day filled by its done ÷ planned) → year (12 mini months). Tap a day or month to zoom in; Back zooms out. Swipe sideways = next / previous.
- **Create**: tap an empty spot on the timeline (1 h block) or long-press + drag for an exact range. **Move / resize**: long-press a block and drag / drag its bottom grip. **Done**: the small circle on a block. **Pinch** to zoom the hours.
- **Editor** (bottom sheet, nothing else): title · colour · from / to · weekly repeat (+ "this day only / all days" for a series) · done · start timer · delete.
- **Timer**: start from the editor; a slim bar shows it at the bottom; tap it for the big ring; stop (logs the real time, split at midnight) or stop + done. Notification, sounds and reminders work as before.
- Removed from the UI (data is kept, nothing is migrated or deleted): Home dashboard, Goals, History / statistics, "My 24 hours", Settings screen, free timer. Defaults stay: 15-minute snap, reminder 5 min before, timer sounds on.

## Data & logic (unchanged from v0.2)
Daily progress = completed ÷ total; weekly repeat rules are materialized lazily (now also over the whole month / year being viewed); real time is logged in `time_entries`; Room schema v2.

## Notes
- `ActivityCategory.SLEEP` was added (stored by name, no migration needed).
- Notification permission (Android 13+) is requested at first launch. Exact alarms use `USE_EXACT_ALARM`; without it reminders fall back to inexact alarms.
- Pure logic (`domain/`) is unit-tested; UI, service and Jalali (ICU) code are verified by the CI build only.

## Phoenix mascot (v0.4.0)
The Haps mascot is a cartoon phoenix with six moods (`PhoenixMood` in `ui/components/Phoenix.kt`, stickers in `res/drawable-nodpi/phoenix_*.webp`).
Used on: Home hero (reacts to study state, with a speech bubble), Home empty / all-done notes, Focus timer, session-complete celebration screen (`CelebrationScreen`), Stats (empty state, Study and Sleep reports), Planner empty day, and the launcher icon.
