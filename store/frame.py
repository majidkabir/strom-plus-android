"""Frames the raw Play listing pictures (store-<lang>-<n>-<name>.png on the `screenshots` branch) with a caption.

  python3 store/frame.py <folder with the raw pictures>   → store/<locale>/phone/<n>-<name>.png, 1440x2560 (9:16)
Same captions and look as the iOS App Store screenshots (captions.json).
"""
import json, os, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 1440, 2560
FONT = "/usr/share/fonts/opentype/inter/InterDisplay-Bold.otf"
SUB = "/usr/share/fonts/opentype/inter/InterDisplay-Medium.otf"
GREEN = (30, 158, 87)


def frame(src, out, title, sub, top=(232, 247, 238), bottom=(250, 252, 250)):
    bg = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(bg)
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=tuple(int(top[i] * (1 - t) + bottom[i] * t) for i in range(3)))
    f = ImageFont.truetype(FONT, 96)
    fs = ImageFont.truetype(SUB, 52)

    def lines(text, font, width):
        out, cur = [], ""
        for w in text.split():
            test = (cur + " " + w).strip()
            if d.textlength(test, font=font) <= width:
                cur = test
            else:
                out.append(cur)
                cur = w
        out.append(cur)
        return out

    y = 130
    for ln in lines(title, f, W - 180):
        d.text(((W - d.textlength(ln, font=f)) / 2, y), ln, font=f, fill=(20, 24, 22))
        y += 114
    y += 6
    for ln in lines(sub, fs, W - 220):
        d.text(((W - d.textlength(ln, font=fs)) / 2, y), ln, font=fs, fill=GREEN)
        y += 66
    shot = Image.open(src).convert("RGB")
    top_y = y + 60
    scale = min((H - top_y + 260) / shot.height, (W - 240) / shot.width)
    sw, sh = int(shot.width * scale), int(shot.height * scale)
    shot = shot.resize((sw, sh), Image.LANCZOS)
    r = int(90 * scale)
    mask = Image.new("L", (sw, sh), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, sw - 1, sh - 1], r, fill=255)
    x = (W - sw) // 2
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([x - 6, top_y + 14, x + sw + 6, top_y + sh + 24], r, fill=(0, 0, 0, 70))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    bg = Image.alpha_composite(bg.convert("RGBA"), shadow).convert("RGB")
    border = Image.new("RGB", (sw + 20, sh + 20), (24, 26, 28))
    bmask = Image.new("L", (sw + 20, sh + 20), 0)
    ImageDraw.Draw(bmask).rounded_rectangle([0, 0, sw + 19, sh + 19], r + 10, fill=255)
    bg.paste(border, (x - 10, top_y - 10), bmask)
    bg.paste(shot, (x, top_y), mask)
    # The phone runs off the bottom edge, like a phone held up to the viewer.
    bg.crop((0, 0, W, H)).save(out, optimize=True)


def frame_all(raw):
    here = os.path.dirname(os.path.abspath(__file__))
    cfg = json.load(open(os.path.join(here, "captions.json"), encoding="utf-8"))
    for loc in ("en-GB", "da-DK"):
        c = cfg[loc]
        folder = os.path.join(here, loc, "phone")
        os.makedirs(folder, exist_ok=True)
        for k, name in enumerate(cfg["order"], 1):
            src = os.path.join(raw, f"store-{c['raw']}-{name}.png")
            title, sub = c[name]
            frame(src, os.path.join(folder, f"{k}-{name.split('-', 1)[1]}.png"), title, sub)
            print("framed", loc, name)


if __name__ == "__main__":
    frame_all(sys.argv[1])
