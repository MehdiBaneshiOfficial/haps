# Haps (هاپس)

Offline-first Persian (RTL, Jalali) daily planner for Android — Kotlin, Jetpack Compose, Material 3, Room.
Package: `com.haps.app` · minSdk 26 · v0.2.0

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

## Features (v0.2)
- **Timeline** – 24 h, pinch-zoom, 5/15-minute snap (Settings), long-press a block and drag to move, drag its bottom grip to resize,
  long-press empty space and drag to create. Overlapping blocks sit side by side. A thin bar beside the hours shows real timer time.
- **Jalali calendar** – week strip or month grid (Saturday first), month/week navigation, dots on days with activities.
- **Quick editor** – bottom sheet: title, colour/category (incl. sleep), start/end, weekly repeat days. Editing or deleting an
  occurrence of a series asks: only this day, or all days (delete: this day, or this and following days).
- **Timer** – foreground service with ongoing notification (chronometer + stop), start / almost-done / done sounds
  (exact alarms, work in Doze), ring with remaining time. Stopping writes the real duration to `time_entries` (split at midnight).
  The running timer survives process death (SharedPreferences) and is restored on app start.
- **Reminders** – AlarmManager: only the next reminder is armed; re-armed on data/settings change, boot, update and clock change.
- **My 24 hours** – plan ring (outer) vs real ring (inner), per-category planned/real time, untracked gaps, delete wrong entries.
- **Statistics (History)** – per category hours for the day or Saturday-first week: completed ÷ planned (skipped stay in planned) plus real time.

## Notes
- `ActivityCategory.SLEEP` was added (stored by name, no migration needed).
- Notification permission (Android 13+) is requested at first launch. Exact alarms use `USE_EXACT_ALARM`; without it reminders fall back to inexact alarms.
- Pure logic (`domain/`) is unit-tested; UI, service and Jalali (ICU) code are verified by the CI build only.
