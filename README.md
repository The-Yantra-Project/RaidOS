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
