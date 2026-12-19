# Haps (هاپس)

Offline-first Persian (RTL, Jalali) daily planner for Android — Kotlin, Jetpack Compose (own "clay" theme on top of Material 3), Room.
Online backend: see `backend/README.md`.
Package: `com.haps.app` · minSdk 26

## Build
GitHub Actions runs unit tests and builds the signed release APK. Download the `haps-release-apk` artifact from the workflow run.
Install each new release APK over the installed release to keep its data. Release APKs must keep the `com.haps.app` ID and use the same release signing key configured in GitHub Actions. Each new workflow run uses a higher Android version code. A release signed with that key cannot update an older APK signed with a debug key.

## Progress rule
Daily progress = completed ÷ total activities (skipped stay in the total; empty day = 0%).

## Data model (v2)
- `activities` — one row per planned block; `ruleId`/`ruleOverride` link a row to its weekly series.
- `recurrence_rules` — weekly repeat rules (weekday bitmask, from/until, skipped days). Occurrences are materialized
  lazily into `activities` around the dates the user views, so status/progress work on real rows.
- `time_entries` — what actually happened (timer / manual logs), split at midnight.
- Room migration `1 -> 2` keeps all existing data.

## Konkoor mode (in progress)
Step 1 (v0.14): `subjects` table (Room v5, migration 4→5), first-run track picker (ریاضی / تجربی / انسانی) + editable subject list (`SubjectSetupScreen`), editor chips now come from the user's subjects (＋ adds, long-press removes). Built-in ids ("math", "physics", ...) are unchanged, so old blocks still resolve. Home screen untouched.
Step 2 (v0.15): editor is subject-first — subject chips, task type, count, auto title ("شیمی · ۲۰ تست", custom title optional); category is STUDY by default, sleep/exercise/rest sit behind one quiet link ("برنامهٔ غیرِ درسی"). Room v6 (migration 5→6): weekly rules now carry subject/taskType/quantity.
Step 3 (v0.16): Home stays one hero + 6-hour strip. The hero gets one quiet chip: "N روز تا کنکور" (tap → type days left; or "+ تاریخ کنکور" when unset). "شروع مطالعه" with nothing planned asks the subject, makes a block for it and starts the timer on it, so free study counts per subject.

## Camp — ranking (step 1)
New bottom tab **رتبه‌بندی**: day / week (Sat–Fri) / Jalali month, with previous/next to browse any period; metric = study hours or tests; top 50 plus the user's own rank (even outside the top 50). The app sends `study_days` (minutes + tests of completed test blocks) on every sync while signed in; the window is computed in the app (`RankRange`), the server only gets first/last epoch day (`GET /leaderboard`, see `backend/README.md`). 
## Camp — group competition (step 2)
The ranking tab now opens with a switch **رقابت فردی | رقابت گروهی**; the period / metric / previous-next filters are shared by both, and stay when you switch.
- **Group page** (tab → گروهی): « ساخت گروه » and « ورود با کد » buttons, « گروه‌های من » (name, public/private, members, average, rank) and the top 50 public groups. Tap a group → its page: members' standings for the chosen period, average + total, invite card (send link / copy code), leave.
- **Score = average per member** (a big group does not win by being big). Only **public** groups with **≥ 2 members** are ranked; **private** groups are joined only by link/code and never appear in the public table (their members see the standings inside).
- **Invite link**: `https://mehdibaneshi.ir/haps/g/CODE` → a small landing page with a button that opens the app (`haps://join/CODE`; the app also registers the https link). Opening it lands on the ranking tab, shows the group name and one « پیوستن » button; if signed out, the invite waits until sign-in. Pasting a whole shared message into « ورود با کد » also works (`InviteLink`).
- **Manager** (the creator; leaving hands it to the longest-standing member): rename, public ↔ private any time, new code (kills a leaked link), remove a member, delete the group.
- Limits: 50 members per group, 5 owned and 10 joined groups per user (constants at the top of `backend/src/groups.php`).
- Numbers are the same validated `study_days` the individual ranking uses (1440 min/day cap, only recent days).
- Backend: new tables `study_groups`, `study_group_members` (`backend/migrate_groups.sql` for an existing database), routes in `backend/src/groups.php`.

## Coach fixes
- The evening goal line no longer says you can still finish today's goal when the free time until 23:00 is shorter than the minutes left.
- A suggested next part is put in a real gap (and cut to fit it). Tapping it does nothing if that gap was filled in the meantime.
- A block that starts this minute is no longer called "in one minute".
- A konkoor percent outside −33..100 is rejected.

## Notifications — design step 1 (behavior unchanged)
The phone still posts only block-start reminders and the plain running-timer line. `NoticeCatalog` is the agreed list for the 24h study tracker: what may speak, which channel, whether quiet hours and the daily cap apply, and the Phoenix copy. New kinds are not scheduled. In-app coach cards stay in the app; they are not all pushed.

Three voices: **planned** (the user's block or timer — always), **coach** (unprompted — quiet 23:00–06:00, max 4/day, never during a running timer), **report** (silent, no cap, still waits out quiet hours and a running timer). If several unprompted notices are due together, only the highest priority is posted.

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
