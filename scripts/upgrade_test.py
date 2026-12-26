#!/usr/bin/env python3
"""UI-driven upgrade test for SunnahApp: old APK -> new APK, verifying no user data is lost.

Both APKs must be signed with the same keystore and share the same applicationId.

Examples:
  python3 scripts/upgrade_test.py \\
    --old-apk /path/to/1.0.0-release.apk \\
    --new-apk app/build/outputs/apk/release/1.1.0-alpha.1-release.apk

  python3 scripts/upgrade_test.py \\
    --old-apk /path/to/1.0.0-release.apk \\
    --new-apk app/build/outputs/apk/release/1.1.0-alpha.1-release.apk \\
    --serial emulator-5554
"""

from __future__ import annotations

import argparse
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from adb_ui import (
    AdbUi,
    apk_is_signed,
    apk_package,
    apk_version,
    emulator_serials,
    fatal_lines,
    start_emulator,
    stop_emulator,
    wait_for_boot,
)

ROOT = Path(__file__).resolve().parents[1]
MAIN_CLASS = "com.alfaazplus.sunnah.ui.activities.MainActivity"
TEST_COLLECTION_NAME = "UpgradeTestDuas"


def install_fresh(ui: AdbUi, apk: Path, package: str) -> None:
    ui.adb("uninstall", package, check=False)
    time.sleep(0.5)
    out = ui.adb("install", str(apk))
    if "Success" not in out:
        raise RuntimeError(f"install failed: {out}")
    ui.adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS", check=False)


def upgrade_in_place(ui: AdbUi, apk: Path) -> None:
    out = ui.adb("install", "-r", str(apk))
    if "Success" not in out:
        raise RuntimeError(f"upgrade install failed (check matching signatures): {out}")


def launch(ui: AdbUi, package: str, wait_s: float = 3.5) -> None:
    ui.adb("logcat", "-c", check=False)
    ui.adb("shell", "am", "force-stop", package, check=False)
    ui.adb("shell", "am", "start", "-W", "-n", f"{package}/{MAIN_CLASS}")
    time.sleep(wait_s)


def on_home(ui: AdbUi) -> bool:
    blob = ui.visible_blob()
    if "Preparing your hadith library" in blob:
        return False
    return "Home" in blob and "Library" in blob


def skip_onboarding(ui: AdbUi) -> None:
    time.sleep(2.0)
    if on_home(ui):
        return
    if ui.tap(text="Skip") or ui.tap(contains="Skip"):
        time.sleep(1.5)
        return
    for _ in range(6):
        if on_home(ui):
            return
        if not ui.tap_any("Next", "Get started", "Done"):
            break
        time.sleep(1.2)


def seed_bookmark_and_history(ui: AdbUi, package: str) -> None:
    """Open a hadith in Reader to record reading history and create a bookmark."""
    opened = False
    for _ in range(3):
        for label in ("Sahih al-Bukhari", "Sahih Muslim"):
            if ui.tap(text=label):
                opened = True
                break
        if opened:
            break
        ui.swipe_up()
        time.sleep(0.8)
    if not opened:
        raise RuntimeError(f"could not open collection on old build; ui={ui.visible_blob()[:300]}")
    time.sleep(1.8)

    tapped_book = False
    for label in ("Revelation", "Faith", "Book of Revelation"):
        if ui.tap(contains=label):
            tapped_book = True
            break
    if not tapped_book:
        tapped_book = ui.tap(text="1")
    if not tapped_book:
        raise RuntimeError(f"could not open book on old build; ui={ui.visible_blob()[:300]}")

    if not ui.wait_for(lambda: "Hadith Options" in ui.visible_blob(), timeout=20.0, interval=1.0):
        # Try scrolling slightly in case the action bar sits below the fold.
        ui.swipe_up()
        time.sleep(0.8)
    if not ui.wait_for(lambda: "Hadith Options" in ui.visible_blob(), timeout=15.0, interval=1.0):
        raise RuntimeError(f"reader did not open on old build; ui={ui.visible_blob()[:400]}")

    if not ui.tap(desc="Hadith Options"):
        raise RuntimeError(f"Hadith Options button missing on old build; ui={ui.visible_blob()[:300]}")
    time.sleep(1.0)

    if not (
        ui.tap(text="Add to Bookmarks")
        or ui.tap(contains="Bookmark")
    ):
        raise RuntimeError(f"Add to Bookmarks option missing on old build; ui={ui.visible_blob()[:300]}")
    time.sleep(0.8)

    ui.adb("shell", "am", "start", "-n", f"{package}/{MAIN_CLASS}")
    time.sleep(1.5)


def seed_collection(ui: AdbUi) -> bool:
    if not (ui.tap(text="Library") or ui.tap(desc="Library")):
        return False
    time.sleep(1.5)

    found_create = False
    for _ in range(3):
        if ui.tap(text="Create Collection") or ui.tap(contains="Create Collection"):
            found_create = True
            break
        ui.swipe_up()
        time.sleep(0.8)
    if not found_create:
        return False
    time.sleep(1.0)

    root = ui.dump()
    focused = None
    for node in root.iter("node"):
        cls = node.attrib.get("class") or ""
        if "EditText" in cls or (
            node.attrib.get("focusable") == "true"
            and not (node.attrib.get("text") or node.attrib.get("content-desc"))
        ):
            focused = node
            break
    if focused is not None:
        from adb_ui import center

        x, y = center(focused.attrib["bounds"])
        ui.tap_xy(x, y)
        time.sleep(0.3)

    ui.input_text(TEST_COLLECTION_NAME)
    time.sleep(0.5)

    created = ui.tap_any("Create", "Save", "Done", "OK")
    time.sleep(1.5)
    return created


def verify_after_upgrade(ui: AdbUi, package: str, expect_collection: bool) -> dict:
    result = {
        "started": False,
        "history_ok": False,
        "bookmarks_ok": False,
        "collections_ok": False if expect_collection else None,
        "fatals": [],
        "details": "",
    }

    ui.wait_for(lambda: on_home(ui), timeout=90.0, interval=2.0)
    top = ui.top_activity()
    result["started"] = package in top and "MainActivity" in top

    if ui.tap(text="Library") or ui.tap(desc="Library"):
        time.sleep(2.0)

    blob = ui.visible_blob()
    result["details"] = blob[:600]

    # Scroll down to capture all Library sections on small screens.
    ui.swipe_up()
    time.sleep(0.8)
    blob_scrolled = ui.visible_blob()
    combined = f"{blob} | {blob_scrolled}"

    result["history_ok"] = "Reading History" in combined and any(
        token in combined for token in ("Bukhari", "Muslim", "Revelation", "Faith", "1:")
    )
    result["bookmarks_ok"] = "Bookmarks" in combined and any(
        token in combined for token in ("Bukhari", "Muslim", "Revelation", "Faith", "1:")
    )
    if expect_collection:
        result["collections_ok"] = TEST_COLLECTION_NAME in combined

    result["fatals"] = fatal_lines(ui, package)
    return result


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--old-apk", type=Path, required=True)
    parser.add_argument("--new-apk", type=Path, required=True)
    parser.add_argument("--avd", default="Medium_Phone")
    parser.add_argument("--serial", help="Target specific ADB serial (never picks physical devices automatically)")
    parser.add_argument("--keep-emulator", action="store_true")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    for label, path in (("old-apk", args.old_apk), ("new-apk", args.new_apk)):
        if not path.exists():
            print(f"{label} missing: {path}", file=sys.stderr)
            return 2
        if not apk_is_signed(path):
            print(f"{label} is unsigned: {path}", file=sys.stderr)
            return 2

    old_pkg = apk_package(args.old_apk)
    new_pkg = apk_package(args.new_apk)
    if old_pkg != new_pkg:
        print(f"package mismatch: {old_pkg} != {new_pkg}", file=sys.stderr)
        return 2

    old_ver = apk_version(args.old_apk)
    new_ver = apk_version(args.new_apk)
    print(f"upgrade: {old_pkg} v{old_ver} -> v{new_ver}", flush=True)

    started_here = False
    serial = args.serial
    if not serial:
        emus = emulator_serials()
        if emus:
            serial = emus[0]
        else:
            serial = start_emulator(args.avd, memory_mb=2048, cores=2, log_name="sunnah_upgrade")
            started_here = True

    try:
        ui = AdbUi(serial)
        wait_for_boot(ui)

        print(f"\n[1/4] Install old APK v{old_ver}", flush=True)
        install_fresh(ui, args.old_apk, old_pkg)
        launch(ui, old_pkg)
        skip_onboarding(ui)
        if not ui.wait_for(lambda: on_home(ui), timeout=120.0, interval=2.0):
            raise RuntimeError("old APK did not reach Home screen")

        print("[2/4] Seed bookmark, reading history, and collection", flush=True)
        seed_bookmark_and_history(ui, old_pkg)
        seeded_collection = seed_collection(ui)
        print(f"  collection seeded: {seeded_collection}", flush=True)

        print(f"[3/4] Upgrade in-place to v{new_ver}", flush=True)
        upgrade_in_place(ui, args.new_apk)
        launch(ui, new_pkg, wait_s=4.5)

        print("[4/4] Verify app start and user data", flush=True)
        result = verify_after_upgrade(ui, new_pkg, expect_collection=seeded_collection)
        print(
            f"  started={result['started']} history={result['history_ok']} "
            f"bookmarks={result['bookmarks_ok']} collections={result['collections_ok']} "
            f"fatals={len(result['fatals'])}",
            flush=True,
        )
        for fatal in result["fatals"]:
            print(f"  fatal: {fatal}")

        passed = (
            result["started"]
            and result["history_ok"]
            and result["bookmarks_ok"]
            and (result["collections_ok"] in (None, True))
            and not result["fatals"]
        )
        print("\nRESULT:", "PASS" if passed else "FAIL", flush=True)
        return 0 if passed else 1
    finally:
        if started_here and not args.keep_emulator and serial:
            stop_emulator(serial)


if __name__ == "__main__":
    os.chdir(ROOT)
    raise SystemExit(main())
