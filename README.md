# Haps (هاپس)

Offline-first Persian (RTL, Jalali) daily planner for Android — Kotlin, Jetpack Compose, Material 3, Room.
Package: `com.haps.app` · minSdk 26 · v0.1.0

## Build
The APK is built by GitHub Actions (`.github/workflows/android.yml`): unit tests → `assembleDebug` → artifact `haps-debug-apk`.
Nothing needs to be installed locally. Download the APK from the workflow run's *Artifacts* section.

## Progress rule
Daily progress = completed ÷ total activities (skipped stay in the total; empty day = 0%).
