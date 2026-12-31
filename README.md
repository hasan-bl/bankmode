# مبدّل وضع البنك — com.hasan.bankmode

Android utility: one button switches the phone into «وضع البنك» (only TalkBack stays on,
selected accessibility services are switched off, then the banking app is launched) and back
(previous services restored, TalkBack off).

## Build
Needs JDK 17, Android SDK platform `android-37.0`, build-tools `37.0.0`, and the Shizuku 13.1.5
jars (`api`, `provider`, `aidl`, `shared`) from Maven Central (`dev.rikka.shizuku:*`).

    ./build.sh

Signing: releases are signed with a private keystore held by the author (alias `bankmode`), kept out of
this repository. Updates must be signed with that same key to install over an existing copy.

## How the switch works
- `A11y` reads/writes `Settings.Secure.enabled_accessibility_services` and `accessibility_enabled`.
- Writes go direct when `WRITE_SECURE_SETTINGS` is held; otherwise through Shizuku
  (`IShizukuService.newProcess` running `settings put`).
- The app gets the permission once by running `pm grant ... WRITE_SECURE_SETTINGS` through Shizuku
  (or over an ADB cable). After that Shizuku is not needed again.
- `Engine.enter` writes the new service list in one atomic write (TalkBack only, plus any service the
  user did not tick), polls until TalkBack is confirmed bound, and only then launches the bank app.
  Any failure restores the saved list exactly and announces it.
- `Engine.leave` writes the saved list back, waits until one of those services is actually running,
  and falls back to keeping TalkBack if none comes back.
