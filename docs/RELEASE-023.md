# 0.1.23 — local photographic retrieval and careful data verification

- One front-label photograph can produce a short list of possible catalogue matches. Meta PE-Core-B16-224 INT8 and PP-OCRv5 mobile Latin/East Slavic OCR run on the device; Tesseract remains an offline fallback. Image similarity is never a proof of product identity, year, price or availability. The user must choose a visual candidate and explicitly save.
- Checksum-validated barcode/GTIN identification remains the authoritative product lookup. A back label can be checked by the existing scanner; when a valid code is already available the app avoids an unnecessary second heavy OCR pass.
- Exact catalogue images are used for visual references. Query photos are never uploaded; only public catalogue references may be fetched. Local embedding cache is model- and image-keyed, bounded, and shows partial coverage rather than claiming that an unseen wine does not exist. Text and GTIN searches still use the existing full catalogues.
- A contextual vintage statement can be extracted from the label. An unconfirmed year stays empty. Existing catalogue records can suggest possible vintages with their sources, and the user may select a value. A shared retail code does not establish a vintage. There is no separate duplicate wine database.
- Manual values take precedence. Material differences between a manual value and recognised/catalogue evidence open a confirmation sheet with the actual values. Keeping the manual data does not silently replace it or claim a wrong vintage's price or rating. Reopening an already acknowledged conflict does not repeat the same question; a new discrepancy is checked.
- WineSensed HTTP 503 is shown as a temporary index/service error, not zero results. Open Food Facts HTTP 404 for an absent product is a successful zero-result lookup. Other available sources are preserved, and a user can retry.
- The model is loaded lazily, short-lived native sessions are reused for successive scans and released while idle/backgrounded. No permanent scanning service, cloud inference, or fake progress. Cancelling discards the obsolete visual request.
- Responsive shelf and form layouts keep the stored full name unchanged; compact display names, prices, long headings and multi-language controls are handled at larger font scales.

## Evidence and known limitations

A bounded local benchmark used 20 Lenta product photos (including three sparkling wines), 10 Russian Wine Guide and 10 Open Food Facts product photos. PE identified 40/40 fixed transformations of these same catalogue references; this is a synthetic retrieval control, not accuracy on arbitrary photographs. On eight visually verified independent front-photo product pairs, PE retrieved the matching product 8/8, with 7/8 passing the exploratory margin threshold. All four out-of-gallery controls abstained. No independent vintage-labelled photograph set large enough to validate exact vintage accuracy was available.

X-Wines, LWIN and WineSensed had ten metadata records each examined, but verified exact product/vintage images were unavailable under the tested conditions; visual matching for those thirty records is N/A, not a successful photo test. Real Android QA verified the selected real front-label Camiat product, code fallback on the back label, local visual candidate selection, preservation of the draft/inputs and manual-conflict confirmation. The Android PP-OCR implementation did not independently verify every back-label name or the Camiat vintage; the verified GTIN and user confirmation remain necessary.

Build inputs: -PvisualModelFile=/path/to/pe-core-model.onnx and -PocrModelDir=/path/to/ocr-models; otherwise Gradle retrieves the public pinned models and verifies sizes and SHA256. Model binaries are not committed to Git. See THIRD-PARTY-NOTICES.md.

Final QA:
- Full responsive matrix: 600 screens, five locales, six sizes/font scales, zero geometry warnings after layout corrections.
- Android source manual test: a real multi-vintage record produced 36 candidate years while the manually entered 2013 remained unchanged. Unloaded Lenta and temporarily unreachable WineSensed were explicitly marked partial in the emulator; the public WineSensed endpoint subsequently recovered on HP.
- Existing quick interaction, keyboard, update, barcode, shelf/artwork and journal regressions passed. Physical device camera/performance was not measured.
- Signed release SHA-256: a890aa9403493172c2ccb0f02d497255d6b66fb2795719f85e04dfb1db1993a7; existing Terroir signing certificate SHA-256 unchanged.
