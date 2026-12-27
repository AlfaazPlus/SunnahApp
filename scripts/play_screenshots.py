#!/usr/bin/env python3
"""Generate Play Store screenshots from the captured transparent screenshots.

  python3 scripts/play_screenshots.py
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

from screenshots import ROOT, atomic_image

FONT = Path(__file__).resolve().parent / "fonts" / "Archivo.ttf"
WIDTH, HEIGHT = 1440, 2560
BACKGROUND = "#bdbdbd"

PLAY_SCREENSHOTS = [
    ("01-home", "Explore the Sunnah", "Private and Offline"),
    ("03-reader", "Read with Clarity", "Arabic and Translations"),
    ("10-search", "Find Any Hadith", "Search Across Collections"),
    ("09-explanation", "Understand Each Hadith", "Explanations and Key Takeaways"),
    ("05-narrators", "Follow the Isnad", "Learn About the Narrators"),
    ("07-related", "Compare Narrations", "Study Related Hadiths"),
    ("11-library", "Your Personal Library", "Bookmarks, Notes, and Collections"),
    ("04-reader-settings", "Make It Your Own", "Customize Your Reading"),
]


def font(size: int, weight: int, width: int) -> ImageFont.FreeTypeFont:
    result = ImageFont.truetype(str(FONT), size)
    values = {b"Weight": weight, b"Width": width}
    result.set_variation_by_axes([values[axis["name"]] for axis in result.get_variation_axes()])

    return result


def fitted_font(draw: ImageDraw.ImageDraw, text: str, size: int, weight: int, width: int):
    result = font(size, weight, width)

    while draw.textlength(text, font=result) > WIDTH - 120 and size > 40:
        size -= 2
        result = font(size, weight, width)

    return result


def render(source: Path, title: str, subtitle: str) -> Image.Image:
    canvas = Image.new("RGBA", (WIDTH, HEIGHT), BACKGROUND)
    draw = ImageDraw.Draw(canvas)

    title_font = fitted_font(draw, title, 124, 750, 85)
    subtitle_font = fitted_font(draw, subtitle, 80, 400, 100)

    draw.text((WIDTH // 2, 208), title, font=title_font, fill="#000000", anchor="ms")
    draw.text((WIDTH // 2, 316), subtitle, font=subtitle_font, fill="#000000", anchor="ms")

    with Image.open(source) as image:
        screen = image.convert("RGBA")

    screen_width = 1190
    screen_height = round(screen.height * screen_width / screen.width)
    screen = screen.resize((screen_width, screen_height), Image.Resampling.LANCZOS)
    x = (WIDTH - screen_width) // 2
    y = 402

    shadow = Image.new("L", canvas.size, 0)
    shadow.paste(screen.getchannel("A").point(lambda alpha: alpha * 90 // 255), (x, y + 12))
    shadow = shadow.filter(ImageFilter.GaussianBlur(24))
    shadow_layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    shadow_layer.putalpha(shadow)
    canvas = Image.alpha_composite(canvas, shadow_layer)
    canvas.alpha_composite(screen, (x, y))

    # Google Play requires 24-bit PNGs without transparency.
    return canvas.convert("RGB")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--input", type=Path, default=ROOT / "repo_assets" / "screenshots")
    parser.add_argument("--output", type=Path, default=ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "phoneScreenshots")
    args = parser.parse_args()

    try:
        mapping = json.loads((args.input / "mapping.json").read_text(encoding="utf-8"))
        images = {entry["id"]: args.input / entry["image"] for entry in mapping["screenshots"]}
        missing = [shot_id for shot_id, _, _ in PLAY_SCREENSHOTS if shot_id not in images or not images[shot_id].is_file()]

        if missing:
            raise RuntimeError("Missing screenshots: " + ", ".join(missing))

        for index, (shot_id, title, subtitle) in enumerate(PLAY_SCREENSHOTS, 1):
            path = args.output / f"Screenshot_{index}.png"
            atomic_image(render(images[shot_id], title, subtitle), path)
            print(f"Saved {path}")

        return 0
    except (OSError, ValueError, KeyError, RuntimeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)

        return 1


if __name__ == "__main__":
    sys.exit(main())
