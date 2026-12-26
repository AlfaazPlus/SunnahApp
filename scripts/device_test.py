#!/usr/bin/env python3
"""Emulator smoke + performance tests for SunnahApp release/debug builds.

Examples:
  python3 scripts/device_test.py
  python3 scripts/device_test.py --profile low
  python3 scripts/device_test.py --serial emulator-5554 --no-restart
  python3 scripts/device_test.py --apk app/build/outputs/apk/release/1.1.0-alpha.1-release.apk
"""

from __future__ import annotations

import argparse
import os
import re
import sys
import time
from dataclasses import dataclass
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from adb_ui import (
    AdbUi,
    apk_is_signed,
    apk_package,
    apk_version,
    device_ram_mb,
    emulator_serials,
    fatal_lines,
    janky_pct,
    pss_mb,
    start_emulator,
    stop_emulator,
    wait_for_boot,
)

ROOT = Path(__file__).resolve().parents[1]
APK_DIRS = (
    ROOT / "app/build/outputs/apk/release",
    ROOT / "app/build/outputs/apk/debug",
)
MAIN_CLASS = "com.alfaazplus.sunnah.ui.activities.MainActivity"


@dataclass(frozen=True)
class DeviceProfile:
    name: str
    memory_mb: int
    cores: int
    wm_size: str | None
    wm_density: int | None
    max_pss_mb: int
    max_cold_start_ms: int
    max_janky_pct: float
    setup_timeout_s: float


PROFILES = {
    "low": DeviceProfile(
        name="low",
        memory_mb=1536,
        cores=2,
        wm_size="720x1280",
        wm_density=320,
        max_pss_mb=320,
        max_cold_start_ms=15000,
        max_janky_pct=90.0,
        setup_timeout_s=150.0,
    ),
    "high": DeviceProfile(
        name="high",
        memory_mb=4096,
        cores=4,
        wm_size=None,
        wm_density=None,
        max_pss_mb=512,
        max_cold_start_ms=10000,
        max_janky_pct=80.0,
        setup_timeout_s=90.0,
    ),
}


def newest_apk() -> Path | None:
    apks: list[Path] = []
    for directory in APK_DIRS:
        if directory.is_dir():
            apks.extend(directory.glob("*.apk"))
    signed = [path for path in apks if apk_is_signed(path)]
    pool = signed or apks
    if not pool:
        return None
    return max(pool, key=lambda path: path.stat().st_mtime)


def apply_display(ui: AdbUi, profile: DeviceProfile) -> None:
    if profile.wm_size:
        ui.adb("shell", "wm", "size", profile.wm_size)
    else:
        ui.adb("shell", "wm", "size", "reset")

    if profile.wm_density:
        ui.adb("shell", "wm", "density", str(profile.wm_density))
    else:
        ui.adb("shell", "wm", "density", "reset")
    time.sleep(1.0)


def install_fresh(ui: AdbUi, apk: Path, package: str) -> None:
    ui.adb("uninstall", package, check=False)
    time.sleep(0.4)
    out = ui.adb("install", str(apk))
    if "Success" not in out:
        raise RuntimeError(f"install failed: {out}")
    ui.adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS", check=False)


def launch(ui: AdbUi, package: str, wait_s: float = 2.5) -> dict[str, str]:
    ui.adb("logcat", "-c", check=False)
    ui.adb("shell", "am", "force-stop", package, check=False)
    out = ui.adb("shell", "am", "start", "-W", "-n", f"{package}/{MAIN_CLASS}")
    time.sleep(wait_s)
    metrics: dict[str, str] = {}
    for key in ("ThisTime", "TotalTime", "WaitTime"):
        match = re.search(rf"{key}:\s+(\d+)", out)
        if match:
            metrics[key] = match[1]
    return metrics


def dismiss_interruptions(ui: AdbUi) -> None:
    ui.tap_any(
        "Allow",
        "While using the app",
        "Don't allow",
        "Got it",
        "Not now",
        "Wait",
    )


def on_home(ui: AdbUi) -> bool:
    blob = ui.visible_blob()
    if "Preparing your hadith library" in blob:
        return False
    return ("Home" in blob and "Library" in blob) and (
        "SunnahApp" in blob or "Sahih" in blob or "Hadith" in blob
    )


def skip_onboarding(ui: AdbUi) -> None:
    time.sleep(2.0)
    dismiss_interruptions(ui)
    if on_home(ui):
        return

    if ui.tap(text="Skip") or ui.tap(contains="Skip"):
        time.sleep(1.5)
        dismiss_interruptions(ui)
        return

    for _ in range(6):
        if on_home(ui):
            return
        if not ui.tap_any("Next", "Get started", "Done"):
            break
        time.sleep(1.2)
    dismiss_interruptions(ui)


def wait_setup_and_home(ui: AdbUi, timeout: float) -> bool:
    return ui.wait_for(lambda: on_home(ui), timeout=timeout, interval=2.0)


def open_reader(ui: AdbUi) -> None:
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
        raise RuntimeError("could not open a hadith collection from Home")

    time.sleep(1.5)

    opened_book = False
    for label in ("Revelation", "Faith", "Book of Revelation"):
        if ui.tap(contains=label):
            opened_book = True
            break
    if not opened_book:
        opened_book = ui.tap(text="1")
    if not opened_book:
        raise RuntimeError("could not open a book from Books Index")

    ready = ui.wait_for(
        lambda: "Hadith Options" in ui.visible_blob(),
        timeout=20.0,
        interval=1.0,
    )
    if not ready:
        ui.swipe_up()
        time.sleep(0.8)
        ready = ui.wait_for(
            lambda: "Hadith Options" in ui.visible_blob(),
            timeout=15.0,
            interval=1.0,
        )
    if not ready:
        raise RuntimeError("reader did not become ready")


def return_to_main(ui: AdbUi, package: str) -> None:
    for _ in range(5):
        blob = ui.visible_blob()
        if "Home" in blob and "Library" in blob and "Search" in blob:
            ui.tap(text="Home") or ui.tap(desc="Home")
            time.sleep(0.8)
            return
        if package not in ui.top_activity():
            break
        ui.back(1)

    ui.adb("shell", "am", "start", "-n", f"{package}/{MAIN_CLASS}")
    time.sleep(2.0)
    ui.tap(text="Home") or ui.tap(desc="Home")
    time.sleep(0.8)


def check_tabs(ui: AdbUi) -> dict[str, bool]:
    checks = {"explore_ok": False, "library_ok": False, "search_ok": False}

    if ui.tap(text="Explore") or ui.tap(desc="Explore"):
        time.sleep(1.5)
        blob = ui.visible_blob()
        checks["explore_ok"] = "Explore" in blob and len(blob) > 20

    if ui.tap(text="Library") or ui.tap(desc="Library"):
        time.sleep(1.5)
        blob = ui.visible_blob()
        checks["library_ok"] = all(
            label in blob for label in ("Reading History", "Bookmarks", "Collections")
        )

    if ui.tap(text="Search") or ui.tap(desc="Search"):
        time.sleep(1.5)
        blob = ui.visible_blob()
        checks["search_ok"] = "Search" in blob

    return checks


def run_profile(
    ui: AdbUi,
    profile: DeviceProfile,
    apk: Path,
    package: str,
) -> dict:
    result = {
        "profile": profile.name,
        "ram_mb": device_ram_mb(ui),
        "cold_start_ms": 0,
        "home_ok": False,
        "reader_ok": False,
        "explore_ok": False,
        "library_ok": False,
        "search_ok": False,
        "pss_mb": 0.0,
        "janky_pct": 0.0,
        "fatals": [],
        "errors": [],
    }

    install_fresh(ui, apk, package)

    start = launch(ui, package, wait_s=2.0)
    result["cold_start_ms"] = int(start.get("TotalTime") or start.get("WaitTime") or 0)
    skip_onboarding(ui)

    if not wait_setup_and_home(ui, profile.setup_timeout_s):
        result["errors"].append("home screen did not appear after onboarding/setup")
        result["pss_mb"] = pss_mb(ui, package)
        result["fatals"] = fatal_lines(ui, package)
        return result
    result["home_ok"] = True

    try:
        open_reader(ui)
        result["reader_ok"] = True
    except Exception as exc:
        result["errors"].append(str(exc))
        result["pss_mb"] = pss_mb(ui, package)
        result["fatals"] = fatal_lines(ui, package)
        return result

    ui.adb("shell", "dumpsys", "gfxinfo", package, "reset", check=False)
    for _ in range(6):
        ui.swipe_up()
        time.sleep(0.35)
    time.sleep(0.8)
    result["janky_pct"] = janky_pct(ui, package)
    result["pss_mb"] = pss_mb(ui, package)

    return_to_main(ui, package)
    tab_checks = check_tabs(ui)
    result.update(tab_checks)
    for key in ("explore_ok", "library_ok", "search_ok"):
        if not result[key]:
            result["errors"].append(f"{key} failed")

    result["pss_mb"] = max(result["pss_mb"], pss_mb(ui, package))
    result["fatals"] = fatal_lines(ui, package)
    return result


def profile_passed(result: dict, profile: DeviceProfile) -> bool:
    if result["errors"] or result["fatals"]:
        return False
    if not (
        result["home_ok"]
        and result["reader_ok"]
        and result["explore_ok"]
        and result["library_ok"]
        and result["search_ok"]
    ):
        return False
    if result["cold_start_ms"] and result["cold_start_ms"] > profile.max_cold_start_ms:
        return False
    if result["pss_mb"] and result["pss_mb"] > profile.max_pss_mb:
        return False
    if result["janky_pct"] > profile.max_janky_pct:
        return False
    return True


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--profile", choices=("low", "high", "both"), default="both")
    parser.add_argument("--avd", default="Medium_Phone")
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--serial", help="Target specific ADB serial (never picks physical devices automatically)")
    parser.add_argument(
        "--no-restart",
        action="store_true",
        help="Use the running emulator as-is; only apply display size/density",
    )
    parser.add_argument(
        "--keep-emulator",
        action="store_true",
        help="Leave an emulator started by this script running",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    apk = args.apk or newest_apk()
    if apk is None or not apk.exists():
        print("APK missing. Build :app:assembleRelease (or :app:assembleDebug) or pass --apk.", file=sys.stderr)
        return 2
    if not apk_is_signed(apk):
        print(
            f"APK is unsigned: {apk}\n"
            "Sign it with your keystore (or pass a signed --apk).",
            file=sys.stderr,
        )
        return 2

    package = apk_package(apk)
    version = apk_version(apk)
    names = ("low", "high") if args.profile == "both" else (args.profile,)
    started_here = False
    serial = args.serial
    results = []

    print(f"apk: {apk} (v{version})", flush=True)
    print(f"package: {package}", flush=True)

    try:
        for name in names:
            profile = PROFILES[name]
            print(
                f"\n=== {profile.name}-end  ram={profile.memory_mb}MB cores={profile.cores} ===",
                flush=True,
            )

            if args.no_restart:
                emus = emulator_serials()
                serial = serial or (emus[0] if emus else None)
                if not serial:
                    raise RuntimeError("no running emulator; drop --no-restart or pass --serial")
            else:
                if serial and serial.startswith("emulator-"):
                    stop_emulator(serial)
                    serial = None
                elif not serial and emulator_serials():
                    stop_emulator(emulator_serials()[0])
                serial = start_emulator(
                    args.avd,
                    memory_mb=profile.memory_mb,
                    cores=profile.cores,
                    log_name=f"sunnah_emulator_{profile.name}",
                )
                started_here = True

            ui = AdbUi(serial)
            wait_for_boot(ui)
            apply_display(ui, profile)
            print(
                f"device={serial} ram={device_ram_mb(ui)}MB "
                f"display={ui.adb('shell', 'wm', 'size').strip()} "
                f"density={ui.adb('shell', 'wm', 'density').strip()}",
                flush=True,
            )
            result = run_profile(ui, profile, apk, package)
            result["passed"] = profile_passed(result, profile)
            results.append(result)
            print(
                f"start={result['cold_start_ms']}ms pss={result['pss_mb']:.1f}MB "
                f"jank={result['janky_pct']:.1f}% home={result['home_ok']} "
                f"reader={result['reader_ok']} explore={result['explore_ok']} "
                f"library={result['library_ok']} search={result['search_ok']} "
                f"fatals={len(result['fatals'])}",
                flush=True,
            )
            for error in result["errors"]:
                print(f"  error: {error}")
            for fatal in result["fatals"]:
                print(f"  fatal: {fatal}")
    finally:
        if started_here and not args.keep_emulator and serial:
            stop_emulator(serial)

    print("\n======== SUMMARY ========", flush=True)
    failed = False
    for result in results:
        status = "PASS" if result["passed"] else "FAIL"
        if not result["passed"]:
            failed = True
        print(
            f"{status} {result['profile']}: start={result['cold_start_ms']}ms "
            f"pss={result['pss_mb']:.1f}MB jank={result['janky_pct']:.1f}% "
            f"home={result['home_ok']} reader={result['reader_ok']} "
            f"explore={result['explore_ok']} library={result['library_ok']} "
            f"search={result['search_ok']}"
        )
    return 1 if failed else 0


if __name__ == "__main__":
    os.chdir(ROOT)
    raise SystemExit(main())
