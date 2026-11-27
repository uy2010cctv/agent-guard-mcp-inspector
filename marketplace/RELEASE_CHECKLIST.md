# Release gates

Source is prepared for CI. Unchecked items require evidence before a production-release claim.

- [ ] GitHub Actions passes static contracts, validator tests, all JUnit 5 tests, `buildPlugin` and `verifyPlugin` under JDK 21 / Gradle 8.10.2.
- [ ] Inspect Verifier reports for IDEA Community, PyCharm Community, WebStorm and GoLand 2024.2.4, including warnings. Confirm the inner installable ZIP.
- [ ] Verify Android Studio against a confirmed official installation/archive based on platform 242 or later; add its extracted directory as a Verifier target. No Android Studio compatibility claim before that report exists.
- [ ] Smoke-test each advertised IDE family, light/dark themes and 100%/200% scaling. Test highlighting, quick fixes, mouse/keyboard navigation and settings persistence.
- [ ] Test AGENTS.md, MCP JSON and nested Cursor rules, unsaved edits, stale quick fixes, empty project, excluded/symlinked directories, unreadable/oversized files, cancellation and partial inventories.
- [ ] Inspect responsiveness and memory on a large repository; confirm file-count and aggregate-size caps and partial-scope messaging.
- [ ] Confirm `AGUARD` with JetBrains; change both descriptor/checker if assigned another code. Keep commercial release-date/version stable for patch releases.
- [ ] Add the owner's real vendor email to `plugin.xml`. No mailbox is fabricated in this delivery. Verify the provided homepage and final support/privacy/EULA destinations.
- [ ] Configure annual $19/monthly $2.90, no perpetual fallback and official 30-day trial in Sales Info.
- [ ] Test no facade/license, official legacy evaluation, signed modern trial, paid key, floating ticket, expiry/revocation and license refresh. Verify Free still works after expiry and signed trial fields match actual Marketplace-issued key format.
- [ ] Test IDE registration UI in Community and commercial products with the approved product code.
- [ ] Configure signing, inspect the signed ZIP, complete payee/trader/bank onboarding and obtain eligibility confirmation; keep secrets out of source.
- [ ] Capture real screenshots, submit the ZIP for review and observe approval before recording a published listing.

A successful compiler/Verifier run prepares the artifact for submission. Product-code approval, real vendor contact, EULA, banking and Marketplace review remain external requirements.
