"""Generate README icons/badges and the GitHub social preview in the brand theme.

Run from the repository root:
    python scripts/make-readme-assets.py
"""

from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "brand" / "readme"
FONT_DIR = ROOT / "core" / "fonts" / "src" / "main" / "res" / "font"

PRIMARY = "#6C4DF6"
SECONDARY = "#00D4C8"
ACCENT = "#FFB020"
INK = "#14121F"
DARK = "#0B0B12"
LIGHT_SURFACE = "#FFFFFF"

GRADIENT_DEFS = f"""
  <defs>
    <linearGradient id="brand" x1="2" y1="2" x2="46" y2="46" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="{PRIMARY}"/>
      <stop offset="1" stop-color="{SECONDARY}"/>
    </linearGradient>
  </defs>
"""

ICONS: dict[str, str] = {
    "static": """
    <rect x="11" y="12" width="26" height="24" rx="5"/>
    <circle cx="18.5" cy="19.5" r="2.2" fill="#FFFFFF" stroke="none"/>
    <path d="M13.5 32.5 20.5 25.5 25.5 30 29.5 26 35.5 32"/>
    """,
    "animated": """
    <rect x="10" y="13" width="28" height="22" rx="5"/>
    <path d="M21 18.5v11l9.5-5.5z" fill="#FFFFFF" stroke="none"/>
    """,
    "audio": """
    <g fill="#FFFFFF" stroke="none">
      <rect x="10.5" y="19" width="4.4" height="10" rx="2.2"/>
      <rect x="17" y="14" width="4.4" height="20" rx="2.2"/>
      <rect x="23.5" y="11" width="4.4" height="26" rx="2.2"/>
      <rect x="30" y="14" width="4.4" height="20" rx="2.2"/>
      <rect x="36.5" y="19" width="4.4" height="10" rx="2.2" opacity="0.92"/>
    </g>
    """,
    "editor": """
    <path d="M16 11v21h21"/>
    <path d="M32 37V16H11"/>
    <path d="M22 22h9v9h-9z" opacity="0.65"/>
    """,
    "library": """
    <rect x="10.5" y="10.5" width="11" height="11" rx="3"/>
    <rect x="26.5" y="10.5" width="11" height="11" rx="3" fill="#FFFFFF" stroke="none"/>
    <rect x="10.5" y="26.5" width="11" height="11" rx="3"/>
    <rect x="26.5" y="26.5" width="11" height="11" rx="3"/>
    """,
    "share": """
    <path d="M24 30V11"/>
    <path d="M17.5 17.5 24 11l6.5 6.5"/>
    <path d="M14 24v9.5a3.5 3.5 0 0 0 3.5 3.5h13A3.5 3.5 0 0 0 34 33.5V24"/>
    """,
    "privacy": """
    <path d="M24 9.5 36 14.5v8.8c0 7.4-4.9 12.4-12 15.7-7.1-3.3-12-8.3-12-15.7v-8.8z"/>
    <path d="m18.5 24.5 4 4 7.5-8.5"/>
    """,
    "languages": """
    <circle cx="24" cy="24" r="13.5"/>
    <ellipse cx="24" cy="24" rx="6.2" ry="13.5"/>
    <path d="M10.5 24h27"/>
    <path d="M13 17.5h22M13 30.5h22" opacity="0.75"/>
    """,
}


def build_icons() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    for name, body in ICONS.items():
        svg = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48" width="48" height="48" role="img" aria-label="Sticker World {name} icon">
{GRADIENT_DEFS}
  <rect x="1" y="1" width="46" height="46" rx="14" fill="url(#brand)"/>
  <g fill="none" stroke="{LIGHT_SURFACE}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">
    {body.strip()}
  </g>
</svg>
"""
        (OUT / f"{name}.svg").write_text(svg, encoding="utf-8")


def build_badges() -> None:
    play_badge = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 76" width="300" height="76" role="img" aria-label="Get it on Google Play">
  <defs>
    <linearGradient id="edge" x1="0" y1="0" x2="300" y2="76" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="{PRIMARY}"/>
      <stop offset="1" stop-color="{SECONDARY}"/>
    </linearGradient>
    <linearGradient id="play" x1="27" y1="19" x2="57" y2="57" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="{PRIMARY}"/>
      <stop offset="1" stop-color="{SECONDARY}"/>
    </linearGradient>
  </defs>
  <rect x="1" y="1" width="298" height="74" rx="16" fill="{INK}" stroke="url(#edge)" stroke-width="2"/>
  <path d="M29 18.5 57.5 38 29 57.5z" fill="url(#play)"/>
  <path d="M29 18.5 40.5 30.2 29 38z" fill="#FFFFFF" opacity="0.25"/>
  <text x="72" y="30" font-family="Inter, 'Segoe UI', Arial, sans-serif" font-size="10.5" font-weight="600" letter-spacing="1.9" fill="#B9B5D2">GET IT ON</text>
  <text x="72" y="57" font-family="Inter, 'Segoe UI', Arial, sans-serif" font-size="26" font-weight="700" fill="#FFFFFF">Google Play</text>
</svg>
"""
    (OUT / "get-google-play.svg").write_text(play_badge, encoding="utf-8")

    apk_badge = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 76" width="300" height="76" role="img" aria-label="Download APK from GitHub Releases">
  <defs>
    <linearGradient id="fill" x1="0" y1="0" x2="300" y2="76" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="{PRIMARY}"/>
      <stop offset="1" stop-color="{SECONDARY}"/>
    </linearGradient>
  </defs>
  <rect x="1" y="1" width="298" height="74" rx="16" fill="url(#fill)"/>
  <circle cx="42" cy="38" r="19" fill="#FFFFFF" opacity="0.16"/>
  <g fill="none" stroke="#FFFFFF" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
    <path d="M42 25v22"/>
    <path d="m33.5 39 8.5 8.5 8.5-8.5"/>
    <path d="M32 53h20" opacity="0.85"/>
  </g>
  <text x="74" y="34" font-family="Inter, 'Segoe UI', Arial, sans-serif" font-size="22" font-weight="700" fill="#FFFFFF">Download APK</text>
  <text x="74" y="54" font-family="Inter, 'Segoe UI', Arial, sans-serif" font-size="11.5" font-weight="500" fill="#EAF8F8">GitHub Releases · Android 8.0+</text>
</svg>
"""
    (OUT / "download-apk.svg").write_text(apk_badge, encoding="utf-8")


def hex_rgb(value: str) -> tuple[int, int, int]:
    value = value.lstrip("#")
    return tuple(int(value[i : i + 2], 16) for i in (0, 2, 4))  # type: ignore[return-value]


def rounded_mask(size: tuple[int, int], radius: int) -> Image.Image:
    mask = Image.new("L", size, 0)
    draw = ImageDraw.Draw(mask)
    draw.rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius=radius, fill=255)
    return mask


def font(name: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONT_DIR / name), size)


def build_social_preview() -> None:
    width, height = 1280, 640
    canvas = Image.new("RGB", (width, height), hex_rgb(DARK))

    # Soft brand-colored glows.
    glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    glow_draw = ImageDraw.Draw(glow)
    glow_draw.ellipse((620, -220, 1180, 340), fill=hex_rgb(PRIMARY) + (120,))
    glow_draw.ellipse((760, 300, 1380, 860), fill=hex_rgb(SECONDARY) + (95,))
    glow = glow.filter(ImageFilter.GaussianBlur(120))
    canvas = Image.alpha_composite(canvas.convert("RGBA"), glow)

    # Subtle grid dots.
    dots = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    dots_draw = ImageDraw.Draw(dots)
    for x in range(40, width, 40):
        for y in range(40, height, 40):
            dots_draw.ellipse((x, y, x + 2, y + 2), fill=(255, 255, 255, 18))
    canvas = Image.alpha_composite(canvas, dots)

    # App icon.
    icon = Image.open(ROOT / "brand" / "store" / "icon-512-launcher.png").convert("RGBA").resize((200, 200), Image.LANCZOS)
    icon_mask = rounded_mask((200, 200), 48)
    canvas.alpha_composite(Image.composite(icon, Image.new("RGBA", (200, 200), (0, 0, 0, 0)), icon_mask), (88, 84))

    draw = ImageDraw.Draw(canvas)
    draw.text((92, 326), "Sticker World", font=font("inter_bold.ttf", 88), fill=(255, 255, 255, 255))
    draw.text((96, 434), "WhatsApp stickers with sound", font=font("inter_medium.ttf", 38), fill=(214, 210, 235, 255))

    chips = ["Offline", "Opus audio", "Open source"]
    x = 96
    chip_font = font("inter_semibold.ttf", 21)
    for label in chips:
        box = draw.textbbox((0, 0), label, font=chip_font)
        chip_w = (box[2] - box[0]) + 34
        draw.rounded_rectangle((x, 514, x + chip_w, 558), radius=22, fill=(24, 23, 36, 255), outline=(92, 86, 128, 255), width=1)
        draw.text((x + 17, 527), label, font=chip_font, fill=(242, 240, 252, 255))
        x += chip_w + 12

    # Phone screenshot on the right.
    shot = Image.open(ROOT / "brand" / "store" / "screenshots" / "en" / "01-home.png").convert("RGBA")
    shot_h = 560
    shot_w = round(shot.width * shot_h / shot.height)
    shot = shot.resize((shot_w, shot_h), Image.LANCZOS)
    shot_mask = rounded_mask((shot_w, shot_h), 34)
    sx, sy = 850, 40
    shadow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle((sx - 10, sy + 12, sx + shot_w + 10, sy + shot_h + 24), radius=40, fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(26))
    canvas = Image.alpha_composite(canvas, shadow)
    canvas.alpha_composite(Image.composite(shot, Image.new("RGBA", shot.size, (0, 0, 0, 0)), shot_mask), (sx, sy))
    frame = ImageDraw.Draw(canvas)
    frame.rounded_rectangle((sx, sy, sx + shot_w, sy + shot_h), radius=34, outline=(255, 255, 255, 60), width=2)

    # Bottom accent bar.
    bar_w = width - 176
    for i in range(bar_w):
        t = i / max(bar_w - 1, 1)
        r = round(108 + (0 - 108) * t)
        g = round(77 + (212 - 77) * t)
        b = round(246 + (200 - 246) * t)
        frame.point((88 + i, 600), fill=(r, g, b, 255))

    canvas.convert("RGB").save(OUT / "social-preview.png", optimize=True)


def main() -> None:
    build_icons()
    build_badges()
    build_social_preview()
    print(f"Wrote README assets to {OUT}")


if __name__ == "__main__":
    main()
