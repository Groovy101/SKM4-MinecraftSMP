#!/usr/bin/env python3
"""Paints the cloth of the film, textures/prop/cloth.png: on the left the banner, on the right the cape of the two principals."""
import os
from PIL import Image

LETTERS = {'S': ['###', '#..', '###', '..#', '###'], 'K': ['#.#', '#.#', '##.', '#.#', '#.#'], 'M': ['#...#', '##.##', '#.#.#', '#...#', '#...#'], '4': ['#.#', '#.#', '###', '..#', '..#']}
MAROON, CREAM, GOLD = (118, 28, 34), (250, 238, 208), (232, 178, 70)


def tone(rgb, x, y):
    n = ((x * 374761393 + y * 668265263) ^ x * 7919) % 101 / 100
    k = 0.93 + 0.12 * n
    return tuple(min(255, round(c * k)) for c in rgb) + (255,)


if __name__ == '__main__':
    im = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    # 25 by 32, with two points at its lower end.
    for y in range(32):
        for x in range(25):
            if y > 31 - (12 - abs(x - 12)) * 0.5: continue
            low = 31 - (12 - abs(x - 12)) * 0.5
            rgb = CREAM if x in (1, 23) or y == 1 or low - 2.2 < y <= low - 1 else MAROON
            im.putpixel((x, y), tone(rgb, x, y))
    x = 4
    for c in 'SKM4':
        for j, row in enumerate(LETTERS[c]):
            for i, p in enumerate(row):
                if p == '#': im.putpixel((x + i, 6 + j), tone(CREAM, x + i, j))
        x += len(LETTERS[c][0]) + 1
    # A mountain with the sun over it.
    for y, row in enumerate(['....#....', '...###...', '....#....', '.........', '...o.....', '..ooo..o.', '.ooooooo.', 'ooooooooo']):
        for i, p in enumerate(row):
            if p != '.': im.putpixel((8 + i, 14 + y), tone(GOLD if p == '#' else CREAM, i, y))
    for y in range(22):
        for i in range(14):
            im.putpixel((32 + i, y), tone(CREAM if y == 20 else GOLD if y == 0 else MAROON, i, y + 40))
    im.save(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/skm4intro/textures/prop/cloth.png'))
