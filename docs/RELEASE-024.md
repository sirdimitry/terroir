# 0.1.24 — catalogue packshots on the shelf

- Exact Lenta SKU images are displayed on the shelf and in the saved bottle details immediately, while transparent artwork is processed separately. The existing cached JPEG is preferred; a verified original CDN image remains the fallback if the cutout is unavailable or corrupt. Existing entries are retried once under the corrected recovery policy.
- The original packshot is cached locally when the public image is reachable, including when cutout extraction fails. Manual front-label photos and conflicting vintage identities remain protected. No catalogue photographs are bundled in the release.
- Regression: Android emulator 0.1.24, actual public AFRIKAA PARK SKU 630980 image. Verified the full packshot and white-cache crop, exact SKU recovery, visible shelf and detail fallback with real decoded pixels, wrong SKU/year rejection, corrupt cutout, existing journal and scanner/keyboard/update tests. No physical-phone update was performed; exact recovery on the user's existing row remains to be checked by the user.
- APK SHA-256: 8dde28b477748d467f12a7f8e0bc01a49451031bee281ddb2a01c1bbfca5be3c. Signing certificate unchanged.
