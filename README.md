# GlimStats

A small Android performance overlay for CPU, RAM, GPU activity, network speed and battery level.

[简体中文](README.zh-CN.md) · [Download](https://github.com/wbpluto/GlimStats/releases/latest) · [GPL-3.0-or-later](LICENSE)

## Install

Download **GlimStats-1.7.4-universal.apk** from Releases. One APK supports Android 8.0 and later on phones, tablets and Android TV. It contains Java/Dex code and platform resources, with no native libraries or ABI split: ARM, ARM64, x86 and x86_64 do not need separate downloads. Form-factor and ABI compatibility is not a claim that every device has been tested.

1. Install the APK and open GlimStats.
2. Enable **GlimStats accessibility** when prompted. The overlay appears automatically. The service does not read screen content or subscribe to UI events.
3. Choose the metrics to show. If they already work, no extra access or pairing is needed.

**Exit** at the bottom of settings stops the overlay, sampling and connected ADB helper. The explanation and open-source notices are below the button. Settings and pairing identity are retained. To resume, open GlimStats and enable its accessibility service if asked; an externally activated helper may need activation again. An independently installed system collector remains idle and is managed separately.

## Features

- English and Chinese. First launch selects the system language; your later choice is saved. English is the fallback.
- Whole metric items wrap evenly into rows only when the capsule no longer fits the screen.
- Drag to position, or center at the top with zero top margin.
- In the 1.7.5 source, **Display → Lock position · touch through** freezes the current position and lets taps and swipes reach the app underneath. Switch it off to drag again; **Center at top** remains available while locked. The published 1.7.4 APK does not include this switch.
- Refresh every 1, 5, 10 or 30 seconds; optional capsule, opacity and fixed 3 px text outline.
- Screen off pauses sampling. Waking requests an immediate refresh; CPU/network need a second sample, and GPU traces need their measurement window.
- Each metric shows its actual source or a short unavailable reason in settings.
- No ads, analytics or remote metric uploads. Wireless activation uses Android service discovery and loopback connections; it does not send measurements to a server.

## Metric access

GlimStats tries available methods per metric in order of typical overhead: **direct system reads / public APIs → persistent Root shell → existing Root helper → ADB helper**. It does not launch a heavier collector just because a cheaper method is warming up. Root is optional.

RAM, network speed and battery use public Android APIs. Whole-device CPU and GPU access depends on the kernel, driver and Android permissions. Unsupported counters show `—`; absent batteries show `No battery`. GPU results come from utilisation counters, KGSL activity traces, or contiguous GPU work intervals—not GPU frequency or FPS. Traces use a 3-second observation window. Protected GPU work may be omitted by the platform; GPU work activity is not shader occupancy. Empty or invalid traces are not reported as zero.

On Android 11+, if an enabled CPU/GPU metric lacks access, the optional in-app setup guides you through wireless debugging and a six-digit pairing code entered in a temporary notification. A saved identity can reconnect while wireless debugging is available. Android controls the setting; the app cannot silently enable it. ROM restrictions, Wi-Fi changes and reboots can require user action. Existing external helpers are accepted without asking for pairing again.

For Android 8–10, or when local pairing is unavailable, use an already-authorized computer:

```sh
python3 tools/activate-adb.py --serial YOUR_ADB_SERIAL
```

The optional [administrator collector](bridge/README.md) is for devices that already have the necessary Root environment. It does not grant Root to an ordinary app.

A system policy that denies all network access to GlimStats can also block its local pairing connection. In the 1.7.6 source, a failed local connection offers **App network settings**: allow network access for GlimStats if blocked, return and retry setup. The app opens its own data/network settings, with app details as a fallback. It cannot silently override a user or administrator policy; no new permission or background listener is added. The global network protection can remain on. Connection timeouts can also mean wireless debugging is off or its port changed, so the message does not claim a firewall was detected. See [network-access validation](docs/NETWORK-ACCESS.md).

## Compatibility and validation

| Area | Scope |
| --- | --- |
| Minimum | Android 8.0 / API 26; no maximum SDK declaration |
| Build | API 28 compile/target, Build Tools 30.0.3, JDK 17 |
| Signature | APK v2 and v3; same signing identity as earlier GlimStats installs |
| Physical-device coverage | Android 8.1/API 27 and 9/API 28 speakers; a custom Android 16/API 36 phone; phones reporting API 37, including a developer preview |
| Not yet verified on hardware | Android 8.0 itself, tablets, Android TV, x86/x86_64 devices, and every intermediate Android release |

Some test ROMs report SDK versions that differ from their build fingerprint. These results are not certification of every official Android version. `targetSdkVersion` is not a maximum supported OS. No new SDK, NDK or emulator was needed for this release.

Newer Android installers may warn that this app targets an older Android version. This was observed when installing the isolated test package on Android 16; installation required a per-app confirmation. No global installation protection was disabled. Future Android releases may impose additional restrictions.

Host checks cover metric parsing, wrapping, trace integrity, cache behavior and the pairing protocol, plus English/Chinese resource coverage. Isolated device probes cover layout, language, collector IPC, activation and exit/recovery; they do not use UiAutomation. See [release validation](docs/VALIDATION.md) for the checks actually run for this version and remaining limits.

## Build and test

Requires Python 3.9+, JDK 17, an Android API 28 `android.jar`, and Build Tools 30.0.3. SDK binaries and signing keys are not included. Use existing installations:

```sh
export JAVA_HOME=/path/to/jdk-17
export ANDROID_JAR=/path/to/android-28/android.jar
export ANDROID_BUILD_TOOLS=/path/to/build-tools/30.0.3
export SIGNING_KEYSTORE=/path/to/your-signing.p12
read -s SIGNING_PASSWORD
export SIGNING_PASSWORD
python3 app/build.py
python3 tools/test.py
```

The build creates a key if `SIGNING_KEYSTORE` does not exist. Your own key cannot update an APK signed with the project's release key without first uninstalling it. The generated APK is `app/glimstats.apk`.

Device probes require an explicitly selected, authorized device and install a disposable test package, which is removed afterwards:

```sh
python3 tools/test-layout-device.py --serial YOUR_ADB_SERIAL --probe language
python3 tools/test-layout-device.py --serial YOUR_ADB_SERIAL --probe collector
```

Available probes: `layout`, `language`, `collector`, `wireless`, `recovery`, `compatibility`, `gpu-load`. The `compatibility` probe grants DUMP only to its disposable test package; do not treat it as proof of ordinary app access. The GPU load probe runs a finite graphics workload. Local evidence stays under ignored `records/`.

The additional `touch` probe supplies a temporary receiver for host-driven touch-through assertions. It waits up to 180 seconds for a `touch-stop` marker in its external files directory. See [1.7.5 position-lock validation](docs/POSITION-LOCK.md).

## License

GlimStats code, resources and build scripts are **GPL-3.0-or-later**, except third-party material with its own retained license. You may use, study, modify and redistribute it; distributing modified binaries requires the corresponding source under the applicable GPL terms. There is no warranty. See [LICENSE](LICENSE).

The bundled SPAKE2-Java library retains its LGPL license and attribution; its upstream credits EdDSA-Java (CC0). See [notices](app/assets/NOTICE.txt), [library provenance](app/third_party/spake2/PROVENANCE.json), and [rebuilding with a modified library](app/RELINKING.md). Each release includes the corresponding complete project source and build scripts. The APK also contains the modified library source and license texts. Signing keys and device pairing identities are never included.
