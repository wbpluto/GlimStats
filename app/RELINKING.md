# Rebuilding with a modified SPAKE2 library

GlimStats application code is GPL-3.0-or-later; see the repository's `LICENSE`.
Third-party code retains its existing license and attribution below.

GlimStats includes SPAKE2-Java under LGPL-3.0. The modified library, upstream
attribution, LGPL-3.0 and GPL-3.0 texts are in `third_party/spake2/` and in the APK's
`assets/spake2-source.zip`. Its Ed25519 implementation credits EdDSA-Java (CC0).
The local change removes diagnostic output of ephemeral secrets and intermediate
curve values; see `PROVENANCE.json` for upstream and modified hashes.

The accompanying GlimStats application source and build scripts may be used,
modified and rebuilt to recombine GlimStats with a modified version of that
library. Reverse engineering for debugging those library modifications is
permitted. This permission does not grant access to the original signing key.

Requirements: Python 3, JDK 17, Android API 28 `android.jar`, and Android Build
Tools 30.0.3. The build script also accepts `JAVA_HOME`, `ANDROID_JAR`, and
`ANDROID_BUILD_TOOLS`. No Gradle, Kotlin, native compiler, NDK or emulator is used.

1. Modify the Java source under `app/third_party/spake2/`.
2. Refresh `app/assets/spake2-source.zip` with that directory's source, license
   files and provenance. Retain the library and local modification notices.
3. Set `SIGNING_KEYSTORE` to your own keystore path and `SIGNING_PASSWORD` to its
   password. If the keystore does not yet exist, the build script creates it.
4. Run `python3 app/build.py` from the project root, then `python3 tools/test.py`.

The resulting `app/glimstats.apk` contains the recombined code. A differently
signed build cannot replace an existing installation without uninstalling it
(which removes its data and pairing identity). Re-enable accessibility and pair
the new installation when needed. Do not share keystores, passwords or device
pairing material with the source archive.
