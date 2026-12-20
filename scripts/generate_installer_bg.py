#!/usr/bin/env python3
"""Generates the macOS pkg installer background images for jpackage.

jpackage picks up <package-name>-background.png and
<package-name>-background-darkAqua.png from --resource-dir. The images are
placed in the right-hand pane of the Installer window; build.sh post-processes
the pkg so they scale proportionally to fit.

Requires Pillow: pip install pillow
"""

from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src" / "main" / "resources" / "jpackage"

# Logical size of the installer right-hand pane (points). @2x variant is 2x.
WIDTH, HEIGHT = 640, 480

HELV = "/System/Library/Fonts/Helvetica.ttc"
HELV_B = "/System/Library/Fonts/HelveticaNeue.ttc"


def font(path: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(path, size)


def bold_font(size: int) -> ImageFont.FreeTypeFont:
    return font(HELV_B if Path(HELV_B).exists() else HELV, size)


def make(width: int, height: int, dark: bool) -> Image.Image:
    top = (30, 90, 200) if dark else (55, 120, 255)
    bottom = (12, 40, 130) if dark else (20, 60, 180)

    img = Image.new("RGB", (width, height))
    px = img.load()
    for y in range(height):
        r = y / max(height - 1, 1)
        c = tuple(int(top[i] + (bottom[i] - top[i]) * r) for i in range(3))
        for x in range(width):
            px[x, y] = c

    draw = ImageDraw.Draw(img, "RGBA")

    # Lighten the left side: Installer.app draws the step list in black,
    # which is unreadable on the dark blue gradient.
    veil = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    vpx = veil.load()
    for x in range(width):
        # Full strength at the left edge, fading out by ~55% of the width.
        a = max(0, int(150 * (1 - x / (width * 0.55))))
        for y in range(height):
            vpx[x, y] = (255, 255, 255, a)
    img = Image.alpha_composite(img.convert("RGBA"), veil).convert("RGB")
    draw = ImageDraw.Draw(img, "RGBA")

    # Decorative rings, bottom-right; inner circle center = (cx, cy).
    cx, cy = int(width * 0.78), int(height * 0.72)
    rad = int(width * 0.42)
    draw.ellipse((cx - rad, cy - rad, cx + rad, cy + rad),
                 outline=(255, 255, 255, 40), width=max(2, width // 60))
    rad2 = int(rad * 0.62)
    draw.ellipse((cx - rad2, cy - rad2, cx + rad2, cy + rad2),
                 outline=(255, 255, 255, 60), width=max(2, width // 60))

    # "Mcp" dead-center inside the inner circle.
    f_mcp = bold_font(int(height * 0.11))
    tb = draw.textbbox((0, 0), "Mcp", font=f_mcp)
    tw, th = tb[2] - tb[0], tb[3] - tb[1]
    draw.text((cx - tw // 2 - tb[0], cy - th // 2 - tb[1]),
              "Mcp", font=f_mcp, fill=(255, 255, 255))

    # "FAS" + "MCP server" stacked in the bottom-left corner, pure white.
    f_big = bold_font(int(height * 0.15))
    x0 = int(width * 0.02)
    y_fas = int(height * 0.66)
    draw.text((x0, y_fas), "FAS", font=f_big, fill=(255, 255, 255))

    f_small = font(HELV, int(height * 0.055))
    draw.text((x0, y_fas + int(height * 0.155)),
              "MCP server", font=f_small, fill=(255, 255, 255))

    return img


def main() -> int:
    try:
        OUT.mkdir(parents=True, exist_ok=True)
        for scale, tag in ((1, ""), (2, "@2x")):
            w, h = WIDTH * scale, HEIGHT * scale
            make(w, h, dark=False).save(OUT / f"FAS-Mcp-background{tag}.png")
            make(w, h, dark=True).save(OUT / f"FAS-Mcp-background-darkAqua{tag}.png")
            print(f"wrote {tag or '1x'} ({w}x{h})")
        return 0
    except ImportError:
        print("Pillow is required: pip install pillow", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
