# 0.1.16: reliability and app update checks

- Foreground lifecycle check: first process launch, then after at least an hour upon returning to the app. No polling service, no automatic APK install. Stable GitHub release links and uploaded APK validated; normal public release URL is a fallback if the API is unavailable.
- Per-tab navigation snapshots retain form drafts, inputs, cached catalog results, scanner progress and scroll positions during the running session. Changes of selected store invalidate old store results. Existing refreshes keep the selected store until a replacement is ready.
- A local atomic shelf transaction saves the bottle and only pending metadata jobs. Failed work retains an error and retry time. Re-entry and a validated network transition trigger retries with increasing delay; completed or obsolete jobs disappear. Replaying a receipt or a matching wine never inserts a duplicate. Different confirmed vintage/size/GTIN remains distinct. Image cache uses a stable URL hash.
- Catalog price fills personal price only when empty. Reference lookup fills missing fields without overwriting entered values; variant and vintage conflicts cannot silently assign a different identifier. The scanner compares distinct checksum-valid product codes while collapsing equivalent padded GTINs; a human selects if more than one GTIN remains.

Official architecture references: [Android offline-first](https://developer.android.com/topic/architecture/data-layer/offline-first), [activity lifecycle](https://developer.android.com/guide/components/activities/activity-lifecycle), [network state callbacks](https://developer.android.com/develop/connectivity/network-ops/reading-network-state), [GitHub Releases API](https://docs.github.com/en/rest/releases/releases).

Tested with the isolated Android emulator. A physical phone camera, network reconnection and installation should still be confirmed on-device; the user was away and requested no phone installation.
