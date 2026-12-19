#!/usr/bin/env python3
"""Validate staged JSON files under inventory/ and minify inventory/v2/manifest.json."""

from __future__ import annotations

import json
import os
import re
import subprocess
import sys
from pathlib import Path

MANIFEST_PATH = "inventory/v2/manifest.json"
INVENTORY_JSON_RE = re.compile(r"^inventory/(?:[^/]+/)*[^/]+\.json$")


def run_git(*args: str, check: bool = False) -> subprocess.CompletedProcess[bytes]:
    return subprocess.run(
        ["git", *args],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        check=check,
    )


def get_staged_files() -> list[str]:
    result = run_git("diff", "--cached", "--name-only", "--diff-filter=ACM", "-z", check=True)
    return [entry.decode("utf-8") for entry in result.stdout.split(b"\0") if entry]


def main() -> int:
    repo_root = run_git("rev-parse", "--show-toplevel", check=True).stdout.decode("utf-8").strip()
    os.chdir(repo_root)

    target_files = (
        sys.argv[1:]
        if len(sys.argv) > 1
        else [f for f in get_staged_files() if INVENTORY_JSON_RE.match(f)]
    )
    if not target_files:
        return 0

    ok = True

    for rel_path in target_files:

        blob = run_git("show", f":{rel_path}")
        try:
            json.loads(blob.stdout.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            print(f"inventory_json: invalid JSON in staged {rel_path}: {exc}", file=sys.stderr)
            ok = False
            continue

        if rel_path != MANIFEST_PATH:
            continue

        if run_git("diff", "--quiet", "--", rel_path).returncode != 0:
            print(
                f"inventory_json: skipping auto-minify for {rel_path} (has unstaged changes)",
                file=sys.stderr,
            )
            continue

        path = Path(rel_path)
        raw = path.read_text(encoding="utf-8")
        minified = json.dumps(json.loads(raw), separators=(",", ":"), ensure_ascii=False) + "\n"

        if minified != raw:
            path.write_text(minified, encoding="utf-8", newline="\n")
            run_git("add", "--", rel_path, check=True)
            before = len(raw.encode("utf-8"))
            after = len(minified.encode("utf-8"))
            print(f"inventory_json: minified {rel_path} ({before}B -> {after}B)")

    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
