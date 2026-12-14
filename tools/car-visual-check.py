#!/usr/bin/env python3
"""Compare a CarHome screenshot with the checked-in baseline.

Usage:
  python3 tools/car-visual-check.py [screenshot.png]

Without a file it captures from the connected device with adb: put the phone
at 1920x720 (`wm size 1920x720`, `wm density 240`), open CarHomeActivity with
no server paired, then run it. The status bar is cropped the same way from
both images, the mean per-channel difference is printed, and anything over
--threshold fails.

Needs Pillow.
"""
import argparse
import subprocess
import sys
from io import BytesIO
from pathlib import Path

from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parent.parent
BASELINE = ROOT / "feature/auto/screenshots/car-home-1920x720.png"

# The status bar holds the clock and battery, which change every minute.
CROP_TOP = 48


def capture(serial: str | None = None) -> Image.Image:
    command = ["adb"] + (["-s", serial] if serial else []) + ["exec-out", "screencap", "-p"]
    png = subprocess.run(command, capture_output=True, check=True).stdout
    return Image.open(BytesIO(png)).convert("RGB")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("screenshot", nargs="?", help="PNG to check; omitted captures from adb")
    parser.add_argument("--threshold", type=float, default=3.0, help="percent mean difference allowed")
    parser.add_argument("--serial", help="adb device serial for the capture")
    args = parser.parse_args()

    baseline = Image.open(BASELINE).convert("RGB")
    image = Image.open(args.screenshot).convert("RGB") if args.screenshot else capture(args.serial)
    baseline = baseline.crop((0, CROP_TOP, baseline.width, baseline.height))
    image = image.crop((0, CROP_TOP, image.width, image.height))
    if image.size != baseline.size:
        print(f"size differs: {image.size} vs baseline {baseline.size}")
        return 2

    diff = ImageChops.difference(image, baseline)
    channels = diff.tobytes()
    percent = sum(channels) / (len(channels) * 255) * 100
    print(f"mean difference {percent:.3f}% (threshold {args.threshold}%)")
    return 0 if percent <= args.threshold else 1


if __name__ == "__main__":
    sys.exit(main())
