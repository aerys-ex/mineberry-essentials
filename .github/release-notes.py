#!/usr/bin/env python3
"""Builds a GitHub release body from the mod's own in-game changelog.

Usage: python3 .github/release-notes.py <tag>
Prints Markdown to stdout, so the release notes and the "What's new" popup
inside the mod always say the same thing.

The file is read from the branch being built, so every Minecraft version
reuses the changelog that ships in its own jar.
"""

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHANGELOG = ROOT / "src/main/resources/assets/mineberry_essentials/changelog.json"
MOD_JSON = ROOT / "src/main/resources/fabric.mod.json"

tag = (sys.argv[1] if len(sys.argv) > 1 else "").strip()
version = tag[1:] if tag[:1] in ("v", "V") else tag
core = version.split("+", 1)[0]

MODRINTH = "https://modrinth.com/mod/mineberryessentials"


def meta_line() -> str:
    try:
        depends = json.loads(MOD_JSON.read_text(encoding="utf-8")).get("depends", {})
    except (OSError, ValueError):
        depends = {}

    parts = []
    mc = depends.get("minecraft")
    if mc:
        parts.append(f"**Minecraft {mc}**")
    java = depends.get("java", "")
    if java:
        parts.append("Java " + (java[2:] + "+" if java.startswith(">=") else java))
    parts.append("Fabric Loader + Fabric API")
    return " · ".join(parts)


def entry():
    try:
        versions = json.loads(CHANGELOG.read_text(encoding="utf-8")).get("versions", [])
    except (OSError, ValueError):
        return None
    for item in versions:                      # exact tag match first, then "1.9.0+26.2" -> "1.9.0"
        if item.get("version") == version:
            return item
    for item in versions:
        if item.get("version") == core:
            return item
    return None


def main() -> None:
    lines = [meta_line(), ""]

    found = entry()
    if found:
        if found.get("title"):
            lines += [f"## {found['title']}", ""]
        for section, bullets in (found.get("sections") or {}).items():
            lines.append(f"### {section}")
            lines += [f"- {bullet}" for bullet in bullets]
            lines.append("")
    else:
        lines += [f"## MineBerry Essentials {version}", "", "See the commit history for what changed in this build.", ""]

    lines += [
        "---",
        "",
        "**Install:** drop the jar below into your `mods` folder and launch with Fabric Loader and Fabric API.",
        f"Also on Modrinth: {MODRINTH}",
    ]

    text = "\n".join(lines).rstrip() + "\n"
    target = sys.argv[2] if len(sys.argv) > 2 else ""
    if target:                                  # write UTF-8 ourselves: shell redirection on Windows is not
        Path(target).write_text(text, encoding="utf-8")
    else:
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stdout.write(text)


main()
