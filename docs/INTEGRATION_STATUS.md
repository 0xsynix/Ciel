# Integration status

- This private repository was empty when checked on 2026-12-15. `main` holds only the bootstrap commits (`d6e5bbb`).
- `integration/unified-ciel` holds the unified Ciel tree: the canonical `Ciel-by-haze (1).zip` snapshot plus the approved integrations recorded in [docs/INTEGRATION_MATRIX.md](docs/INTEGRATION_MATRIX.md).
- The supplied ZIPs contain no Git history, so the tree is imported as one commit on top of `main`. No history-preserving rebase was possible.
- No ZIP archives, local credentials, or signing keys are committed.
- Build and test results are recorded in [docs/INTEGRATION_VALIDATION.md](docs/INTEGRATION_VALIDATION.md).

## Open licensing questions

- `apps/android/src/main/res/font/sf_pro_display_*.otf` (Apple SF Pro Display) came with the canonical snapshot and is not listed in `THIRD_PARTY.md`. Its redistribution terms must be resolved before any public release.
- `com.github.cosmictaserdev-creator.Jetpack_SF_Symbols:sfsymbols-android:1.1.1` (app dependency from the canonical snapshot) ships Apple SF Symbols glyphs as Compose vectors. Its POM declares the license only as "Other" with no URL, and Apple's SF Symbols terms limit where the symbols may be used. Resolve before any public release. The web, extension and Electron apps do not use this package.
- The user-supplied waves artwork has no recorded redistribution terms yet.
