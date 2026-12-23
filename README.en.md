<p align="center"><img src="docs/branding/terroir-banner.png" width="100%" alt="TERROIR — A personal wine collection"></p>

[Русский](README.md) · [Download APK](https://github.com/sirdimitry/terroir/releases/latest) · Android 8+

## Why TERROIR?

<p><img align="left" src="docs/branding/terroir-initial-balanced.png" width="54" height="47" alt="T"><strong>erroir</strong> is a French wine term for the character of a wine and the place it comes from. Soil, climate, terrain, the natural environment and local winemaking traditions all contribute to that character. It is not simply a geographical label or a grape variety. <a href="https://www.oiv.int/index.php/node/3362">OIV definition</a>.</p>

We considered a few names at the beginning:

| Name | Meaning |
|---|---|
| **Terroir** | A wine's character, linked to the place it comes from. |
| **Cuvée** | A particular batch or blend of wine. Short and elegant. |
| **Millésime** | The vintage, or grape harvest year. A lovely name for a vintage collection. |
| **Cave Privée** | A private wine cellar. Perfect for a personal shelf. |
| **Vinea** | Latin for a vine or vineyard. |

And, of course, there is already **Vivino**. :)

We settled on **TERROIR** because the app is more than a shelf of bottles: it helps you discover a wine's grape, origin, style and characteristics and compare them with your own taste. The name is not tied to just one shop or country, leaving room to grow. And the letter T happens to look rather good with a grapevine wrapped around it. :)

Just before New Year I decided to build a little app to help me choose wine at **Lenta (for now)**. I like beautiful labels, but they are not a particularly reliable search engine. :) More stores may follow.

Choose a grape, style, sweetness, body, acidity, origin, producer or budget. TERROIR checks the selected store when prices and availability are known, and falls back to clearly labelled near matches when exact matches do not exist. Wines without a confirmed local price are tucked away in an expandable reference list.

- A personal, local-only wine shelf with notes, photos and ratings.
- Store-specific still and sparkling wine catalogue and prices with a last-checked timestamp; no orders or checkout.
- International wine references: X-Wines (100,646 wines, 62 countries), LWIN via Open Wine Atlas (184,842 wine records), Russian Wine Guide (5,085 records) and a separate Open Food Facts wine subset (20,378 records). Approximately 311k source records, not unique bottles.
- Live EAN/UPC barcode scanning and GTIN extraction from GS1 Data Matrix and QR codes. The camera closes automatically on a valid product code; frames are not saved. Experimental local multilingual label OCR is available in Settings, off by default. The Verified by GS1 button opens the official free browser lookup (30 queries per 24 hours; no public API).
- Russian, English, French, Spanish and Italian UI; no account or dedicated server.

## Screenshots

<p align="center">
  <a href="docs/screenshots/shelf.jpg"><img src="docs/screenshots/shelf.jpg" width="23%" alt="My shelf"></a>
  <a href="docs/screenshots/catalog.jpg"><img src="docs/screenshots/catalog.jpg" width="23%" alt="Lenta catalogue"></a>
  <a href="docs/screenshots/selection.jpg"><img src="docs/screenshots/selection.jpg" width="23%" alt="Wine selection"></a>
  <a href="docs/screenshots/scanner.jpg"><img src="docs/screenshots/scanner.jpg" width="23%" alt="Label scanner"></a>
</p>

<p align="center"><sub>My shelf · Catalogue · Selection · Scanner. Select a screenshot to view it at full size.</sub></p>

Download and install the signed APK from [Releases](https://github.com/sirdimitry/terroir/releases/latest). Choose a city and store under Catalogue; the first store catalogue download needs internet. Tested on Galaxy S25 Ultra and an emulator; other physical devices still need testing. Independent experimental project, not affiliated with any retailer or data provider. Prices and stock can change.

See [data sources and licences](DATA-LICENSES.md): X-Wines CC0, LWIN CC BY 4.0, Open Food Facts ODbL, Roskachestvo public API terms, WineSensed CC BY-NC-ND (optional online-only lookup), and Lenta on-device catalogue cache (no redistribution licence asserted). The app is separate from the data licences. Third-party components: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

Build using JDK 17+ (JDK 21 tested), Android SDK 36 and `./gradlew :app:assembleDebug`. No signing keys are stored in the repository. Shelf, photos and notes stay on the device; external text/barcode lookup sends the query, not your personal shelf or label image. Made for my beloved wife. :)))

Author: [sirdimitry](https://github.com/sirdimitry).

P.S. The interface already speaks five languages: Russian, English, French, Spanish and Italian. Who knows? After Lenta, perhaps I’ll take on the global market. :)

### On-device label search

Local PE-Core and PP-OCRv5 models suggest possible catalogue matches without sending your photographs to a server. You confirm the wine and vintage; Terroir asks before retaining a manual value that differs materially from reference data. The visual index is built incrementally and explicitly reports incomplete coverage. Barcode and manual entry remain available.

[Version 0.1.23 details](docs/RELEASE-023.md).
