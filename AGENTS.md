# Terroir maintenance

Read ENGINEERING_MEMORY.md and the relevant release and QA notes before editing. Check branch, HEAD, status and local work first. Keep unrelated files intact.

- Preserve the production application ID, existing signing identity, shelf journal, database and photo paths. Never commit signing material, APKs, personal addresses or diagnostic exports.
- Use the existing offline Gradle build and cached validated models when available. Run UiAuditRunner on a disposable emulator with the .qa package, always selecting its serial. Never target a personal installation for fixtures. Stop an emulator you started.
- Exercise changes through the real WebView and scanner entry points. Keep all five languages and accessibility. Separate emulator findings from physical-device observations.
- Do not log customer values, serials, EGAIS contents, request arguments, URLs, photos, exception messages or credentials. Keep report sharing user initiated.
- Record confirmed observations, hypotheses, failed attempts, tests and risks in ENGINEERING_MEMORY.md. Obtain explicit instructions before distributing, pushing or installing on a physical device.
