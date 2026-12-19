# Performance baseline

C01 on `feature/pricepulse-architecture` at `c35b9e3`. This is a scenario inventory for the current app. Runtime measurements and performance targets are pending. Source constants and Gradle results describe configuration and verification, respectively.

## Scenario inventory

| Scenario | Run conditions | Capture |
| --- | --- | --- |
| Cold startup, empty cache | Clear app data on a disposable install. Launch online with the notification permission state recorded. | Time to loading UI and first populated frame, REST batch duration, request count and failures. |
| Cache-first launch and recovery | Seed the cache via a successful quote load. Relaunch offline, restore connectivity and relaunch or use the existing refresh entry point where available. Also run with no cache while offline. | Time to cached rows and fresh rows, stale indicator and cache age, empty-cache error and recovery behavior. |
| Feed start, steady state and stop | Start the feed for the configured symbol set, run at a fixed input rate, then stop. Use an approved live configuration or a deterministic local fixture when available. | Start to connection and first mapped/rendered update, input/processed/rendered counts, socket close and pending work after Stop. |
| Burst with a slow consumer | Replay timestamped single- and multi-trade frames at recorded burst rates and durations, with controlled collector delay where a harness is available. | Frame and trade counts at ingress and mapping, ordering, dropped or skipped trades, end-to-end lag and peak pending work or heap. |
| Reconnect and lifecycle | While streaming, disconnect and restore the network, switch available networks, background and resume, rotate, and rapidly stop/start. | Retry count and delay, recovery to first tick, duplicate subscriptions, stale callbacks, sockets remaining after teardown and unexpected background activity. |
| Compose list and detail | Scroll Markets and Watchlist with the feed active, then open the chart and synthetic order book and switch tabs. Repeat using the same replay profile. | Frame timing percentiles and missed frames, main-thread CPU, allocation rate and retained heap, flash behavior and detail collection after tab switch. |
| Persistence and alert delivery | Exercise watchlist changes and quote cache reload across process death. Trigger alerts through foreground ticks and periodic worker, with notification permission granted and denied. | Read/write duration, restore result, notification and removal counts, duplicate or missed deliveries, and worker outcome on REST failure. |

Record commit, build variant, device model and API, display refresh rate, network and permission states, symbol count, cache state, fixture or feed provenance, rate and run count. Keep startup and steady-state runs distinct. Capture timestamps at ingress, mapping and render to distinguish producer delay from UI delay. Record the sample count alongside percentiles and keep sanitized trace artifacts. Use the same device and replay input when comparing changes. A debug run can validate behavior. Comparative frame and allocation measurements should use a consistent release-like build and trace setup.

The [socket](../core/network/src/main/java/com/aquib/pricepulse/core/network/datasource/WebSocketDataSource.kt) sets 64 extra SharedFlow slots and a 30-second ping. The [ViewModel](../feature/price/src/main/java/com/aquib/pricepulse/feature/price/viewmodel/PriceTrackerViewModel.kt) configures a 50-point live history and 500 ms flash reset delay. These values are source configuration. No startup times, throughput, delivery rates, frame metrics, CPU or memory values were collected.

## Verification

| Existing suite | Checked-in coverage |
| --- | --- |
| [CheckAlertsUseCaseTest](../app/src/test/java/com/aquib/pricepulse/domain/usecases/CheckAlertsUseCaseTest.kt) | 10 cases covering inclusive threshold comparisons, active state and symbol filtering. |
| [PriceTrackerViewModelTest](../app/src/test/java/com/aquib/pricepulse/presentation/viewmodel/PriceTrackerViewModelTest.kt) | 19 cases covering cache and REST state, Start/Stop delegation, flash timing, foreground alert calls, watchlist and UI actions. |
| [PriceRepositoryImplTest](../data/src/test/java/com/aquib/pricepulse/data/repositories/PriceRepositoryImplTest.kt) | 9 cases covering quote and cache mapping, single-trade mapping, previous price, non-trade and malformed payloads, and subscription delegation. |
| [ExampleInstrumentedTest](../app/src/androidTest/java/com/aquib/pricepulse/ExampleInstrumentedTest.kt) | One Android test asserting the application package. |
| [Android CI](../.github/workflows/android-ci.yml) | Defines debug assembly, unit tests, coverage and lint. The workflow configuration provides no local execution result. |

The counts above are source inventory. Local execution results follow.

### Local build and test attempts

- `gradlew.bat :app:assembleDebug :app:testDebugUnitTest :data:testDebugUnitTest --console=plain` exited 1 with empty stdout and stderr in the shell session.
- The same tasks with `--continue` and Android Studio's bundled JBR exited 1. The launcher reported `Error: could not open .../jbr/lib/jvm.cfg`.
- The same tasks with `--continue` and the installed OpenLogic JDK 17 exited 1 with no diagnostic output in the shell session.
- The Android Studio Gradle runner executed `:app:assembleDebug :app:testDebugUnitTest :data:testDebugUnitTest --continue` and returned `Build finished successfully.` The IDE response reported overall success. Generated test reports and APK output paths were excluded from IDE inspection, so per-test outcomes and task cache status were unavailable.
- `adb devices -l` exited 0 and listed zero devices. The instrumentation test was not run. No live feed, device traces, or performance measurements were recorded.
