# Release approval

Pushes to `main` request a nightly in GitHub Actions. The `release-approval`
environment requires the repository owner's review. Approve the specific run
to build, sign and publish the phone and TV APKs. Reject or leave it unapproved
to prevent publication. The workflow verifies the owner's approval for the run
before it accesses signing secrets. Stable releases also require approval after
manual dispatch of the Android releases workflow on `main`.

Published nightlies replace older releases only when their tags and Ciel release
metadata match. Stable releases and unrelated prereleases are preserved.
Version codes increase across both channels. The initial stable baseline is
2.0.0 with code 1. Nightly updates are opt-in in the app settings.
