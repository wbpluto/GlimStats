# GlimStats 1.7.6 validation

Version 1.7.6/code27 includes position locking and touch-through from 1.7.5, plus guidance and a system-settings shortcut for failed local wireless activation. The universal APK is 271,556 bytes with verified v2/v3 signatures; minimum API 26 and compile/target API 28 are unchanged.

- 117 host checks and 73 translation checks passed; 193 language/settings checks and 41 final wireless checks passed on the existing phone test ROM.
- Actual in-app pairing and app-started collection succeeded after allowing network access only for GlimStats through system settings. Global protection remained enabled. Saved identity restored readings on reopening in 3,982 ms; final APK upgrade recovery took 4,915 ms.
- Language checks preceded a final two-line stale-hint cleanup; final wireless checks and upgrade recovery used the final APK.
- The same APK was subsequently installed over 1.7.4 on an Android 8.1/API 27 speaker. Its installed hash matched; the overlay, bound accessibility service and changing CPU/RAM/GPU/network readings were verified. Accessibility and static screensaver configuration remained unchanged.
- Real touch-through and screen-off/wake checks were performed for 1.7.5; see [position-lock validation](POSITION-LOCK.md). Pairing behavior and limitations are detailed in [network-access validation](NETWORK-ACCESS.md).

No reboot or long-term performance test was performed for this release. Historical multi-device checks below apply to 1.7.4, not new 1.7.6 regression coverage. No new SDK, NDK or emulator was downloaded.

## Historical 1.7.4 validation

Validated on 2026-12-11 (Asia/Singapore). This is a record of completed checks, not a guarantee of every Android device or driver.

## Release artifact

- Package: `com.wbpluto.glimstats`; version `1.7.4`, version code `25`.
- Universal APK: **267,460 bytes**; APK v2 and v3 signatures verified.
- SHA-256: `14f3702c2c8bc5c9fcb987f86d8e13140e0e6a5d6e3c7c98c7b4f286d0344aef`.
- Minimum API 26; compile/target API 28; Build Tools 30.0.3; JDK 17.
- No native libraries or ABI splits. The same artifact covers ARM, ARM64, x86 and x86_64 at the package level.
- Touchscreen and Leanback are optional; phone/tablet and television launcher entries are included.
- No SDK, NDK or emulator download was needed.

## Checks run for this release

| Check | Result |
| --- | --- |
| Metric parsing and counters | 22 checks passed |
| Whole-item row distribution | 10 checks passed |
| KGSL tracing and cache behavior | 41 checks passed |
| GPU work-period parsing and trace validation | 34 checks passed |
| SPAKE2 pairing protocol | 10 checks passed |
| English/Chinese resource coverage and formatting | 70 translatable strings passed |
| API 27 language/settings probe | 176 checks passed |
| API 28 language/settings probe | 176 checks passed |
| API 36 language/settings probe | 175 checks passed |
| Footer | English/Chinese assertions verify Exit, explanation, then clickable open-source notices; Chinese production UI inspected on a physical device |
| License packaging | GPL text matches repository license; bundled library source matches provenance |
| Build from an independent copy of the public source | Application, host checks and optional administrator collector built successfully; all application APK ZIP entry payloads matched the release build |
| Existing deployments | Five devices updated; installed APK hashes matched the release |

The independent build used the existing SDK through environment variables and the existing release signing key without copying private material into the source tree. ZIP entry equality is not a claim of byte-for-byte reproducible signed ZIP files across different toolchains.

## Physical-device coverage

Device identities and raw diagnostic logs remain private. These generic roles distinguish the tested environments without coupling the app to a device brand.

| Role | Reported system | CPU/GPU method and known limits |
| --- | --- | --- |
| Speaker A | Android 9 / API 28 | Root shell; no physical battery |
| Speaker B | Android 8.1 / API 27 | Independently installed Root collector |
| Phone A | API 37; build fingerprint identifies an older release | ADB CPU; KGSL GPU activity tracing |
| Phone B | API 37 developer preview | ADB CPU; contiguous GPU work-period tracing |
| Phone C | Custom Android 16 / API 36; legacy fingerprint | ADB CPU; GPU counter remains unavailable |

Existing metric selections, refresh intervals, languages and enabled accessibility components were retained. Phone battery items were disabled by existing preferences and were not re-enabled for this release. No other accessibility service was disabled. Disposable test packages were removed.

This release task did not issue a reboot command. During the final readback, Speaker A's boot ID changed and Android reported `reboot,adb`; the origin was not established. The application had automatically recovered, with the correct APK, working CPU/GPU samples and the same normalized accessibility-component set. This is an observed recovery, not a controlled reboot test. The other four boot IDs were unchanged.

The API 36 installer initially held the isolated test package for a warning about its older target API. After a normal per-app installation confirmation, the probe passed. Global installation protection was not changed. The same restrictions may affect installation on other recent systems.

## Prior regression evidence carried forward

Version 1.7.4 changes footer placement, license contents and build/documentation portability. Collection and exit logic are unchanged from 1.7.3. The preceding version passed 20 collector/IPC checks and 14 exit/recovery checks on API 27, as well as production exit/reopen checks on both speakers and Phone C. In those checks, exit removed the overlay and application process, stopped the connected ADB helper, and prevented wake or package replacement from resuming until the user opened the app. An independently installed system collector remained idle and received no new requests.

These earlier lifecycle checks were not repeated in full on every device for 1.7.4. They do not establish reboot recovery, universal automatic wireless reconnection, or complete GPU support across drivers.

## Limits

- Android 8.0 itself, tablets, Android TV and x86/x86_64 hardware have not been tested. Neither have all intermediate official Android releases. Manifest compatibility is broader than the tested matrix.
- CPU and GPU access depend on the kernel, driver and permissions. A helper cannot make an absent counter available.
- GPU tracing observes a 3-second window; the work-period backend captures longer to allow delayed events to arrive. It is task activity, not shader occupancy, and protected work can be omitted by Android. Empty or invalid traces are not treated as zero.
- In-app wireless pairing requires Android 11+ and an available system wireless-debugging service. Saved pairing can reconnect, but ROM restrictions, port/network changes and reboots may require user action. An existing helper is reused without requesting pairing.
- No new runtime memory, CPU or battery benchmark was performed for this footer/license release. APK size is not a runtime-memory measurement.
- The pairing library and app have not undergone an independent security audit.

See the [build instructions](../README.md#build-and-test) and [library replacement instructions](../app/RELINKING.md) to reproduce the checks or rebuild the app.
