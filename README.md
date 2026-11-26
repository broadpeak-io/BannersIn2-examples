# BannersIn2 examples

Use-case examples for the [Broadpeak SIMID controller](https://github.com/Broadpeak-tv/simid-controller), for web, Android and iOS.

## Examples

Not every example exists on every platform.

| Use case | Web | Android | Android TV | iOS |
| --- | --- | --- | --- | --- |
| [Pause ads](examples/pause-ads) | [available](examples/pause-ads/web) | planned | [available](examples/pause-ads/android) | planned |

## Getting started

1. Pick a use case and platform from the table above and open its folder.
2. Follow the playbook linked from the use case's README to configure a service on [broadpeak.io](https://developers.broadpeak.io/docs/introduction). It ends with a stream URL.
3. Build and run the example, and enter that stream URL when asked. No stream URL is included in this repository.

## Good to know

- **Each example is self-contained.** It pins its own versions of the player, SmartLib and the SIMID controller, so you can copy one folder and use it on its own.
- **Web:** a regular npm project. Player and SmartLib versions are in `package.json`. The [SIMID controller](https://github.com/Broadpeak-tv/simid-controller) is fetched and built automatically into a `.deps/` folder when you run `npm start` or `npm run build`.
- **Android and Android TV:** the Android TV example is a Gradle project. Open it in Android Studio or build it with `./gradlew installDebug`. Its README has the details.
- **Branding is optional.** The web examples share a common look, which each example's README explains how to remove.

To add or change an example, see [CONTRIBUTING.md](CONTRIBUTING.md).
