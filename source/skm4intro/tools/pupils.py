#!/usr/bin/env python3
"""Paints the pupils of the film: pupil_a.png to pupil_g.png, in Malaysian school uniforms.
   python3 tools/pupils.py            writes them into the mod
   python3 tools/pupils.py sheet.png  also writes a page that shows all of them from the front and the back"""
import colorsys, os, sys
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/skm4intro/textures/actor')


def noise(a, b, c=0):
    h = (a * 374761393 + b * 668265263 + c * 1442695040) & 0xFFFFFFFF
    h = ((h ^ h >> 13) * 1274126177) & 0xFFFFFFFF
    return ((h ^ h >> 16) & 0xFFFF) / 65536


def tone(rgb, k):
    """Lighter (k > 0) or darker, and as painters do it: shadows a little colder and richer, light a little warmer."""
    r, g, b = [c / 255 for c in rgb]
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    v = max(0, min(1, v * (1 + k)))
    s = max(0, min(1, s * (1 - k * 0.55) + (0.03 if k < -0.12 and s < 0.1 else 0)))
    if s < 0.12 and k < 0: h = 0.62
    else: h = (h + (-0.012 if k < 0 and h < 0.17 else 0.008 if k < 0 else 0)) % 1
    return tuple(round(c * 255) for c in colorsys.hsv_to_rgb(h, s, v))


class Skin:
    """Every part is painted as six faces. (0, 0) is the top left corner of a face as one sees it from outside."""
    PARTS = {'head': (0, 0, 8, 8, 8), 'hat': (32, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'jacket': (16, 32, 8, 12, 4),
             'rarm': (40, 16, 0, 12, 4), 'rsleeve': (40, 32, 0, 12, 4), 'larm': (32, 48, 0, 12, 4), 'lsleeve': (48, 48, 0, 12, 4),
             'rleg': (0, 16, 4, 12, 4), 'rpants': (0, 32, 4, 12, 4), 'lleg': (16, 48, 4, 12, 4), 'lpants': (0, 48, 4, 12, 4)}

    def __init__(self, slim):
        self.im = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
        self.slim = slim

    def face(self, part, side):
        u, v, w, h, d = self.PARTS[part]
        w = w or (3 if self.slim else 4)
        return {'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h),
                'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d)}[side]

    def dot(self, part, side, x, y, rgb):
        u, v, w, h = self.face(part, side)
        if 0 <= x < w and 0 <= y < h: self.im.putpixel((u + x, v + y), rgb + (255,) if rgb else (0, 0, 0, 0))

    def fill(self, part, rgb, y0=0, y1=99, sides=('right', 'front', 'left', 'back'), fold=0.05, seed=0, light=0.0, cut=None):
        """Cloth or skin: lit from above and in front, rounded at the edges, with a few folds."""
        for side in sides:
            _, _, w, h = self.face(part, side)
            for y in range(max(0, y0), min(h, y1)):
                for x in range(w):
                    if cut and not cut(side, x, y): continue
                    k = light + {'front': 0.0, 'back': -0.06, 'left': -0.09, 'right': -0.09, 'top': 0.05, 'bottom': -0.2}[side]
                    if side not in ('top', 'bottom'):
                        k -= 0.10 * ((y - y0) / max(1, min(h, y1) - y0 - 1))
                        if x in (0, w - 1): k -= 0.05
                        elif x == 1: k += 0.03
                    n = noise(x // 2 + seed * 7, y // 3 + seed, 'rfblt'.find(side[0])) * 0.6 + noise(x + seed * 13, y, 3) * 0.4
                    k += (round(n * 3) / 3 - 0.5) * 2 * fold
                    self.dot(part, side, x, y, tone(rgb, k))

    def ends(self, part, top=None, bottom=None):
        if top: self.fill(part, top, sides=('top',), fold=0.02)
        if bottom: self.fill(part, bottom, sides=('bottom',), fold=0.02)


def head(s, skin, hair, eye, lips, girl, brow=True, blush=0.10):
    s.fill('head', skin, fold=0.02)
    s.ends('head', skin, skin)
    f = lambda x, y, c: s.dot('head', 'front', x, y, c)
    for x in range(8): f(x, 7, tone(skin, -0.13))
    for x in (0, 7): f(x, 6, tone(skin, -0.1))
    white = (246, 246, 250)
    for a, b in ((1, 2), (6, 5)):
        if girl:
            # Bigger eyes with a line of lashes above.
            f(a, 3, tone(hair, 0.05)); f(b, 3, tone(skin, -0.34))
            f(a, 4, white); f(b, 4, eye); f(a, 5, tone(white, -0.09)); f(b, 5, tone(eye, 0.7))
        else:
            f(a, 4, white); f(b, 4, eye)
            f(a, 5, tone(skin, -0.08)); f(b, 5, tone(skin, -0.05))
            if brow: f(a, 2, tone(hair, 0.35)); f(b, 2, tone(hair, 0.2)); f(a, 3, tone(skin, -0.05)); f(b, 3, tone(skin, -0.12))
    warm = lambda c: (min(255, int(c[0] * 1.03)), int(c[1] * (1 - blush)), int(c[2] * (1 - blush)))
    f(1, 6, warm(skin)); f(6, 6, warm(skin)); f(0, 5, warm(tone(skin, -0.05))); f(7, 5, warm(tone(skin, -0.05)))
    f(3, 5, tone(skin, -0.09)); f(4, 5, tone(skin, -0.03))
    # A small smile, brighter on one side.
    f(3, 6, lips); f(4, 6, tone(lips, 0.06))
    f(2, 6, tone(skin, -0.10)); f(5, 6, tone(skin, -0.08)); f(3, 7, tone(skin, -0.05)); f(4, 7, tone(skin, -0.05))


def strands(s, part, hair, inside, seed):
    """Hair wherever inside(side, x, y) says so, in locks that catch the light in a band."""
    for side in ('right', 'front', 'left', 'back', 'top', 'bottom'):
        _, _, w, h = s.face(part, side)
        for y in range(h):
            for x in range(w):
                if not inside(side, x, y): continue
                lock = noise(x + seed * 5, 'rflbt'.find(side[0])) - 0.5
                k = lock * 0.34 + (noise(x, y + seed, 9) - 0.5) * 0.16
                if side == 'top': k += 0.16 - 0.05 * abs(x - 3.5) + 0.1 * (y in (3, 4, 5))
                elif side != 'bottom': k += (0.38 if y == 2 else 0.2 if y == 1 else 0) * (0.6 + lock) - y * 0.035
                s.dot(part, side, x, y, tone(hair, k))


def shirt(s, sleeve, skin, seed, badge=(28, 54, 128)):
    """White school shirt with collar, buttons, breast pocket and name tag."""
    w = (238, 240, 244)
    s.fill('body', w, seed=seed, fold=0.035)
    s.ends('body', w, (70, 74, 80))
    for y in range(12): s.dot('body', 'front', 4 if y else 3, y, tone(w, -0.10))
    for y in (2, 5, 8): s.dot('body', 'front', 3, y, tone(w, -0.24))
    s.dot('body', 'front', 3, 0, skin); s.dot('body', 'front', 4, 0, tone(skin, -0.1))
    for part in ('rarm', 'larm'):
        s.fill(part, skin, seed=seed, fold=0.02)
        s.fill(part, w, y1=sleeve, seed=seed + 1, fold=0.035)
        s.ends(part, w, skin)
        s.fill(part, w, y0=sleeve - 1, y1=sleeve, light=-0.12, fold=0.01)
    for part in ('rsleeve', 'lsleeve'):
        s.fill(part, w, y0=max(0, sleeve - 3), y1=sleeve, seed=seed + 3, fold=0.03, light=0.02)
    tag(s, 'jacket', badge)


def tag(s, part, badge):
    f = lambda x, y, c: s.dot(part, 'front', x, y, c)
    f(5, 2, badge); f(6, 2, tone(badge, 0.3)); f(7, 2, badge)
    f(5, 3, (226, 229, 235)); f(6, 3, (214, 218, 227)); f(7, 3, (226, 229, 235))
    # Collar
    for x in (1, 2): f(x, 0, (250, 251, 253))
    for x in (5, 6): f(x, 0, (250, 251, 253))
    f(2, 1, (224, 228, 236)); f(5, 1, (224, 228, 236))


def shoes(s, socks, white=(236, 238, 242)):
    for part in ('rleg', 'lleg'):
        if socks: s.fill(part, (246, 247, 250), y0=12 - 2 - socks, y1=10, fold=0.02, light=-0.03)
        s.fill(part, white, y0=10, y1=12, fold=0.02)
        for side in ('right', 'front', 'left', 'back'):
            for x in range(4): s.dot(part, side, x, 11, tone((178, 184, 196), -0.05 if side != 'front' else 0.05))
        s.dot(part, 'front', 1, 10, (200, 205, 214)); s.dot(part, 'front', 2, 10, (212, 216, 224))
        s.ends(part, None, (150, 154, 164))
    for part in ('rpants', 'lpants'): s.fill(part, white, y0=10, y1=12, fold=0.02, light=0.03, cut=lambda side, x, y: side == 'front' or y == 11)


def trousers(s, c, seed):
    for part in ('rleg', 'lleg'):
        s.fill(part, c, y1=10, seed=seed, fold=0.06)
        s.ends(part, c)
        for y in range(1, 10): s.dot(part, 'front', 1 if part == 'rleg' else 2, y, tone(c, 0.12 - y * 0.012))
    for part in ('rpants', 'lpants'): s.fill(part, c, y0=8, y1=10, seed=seed + 2, fold=0.04, light=-0.06)
    belt = (38, 34, 36)
    for side in ('right', 'front', 'left', 'back'):
        for x in range(8): s.dot('body', side, x, 11, tone(belt, 0.1 * (x % 3)))
    s.dot('body', 'front', 3, 11, (214, 188, 96)); s.dot('body', 'front', 4, 11, (178, 150, 66))


def skirt(s, c, length, seed):
    for part in ('rleg', 'lleg', 'rpants', 'lpants'):
        outer = part.endswith('pants')
        s.fill(part, c, y1=length + (0 if not outer else 0), seed=seed, fold=0.04, light=0.03 if outer else -0.12)
        for side in ('right', 'front', 'left', 'back'):
            for y in range(length):
                for x in (0, 2): s.dot(part, side, x, y, tone(c, (-0.16 if x == 0 else 0.07) - y * 0.012))
            for x in range(4): s.dot(part, side, x, length - 1, tone(c, -0.2))
        if not outer: s.ends(part, c)


def pinafore(s, c, seed):
    """Over the shirt: two broad straps, a square neck, a belt of the same cloth."""
    def cut(side, x, y):
        if side in ('left', 'right'): return y >= 5
        return y >= 3 or x in (1, 2, 5, 6)
    s.fill('body', c, seed=seed, fold=0.045, cut=cut)
    for side in ('front', 'back'):
        for x in range(8): s.dot('body', side, x, 3, tone(c, 0.12) if cut(side, x, 3) else None)
    s.fill('jacket', c, y0=7, y1=9, seed=seed + 1, fold=0.02, light=-0.1)
    s.fill('jacket', c, y0=9, y1=12, seed=seed + 1, fold=0.04, light=0.02)
    s.dot('jacket', 'front', 3, 7, tone(c, 0.35)); s.dot('jacket', 'front', 4, 7, tone(c, 0.2))
    s.ends('body', None, c)
    f = lambda x, y, k: s.dot('jacket', 'front', x, y, k)
    f(5, 4, (28, 40, 92)); f(6, 4, (244, 206, 84)); f(7, 4, (28, 40, 92))


NAVY, OLIVE, TURQUOISE = (38, 52, 98), (92, 98, 52), (28, 142, 156)
BLACK, DARK, BROWN = (34, 30, 38), (48, 34, 32), (92, 58, 38)


def boy_a():
    s = Skin(False); skin = (206, 152, 108)
    head(s, skin, BLACK, (58, 34, 24), (170, 96, 78), False)
    strands(s, 'head', BLACK, lambda q, x, y: q == 'top' or q == 'back' and y < 7 or q in ('left', 'right') and (y < 3 or y < 5 and (x > 2 if q == 'left' else x < 5)) or q == 'front' and (y < 1 or y == 1 and x != 3 or y == 2 and x in (0, 7)), 1)
    strands(s, 'hat', BLACK, lambda q, x, y: q == 'top' and not (x in (0, 7) and y in (0, 7)) or q == 'front' and (y == 0 or y == 1 and x in (0, 1, 4, 5, 6, 7)) or q in ('left', 'right') and y < 2 or q == 'back' and y < 3, 2)
    shirt(s, 5, skin, 1); trousers(s, OLIVE, 1); shoes(s, 0)
    return s


def girl_b():
    s = Skin(True); skin = (226, 178, 134); w = (240, 242, 247)
    head(s, skin, DARK, (74, 44, 28), (196, 104, 98), True, blush=0.14)
    s.fill('body', w, seed=5, fold=0.04); s.ends('body', w, w)
    for p in ('rarm', 'larm'):
        s.fill(p, w, y1=10, seed=6, fold=0.045); s.fill(p, skin, y0=10, fold=0.02); s.ends(p, w, skin)
    for p in ('rsleeve', 'lsleeve'): s.fill(p, w, y0=7, y1=10, seed=7, fold=0.03, light=0.0)
    skirt(s, TURQUOISE, 10, 3); shoes(s, 0)
    s.fill('jacket', w, y0=6, y1=12, seed=8, fold=0.05, light=-0.02)
    for x in range(8): s.dot('jacket', 'front', x, 11, tone(w, -0.16)); s.dot('jacket', 'back', x, 11, tone(w, -0.2))
    # The headscarf: closed around the face, falling over the shoulders.
    scarf = lambda q, x, y: q != 'front' or y < 2 or x in (0, 7) or y == 2 and x in (1, 6) or y == 7
    s.fill('head', w, seed=9, fold=0.03, cut=scarf); s.ends('head', w, w)
    hat = lambda q, x, y: q != 'front' and q != 'bottom' or q == 'front' and (y < 1 or y == 1 and x in (0, 1, 6, 7) or x in (0, 7) or y == 7 and x not in (3, 4))
    s.fill('hat', w, seed=10, fold=0.05, cut=hat, light=0.02); s.ends('hat', w)
    for x in range(1, 7): s.dot('head', 'front', x, 1, tone(w, -0.13))
    for y in range(2, 7):
        for x in (0, 7): s.dot('head', 'front', x, y, tone(w, -0.17))
    for q in ('front', 'back', 'left', 'right'):
        for x in range(8):
            deep = {'front': 4 + (3 - abs(x - 3.5)) * 0.9, 'back': 5}.get(q, 4)
            for y in range(int(deep)): s.dot('jacket', q, x, y, tone(w, -0.02 - 0.03 * y - (0.08 if (x + y) % 4 == 0 else 0) - (0.1 if y == int(deep) - 1 else 0)))
    s.dot('jacket', 'front', 5, 6, (28, 54, 128)); s.dot('jacket', 'front', 6, 6, (60, 92, 172)); s.dot('jacket', 'front', 4, 6, (28, 54, 128))
    s.dot('jacket', 'front', 3, 1, (242, 176, 30))
    return s


def boy_c():
    s = Skin(False); skin = (240, 200, 160)
    head(s, skin, BLACK, (44, 30, 28), (204, 124, 108), False, brow=False)
    strands(s, 'head', BLACK, lambda q, x, y: q == 'top' or q == 'back' and y < 6 or q in ('left', 'right') and y < (5 if (x < 5 if q == 'right' else x > 2) else 3) or q == 'front' and y < 2, 3)
    strands(s, 'hat', BLACK, lambda q, x, y: q == 'top' or q == 'front' and (y < 2 or y == 2 and x in (0, 1, 3, 4, 7)) or q in ('left', 'right') and y < 3 or q == 'back' and y < 4, 4)
    g = (44, 46, 56)
    for x in (1, 2, 5, 6): s.dot('hat', 'front', x, 3, g); s.dot('hat', 'front', x, 5, g)
    for y in (4,):
        for x in (0, 3, 4, 7): s.dot('hat', 'front', x, y, g)
    for x in (5, 6, 7): s.dot('hat', 'right', x, 4, g)
    for x in (0, 1, 2): s.dot('hat', 'left', x, 4, g)
    shirt(s, 5, skin, 11, (128, 30, 34)); trousers(s, NAVY, 4); shoes(s, 0)
    return s


def girl_d():
    s = Skin(True); skin = (150, 98, 66); red = (196, 38, 48)
    head(s, skin, BLACK, (40, 22, 18), (134, 62, 56), True, blush=0.08)
    strands(s, 'head', BLACK, lambda q, x, y: q in ('top', 'back') or q in ('left', 'right') and (y < 3 or (x > 1 if q == 'left' else x < 6)) or q == 'front' and (y < 1 or y == 1 and x not in (3, 4) or y == 2 and x in (0, 7) or x in (0, 7) and y < 4), 5)
    strands(s, 'hat', BLACK, lambda q, x, y: q == 'top' or q == 'front' and (y == 0 or y == 1 and x in (0, 1, 6, 7)) or q in ('left', 'right') and y < 8 and (x > 2 if q == 'left' else x < 5) or q == 'back', 6)
    shirt(s, 5, skin, 13); pinafore(s, NAVY, 5); skirt(s, NAVY, 6, 5)
    for p in ('rleg', 'lleg'): s.fill(p, skin, y0=6, y1=8, fold=0.01, light=-0.06)
    shoes(s, 2)
    # Two plaits that hang down in front, with ribbons.
    for x in (0, 7):
        for y in range(7): s.dot('jacket', 'front', x, y, tone(BLACK, 0.3 if (y + (x > 0)) % 2 else -0.1))
        s.dot('jacket', 'front', x, 6, red); s.dot('jacket', 'front', x, 7, tone(BLACK, 0.1))
    for y in range(7): s.dot('jacket', 'right', 3, y, tone(BLACK, 0.2 if y % 2 else -0.1)); s.dot('jacket', 'left', 0, y, tone(BLACK, 0.2 if y % 2 else -0.1))
    s.dot('jacket', 'right', 3, 6, red); s.dot('jacket', 'left', 0, 6, red)
    for q, xs in (('left', (3, 4)), ('right', (3, 4))):
        for x in xs: s.dot('hat', q, x, 6, tone(red, 0.12)); s.dot('hat', q, x, 7, tone(red, -0.18))
    s.dot('head', 'front', 3, 2, (160, 34, 44))
    return s


def boy_e():
    s = Skin(False); skin = (122, 78, 54)
    head(s, skin, BLACK, (34, 20, 18), (104, 52, 46), False)
    curl = lambda n: lambda q, x, y: q == 'top' or q == 'back' and y < 6 or q in ('left', 'right') and (y < 3 or y < 5 and (x > 2 if q == 'left' else x < 5)) or q == 'front' and (y < 1 or y == 1 and noise(x, n) > 0.25)
    strands(s, 'head', DARK, curl(1), 7)
    strands(s, 'hat', DARK, lambda q, x, y: curl(2)(q, x, y) and noise(x * 3 + y, y * 5 + x, 'rflbt'.find(q[0])) > 0.22, 8)
    shirt(s, 5, skin, 15); trousers(s, OLIVE, 7); shoes(s, 0)
    # A school bag on the back.
    bag = (188, 52, 36)
    s.fill('jacket', bag, y0=1, y1=11, sides=('back',), seed=3, fold=0.05, light=0.05)
    for x in range(1, 7): s.dot('jacket', 'back', x, 6, tone(bag, -0.32)); s.dot('jacket', 'back', x, 1, tone(bag, 0.22))
    s.dot('jacket', 'back', 3, 7, (244, 200, 80)); s.dot('jacket', 'back', 4, 7, (214, 164, 52))
    for y in range(0, 9):
        for x in (1, 6): s.dot('jacket', 'front', x, y, tone(bag, -0.08 - 0.02 * y))
    for x in (1, 6): s.dot('jacket', 'front', x, 5, (230, 186, 74))
    for q in ('left', 'right'):
        for x in range(4): s.dot('jacket', q, x, 8, tone(bag, -0.2))
    s.fill('jacket', bag, sides=('top',), light=-0.1, cut=lambda q, x, y: x in (1, 6))
    return s


def girl_f():
    s = Skin(True); skin = (246, 210, 176); gold = (242, 190, 60)
    head(s, skin, BROWN, (92, 58, 34), (222, 126, 118), True, blush=0.15)
    strands(s, 'head', BROWN, lambda q, x, y: q in ('top', 'back') or q in ('left', 'right') and (y < 3 or (x > 1 if q == 'left' else x < 6)) or q == 'front' and (y < 2 or y == 2 and x in (0, 1, 5, 6, 7) or x in (0, 7) and y < 6), 9)
    strands(s, 'hat', BROWN, lambda q, x, y: q == 'top' or q == 'front' and (y == 0 or y == 1 and x != 3 or y == 2 and x in (0, 5, 6, 7) or x in (0, 7) and y < 7) or q in ('left', 'right') and (y < 3 or (x > 0 if q == 'left' else x < 7)) or q == 'back', 10)
    for x in range(8): s.dot('hat', 'top', x, 3, tone(gold, 0.05 if x in (2, 3) else -0.08))
    for y in range(3): s.dot('hat', 'left', 3, y, tone(gold, -0.1)); s.dot('hat', 'right', 4, y, tone(gold, -0.1))
    shirt(s, 5, skin, 17); pinafore(s, TURQUOISE, 8); skirt(s, TURQUOISE, 6, 8)
    for p in ('rleg', 'lleg'): s.fill(p, skin, y0=6, y1=8, fold=0.01, light=-0.06)
    shoes(s, 2)
    return s


def boy_g():
    s = Skin(False); skin = (190, 134, 92); songkok = (32, 30, 40)
    head(s, skin, BLACK, (52, 32, 24), (150, 82, 68), False)
    strands(s, 'head', BLACK, lambda q, x, y: q == 'top' or q == 'back' and y < 7 or q in ('left', 'right') and (y < 3 or y < 5 and (x > 2 if q == 'left' else x < 5)) or q == 'front' and y < 1, 11)
    # The songkok, a cap of black velvet.
    s.fill('hat', songkok, y1=3, seed=2, fold=0.05, light=0.16, cut=lambda q, x, y: y < 2 or q != 'front')
    s.ends('hat', tone(songkok, 0.25))
    for q in ('front', 'left', 'right', 'back'):
        for x in range(8): s.dot('hat', q, x, 0, tone(songkok, 0.55 if x % 5 else 0.75))
    shirt(s, 5, skin, 19, (24, 92, 66)); trousers(s, NAVY, 9); shoes(s, 0)
    return s


def show(s, back):
    """The skin on a figure, straight from the front or the back, second layer included."""
    im = Image.new('RGBA', (20, 36), (0, 0, 0, 0)); a = 3 if s.slim else 4; q = 'back' if back else 'front'
    for over in (0, 1):
        for part, x, y in ((('head', 'hat'), 6, 1), (('body', 'jacket'), 6, 9), (('rarm', 'rsleeve'), 6 - a, 9), (('larm', 'lsleeve'), 14, 9), (('rleg', 'rpants'), 6, 21), (('lleg', 'lpants'), 10, 21)):
            u, v, w, h = s.face(part[over], q)
            if back: x = 20 - x - w
            im.alpha_composite(s.im.crop((u, v, u + w, v + h)), (x, y))
    return im


if __name__ == '__main__':
    made = {'a': boy_a(), 'b': girl_b(), 'c': boy_c(), 'd': girl_d(), 'e': boy_e(), 'f': girl_f(), 'g': boy_g()}
    for n, s in made.items(): s.im.save(os.path.join(OUT, f'pupil_{n}.png'))
    if len(sys.argv) > 1:
        page = Image.new('RGBA', (20 * len(made) * 10, 720), (120, 150, 120, 255))
        for i, s in enumerate(made.values()):
            for j in (0, 1): page.alpha_composite(show(s, j).resize((200, 360), 0), (i * 200, j * 360))
        page.save(sys.argv[1])
