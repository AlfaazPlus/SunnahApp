#!/usr/bin/env python3
"""Generate the Google Play feature graphic.

  python3 scripts/feature_graphic.py
"""

from __future__ import annotations

import json

from PIL import Image, ImageDraw, ImageFilter

from play_screenshots import BACKGROUND, font
from screenshots import ROOT, atomic_image

WIDTH, HEIGHT = 1024, 500
SCALE = 2
IMAGES = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images"
SOURCE = ROOT / "repo_assets" / "screenshots"


def s(value: float) -> int:
    return round(value * SCALE)


def add_shadow(canvas: Image.Image, image: Image.Image, x: int, y: int) -> None:
    shadow = Image.new("L", canvas.size, 0)
    shadow.paste(image.getchannel("A").point(lambda alpha: alpha * 80 // 255), (x, y + s(6)))
    shadow = shadow.filter(ImageFilter.GaussianBlur(s(10)))
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    layer.putalpha(shadow)
    canvas.alpha_composite(layer)
    canvas.alpha_composite(image, (x, y))


def load_logo(height: int) -> Image.Image:
    with Image.open(ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi" / "logo_full.webp") as image:
        logo = image.convert("RGBA")

    width = round(logo.width * height / logo.height)

    return logo.resize((width, height), Image.Resampling.LANCZOS)


def render() -> Image.Image:
    canvas = Image.new("RGBA", (s(WIDTH), s(HEIGHT)), BACKGROUND)
    mapping = json.loads((SOURCE / "mapping.json").read_text(encoding="utf-8"))
    images = {entry["id"]: SOURCE / entry["image"] for entry in mapping["screenshots"]}

    for shot_id, x, y, width in (
        ("03-reader", 748, 112, 226),
        ("01-home", 548, 52, 238),
    ):
        with Image.open(images[shot_id]) as image:
            screen = image.convert("RGBA")

        height = round(screen.height * width / screen.width)
        screen = screen.resize((s(width), s(height)), Image.Resampling.LANCZOS)
        add_shadow(canvas, screen, s(x), s(y))

    draw = ImageDraw.Draw(canvas)
    left = 64
    logo = load_logo(s(48))
    canvas.alpha_composite(logo, (s(left), s(112)))

    headline = font(s(88), 750, 85)
    draw.text((s(left), s(260)), "Explore the", font=headline, fill="#000000", anchor="ls")
    draw.text((s(left), s(348)), "Sunnah", font=headline, fill="#000000", anchor="ls")
    draw.text(
        (s(left), s(400)),
        "Private and Offline",
        font=font(s(32), 400, 100),
        fill="#000000",
        anchor="ls",
    )

    return canvas.convert("RGB").resize((WIDTH, HEIGHT), Image.Resampling.LANCZOS)


def main() -> None:
    output = IMAGES / "featureGraphic.png"
    atomic_image(render(), output)
    print(f"Saved {output}")


if __name__ == "__main__":
    main()
