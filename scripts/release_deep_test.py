#!/usr/bin/env python3
"""Deep release test for SunnahApp (R8 full mode).

Tests real-world flows that catch release-only issues:
  - Fresh install, onboarding, initial corpus setup
  - Reader open, bookmarking, and scroll jank/PSS
  - Translation catalog load & real download (Retrofit/Serialization/HiltWorker/SQLite)
  - Search query execution & results rendering
  - Explore screen navigation
  - Library persistence (reading history, bookmarks, create collection) across force-stop
  - Settings screens & About Us smoke checks
  - Full logcat audit for FATAL, ANR, SQLite, Serialization, R8/reflection, and Worker errors

Example:
  python3 scripts/release_deep_test.py --apk /tmp/sunnah_test/1.1.0-alpha.1-release-signed.apk
"""

from __future__ import annotations

import argparse
import os
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from adb_ui import (
    AdbUi,
    apk_is_signed,
    apk_package,
    apk_version,
    center,
    emulator_serials,
    janky_pct,
    pss_mb,
    start_emulator,
    stop_emulator,
    wait_for_boot,
)

ROOT = Path(__file__).resolve().parents[1]
MAIN_CLASS = "com.alfaazplus.sunnah.ui.activities.MainActivity"
TEST_COLLECTION_NAME = "AlphaTestCol"


def install_fresh(ui: AdbUi, apk: Path, package: str) -> None:
    ui.adb("uninstall", package, check=False)
    time.sleep(0.5)
    out = ui.adb("install", str(apk))
    if "Success" not in out:
        raise RuntimeError(f"install failed: {out}")
    ui.adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS", check=False)


def launch(ui: AdbUi, package: str, wait_s: float = 2.5, clear_logcat: bool = False) -> int:
    if clear_logcat:
        ui.adb("logcat", "-c", check=False)
    ui.adb("shell", "am", "force-stop", package, check=False)
    out = ui.adb("shell", "am", "start", "-W", "-n", f"{package}/{MAIN_CLASS}")
    time.sleep(wait_s)
    match = re.search(r"(?:TotalTime|WaitTime):\s+(\d+)", out)
    return int(match[1]) if match else 0


def on_home(ui: AdbUi) -> bool:
    blob = ui.visible_blob()
    if "Preparing your hadith library" in blob:
        return False
    return "Home" in blob and "Library" in blob and "Search" in blob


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


def return_to_home(ui: AdbUi, package: str) -> None:
    for _ in range(6):
        if on_home(ui):
            ui.tap(text="Home") or ui.tap(desc="Home")
            time.sleep(0.8)
            return
        if package not in ui.top_activity():
            break
        ui.back(1, wait=0.7)

    ui.adb("shell", "am", "start", "-n", f"{package}/{MAIN_CLASS}")
    time.sleep(2.0)
    ui.tap(text="Home") or ui.tap(desc="Home")
    time.sleep(0.8)


def open_reader_and_bookmark(ui: AdbUi) -> bool:
    opened_collection = False
    for _ in range(3):
        for label in ("Sahih al-Bukhari", "Sahih Muslim"):
            if ui.tap(text=label):
                opened_collection = True
                break
        if opened_collection:
            break
        ui.swipe_up()
        time.sleep(0.8)
    if not opened_collection:
        raise RuntimeError(f"could not open collection; ui={ui.visible_blob()[:250]}")
    time.sleep(1.5)

    tapped_book = False
    for label in ("Revelation", "Faith", "Book of Revelation"):
        if ui.tap(contains=label):
            tapped_book = True
            break
    if not tapped_book:
        tapped_book = ui.tap(text="1")
    if not tapped_book:
        raise RuntimeError(f"could not open book; ui={ui.visible_blob()[:250]}")

    if not ui.wait_for(lambda: "Hadith Options" in ui.visible_blob(), timeout=20.0, interval=1.0):
        ui.swipe_up()
        time.sleep(0.8)
    if not ui.wait_for(lambda: "Hadith Options" in ui.visible_blob(), timeout=15.0, interval=1.0):
        raise RuntimeError(f"reader did not open; ui={ui.visible_blob()[:300]}")

    if not ui.tap(desc="Hadith Options"):
        raise RuntimeError("Hadith Options button missing")
    time.sleep(1.0)
    bookmarked = ui.tap(text="Add to Bookmarks") or ui.tap(contains="Bookmark")
    time.sleep(0.8)
    return bookmarked


def test_translation_download(ui: AdbUi, package: str) -> dict:
    info = {
        "screen_opened": False,
        "catalog_loaded": False,
        "download_started": False,
        "download_finished": False,
        "details": "",
    }

    return_to_home(ui, package)
    opened = False
    if ui.tap(desc="Menu") or ui.tap(text="Menu"):
        time.sleep(0.8)
        if ui.tap(text="Settings") or ui.tap(contains="Settings"):
            time.sleep(1.0)
            opened = (
                ui.tap(text="Select translation")
                or ui.tap(contains="translation")
                or ui.tap(contains="Translation")
            )
    if not opened:
        info["details"] = f"could not open translations screen; ui={ui.visible_blob()[:250]}"
        return info

    time.sleep(2.0)
    blob = ui.visible_blob()
    info["screen_opened"] = "Translation" in blob or "Installed" in blob or "Available" in blob

    # Wait briefly for catalog refresh.
    ui.wait_for(
        lambda: "Available" in ui.visible_blob() or "Download" in ui.visible_blob(),
        timeout=20.0,
        interval=1.5,
    )
    blob = ui.visible_blob()
    info["catalog_loaded"] = "Available" in blob or "Download" in blob or "Installed" in blob

    # Try tapping Download on an available translation (scroll down if needed).
    tapped = False
    for _ in range(4):
        if ui.tap(desc="Download") or ui.tap(text="Download"):
            tapped = True
            break
        ui.swipe_up()
        time.sleep(0.8)

    info["download_started"] = tapped
    if not tapped:
        info["details"] = f"no Download button found; ui={ui.visible_blob()[:350]}"
        return info

    # Wait for download to complete (icon flips from Downloading/progress to Delete/Installed or Retry disappears).
    time.sleep(3.0)
    completed = ui.wait_for(
        lambda: (
            "Downloading" not in ui.visible_blob()
            and ("Delete" in ui.visible_blob() or "Remove" in ui.visible_blob() or "Retry" in ui.visible_blob())
        ),
        timeout=90.0,
        interval=2.0,
    )
    final_blob = ui.visible_blob()
    if completed and "Retry" not in final_blob:
        info["download_finished"] = True
        info["details"] = "download completed"
    elif "Retry" in final_blob:
        info["details"] = f"download failed (Retry shown); ui={final_blob[:300]}"
    else:
        info["details"] = f"download timed out or still in progress; ui={final_blob[:300]}"
    return info


def test_search(ui: AdbUi, package: str) -> bool:
    return_to_home(ui, package)
    if not (ui.tap(text="Search") or ui.tap(desc="Search")):
        return False
    time.sleep(1.5)

    # Wait briefly for search index or focus input box.
    root = ui.dump()
    target = None
    for node in root.iter("node"):
        cls = node.attrib.get("class") or ""
        if "EditText" in cls:
            target = node
            break
    if target is not None:
        x, y = center(target.attrib["bounds"])
        ui.tap_xy(x, y)
        time.sleep(0.4)
        ui.input_text("prayer")
        ui.adb("shell", "input", "keyevent", "KEYCODE_ENTER", check=False)
        time.sleep(3.5)

    blob = ui.visible_blob()
    return "prayer" in blob.lower()


def test_explore(ui: AdbUi, package: str) -> bool:
    return_to_home(ui, package)
    if not (ui.tap(text="Explore") or ui.tap(desc="Explore")):
        return False
    time.sleep(1.5)
    blob = ui.visible_blob()
    return "Explore" in blob and len(blob) > 30


def test_create_collection(ui: AdbUi, package: str) -> bool:
    return_to_home(ui, package)
    if not (ui.tap(text="Library") or ui.tap(desc="Library")):
        return False
    time.sleep(1.5)

    found_create = False
    for _ in range(4):
        if ui.tap(text="Create Collection") or ui.tap(contains="Create Collection"):
            found_create = True
            break
        ui.swipe_up()
        time.sleep(0.8)
    if not found_create:
        return False
    time.sleep(1.0)

    root = ui.dump()
    for node in root.iter("node"):
        cls = node.attrib.get("class") or ""
        if "EditText" in cls:
            x, y = center(node.attrib["bounds"])
            ui.tap_xy(x, y)
            time.sleep(0.3)
            break
    ui.input_text(TEST_COLLECTION_NAME)
    time.sleep(0.5)
    ui.tap_any("Create", "Save", "Done", "OK")
    time.sleep(1.5)
    return TEST_COLLECTION_NAME in ui.visible_blob()


def test_settings_screens(ui: AdbUi, package: str) -> dict[str, bool]:
    checks = {"settings": False, "theme": False, "language": False, "about": False}
    return_to_home(ui, package)
    if not (ui.tap(desc="Menu") or ui.tap(text="Menu")):
        return checks
    time.sleep(0.8)
    if ui.tap(text="Settings") or ui.tap(contains="Settings"):
        time.sleep(1.2)
        checks["settings"] = "Settings" in ui.visible_blob()
        if ui.tap(contains="Theme"):
            time.sleep(1.0)
            checks["theme"] = "Theme" in ui.visible_blob()
            ui.back(1, wait=0.7)
        if ui.tap(contains="Language"):
            time.sleep(1.0)
            checks["language"] = "Language" in ui.visible_blob()
            ui.back(1, wait=0.7)

    return_to_home(ui, package)
    if ui.tap(desc="Menu") or ui.tap(text="Menu"):
        time.sleep(0.8)
        if ui.tap(text="About Us") or ui.tap(contains="About"):
            time.sleep(1.0)
            checks["about"] = "SunnahApp" in ui.visible_blob() or "About" in ui.visible_blob()
    return checks


def scan_logcat_issues(ui: AdbUi, package: str) -> tuple[list[str], list[str]]:
    crash = ui.adb("logcat", "-d", "-b", "crash", check=False)
    main = ui.adb("logcat", "-d", check=False)

    fatals: list[str] = []
    warnings: list[str] = []

    fatal_tokens = (
        "FATAL EXCEPTION",
        "IllegalStateException",
        "NoSuchMethodError",
        "ClassNotFoundException",
        "SQLiteException",
        "SerializationException",
    )
    warn_tokens = (
        "WorkerFactory",
        "HiltWorker",
        "TranslationDownload",
        "SaveError",
        "MissingFieldException",
        "Unresolved reference",
        "Retrofit",
    )

    if package in crash:
        for line in crash.splitlines():
            if any(t in line for t in fatal_tokens):
                fatals.append(line)

    for line in main.splitlines():
        if f"ANR in {package}" in line:
            fatals.append(line)
        elif any(t in line for t in warn_tokens):
            if " E " in line or "Error" in line or "Exception" in line or "failed" in line.lower():
                warnings.append(line)

    return list(dict.fromkeys(fatals))[:20], list(dict.fromkeys(warnings))[:25]


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--avd", default="Medium_Phone")
    parser.add_argument("--serial")
    parser.add_argument("--keep-emulator", action="store_true")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    if not args.apk.exists() or not apk_is_signed(args.apk):
        print(f"APK missing or unsigned: {args.apk}", file=sys.stderr)
        return 2

    package = apk_package(args.apk)
    version = apk_version(args.apk)
    print(f"deep release test: {package} v{version}", flush=True)
    print(f"apk: {args.apk}", flush=True)

    started_here = False
    serial = args.serial
    if not serial:
        emus = emulator_serials()
        if emus:
            serial = emus[0]
        else:
            serial = start_emulator(args.avd, memory_mb=2048, cores=2, log_name="sunnah_deep")
            started_here = True

    try:
        ui = AdbUi(serial)
        wait_for_boot(ui)

        install_fresh(ui, args.apk, package)
        cold_start_ms = launch(ui, package, wait_s=2.0, clear_logcat=True)
        skip_onboarding(ui)
        if not ui.wait_for(lambda: on_home(ui), timeout=120.0, interval=2.0):
            raise RuntimeError("did not reach Home screen after setup")
        print(f"[1/7] Home ready (cold_start={cold_start_ms}ms)", flush=True)

        bookmarked = open_reader_and_bookmark(ui)
        ui.adb("shell", "dumpsys", "gfxinfo", package, "reset", check=False)
        for _ in range(4):
            ui.swipe_up()
            time.sleep(0.3)
        jank = janky_pct(ui, package)
        print(f"[2/7] Reader + bookmark={bookmarked} jank={jank:.1f}%", flush=True)

        dl = test_translation_download(ui, package)
        print(f"[3/7] Translation download: {dl}", flush=True)

        search_ok = test_search(ui, package)
        print(f"[4/7] Search ok={search_ok}", flush=True)

        explore_ok = test_explore(ui, package)
        print(f"[5/7] Explore ok={explore_ok}", flush=True)

        col_ok = test_create_collection(ui, package)
        print(f"[6/7] Create collection ok={col_ok}", flush=True)

        settings_checks = test_settings_screens(ui, package)
        print(f"[7/7] Settings checks: {settings_checks}", flush=True)

        # Force-stop and verify data persists
        launch(ui, package, wait_s=3.0)
        ui.wait_for(lambda: on_home(ui), timeout=30.0, interval=1.5)
        ui.tap(text="Library") or ui.tap(desc="Library")
        time.sleep(1.5)
        top_blob = ui.visible_blob()
        ui.swipe_up()
        time.sleep(0.8)
        combined = f"{top_blob} | {ui.visible_blob()}"
        persisted_history = "Reading History" in combined and any(
            t in combined for t in ("Bukhari", "Muslim", "Revelation", "Faith", "1:")
        )
        persisted_bookmark = "Bookmarks" in combined and any(
            t in combined for t in ("Bukhari", "Muslim", "Revelation", "Faith", "1:")
        )
        persisted_collection = (TEST_COLLECTION_NAME in combined) if col_ok else None
        print(
            f"[persist] history={persisted_history} bookmark={persisted_bookmark} "
            f"collection={persisted_collection}",
            flush=True,
        )

        pss = pss_mb(ui, package)
        fatals, warnings = scan_logcat_issues(ui, package)
        print(f"[metrics] pss={pss:.1f}MB fatals={len(fatals)} warnings={len(warnings)}", flush=True)
        for line in fatals:
            print(f"  FATAL: {line}")
        for line in warnings:
            print(f"  WARN:  {line}")

        passed = (
            bookmarked
            and dl["screen_opened"]
            and dl["catalog_loaded"]
            and dl["download_started"]
            and dl["download_finished"]
            and search_ok
            and explore_ok
            and col_ok
            and all(settings_checks.values())
            and persisted_history
            and persisted_bookmark
            and (persisted_collection in (None, True))
            and not fatals
        )
        print("\nRESULT:", "PASS" if passed else "FAIL", flush=True)
        return 0 if passed else 1
    finally:
        if started_here and not args.keep_emulator and serial:
            stop_emulator(serial)


if __name__ == "__main__":
    os.chdir(ROOT)
    raise SystemExit(main())
