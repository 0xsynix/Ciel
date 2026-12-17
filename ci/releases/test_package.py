import json
import tempfile
import unittest
from pathlib import Path

from package import package


class PackageTest(unittest.TestCase):
    def test_new_repository_layout(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for module in ("android", "tv"):
                directory = root / "apps" / module / "build/outputs/apk/prod/release"
                directory.mkdir(parents=True)
                elements = []
                for abi in ("", "arm64-v8a", "armeabi-v7a", "x86_64"):
                    filename = f"{abi or 'universal'}.apk"
                    (directory / filename).write_bytes(b"apk")
                    elements.append({"outputFile": filename, "filters": [{"value": abi}] if abi else []})
                (directory / "output-metadata.json").write_text(json.dumps({"elements": elements}))
            package(root, "2.0.1-nightly.1")
            self.assertEqual(len(list((root / "release-assets").glob("*.apk"))), 8)
            self.assertTrue((root / "release-assets/CielTV-v2.0.1-nightly.1_arm64-v8a.apk").is_file())
