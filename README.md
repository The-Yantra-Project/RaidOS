# RaidOS

Companion app for the TVS Raider 125 (SmartXonnect) and a C5S helmet intercom.

- What it does and why: [SPEC.md](SPEC.md)
- How the code is split: [MODULES.md](MODULES.md)

## Build

Needs JDK 17 or newer and the Android SDK (platform 36), with `ANDROID_HOME` set.

```bash
./gradlew assembleDebug
```

```bash
./gradlew installDebug
```

Decode a Bluetooth capture:

```bash
./gradlew :tools:snoop:run --args="/path/to/btsnoop_hci.log"
```

## Layout

| Folder | What lives there |
|---|---|
| `app` | Application, manual DI (`AppGraph`), navigation |
| `core/*` | Data types, design system, location, map interfaces |
| `domain/*` | Trip and garage logic, pure Kotlin |
| `data/*` | Room, telemetry storage, Drive sync, repositories |
| `bike/*` | SmartXonnect protocol and Bluetooth link |
| `nav/*` | Navigation providers: OSM, Google in-app (on-demand), Google Maps app |
| `bridge/*` | Notifications, DND, SOS, App Actions |
| `service/ride` | Foreground ride session |
| `feature/*` | Screens |
| `tools/snoop` | Laptop tool for HCI snoop logs |
| `build-logic` | Convention plugins shared by every module |
