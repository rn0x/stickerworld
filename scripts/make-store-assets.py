"""Generate Play store assets from the brand vectors in brand/*.svg.

Every shape here mirrors the SVG geometry 1:1 so the store icon is the same
artwork the launcher shows. Run: python scripts/make-store-assets.py
"""

from __future__ import annotations

import math
from pathlib import Path

import arabic_reshaper
import numpy as np
from bidi.algorithm import get_display
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "brand" / "store"
FONTS = ROOT / "core" / "designsystem" / "src" / "main" / "res" / "font"

INK = (20, 18, 31)
LIGHT = (251, 250, 255)
MUTED = (107, 104, 128)
PRIMARY = (0x6C, 0x4D, 0xF6)
SECONDARY = (0x00, 0xD4, 0xC8)
ACCENT = (0xFF, 0xB0, 0x20)


def hex_rgb(value: str) -> tuple[int, int, int]:
    value = value.lstrip("#")
    return int(value[0:2], 16), int(value[2:4], 16), int(value[4:6], 16)


def linear_gradient(
    size: tuple[int, int],
    start: tuple[float, float],
    end: tuple[float, float],
    stops: list[tuple[float, tuple[int, int, int]]],
) -> Image.Image:
    width, height = size
    xs = np.arange(width, dtype=np.float32)[None, :]
    ys = np.arange(height, dtype=np.float32)[:, None]
    dx, dy = end[0] - start[0], end[1] - start[1]
    denom = dx * dx + dy * dy
    t = ((xs - start[0]) * dx + (ys - start[1]) * dy) / denom
    t = np.clip(t, 0.0, 1.0)

    out = np.zeros((height, width, 3), dtype=np.float32)
    for index in range(len(stops) - 1):
        from_pos, from_color = stops[index]
        to_pos, to_color = stops[index + 1]
        span = max(to_pos - from_pos, 1e-6)
        local = np.clip((t - from_pos) / span, 0.0, 1.0)[..., None]
        blended = np.array(from_color, dtype=np.float32) * (1 - local) + np.array(
            to_color, dtype=np.float32
        ) * local
        mask = (t >= from_pos) & (t <= to_pos)
        out[mask] = blended[mask]
    return Image.fromarray(out.round().astype(np.uint8), "RGB")


BRAND_STOPS = [(0.0, PRIMARY), (1.0, SECONDARY)]


def draw_mark(
    canvas: Image.Image,
    box: tuple[float, float, float, float],
    gradient: bool,
    tail: bool = False,
) -> None:
    """Draw the bubble + sound bars inside box (x, y, size, size)."""
    x, y, size = box
    scale = size / 512.0

    def pt(px: float, py: float) -> tuple[float, float]:
        return x + px * scale, y + py * scale

    if gradient:
        bubble = linear_gradient(
            (int(round(size)), int(round(size))), (56 * scale, 56 * scale), (456 * scale, 456 * scale), BRAND_STOPS
        ).convert("RGBA")
        mask = Image.new("L", bubble.size, 0)
        mask_draw = ImageDraw.Draw(mask)
        mask_draw.rounded_rectangle([56 * scale, 56 * scale, 456 * scale, 456 * scale], radius=104 * scale, fill=255)
        if tail:
            tail_points = [
                pt(132, 428),
                pt(132, 486),
                pt(134, 496),
                pt(142, 504),
                pt(153, 506),
                pt(163, 502),
                pt(221, 470),
            ]
            mask_draw.polygon(tail_points, fill=255)
        canvas.paste(bubble, (int(round(x)), int(round(y))), mask)

    bars = [
        (156, 224, 24, 64),
        (200, 192, 24, 128),
        (244, 164, 24, 184),
        (288, 192, 24, 128),
        (332, 224, 24, 64),
    ]
    draw = ImageDraw.Draw(canvas)
    for bx, by, bw, bh in bars:
        draw.rounded_rectangle(
            [x + bx * scale, y + by * scale, x + (bx + bw) * scale, y + (by + bh) * scale],
            radius=(bw / 2) * scale,
            fill=(255, 255, 255, 255) if canvas.mode == "RGBA" else (255, 255, 255),
        )


def icon_variants() -> None:
    size = 512

    white = Image.new("RGB", (size, size), (255, 255, 255))
    draw_mark(white, (56, 56, 400), gradient=True)
    white.save(OUT / "icon-512-white.png", optimize=True)

    dark = Image.new("RGB", (size, size), INK)
    draw_mark(dark, (56, 56, 400), gradient=True)
    dark.save(OUT / "icon-512-dark.png", optimize=True)

    launcher = linear_gradient((size, size), (0, 0), (size, size), BRAND_STOPS).convert("RGBA")
    draw_mark(launcher, (99.6, 99.6, 312.9), gradient=True)
    launcher.convert("RGB").save(OUT / "icon-512-launcher.png", optimize=True)


def font(name: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONTS / name), size)


def shape(text: str, rtl: bool) -> str:
    """Pillow here has no libraqm, so joining and bidi are done in Python."""
    if not rtl:
        return text
    return get_display(arabic_reshaper.reshape(text))


def text_width(draw: ImageDraw.ImageDraw, text: str, face: ImageFont.FreeTypeFont) -> int:
    return int(round(draw.textlength(text, font=face)))


def draw_text(
    draw: ImageDraw.ImageDraw,
    xy: tuple[float, float],
    text: str,
    face: ImageFont.FreeTypeFont,
    fill: tuple[int, int, int],
    rtl: bool,
    right_edge: float | None = None,
) -> None:
    shaped = shape(text, rtl)
    x = xy[0]
    if right_edge is not None:
        x = right_edge - text_width(draw, shaped, face)
    draw.text((x, xy[1]), shaped, font=face, fill=fill, anchor="la")


def rounded_card(base: Image.Image, box: tuple[int, int, int, int], radius: int, shadow: int = 18) -> Image.Image:
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle(box, radius=radius, fill=(255, 255, 255, 255))
    return layer


def radial_glow(size: tuple[int, int], center: tuple[float, float], radius: float, peak: int = 255) -> Image.Image:
    width, height = size
    xs = np.arange(width, dtype=np.float32)[None, :]
    ys = np.arange(height, dtype=np.float32)[:, None]
    distance = np.sqrt((xs - center[0]) ** 2 + (ys - center[1]) ** 2) / radius
    alpha = np.clip(1.0 - distance, 0.0, 1.0) ** 2 * peak
    white = np.full((height, width, 3), 255, dtype=np.uint8)
    layer = np.dstack([white, alpha.round().astype(np.uint8)])
    return Image.fromarray(layer, "RGBA")


def decorative_bars(canvas: Image.Image, center_x: float, center_y: float, height: float, alpha: int) -> None:
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    ratios = [0.34, 0.66, 1.0, 0.66, 0.34]
    bar_w = height * 0.105
    gap = height * 0.145
    total = bar_w * 5 + gap * 4
    x = center_x - total / 2
    for ratio in ratios:
        bar_h = height * ratio
        draw.rounded_rectangle(
            [x, center_y - bar_h / 2, x + bar_w, center_y + bar_h / 2],
            radius=bar_w / 2,
            fill=(255, 255, 255, alpha),
        )
        x += bar_w + gap
    canvas.alpha_composite(layer)


def feature_graphic(rtl: bool) -> Image.Image:
    width, height = 1024, 500
    base = linear_gradient((width, height), (0, 0), (width, height), BRAND_STOPS).convert("RGBA")
    base.alpha_composite(radial_glow((width, height), (width * 0.28, height * 0.12), width * 0.75, 70))

    mark_size = 214
    mark_x = 90 if not rtl else width - 90 - mark_size
    decorative_bars(base, 96 if rtl else width - 96, 372, 150, 30)
    draw_mark(base, (mark_x, (height - mark_size) / 2, mark_size), gradient=True)

    title_face = font("ibm_plex_sans_arabic_bold.ttf", 58) if rtl else font("inter_bold.ttf", 52)
    sub_face = font("ibm_plex_sans_arabic_medium.ttf", 26) if rtl else font("inter_medium.ttf", 25)
    tag_face = font("ibm_plex_sans_arabic_semibold.ttf", 21) if rtl else font("inter_semibold.ttf", 21)
    brand_face = font("inter_bold.ttf", 19)

    text_right = width - 344 if rtl else 344
    title = "ملصقات بصوتك" if rtl else "Stickers in your voice"
    sub = "من صوتك · من مقاطعك · من صورك" if rtl else "Record  ·  Animate  ·  Add in one tap"

    draw = ImageDraw.Draw(base)
    brand = "STICKER WORLD"
    brand_w = text_width(draw, brand, brand_face)
    draw.text(
        (text_right - brand_w if rtl else text_right, 156),
        brand,
        font=brand_face,
        fill=(255, 255, 255, 190),
        anchor="la",
    )
    draw_text(draw, (text_right, 188), title, title_face, (255, 255, 255), rtl, text_right if rtl else None)
    draw_text(draw, (text_right, 268), sub, sub_face, (232, 230, 252), rtl, text_right if rtl else None)

    result = base.convert("RGB")
    result.save(OUT / ("feature-graphic-ar.png" if rtl else "feature-graphic-en.png"), optimize=True)
    return result


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    icon_variants()
    feature_graphic(rtl=False)
    feature_graphic(rtl=True)
    for path in sorted(OUT.glob("*.png")):
        with Image.open(path) as img:
            print(f"{path.name:32} {img.size[0]}x{img.size[1]}  {path.stat().st_size / 1024:.0f} KB")


if __name__ == "__main__":
    main()
