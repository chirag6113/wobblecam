"""Draws the app's own headline font: fat round strokes that are heavier at the bottom, like the characters.

    python tools/font.py [--preview sheet.png]      (needs numpy, scikit-image, fontTools)

Each letter is a few centre lines; the outline is everything within a brush width of them.
Characters that are missing here (accents, other scripts) fall back to the phone's own font.
"""
import sys
import numpy as np
from math import cos, sin, radians
from skimage import measure
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

T, B, X, M = 640, 80, 450, 372          # centre lines: capital top, baseline, small-letter top, middle bar

def arc(cx, cy, rx, ry, a, b, n=28):
    return [(cx + rx * cos(radians(t)), cy + ry * sin(radians(t))) for t in np.linspace(a, b, n)]

def curve(*p, n=14):
    """Smooth line through the points."""
    p = [np.array(q, float) for q in p]; p = [2 * p[0] - p[1]] + p + [2 * p[-1] - p[-2]]; out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = p[i - 1:i + 3]
        for t in np.linspace(0, 1, n, endpoint=False):
            out.append(tuple(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3)))
    return out + [tuple(p[-2])]

def dot(x, y): return [(x, y), (x, y + .1)]
def ring(cx, cy, rx, ry): return arc(cx, cy, rx, ry, 0, 360, 56)
bowl = lambda cx=172: ring(cx, 265, 172, 185)

G = {
    'A': [[(0, B), (178, T), (356, B)], [(88, 225), (268, 225)]],
    'B': [[(0, B), (0, T), (135, T)] + arc(135, 508, 138, 132, 90, -90) + [(0, 376)], [(135, 376)] + arc(150, 228, 160, 148, 90, -90) + [(0, B)]],
    'C': [arc(222, 360, 222, 280, 48, 312)],
    'D': [[(0, B), (0, T), (120, T)] + arc(120, 360, 235, 280, 90, -90) + [(0, B)]],
    'E': [[(270, T), (0, T), (0, B), (275, B)], [(0, M), (225, M)]],
    'F': [[(270, T), (0, T), (0, B)], [(0, 350), (220, 350)]],
    'G': [arc(225, 360, 225, 280, 50, 352) + [(440, 330), (265, 330)]],
    'H': [[(0, T), (0, B)], [(340, T), (340, B)], [(0, M), (340, M)]],
    'I': [[(0, T), (0, B)]],
    'J': [[(235, T), (235, 225)] + arc(105, 225, 130, 145, 0, -160)],
    'K': [[(0, T), (0, B)], [(290, T), (30, 345)], [(120, 420), (315, B)]],
    'L': [[(0, T), (0, B), (262, B)]],
    'M': [[(0, B), (25, T), (235, 250), (445, T), (470, B)]],
    'N': [[(0, B), (0, T), (345, B), (345, T)]],
    'O': [ring(232, 360, 232, 280)],
    'P': [[(0, B), (0, T), (140, T)] + arc(140, 480, 160, 160, 90, -90) + [(0, 320)]],
    'Q': [ring(232, 360, 232, 280), [(290, 210), (440, 60)]],
    'R': [[(0, B), (0, T), (140, T)] + arc(140, 488, 155, 152, 90, -90) + [(0, 336)], [(140, 336), (310, B)]],
    'S': [curve((315, 570), (215, 640), (85, 625), (25, 520), (90, 415), (235, 345), (320, 225), (250, 100), (110, 78), (0, 155))],
    'T': [[(0, T), (350, T)], [(175, T), (175, B)]],
    'U': [[(0, T), (0, 250)] + arc(172, 250, 172, 172, 180, 360) + [(344, T)]],
    'V': [[(0, T), (178, B), (356, T)]],
    'W': [[(0, T), (115, B), (262, 470), (409, B), (524, T)]],
    'X': [[(0, T), (330, B)], [(330, T), (0, B)]],
    'Y': [[(0, T), (172, 340), (344, T)], [(172, 340), (172, B)]],
    'Z': [[(10, T), (315, T), (0, B), (325, B)]],
    'a': [bowl(), [(344, X), (344, B)]],
    'b': [[(0, 680), (0, B)], bowl()],
    'c': [arc(172, 265, 172, 185, 48, 312)],
    'd': [bowl(), [(344, 680), (344, B)]],
    'e': [[(20, 268), (364, 268)] + arc(182, 265, 182, 187, 2, 302)],
    'f': [arc(205, 545, 115, 130, 62, 180, 16) + [(90, B)], [(0, 420), (215, 420)]],
    'g': [bowl(), [(344, X), (344, 5)] + arc(172, 5, 172, 125, 0, -145)],
    'h': [[(0, 680), (0, B)], [(0, 290)] + arc(152, 290, 152, 160, 180, 0) + [(304, B)]],
    'i': [[(0, X), (0, B)], dot(0, 655)],
    'j': [[(110, X), (110, -20)] + arc(0, -20, 110, 105, 0, -75), dot(110, 655)],
    'k': [[(0, 680), (0, B)], [(255, X), (30, 255)], [(110, 320), (275, B)]],
    'l': [[(0, 680), (0, B)]],
    'm': [[(0, X), (0, B)], [(0, 300)] + arc(122, 300, 122, 150, 180, 0) + [(244, B)], [(244, 300)] + arc(366, 300, 122, 150, 180, 0) + [(488, B)]],
    'n': [[(0, X), (0, B)], [(0, 290)] + arc(152, 290, 152, 160, 180, 0) + [(304, B)]],
    'o': [ring(180, 265, 180, 185)],
    'p': [[(0, X), (0, -125)], bowl()],
    'q': [bowl(), [(344, X), (344, -125)]],
    'r': [[(0, X), (0, B)], [(0, 270)] + arc(170, 270, 170, 180, 180, 72)],
    's': [curve((262, 400), (170, 452), (55, 435), (20, 355), (95, 285), (205, 245), (268, 165), (205, 85), (90, 78), (0, 130))],
    't': [[(95, 610), (95, 200)] + arc(205, 200, 110, 120, 180, 285, 16), [(0, X - 10), (215, X - 10)]],
    'u': [[(0, X), (0, 240)] + arc(152, 240, 152, 160, 180, 360) + [(304, X)], [(304, X), (304, B)]],
    'v': [[(0, X), (145, B), (290, X)]],
    'w': [[(0, X), (100, B), (220, 345), (340, B), (440, X)]],
    'x': [[(0, X), (270, B)], [(270, X), (0, B)]],
    'y': [[(0, X), (158, 105)], [(310, X), (105, -115)]],
    'z': [[(5, X), (265, X), (0, B), (272, B)]],
    '0': [ring(195, 360, 195, 280)], '1': [[(0, 530), (135, T), (135, B)]],
    '2': [arc(160, 480, 160, 160, 160, -35) + [(0, B), (325, B)]],
    '3': [arc(140, 506, 145, 134, 150, -90), arc(145, 226, 165, 146, 90, -150)],
    '4': [[(285, B), (285, T), (0, 225), (375, 225)]],
    '5': [[(285, T), (45, T), (25, 390)] + arc(145, 255, 170, 175, 125, -145)],
    '6': [ring(172, 250, 172, 170), curve((245, T), (90, 500), (0, 270))],
    '7': [[(0, T), (305, T), (105, B)]],
    '8': [ring(165, 505, 140, 135), ring(165, 222, 165, 142)],
    '9': [ring(172, 470, 172, 170), curve((344, 450), (270, 220), (120, B))],
    '.': [dot(0, 84)], ',': [[(25, 84), (0, -30)]], ':': [dot(0, 84), dot(0, 380)],
    '!': [[(0, T), (0, 300)], dot(0, 84)],
    '?': [arc(150, 500, 150, 140, 165, -55) + [(150, 300), (150, 290)], dot(150, 84)],
    "'": [[(0, 660), (0, 560)]], '’': [[(12, 660), (0, 550)]], '"': [[(0, 660), (0, 560)], [(165, 660), (165, 560)]],
    '-': [[(0, 290), (170, 290)]], '–': [[(0, 290), (300, 290)]], '+': [[(0, 290), (300, 290)], [(150, 440), (150, 140)]],
    '/': [[(230, 680), (0, 20)]], '(': [arc(230, 320, 230, 400, 125, 235)], ')': [arc(0, 320, 230, 400, 55, -55)],
    '…': [dot(0, 84), dot(190, 84), dot(380, 84)],
    '&': [curve((390, B), (190, 330), (70, 500), (150, 640), (250, 530), (140, 380), (10, 230), (110, 80), (270, 110), (385, 290))],
    '%': [ring(85, 530, 85, 110), ring(425, 190, 85, 110), [(400, T), (110, B)]],
}
ROUND = set('OCGQSeocadbpqgs0369&8')
THIN = {'%': .62, '&': .86, '"': .85, "'": .85, '’': .85, '(': .8, ')': .8, '/': .85, '8': .92, 'B': .95, 'a': .97, 'e': .8, 's': .93, 'S': .97, 'm': .95, 'W': .95, 'w': .93, 'M': .97, 'g': .95, '4': .95, 'R': .97, 'k': .97, 'K': .97, 'x': .97, 'E': .95, 'z': .95, '2': .98, '3': .95, '5': .98, '6': .96, '9': .96}
KERN = {'To': -70, 'Te': -70, 'Ta': -70, 'Tr': -50, 'Yo': -60, 'Ya': -55, 'We': -20, 'Wo': -22, 'Wa': -18, 'Va': -35, 'AV': -50, 'VA': -50, 'fo': -18, 'ro': -14, 'ra': -10, 'r.': -50, 'y.': -45, 'LT': -60, 'Fi': -6, 'Fo': -26, 'Pa': -22, 'ty': -14, 'ky': -14, 'Ki': -8, 'ov': -10, 'vo': -10, 'ay': -8, 'Tw': -50, 'Pi': 0}

STEP = 6
def outline(strokes, weight):
    pts = np.concatenate([np.array(s, float) for s in strokes]); pad = 130
    x0, y0 = pts.min(0) - pad; x1, y1 = pts.max(0) + pad
    xs = np.arange(x0, x1, STEP); ys = np.arange(y0, y1, STEP); gx, gy = np.meshgrid(xs, ys)
    field = np.full(gx.shape, 1e9)
    r = lambda y: weight * (68 + 22 * np.clip(1 - (y - B) / (T - B), 0, 1))
    for s in strokes:
        s = np.array(s, float)
        for a, b in zip(s[:-1], s[1:]):
            d = b - a; L = d @ d
            t = np.clip(((gx - a[0]) * d[0] + (gy - a[1]) * d[1]) / L, 0, 1) if L > 0 else np.zeros_like(gx)
            px = a[0] + t * d[0]; py = a[1] + t * d[1]
            field = np.minimum(field, np.hypot(gx - px, gy - py) - r(py))
    return [[(x0 + c * STEP, y0 + q * STEP) for q, c in measure.approximate_polygon(k, .07)] for k in measure.find_contours(field, 0)]

def area(c): c = np.array(c); return .5 * np.sum(c[:-1, 0] * c[1:, 1] - c[1:, 0] * c[:-1, 1])

def build(path):
    names = {ch: 'u%04X' % ord(ch) for ch in G}; glyphs = {}; widths = {}
    def empty(): return TTGlyphPen(None).glyph()
    box = TTGlyphPen(None); box.moveTo((50, 0)); box.lineTo((50, 600)); box.lineTo((350, 600)); box.lineTo((350, 0)); box.closePath()
    glyphs['.notdef'] = box.glyph(); widths['.notdef'] = (400, 50); glyphs['space'] = empty(); widths['space'] = (230, 0); glyphs['nbsp'] = empty(); widths['nbsp'] = (230, 0)
    for ch, strokes in G.items():
        loops = [l for l in outline(strokes, THIN.get(ch, 1)) if abs(area(l)) > 250]
        left = min(x for l in loops for x, _ in l); right = max(x for l in loops for x, _ in l); side = 16 if ch in ROUND else 26
        pen = TTGlyphPen(None); big = max(loops, key=lambda l: abs(area(l)))
        for l in loops:
            inner = sum(1 for o in loops if o is not l and abs(area(o)) > abs(area(l)) and measure.points_in_poly([l[0]], o)[0]) % 2 == 1
            if (area(l) > 0) != inner: l = l[::-1]      # outer loops clockwise, holes the other way
            q = [(round(x - left + side), round(y)) for x, y in l[:-1]]
            pen.moveTo(q[0]); [pen.lineTo(p) for p in q[1:]]; pen.closePath()
        glyphs[names[ch]] = pen.glyph(); widths[names[ch]] = (round(right - left + 2 * side), side)
    fb = FontBuilder(1000, isTTF=True); order = list(glyphs)
    fb.setupGlyphOrder(order); fb.setupCharacterMap({32: 'space', 160: 'nbsp', **{ord(c): n for c, n in names.items()}})
    fb.setupGlyf(glyphs); fb.setupHorizontalMetrics(widths); fb.setupHorizontalHeader(ascent=860, descent=-240)
    fb.setupNameTable(dict(familyName='Wobble', styleName='Regular', uniqueFontIdentifier='Wobble 1.0', fullName='Wobble', version='Version 1.0', psName='Wobble-Regular', copyright='Drawn for WobbleCam'))
    fb.setupOS2(sTypoAscender=860, sTypoDescender=-240, usWinAscent=900, usWinDescent=260, sxHeight=530, sCapHeight=715, usWeightClass=900); fb.setupPost()
    fb.addOpenTypeFeatures('feature kern {\n' + '\n'.join(f'pos {names[k[0]]} {names[k[1]]} {v};' for k, v in KERN.items() if v) + '\n} kern;')
    fb.save(path)

if __name__ == '__main__':
    out = 'app/src/main/res/font/wobble.ttf'; build(out)
    import os; print(out, os.path.getsize(out) // 1024, 'KB')
    if '--preview' in sys.argv:
        from PIL import Image, ImageDraw, ImageFont
        im = Image.new('RGB', (1700, 1330), '#FFC83A'); d = ImageDraw.Draw(im); y = 20
        for text, size in (('WobbleCam', 220), ('Banana Cat & Don Babbar', 120), ('ABCDEFGHIJKLMNOPQRSTUVWXYZ', 92), ('abcdefghijklmnopqrstuvwxyz', 92), ('0123456789 .,:!?\'’"-–+/()…&%', 92), ('Christmas Party  Sir Woof  Zorp  Volt GT', 78), ('Bring it into your room. Make reels with friends!', 64), ('My videos  Settings  Filters  Trending  Start filming  Quackson', 44)):
            d.text((30, y), text, font=ImageFont.truetype(out, size), fill='#20124D'); y += int(size * 1.22) + 16
        im.save(sys.argv[sys.argv.index('--preview') + 1])
