# Third-party native code

| Folder | Upstream | Version | License |
|---|---|---|---|
| `signalsmith-stretch/` | https://github.com/Signalsmith-Audio/signalsmith-stretch | 1.4.0 (`a670068d`) | MIT (`LICENSE.txt`) |
| `signalsmith-linear/` | https://github.com/Signalsmith-Audio/linear | 0.6.6 | MIT (`LICENSE.txt`) |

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
