# DriveLog

An Android app that records your car trips. Everything stays on your phone: no account, no ads, no
tracking, no Google Play Services.

> **Early version.** DriveLog has been tested on emulators, but not yet on a real drive. Please don't
> rely on it for anything important, and [report what goes wrong](https://github.com/avxway/DriveLog/issues).

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/record.webp" width="200" alt="Speed of 47 km/h inside a yellow arc, with distance, time and the Pause and Stop buttons"><br>Record</td>
    <td align="center"><img src="docs/screenshots/history.webp" width="200" alt="List of trips by day, each with the outline of its route"><br>History</td>
    <td align="center"><img src="docs/screenshots/trip.webp" width="200" alt="Route on a map, colored by speed, above the numbers of the trip"><br>Trip</td>
    <td align="center"><img src="docs/screenshots/charts.webp" width="200" alt="Charts of the speed and the elevation during a trip"><br>Charts</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/stats.webp" width="200" alt="Distance of this week and a bar chart of the last weeks"><br>Stats</td>
    <td align="center"><img src="docs/screenshots/settings.webp" width="200" alt="Settings for units, fuel cost, place names and car Bluetooth"><br>Settings</td>
    <td align="center"><img src="docs/screenshots/light.webp" width="200" alt="History in the light theme"><br>Light theme</td>
    <td align="center"><img src="docs/screenshots/widget.webp" width="200" alt="The home screen widget, ready to start and while recording"><br>Widget</td>
  </tr>
</table>

The trips in the pictures are made up.

## What it does

- Records speed, distance, time and route with the phone's own GPS, also with the screen off. The Record page
  shows when the GPS is ready.
- Starts, pauses and stops from the app, a home screen widget, the notification or a Quick Settings tile.
- Starts and stops by itself when the phone connects to your car's Bluetooth, if you turn that on.
- Pauses by itself at red lights, and carries on if Android closes the app during a trip.
- Shows each trip on a map, colored by speed, with speed and elevation charts.
- Names the places where a trip starts and ends, and shows what the fuel has cost in rupees.
- Adds up your trips per week and month.
- Exports trips as GPX or GeoJSON, and backs up and restores all trips as a file, also every day or week by
  itself.
- Kilometers or miles, and five themes: Liquid Glass, System, Light, Dark and AMOLED.

## Install

1. Download the APK from the [releases page](https://github.com/avxway/DriveLog/releases) on your phone.
2. Open it, and allow your browser or file app to install apps if Android asks.

DriveLog needs Android 8.0 or newer and a phone with GPS. The blur of the Liquid Glass theme needs
Android 12.

## Privacy

Trips are stored only on your phone. DriveLog goes online for two things, both from
[OpenFreeMap](https://openfreemap.org), a free map service that needs no account:

- **The map**, when you open a trip. The server can then see which area you are looking at.
- **The names of places** where your trips start and end. After a trip, the app downloads the map squares around
  its start and its end and finds the names on your phone. The server can see which squares, each at least
  about 10 km wide, but not your position or route. Trips from before this feature are looked up once too. To never do
  this, turn off **Settings > Place names**.

As with any website, the server also sees your internet address. Without a connection, everything but the map
still works, and missing names are looked up later.

Starting trips with your car is off until you choose your car in Settings. Only then does DriveLog ask to see
your paired Bluetooth devices, and for location "all the time", which Android requires for starting while the app
is closed. You can refuse the second: a notification then asks you to start the trip with a tap.

Trips are not part of Android's cloud backup. To move them to another phone, use **Settings > Back up trips**.
Automatic backups go to the folder that you choose. If that folder belongs to a cloud app, your trips end up there.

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
