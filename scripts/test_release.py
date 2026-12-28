"""Local, network-free regression tests for the GitHub release workflow."""
from contextlib import redirect_stdout
from hashlib import sha256
from io import StringIO
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import release

VERSION = "6.0.7.123"
SHA = "a" * 40


class FakeGitHub:
    def __init__(self):
        self.item = None
        self.tag = None
        self.assets = {}
        self.writes = []
        self.fail_upload = False

    def __call__(self, method, route, data=None):
        if method == "GET":
            if route == "releases?per_page=100&page=1":
                return [self.item] if self.item else []
            if route == f"git/ref/tags/v{VERSION}":
                return {"object": {"sha": self.tag}} if self.tag else None
            if route == "releases/1/assets?per_page=100":
                return list(self.assets.values())
        self.writes.append((method, route))
        if method == "POST" and route == "releases":
            assert self.item is None and data["draft"] and data["target_commitish"] == SHA
            self.item = dict(data, id=1, html_url="https://example.invalid/release")
            return self.item
        if method == "DELETE" and route.startswith("releases/assets/"):
            assert self.item["draft"]
            del self.assets[int(route.split("/")[-1])]
            return None
        if method == "POST" and route == f"releases/1/assets?name={data.name}":
            assert self.item["draft"] and data.name not in {a["name"] for a in self.assets.values()}
            key = max(self.assets, default=0) + 1
            asset = self.assets[key] = dict(id=key, name=data.name, state="starter")
            if self.fail_upload and key == 2:
                raise ConnectionError("Interrupted upload")
            asset.update(state="uploaded", digest="sha256:" + sha256(data.read_bytes()).hexdigest())
            return asset
        if method == "PATCH" and route == "releases/1":
            assert self.item["draft"] and not data["draft"] and len(self.assets) == len(release.TARGETS)
            self.item.update(data)
            self.tag = self.item["target_commitish"]
            return self.item
        raise AssertionError((method, route))


class ReleaseTests(unittest.TestCase):
    def setUp(self):
        self.api = FakeGitHub()
        self.tmp = TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.directory = Path(self.tmp.name)
        self.files = {}
        for mc in release.TARGETS:
            path = self.directory / f"mc-{mc}" / release.filename(mc, VERSION)
            path.parent.mkdir()
            path.write_text(mc)
            self.files[path] = "sha256:" + sha256(path.read_bytes()).hexdigest()

    def publish(self):
        with redirect_stdout(StringIO()):
            release.publish(self.api, VERSION, SHA, "456", self.files)

    def test_run_number_is_stable_across_attempts(self):
        with patch.dict(os.environ, GITHUB_RUN_NUMBER="42", GITHUB_RUN_ATTEMPT="1"):
            first = release.version()
            os.environ["GITHUB_RUN_ATTEMPT"] = "2"
            self.assertEqual(first, release.version())
            os.environ["GITHUB_RUN_NUMBER"] = "43"
            self.assertNotEqual(first, release.version())

    def test_resume_after_failed_upload_then_published_rerun(self):
        self.api.fail_upload = True
        with self.assertRaises(ConnectionError):
            self.publish()
        self.assertTrue(self.api.item["draft"])
        self.assertIsNone(self.api.tag)
        self.api.fail_upload = False
        self.publish()
        self.assertFalse(self.api.item["draft"])
        self.assertEqual(self.api.tag, SHA)
        self.assertEqual(self.api.writes.count(("POST", "releases")), 1)
        self.assertIn(("DELETE", "releases/assets/2"), self.api.writes)
        self.api.writes.clear()
        self.publish()
        self.assertFalse(self.api.writes)
        self.api.assets[1]["digest"] = "sha256:wrong"
        with self.assertRaises(ValueError):
            self.publish()
        self.assertFalse(self.api.writes)

    def test_wrong_commit_and_foreign_draft_are_untouched(self):
        self.api.tag = "b" * 40
        with self.assertRaises(ValueError):
            self.publish()
        self.api.tag = None
        self.api.item = dict(tag_name="v" + VERSION, body="Manual release", draft=True)
        with self.assertRaises(ValueError):
            self.publish()
        self.assertFalse(self.api.writes)

    def test_mismatched_upload_stays_draft(self):
        next(iter(self.files)).write_text("changed")
        with self.assertRaises(ValueError):
            self.publish()
        self.assertTrue(self.api.item["draft"])
        self.assertIsNone(self.api.tag)

    def test_unexpected_or_missing_files(self):
        extra = self.directory / "extra-sources.jar"
        extra.touch()
        with self.assertRaisesRegex(ValueError, "unexpected"):
            release.validate_set(self.directory, VERSION)
        extra.unlink()
        next(iter(self.files)).unlink()
        with self.assertRaisesRegex(ValueError, "Missing"):
            release.validate_set(self.directory, VERSION)

    def test_wrong_metadata_or_incomplete_mod(self):
        target = release.TARGETS[0]
        path = next(iter(self.files))
        for version, minecraft, message in [
            ("0.0.0", target, "Wrong mod/version"), (VERSION, ">=26.2", "Wrong game"),
            (VERSION, target, "dependency")
        ]:
            with ZipFile(path, "w") as jar:
                jar.writestr("fabric.mod.json", json.dumps({
                    "id": "immersive_portals", "version": version,
                    "depends": {"minecraft": minecraft, "java": ">=25", "fabricloader": "*"}
                }))
            with self.assertRaisesRegex(ValueError, message):
                release.validate_jar(path, target, VERSION)

    def test_pins_match_compiled_dependencies(self):
        props = "loader_version=0.19.3\nfabric_version=0.154.2+26.2\ncloth_config_version=26.2.155"
        meta = {"depends": {"fabricloader": ">=0.19.3", "fabric-api": ">=0.154.2+26.2"}}
        bundled = {"cloth-config": "26.2.155"}
        release.check_dependencies(meta, bundled, props)
        for pin in ("0.19.3", "0.154.2+26.2", "26.2.155"):
            with self.subTest(pin=pin), self.assertRaisesRegex(ValueError, "Wrong"):
                release.check_dependencies(meta, bundled, props.replace(pin, "0.0.0"))

    def test_publication_requires_integration_push(self):
        for event, ref in [("pull_request", "refs/heads/main"), ("push", "refs/heads/1.21"),
                           ("push", "refs/heads/master"), ("push", "refs/heads/codex/development")]:
            with patch.dict(os.environ, GITHUB_EVENT_NAME=event, GITHUB_REF=ref, GITHUB_RUN_NUMBER="123"), \
                    patch("sys.argv", ["release.py", "publish"]), patch.object(release, "validate_set"), \
                    patch.object(release, "GitHub") as api:
                with self.assertRaisesRegex(ValueError, "integration push"):
                    release.main()
                api.assert_not_called()


if __name__ == "__main__":
    unittest.main()
