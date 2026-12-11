#!/usr/bin/env python3
"""Validate release metadata and build GitHub notes from the in-game changelog.

Usage: python3 .github/release-notes.py [--check-artifacts] <vTag> [output-file]

A release tag must agree with gradle.properties, fabric.mod.json and a real
changelog entry. Invalid metadata is an error; generic fallback notes are never
published for a tagged release. --check-artifacts additionally requires the
exact built mod JAR and validates its embedded fabric.mod.json.
"""

import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHANGELOG = "src/main/resources/assets/mineberry_essentials/changelog.json"
MOD_JSON = "src/main/resources/fabric.mod.json"
GRADLE_PROPERTIES = "gradle.properties"
MODRINTH = "https://modrinth.com/mod/mineberryessentials"
TAG_PATTERN = re.compile(
    r"^v(?P<core>[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?)"
    r"\+(?P<minecraft>[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)$"
)


class ReleaseError(ValueError):
    """A release cannot be generated safely."""


def read_text(path, description):
    try:
        return path.read_text(encoding="utf-8")
    except (OSError, UnicodeError) as exc:
        raise ReleaseError(f"{description} is missing or unreadable: {path}: {exc}") from exc


def parse_json(text, description):
    try:
        value = json.loads(text)
    except json.JSONDecodeError as exc:
        raise ReleaseError(
            f"{description} is malformed JSON at line {exc.lineno}, column {exc.colno}: {exc.msg}"
        ) from exc
    if not isinstance(value, dict):
        raise ReleaseError(f"{description} must contain a JSON object")
    return value


def read_json(path, description):
    return parse_json(read_text(path, description), description)


def parse_tag(tag):
    match = TAG_PATTERN.fullmatch(tag.strip())
    if not match:
        raise ReleaseError(
            f"invalid release tag {tag!r}; expected v<mod-version>+<minecraft-version>, "
            "for example v1.9.2+1.21.11"
        )
    return tag.strip()[1:], match.group("core"), match.group("minecraft")


def read_gradle_properties(root):
    path = root / GRADLE_PROPERTIES
    properties = {}
    for line_number, raw_line in enumerate(read_text(path, "gradle.properties").splitlines(), 1):
        line = raw_line.strip()
        if not line or line.startswith(("#", "!")):
            continue
        key, separator, value = line.partition("=")
        if not separator or not key.strip() or not value.strip():
            raise ReleaseError(f"gradle.properties is malformed at line {line_number}: {raw_line!r}")
        key = key.strip()
        if key in properties:
            raise ReleaseError(f"gradle.properties contains duplicate key {key!r} at line {line_number}")
        properties[key] = value.strip()
    for key in ("version", "minecraft_version"):
        if key not in properties:
            raise ReleaseError(f"gradle.properties is missing required {key!r}")
    return properties


def validate_gradle(root, version, minecraft):
    properties = read_gradle_properties(root)
    actual_version = properties["version"]
    if actual_version != version:
        raise ReleaseError(
            f"tag version {version!r} does not match gradle.properties version {actual_version!r}"
        )
    actual_minecraft = properties["minecraft_version"]
    if actual_minecraft != minecraft:
        raise ReleaseError(
            f"tag Minecraft suffix {minecraft!r} does not match gradle.properties "
            f"minecraft_version {actual_minecraft!r}"
        )


def validate_mod_metadata(root, version, minecraft):
    metadata = read_json(root / MOD_JSON, "fabric.mod.json")
    actual_version = metadata.get("version")
    if actual_version not in ("${version}", version):
        raise ReleaseError(
            f"fabric.mod.json version must be '${{version}}' or {version!r}; found {actual_version!r}"
        )

    depends = metadata.get("depends")
    if not isinstance(depends, dict):
        raise ReleaseError("fabric.mod.json is missing a valid 'depends' object")

    minecraft_dependency = depends.get("minecraft")
    if minecraft_dependency not in (minecraft, f"~{minecraft}"):
        raise ReleaseError(
            f"fabric.mod.json depends.minecraft must be {minecraft!r} or {('~' + minecraft)!r}; "
            f"found {minecraft_dependency!r}"
        )

    java_dependency = depends.get("java")
    java_match = re.fullmatch(r"(?:>=)?([0-9]+)", java_dependency) if isinstance(java_dependency, str) else None
    if not java_match or int(java_match.group(1)) != 21:
        raise ReleaseError(
            f"fabric.mod.json depends.java must declare Java 21 as '>=21' or '21'; "
            f"found {java_dependency!r}"
        )
    return 21


def changelog_entry(root, version, core):
    changelog = read_json(root / CHANGELOG, "changelog.json")
    versions = changelog.get("versions")
    if not isinstance(versions, list):
        raise ReleaseError("changelog.json is missing a valid 'versions' array")

    matches = []
    for index, item in enumerate(versions):
        if not isinstance(item, dict) or not isinstance(item.get("version"), str) or not item["version"].strip():
            raise ReleaseError(f"changelog.json versions[{index}] is missing a valid version string")
        if item["version"] in (version, core):
            matches.append((index, item))

    if not matches:
        raise ReleaseError(f"changelog.json has no entry matching {version!r} or {core!r}")
    if len(matches) != 1:
        raise ReleaseError(f"changelog.json has multiple entries matching {version!r} or {core!r}")

    index, found = matches[0]
    title = found.get("title")
    if not isinstance(title, str) or not title.strip():
        raise ReleaseError(f"changelog.json versions[{index}] is missing a valid title")
    sections = found.get("sections")
    if not isinstance(sections, dict) or not sections:
        raise ReleaseError(f"changelog.json versions[{index}] is missing non-empty sections")
    for section, bullets in sections.items():
        if not isinstance(section, str) or not section.strip():
            raise ReleaseError(f"changelog.json versions[{index}] contains an invalid section name")
        if not isinstance(bullets, list) or not bullets:
            raise ReleaseError(f"changelog.json section {section!r} must contain a non-empty bullet array")
        if any(not isinstance(bullet, str) or not bullet.strip() for bullet in bullets):
            raise ReleaseError(f"changelog.json section {section!r} contains an empty or non-string bullet")
    return title, sections


def validate_built_artifact(root, version):
    jar_path = root / "build" / "libs" / f"mineberry-essentials-{version}.jar"
    if not jar_path.is_file():
        raise ReleaseError(
            f"expected built mod JAR is missing: {jar_path}; run ./gradlew build before --check-artifacts"
        )
    try:
        with zipfile.ZipFile(jar_path) as jar:
            try:
                raw_metadata = jar.read("fabric.mod.json")
            except KeyError as exc:
                raise ReleaseError(f"built mod JAR is missing fabric.mod.json: {jar_path}") from exc
    except (OSError, zipfile.BadZipFile) as exc:
        raise ReleaseError(f"built mod JAR is unreadable or malformed: {jar_path}: {exc}") from exc

    try:
        text = raw_metadata.decode("utf-8")
    except UnicodeDecodeError as exc:
        raise ReleaseError(f"built fabric.mod.json is not UTF-8: {jar_path}") from exc
    metadata = parse_json(text, f"built fabric.mod.json in {jar_path}")
    actual_version = metadata.get("version")
    if actual_version != version:
        raise ReleaseError(
            f"built fabric.mod.json version {actual_version!r} does not match tag version {version!r}"
        )
    return jar_path


def build_release(tag, root=ROOT):
    version, core, minecraft = parse_tag(tag)
    validate_gradle(root, version, minecraft)
    java = validate_mod_metadata(root, version, minecraft)
    title, sections = changelog_entry(root, version, core)

    lines = [f"**Minecraft {minecraft}** · Java {java}+ · Fabric Loader + Fabric API", ""]
    lines += [f"## {title}", ""]
    for section, bullets in sections.items():
        lines.append(f"### {section}")
        lines += [f"- {bullet}" for bullet in bullets]
        lines.append("")

    lines += [
        "---",
        "",
        "**Install:** drop the jar below into your `mods` folder and launch with Fabric Loader and Fabric API.",
        f"Also on Modrinth: {MODRINTH}",
    ]
    return "\n".join(lines).rstrip() + "\n"


def main(argv=None, root=ROOT):
    args = sys.argv[1:] if argv is None else list(argv)
    check_artifacts = "--check-artifacts" in args
    if check_artifacts:
        args.remove("--check-artifacts")
    if len(args) not in (1, 2) or any(arg.startswith("--") for arg in args):
        print(
            "release-notes.py: error: expected [--check-artifacts] <vTag> [output-file]",
            file=sys.stderr,
        )
        return 2

    try:
        version = parse_tag(args[0])[0]
        text = build_release(args[0], root)
        if check_artifacts:
            validate_built_artifact(root, version)
        if len(args) == 2:
            Path(args[1]).write_text(text, encoding="utf-8")
        else:
            if hasattr(sys.stdout, "reconfigure"):
                sys.stdout.reconfigure(encoding="utf-8")
            sys.stdout.write(text)
    except (ReleaseError, OSError) as exc:
        print(f"release-notes.py: error: {exc}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
