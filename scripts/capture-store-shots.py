"""Drive the app on an emulator and capture raw store screenshots."""

from __future__ import annotations

import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / "shots" / "raw"
RAW.mkdir(parents=True, exist_ok=True)
SERIAL = "emulator-5554"
PKG = "com.rn0x.stickerworld.debug"
ACTIVITY = f"{PKG}/com.stickerworld.app.MainActivity"


def adb(*args: str) -> str:
    result = subprocess.run(
        ["adb", "-s", SERIAL, *args], capture_output=True, text=True, encoding="utf-8", errors="replace"
    )
    return result.stdout.strip()


def fresh() -> None:
    adb("shell", "am", "force-stop", PKG)
    time.sleep(0.6)
    adb("shell", "am", "start", "--activity-clear-task", "-n", ACTIVITY)
    time.sleep(7.0)


def tap(x: int, y: int, wait: float = 1.6) -> None:
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def swipe(x1: int, y1: int, x2: int, y2: int, ms: int = 400, wait: float = 1.5) -> None:
    adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms))
    time.sleep(wait)


def key(code: int, wait: float = 1.4) -> None:
    adb("shell", "input", "keyevent", str(code))
    time.sleep(wait)


def shot(name: str) -> None:
    adb("shell", "screencap", "-p", "/sdcard/s.png")
    adb("pull", "/sdcard/s.png", str(RAW / f"{name}.png"))
    print("saved", name, flush=True)


HOME = {"ar": (572, 2156), "en": (540, 2140)}
LIBRARY = {"ar": (856, 2156), "en": (220, 2156)}
SETTINGS = {"ar": (210, 2156), "en": (880, 2156)}


def home(lang: str) -> None:
    fresh()
    shot(f"home-{lang}")


def newpack(lang: str) -> None:
    fresh()
    tap(540, 1459)
    shot(f"newpack-{lang}")


def library(lang: str) -> None:
    fresh()
    tap(*LIBRARY[lang])
    swipe(540, 1750, 540, 900, 500)
    swipe(540, 1750, 540, 1300, 500)
    shot(f"library-{lang}")


def packed(lang: str, x: int, y: int, tag: str = "") -> None:
    fresh()
    tap(*LIBRARY[lang])
    tap(x, y, 2.4)
    shot(f"pack{tag}-{lang}")


def sources(lang: str, pack_x: int, pack_y: int) -> None:
    fresh()
    tap(*LIBRARY[lang])
    tap(pack_x, pack_y, 2.2)
    tap(540, 1676)
    shot(f"addstickers-{lang}")
    tap(540, 1520, 2.8)
    shot(f"sound-{lang}")


def settings(lang: str) -> None:
    fresh()
    tap(*SETTINGS[lang])
    shot(f"settings-{lang}")
    swipe(540, 1700, 540, 1150, 450)
    shot(f"settings2-{lang}")


if __name__ == "__main__":
    mode = sys.argv[1]
    lang = sys.argv[2]
    if mode == "home":
        home(lang)
    elif mode == "newpack":
        newpack(lang)
    elif mode == "library":
        library(lang)
    elif mode == "packed":
        packed(lang, int(sys.argv[3]), int(sys.argv[4]), sys.argv[5] if len(sys.argv) > 5 else "")
    elif mode == "sources":
        sources(lang, int(sys.argv[3]), int(sys.argv[4]))
    elif mode == "settings":
        settings(lang)
