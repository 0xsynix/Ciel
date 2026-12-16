# Ciel

![Ciel by haze waves banner](apps/web/app/public/brand/waves-banner.png)

**Ciel by haze** — a music player for Android, Android TV and the apps/web/desktop.

## Build

Install JDK 21 and Android SDK 37 for the Android targets, Node 22+ with pnpm 12.29.0 for the web workspaces, and Go for the backend.

From the repository root, build and unit-test Android mobile and TV:

```powershell
.\gradlew.bat :app:assembleProdDebug :tv:assembleProdDebug
.\gradlew.bat :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

Typecheck, test and build the web app, extension and Electron main/preload from `web/`:

```powershell
pnpm install
pnpm -r typecheck
pnpm -r test
pnpm -r build
```

For desktop, generate the supplied waves icon, then build the Electron app bundle:

```powershell
pnpm --filter @ciel/desktop icon
pnpm --filter @ciel/desktop build:app
```

To package an installer for the current OS, run from `web/` with `pnpm --filter @ciel/desktop dist`. The command regenerates the waves icon before packaging. Set `VITE_PARTY_SERVER_URL` at build time to enable Listen Together in that package; otherwise packaging still succeeds and the feature remains unavailable.

Release builds for every platform, signing and the Ciel account server are covered in [BUILD_AND_CONFIGURATION.md](BUILD_AND_CONFIGURATION.md).

The extension includes Discord presence in the site's own builds; set `$env:CIEL_STORE_BUILD='1'` for a Chrome Web Store upload, which leaves it out unless `$env:DISCORD_PRESENCE='1'`. Run backend tests from `server/` with `go test ./...`.

- Detailed web and desktop setup: [apps/web/README.md](apps/web/README.md).
- Listen Together backend: [server/README.md](server/README.md).
- Integration decisions and target coverage: [docs/INTEGRATION_MATRIX.md](docs/INTEGRATION_MATRIX.md).
- Build status and validation gaps: [docs/INTEGRATION_VALIDATION.md](docs/INTEGRATION_VALIDATION.md).
- Imported code and branding notices: [THIRD_PARTY.md](THIRD_PARTY.md).

Ciel is not affiliated with YouTube or Google. Use in accordance with applicable laws and service terms.

## License

GPLv3; see [LICENSE](LICENSE), [THIRD_PARTY.md](THIRD_PARTY.md), and the component-specific license and notice files. Ciel is a modified distribution, not the original upstream project.
