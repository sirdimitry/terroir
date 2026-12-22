# 0.1.18: installed version and manual update check

Settings displays a small, localized App version row directly below the GitHub author link, using Android's package metadata for the installed build rather than a hard-coded UI value. Russian, English, French, Spanish and Italian labels are included.

The new Check for updates button bypasses the hourly automatic interval while sharing any already-running GitHub request. The button is disabled with an indeterminate activity indicator while checking; it reports the confirmed latest installed version, an available stable release with a GitHub link, or an explicit network/check failure. No fake percentage, automatic download, installation or background polling. Existing foreground update notices remain in place.

Android WebView quick regression: PASS for actual package version in all five locales, manual force/coalescing, current/offline/available states, release link and banner, plus prior shelf, barcode, navigation, keyboard and journal checks.
