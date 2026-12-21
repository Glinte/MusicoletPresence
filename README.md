# Musicolet Presence

Sets Discord Rich Presence from Musicolet's media session through the official
Discord app, using the Discord Social SDK (Android RPC, 1.10+). No user token.
With root, it also mirrors the presence to a second Discord in the work profile.

```text
personal: Musicolet -> MediaListener -> SDK -> Discord
                            | su: am start-foreground-service --user <work>
work:                   RelayService -> SDK -> Discord
```

Untested. The Java side builds against a stub SDK; the native side needs the
real AAR. Android 14+.

## Build

1. Create an application in the Discord developer portal. Its name is what
   shows after "Listening to". Optionally upload a Rich Presence art asset
   named `musicolet`.
2. Download the Social SDK (1.10+) and copy `discord_partner_sdk.aar` to
   `app/libs/`.
3. Install JDK 21 and, in `~/Android/Sdk`, `platforms/android-37.0`,
   `build-tools/37.0.0`, `ndk/30.0.16248370` and `cmake/4.4.5`. Point
   `local.properties` at it (`sdk.dir=/home/<you>/Android/Sdk`), then:

   ```bash
   ./gradlew :app:assembleDebug -PdiscordAppId=<application id>
   ```

## Use

Install the APK in both profiles.

- Personal: grant notification access, then open the app once.
- Work: open the app once. Musicolet changes arrive over the relay.

The SDK needs a live Activity, so open the app after each reboot and don't
swipe it from Recents. Discord must be installed and signed in in each profile.

Check `adb logcat -s MusicoletPresence` for `presence updated` or the error.

## Unknowns

- Whether the SDK keeps working with its Activity in the background.
- Whether Discord shows the `Listening` type from the SDK.
- Musicolet's package is assumed to be `in.krosbits.musicolet`
  (`PLAYER_PACKAGE` in `app/build.gradle.kts`).
