# Build and configuration

Ciel uses Android SDK 37 with JDK 21, Node 22+ and pnpm 12.29.0 for web/Electron, and Go 1.27.5 for the backend. If your workspace provides these toolchains under the parent directory, initialize the local paths from PowerShell at the repository root:

```powershell
. ..\tools\ciel-env.ps1
```

Build and unit-test the Android phone and TV targets from the repository root:

```powershell
.\gradlew.bat :app:assembleProdDebug :tv:assembleProdDebug
.\gradlew.bat :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

TV uses its own application ID, `app.ciel.haze.tv`.

From `web/`, install the lockfile dependencies, typecheck, test, and build all workspaces:

```powershell
pnpm install --frozen-lockfile
pnpm -r typecheck
pnpm -r test
pnpm -r build
```

For an Electron bundle and current-platform installer:

```powershell
pnpm --filter @ciel/desktop build:app
pnpm --filter @ciel/desktop dist
```

The extension's Discord entrypoint is in the site's own builds; `$env:CIEL_STORE_BUILD='1'` (a Chrome Web Store upload) leaves it out unless `$env:DISCORD_PRESENCE='1'`. Run backend tests from `backend/` after the environment script adds the workspace Go toolchain:

```powershell
go test ./...
```

## Own services

- `LISTEN_TOGETHER_SERVER`: optional default for Android/TV; enter a custom party server in the app otherwise.
- `VITE_PARTY_SERVER_URL`: web/desktop party server; see `web/app/.env.example`.
- `CIEL_RELEASE_API_URL`: optional GitHub-compatible release API for Android/TV updates, disabled by default.
- `CIEL_MODEL_BASE_URL`: optional HTTPS directory for the pinned models. Android defaults to the [aimodels release](https://github.com/diimhaze/Ciel/releases/tag/aimodels).
- `ADDON_AUTH_SERVER`: only configure a service you control; upstream-signed addons may reject the new identity.
- Discord Rich Presence uses Ciel application `1582195030787887228` on Android and in the extension/desktop. The extension carries it except in store builds (`CIEL_STORE_BUILD=1`).
- `ciel.party` / `api.ciel.example` are reserved placeholders, not deployed websites. Replace invite host values in `JamInvite`, `JamInviteLink`, Android manifests, web party invites and extension origins with your actual domain; publish Digital Asset Links for Android App Links. Configure `CIEL_SITE_ORIGINS`, `VITE_ANDROID_APP_URL`, and deployment environment as appropriate.
- Sign releases with your own signing key. The old signing identity and app ID are not used; this is a new install, not an in-place upgrade.

## Release builds (one per platform)

Android release builds are signed only when `keystore.properties` (see `keystore.properties.example`) points at a keystore on disk; without it they come out unsigned. CI signs from the GitHub secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. From the repository root:

```powershell
.\gradlew.bat :app:assembleProdRelease :tv:assembleProdRelease
```

The APKs land in `app/build/outputs/apk/prod/release/` and `tv/build/outputs/apk/prod/release/`.

From `web/`:

```powershell
pnpm --filter ./app build                    # web app: web/app/dist
pnpm --filter ./extension exec wxt zip       # Chrome extension: web/extension/.output/*-chrome.zip
pnpm --filter ./desktop dist                 # desktop installer for this OS: web/desktop/release/
```

On Windows, `build-desktop-windows.bat` at the repository root runs the desktop installer build and finds Node and pnpm on its own.

## Ciel account server

The account routes in `backend/` stay off until `CIEL_ACCOUNTS_DB` (path of the SQLite file) is set. Each sign-in provider needs its client ID and secret as environment variables, never in the repository: `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`, `DISCORD_CLIENT_ID` and `DISCORD_CLIENT_SECRET`. Each provider's console must list the server's `/api/auth/google/callback` or `/api/auth/discord/callback` address as a redirect URI.

Android uses the account server configured by `LISTEN_TOGETHER_SERVER`. An Android
backup includes the display name, profile photo, Ciel user ID and sign-in provider
when present. Restoring a backup never creates a signed-in session.

## Song recognition

Chromaprint compares a short recording with indexed local audio and Ciel downloads.
Continuous mode checks successive clips until the user stops or closes the sheet.
Android 10 and newer can also capture audio from apps that allow playback capture.
Android prompts before each playback capture.

Online lookup uses [AcoustID](https://acoustid.org/webservice). Set the registered
Ciel application key as `ACOUSTID_API_KEY` in the ignored `local.properties` file
or build environment. Only the fingerprint and clip duration are sent as lookup
data. On-device matching is available without an AcoustID account.

## Validation

The commands run, their results and what is still unverified are recorded per phase in [docs/INTEGRATION_VALIDATION.md](docs/INTEGRATION_VALIDATION.md). See the license and legal notices before redistribution.
