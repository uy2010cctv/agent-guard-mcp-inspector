# Agent Guard Implementation Plan

**Goal:** Ship a platform-only Freemium IntelliJ plugin with offline audit engines and a reproducible CI release gate.

**Architecture:** Immutable reports contain positions and safe messages, never source snippets. Pure Kotlin parsing, scanning, token analysis and drift detection feed cancellable IDE background tasks. All Pro entry points check Marketplace entitlement at use time.

**Tech Stack:** Kotlin 2.0.21, JDK 21, Gradle 8.10.2, IntelliJ Platform Gradle Plugin 2.2.1, Platform 242, JUnit 5, Python standard library.

- [x] Write shared security vectors and JUnit contracts before engine sources. Kotlin execution is deferred because this host has no JDK; record that limitation explicitly.
- [x] Run the initial Python inventory contract and observe missing implementation failures.
- [x] Implement strict JSON parsing preserving duplicate keys and source offsets; shared regex rules; security, token, drift and redacted export engines.
- [x] Implement reflection-safe Marketplace checks with trusted certificate verification; Free on absent, invalid or expired entitlement.
- [x] Build native Swing ToolWindow, inspection/quick fixes, status widget, settings, discovery, audit/export/template actions. Use background tasks, size caps, cancellation and disposable listeners.
- [x] Configure pinned Gradle, platform-only descriptor and CI test/package/Verifier gates. Upload installable ZIP only on success.
- [x] Write Marketplace, payment-onboarding, privacy, validation and source records; do not claim an assigned product code, verified payee, published listing or observed IDE compatibility.
- [x] Run static contracts and adversarial validator self-tests, then inspect every delivery requirement and record remaining live checks.

All writes stay in this project directory. No outer board, ledger, shared-memory, repository metadata or system toolchain changes are authorized. No local Gradle build, JUnit execution or IDE acceptance is claimed.
