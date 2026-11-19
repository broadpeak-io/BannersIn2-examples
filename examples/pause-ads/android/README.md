# Pause ads · Android TV

Media3 ExoPlayer + SmartLib + the SIMID controller 0.11.0. Pausing the video requests a pause ad (`requestOutOfBandAds("pause")`); resuming ends the break. Everything that happens is logged under the `PauseAds` tag.

## Run it

1. Configure a service by following the Pause Ads playbook on [developers.broadpeak.io](https://developers.broadpeak.io/docs/demonstrating-pause-ads). You get a service URL.
2. Open this folder in Android Studio, or build from the command line (needs JDK 17+, the Android SDK and git):
   ```
   ./gradlew installDebug
   ```
   The first build fetches the SIMID controller (see Versions). Android Studio writes `local.properties` for you; on the command line it must contain `sdk.dir=<your SDK path>`.
3. Start it on an Android TV device or emulator, with the service URL (or set `streamUrl=<service URL>` in `local.properties`, rebuild, and press **LOAD STREAM**):
   ```
   adb shell am start -n io.broadpeak.examples.pauseads/.MainActivity --es url "<service URL>"
   ```
4. Watch the log:
   ```
   adb logcat -s PauseAds
   ```

Press **OK** to show the playback controls, then **OK** again to pause (or press Play/Pause). The ad appears after the pause ad request returns.

## Remote control
The exact details of what buttons are mapped to what actions may depend on the actual pause ad creative being shown. In general, expect the following support:

| Key | Effect |
| --- | --- |
| OK | Shows the playback controls. OK on the play/pause button pauses or resumes (resuming dismisses the pause ad) |
| Play/Pause, Play, Pause | Pause or resume at any time |
| Back | While a pause ad is shown: dismisses it and stays paused |
| OK, arrows | While a pause ad is shown, they go to the creative: arrows switch between the close button and the Resume card, OK activates it (Resume resumes, close dismisses the ad and stays paused) |

## Settings

There is no settings screen. Set defaults in `local.properties` (git-ignored), and/or pass launch extras, which override them.

| `local.properties` | Launch extra | Effect |
| --- | --- | --- |
| `streamUrl=<URL>` | `--es url <URL>` | Service URL to play. Without the extra, the **LOAD STREAM** button plays `streamUrl` |
| `delay=<seconds>` | `--es delay <seconds>` | How long the video stays paused before the pause ad is requested. `0` (default) requests it immediately. Resuming before the delay ends cancels the request |
| `ap.<name>=<value>` | `--es ap.<name> <value>` | Ad parameter: key-value pairs to inject into the creative at initialisation. Repeat for several |

For example, `local.properties` can hold `streamUrl=...`, `delay=3` and `ap.foo=bar`, and `adb shell am start -n io.broadpeak.examples.pauseads/.MainActivity --es delay 0` starts the player with those settings, but no delay. Rebuild after changing `local.properties`.

For ad parameters, a key that already exists in the ad is overwritten and values are plain text. Each injected pair is logged.

## Limits

- **Navigation:** a TV has no browser. If the creative asks to open a page, the request is logged (`onOpenPage`) and nothing else happens.

## Structure

It follows the SIMID controller's own Android sample app: a `MainActivity` that starts a `PlayerActivity`, which holds the player, SmartLib and the SIMID controller callbacks.

```
app/src/main/java/.../MainActivity.kt      LOAD STREAM button; forwards the launch extras to the player
app/src/main/java/.../PlayerActivity.kt    player, SmartLib, SIMID controller, pause ad logic
controller.json                             the SIMID controller version (git ref) to use
settings.gradle.kts                         fetches that ref into .deps/ and includes it as :controller
gradle/libs.versions.toml                   the other pinned versions
```

Differences from the sample: the pause ad logic; the stream URL comes from `local.properties` or an extra instead of being in the code; creative sizes are in dp (the WebView lays out in dp); navigation is logged and ignored.

## Versions

Every version is pinned in this folder: Media3 and SmartLib in `gradle/libs.versions.toml`, the SIMID controller in `controller.json`. To try another controller version, change `ref` there and build again.
