# Build and configuration

Use JDK 21, Android SDK 37 and the Gradle wrapper for phone and TV. The
Gradle projects are named `:app` and `:tv` and live under `apps/`.

```powershell
.\gradlew.bat :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
.\gradlew.bat :app:assembleProdDebug :tv:assembleProdDebug
```

Run `go test ./...` from `server/`. Web and desktop setup is in
[Ciel-Desktop](https://github.com/diimhaze/Ciel-Desktop).

## Android configuration

- `LISTEN_TOGETHER_SERVER` overrides the default party server.
- `CIEL_RELEASE_API_URL` overrides the GitHub release endpoint.
- `CIEL_MODEL_BASE_URL` overrides the pinned
  [model release](https://github.com/diimhaze/Ciel/releases/tag/aimodels).
- `ADDON_AUTH_SERVER` configures the addon authentication service.
- Use `keystore.properties` with the production signing key for signed builds.
  The release workflow uses `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
  `KEY_ALIAS` and `KEY_PASSWORD` Actions secrets.

See [release channels](RELEASES.md) for nightly and stable publication.

## Ciel account server

The account routes in `server/` stay off until `CIEL_ACCOUNTS_DB` (path of the SQLite file) is set. Each sign-in provider needs its client ID and secret as environment variables, never in the repository: `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`, `DISCORD_CLIENT_ID` and `DISCORD_CLIENT_SECRET`. Each provider's console must list the server's `/api/auth/google/callback` or `/api/auth/discord/callback` address as a redirect URI.

Android uses the account server configured by `LISTEN_TOGETHER_SERVER`. An Android
backup includes the display name, profile photo, Ciel user ID and sign-in provider
when present. Restoring a backup never creates a signed-in session.

## Song recognition

Chromaprint compares a short recording with indexed local audio and Ciel downloads.
Continuous mode checks successive clips until the user stops or closes the sheet.
Android 10 and newer can also capture audio from apps that allow playback capture.
Android prompts before each playback capture.

Recognition runs entirely on the device; no audio or fingerprint leaves the phone.

## Validation

The commands run, their results and what is still unverified are recorded per phase in [docs/INTEGRATION_VALIDATION.md](docs/INTEGRATION_VALIDATION.md). See the license and legal notices before redistribution.
