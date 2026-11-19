# pause-ads

When the viewer pauses playback, the player requests a pause ad and shows it as a SIMID overlay on the paused frame. Resuming playback (or the creative's own resume action) dismisses it.

| Platform | Status |
| --- | --- |
| [Web](web) | available (Shaka Player) |
| [Android TV](android) | available (Media3 ExoPlayer) |
| iOS | planned |

## Prerequisite: a service

You need a Broadpeak.io service configured for pause ads. Follow the playbook on [developers.broadpeak.io](https://developers.broadpeak.io/docs/demonstrating-pause-ads), which ends with a service URL. No URL is included in this repository.
