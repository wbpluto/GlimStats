# Local activation and per-app network policy

GlimStats 1.7.6 handles a blocked local wireless-debugging connection without requesting another privileged permission. This change was validated on the existing phone-A test device, which reports API 37 with an Android 14 build fingerprint. It is not a claim that every Android ROM exposes the same network controls.

## Cause and scope

On the tested ROM, the system's **Allow network access** switch applies POLICY_REJECT_ALL (0x40000) to an app UID. This blocks the app's loopback connection to wireless debugging even when its manifest INTERNET permission is granted. It is a useful user privacy control, not a requirement for collecting performance metrics.

The ROM enforces this per-app choice through its restricted-network firewall. Its implementation allows an app when it is not blocked on all networks, so global restricted networking does **not** need to be disabled. The fix changed only GlimStats' own network choice through the normal system UI; global protection and other apps' choices were preserved.

Reference implementations:

- [NetworkPolicyManager policy constants](https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.2/core/java/android/net/NetworkPolicyManager.java)
- [NetworkPolicyManagerService enforcement](https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.2/services/core/java/com/android/server/net/NetworkPolicyManagerService.java)
- [Settings AppDataUsage controls](https://github.com/LineageOS/android_packages_apps_Settings/blob/lineage-23.2/src/com/android/settings/datausage/AppDataUsage.java)

## App behavior

1. Existing direct, Root or connected-helper readings remain preferred. No new access request appears when those readings already work.
2. A failed local socket connection offers **App network settings**. The message asks the user to check wireless debugging and, if blocked, allow GlimStats network access.
3. The button opens this app's data/network settings using the public settings intent, falling back to its app-details page if unsupported. Return and retry setup or reconnect.
4. A stale saved port first falls back to discovery of the current endpoint. A subsequent authentication error does not retain the earlier network hint. Successful activation removes the hint and stops discovery and the setup notification.

A connection timeout alone is not evidence of a firewall: an offline endpoint or changed port can also cause it. TLS or pairing-code errors are not classified as network-policy failures. The app cannot silently change a user or administrator policy, and a managed device may prevent users from changing it.

Pairing connects to loopback on this phone, not an Internet server. The system's **Allow network access** switch is broader than loopback; GlimStats itself keeps activation connections local. This version adds no manifest permission, background poller, daemon or persistent listener.

## Validation

- Reproduced a real in-app pairing failure with the production UID's REJECT_ALL policy; the new help and settings button appeared, and the bounded session ended.
- Used that button to open the actual system page and enabled network access for GlimStats only. The app UID's policy changed to NONE; global restricted networking stayed enabled.
- Completed actual in-app six-digit pairing and app-started helper activation. CPU and GPU readings recovered; no host adb pair or host helper-start command was used for this successful flow.
- Stopped the helper, left the app and reopened it. Its saved identity restored CPU and a fresh GPU result in **3,982 ms**, without another pairing code. This tests reopening, not a device reboot or continuous background reconnect.
- Host checks: **117 passed**, with **73 translated strings** checked. Device UI checks: **193 passed**. Isolated wireless checks: **41 passed**, including invalid-code/protocol handling, least-access routing, bounded cancellation and connection-error classification.

The test APK required the system's per-app confirmation because the project still targets API 28. That confirmation was accepted for the known test package; global installation protection was not disabled. No SDK, NDK or emulator was downloaded, and no reboot test was performed. Raw device evidence stays in the ignored local records/network-access/ directory.
