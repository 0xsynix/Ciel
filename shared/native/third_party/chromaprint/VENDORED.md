Chromaprint 1.6.2, from https://github.com/acoustid/chromaprint/releases/tag/v1.6.2
(chromaprint-1.6.2.tar.gz). Only the library sources, with kissfft and the
internal avresample; tests, tools and the other FFT back ends are left out, and
src/config.h is hand-written. Chromaprint is MIT; its bundled FFmpeg resampler is
LGPL-2.1, so the library as a whole is LGPL-2.1 (see LICENSE.md). kissfft is
BSD-3-Clause (src/3rdparty/kissfft/COPYING).
