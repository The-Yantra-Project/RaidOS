# Contributing to RaidOS

Thanks for helping. RaidOS is a small, independent project, so a short issue before a big change saves everyone time.

## Ways to help

- **Report a bug:** open an issue with your phone model, Android version, the RaidOS version and APK (`full` or `free`), what you did and what happened. Screenshots help; blur anything personal.
- **Report a wrong cluster reading:** the bike's protocol is partly guessed. Say which field was wrong (speed, gear, fuel, trip, turn arrow), what the cluster showed and what RaidOS showed.
- **Suggest a feature:** open an issue first and describe the ride situation it helps with.
- **Send code:** fork, make a branch from `main`, and open a pull request.

## Ground rules

1. **No code from the official app.** Never copy, decompile or paraphrase code from TVS Connect or any other closed app. Protocol facts worked out from your own Bluetooth captures are welcome; say how you found them.
2. **Safety first.** Anything that touches SOS, calls, SMS or riding distractions needs a clear description of how you tested it. Never let a test SOS reach real contacts.
3. **Privacy.** RaidOS needs no account and keeps data on the phone. Don't add analytics, ads or network calls that send rider data anywhere.
4. **Licence.** Contributions are accepted under the [GNU GPL v3](LICENSE), the project's licence.
5. **AI-assisted code is fine,** as long as you have read it, tested it and can explain it.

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

To try Google in-app navigation in a debug build, type a Maps API key into the app under Settings → Google Cloud. Never commit a key.

## Code style

- Kotlin and Jetpack Compose, formatted by Spotless and ktlint (the pre-commit hook fixes most issues).
- Docstrings in the Google style. Keep comments for design decisions only; the docstring says what a function does and returns.
- Mark a known limit as `// shortcut: <the limit>, <when to upgrade>` so it can be found later.
- New logic (a parser, a branch, a calculation) comes with a small unit test.
- Reuse what the codebase already has before adding a dependency.

## Commits and pull requests

- Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/): `feat(map): …`, `fix(sync): …`, `docs: …`. The commit-msg hook checks this.
- Keep a pull request to one change, and describe what you tested and on which phone.
- Make sure `uv run pre-commit run --all-files` passes before you push.
- Versions come from git tags (`fix` bumps the patch, `feat` the minor), and the maintainers make releases. Don't edit version numbers.

## Layout

| Folder | What lives there |
|---|---|
| `app` | Application, manual DI (`AppGraph`), navigation |
| `core/*` | Data types, design system, location, map interfaces |
| `domain/*` | Trip and garage logic, pure Kotlin |
| `data/*` | Room, telemetry storage, Drive sync, repositories |
| `bike/*` | SmartXonnect protocol and Bluetooth link |
| `nav/*` | Navigation providers: OSM, Google in-app (full APK only), Google Maps app |
| `bridge/*` | Notifications, DND, SOS, App Actions |
| `service/ride` | Foreground ride session |
| `feature/*` | Screens |
| `tools/snoop` | Laptop tool for HCI snoop logs |
| `build-logic` | Convention plugins shared by every module |
