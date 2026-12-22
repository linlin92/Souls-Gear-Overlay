# SOULS Gear Preset Overlay — rules for Claude Code

Personal, offline, strictly read-only Android overlay app for SOULS (by Habby).
Kotlin + Jetpack Compose + Material 3.

## Hard limits (never break these)
- NO Accessibility Service.
- NO tap/gesture injection (no dispatchGesture, no input injection).
- NO root.
- NO network or telemetry calls: do not request the INTERNET permission; all OCR runs on-device.
- NO hardcoded secrets, keys, or tokens.
- Never silently overwrite mapped gear data; map changes need explicit user confirmation.

## Code discipline
- Keep code clean, modular, minimal, and testable. Reuse existing code; make the smallest change that fully solves the task.
- Put pure logic (OCR text parsing, compact tag formatting, preset matching, grid drift detection) in plain Kotlin classes with no Android dependencies so they run as JVM unit tests.
- Include JVM unit tests for OCR stat parsing, compact tag formatting, preset matching, and grid drift detection.
- Run focused checks first; stop repeated failures and diagnose instead of retrying blindly.
- Commit and push to the working branch as you go.

## Build
- `./gradlew testDebugUnitTest assembleDebug` must pass cleanly in GitHub Actions (workflow `.github/workflows/android-apk.yml`, which builds and uploads the debug APK).
- Keep `gradlew` committed and executable.
