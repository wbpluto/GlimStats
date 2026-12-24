# GlimStats 1.7.5 position-lock validation

These checks cover the 1.7.5 implementation, included in release 1.7.6. The subsequent pairing fix is documented in NETWORK-ACCESS.md.

**Display → Lock position · touch through** saves the current position and makes the accessibility overlay non-touchable. Taps and swipes are delivered to the window underneath. Turning the switch off restores dragging. The selection survives a window rebuild and application update. The existing Center at top button still explicitly repositions the overlay.

Changing the lock only updates the existing window flags and saved position. It does not rebuild the window, reset sampling, add a permission, start another process or introduce polling. Normal screen-boundary clamping still applies when the content or display size changes.

## Completed checks

- 117 host checks and coverage/format validation of 71 translated strings passed.
- 185 language/settings checks on Phone A passed, including both translations, preference persistence, touch flags, current coordinates, rebuild retention, mid-gesture protection and unlock behavior.
- The signed universal APK was installed over wireless ADB and its on-device hash matched the local artifact. Minimum API 26 and compile/target API 28 are unchanged; no SDK download was needed.
- A disposable application with a different UID received actual tap and swipe events under the production overlay at 100% opacity. Locked coordinates stayed unchanged. After unlocking, the same gestures moved the overlay and did not reach the lower application. Relocking restored touch-through. The disposable package was removed, and opacity was restored to 50%.
- Six successive CPU/GPU readings at 10-second spacing were valid. Screen off paused collection; waking issued the first refresh in 13 ms and valid CPU/GPU readings returned after their sample windows. The saved lock survived this cycle. Boot ID was unchanged. This is a short functional check, not a long-term stability benchmark.

Phone A reports API 37 while its fingerprint identifies an older system release. This is a test of that actual ROM, not certification of every Android release. Other devices were not changed for this update.

## Permission findings

The ordinary system settings flow successfully enabled GlimStats accessibility. No secure-settings privilege or unrelated app permission was added to repair it.

In-app wireless pairing timed out because Android's network policy denied all traffic for the production app UID. The app already held INTERNET permission, and shell loopback access worked. An isolated ordinary-app probe reached the same local TLS endpoint and received the expected rejection for its unpaired identity within 68 ms; all 36 wireless checks passed. The production restriction was preserved.

An already-authorized computer started the helper through wireless ADB. CPU then used the ADB helper and GPU used the KGSL activity trace backend. The helper was reused without another pairing request. This does **not** mean phone-only pairing succeeded: it remains blocked by the system network policy, and externally activated collection may need activation again after a reboot.

## Artifact

- Version 1.7.5, code 26; 267,460 bytes; APK v2/v3 verified.
- SHA-256: 9b57ca7a1947bfbc1e11db75d9697298ade9dd13a2251ff3317204a2429cf667.
- No runtime-memory or battery benchmark was added for this small window-state change.
