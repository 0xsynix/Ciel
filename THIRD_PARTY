# Notices and third-party components

## Legal notice

Ciel by haze is a modified distribution of BitChord (upstream: https://github.com/kushagrasinghx/BitChord, source revision 84e796cd9145d7e4f3ded092b40fcdda0d31b5b2). Original copyright and third-party notices remain applicable. No claim of original authorship or upstream endorsement is made.

Modified on 2026-12-14: project branding, package and protocol identifiers, artwork, release/service configuration, and documentation. The GNU GPL version 3 applies to the project; component-specific notices and licenses remain in their original locations. Distributors must provide Corresponding Source and comply with the applicable licenses.

Upstream credits include the original contributors, BiniLyrics/binimum (lyrics animation), Mornye (USB output reference), and the lyrics providers listed in the upstream documentation. See the upstream revision and retained source headers for attribution details.

## Third-party components

This inventory covers the canonical application and outside material integrated into this local unified tree. `LICENSE`, this file, per-file headers, embedded third-party notices, dependency manifests and lockfiles remain in place.

| Component | Upstream URL and revision | Source and destination | License and attribution | Integration and obligations |
|---|---|---|---|---|
| Ciel canonical application | The supplied ZIP contains no upstream URL or immutable commit identifier. | `Ciel-by-haze (1).zip`, inner `Ciel/`, copied to this repository root. | The archive includes GPL-3.0 `LICENSE`, `NOTICE` and component-specific notices. Copyright attribution follows those retained files. | Canonical project base. Preserve GPL-3.0 terms, existing copyright headers and all notices when modifying or redistributing. |
| Ciel waves artwork | User supplied the assets directly; no external URL or revision was provided. | `CielSource/waves-*`; copied to `assets/` and `Ciel-Desktop app/public/brand/`; used for favicon, launcher vectors, TV banner and social metadata. | No separate asset license was supplied. Redistribution terms are unverified. | The SVGs/PNGs are copied unchanged, except paths are represented as Android vector XML for adaptive icons. Do not publish externally until the user confirms the artwork's redistribution terms. |
| modernc.org/sqlite (and its modernc.org/libc, mathutil, memory deps) | https://gitlab.com/cznic/sqlite, v1.64.0 (Go module) | Go module dependency of `server/` for the Ciel account store. | BSD-3-Clause (modernc.org packages); SQLite itself is public domain. | Linked into the server binary; keep the module license texts with any binary distribution. |
| SF Symbols motion wrapper | No upstream URL or immutable revision was included in `Ciel-source (2).zip`. | Adapted from `Ciel/app/src/main/kotlin/app/ciel/haze/ui/component/SymbolIcon.kt`; destination `apps/android/src/main/java/app/ciel/haze/ui/icons/SymbolIcon.kt`. | The source header states Copyright (C) 2026 Convx Project and GPL-3.0. The header is retained. Full GPL-3.0 text is in repository-root `LICENSE`. The already-present SF Symbols Compose dependency has its own terms in the dependency metadata/notices. | Adapted the motion API and wired it to the Audio Lab effect switches. Preserve the source header and GPL-3.0 terms. |
| SF Symbols for Compose | Maven/JitPack `com.github.cosmictaserdev-creator.Jetpack_SF_Symbols:sfsymbols-android:1.1.1` (no source revision recorded). | App dependency from the canonical snapshot (`apps/android/build.gradle.kts`); used through `ui/icons/SfIcons.kt`, `BrokenHeart.kt` and `SymbolIcon.kt`. | POM license is "Other", no URL. The glyphs are Apple SF Symbols, subject to Apple's SF Symbols license terms. | Unresolved. Keep the dependency's notices; do not extract its glyphs into the web, extension or desktop apps. |
| 8D stereo movement, room reverb and spatial Crossfeed/Speakers modes | No upstream URL or immutable revision was included in `Ciel-by-Haze1.zip`; exact authorship of the two DSP files is not stated. | Adapted from `app/src/main/kotlin/com/haze/ciel/eq/audio/EightDAudioProcessor.kt` and `ReverbAudioProcessor.kt`; destinations `apps/android/src/main/java/app/ciel/haze/playback/audio/EightDAudioProcessor.kt`, `ReverbAudioProcessor.kt`, and the canonical `DspChain.kt`. Phase 2 ported the donor's crossfeed and speaker (spherical-head) modes into `apps/android/src/main/java/app/ciel/haze/playback/SpatialAudioProcessor.kt`. | Donor archive includes GPL-3.0 `LICENSE`. Its credits identify the project as Mochy Music by realidkroo and contributors, but do not identify the DSP file authors. Adapted files record the donor and license. | Adapted algorithms to the canonical in-place Float32 processor contract. PCM16 adapters, donor AudioFx service, native C++ stage engine, the measured HRTF file `assets/stage_hrtf.bin` (no source or license recorded in the donor) and donor tests were not imported. Preserve GPL-3.0. Review exact file authorship/source URL before an external release. |
| NetEase Cloud Music client (protocol) | NeteaseCloudMusicApiEnhanced, https://github.com/NeteaseCloudMusicApiEnhanced/api-enhanced as recorded in the donor; no revision recorded. License text shipped with `Ciel-source.zip`. | Written for Ciel in `shared/.../data/netease/` (WEAPI/EAPI crypto, QR sign-in, search, stream URLs, lyrics, charts, daily picks, play reports, cloud upload), `NetEaseLyrics.kt`, and the app's `NeteaseSource`, `NeteaseAccount`, `NeteaseScrobbler`, `NeteaseCloudUploads` and NetEase UI. | MIT, Copyright (c) 2013-2022 Binaryify. Text shipped at `apps/android/src/main/assets/licenses/NeteaseCloudMusicApiEnhanced-MIT`. The RSA modulus and preset keys are public protocol constants that also appear in the GPL-3.0 `Ciel-source (1).zip` donor. | Endpoints, field names and constants follow the MIT client; the Kotlin is Ciel's own. `Ciel-source.zip`'s AGPL `OfficialNeteaseClient.kt` and `NeteaseCloudUpload.kt` were read for protocol facts only; no code was copied. QR sign-in only: password and SMS sign-in need the excluded NetEase SDK. Keep the MIT notice with any distribution. |
| Discord application identifier | User supplied ID `1582195030787887228`; no source revision applies. | Configured in `shared/.../DiscordApplication.kt` and `Ciel-Desktop extension/lib/discord.ts`. | Identifier only; no third-party source code, SDK, secret token or credential copied. | Public identifier used by the existing Rich Presence integration. |
| Liquid Glass renderer (Kyant0/backdrop) | https://github.com/Kyant0/backdrop, v2.0.0 (`io.github.kyant0:backdrop`) | Vendored in the canonical snapshot at `apps/android/src/main/java/app/ciel/haze/ui/components/backdrop/` (KMP sources merged into one Android source set, package renamed, resolution scale added). | Apache-2.0, Copyright 2025 Kyant0. Full text: `apps/android/src/main/assets/licenses/Apache-2.0` (added in Phase 7; the canonical snapshot shipped none). File headers retained. | Source copy with modifications noted in its headers. Apache-2.0 §4: keep the license text and the modification notices with any distribution. |
| Glass material values (NEORUAA/Glasmio) | https://github.com/NEORUAA/Glasmio, 0.1.7 | Numeric values only (per-material saturation, black and white points, dark roll-off, shadow radius, offset and opacity), re-expressed in `apps/android/src/main/java/app/ciel/haze/ui/components/LiquidGlass.kt` (`GlasmioFace`). No Glasmio code or dependency. | Apache-2.0. Full text: `apps/android/src/main/assets/licenses/Apache-2.0`. | Attribution kept in the file header and here. |
| Liquid Glass integration glue | EchoMusicApp/Echo-Music (`GlassEffectConfig`, `Modifier.liquidGlass`); no revision recorded. | Canonical snapshot, `apps/android/src/main/java/app/ciel/haze/ui/components/LiquidGlass.kt`. | GPL-3.0, per the file header. | Adapted in the canonical app; Phase 4 rewired it to the shared `GlassTuning` system. Preserve the header and GPL-3.0. |
| Liquid Glass "Vivid" preset values | No upstream URL or revision in `Ciel-source (2).zip`. | Default values of `Ciel/app/src/main/kotlin/app/ciel/haze/AppGlassConfig.kt` (blur, lens height and amount, vibrancy, opacities) became the `GlassPreset.Vivid` tuning in `shared/core/src/commonMain/kotlin/app/ciel/haze/data/settings/GlassTuning.kt` (Phase 4). | Donor header: "Convx Project (C) 2026, Licensed under GPL-3.0". | Eight numeric defaults only; no code copied. GPL-3.0 applies through the repository `LICENSE`. |
| iOS-style overscroll | https://github.com/cosmictaserdev-creator/Convx (`IosOverscroll.kt`); no revision recorded. | Canonical snapshot, `apps/android/src/main/java/app/ciel/haze/ui/utils/IosOverscroll.kt`. | GPL-3.0, per the file header. | Adapted in the canonical app. Preserve the header. |
| USB bit-perfect output (Mornye) | https://github.com/mornyeapp/Mornye; no revision recorded. | Canonical snapshot, `apps/android/src/main/java/app/ciel/haze/playback/audio/bitperfect/`. | Per the retained file headers and the credit above. | Adapted in the canonical app. Preserve the headers and the credit above. |
| AutoMix DJ engine | https://github.com/heydavidf/automix, Copyright (C) 2026 David Finnegan; essentia.js (AGPL-3.0, Music Technology Group, UPF) and idb (ISC). | Web implementation in [Ciel-Desktop](https://github.com/diimhaze/Ciel-Desktop). | AGPL-3.0 and component notices in that repository. | The web app offers its corresponding source through Settings. Android downloads model assets from the separate aimodels release. |
| DST (DSD) decoder | https://github.com/wichers/dsd-nexus, commit `b3f443d4c42ccf52806eb57def3b3a34805714bd`, derived from Peter Ross's FFmpeg DST decoder. | Canonical snapshot, `apps/android/src/main/cpp/dsd/dst/`, built as `libbitchord_dst.so`. | LGPL-2.1-or-later: `apps/android/src/main/cpp/dsd/dst/COPYING.LGPL-2.1`, `NOTICE`. | Kept as a separate shared library so it can be replaced; modifications listed in its `NOTICE`. |
| Signalsmith Stretch and Linear | Signalsmith Audio (versions in `shared/native/third_party/*`). | Canonical snapshot, `shared/native/third_party/signalsmith-stretch/`, `signalsmith-linear/`. | MIT: each folder's `LICENSE`. | Unmodified source. Keep the MIT notices. |
| Oboe | https://github.com/google/oboe, tag 1.11.2 | Downloaded by CMake `FetchContent` at build time (`apps/android/src/main/cpp/CMakeLists.txt`); not stored in the repository. | Apache-2.0: `apps/android/src/main/assets/licenses/Apache-2.0`. | Linked into the native audio library; keep the license with binaries. |
| all-MiniLM-L6-v2 (Ciel Intelligence text model) | https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2; ONNX int8 export https://huggingface.co/Xenova/all-MiniLM-L6-v2 at `751bff37182d3f1213fa05d7196b954e230abad9`. | Not in the repository or the APK. Published as assets of the GitHub release `AiModels` and downloaded on request by `app/.../ai/ModelCatalog.kt`, pinned by size and SHA-256. | Apache-2.0. Notice in the release's `MODEL_LICENSES.txt`. | Weights redistributed unmodified. Keep the licence notice with the release. |
| Real-ESRGAN realesr-general-x4v3 (Ciel Intelligence artwork model) | https://github.com/xinntao/Real-ESRGAN; ONNX export from Qualcomm AI Hub Models v0.69.0 (`real_esrgan_general_x4v3-onnx-float.zip`). | As above: release `AiModels` assets, downloaded on request. | BSD-3-Clause, Copyright (c) 2021 Xintao Wang. The Qualcomm zip carries no licence file; the upstream licence text is in the release's `MODEL_LICENSES.txt`. | Weights redistributed unmodified. BSD-3 requires the notice with binary redistribution. |
| Chromaprint 1.6.2 (song recognition) | https://github.com/acoustid/chromaprint, release v1.6.2 (`chromaprint-1.6.2.tar.gz`). | Library sources vendored under `shared/native/third_party/chromaprint`; built into `libciel_fingerprint.so`. | MIT for Chromaprint's own code; its bundled FFmpeg resampler is LGPL-2.1, so the library as a whole is LGPL-2.1: `shared/native/third_party/chromaprint/LICENSE`. | LGPL-2.1 code combined into a GPL-3.0 app (permitted by LGPL-2.1 section 3). Keep LICENSE with the source. |
| kissfft (inside Chromaprint) | https://github.com/mborgerding/kissfft, as bundled with Chromaprint 1.6.2. | `shared/native/third_party/chromaprint/src/3rdparty/kissfft`. | BSD-3-Clause: `shared/native/third_party/chromaprint/src/3rdparty/kissfft/COPYING`. | Keep the notice with binaries. |

## Reviewed sources not imported

- `Ciel-source (2).zip` remains isolated except for the adapted symbol wrapper and the Vivid preset values listed above. Its glass renderer and settings code were not merged.
- `Ciel-source (1).zip` and `Ciel-source.zip` remain isolated apart from the NetEase protocol facts above. The NetEase SDK (`com.netease.*`), its certificate, native libraries and `NeteaseLoginSecurity` are excluded pending API-use and redistribution review, so NetEase password and SMS sign-in are not available.
- `Ciel-by-haze.zip` contains a separate Qt/QML/C++/Rust project and separately licensed adaptive-mix material. Nothing from it was imported.
- `ciel-clean.zip` is an additional comparison snapshot and has not been integrated.

The full GPL-3.0 text is retained at repository-root `LICENSE`. The seven original ZIPs and their notices are preserved outside the repository alongside the extracted donor trees. The ZIP snapshots do not provide immutable upstream revisions. Components with missing upstream URLs, exact authorship or asset-specific terms are identified above and should be reviewed before external redistribution. This inventory does not grant rights beyond the applicable licenses and user permissions.


# Third-party native code

| Folder | Upstream | Version | License |
|---|---|---|---|
| `signalsmith-stretch/` | https://github.com/Signalsmith-Audio/signalsmith-stretch | 1.4.0 (`a670068d`) | MIT (`LICENSE`) |
| `signalsmith-linear/` | https://github.com/Signalsmith-Audio/linear | 0.6.6 | MIT (`LICENSE`) |

Copied verbatim; the Automix loop mix (`native/loopmix/`) is the only user.
Signalsmith Stretch includes `signalsmith-linear/stft.h`, which resolves
against this folder.

## Fetched at build time

| Library | Upstream | Version | License | Used by |
|---|---|---|---|---|
| ONNX Runtime | https://github.com/microsoft/onnxruntime | 1.32.0 (commit pinned in `native/onnxruntime/build.ps1`) | MIT | Reduced-operator AAR at `app/libs/onnxruntime-android-1.32.0-automix.aar` |
| Oboe | https://github.com/google/oboe | 1.11.2 (SHA-256 pinned in `app/src/main/cpp/CMakeLists.txt`) | Apache-2.0 | `libciel_exclusive.so` (AAudio exclusive output) |
| libusb | https://github.com/libusb/libusb | 1.0.30 (SHA-256 pinned in `app/src/main/cpp/CMakeLists.txt`) | LGPL-2.1-or-later | `libciel_usb.so` (direct USB output) |

The ONNX Runtime AAR starts from the matching Maven artifact, then replaces
`libonnxruntime.so` with a reduced build that retains the operators Ciel's
models require. `build.sh` is the Linux entry point; `build.ps1` builds from
Windows. Both scripts keep source, Python packages, build trees, and outputs in
the Ciel work folder.

## Adapted code

The bit-perfect output (`app/src/main/cpp/bitperfect/`,
`app/src/main/java/app/ciel/haze/playback/audio/bitperfect/`) adapts
parts of [Mornye](https://github.com/mornyeapp/Mornye), Copyright 2026 zarzet,
licensed LGPL-3.0-only. Each adapted file names its Mornye source and keeps
that license in its header. The direct USB driver's realtime arithmetic has
host tests in `app/src/main/cpp/bitperfect/tests/` (see the build line at the
top of the file); its descriptor and volume logic is tested from JUnit.


## Chromaprint

Chromaprint 1.6.2, from https://github.com/acoustid/chromaprint/releases/tag/v1.6.2
(chromaprint-1.6.2.tar.gz). Only the library sources, with kissfft and the
internal avresample; tests, tools and the other FFT back ends are left out, and
src/config.h is hand-written. Chromaprint is MIT; its bundled FFmpeg resampler is
LGPL-2.1, so the library as a whole is LGPL-2.1 (see LICENSE). kissfft is
BSD-3-Clause (src/3rdparty/kissfft/COPYING).
