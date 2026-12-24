#!/usr/bin/env python3
"""Paints the slice of pizza that Mona never shares: textures/prop/pizza.png. The game has no pizza of its own."""
import os
from PIL import Image

ROWS = """
................
..cCCDDDDDDd....
.cCLLCCDDCDDDd..
.CLsyyysyyysDDd.
.dyYYrRryyYYysD.
..yYyRQqyyrRryd.
..syyyqryyRQqy..
...yYyyyYyyqrs..
...syygyyYyyy...
....yyyyrRyys...
....sYyyRQqy....
.....yygyqy.....
.....syYyys.....
......yyyy......
......syys......
.......yy.......
""".split()
INK = dict(c=(214, 156, 84), C=(232, 180, 104), D=(200, 136, 66), d=(158, 98, 46), L=(248, 206, 136), y=(248, 196, 62), Y=(255, 222, 110), s=(222, 156, 40),
           r=(196, 52, 34), R=(222, 74, 48), q=(150, 34, 26), Q=(206, 60, 40), g=(92, 134, 54))

if __name__ == '__main__':
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(ROWS):
        for x, c in enumerate(row):
            if c != '.': im.putpixel((x, y), INK[c] + (255,))
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/skm4intro/textures/prop')
    os.makedirs(out, exist_ok=True)
    im.save(os.path.join(out, 'pizza.png'))
