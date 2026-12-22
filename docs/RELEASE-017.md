# 0.1.17: quiet, truthful interaction feedback

- Refined touch feedback (no rounded-corner redesign), an unobtrusive search affordance, and a short sage highlight after a bottle has truly been committed.
- The shelf success check is displayed only after the native, atomic journal returns a valid receipt and the matching bottle exists. Validation errors and failed writes retain the form; a duplicate shows information, never a success check.
- Catalog and shelf refresh actions expose real busy, success and error states; requests use the existing native progress and cache. No fake percentage, artificial delay or additional polling.
- Reduced-motion preference and Android/WebView system reduced motion still apply. The existing stable GitHub update banner is unchanged.
- The five-language layout uses existing translated messages; feedback icons are decorative.

Quick Android WebView regression: PASS (confirmed commit, failed save, duplicate, refresh feedback, update banner, navigation, keyboard, durable journal, barcode and autofill).
