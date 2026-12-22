# Responsive UI regression checks

The instrumentation test runs the real Android WebView with generated sample wine and store records. The debug application ID is separate from the release ID; do not run the audit on a personal device or an active installation.

## 0.1.12 layout audit (22 December 2026)

- 17 views and states: shelf, catalog, store picker, taste filters/results, scanning/results, reference search, details, personal details, edit/add, settings, language selection, barcode/rating help and suggestions.
- All five UI languages, at 320×640, 375×700, 430×820 and 700×420 CSS pixels, plus 320×640 at 130% and 430×820 at 150% text zoom.
- 510 combinations on Android 16's WebView; synthetic long names, prices, store addresses and progress percentages.
- Baseline 0.1.11: 279 repeated geometry warnings (clipped names, overflowing prices, small buttons, progress values).
- After layout changes: 510 combinations, zero geometry warnings. The geometry audit checks page horizontal overflow, text/container overflow, visible controls and clipped content. It does not certify every device, Android version or external data provider.
- Quick follow-up: all seven navigation/modal assertions and the keyboard viewport assertion passed.
- The release keeps the same application ID, database, signing key and data permissions. Debug fixtures are not included in the release APK.

## Run locally

Build with `gradlew :app:assembleDebug :app:assembleDebugAndroidTest` (Windows: `gradlew.bat`), install the debug APK and instrumentation APK on a disposable Android emulator, and run:

```text
adb -s <emulator-serial> shell am instrument -w com.sirdimitry.terroir.qa.test/com.sirdimitry.terroir.UiAuditRunner
adb -s <emulator-serial> shell am instrument -w -e quick true com.sirdimitry.terroir.qa.test/com.sirdimitry.terroir.UiAuditRunner
```

For the wide test configurations, the emulator needs at least 700dp width and 820dp usable height; restore display overrides after testing. The quick run checks in-session navigation state, modal dismissal and a simulated reduced keyboard viewport. Test output is tagged `TerroirUIQA` in logcat.
