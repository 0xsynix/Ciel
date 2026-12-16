"""Compute release versions without modifying the source tree."""
import json
import os
import re
import urllib.error
import urllib.request
from pathlib import Path

MARKER = re.compile(r"<!-- ciel-release (\{[^\n]*\}) -->")
VERSION = re.compile(r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$")
NIGHTLY_TAG = re.compile(r"^v\d+\.\d+\.\d+-nightly\.\d+$")


def parse_version(value):
    if not VERSION.fullmatch(value):
        raise ValueError("Expected a numeric major.minor.patch version")
    return tuple(map(int, value.split(".")))


def metadata(body):
    match = MARKER.search(body or "")
    if not match:
        return None
    try:
        value = json.loads(match.group(1))
        return value if isinstance(value, dict) else None
    except json.JSONDecodeError:
        return None


def next_patch(version, amount=1):
    major, minor, patch = parse_version(version)
    return f"{major}.{minor}.{patch + amount}"


def make_plan(base, run, channel, requested="", nightly=None):
    if channel not in ("stable", "nightly"):
        raise ValueError("Invalid channel")
    if run <= int(base["run"]):
        raise ValueError("Workflow run must follow the latest stable release")
    prior = nightly if nightly and nightly["run"] > base["run"] else None
    if prior and prior["run"] >= run:
        raise ValueError("This or a newer nightly has already been published")
    code = max(int(base["code"]), int(prior["code"]) if prior else 0) + 1
    if code > 2100000000:
        raise ValueError("Android version code limit exceeded")
    if channel == "nightly":
        major, minor, patch = parse_version(base["version"])
        if prior:
            pmajor, pminor, ppatch = parse_version(prior["version"])
            if (pmajor, pminor) != (major, minor) or ppatch <= patch:
                raise ValueError("Nightly does not follow the stable version")
            patch = ppatch
        version = f"{major}.{minor}.{patch + 1}"
    else:
        version = requested or next_patch(base["version"])
    if parse_version(version) <= parse_version(base["version"]):
        raise ValueError("Stable version must advance")
    suffix = f"-nightly.{run}" if channel == "nightly" else ""
    return {"version": version, "code": code, "channel": channel, "run": run,
            "name": version + suffix, "tag": "v" + version + suffix}


def latest_nightly(releases, base):
    candidates = []
    for release in releases:
        info = metadata(release.get("body"))
        if (not release.get("prerelease") or release.get("draft") or not info
                or info.get("channel") != "nightly" or type(info.get("run")) is not int
                or type(info.get("code")) is not int or info["code"] < 1
                or info["run"] <= base["run"] or not isinstance(info.get("version"), str)
                or not VERSION.fullmatch(info["version"])
                or release.get("tag_name") != f"v{info['version']}-nightly.{info['run']}"):
            continue
        candidates.append(info)
    return max(candidates, key=lambda item: item["code"], default=None)


def github_releases(repo, token, path):
    suffix = path if path.startswith("?") else "/" + path
    request = urllib.request.Request(
        f"https://api.github.com/repos/{repo}/releases{suffix}",
        headers={"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json",
                 "User-Agent": "ciel-release-workflow"})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        if error.code == 404 and path == "latest":
            return None
        raise


def main():
    base = json.loads((Path(__file__).parent / "version.json").read_text())
    repo, token = os.environ["GITHUB_REPOSITORY"], os.environ["GH_TOKEN"]
    release = github_releases(repo, token, "latest")
    if release:
        info = metadata(release.get("body"))
        if info:
            if info.get("channel") != "stable":
                raise ValueError("Latest release has invalid channel metadata")
            base = info
        else:
            tag = release.get("tag_name", "").removeprefix("v")
            # Older releases predate this workflow. A newer untracked stable
            # release needs an explicit baseline before publishing.
            if VERSION.fullmatch(tag) and parse_version(tag) > parse_version(base["version"]):
                raise ValueError("Untracked stable release: update release/version.json")
    nightly = latest_nightly(github_releases(repo, token, "?per_page=100"), base)
    plan = make_plan(base, int(os.environ["GITHUB_RUN_NUMBER"]), os.environ["CHANNEL"],
                     os.environ.get("REQUESTED_VERSION", "").strip(), nightly)
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        for key, value in plan.items():
            print(f"{key}={value}", file=output)
    marker = "<!-- ciel-release " + json.dumps(
        {k: plan[k] for k in ("code", "channel", "version", "run")}, separators=(",", ":")) + " -->"
    Path("release-notes.md").write_text(
        f"{plan['channel'].title()} {plan['version']}\n\nCommit: {os.environ['GITHUB_SHA']}\n\n{marker}\n",
        encoding="utf-8")


if __name__ == "__main__":
    main()
