"""Compose Play store screenshots (1080x1920) from raw emulator captures."""

from __future__ import annotations

import sys
from pathlib import Path

import arabic_reshaper
import numpy as np
from bidi.algorithm import get_display
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / "shots" / "raw"
OUT = ROOT / "brand" / "store" / "screenshots"
FONTS = ROOT / "core" / "designsystem" / "src" / "main" / "res" / "font"

W, H = 1080, 1920
PRIMARY = (0x6C, 0x4D, 0xF6)
SECONDARY = (0x00, 0xD4, 0xC8)

SHOTS = [
    ("home", "Packs that speak", "Photos, clips and voice", "حزم تنطق", "صور ومقاطع وصوت"),
    ("addstickers", "Four sticker sources", "Video · GIF · Sound · Live recording", "أربعة مصادر", "فيديو · GIF · صوت · تسجيل مباشر"),
    ("sound", "Record your voice", "Up to 10 seconds, plays on tap in WhatsApp", "سجل صوتك", "حتى 10 ثوان — يشغل عند النقر في واتساب"),
    ("pack-reactions", "Ready-made packs", "Six stickers per pack, one tap to add", "حزم جاهزة", "6 ملصقات في كل حزمة — أضفها بضغطة"),
    ("pack-hearts", "Add to WhatsApp", "Size and format checked before adding", "أضف إلى واتساب", "نتحقق من الحجم والصيغة قبل الإضافة"),
    ("newpack", "Static or animated", "Pick the type first", "ثابت أو متحرك", "اختر النوع أولا"),
    ("settings", "Your language & theme", "8 languages · Light and dark · Full RTL", "لغتك ومظهرك", "8 لغات · نهاري وليلي · RTL كامل"),
    ("about", "About the app", "Version, licenses and privacy", "حول التطبيق", "الإصدار والتراخيص والخصوصية"),
]


def shape(text: str, rtl: bool) -> str:
    if not rtl:
        return text
    return get_display(arabic_reshaper.reshape(text))


def font(name: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONTS / name), size)


def radial(size: tuple[int, int], center: tuple[float, float], radius: float, color: tuple[int, int, int], peak: int) -> Image.Image:
    width, height = size
    xs = np.arange(width, dtype=np.float32)[None, :]
    ys = np.arange(height, dtype=np.float32)[:, None]
    distance = np.sqrt((xs - center[0]) ** 2 + (ys - center[1]) ** 2) / radius
    alpha = (np.clip(1.0 - distance, 0.0, 1.0) ** 2 * peak).round().astype(np.uint8)
    rgb = np.zeros((height, width, 3), dtype=np.uint8)
    rgb[...] = color
    return Image.fromarray(np.dstack([rgb, alpha]), "RGBA")


def background(rtl: bool) -> Image.Image:
    top = np.array((22, 19, 42), dtype=np.float32)
    bottom = np.array((11, 11, 18), dtype=np.float32)
    ramp = np.linspace(0.0, 1.0, H, dtype=np.float32)[:, None, None]
    grad = (top * (1 - ramp) + bottom * ramp).astype(np.uint8)
    grad = np.repeat(grad, W, axis=1)
    base = Image.fromarray(grad, "RGB").convert("RGBA")
    base.alpha_composite(radial((W, H), (W * (0.12 if rtl else 0.88), 60), 780, PRIMARY, 150))
    base.alpha_composite(radial((W, H), (W * (0.1 if rtl else 0.9), H * 0.92), 640, SECONDARY, 46))
    return base


def compose(shot: str, title: str, sub: str, rtl: bool, out_path: Path) -> None:
    canvas = background(rtl)
    draw = ImageDraw.Draw(canvas)
    edge = W - 84 if rtl else 84

    def put(y: int, text: str, face: ImageFont.FreeTypeFont, fill: tuple[int, int, int], max_w: int = 900) -> None:
        shaped = shape(text, rtl)
        size = face.size
        while draw.textlength(shaped, font=face) > max_w and size > 24:
            size -= 2
            face = font(face.path.split("\\")[-1].split("/")[-1], size)
        width = draw.textlength(shaped, font=face)
        x = edge - width if rtl else edge
        draw.text((x, y), shaped, font=face, fill=fill)

    latin_face = font("inter_bold.ttf", 24)
    tag = "STICKER WORLD"
    tag_w = draw.textlength(tag, font=latin_face)
    draw.text((edge - tag_w if rtl else edge, 92), tag, font=latin_face, fill=(196, 190, 240))

    if rtl:
        put(136, title, font("ibm_plex_sans_arabic_bold.ttf", 76), (255, 255, 255))
        put(262, sub, font("ibm_plex_sans_arabic_medium.ttf", 36), (214, 209, 246))
    else:
        put(136, title, font("inter_bold.ttf", 72), (255, 255, 255))
        put(250, sub, font("inter_medium.ttf", 35), (214, 209, 246))

    raw = Image.open(RAW / f"{shot}-{'ar' if rtl else 'en'}.png").convert("RGB")
    raw = raw.crop((0, 96, 1080, 2400))
    phone_w = 884
    phone_h = int(raw.height * phone_w / raw.width)
    raw = raw.resize((phone_w, phone_h), Image.LANCZOS)

    phone_x = (W - phone_w) // 2
    phone_y = 372
    radius = 56

    mask = Image.new("L", (phone_w, phone_h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, phone_w, phone_h + radius], radius=radius, fill=255)

    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle(
        [phone_x - 4, phone_y + 10, phone_x + phone_w + 4, H], radius=radius, fill=(0, 0, 0, 170)
    )
    canvas.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(28)))

    frame = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    frame.paste(raw.convert("RGBA"), (phone_x, phone_y), mask)
    ImageDraw.Draw(frame).rounded_rectangle(
        [phone_x, phone_y, phone_x + phone_w, phone_y + phone_h + radius], radius=radius, outline=(255, 255, 255, 34), width=2
    )
    canvas.alpha_composite(frame)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    canvas.convert("RGB").save(out_path, optimize=True)


def main() -> None:
    for index, entry in enumerate(SHOTS, start=1):
        shot, title_en, sub_en, title_ar, sub_ar = entry
        compose(shot, title_en, sub_en, False, OUT / "en" / f"{index:02d}-{shot}.png")
        compose(shot, title_ar, sub_ar, True, OUT / "ar" / f"{index:02d}-{shot}.png")
        print("ok", index, shot, flush=True)


if __name__ == "__main__":
    main()
