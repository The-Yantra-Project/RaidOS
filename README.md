<img src="docs/logo.svg" width="96" alt="RaidOS logo">

# RaidOS

Companion app for the TVS Raider 125 (SmartXonnect) and a C5S helmet intercom.

Planning docs are kept locally and are not in git: `SPEC.md` (what it does and why), `MODULES.md` (how the code is split) and `PROTOCOL.md` (the bike's Bluetooth protocol).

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

## Developer setup

Tooling (git hooks, release automation) is managed with [uv](https://docs.astral.sh/uv/).

```bash
uv sync
```

```bash
uv run pre-commit install
```

| Hook stage | Checks |
|---|---|
| pre-commit | whitespace, line endings, merge markers, YAML/TOML/XML/JSON syntax, files over 1 MB, private keys, secrets (detect-secrets), Google API keys, keystores and `local.properties`, Spotless + ktlint formatting (auto-fixes), unit tests |
| commit-msg | [Conventional Commits](https://www.conventionalcommits.org/) via commitizen |
| pre-push | Android lint and an R8 release build |

Run every hook on the whole repo:

```bash
uv run pre-commit run --all-files
```

If detect-secrets flags a false positive, mark it in the baseline:

```bash
uv run detect-secrets audit .secrets.baseline
```

The Google Maps API key and the OAuth client ID are typed into the app under Settings → Google Cloud and stay on the phone. For a build that should carry a default key, put `MAPS_API_KEY=…` in `local.properties`, which is git-ignored; a key typed in the app wins.

## Versioning and releases

The version comes from git tags only. The latest `vX.Y.Z` tag sets `versionName` (`X.Y.Z`, plus `-debug` for debug builds) and `versionCode` (`X * 1_000_000 + Y * 1_000 + Z`). Nothing in the source needs editing.

To release, let commitizen pick the next [SemVer](https://semver.org/) version from the commits since the last tag (`fix` → patch, `feat` → minor, breaking change → major; while on 0.x, breaking changes bump the minor), update `CHANGELOG.md`, commit and tag:

```bash
uv run cz bump
```

Preview without changing anything:

```bash
uv run cz bump --dry-run
```

## GitHub releases

Each release has two APKs per phone chip (`arm64-v8a` for nearly every phone from the last few years, `armeabi-v7a` for older 32-bit ones):

| APK | Has | Leaves out |
|---|---|---|
| `full` | Google in-app navigation, Google Drive sync | nothing |
| `free` | only free software: OSM navigation, the Google Maps app's turn feed | Google's Navigation SDK and Play services |

Both use the same app id and signing key, so installing one replaces the other and keeps your data. Location uses Android's own location service in both. Updates can be followed with [Obtainium](https://obtainium.imranr.dev/) pointed at the GitHub repo.

Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`, which builds, signs and attaches both APKs plus `SHA256SUMS` to a GitHub release. It needs four repository secrets:

| Secret | Value |
|---|---|
| `RAIDOS_KEYSTORE_BASE64` | the keystore file, as `base64 -w0 release.jks` |
| `RAIDOS_KEYSTORE_PASSWORD` | keystore password |
| `RAIDOS_KEY_ALIAS` | key alias |
| `RAIDOS_KEY_PASSWORD` | key password |

Create the key once and keep a backup off the computer; a lost key means users must uninstall to update:

```bash
keytool -genkeypair -v -keystore ~/raidos-release.jks -alias raidos -keyalg RSA -keysize 4096 -validity 10000
```

To sign a local release build, put the same four values in `local.properties` as `RAIDOS_KEYSTORE` (path relative to the repo), `RAIDOS_KEYSTORE_PASSWORD`, `RAIDOS_KEY_ALIAS` and `RAIDOS_KEY_PASSWORD`. Without them the release APKs are built unsigned.

The release key has its own SHA-1, so Drive sync in release builds needs a second Android OAuth client in Google Cloud with that SHA-1 (`keytool -list -v -keystore ~/raidos-release.jks`).

## Licence

GPL-3.0-only; see `LICENSE`.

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
