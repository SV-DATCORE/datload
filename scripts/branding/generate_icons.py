"""Generate every Datload brand image from one drawing.

The icon is drawn on a 64x64 grid (same geometry as assets/logo/app_logo_with_background.svg):
- a purple rounded tile,
- a lavender "D" outline,
- a white download arrow inside the D.

Run from the repository root:
    python -I scripts/branding/generate_icons.py
"""

from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]

PURPLE = (60, 52, 137, 255)  # #3C3489
PURPLE_DARK = (38, 33, 92, 255)  # #26215C
PURPLE_MID = (83, 74, 183, 255)  # #534AB7
LAVENDER = (175, 169, 236, 255)  # #AFA9EC
LAVENDER_LIGHT = (206, 203, 246, 255)  # #CECBF6
LAVENDER_PALE = (238, 237, 254, 255)  # #EEEDFE
WHITE = (255, 255, 255, 255)

SUPERSAMPLE = 4

# Geometry on the 64-unit grid.
TILE_RADIUS = 14
D_STROKE = 5.0
D_POINTS = {"top_left": (17, 13), "top_right": (29, 13), "bottom_left": (17, 51), "bottom_right": (29, 51)}
D_ARC_CENTER = (29, 32)
D_ARC_RADIUS = 19
ARROW_STROKE = 4.5
ARROW_SHAFT = ((30, 21), (30, 40))
ARROW_HEAD = ((23, 33), (30, 40), (37, 33))

FONT_CANDIDATES = {
    "semibold": ["C:/Windows/Fonts/seguisb.ttf", "/System/Library/Fonts/SFNS.ttf", "DejaVuSans-Bold.ttf"],
    "regular": ["C:/Windows/Fonts/segoeui.ttf", "/System/Library/Fonts/SFNS.ttf", "DejaVuSans.ttf"],
}


class Canvas:
    """Maps the 64-unit grid onto a square drawing area."""

    def __init__(self, draw: ImageDraw.ImageDraw, origin_x: float, origin_y: float, side: float):
        self.draw = draw
        self.ox = origin_x
        self.oy = origin_y
        self.k = side / 64.0

    def point(self, x: float, y: float) -> tuple[float, float]:
        return self.ox + x * self.k, self.oy + y * self.k

    def dot(self, center: tuple[float, float], stroke: float, color) -> None:
        x, y = self.point(*center)
        r = stroke * self.k / 2
        self.draw.ellipse([x - r, y - r, x + r, y + r], fill=color)

    def stroke_line(self, points, stroke: float, color) -> None:
        width = max(1, round(stroke * self.k))
        for start, end in zip(points, points[1:]):
            self.draw.line([self.point(*start), self.point(*end)], fill=color, width=width)
        for p in points:
            self.dot(p, stroke, color)

    def tile(self, color) -> None:
        x0, y0 = self.point(0, 0)
        x1, y1 = self.point(64, 64)
        self.draw.rounded_rectangle([x0, y0, x1 - 1, y1 - 1], radius=TILE_RADIUS * self.k, fill=color)

    def letter_d(self, color) -> None:
        p = D_POINTS
        self.stroke_line([p["top_right"], p["top_left"], p["bottom_left"], p["bottom_right"]], D_STROKE, color)
        cx, cy = self.point(*D_ARC_CENTER)
        outer = D_ARC_RADIUS * self.k + D_STROKE * self.k / 2
        width = max(1, round(D_STROKE * self.k))
        self.draw.arc([cx - outer, cy - outer, cx + outer, cy + outer], start=-90, end=90, fill=color, width=width)

    def arrow(self, color) -> None:
        self.stroke_line(list(ARROW_SHAFT), ARROW_STROKE, color)
        self.stroke_line(list(ARROW_HEAD), ARROW_STROKE, color)


def render_icon(size: int, margin: float = 0.0, tile: bool = True, glyph_color=None) -> Image.Image:
    """Render the icon at `size` px. `margin` is a fraction of the size left empty on each side."""
    big = size * SUPERSAMPLE
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    inset = big * margin
    canvas = Canvas(ImageDraw.Draw(img), inset, inset, big - 2 * inset)
    if tile:
        canvas.tile(PURPLE)
    canvas.letter_d(glyph_color or LAVENDER)
    canvas.arrow(glyph_color or WHITE)
    return img.resize((size, size), Image.LANCZOS)


def circle_mask(img: Image.Image) -> Image.Image:
    big = img.width * SUPERSAMPLE
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, big - 1, big - 1], fill=255)
    mask = mask.resize(img.size, Image.LANCZOS)
    out = img.copy()
    out.putalpha(Image.composite(img.getchannel("A"), Image.new("L", img.size, 0), mask))
    return out


def load_font(kind: str, size: int) -> ImageFont.FreeTypeFont | ImageFont.ImageFont:
    for candidate in FONT_CANDIDATES[kind]:
        try:
            return ImageFont.truetype(candidate, size)
        except OSError:
            continue
    print(f"warning: no {kind} font found, using Pillow default", file=sys.stderr)
    return ImageFont.load_default(size)


def save(img: Image.Image, relative: str, **params) -> None:
    path = ROOT / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, **params)
    print(f"wrote {relative}")


def desktop_icons() -> None:
    save(render_icon(512, margin=0.02), "desktop/app/icons/icon.png")

    ico_sizes = [16, 20, 24, 32, 40, 48, 64, 256]
    ico_images = [render_icon(s, margin=0.0 if s <= 32 else 0.02) for s in ico_sizes]
    save(ico_images[-1], "desktop/app/icons/icon.ico", sizes=[(s, s) for s in ico_sizes], append_images=ico_images[:-1])

    # macOS draws app icons inside a ~80% content box.
    save(render_icon(1024, margin=0.1), "desktop/app/icons/icon.icns")


def android_icons() -> None:
    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for name, size in densities.items():
        square = render_icon(size, margin=0.08)
        save(square, f"android/app/src/main/res/mipmap-{name}/ic_launcher.webp", lossless=True)
        round_icon = circle_mask(render_icon(size, margin=0.04))
        save(round_icon, f"android/app/src/main/res/mipmap-{name}/ic_launcher_round.webp", lossless=True)


def installer_header() -> None:
    w, h = 150, 57
    img = Image.new("RGB", (w, h), LAVENDER_PALE[:3])
    icon = render_icon(41)
    img.paste(icon, (8, 8), icon)
    ImageDraw.Draw(img).text((57, 28), "Datload", font=load_font("semibold", 21), fill=PURPLE[:3], anchor="lm")
    save(img, "desktop/app/resources/installer/datload-header-image.bmp")


def installer_sidebar() -> None:
    w, h = 164, 314
    img = Image.new("RGB", (w, h), PURPLE[:3])
    draw = ImageDraw.Draw(img)
    icon = render_icon(76, tile=False)
    img.paste(icon, ((w - 76) // 2, 70), icon)
    draw.text((w // 2, 170), "Datload", font=load_font("semibold", 24), fill=WHITE[:3], anchor="mm")
    draw.text((w // 2, 196), "Gestionnaire de", font=load_font("regular", 12), fill=LAVENDER_LIGHT[:3], anchor="mm")
    draw.text((w // 2, 211), "téléchargement", font=load_font("regular", 12), fill=LAVENDER_LIGHT[:3], anchor="mm")
    draw.text((w // 2, h - 22), "SV DATCORE", font=load_font("semibold", 11), fill=LAVENDER[:3], anchor="mm")
    save(img, "desktop/app/resources/installer/datload-sidebar-image.bmp")


def dmg_background() -> None:
    w, h = 1800, 1200
    img = Image.new("RGBA", (w, h), LAVENDER_PALE)
    draw = ImageDraw.Draw(img)
    draw.rectangle([0, 0, w, 150], fill=PURPLE)
    draw.rectangle([0, 150, w, 190], fill=LAVENDER)
    draw.rectangle([0, h - 190, w, h - 150], fill=LAVENDER)
    draw.rectangle([0, h - 150, w, h], fill=PURPLE)
    # Arrow between the app (left) and the Applications folder (right).
    draw.arc([740, 470, 1060, 710], start=20, end=160, fill=PURPLE_MID, width=14)
    draw.polygon([(1067, 590), (1068, 650), (1024, 630)], fill=PURPLE_MID)
    draw.text((w // 2, h - 75), "svdatcore.com", font=load_font("semibold", 40), fill=WHITE, anchor="mm")
    save(img, "desktop/app/resources/installer/dmg_background.png")


def main() -> None:
    desktop_icons()
    android_icons()
    installer_header()
    installer_sidebar()
    dmg_background()


if __name__ == "__main__":
    main()
