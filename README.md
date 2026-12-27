<img src="docs/logo.svg" width="96" alt="RaidOS logo">

# RaidOS

Companion app for the Raider 125 (SmartXonnect) and a helmet intercom.

- Website: <https://the-yantra-project.github.io/RaidOS/>
- Source: <https://github.com/The-Yantra-Project/RaidOS>
- Part of [The Yantra Project](https://github.com/The-Yantra-Project)
- Want to help? See [CONTRIBUTING.md](CONTRIBUTING.md)

> [!IMPORTANT]
> **Built mostly by AI.** Most of RaidOS's code was written by an AI coding assistant (Claude), with a human directing the work, reviewing the changes and testing them on a real phone and bike. Read the code before you trust it with anything that matters, and report what you find.
>
> **Not affiliated with TVS Motor Company.** RaidOS is an independent project. TVS, Raider and SmartXonnect are trademarks of their owners. The bike's Bluetooth protocol was worked out from captures and is partly guessed, so there might be some bugs.
>
> **No warranty.** RaidOS is provided as is, without warranty of any kind, either expressed or implied, including the implied warranties of merchantability and fitness for a particular purpose. You use it at your own risk; the authors are not liable for any damage or loss that comes from using it. See sections 15 and 16 of the GNU GPL v3 for the full terms.

## Features

- Live ride screen with the bike's speed, gear, ride mode, fuel and trip data.
- Turn-by-turn arrows on the cluster from the Google Maps app, from RaidOS's own OpenStreetMap navigation, or (full APK) from Google in-app navigation.
- Ride history, where-did-I-park, and a garage for fuel, services, expenses and documents.
- SOS countdown that texts your emergency contacts.
- Helmet intercom status, launcher shortcuts, and (full APK) Google Drive sync between phones.
- No account. Your data stays on your phone unless you turn on Drive sync.

## Screenshots

<p>
  <img src="docs/screenshots/home.png" width="200" alt="Home screen">
  <img src="docs/screenshots/history.png" width="200" alt="Ride history">
  <img src="docs/screenshots/garage.png" width="200" alt="Garage">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings">
</p>

## Quickstart

### 1. Install (about 5 minutes)

1. On your phone, open the [latest release](https://github.com/The-Yantra-Project/RaidOS/releases/latest) and download one APK (see [Download](#download) for which one).
2. Open the downloaded file and allow your browser or file manager to install apps when Android asks.
3. Open RaidOS and go through the five setup steps:
   1. **Pair your bike:** turn the bike's ignition on and tap **Find my bike**, or skip and pair later from Settings.
   2. **Your bike:** name, registration number, odometer and service dates. All of it is optional.
   3. **Pick your intercom:** choose your helmet intercom if you have one.
   4. **Permissions:** location for rides and maps, nearby devices for the bike and intercom, notifications, and optionally Do Not Disturb and notification access.
   5. **Emergency contacts:** the people SOS will text.

### 2. Pick a navigation mode

Under **Settings → Navigation**:

| Mode | Setup | Turn arrows on the cluster come from |
|---|---|---|
| **Maps app** (default) | Settings → Riding → Directions and calls → **Allow** (notification access) | the Google Maps app you already use |
| **OSM** | none | RaidOS's own OpenStreetMap routing |
| **Google** (full APK only) | your own Maps API key, below | Google's in-app navigation |

### 3. Optional: your own Google Maps API key (full APK, about 15 minutes)

Only needed for the **Google** navigation mode.

1. In the [Google Cloud console](https://console.cloud.google.com/), create a project and link a billing account. Google's monthly free usage covers normal personal riding, but billing must be on.
2. Under **APIs & Services → Library**, enable **Navigation SDK**, **Maps SDK for Android** and **Places API (New)**.
3. Under **APIs & Services → Credentials**, choose **Create credentials → API key**.
4. Restrict the key to **Android apps**, with:
   - package name `io.github.the_yantra_project.raidos`;
   - the SHA-1 of the APK you installed, which you get on a computer with `keytool -printcert -jarfile RaidOS-<version>-full-arm64-v8a.apk` (the `SHA1:` line).

   Also limit it to the three APIs above.
5. In RaidOS, paste the key into **Settings → Google Cloud → Maps API key**, tap **Save**, and restart the app.

Google Drive sync (full APK) needs no setup of your own: it signs in through the project's Google Cloud app. Until that app is approved for public use, turning it on shows a Google error.

## Download

Get the APKs from the [latest release](https://github.com/The-Yantra-Project/RaidOS/releases/latest). Each release has two APKs per phone chip: `arm64-v8a` for nearly every phone from the last few years, `armeabi-v7a` for older 32-bit ones. Android 14 or newer is needed.

| APK | Has | Leaves out |
|---|---|---|
| `full` | Google in-app navigation, Google Drive sync | nothing |
| `free` | only free software: OSM navigation, the Google Maps app's turn feed | Google's Navigation SDK and Play services |

Both are signed with the same key, so installing one replaces the other and keeps your data. Updates can be followed with [Obtainium](https://obtainium.imranr.dev/) pointed at this repo.

## Licence

GPL-3.0-only; see `LICENSE`.
