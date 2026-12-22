# TERROIR 🍇

[Русский](README.md) · [Download APK](https://github.com/sirdimitry/terroir/releases/latest) · Android 8+

Just before New Year I decided to build a little app to help me choose wine at **Lenta (for now)**. I like beautiful labels, but they are not a particularly reliable search engine. :) More stores may follow.

Choose a grape, style, sweetness, body, acidity, origin, producer or budget. TERROIR checks the selected store when prices and availability are known, and falls back to clearly labelled near matches when exact matches do not exist. Wines without a confirmed local price are tucked away in an expandable reference list.

- A personal, local-only wine shelf with notes, photos and ratings.
- Store-specific catalogue and prices with a last-checked timestamp; no orders or checkout.
- International wine references: X-Wines (100,646 wines, 62 countries), LWIN via Open Wine Atlas (184,842 wine records), Russian Wine Guide (5,085 records) and a separate Open Food Facts wine subset (20,378 records). Approximately 311k source records, not unique bottles.
- Local multilingual label OCR and barcode scanning. There are plenty of label scanners already, so this is a useful extra, not a revolution.
- Russian, English, French, Spanish and Italian UI; no account or dedicated server.

Download and install the signed APK from [Releases](https://github.com/sirdimitry/terroir/releases/latest). Choose a city and store under Catalogue; the first store catalogue download needs internet. Tested on Galaxy S25 Ultra and an emulator; other physical devices still need testing. Independent experimental project, not affiliated with any retailer or data provider. Prices and stock can change.

See [data sources and licences](DATA-LICENSES.md): X-Wines CC0, LWIN CC BY 4.0, Open Food Facts ODbL, Roskachestvo public API terms, WineSensed CC BY-NC-ND (optional online-only lookup), and Lenta on-device catalogue cache (no redistribution licence asserted). The app is separate from the data licences. Third-party components: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

Build using JDK 17+ (JDK 21 tested), Android SDK 36 and `./gradlew :app:assembleDebug`. No signing keys are stored in the repository. Shelf, photos and notes stay on the device; external text/barcode lookup sends the query, not your personal shelf or label image.

Author: [sirdimitry](https://github.com/sirdimitry).
