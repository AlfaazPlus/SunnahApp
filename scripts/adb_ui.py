#!/usr/bin/env python3
"""ADB + uiautomator helpers for SunnahApp emulator tests."""

from __future__ import annotations

import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

UI_REMOTE = "/sdcard/sunnah_device_ui.xml"
UI_LOCAL = Path("/tmp/sunnah_device_ui.xml")


class AdbUi:
    def __init__(self, serial: str | None = None) -> None:
        self.serial = serial

    def adb(self, *args: str, check: bool = True) -> str:
        cmd = ["adb"]
        if self.serial:
            cmd += ["-s", self.serial]
        cmd += list(args)
        result = subprocess.run(cmd, text=True, capture_output=True)
        if check and result.returncode != 0:
            raise RuntimeError(f"cmd failed {cmd}: {result.stderr or result.stdout}")
        return (result.stdout or "") + (result.stderr or "")

    def dump(self) -> ET.Element:
        last_error: Exception | None = None
        for _ in range(4):
            try:
                self.adb("shell", "uiautomator", "dump", UI_REMOTE)
                self.adb("pull", UI_REMOTE, str(UI_LOCAL))
                return ET.parse(UI_LOCAL).getroot()
            except Exception as exc:
                last_error = exc
                time.sleep(0.8)
        raise RuntimeError(f"uiautomator dump failed: {last_error}")

    def all_texts(self, root: ET.Element | None = None) -> list[str]:
        root = root or self.dump()
        return [n.attrib.get("text") or "" for n in root.iter("node") if n.attrib.get("text")]

    def all_descs(self, root: ET.Element | None = None) -> list[str]:
        root = root or self.dump()
        return [
            n.attrib.get("content-desc") or ""
            for n in root.iter("node")
            if n.attrib.get("content-desc")
        ]

    def find_nodes(
        self,
        *,
        text: str | None = None,
        desc: str | None = None,
        contains: str | None = None,
    ) -> list[ET.Element]:
        root = self.dump()
        out: list[ET.Element] = []
        for node in root.iter("node"):
            label = node.attrib.get("text") or ""
            desc_label = node.attrib.get("content-desc") or ""
            matched = False
            if text is not None and label == text:
                matched = True
            if desc is not None and desc_label == desc:
                matched = True
            if contains is not None and (contains in label or contains in desc_label):
                matched = True
            if matched:
                out.append(node)
        return out

    def tap(
        self,
        *,
        text: str | None = None,
        desc: str | None = None,
        contains: str | None = None,
        index: int = 0,
    ) -> bool:
        nodes = self.find_nodes(text=text, desc=desc, contains=contains)
        if index >= len(nodes):
            return False
        x, y = center(nodes[index].attrib["bounds"])
        self.adb("shell", "input", "tap", str(x), str(y))
        return True

    def tap_xy(self, x: int, y: int) -> None:
        self.adb("shell", "input", "tap", str(x), str(y))

    def tap_any(self, *labels: str) -> bool:
        for label in labels:
            if self.tap(text=label) or self.tap(desc=label) or self.tap(contains=label):
                return True
        return False

    def input_text(self, value: str) -> None:
        escaped = value.replace(" ", "%s")
        self.adb("shell", "input", "text", escaped)

    def back(self, times: int = 1, wait: float = 0.8) -> None:
        for _ in range(times):
            self.adb("shell", "input", "keyevent", "KEYCODE_BACK")
            time.sleep(wait)

    def swipe_up(self, duration_ms: int = 350) -> None:
        width, height = self.screen_size()
        x = width // 2
        self.adb(
            "shell",
            "input",
            "swipe",
            str(x),
            str(int(height * 0.72)),
            str(x),
            str(int(height * 0.28)),
            str(duration_ms),
        )

    def screen_size(self) -> tuple[int, int]:
        out = self.adb("shell", "wm", "size")
        override = re.search(r"Override size:\s*(\d+)x(\d+)", out)
        physical = re.search(r"Physical size:\s*(\d+)x(\d+)", out)
        match = override or physical or re.search(r"(\d+)x(\d+)", out)
        if not match:
            return 1080, 1920
        return int(match[1]), int(match[2])

    def wait_for(self, predicate, timeout: float = 20.0, interval: float = 1.0) -> bool:
        end = time.time() + timeout
        while time.time() < end:
            try:
                if predicate():
                    return True
            except Exception:
                pass
            time.sleep(interval)
        return False

    def top_activity(self) -> str:
        out = self.adb("shell", "dumpsys", "activity", "activities")
        for line in out.splitlines():
            if "topResumedActivity" in line or "mResumedActivity" in line:
                return line.strip()
        return ""

    def visible_blob(self) -> str:
        root = self.dump()
        parts = self.all_texts(root) + self.all_descs(root)
        return " | ".join(part for part in parts if part)


def center(bounds: str) -> tuple[int, int]:
    match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
    if not match:
        raise ValueError(f"bad bounds: {bounds}")
    return (int(match[1]) + int(match[3])) // 2, (int(match[2]) + int(match[4])) // 2


def sdk_tool(name: str) -> str | None:
    found = subprocess.run(["which", name], text=True, capture_output=True)
    if found.returncode == 0:
        return found.stdout.strip()

    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or ""
    if not sdk:
        return None

    candidates = [
        Path(sdk) / "platform-tools" / name,
        Path(sdk) / "emulator" / name,
    ]
    build_tools = Path(sdk) / "build-tools"
    if build_tools.is_dir():
        for version in sorted(build_tools.iterdir(), reverse=True):
            candidates.append(version / name)

    for candidate in candidates:
        if candidate.exists():
            return str(candidate)
    return None


def apk_is_signed(apk: Path) -> bool:
    apksigner = sdk_tool("apksigner")
    if apksigner:
        result = subprocess.run(
            [apksigner, "verify", str(apk)],
            text=True,
            capture_output=True,
        )
        return result.returncode == 0

    result = subprocess.run(
        ["jarsigner", "-verify", str(apk)],
        text=True,
        capture_output=True,
    )
    return result.returncode == 0 and "unsigned" not in (result.stdout + result.stderr).lower()


def apk_package(apk: Path) -> str:
    aapt = sdk_tool("aapt")
    if aapt:
        out = subprocess.run(
            [aapt, "dump", "badging", str(apk)],
            text=True,
            capture_output=True,
        )
        match = re.search(r"package: name='([^']+)'", out.stdout)
        if match:
            return match[1]
    if "debug" in apk.name.lower():
        return "com.alfaazplus.sunnah.debug"
    return "com.alfaazplus.sunnah"


def apk_version(apk: Path) -> str:
    aapt = sdk_tool("aapt")
    if aapt:
        out = subprocess.run(
            [aapt, "dump", "badging", str(apk)],
            text=True,
            capture_output=True,
        )
        match = re.search(r"versionName='([^']+)'", out.stdout)
        if match:
            return match[1]
    return apk.stem


def connected_serials() -> list[str]:
    out = subprocess.run(["adb", "devices"], text=True, capture_output=True).stdout
    serials: list[str] = []
    for line in out.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device":
            serials.append(parts[0])
    return serials


def emulator_serials() -> list[str]:
    return [s for s in connected_serials() if s.startswith("emulator-")]


def wait_for_boot(ui: AdbUi, timeout: float = 180.0) -> None:
    ui.adb("wait-for-device")
    end = time.time() + timeout
    while time.time() < end:
        booted = ui.adb("shell", "getprop", "sys.boot_completed", check=False).strip()
        if booted == "1":
            ui.adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
            ui.adb("shell", "wm", "dismiss-keyguard", check=False)
            return
        time.sleep(1.5)
    raise RuntimeError("emulator did not finish booting")


def stop_emulator(serial: str | None) -> None:
    cmd = ["adb"]
    if serial:
        cmd += ["-s", serial]
    cmd += ["emu", "kill"]
    subprocess.run(cmd, text=True, capture_output=True)
    time.sleep(2.0)


def start_emulator(avd: str, *, memory_mb: int, cores: int, log_name: str) -> str:
    emulator = sdk_tool("emulator")
    if not emulator:
        raise RuntimeError("emulator binary not found; set ANDROID_HOME")

    before = set(connected_serials())
    log_path = Path(f"/tmp/{log_name}.log")
    log_file = log_path.open("w")
    subprocess.Popen(
        [
            emulator,
            "-avd",
            avd,
            "-memory",
            str(memory_mb),
            "-cores",
            str(cores),
            "-no-snapshot-save",
            "-no-boot-anim",
            "-gpu",
            "auto",
        ],
        stdout=log_file,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )

    end = time.time() + 120.0
    serial: str | None = None
    while time.time() < end:
        now = [item for item in connected_serials() if item not in before]
        if now:
            serial = now[0]
            break
        time.sleep(1.0)
    if serial is None:
        raise RuntimeError(f"emulator did not appear; see {log_path}")

    wait_for_boot(AdbUi(serial))
    return serial


def device_ram_mb(ui: AdbUi) -> int:
    out = ui.adb("shell", "cat", "/proc/meminfo")
    match = re.search(r"MemTotal:\s+(\d+)\s+kB", out)
    if not match:
        return 0
    return int(match[1]) // 1024


def pss_mb(ui: AdbUi, package: str) -> float:
    out = ui.adb("shell", "dumpsys", "meminfo", package, check=False)
    match = re.search(r"TOTAL PSS:\s+(\d+)", out)
    if not match:
        match = re.search(r"^\s*TOTAL\s+(\d+)", out, re.M)
    if not match:
        return 0.0
    return int(match[1]) / 1024.0


def janky_pct(ui: AdbUi, package: str) -> float:
    out = ui.adb("shell", "dumpsys", "gfxinfo", package, check=False)
    match = re.search(r"Janky frames:\s+\d+\s+\(([\d.]+)%\)", out)
    if not match:
        return 0.0
    return float(match[1])


def fatal_lines(ui: AdbUi, package: str) -> list[str]:
    crash = ui.adb("logcat", "-d", "-b", "crash", check=False)
    main = ui.adb("logcat", "-d", check=False)
    hits: list[str] = []

    if package in crash:
        for line in crash.splitlines():
            if any(
                token in line
                for token in (
                    "FATAL EXCEPTION",
                    "IllegalStateException",
                    "NoSuchMethodError",
                    "ClassNotFoundException",
                    "SQLiteException",
                    "Migration",
                )
            ):
                hits.append(line)

    for line in main.splitlines():
        if f"ANR in {package}" in line:
            hits.append(line)

    seen: set[str] = set()
    unique: list[str] = []
    for line in hits:
        if line in seen:
            continue
        seen.add(line)
        unique.append(line)
    return unique[:15]
