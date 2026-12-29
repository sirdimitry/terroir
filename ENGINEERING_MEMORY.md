# Terroir engineering memory

## 2026-12-29 · 0.1.27 (28) · base ec24673

### Evidence and scope

- Reported on Samsung SM-S938B with CAMERA granted and 0.1.26 (27). The normal photo path saved an alcohol-free Airen sparkling bottle. A curved/slightly blurred retail EAN in live preview appeared unresponsive. No phone was accessed for reproduction.
- The previous confirm logic discarded every vote on a blank frame. The supplied harness accepted 111 and missed 101011011 and 110110110. This is a confirmed logic defect. Continuous autofocus, specific sensor timing and quality on the Samsung remain hypotheses. No EAN or SKU was inferred from the wine name.
- Reviewed 11f1bd4, 11031f6, docs/UI-QA.md and recent release notes. Keep the 3-frame threshold, EGAIS isolation, GS1 AI 01 extraction, offline crosswalk and multi-code chooser. No new catalogue, schema or personal data migration.
- Filter limit 0 was explicitly rejected. The corrected numeric filter accepts 0 and decimal comma, excluding missing or nonnumeric data. UI comparisons distinguish numeric zero from missing. The existing contextual ABV parser already accepts 0.0% Vol. Barcode detection has no alcohol gate.

### Implementation

- One vote per independent callback, at least three within six frames and 3 s. Conflicting positive reads remove incompatible votes. Cancellation, pause, surface loss, retry and worker errors discard history. Decoder samples horizontal and vertical luminance strips at nine positions plus up to six 2D crops. The 180 ms budget is checked between ZXing operations, not a hard interruption of a running decode. No stored camera frames. A missing callback times out after 1.8 s. Three consecutive failures release the camera. Manual retry reopens it.
- Both live entry points return to their existing barcode input or photo capture. The 4.5 s hint, periodic focus and explicit alternatives address silent waits.
- Private 512 KiB JSONL log, oldest records evicted in batches. The 24 h cutoff is enforced on startup, subsequent writes, preview and export. While the app is stopped physical cleanup waits for next use. The camera aggregates up to 20 frames. Stack locations include app class and line only. Arguments, free text, photo contents, addresses, tokens, URLs and product/serial values are outside the log schema.
- Settings stores the optional email and editable description in separate local preferences. The report time is editable. Description is intentionally included in the ZIP and email. Direct share exposes only the ZIP. A read-only URI grant is restricted to generated ZIPs, expires on access after 24 h, with at most three retained after export. Local deletion cannot retract copies already saved or sent elsewhere. No background submission. The system chooser controls available targets.
- Use the existing JDK 21, API 36 and Gradle wrapper offline. All four models were cached. Production signing uses the local DPAPI-protected credential and existing PKCS12 only. Verification compares the signer with 0.1.26.

### Verification notes

- Initial unprivileged ADB startup failed. An authorized host run and dedicated API 36 emulator on port 5584 worked. Old MarketAudit still required readFrame. The first instrumentation compilation caught that removed entry point. Restored a wrapper over the shared decoder.
- Offline debug, instrumentation and release builds passed. UiAuditRunner quick passed on the isolated .qa app, including the updated stability sequences, duplicates, conflicts, session and time expiry, malformed input, blurred/rotated/partially cut EAN, EGAIS, UPC-E, multi-code and catalogue lookup. Scanner launched via the actual WebView button, injected recovery errors, retry and manual return. The injected errors test recovery logic, not a hardware failure.
- Also passed zero ABV form and parser, DB filter in a rolled-back transaction, five-language report entry, draft reopening, retention, compaction, privacy, ZIP, no recipient in direct share, read grant, traversal rejection and mail intent construction. Existing quick catalogue, shelf density, journal, guide, seven navigation checks and keyboard checks passed.

- The first report preview test received catalogue fixtures because ui-audit.js replaces call(). Isolated the entry test from that script and used the actual Settings page. Preview, landscape, portrait and native Android Sharesheet passed. The chooser was dismissed without sending. Draft restoration passed after force-stop. Run UiAuditRunner with -e report entry then -e report restore. The full UI matrix passed 660 cases with zero geometry warnings.
- Release APK Terroir-0.1.27.apk SHA-256 e3c6b6a1e0c703fc038186a3ba30a88b0bb9d144b39e70a399ba974af4a7d7b5. Verified package com.sirdimitry.terroir, version 0.1.27 (28), same signing certificate as 0.1.26.
- Remaining checks require the physical curved label, actual camera focus and lighting on the Samsung and optional user-selected mail/Telegram clients. No recipient is bundled. No actual delivery, document-provider save, physical installation, publication or remote push was performed.

### Independent post-build verification
- 16 assertions on actual ScanWindow and WineCodes (extracted unchanged BottleReader.remember): all PASS, including original missed-frame sequences, single-frame rejection, eight invalid-checksum cases, duplicate callback, three distinct frames, conflict reset and expiry. No physical input was fabricated.
- APK version 0.1.27 (28), SHA-256 verified against build receipt; signing cert SHA-256 matches 0.1.26. Explicitly approved in-place install on Samsung completed; original firstInstallTime unchanged and CAMERA granted. No uninstall, no data reset. Physical curved-label capture and mail-client delivery remain for user testing. No recipient address is in Git or the APK.