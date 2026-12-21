"""Builds pixel 'loaf' icons for cats whose art has no loaf yet, by recolouring the Ginger loaf template.
    python tools/make_pixel_loaves.py
Writes app/src/main/res/drawable-nodpi/kitty_<cat>_pixel_loaf.png (same 258x216 grid as the other loaves).
"""
from pathlib import Path
from PIL import Image, ImageDraw

RES = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"
OUTLINE = (18, 10, 5, 255)
# Ginger template colour roles
BODY, STRIPE, DARK, NOSE, EYE = (255, 167, 38), (251, 140, 0), (230, 81, 0), (255, 128, 171), (78, 52, 46)
LEFT_EYE, RIGHT_EYE = (52, 125, 74, 139), (110, 125, 132, 139)

CATS = {
    # Toni: cream cat with round glasses
    "toni": dict(colors={BODY: (250, 236, 214), STRIPE: (222, 190, 150), DARK: (150, 105, 70), EYE: (60, 40, 30)}, shades=False),
    # Cypher: charcoal cat with black sunglasses
    "cypher": dict(colors={BODY: (64, 64, 74), STRIPE: (44, 44, 52), DARK: (120, 120, 140), EYE: (60, 40, 30)}, shades=True),
}


def build(cat, colors, shades):
    im = Image.open(RES / "kitty_ginger_loaf.png").convert("RGBA")
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if a and (r, g, b) in colors:
                px[x, y] = colors[(r, g, b)] + (a,)
    d = ImageDraw.Draw(im)
    for x0, y0, x1, y1 in (LEFT_EYE, RIGHT_EYE):
        frame = (x0 - 5, y0 - 5, x1 + 5, y1 + 5)
        if shades:
            d.rectangle(frame, fill=OUTLINE)
            d.rectangle((x0, y0, x0 + 5, y0 + 4), fill=(235, 235, 245, 255))  # lens glint
        else:
            d.rectangle(frame, outline=OUTLINE, width=4)
    d.rectangle((LEFT_EYE[2] + 5, 128, RIGHT_EYE[0] - 5, 132), fill=OUTLINE)  # bridge
    out = RES / f"kitty_{cat}_pixel_loaf.png"
    im.save(out)
    return out


if __name__ == "__main__":
    for cat, spec in CATS.items():
        print("wrote", build(cat, **spec))
