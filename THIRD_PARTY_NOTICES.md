# Third-party notices

JetBrains licensing public root certificates and the licensing protocol design originate from JetBrains' Marketplace example, copyright JetBrains s.r.o., licensed under Apache License 2.0:
https://github.com/JetBrains/marketplace-makemecoffee-plugin

Source revision for the 242-era evaluation protocol:
51b4a4b086d3bd87d81520f02012a02a957a9058

Certificate resource: `src/main/resources/licensing/jetbrains-roots.pem`.
The Kotlin adapter is an independent implementation of the documented protocol. No JetBrains private key or trial key is included. Apache License 2.0 is available at https://www.apache.org/licenses/LICENSE-2.0 . A copy is bundled as `src/main/resources/licensing/APACHE-2.0.txt`.

Gradle, Kotlin, JUnit and IntelliJ SDK dependencies are resolved by the build from their configured repositories and retain their own licenses. Marketplace product and IDE names are their respective owners' trademarks.
