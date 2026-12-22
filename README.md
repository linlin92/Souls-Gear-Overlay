# SOULS Gear Preset Overlay

Personal, offline, **read-only** Android overlay for SOULS (Habby). It records the substats of your gear grid, lets you group pieces into your own named presets, and draws compact tags / green preset highlights on top of the game. No accessibility service, no tap injection, no root, no network (`INTERNET` is not requested; OCR is on-device ML Kit).

## Install
1. Download the `souls-gear-overlay-debug-apk` artifact from the latest GitHub Actions run (workflow *Android APK*), unzip it, and sideload `app-debug.apk` (Android 10–15).
2. Open **Souls Gear Overlay**.

## Permissions
1. **Grant overlay permission** → enable "Display over other apps".
2. (Android 13+) allow notifications so the foreground-service notification (with a *Stop* button) shows.
3. Tap **Start overlay** and accept the **screen capture** prompt. Frames are grabbed only when you press Capture/Scan, then discarded.

## Calibrate
Open SOULS to the Equipment Inventory, then tap **⚙** in the pill bar:
- **Gear grid 5×4** (green): drag to move, drag the corner handle to resize until the grid lines match the visible tiles.
- **Substat OCR box** (blue): cover the area where a piece's substats are shown.
- **Save**. Values are stored as screen fractions, so they work on any resolution.

## Map gear
1. Create presets in the app (blank at first; rename/delete any time).
2. In the overlay tap **Start Mapping**. A cell is highlighted (amber); use ◀ ▶ to pick the cell.
3. In the game, open that piece's substat pane, then tap **Capture**. Substats are parsed and a 2-stat tag (e.g. `CRIT·DMG`) is saved; selection advances.
4. In the app, pick a preset and tap the cells that belong to it. Those pieces glow emerald with `★ TAG` in the overlay; **All Tags** shows grey tags on the rest.

## Verify / grid drift
Turn Mapping off and press **Scan** with a piece's pane open. A match shows a green check; a mismatch shows an amber **Grid Shifted – Expected X, saw Y** banner. The map only changes if you press **Update Map**.

## Build
`./gradlew testDebugUnitTest assembleDebug` (JDK 17). Pure logic (parser, tags, preset matching, drift, geometry) lives in `app/src/main/kotlin/com/souls/gear/core` and is covered by JVM tests.
