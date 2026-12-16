> Historical validation record. Web and desktop now live in [Ciel-Desktop](https://github.com/diimhaze/Ciel-Desktop).

# Ciel integration validation

## Current results

| Area | Result | Notes |
|---|---|---|
| Repository inputs | Inspected | Seven source archives are preserved in the Ciel workspace. Replay import coverage and format limitations are listed in [REPLAY_BACKUP_COMPATIBILITY.md](REPLAY_BACKUP_COMPATIBILITY.md). |
| Web workspace typecheck | Passed | `pnpm -r typecheck` passed for shared, desktop, extension, and app packages. |
| Web workspace tests | Passed | Final `pnpm -r test`: shared 9, desktop 26, app 268; 303 tests total. |
| Web workspace production build | Passed with warnings | `pnpm -r build` built app, Electron main/preload, and default Chrome/Firefox extensions. With `$env:DISCORD_PRESENCE='1'`, `pnpm --filter @ciel/extension build` also built the Discord entrypoint for Chrome and Firefox. Build notes: unset `CIEL_ADDON_AUTH_URL` and `VITE_PARTY_SERVER_URL`, large app chunks and externalized Node modules from `essentia.js`; the Chrome relay is Firefox-only. |
| Electron app bundle | Passed with warnings | `pnpm --filter @ciel/desktop build:app` passed. It includes the renderer and Electron main/preload. Same unset auth/party environment variables and bundler warnings apply. |
| Electron Windows installer | Passed; unsigned | `pnpm --filter @ciel/desktop dist` generated `apps/web/desktop/release/Ciel-1.10.0-win-x64.exe` and its block map on this Windows x64 host. macOS and Linux installers were not built in this pass. |
| Dependencies | No outdated workspace packages reported | `pnpm outdated --long` returned no outdated packages. The repository pins pnpm 12.29.0 while the installed CLI is pnpm 11.25.0; use the pinned version for reproducible installs. |
| Android mobile | Build, unit tests and lint passed | `:app:assembleProdDebug`, `:app:testProdDebugUnitTest` and `:app:lintProdDebug` completed. Lint: 0 errors, 782 warnings (was 157 errors before Phase 1; see below). |
| Android TV | Build, unit tests and lint passed | `:tv:assembleProdDebug`, `:tv:testProdDebugUnitTest` and `:tv:lintProdDebug` completed. Lint: 0 errors, 794 warnings (was 160 errors before Phase 1; see below). |
| Go backend | Passed | `go test ./...` passed for backend, codes, config, hub, party, presence, and protocol packages. |
| GitHub delivery | Pushed | The unified tree is on `integration/unified-ciel` in `diimhaze/ciel` (pushed through Git Credential Manager). There is no upstream history to rebase on; the branch starts from the bootstrap commits on `main`. No pull request yet (Phase 8). |
| Replay and backup import/history | Passed in unit tests | Desktop tests cover Ciel/Daze JSON and gzip, per-session history, dated logs, lifetime cache counters, Haze `.backup` ZIP, Ciel and Room SQLite formats, and monthly-only play counts. Android buckets remain backward-compatible with old JSON and round-trip individual session entries. |
| Audio DSP | Unit tests included in Android app test pass; device check not run | The Android app unit-test task passed. Audio-thread headroom, long-session stability, and effects behavior on physical devices remain unverified. |
| NetEase provider | Not integrated | Donor SDK, certificate, and native artifacts remain excluded pending permitted API use and redistribution review. |
| Ciel social sign-in and write authorization | Not implemented | The inspected baseline does not provide a unified Ciel account session or server-side authorization for protected social mutations. |
| Supplied waves artwork rights | Unverified for redistribution | Artwork is used locally as requested. No separate license or attribution terms were included with the assets. |
| Runtime/device smoke tests | Not run | Builds and unit tests do not establish playback, OAuth, remote navigation, or behavior on physical devices/emulators. |
| Google OAuth and Drive sync | Incomplete | The Google client and sign-in setup exist, but the Drive app-data consent scope still needs to be saved in Cloud Console. Monthly Drive sync only sends dated Replay buckets. |
| Discord extension entrypoint | Opt-in build passed | With `DISCORD_PRESENCE=1`, the Chrome and Firefox extension builds include `discord.html` and its script. The standard build intentionally omits Discord presence unless enabled. |

## Baseline re-run, 2026-12-15 (Claude Code, Phase 0)

Re-run on the same Windows x64 host with JDK 21.0.13.1 (Temurin), Go 1.27.5, Gradle 9.9.4, Node 26.15.0 and pnpm 12.29.0 (now matching the `packageManager` pin). Logs are in the workspace `reports/baseline-2026-12-15/`, outside the repository.

| Command | Result |
|---|---|
| `:app/:tv:assembleProdDebug` | Passed |
| `:app/:tv:testProdDebugUnitTest --rerun` | Passed: app 1714 tests (1 skipped), tv 16 |
| `:app/:tv:lintProdDebug --continue` | Failed as recorded above: app 157 errors, tv 160 |
| `go test -count=1 ./...` | Passed |
| `pnpm install --frozen-lockfile`, `pnpm -r typecheck`, `pnpm -r test`, `pnpm -r build`, `pnpm --filter @ciel/desktop build:app` | Passed; 303 tests (shared 9, desktop 26, app 268) |

No differences from the Codex results above were found. CI workflows now use JDK 21, Node 26 and the `prodDebug` tasks above.

## Phase 1 lint fixes, 2026-12-15 (Claude Code)

All mobile and TV lint errors were fixed in the shared `apps/android/src/main` code and resources, with no lint baseline or lint config change. Changes:

- `LocalContextGetResourceValueCall` (86): composables read strings through `LocalResources.current` (or `stringResource`) instead of `LocalContext.current`.
- `MissingQuantity` (29): added Hebrew `two` and Polish `few`/`many` plural items.
- `StateFlowValueCalledInComposition` (14): `collectAsStateWithLifecycle()` instead of `.value`.
- `NonObservableLocale` (10): `LocalLocale.current.platformLocale` instead of `Locale.getDefault()`.
- `StringFormatInvalid` (1): `shelf_100_on_repeat` is marked `formatted="false"` (a literal `%`).
- `RestrictedApi` (1): the X-Requested-With allow-list call no longer checks the library-internal feature constant; the call throws when the feature is missing and is already inside `runCatching`. Lint now shows a `RequiresFeature` warning there instead.
- TV only: `LocalActivity` instead of casting `LocalContext` (`ContextCastToActivity`, 1), and `TvActivity` uses the same media3 `UnstableApi` file annotation as `MainActivity` (`UnsafeOptInUsageError`, 2).
- `ImpliedQuantity` (16): the only suppression, approved by the user. `tools:ignore="ImpliedQuantity"` is set on `replay_year_{minutes,songs,artists,albums}_word` in `values-fr`, `values-hi`, `values-pt` and `values-ru`. These strings hold only the word because the Replay Year slides draw the number as a separate animated count, so a `one` form that covers several numbers (fr/hi/pt: 0 and 1; ru: 1, 21, 31 and so on) is correct.

| Command | Result |
|---|---|
| `:app/:tv:lintProdDebug --continue` | Passed: 0 errors; warnings app 782, tv 794 |
| `:app/:tv:assembleProdDebug` | Passed |
| `:app/:tv:testProdDebugUnitTest --rerun` | Passed: app 1714 tests (1 skipped), tv 16 |

CI (`check.yml`) now runs the same lint tasks.

## Phase 2 audio, 2026-12-15 (Claude Code)

- `SpatialAudioProcessor` now has three modes: Widen (the original effect, unchanged), Crossfeed and Speakers, ported from the `Ciel-by-Haze1.zip` donor into the canonical Float32 chain. Speakers uses an analytic spherical-head model, not measured HRTF data, and the UI says so.
- New controls: amount (wet/dry), crossfeed cutoff and feed, speaker angle. They persist in `AppSettings.spatialTuning` (clamped on load and save) and show in Audio Lab, which also gained a reset per section.
- Toggling or changing the amount glides over 20 ms. Once the glide reaches zero the stage reads no samples, so the idle chain stays bit-exact. Retuning keeps filter state, so dragging a slider does not click. Non-finite input is zeroed before it can reach filter state. Mono and multichannel blocks pass through untouched.
- The chain order is unchanged and documented in `DspChain`: karaoke, 8D, spatial, reverb, EQ, transition, loudness (limiter last). The limiter now stays engaged while spatial glides out.
- Removed the 16-bit `BaseAudioProcessor` path of the spatial stage. Nothing used it, because the service runs every effect through `DspChain` in `PrecisionAudioSink`.
- TV: the Spatial Audio switch was wired to `TvSpatialAudioEngine`, a platform `Virtualizer` whose `attach()` was never called, so the switch did nothing. Both TV switches now drive `AppSettings.spatialAudio`, the same stage the phone uses. `TvSpatialAudioEngine.kt` is unreferenced but kept until its deletion is approved.
- Not ported, by decision: the donor native C++ FX/stage engine (a separate NDK plugin host, not needed for these effects); its multichannel-to-binaural downmix (the in-place chain cannot change channel count); its measured HRTF file `assets/stage_hrtf.bin` (no source or license recorded anywhere in the donor).
- New tests: `SpatialModesTest` (10): crossfeed frequency behaviour, speaker interaural delay, bypass transparency per mode, zero amount, toggle glide, retune continuity, NaN recovery, sample-rate change, mono/multichannel passthrough, clamping. Not run: device listening tests and audio-thread timing on hardware.


Phase 2 results (run in this session):

| Command | Result |
|---|---|
| `:app/:tv:assembleProdDebug` and `:app/:tv:lintProdDebug --continue` | Passed (lint aborts on errors; none) |
| `:app:testProdDebugUnitTest --rerun` | Passed: 1724 tests, 1 skipped, 0 failures |
| `:tv:testProdDebugUnitTest --rerun` | Passed: 16 tests, 0 failures |

## Phase 3 SF Symbols motion, 2026-12-15 (Claude Code)

- `sharedUi` `rememberReducedMotion()` joins the app's Reduce animation setting with the system animator scale. `SymbolIcon` uses it by default, and the two menus that duplicated the check now call it.
- `Modifier.symbolBounce(key, play)` in `sharedUi` gives plain-vector glyphs one bounce on a state change, never on first show. Used on the player's `CircleGlyph` (the favorite star bounces when it turns on, portrait and landscape) and on the queue's shuffle/repeat pills.
- Per-layer SF bounce stays limited to `SymbolIcon` users (the 8D and reverb settings rows), because the player glyphs are custom vectors, not SF Symbol objects.
- Web: the favorite star bounces once after a successful like (CSS `animate-symbol-bounce`). The existing global `prefers-reduced-motion` rule turns it off. Shuffle, repeat and skip already had pulse-driven motion.
- Licensing: the SF Symbols Compose package's license is undeclared ("Other") and the glyphs fall under Apple's SF Symbols terms. Logged in `THIRD_PARTY.md` and `INTEGRATION_STATUS.md`. No SF glyphs were added to the web apps.
- New test: `SymbolMotionPolicyTest`. Not verified on a device: how the bounces look.

Phase 3 results (run in this session):

| Command | Result |
|---|---|
| `:app/:tv:assembleProdDebug`, `:app/:tv:lintProdDebug --continue` | Passed |
| `:app:testProdDebugUnitTest --rerun` / `:tv:testProdDebugUnitTest --rerun` | Passed: app 1726 (1 skipped), tv 16 |
| `pnpm -r typecheck`, `pnpm -r test`, `pnpm -r build` in `web/` | Passed: 303 tests (shared 9, desktop 26, app 268) |

## Phase 4 Liquid Glass, 2026-12-15 (Claude Code)

- One material system in `shared/core/src/commonMain/.../data/settings/GlassTuning.kt`. `GlassTuning` holds the user's sliders. `GlassPreset` has Ciel (the canonical constants, still the default), Vivid (the Convx donor's `AppGlassConfig` defaults), Frosted and Clear. `GlassMaterial` covers nav bar, tab bar, floating control, player, card, menu, sheet and modal. `resolveGlass` is the only place these meet accessibility and device state.
- Rules in `resolveGlass`: reduced transparency means opaque everywhere. Only bars and floating controls refract, and only on phones. Menus, sheets and modals keep an opacity floor (0.70–0.80) for text. Performance mode drops the lens and frosts at 16 dp or more. TV blur is capped at 12 dp with no lens. Watch is opaque.
- Android: `Modifier.liquidGlass(material = ...)` draws from `rememberGlassSpec`. Reduced transparency is the app's "Reduce dynamic blur" or the system's high-contrast text (Android has no reduce-transparency switch). The tab bars use the TabBar material. Settings → Liquid Glass → Glass tuning opens presets, sliders and a reset. The global switch is still `AppSettings.liquidGlass`.
- Contrast: `glassWantsWhiteContent` composites the tint over what is behind it and picks black or white ink. The test sweeps greys and saturated colours and checks at least 4.5:1 (WCAG AA).
- HDR: the app never puts its window in an HDR colour mode, so glass composites in SDR. HDR artwork is tone-mapped by the system before it reaches the backdrop. There is nothing extra to adapt today; if an HDR window mode is added, highlight brightness must be capped then.
- Web/Electron: `lib/glass.ts` sets `data-glass` on `<html>`. Off (opaque materials, no `backdrop-filter` anywhere) under `prefers-reduced-transparency`, `prefers-contrast: more`, no backdrop-filter support, or the user's choice (the setting arrives with Phase 6c). The existing increased-contrast colour tweaks stay.
- Desktop: Electron renders CSS, so the Compose Desktop/Skiko backdrop instability in the donor notes does not apply.
- Tests: `GlassTuningTest` (7, shared JVM, now also run in CI) and `glass.test.ts` (5). Screenshot/golden tests are not added yet. There is no screenshot framework in the repo, and Phase 6c needs one for its extreme-theme screenshots, so both get one setup there.

Phase 4 results (run in this session):

| Command | Result |
|---|---|
| `:app/:tv:assembleProdDebug`, `:app/:tv:lintProdDebug --continue` | Passed |
| `:shared:jvmTest --rerun` | Passed: 251 tests |
| `:app:testProdDebugUnitTest --rerun` / `:tv:testProdDebugUnitTest --rerun` | Passed: app 1726 (1 skipped), tv 16 |
| `pnpm -r typecheck`, `pnpm -r test`, `pnpm -r build`, `pnpm --filter @ciel/desktop build:app` | Passed: 308 tests (shared 9, desktop 26, app 273) |

## Phase 5 Ciel accounts, 2026-12-15 (Claude Code)

- Decision: the Ciel account does not store likes, follows or library items. Those writes go to YouTube Music, which authorizes them with the user's own session. Storing a second copy would be a second music service, which the plan rules out. The Ciel server enforces authorization on its own account routes: profile sync, sessions and account deletion. Each one answers 401 to a missing, forged, expired or revoked token (`TestEveryAccountRouteRefusesWithoutALiveSession`).
- Sign-in gate: guests see like, dislike, save, follow and create-playlist controls. Tapping one opens the gate, which holds the action, and the action runs once after sign-in. A hold older than 10 minutes is dropped. Shared logic: `SignInGate` in Kotlin and `signInGate.ts` on the web.
- Platforms:
  - Phone: browser and `ciel://auth/callback` with PKCE; session in the encrypted store, no plaintext fallback.
  - TV: device code with QR.
  - Desktop: system browser to a loopback port; session encrypted with safeStorage.
  - Web: redirect to `/auth/callback`; session in localStorage. This is a `shortcut:`, since an HttpOnly cookie needs the site and the server on one site.
  - Extension: serves the site, so it uses the site's account.
- Session expiry, revocation and account switching: every client treats a 401 as signed out. Clients re-check the session when the account screen opens, which catches "sign out everywhere" and account deletion. Signing in with another provider replaces the stored session.
- Needs the user (not done; console changes): create a Google web OAuth client and register `<origin>/api/auth/google/callback`; register `<origin>/api/auth/discord/callback` in the Discord app; give the server a persistent disk and set `CIEL_ACCOUNTS_DB`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` and `DISCORD_CLIENT_SECRET`. Until then, every client shows accounts as unavailable.
- Known gaps: the gate's reason text ("like songs") is English inside translated sentences. Pending logins live in memory (a `shortcut:`, fine for the single Render instance).

Phase 5 results (run in this session):

| Command | Result |
|---|---|
| `go vet ./...`, `go build`, `go test ./... -count=1` (backend) | Passed: every package, including the 9 `accounts` tests |
| `pnpm -r typecheck`, `pnpm -r test`, `pnpm -r build`, desktop `build:app` | Passed: 317 tests (shared 15, desktop 26, app 276) |
| `:app/:tv:assembleProdDebug`, `:app/:tv:lintProdDebug --continue` | Passed (the first run failed on a missing TV import and untranslated gate strings; both fixed) |
| `:shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest --rerun` | Passed: shared 256, app 1726 (1 skipped), tv 16 |
| After review fixes (device-code form, process-scope callback): `go test ./...`, Android assemble + lint, unit tests | Passed: accounts tests incl. bare and typed codes; build+lint exit 0; app 1726, tv 16, shared 256 |

## Phase 6 NetEase provider, 2026-12-15 (Claude Code)

- New `SourceKind.NETEASE` source (off by default; an existing install gains it switched off), QR sign-in on phone (Settings, and when the source is switched on signed out) and TV (Settings), session cookies in the encrypted store only, trial clips refused as streams, NetEase as a word-synced lyrics provider.
- "Show NetEase features" (phone Appearance, TV Display; off by default): NetEase charts and daily picks on Home (phone and TV), play reports to the NetEase account, and on phone an "Upload to NetEase cloud" action for device files. The upload token only goes to a `*.127.net` NetEase storage host.
- Not available: password/SMS sign-in (needs the excluded NetEase SDK), web, extension and desktop. Live NetEase calls were not exercised in this session; all checks below use recorded responses and fakes.
- Review fixes: WEAPI requests now carry `csrf_token` from the `__csrf` cookie, as the MIT client does; Home rows are loaded once per process and source/sign-in state instead of on every scroll back.

Phase 6 results (run in this session):

| Command | Result |
|---|---|
| `:app/:tv:assembleProdDebug`, `:app/:tv:lintProdDebug --continue`, `:sharedUi:compileKotlinJvm` | Passed |
| `:shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest` | Passed: shared 296 (NetEase incl. lyrics 40), app 1743 (1 skipped; NetEase 16), tv 16 |
| Note | `TvSettingsPinTest.testLegacyPlaintextPinMigration` failed once and passed on rerun: it asserts the random-salted hash never contains the digits "1234", which happens by chance. Existing flaky test, not changed here. |
| Not run | Web/desktop pnpm suites (no web code changed); live NetEase calls; device smoke tests (Phase 8) |

## Phase 6c customization, 2026-12-15 (Claude Code)

- One schema (`CustomizationSchema.kt`): 164 profile keys in 7 sections plus the JioSaavn and NetEase source switches; secrets, device-bound account details and internal state are excluded. Tests keep the TypeScript copy (`TsMirrorTest`) and the inventory tables in `docs/CUSTOMIZATION.md` (`DocMirrorTest`, `InventoryCoverageTest`) equal to it.
- Phone: Settings → Your data → Customization (export a file, import with a preview of what changes and what is skipped, reset a section or everything, performance warnings). TV: Settings → Reset Customization; it applies its share of any profile. Web and desktop: Settings → Account & Integrations → Customization. Extension: no profile keys, documented as unsupported.
- Ciel account sync on phone, TV and web: the account's copy wins on a device's first sync; later local edits are pushed with the other devices' keys kept. Drive backup is unchanged and separate.
- The backend now exposes `X-Ciel-Updated-At` through CORS; without it the web app could not see that the account copy was newer.
- NetEase and Ciel account text (dialogs, Home rows, cloud upload, errors, settings rows) moved to string resources in all 20 locales. TV row titles stay English like the rest of the TV UI.
- Review fixes: the web re-sets only settings whose value changes (re-setting crossfade had turned the web-only Automix off on every pull); a web push keeps lyric sources the web has no provider for (NetEase), which the phone would otherwise read as switched off; the web syncs at start, on sign-in and when the tab is hidden or shown, not only on the Settings page; failed account sign-ins are logged before the generic message.
- Open decision for the owner: a contrast floor for glass opacity (warn only, or enforce 4.5:1). The code warns only, marked with a `shortcut:` comment.

Phase 6c results (run in this session):

| Command | Result |
|---|---|
| `:shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest` | Passed: shared 329, app 1753 (1 skipped), tv 16 |
| `:app/:tv:assembleProdDebug`, `:app/:tv:lintProdDebug --continue` | Passed |
| `pnpm -r typecheck`, `pnpm -r test`, `pnpm -r build` (web) | Passed: shared 22, desktop 26, app 285 |
| `go test ./...` (backend) | Passed |
| Manual, built-in browser on the Vite dev server | Customization section renders; importing a profile with `crossfade_seconds: 99` and a phone-only key showed "2 settings will change", the clamp and the skipped key; applied values were stored (12 s, light theme); Reset everything restored the defaults |
| Not run | Live account sync against a deployed server; the phone and TV editors on a device or emulator; extreme-theme screenshots from `docs/fixtures/profile-extreme-*.json` (Phase 8) |

## Phase 7 docs, licenses and release builds, 2026-12-15 (Claude Code)

- `THIRD_PARTY.md` now lists every bundled third-party piece, including ones the canonical snapshot carried without an entry: the vendored Kyant0/backdrop renderer (Apache-2.0), the Echo-Music glass glue and the Convx overscroll (GPL-3.0), the Mornye USB code, the AutoMix web DJ engine (AGPL-3.0), the DST decoder (LGPL-2.1-or-later), Signalsmith (MIT) and Oboe (Apache-2.0, downloaded at build time). The Apache-2.0 text the snapshot lacked is now at `apps/android/src/main/assets/licenses/Apache-2.0.txt`, copied verbatim from a package on disk.
- Open licensing decision: AutoMix is AGPL-3.0, whose §13 requires offering source to people who use the web player over a network. Its notice assumes a public repository; `diimhaze/ciel` is private.
- `BUILD_AND_CONFIGURATION.md` covers one release build per platform, signing, and the account server's environment variables; the stale lint and validation paragraph is gone. The extension's Discord note now matches the build flag (on for the site's builds, off for store builds).
- Signing: no keystore exists in this workspace and none was made. The phone release APKs are unsigned. The TV release falls back to the debug key (canonical `apps/tv/build.gradle.kts`, kept as is: installable, but must not be distributed, since updates signed with the real key would not install over it).

Phase 7 release builds (run in this session):

| Deliverable | Command | Result |
|---|---|---|
| Android phone | `:app:assembleProdRelease` | Passed: `app-prod-universal-release-unsigned.apk` (134 MB) plus per-ABI splits |
| Android TV | `:tv:assembleProdRelease` | Passed: `tv-prod-universal-release.apk` (98 MB, debug-signed) plus per-ABI splits |
| Web app | `pnpm --filter ./app build` | Passed: `apps/web/app/dist` |
| Browser extension | `pnpm --filter ./extension exec wxt zip` | Passed: `cielextension-0.4.7-chrome.zip` (28 kB) |
| Desktop | `pnpm --filter ./desktop dist` | Passed: `Ciel-1.10.0-win-x64.exe` (NSIS, x64) |
| Not run | macOS and Linux desktop packages (need those systems); signed builds (need the owner's keystore) | |

## Phone smoke test, 2026-12-15 (Claude Code)

Run in this session after removing the watch target: `:shared:jvmTest` 329, `:app:testProdDebugUnitTest` 1752 (1 skipped), `:tv:testProdDebugUnitTest` 16, `:app/:tv:assembleProdDebug` and `:app/:tv:lintProdDebug` passed.

On the `Ciel_API_37` emulator (x86_64, prod debug APK):
- Passed: install and launch with no crash; onboarding (name, skip sign-in); Home loads live shelves; search returns results; a track plays (system audio shows the player started, the position advances, synced lyrics show); Settings lists its categories; Backup and Restore → Customization profile opens its export, import and reset menu; the NetEase QR sign-in shows a live code.
- Found: declining the Bluetooth permission leaves the Audio output button doing nothing (`AudioOutput.kt` opens the sheet only when the permission is granted). The bundled FFmpeg decoder fails to load on x86_64 (`ff_psdsp_init_x86` missing), so the emulator plays through the platform decoder.
- Not done: importing the extreme-glass profile and the extreme-profile screenshots; touches from the emulator window interfered with the scripted run, which was stopped there.

## Reproducible commands

Run from the repository root with the required SDKs installed:

- Web typecheck: `pnpm -r typecheck` from `web/`
- Web tests: `pnpm -r test` from `web/`
- Web build: `pnpm -r build` from `web/`
- Electron application build: `pnpm --filter @ciel/desktop build:app` from `web/`
- Windows installer on Windows x64: `pnpm --filter @ciel/desktop dist` from `web/`
- Android builds and tests: `gradlew.bat :app:assembleProdDebug :tv:assembleProdDebug :app:testProdDebugUnitTest :tv:testProdDebugUnitTest`
- Android lint: `gradlew.bat :app:lintProdDebug :tv:lintProdDebug`
- Go backend tests: `go test ./...` from `server/`

Android build, unit-test and lint tasks pass for all three modules. Device/emulator smoke tests and OAuth flow testing remain separate validation work.
