"""Delete only this workflow's older nightly releases and their tags."""
import json
import os
import subprocess

from plan import NIGHTLY_TAG, metadata


def obsolete(release, current_run):
    tag = release.get("tag_name", "")
    if not release.get("prerelease") or release.get("draft") or not NIGHTLY_TAG.fullmatch(tag):
        return False
    info = metadata(release.get("body"))
    return bool(info and info.get("channel") == "nightly"
                and isinstance(info.get("run"), int) and info["run"] < current_run
                and isinstance(info.get("version"), str)
                and tag == f"v{info['version']}-nightly.{info['run']}")


def main():
    repo = os.environ["GITHUB_REPOSITORY"]
    run = int(os.environ["GITHUB_RUN_NUMBER"])
    result = subprocess.run(["gh", "api", f"repos/{repo}/releases", "--paginate", "--slurp"],
                            check=True, capture_output=True, text=True)
    for page in json.loads(result.stdout):
        for release in page:
            if obsolete(release, run):
                subprocess.run(["gh", "release", "delete", release["tag_name"], "--repo", repo,
                                "--cleanup-tag", "--yes"], check=True)


if __name__ == "__main__":
    main()
