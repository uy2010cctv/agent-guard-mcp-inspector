# Official-source record · 2026-11-27

FactReach doctor ran; its web-search health check returned no usable results. FactReach/Jina reading the licensing documentation failed with DNS resolution. The available web tool successfully searched and opened the official pages below. No browser session, platform login or external write was performed.

## Verified facts

- A Freemium descriptor uses `optional=true`; commercial product codes must be agreed with JetBrains. There is no descriptor attribute that establishes this project's price or 30-day trial. [Descriptor](https://plugins.jetbrains.com/docs/intellij/plugin-configuration-file.html).
- Trial duration is configurable in Sales Info, with 30 days among the supported choices. [Official announcement](https://blog.jetbrains.com/platform/2024/06/flexible-trial-periods-now-available-for-plugins-on-jetbrains-marketplace/).
- The IDE manages Marketplace licensing; an uninitialized facade must not be interpreted as an established license. Official checks use confirmation stamps and JetBrains certificate roots. [Licensing guide](https://plugins.jetbrains.com/docs/marketplace/add-marketplace-license-verification-calls-to-the-plugin-code.html).
- The pinned 242-era sample documents legacy `eval:` stamps and signed key/ticket verification. The current sample no longer accepts the legacy evaluation marker, so the adapter retains it for the 242 baseline and supports signed modern keys. This is protocol implementation evidence, not proof of a real trial activation. [242 sample](https://github.com/JetBrains/marketplace-makemecoffee-plugin/blob/51b4a4b086d3bd87d81520f02012a02a957a9058/src/main/java/com/company/license/CheckLicense.java), [current sample](https://github.com/JetBrains/marketplace-makemecoffee-plugin/blob/master/src/main/java/com/company/license/CheckLicense.java).
- The documented standard commission is 15%. The Developer Agreement separately describes a standard 85% developer share, USD/EUR settlement and accrued-payment terms. Two official documents corroborate the standard share; they do not establish this vendor's banking eligibility. [Fees](https://plugins.jetbrains.com/docs/marketplace/revenue-sharing-and-fees.html), [Agreement](https://www.jetbrains.com/legal/docs/plugins_site/developer-agreement/).
- Vendor/trader and banking onboarding precede commercial sales configuration. [Vendor profile](https://plugins.jetbrains.com/docs/marketplace/organizations.html), [release process](https://plugins.jetbrains.com/docs/marketplace/release-plugin.html).

## Engineering inferences

A platform-only dependency avoids requiring Ultimate modules. It does not prove compatibility with every IDE build. Pinned CI Verifier targets and real IDE smoke tests remain necessary. [Gradle 2.2.1 extension source](https://github.com/JetBrains/intellij-platform-gradle-plugin/blob/2.2.1/src/main/kotlin/org/jetbrains/intellij/platform/gradle/extensions/IntelliJPlatformExtension.kt), [Verifier task source](https://github.com/JetBrains/intellij-platform-gradle-plugin/blob/2.2.1/src/main/kotlin/org/jetbrains/intellij/platform/gradle/tasks/VerifyPluginTask.kt).

## Unverified external state

No JetBrains vendor registration, approved AGUARD product code, real contact mailbox, bank eligibility, account receipt, public listing, Actions run, installation, active trial or paid entitlement was observed. The supplied homepage could not be opened by the web tool. The requested 94.5 score and 91% user claim were not independently researched and are not used as store claims.

Only the public root certificates from JetBrains' Apache-2.0 sample are bundled, in `src/main/resources/licensing/jetbrains-roots.pem`. No private key is present. See `THIRD_PARTY_NOTICES.md`.
