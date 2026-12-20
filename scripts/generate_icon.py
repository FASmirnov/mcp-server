#!/usr/bin/env python3
"""Generates the FAS-Mcp application icon (PNG/ICO/ICNS) for jpackage."""

from pathlib import Path
import shutil
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont, ImageOps

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src" / "main" / "resources" / "installer"
SIZE = 1024


def font(size: int) -> ImageFont.FreeTypeFont:
    candidates = [
        "/System/Library/Fonts/Helvetica.ttc",
        "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
        "/System/Library/Fonts/Supplemental/Arial.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    ]
    for path in candidates:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def rounded_mask(size: int, radius: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return mask


def base_icon() -> Image.Image:
    top = (37, 99, 235)
    bottom = (29, 78, 216)
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)

    # Vertical gradient inside a rounded square.
    gradient = Image.new("RGB", (1, SIZE))
    for y in range(SIZE):
        ratio = y / (SIZE - 1)
        color = tuple(int(top[i] + (bottom[i] - top[i]) * ratio) for i in range(3))
        gradient.putpixel((0, y), color)
    gradient = gradient.resize((SIZE, SIZE))

    mask = rounded_mask(SIZE, int(SIZE * 0.22))
    img.paste(gradient.convert("RGBA"), (0, 0), mask)

    # Subtle inner highlight.
    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle((24, 24, SIZE - 25, SIZE - 25), radius=int(SIZE * 0.20),
                           outline=(255, 255, 255, 60), width=10)

    # "FAS" wordmark.
    draw = ImageDraw.Draw(img)
    text = "FAS"
    f = font(int(SIZE * 0.34))
    bbox = draw.textbbox((0, 0), text, font=f)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    x = (SIZE - tw) / 2 - bbox[0]
    y = (SIZE - th) / 2 - bbox[1] - int(SIZE * 0.02)
    draw.text((x, y), text, font=f, fill=(255, 255, 255, 255))
    return img


def write_ico(img: Image.Image) -> None:
    img.save(OUT / "icon.ico", format="ICO", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])


def write_icns(img: Image.Image) -> None:
    iconutil = shutil.which("iconutil")
    if iconutil is None:
        print("iconutil not found; skipping .icns (macOS only)")
        return
    iconset = OUT / "icon.iconset"
    if iconset.exists():
        shutil.rmtree(iconset)
    iconset.mkdir(parents=True)
    sizes = [
        (16, "icon_16x16.png"),
        (32, "icon_16x16@2x.png"),
        (32, "icon_32x32.png"),
        (64, "icon_32x32@2x.png"),
        (128, "icon_128x128.png"),
        (256, "icon_128x128@2x.png"),
        (256, "icon_256x256.png"),
        (512, "icon_256x256@2x.png"),
        (512, "icon_512x512.png"),
        (1024, "icon_512x512@2x.png"),
    ]
    for px, name in sizes:
        img.resize((px, px), Image.Resampling.LANCZOS).save(iconset / name)
    subprocess.run([iconutil, "-c", "icns", str(iconset), "-o", str(OUT / "icon.icns")], check=True)
    shutil.rmtree(iconset)


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    img = base_icon()
    img.save(OUT / "icon.png")
    write_ico(img)
    write_icns(img)
    print(f"Icons written to {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
