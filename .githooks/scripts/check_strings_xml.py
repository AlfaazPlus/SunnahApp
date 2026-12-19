#!/usr/bin/env python3
"""Reject newly added/modified unnumbered format modifiers in strings.xml."""

from __future__ import annotations

import os
import re
import subprocess
import sys

STRINGS_XML_RE = re.compile(r"^app/src/main/res/values[^/]*/strings\.xml$")
UNNUMBERED_FORMAT_RE = re.compile(
    r"(?<!%)%(?!\d+\$)(?:[-#+ 0,(]*\d*(?:\.\d+)?[bBhHsScCdoxXeEfgGaAtT])"
)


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

    strings_files = (
        sys.argv[1:]
        if len(sys.argv) > 1
        else [f for f in get_staged_files() if STRINGS_XML_RE.match(f)]
    )
    if not strings_files:
        return 0

    diff = run_git("diff", "--cached", "-U0", "--", *strings_files, check=True)
    current_file: str | None = None
    violations: list[tuple[str | None, list[str], str]] = []

    for line in diff.stdout.decode("utf-8", errors="replace").splitlines():
        if line.startswith("+++ b/"):
            current_file = line[6:]
        elif line.startswith("+") and not line.startswith("+++"):
            content = line[1:]
            if 'formatted="false"' in content:
                continue

            matches = UNNUMBERED_FORMAT_RE.findall(content)
            if matches:
                violations.append((current_file, matches, content.strip()))

    if violations:
        print(
            "check_strings_xml: unnumbered format modifiers found (use %1$s, %2$d, etc.):",
            file=sys.stderr,
        )
        for path, matches, snippet in violations:
            print(f"  {path}: {', '.join(matches)} -> {snippet}", file=sys.stderr)
        return 1

    return 0


if __name__ == "__main__":
    sys.exit(main())
