# 0.1.25 — Adaptive shelf density

10 slots: 2 bottles per row; 20: 3; 30: 4; 50: 5. All automatically scales from 2 to 5 columns based on the displayed collection size. The bottle image, placeholder, caption and price scale together; actual bottle data, exact catalogue photos, notes and prices are unchanged.

Android emulator QA: 150 density combinations (five capacity modes, five languages, six screen/font configurations), including width 320dp, enlarged text, 52 populated bottles, long names and large prices. All passed; visually verified five columns at actual 320dp. Existing update, shelf photo fallback, journal, scanner and keyboard checks passed. Samsung not updated automatically. APK SHA-256 9e045ae1cc4228a4a2852915a53fad0938a46fef6611e69d8f0182c030e71431. Signing certificate unchanged.
