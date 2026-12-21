# Musicolet Presence

Sets Discord Rich Presence from Musicolet's media session through the official
Discord app, using the Discord Social SDK (Android RPC, 1.10+). No user token.
With root, it also mirrors the presence to a second Discord in the work profile.

```text
personal: Musicolet -> MediaListener -> SDK -> Discord
                            | su: am start-foreground-service --user <work>
work:                   RelayService -> SDK -> Discord
```

Builds against Social SDK 1.11.25943; untested on a device. Android 14+.

## Build

1. Create an application in the Discord developer portal. Its name is what
   name isn't shown (the app names the activity "Musicolet"). Optionally
   upload a Rich Presence art asset named `musicolet`, used when no cover is
   found.
2. Download the Social SDK (1.10+) and copy
   `lib/release/discord_partner_sdk.aar` to `app/libs/`.
3. Install JDK 21 and, in `~/Android/Sdk`, `platforms/android-37.0`,
   `build-tools/37.0.0`, `ndk/30.0.16248370` and `cmake/4.4.5`. Point
   `local.properties` at it (`sdk.dir=/home/<you>/Android/Sdk`), then:

   ```bash
   ./gradlew :app:assembleDebug -PdiscordAppId=<application id>
   ```

   or put `discordAppId=<application id>` in `~/.gradle/gradle.properties`.

## Use

Install the APK in both profiles.

- Personal: grant notification access, and root (KernelSU-style managers
  only expose `su` to apps granted in the manager).
- Work: nothing. Musicolet changes arrive over the relay.

Discord must be installed and signed in in each profile. The app needs no UI
open: the SDK's "engine activity" is only used as a Context, so a never-shown
Activity wrapping the application context stands in (`ContextActivity`).

Check `adb logcat -s MusicoletPresence` for `presence updated` or the error.

## Covers

The personal copy looks each song up on the iTunes Search API, then
MusicBrainz + Cover Art Archive, and only accepts a matching title and artist.
That sends artist and title to Apple/MusicBrainz. Niche songs often get none.

## Unknowns

- Whether the `ContextActivity` stand-in holds up (the SDK binds the Discord
  app's `IDiscordRpcService` through it).
- Whether Discord shows the `Listening` type from the SDK.
- Musicolet's package is assumed to be `in.krosbits.musicolet`
  (`PLAYER_PACKAGE` in `app/build.gradle.kts`).
