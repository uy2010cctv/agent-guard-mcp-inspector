# Agent Guard & MCP Inspector

Offline AI Agent configuration linting for JetBrains IDEs. Kotlin, JDK 21, Gradle 8.10.2, IntelliJ Platform Gradle Plugin 2.2.1. Plugin ID: `com.xiatree.agentguard`.

**Delivery status:** source and offline structural contracts are delivered. This host has no JDK/Gradle: JVM compilation, JUnit execution, Plugin Verifier and IDE UX acceptance have **not** run. A static pass is not evidence of a successful Kotlin build.

## Build a ZIP with GitHub Actions

1. Create a GitHub repository whose **root is this directory**, including `.github/`. Do not upload the surrounding workspace. Push the complete directory contents.
2. Open **Actions → Build and verify Agent Guard**. The workflow runs static contracts and validator regression tests, installs Temurin JDK 21 and Gradle 8.10.2, then runs:

   ```sh
   gradle --no-daemon --stacktrace test buildPlugin verifyPlugin
   ```

3. A successful workflow uploads `agent-guard-marketplace-zip`, containing `build/distributions/*.zip`. This outer Actions artifact contains the actual installable plugin ZIP; unpack the artifact once, then install/upload the inner ZIP. Test and compatibility evidence is a separate artifact. No ZIP is uploaded after a failed release gate.
4. Download and inspect verification reports. Install the plugin ZIP via **Settings → Plugins → gear → Install Plugin from Disk**. Complete [the acceptance/release checklist](marketplace/RELEASE_CHECKLIST.md), configure the approved product code, real vendor email, pricing and trial, then submit to Marketplace review. Successful compilation alone does not make an unreviewed commercial plugin publicly listed.

The CI does not publish automatically and needs no Marketplace secrets to test/package/verify. The workflow expects the repository root layout above; this is intentional for a standalone product repository.

## Local development on a JDK host

```sh
python3 -B scripts/static_verify.py
python3 -B -m unittest discover -s scripts -p 'test_static_verify.py' -v
# With JDK 21 and Gradle 8.10.2 on PATH:
./gradlew test buildPlugin verifyPlugin
./gradlew runIde
```

`gradlew` and `gradlew.bat` are transparent source-only launchers for the installed Gradle. They do not claim to be a binary Gradle Wrapper and do not download a hidden runtime. GitHub Actions provisions the exact Gradle release. To adopt the official wrapper on a JDK host, run `gradle wrapper --gradle-version 8.10.2 --distribution-type bin`, commit the generated wrapper scripts/JAR/properties, and retain the version pin. No fake or empty wrapper JAR is included.

For signing, supply `CERTIFICATE_CHAIN`, `PRIVATE_KEY` and `PRIVATE_KEY_PASSWORD` through secure environment configuration and run `gradle signPlugin`. Publish an approved new version with `JETBRAINS_MARKETPLACE_TOKEN` and `gradle publishPlugin`. Initial commercial onboarding and initial upload are described in [Marketplace listing](marketplace/MARKETPLACE_LISTING.md).

## What users can do

| Capability | Free | Pro / official trial |
| --- | --- | --- |
| Current-file security inspection and credential quick fix | Yes | Yes |
| Agent/MCP tree and multilingual token inventory | Yes | Yes |
| Whole repository security and directory-scoped rule drift | No | Yes |
| Custom sensitive terms/rule selection, per-file/repository token threshold | No | Yes |
| Fresh Markdown/JSON audit export with redaction | No | Yes |
| Initialize missing safety templates | No | Yes |

Open **View → Tool Windows → Agent Guard** or **Tools → Audit Agent Configurations**. Free scans the selected Agent/MCP file; the file tree and estimated token inventory still cover discovered configuration files. Double-click a file/finding, or press Enter, to navigate to its location. Use **Rules** for Pro options, **License** for the IDE's official activation dialog, and **Markdown/JSON** to audit and export. Settings persist in IDE application settings. Pro policies can enable/disable individual built-in security, drift and token rules; exported reports state when rules are disabled. Custom terms are literal text, not arbitrary regular expressions; avoid putting actual credentials in settings.

Recognized files: `AGENTS.md`, `CLAUDE.md`, `.cursorrules`, `.cursor/rules/*.mdc` (including nested rules), `SKILL.md`, `mcp.json`, `.mcp.json`, `claude_desktop_config.json`. JSON is strict RFC 8259; JSONC extensions are intentionally not accepted. This plugin inventories files inside the opened project; it does not read global desktop-client config directories outside the project.

## Architecture and safety boundaries

- `model/`: immutable engine input, finding, token and report data; reports never retain source snippets.
- `engine/StrictJson.kt`: strict parser with preserved duplicate decoded keys and UTF-16 source locations. No external JSON dependency.
- `engine/SecretAndMcpScanner.kt`: provider/generic credential patterns, empty environment references, command/flag review, remote endpoint TLS and duplicate server/tool names. Matches are risk signals, not proof of exploitation.
- `engine/TokenBudgetAnalyzer.kt`: Unicode code-point weights: CJK 1.5, English alphanumeric 1/3.8, fenced/indented code 1/2.8, other non-space 0.8. It includes Japanese/Korean and supplementary Han. These are deterministic estimates, not exact model tokenization or billing counts. The inventory total is a sum of file estimates, not proof that an Agent loads every file together.
- `engine/RuleDriftDetector.kt`: explicit package-manager/test-command mismatch and selected safety-prohibition omissions within the same directory scope. Nested independent scopes are separate. It does not understand every instruction or resolve parent overrides semantically.
- `engine/ReportExporter.kt`: only findings/positions/estimates; masks recognized credential values again in paths, messages, notes and report fields. Arbitrary unlabelled secrets cannot be identified with certainty; raw source is excluded entirely.
- `licensing/`: public `LicensingFacade` access through reflection, JetBrains-root-anchored key/ticket signature checks, legacy official evaluation expiry, and Free fallback on unknown/unavailable state. The IDE owns refresh/activation. No local trial counter, environment override, fabricated license or network license backend.
- `ide/`: cancellable background repository scan, debounced status update, native theme-aware Swing controls, persistent settings and safe initialization that preserves existing files.

Traversal skips symlinks, IDE-excluded directories and common generated/dependency directories. Limits: 100,000 visited nodes, 2,000 configurations, 2 MB on-disk files, 20 MB aggregate source and 2,000,000 UTF-16 characters and 1,000 findings per file scan. Partial results and skipped files are reported. A canceled scan is not a completed report. Huge editor buffers get a size-limit indicator.

Only `com.intellij.modules.platform` is declared. Community and commercial IDEs are architectural targets. CI schedules Verifier for IDEA Community, PyCharm Community, WebStorm and GoLand 2024.2.4; Android Studio is a manual verification target in the checklist. No claim of all-version/all-product compatibility is made without reports.

## Verification layers

`python3 -B scripts/static_verify.py` is dependency-free and read-only. It validates the supported descriptor schema, extension/action identity and class references, packages, lexical Kotlin delimiters including interpolations, icons, version/build/CI pins, entitlement gates, pinned PEM parsing and shared security vectors. It is **not** a compiler, complete IntelliJ schema interpreter, Java bytecode linker, Kotlin runtime test or Plugin Verifier.

JUnit 5 tests consume the same regex resources and JSON security vectors, and test token/drift/export/license boundaries without network dependencies. See [validation record](docs/VALIDATION.md) and [source verification](raw/OFFICIAL_SOURCE_VERIFICATION.md).

## Privacy

All configuration analysis runs locally. The plugin does not execute configured MCP commands, resolve environment variables, send configuration content, collect telemetry or contact model providers. The IDE's existing Marketplace licensing may use its own network connection under JetBrains' policies. Exports are written only to the user-selected local destination. No private keys or credentials are bundled.

<!-- apify-oss-referral:start -->
---

## Cloud Scraping & AI Agent Data Tools (LichenAgent · Apify)

Need reliable zero-cookie web data for AI agents, n8n, or market research? Try our **19 live Pay-Per-Event Actors on [Apify Cloud](https://apify.com/flowery_bluebird_jay?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector)** (starts at **$1.50 / 1,000 items**, free preview included, MCP-ready):

- **China E-Commerce & Social (Zero Cookies):** [1688 Wholesale & Factories](https://apify.com/flowery_bluebird_jay/cn-1688-wholesale-supplier-scraper?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector) · [Taobao & Tmall](https://apify.com/flowery_bluebird_jay/cn-taobao-tmall-product-scraper?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector) · [Xiaohongshu / RedNote](https://apify.com/flowery_bluebird_jay/cn-xiaohongshu-rednote-scraper?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector) · [Douyin Search & Comments](https://apify.com/flowery_bluebird_jay/cn-douyin-search-comments-scraper?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector) · [Douyin AI Subtitles SRT/VTT](https://apify.com/flowery_bluebird_jay/douyin-ai-transcript-subtitles?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector)
- **Global B2B & GovCon:** [SAM.gov Federal Contracts & RFPs](https://apify.com/flowery_bluebird_jay/sam-gov-contracts-scraper?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector) · [Browse all 19 Live Actors](https://apify.com/flowery_bluebird_jay?utm_source=github&utm_medium=oss_readme&utm_campaign=apify_oss_agent-guard-mcp-inspector)
- **Claude / Cursor / Windsurf MCP Server (MIT, zero deps):** [uy2010cctv/apify-cn-data-mcp](https://github.com/uy2010cctv/apify-cn-data-mcp) · **Portal:** [lichenagent.com](https://lichenagent.com/)
<!-- apify-oss-referral:end -->
