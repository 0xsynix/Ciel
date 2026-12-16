# Ciel

![Ciel by Haze waves banner](web/app/public/brand/waves-banner.png)

**Ciel is a free, open-source music player by Haze for Android phones, Android TV, the web and desktop (Windows, macOS and Linux).** Ciel is licensed under GPL-3.0.

- Website: [ciel.party](https://ciel.party)
- Ciel Web, the browser player: [web.ciel.party](https://web.ciel.party)
- Download: [latest release](https://github.com/diimhaze/ciel/releases/latest)

## Platforms

| Platform | How to get Ciel | Notes |
|---|---|---|
| Android phones | APK from [Releases](https://github.com/diimhaze/ciel/releases/latest) | Android 8.0 (API 26) or newer |
| Android TV | TV APK from [Releases](https://github.com/diimhaze/ciel/releases/latest) | Separate app, ID `app.ciel.haze.tv` |
| Web | [web.ciel.party](https://web.ciel.party) | Playback, YouTube Music sign-in, Spotify and Discord need the Ciel browser extension (Chromium or Firefox) |
| Desktop | Installer from [Releases](https://github.com/diimhaze/ciel/releases/latest) | Electron app for Windows, macOS and Linux |

## Features

- **Audio Lab:** equalizer, spatial audio, 8D and reverb controls where supported.
- **Crossfade** between tracks.
- **Lyrics**, including karaoke-style lyrics.
- **Replay** and listening history.
- **Listen Together:** shared listening sessions through a party server.
- **Add-ons** for extra music sources.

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

The extension includes Discord presence in the site's own builds; set `$env:CIEL_STORE_BUILD='1'` for a Chrome Web Store upload, which leaves it out unless `$env:DISCORD_PRESENCE='1'`. Run backend tests from `backend/` with `go test ./...`.

## Documentation

- Detailed web and desktop setup: [web/README.md](web/README.md).
- The ciel.party website and its Cloudflare Worker: [website/README.md](website/README.md).
- Listen Together backend: [backend/README.md](backend/README.md).
- Integration decisions and target coverage: [docs/INTEGRATION_MATRIX.md](docs/INTEGRATION_MATRIX.md).
- Build status and validation gaps: [docs/INTEGRATION_VALIDATION.md](docs/INTEGRATION_VALIDATION.md).
- Imported code and branding notices: [THIRD_PARTY.md](THIRD_PARTY.md).

Ciel is not affiliated with YouTube or Google. Use in accordance with applicable laws and service terms.

## Support

Star the repository or support Haze on [Ko-fi](https://ko-fi.com/diimhaze).

## License

GPLv3; see [LICENSE](LICENSE), [NOTICE.md](NOTICE.md), and the component-specific license and notice files. Ciel is a modified distribution, not the original upstream project.
