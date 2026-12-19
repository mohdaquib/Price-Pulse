# PricePulse module dependency graph

C02 builds on the [C01 source snapshot](architecture-current.md) from `c8fd206` on `feature/pricepulse-architecture`.

```mermaid
flowchart LR
    app[":app"] --> data[":data"]
    app --> feature[":feature:price"]
    feature -->|api| domain[":domain"]
    feature -->|api| common[":core:common"]
    data -->|api| domain
    data --> network[":core:network"]
    network --> common
```

Unlabeled arrows represent `implementation` dependencies. The [Gradle settings](../settings.gradle.kts) retain the existing project paths.

| Module | Ownership and boundary |
| --- | --- |
| [app](../app/build.gradle.kts) | Android composition root. Hosts the existing price screen and schedules the existing data worker. Brings the feature and data implementations together for Hilt. |
| [feature:price](../feature/price/build.gradle.kts) | Market and Watchlist screens, price detail and alert UI. Calls domain use cases and depends on shared UI state. Has no feature or data project dependency. Its API exposes domain models and the common base UI state. |
| [domain](../domain/build.gradle.kts) | Kotlin/JVM library targeting Java 17. Owns entities, repository and notifier contracts, and use cases. Has no project dependencies or Android SDK types. Coroutines are API because repository contracts expose `Flow` and `StateFlow`. Injection annotations are compile-only, with Android Hilt provided by consumers. |
| [data](../data/build.gradle.kts) | Implements the domain contracts, maps Finnhub DTOs and owns persistence, notifications and periodic alert checks. Its public repository implementations expose domain contracts. The network dependency is internal to data. |
| [core:network](../core/network/build.gradle.kts) | Owns Android connectivity monitoring, transport, wire DTOs and network DI. Uses the common dispatcher abstraction and has no domain dependency. |
| [core:common](../core/common/build.gradle.kts) | Shared configuration, dispatcher abstraction and base UI state. Has no project dependencies. |

The [Activity](../app/src/main/java/com/aquib/pricepulse/MainActivity.kt) still opens the same screen, and Markets and Watchlist remain tabs within that feature. The [application](../app/src/main/java/com/aquib/pricepulse/PricePulseApp.kt) still supplies the Hilt worker factory. [Data bindings](../data/src/main/java/com/aquib/pricepulse/data/di/DataModule.kt) connect domain ports to implementations. [Network providers](../core/network/src/main/java/com/aquib/pricepulse/core/network/di/NetworkModule.kt) supply transport to data. Existing packages and public contracts keep their names.

The existing market feature, domain and data modules already separated their responsibilities. Keeping these paths avoids moving packages or changing app entry points. The JVM plugin removes the domain module's Android build dependency, while app and Android libraries keep their existing AGP setup. The old empty domain manifest is inert under the JVM plugin. The worker and its scheduling stay in their current modules so the Hilt entry point and WorkManager behavior remain stable.

## Verification

- Gradle dependency reports for `:feature:price:debugCompileClasspath`, `:domain:compileClasspath`, and `:core:network:debugCompileClasspath` completed with exit code 0. The feature resolved two project dependencies, `:domain` and `:core:common`. The domain resolved zero project dependencies, and the network resolved only `:core:common`. A source search in `domain/src/main` found no Kotlin references to `android.` or `androidx.`.
- `gradlew.bat :domain:jar :app:assembleDebug :app:testDebugUnitTest :data:testDebugUnitTest :app:assembleDebugAndroidTest --offline --console=plain --continue` completed with exit code 0 in 53 seconds. Both JVM test tasks executed and succeeded. The debug app and instrumentation APK assembled. Gradle reported 177 actionable tasks, with 30 executed, 6 from cache and 141 up-to-date. Per-test counts were unavailable in the inspected output.
- The initial IDE call timed out, but the Gradle daemon recorded a successful build. The offline run above independently verified completion.
- `adb devices -l` listed zero devices. The existing instrumentation test and on-device navigation smoke checks were skipped.

