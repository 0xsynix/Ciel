# Ciel Desktop

The web player (`apps/web/app`) as an app for Windows, macOS and Linux, built with Electron. It needs no browser extension: the main process does the extension's work itself.

## How it works

| Piece | What it does |
|---|---|
| `app://ciel/` | The site's build (`renderer/`, copied from `apps/web/app/dist`), served from the app's own files. Every path that isn't a file gets `index.html`. |
| `src/preload.ts` | The bridge's relay, the same one the Firefox extension's content script provides. Page window messages go to the main process over IPC, and the answers come back the same way. The site's code is unchanged, and it detects the app as it detects the extension. It also sets `window.cielDesktop`, which `config.desktop` reads to hide the extension's pages and prompts. |
| `src/browserShim.ts` | The `browser` global that `apps/web/extension/lib` is written against, backed by Electron: the app's cookies, a JSON file for `storage.local`, and windows for `tabs`/`scripting`. Permissions are always granted. The extension's request handling (`lib/dispatch.ts`) runs here unchanged. |
| `src/dnr.ts` | The extension's `declarativeNetRequest` header rules (`lib/rules.ts`), applied with `session.webRequest`. |
| `src/windows.ts` | The built-in browser. Google, Spotify and Discord sign-ins open in app windows that share the app's session, so the cookies they set are the ones the bridge uses. A window closes once its sign-in finishes. Other links open in the system browser. |

| `src/addons.ts` | Addons (desktop only). The page's `addon.*` bridge calls: addon requests made here (no CORS, no cookies), the addon list kept encrypted with the OS keychain (`safeStorage`, since an addon URL can hold a private token), and addon auth. Addon audio is fetched through `ciel-media://host/path`, which this file serves by fetching `https://host/path` without an `Origin`: Tidal's CDN answers 403 to any request carrying one. |

### Addons

The page side is `apps/web/app/src/addons/`, ported from the Android app (`AddonClient`, `AddonSource`, `SourceResolver`, `QualityUpgrade`, `DirectSourceGate`). A queued YouTube Music track is looked up on the enabled addons, held to the phone's bar for a substitute (runtime within the Track Length Tolerance, 5 s by default; a shared artist; a stream not far shorter than the recording).

- **Direct Source Stream off** (the default, as on the phone): the track starts on whichever answers first, YouTube or an addon. If YouTube wins, the lookup runs on and the addon's copy is swapped in mid-song when it's the same recording and clearly better (lossless, or 96 kbps more), with one more pass for lossless after a lossy upgrade.
- **On:** the track waits up to 15 s for the addons and plays from one from the first note; YouTube is the fallback, and a late answer still swaps in. Off during a Listen Together party.

The song's menu has Upgrade Quality and Revert to Original (a revert is remembered). A substitute that breaks goes back to YouTube for the rest of the launch. Settings → Addons adds, tests, orders and switches addons; Search has an Addons scope for playing an addon's rows directly.

**Addon auth.** The phone proves it's the genuine app with hardware key attestation; a computer can't. The desktop checks in at the auth service's `POST /v1/attest-desktop` (cielAddonAuth) on its own, the first time an addon asks for auth: a fresh P-256 key and the service's challenge signed with it. The service admits any desktop, so the token proves nothing about the app; its `sl` claim is `desktop`, and an addon that wants the phone only refuses those. The token is bound to that key, and every request to an addon that asks for auth carries it and a fresh proof, exactly as on the phone, so addon verifiers need no change. The service's address comes from `CIEL_ADDON_AUTH_URL` at build time (`apps/web/app/.env.local`; in CI the repository secret of that name), so it isn't in the source; set at run time, the same variable points the app at a staging service.

Listen Together: the party server accepts native clients, which send no `Origin`. The app removes `Origin` from requests to the party API, as the Android app does.

## Listening history and backups

Desktop records measured listening time and tracks into monthly Replay history, stored in the app data folder. Settings → Desktop shows recent tracks and offers JSON export/import. The importer also reads the supplied Ciel/Haze ZIP and SQLite backups, supported JSON event logs, older Daze Replay files, and aggregate-only library caches. Date-less totals are preserved separately; play records without elapsed time are kept with unknown listening time.

See [Replay backup compatibility](../../docs/REPLAY_BACKUP_COMPATIBILITY.md) for the supported formats and their limits.

## Develop

```bash
corepack pnpm --dir web install
corepack pnpm --dir apps/web/app dev        # the site on http://localhost:5173
corepack pnpm --dir apps/web/desktop dev    # the app, pointed at that server, with DevTools
```

To run the built site without Vite, run `corepack pnpm --dir apps/web/desktop build:app`, then `corepack pnpm --dir apps/web/desktop exec electron .`. Set `VITE_PARTY_SERVER_URL` at build time to enable Listen Together; without it, the build passes and that feature stays unavailable.

## Package

```powershell
$env:VITE_PARTY_SERVER_URL = "https://your-party-server.example"
corepack pnpm --dir apps/web/desktop dist
```

The party-server variable is optional; leave it unset to package the player with Listen Together unavailable. `dist` regenerates the desktop and tray icon files from the supplied waves favicon before packaging.

This writes the installer for the current OS to `release/`. CI (`.github/workflows/desktop.yml`) builds all three OSes:

- **Windows**: NSIS installer (x64)
- **macOS**: DMG (Apple silicon and Intel), ad-hoc signed
- **Linux**: AppImage and .deb (x64)

A push to `main` or a pull request that touches `web/` builds all three and keeps the installers as run artifacts. *Run workflow* does the same on any branch. When a GitHub release is published, the workflow builds with the version from the tag (`v1.10` becomes `1.10.0`) and attaches the installers to that release. A release build needs the repository variable `VITE_PARTY_SERVER_URL`.

The icon is `build/icon.png`, rendered from `apps/web/app/public/favicon.svg` by `corepack pnpm --dir apps/web/desktop icon`. The `dist` command runs this generator automatically.

## Unsigned builds

None of the builds is code-signed yet.

- **Windows**: SmartScreen warns on first run. Choose *More info*, then *Run anyway*.
- **macOS**: Gatekeeper blocks the first launch. Right-click the app, choose *Open*, or run `xattr -cr /Applications/Ciel.app`. A Developer ID and notarization would remove this.
- **Linux**: on distributions that restrict unprivileged user namespaces (Ubuntu 24.04 and later), the AppImage may refuse to start. In that case, use the .deb, or start the AppImage with `--no-sandbox`.
