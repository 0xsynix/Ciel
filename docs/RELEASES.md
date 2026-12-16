# Android and TV releases

The Android releases workflow runs on every push to `main`. It builds signed
phone and TV APKs and publishes a GitHub prerelease. Older releases are deleted
only when both their nightly tag and Ciel release metadata match. Stable
releases and unrelated prereleases, including model assets, are preserved.

Configure the repository Actions secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS` and `KEY_PASSWORD` using the existing production signing key.
Without these secrets the workflow fails before publishing. The same key must
sign every update to an installed app.

Run **Android releases** manually with channel **stable** to promote a build
from the current branch. The version defaults to the next stable patch and can
be set explicitly. The workflow uses the latest stable release metadata as its
baseline. Local builds default to the values in `build.gradle.kts`.

Stable installations follow stable releases by default. Enable **Nightly
updates** in Settings to follow prereleases. An installed nightly enables this
preference by default and retains it after promotion to stable.

For example, stable 2.0.0 can be followed by nightly 2.0.1 and 2.0.2, stable
2.0.1, and nightly 2.0.2. Android version codes increase on every published release,
including promotion, so the corresponding codes can be 1, 2, 3, 4 and 5.
Failed builds do not advance the version. The release tag includes the run number to
uniquely identify nightlies.
