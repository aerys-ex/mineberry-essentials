#!/usr/bin/env python3
"""Focused standard-library tests for release-notes.py."""

import contextlib
import importlib.util
import io
import json
import re
import tempfile
import unittest
import zipfile
from pathlib import Path

SCRIPT = Path(__file__).with_name("release-notes.py")
SPEC = importlib.util.spec_from_file_location("release_notes", SCRIPT)
release_notes = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(release_notes)

TAG = "v1.9.2+1.21.11"
VERSION = "1.9.2+1.21.11"
MINECRAFT = "1.21.11"


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value), encoding="utf-8")


def write_properties(root, version=VERSION, minecraft=MINECRAFT):
    (root / "gradle.properties").write_text(
        f"version={version}\nminecraft_version={minecraft}\n", encoding="utf-8"
    )


def make_root(root):
    write_properties(root)
    write_json(
        root / release_notes.MOD_JSON,
        {"version": "${version}", "depends": {"minecraft": "~1.21.11", "java": ">=21"}},
    )
    write_json(
        root / release_notes.CHANGELOG,
        {
            "versions": [
                {
                    "version": "1.9.2",
                    "title": "Bug fixes and stability",
                    "sections": {"Fixed": ["A real fix."]},
                }
            ]
        },
    )
    return root


def change_json(path, key, value=None, remove=False):
    value_in_file = json.loads(path.read_text(encoding="utf-8"))
    if remove:
        value_in_file.pop(key, None)
    else:
        value_in_file[key] = value
    write_json(path, value_in_file)


def write_built_jar(root, version=VERSION):
    jar_path = root / "build" / "libs" / f"mineberry-essentials-{VERSION}.jar"
    jar_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(jar_path, "w") as jar:
        jar.writestr("fabric.mod.json", json.dumps({"version": version}))
    return jar_path


class ReleaseNotesTest(unittest.TestCase):
    def assert_invalid(self, mutate, message, tag=TAG):
        with tempfile.TemporaryDirectory() as directory:
            root = make_root(Path(directory))
            mutate(root)
            with self.assertRaisesRegex(release_notes.ReleaseError, re.escape(message)):
                release_notes.build_release(tag, root)

    def test_valid_release_uses_matching_notes(self):
        with tempfile.TemporaryDirectory() as directory:
            text = release_notes.build_release(TAG, make_root(Path(directory)))
        self.assertIn("**Minecraft 1.21.11** · Java 21+", text)
        self.assertIn("## Bug fixes and stability", text)
        self.assertIn("- A real fix.", text)
        self.assertNotIn("See the commit history", text)

    def test_unknown_and_malformed_tags_fail(self):
        self.assert_invalid(lambda root: None, "does not match gradle.properties version", "v0.0.0+bogus")
        for tag in ("", "1.9.2+1.21.11", "v1.9.2", "v1.9.2+1.21.11+extra"):
            with self.subTest(tag=tag):
                self.assert_invalid(lambda root: None, "invalid release tag", tag)

    def test_gradle_version_suffix_and_shape_are_checked(self):
        cases = (
            (lambda root: write_properties(root, version="1.9.1+1.21.11"), "does not match gradle.properties version"),
            (lambda root: write_properties(root, minecraft="1.21.10"), "does not match gradle.properties"),
            (lambda root: (root / "gradle.properties").write_text("minecraft_version=1.21.11\n", encoding="utf-8"), "missing required 'version'"),
            (lambda root: (root / "gradle.properties").write_text("not a property\n", encoding="utf-8"), "malformed at line 1"),
        )
        for mutate, message in cases:
            with self.subTest(message=message):
                self.assert_invalid(mutate, message)

    def test_fabric_metadata_is_checked(self):
        cases = (
            (lambda root: change_json(root / release_notes.MOD_JSON, "version", "1.9.1+1.21.11"), "fabric.mod.json version"),
            (lambda root: change_json(root / release_notes.MOD_JSON, "depends", {"minecraft": "~1.21.10", "java": ">=21"}), "depends.minecraft"),
            (lambda root: change_json(root / release_notes.MOD_JSON, "depends", {"minecraft": "~1.21.11", "java": ">=25"}), "depends.java"),
            (lambda root: change_json(root / release_notes.MOD_JSON, "depends", remove=True), "missing a valid 'depends'"),
            (lambda root: (root / release_notes.MOD_JSON).write_text("{", encoding="utf-8"), "malformed JSON"),
        )
        for mutate, message in cases:
            with self.subTest(message=message):
                self.assert_invalid(mutate, message)

    def test_changelog_match_and_shape_are_checked(self):
        def wrong_version(root):
            change_json(root / release_notes.CHANGELOG, "versions", [])

        def malformed_sections(root):
            write_json(
                root / release_notes.CHANGELOG,
                {"versions": [{"version": "1.9.2", "title": "Broken", "sections": {"Fixed": "not a list"}}]},
            )

        def duplicate(root):
            write_json(
                root / release_notes.CHANGELOG,
                {
                    "versions": [
                        {"version": "1.9.2", "title": "One", "sections": {"Fixed": ["One"]}},
                        {"version": VERSION, "title": "Two", "sections": {"Fixed": ["Two"]}},
                    ]
                },
            )

        cases = (
            (wrong_version, "has no entry matching"),
            (malformed_sections, "must contain a non-empty bullet array"),
            (duplicate, "multiple entries matching"),
            (lambda root: (root / release_notes.CHANGELOG).write_text("", encoding="utf-8"), "malformed JSON"),
        )
        for mutate, message in cases:
            with self.subTest(message=message):
                self.assert_invalid(mutate, message)

    def test_cli_dry_run_needs_no_artifacts_and_invalid_input_writes_nothing(self):
        with tempfile.TemporaryDirectory() as directory:
            root = make_root(Path(directory))
            target = root / "release-notes.md"
            self.assertEqual(release_notes.main([TAG, str(target)], root), 0)
            self.assertIn("A real fix.", target.read_text(encoding="utf-8"))

            invalid_target = root / "invalid.md"
            stderr = io.StringIO()
            with contextlib.redirect_stderr(stderr):
                status = release_notes.main(["v0.0.0+bogus", str(invalid_target)], root)
            self.assertNotEqual(status, 0)
            self.assertIn("release-notes.py: error:", stderr.getvalue())
            self.assertFalse(invalid_target.exists())

    def test_artifact_mode_requires_exact_jar_and_matching_built_version(self):
        with tempfile.TemporaryDirectory() as directory:
            root = make_root(Path(directory))
            target = root / "release-notes.md"
            stderr = io.StringIO()
            with contextlib.redirect_stderr(stderr):
                status = release_notes.main(["--check-artifacts", TAG, str(target)], root)
            self.assertNotEqual(status, 0)
            self.assertIn("expected built mod JAR is missing", stderr.getvalue())
            self.assertFalse(target.exists())

            write_built_jar(root, version="1.9.1+1.21.11")
            with contextlib.redirect_stderr(stderr):
                status = release_notes.main(["--check-artifacts", TAG, str(target)], root)
            self.assertNotEqual(status, 0)
            self.assertIn("does not match tag version", stderr.getvalue())
            self.assertFalse(target.exists())

            write_built_jar(root)
            self.assertEqual(release_notes.main(["--check-artifacts", TAG, str(target)], root), 0)
            self.assertTrue(target.is_file())


if __name__ == "__main__":
    unittest.main()
