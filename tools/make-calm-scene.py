"""A scene for the list Home (owner 2026-11-24): a sharp, calm picture with no cut-out (the clock stands in front).
    python tools/make-calm-scene.py PHOTO ID [TOP]      (needs numpy and Pillow)
PHOTO: a 3840 px source; TOP (0..1, default 0.5): which part of a taller photo the 16:9 crop keeps.
Writes web/scenes/scene-ID.jpg (1920), @2x (3840), -glass (dock/menus/clock glass), -frost, -frostd, and empty
-fg/-fgd cut-outs (NScene loads them; nothing in front of the clock).
The calm look: darker toward a mean of ~62/255 and the bright end rolled off (no glaring sky in a dark room),
a touch less colour; resized with Lanczos and a light unsharp mask so it is sharp on the 100-inch screen.
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageEnhance, ImageFilter

SCENES = Path(__file__).resolve().parent.parent / "web" / "scenes"


def calm(im, target=62.0):
    a = np.asarray(im).astype(np.float32) / 255.0
    lin = a ** 2.2
    L = (0.2126 * lin[..., 0] + 0.7152 * lin[..., 1] + 0.0722 * lin[..., 2]).mean() ** (1 / 2.2) * 255
    lin = lin * min(1.0, (target / max(L, 1)) ** 2.2)        # only ever darker
    over = np.maximum(lin - 0.30, 0)
    lin = np.minimum(lin, 0.30) + over / (1 + over / 0.12)   # soft roll-off of the bright end
    out = np.clip(lin, 0, 1) ** (1 / 2.2)
    return ImageEnhance.Color(Image.fromarray((out * 255 + 0.5).astype(np.uint8))).enhance(0.9)


def main():
    src, sid = sys.argv[1], sys.argv[2]
    top = float(sys.argv[3]) if len(sys.argv) > 3 else 0.5
    im = Image.open(src).convert("RGB")
    w, h = im.size
    nh = round(w * 9 / 16)
    if nh > h:
        nw = round(h * 16 / 9); x0 = (w - nw) // 2; im = im.crop((x0, 0, x0 + nw, h))
    else:
        y0 = round((h - nh) * top); im = im.crop((0, y0, w, y0 + nh))
    big = im.resize((3840, 2160), Image.LANCZOS)
    big = calm(big)
    big.filter(ImageFilter.UnsharpMask(radius=1.6, percent=40, threshold=2)).save(SCENES / f"scene-{sid}@2x.jpg", quality=92, optimize=True)
    hd = big.resize((1920, 1080), Image.LANCZOS).filter(ImageFilter.UnsharpMask(radius=1.0, percent=55, threshold=2))
    hd.save(SCENES / f"scene-{sid}.jpg", quality=93, optimize=True)
    glass = ImageEnhance.Color(ImageEnhance.Brightness(hd.filter(ImageFilter.GaussianBlur(16))).enhance(1.3)).enhance(1.25)
    glass.save(SCENES / f"scene-{sid}-glass.jpg", quality=86, optimize=True)
    fr = hd.resize((960, 540), Image.LANCZOS).filter(ImageFilter.GaussianBlur(8))
    fr.save(SCENES / f"scene-{sid}-frost.jpg", quality=82, optimize=True)
    fr.save(SCENES / f"scene-{sid}-frostd.jpg", quality=82, optimize=True)
    for suffix, size in (("", (1920, 1080)), ("@2x", (3840, 2160))):
        empty = Image.new("RGBA", size, (0, 0, 0, 0))
        for kind in ("fg", "fgd"):
            empty.save(SCENES / f"scene-{sid}-{kind}{suffix}.webp", lossless=True)
    g = np.asarray(hd.convert("L")).astype(np.float32)
    print(sid, "mean %.1f p99 %.1f" % (g.mean(), np.percentile(g, 99)))


main()
