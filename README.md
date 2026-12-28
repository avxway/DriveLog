# DriveLog

An Android app that records your car trips. Everything stays on your phone: no account, no ads, no
tracking, no Google Play Services.

> **Early version.** DriveLog has been tested on emulators, but not yet on a real drive. Please don't
> rely on it for anything important, and [report what goes wrong](https://github.com/avxway/DriveLog/issues).

## What it does

- Records speed, distance, time and route with the phone's own GPS, also with the screen off. The Record page
  shows when the GPS is ready.
- Starts, pauses and stops from the app, a home screen widget, the notification or a Quick Settings tile.
- Pauses by itself at red lights, and carries on if Android closes the app during a trip.
- Shows each trip on a map, colored by speed, with speed and elevation charts.
- Adds up your trips per week and month.
- Exports trips as GPX or GeoJSON, and backs up and restores all trips as a file.
- Kilometers or miles, and five themes: Liquid Glass, System, Light, Dark and AMOLED.

## Install

1. Download the APK from the [releases page](https://github.com/avxway/DriveLog/releases) on your phone.
2. Open it, and allow your browser or file app to install apps if Android asks.

DriveLog needs Android 8.0 or newer and a phone with GPS. The blur of the Liquid Glass theme needs
Android 12.

## Privacy

Trips are stored only on your phone. DriveLog goes online for one thing: when you open a trip, the map is
downloaded from [OpenFreeMap](https://openfreemap.org), whose server can then see which area you are
looking at. Without a connection, everything but the map still works.

Trips are not part of Android's cloud backup. To move them to another phone, use **Settings > Back up
trips**.

## Build it yourself

You need JDK 17 or newer and the Android SDK. Set `ANDROID_HOME`, or put the path of the SDK in
`local.properties` as `sdk.dir`.

```
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests
```

How to make a release is explained in [release.yml](.github/workflows/release.yml).

## License

Copyright © 2026 Anmol Verma

DriveLog is free software under the [GNU General Public License, version 3](LICENSE) or later. You may use,
change and share it. If you share a changed version, you must share its source code under the same license.
There is no warranty.

The libraries, the icons (Google Material Icons, Apache License 2.0) and the map data have licenses of their own. They are listed in the app under **Settings >
Open-source licenses** and in [licenses.txt](app/src/main/res/raw/licenses.txt).

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.
