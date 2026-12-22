#!/usr/bin/env python3
"""Dessine la planche « fête foraine » de l'interface (textures/gui/fairground.png).

Direction artistique commune aux mods de Yann : tout est dessiné ici, aucune texture de Minecraft,
de Cobblemon ou de Pokémon n'est copiée. Propre à ce mod : les couleurs de la Team Rocket,
store noir et rouge, casquette sur la mascotte et bois noirci.
Les positions sont reprises dans FairGui : changer l'une oblige à changer l'autre.

Planche 256x256 :
- (0, 0) 64x64 planches claires, (64, 0) 64x64 planches sombres ;
- (128, 0) et (148, 0) 18x26 : bandes du store (noir, rouge) ;
- (168, 0) 20x28 mascotte avec son chapeau ; (192, 0) 17x17 Poké Ball ;
- (0, 64) 13x13 étincelle de shiny ; (16, 64) 9x9 étoile ; (28, 64) 3x15 chaîne ; (32, 64) 7x10 éclair ;
- (40, 64) et (50, 64) 9x9 petite Poké Ball, pleine et vide ; (60, 64) 9x8 cœur.
"""
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/cobblemonmanhunt/textures/gui/fairground.png"

INK = (24, 15, 10)
LIGHT_WOOD = ((32, 30, 40), (44, 41, 54), (51, 48, 62), (61, 57, 73))
DARK_WOOD = ((44, 28, 17), (62, 40, 24), (68, 44, 27), (76, 50, 31))
CLOTH = (0x2B, 0x28, 0x30)
CLOTH2 = (0xC8, 0x30, 0x3A)
RED = (0xD8, 0x38, 0x2C)
BONE = (0xF2, 0xEE, 0xE4)
WHITE = (255, 255, 255)
CHEEK = (0xF0, 0x8A, 0x8A)

SPARKLE = """
......0......
.....010.....
.....010.....
....01110....
..001121100..
.01112221110.
..001121100..
....01110....
.....010..0..
.....010.010.
......0.01210
.........010.
..........0.."""
STAR = """
....0....
...010...
...010...
000112000
.0111120.
..01120..
..01020..
.010.010.
.00...00."""
BOLT = """
...0000
..0110.
..0110.
.01100.
.011110
.000120
..0120.
..020..
.020...
.00...."""
SMALL_BALL = """
..00000..
.0111110.
011111110
011000110
000232000
022000220
022222220
.0222220.
..00000.."""
HEART = """
.000.000.
011101110
012111110
011111110
.0111110.
..01110..
...010...
....0...."""
MASCOT_HAT = """
.....000000.....
...0011111100...
..011111111110..
.01111122111110.
.01111121211110.
.01111122111110.
0000000000000000
0333333333333330
.00000000000000."""
GOLDS = {"0": INK, "1": (0xFF, 0xD8, 0x4A), "2": (0xE8, 0x9A, 0x2C)}
CAP = {"0": INK, "1": CLOTH, "2": (0xE0, 0x3A, 0x34), "3": (0x47, 0x42, 0x4F)}
REDS = {"0": INK, "1": RED, "2": BONE, "3": WHITE}
EMPTY = {"0": INK, "1": (0x5A, 0x22, 0x1E), "2": (0x6E, 0x64, 0x58), "3": (0x6E, 0x64, 0x58)}
HEARTS = {"0": INK, "1": (0xE8, 0x3A, 0x3A), "2": (0xFF, 0xB0, 0xA0)}
SPARKS = {"0": INK, "1": (0xFF, 0xD8, 0x4A), "2": (0xFF, 0xFB, 0xE0)}


def shade(color, factor):
    return tuple(max(0, min(255, int(v * factor))) for v in color)


def rect(img, x, y, w, h, color):
    if w > 0 and h > 0:
        img.paste(color + (255,), (x, y, x + w, y + h))


def sprite(art, colors=GOLDS):
    rows = art.strip("\n").split("\n")
    img = Image.new("RGBA", (max(map(len, rows)), len(rows)))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in colors:
                img.putpixel((x, y), colors[c] + (255,))
    return img


def wood(tones, seed):
    """64x64 de bois calme (demande de Yann : pas trop détaillé) : lames de 16 pixels, une coupe par lame, peu de veines."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (64, 64), tones[2] + (255,))
    for y, cut in zip(range(0, 64, 16), (40, 12, 54, 26)):
        rect(img, 0, y, 64, 1, tones[3])
        rect(img, 0, y + 15, 64, 1, tones[0])
        rect(img, cut, y, 1, 15, tones[0])
        for _ in range(2):
            rect(img, rng.randint(0, 50), y + rng.choice((5, 8, 11)), rng.randint(6, 12), 1, tones[1])
    return img


def awning(color):
    """Une bande de store : toile, ourlet sombre et feston arrondi."""
    img = Image.new("RGBA", (18, 26))
    rect(img, 0, 0, 18, 19, color)
    rect(img, 0, 0, 18, 1, INK)
    rect(img, 0, 1, 18, 2, shade(color, 1.15))
    rect(img, 0, 16, 18, 3, shade(color, .8))
    rect(img, 17, 1, 1, 18, shade(color, .86))
    for k, inset in enumerate((0, 0, 0, 1, 2, 4)):
        rect(img, inset, 19 + k, 18 - 2 * inset, 1, shade(color, .95 if k < 4 else .75))
        rect(img, inset, 19 + k, 1, 1, INK)
        rect(img, 17 - inset, 19 + k, 1, 1, INK)
    rect(img, 4, 25, 10, 1, INK)
    return img


def ball():
    r = 8
    n = 2 * r + 1
    img = Image.new("RGBA", (n, n))
    for y in range(n):
        for x in range(n):
            dx, dy = x - r, y - r
            d = dx * dx + dy * dy
            if d > (r + .4) ** 2:
                continue
            if d > (r - .7) ** 2 or dy in (-1, 0):
                color = INK
            elif dy < 0:
                color = shade(RED, 1.3) if dx < -2 and dy < -4 else shade(RED, .75) if dx > r - 4 or dy > -2 else RED
            else:
                color = (0xB9, 0xB4, 0xAE) if dy > r - 3 or dx > r - 4 else BONE
            rect(img, x, y, 1, 1, color)
    rect(img, r - 2, r - 3, 5, 4, INK)
    rect(img, r - 1, r - 2, 3, 2, BONE)
    return img


def mascot():
    img = ball()
    for eye in (4, 11):
        rect(img, eye, 10, 2, 3, INK)
        rect(img, eye, 10, 1, 1, WHITE)
    rect(img, 8, 12, 1, 1, INK)
    for cheek in (2, 13):
        rect(img, cheek, 12, 2, 1, CHEEK)
    return img


def chain():
    img = Image.new("RGBA", (3, 15))
    dark, mid, light = (62, 64, 71), (122, 126, 134), (168, 172, 180)
    for y in range(15):
        if y % 5 in (0, 3):
            rect(img, 0, y, 3, 1, dark)
        elif y % 5 in (1, 2):
            rect(img, 0, y, 1, 1, mid)
            rect(img, 2, y, 1, 1, dark)
        else:
            rect(img, 1, y, 1, 1, light)
    return img


def main():
    sheet = Image.new("RGBA", (256, 256))
    sheet.paste(wood(LIGHT_WOOD, 11), (0, 0))
    sheet.paste(wood(DARK_WOOD, 8), (64, 0))
    sheet.paste(awning(CLOTH), (128, 0))
    sheet.paste(awning(CLOTH2), (148, 0))
    sheet.paste(mascot(), (169, 11))
    sheet.alpha_composite(sprite(MASCOT_HAT, CAP), (170, 6))
    sheet.paste(ball(), (192, 0))
    sheet.paste(sprite(SPARKLE, SPARKS), (0, 64))
    sheet.paste(sprite(STAR), (16, 64))
    sheet.paste(chain(), (28, 64))
    sheet.paste(sprite(BOLT), (32, 64))
    sheet.paste(sprite(SMALL_BALL, REDS), (40, 64))
    sheet.paste(sprite(SMALL_BALL, EMPTY), (50, 64))
    sheet.paste(sprite(HEART, HEARTS), (60, 64))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT)


if __name__ == "__main__":
    main()
