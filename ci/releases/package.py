"""Name the signed Android artifacts consistently for the in-app updater."""
import json
import shutil
import sys
from pathlib import Path

def package(root, name):
    destination = root / "release-assets"
    destination.mkdir(exist_ok=True)
    for module, prefix in (("android", "Ciel"), ("tv", "CielTV")):
        directory = root / "apps" / module / "build/outputs/apk/prod/release"
        metadata = json.loads((directory / "output-metadata.json").read_text())
        elements = metadata["elements"]
        if len(elements) != 4:
            raise ValueError(f"Expected universal and three ABI APKs for {module}")
        for element in elements:
            filters = element["filters"]
            abi = "_" + filters[0]["value"] if filters else ""
            source = directory / element["outputFile"]
            if not source.is_file():
                raise FileNotFoundError(source)
            shutil.copy2(source, destination / f"{prefix}-v{name}{abi}.apk")
    if len(list(destination.glob("*.apk"))) != 8:
        raise ValueError("APK names were not unique")


if __name__ == "__main__":
    package(Path.cwd(), sys.argv[1])
