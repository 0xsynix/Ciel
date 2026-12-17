import unittest
from plan import make_plan, metadata, NIGHTLY_TAG, latest_nightly
from prune import obsolete


class ReleasePlanTest(unittest.TestCase):
    def test_nightly_and_promotion(self):
        base = {"version": "2.0.0", "code": 1, "run": 0}
        first = make_plan(base, 7, "nightly")
        second = make_plan(base, 12, "nightly", nightly=first)
        stable = make_plan(base, 15, "stable", nightly=second)
        following = make_plan(stable, 19, "nightly", nightly=second)
        self.assertEqual((first["version"], second["version"], stable["version"], following["version"]),
                         ("2.0.1", "2.0.2", "2.0.1", "2.0.2"))
        self.assertEqual([p["code"] for p in (first, second, stable, following)], [2, 3, 4, 5])
        self.assertTrue(NIGHTLY_TAG.fullmatch(first["tag"]))
        self.assertFalse(NIGHTLY_TAG.fullmatch(stable["tag"]))

    def test_invalid_versions_and_old_runs(self):
        base = {"version": "2.0.0", "code": 1, "run": 3}
        for run, version in [(3, ""), (4, "1.0.0"), (4, "2.0.1\nunsafe")]:
            with self.assertRaises(ValueError):
                make_plan(base, run, "stable", version)

    def test_prune_only_older_matching_nightlies(self):
        body = '<!-- ciel-release {"code":2,"channel":"nightly","version":"2.0.1","run":1} -->'
        release = {"tag_name": "v2.0.1-nightly.1", "prerelease": True, "body": body}
        self.assertTrue(obsolete(release, 2))
        self.assertFalse(obsolete(release, 1))
        self.assertFalse(obsolete({**release, "prerelease": False}, 2))
        self.assertFalse(obsolete({**release, "tag_name": "aimodels"}, 2))
        self.assertFalse(obsolete({**release, "tag_name": "v2.0.2-nightly.1"}, 2))

    def test_only_matching_published_nightlies_are_counted(self):
        base = {"version": "2.0.0", "code": 1, "run": 0}
        nightly = {"version": "2.0.1", "code": 2, "run": 7, "channel": "nightly"}
        import json
        release = {"tag_name": "v2.0.1-nightly.7", "prerelease": True,
                   "body": "<!-- ciel-release " + json.dumps(nightly) + " -->"}
        self.assertEqual(latest_nightly([release], base), nightly)
        self.assertIsNone(latest_nightly([{**release, "draft": True}, {**release, "tag_name": "aimodels"}], base))

    def test_metadata(self):
        self.assertEqual(metadata('text <!-- ciel-release {"code":4} -->'), {"code": 4})
        self.assertIsNone(metadata("unrelated prerelease"))


if __name__ == "__main__":
    unittest.main()
