#!/usr/bin/env python3
"""Dibuja todo el arte de la app: mascotas, objetos, íconos y fondos.

Cada dibujo se arma con formas simples en una grilla chica, como el pixel art hecho a mano, y
cada forma lleva su contorno y su sombra. Uso: python3 tools/arte.py  (escribe en res/ y assets/)
"""
import math, os, random
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main")
OUT = os.path.join(ROOT, "assets", "arte")
os.makedirs(OUT, exist_ok=True)


def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def mix(a, b, t): return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))
BLACK, WHITE = (24, 20, 30), (255, 255, 255)


class Pic:
    def __init__(self, w, h, top=0):
        """top: rows above y = 0, for backgrounds that grow upwards."""
        self.w, self.h, self.top = w, h, top
        self.ink = BLACK  # the line of the mouth
        self.a = np.zeros((h, w, 4), np.uint8)
        self.y, self.x = np.mgrid[0:h, 0:w].astype(float)
        self.y -= top
        self.fwd = None

    # --- growing up: the same drawing with other proportions. The outline is still one pixel wide.
    def warp(self, back, fwd):
        """back: from a pixel to the place of the drawing that goes there. fwd: the other way round."""
        self.x, self.y = back(self.x, self.y); self.fwd = fwd; return self

    def real(self):
        """Leaves the pixels as they are, for the faces, and returns how to undo it."""
        old = self.x, self.y, self.fwd
        self.y, self.x = np.mgrid[0:self.h, 0:self.w].astype(float); self.y -= self.top; self.fwd = None
        def undo(): self.x, self.y, self.fwd = old
        return undo

    # --- shapes (masks)
    def ell(self, cx, cy, rx, ry, rot=0, n=2):
        t = math.radians(rot); dx, dy = self.x - cx, self.y - cy
        u, v = dx * math.cos(t) + dy * math.sin(t), -dx * math.sin(t) + dy * math.cos(t)
        return np.abs(u / rx) ** n + np.abs(v / ry) ** n <= 1

    def cap(self, x1, y1, x2, y2, r):
        dx, dy = x2 - x1, y2 - y1; L = dx * dx + dy * dy or 1
        t = np.clip(((self.x - x1) * dx + (self.y - y1) * dy) / L, 0, 1)
        return (self.x - x1 - t * dx) ** 2 + (self.y - y1 - t * dy) ** 2 <= r * r

    def poly(self, *p):
        m = np.zeros((self.h, self.w), bool); j = len(p) - 1
        for i in range(len(p)):
            (xi, yi), (xj, yj) = p[i], p[j]
            if yi != yj: m ^= ((yi > self.y) != (yj > self.y)) & (self.x < (xj - xi) * (self.y - yi) / (yj - yi) + xi)
            j = i
        return m

    def rect(self, x, y, w, h): return (self.x >= x) & (self.x < x + w) & (self.y >= y) & (self.y < y + h)

    # --- paint
    def flat(self, m, c): self.a[m] = (*c, 255); return self

    def put(self, m, c, ol=None, shade=.22, light=.18):
        """A shape with its outline, a shadow at the bottom right and a glow at the top left."""
        if ol is not None:
            p = np.pad(m, 1)
            d = p[:-2, 1:-1] | p[2:, 1:-1] | p[1:-1, :-2] | p[1:-1, 2:]
            self.a[d & ~m] = (*ol, 255)
        self.flat(m, c)
        p = np.pad(m, 2)
        if shade: self.flat(m & ~(p[3:-1, 3:-1] & p[4:, 2:-2]), mix(c, (40, 20, 70), shade))
        if light: self.flat(m & ~p[1:-3, 2:-2] & p[3:-1, 3:-1], mix(c, WHITE, light))
        return self

    def dot(self, c, *pts):
        for x, y in pts:
            if self.fwd: x, y = self.fwd(x, y)
            x, y = int(round(x)), int(round(y)) + self.top
            if 0 <= x < self.w and 0 <= y < self.h: self.a[y, x] = (*c, 255)
        return self

    def text(self, x, y, rows, pal):
        for j, r in enumerate(rows):
            for i, ch in enumerate(r):
                if ch in pal: self.dot(pal[ch], (x + i, y + j))
        return self

    def tint(self, c, t):
        m = self.a[..., 3] > 0
        self.a[m, :3] = (self.a[m, :3] * (1 - t) + np.array(c) * t).astype(np.uint8); return self

    def img(self): return Image.fromarray(self.a, "RGBA")


# ------------------------------------------------------------------------------ mascotas

FRAMES = ["idle0", "idle1", "idle2", "happy0", "happy1", "sad0", "sad1", "eat0", "eat1", "sleep0",
          "sleep1", "sick0", "sick1", "no0", "no1", "yawn", "walk0", "walk1", "walk2", "walk3", "paw0", "paw1"]

# what each frame does: body, head x, head y, eyes, mouth, ears, tail
POSE = {
    "idle0": (0, 0, 0, "open", "smile", 0, 0), "idle1": (0, 0, 1, "open", "smile", 0, 1),
    "idle2": (0, 0, 1, "blink", "smile", 0, 0),
    "happy0": (0, 0, 0, "happy", "open", 1, 2), "happy1": (-4, 0, 0, "happy", "open", -1, 0),
    "sad0": (0, 0, 2, "sad", "sad", -1, 3), "sad1": (0, 0, 3, "sad", "sad", -1, 3),
    "eat0": (0, 0, 3, "open", "open", 0, 0), "eat1": (0, 0, 2, "happy", "chew", 0, 1),
    "sick0": (0, 0, 2, "sick", "wave", -1, 3), "sick1": (0, 1, 3, "sick", "wave", -1, 3),
    "no0": (0, -2, 0, "blink", "flat", 0, 0), "no1": (0, 2, 0, "blink", "flat", 0, 0),
    "yawn": (0, 0, 0, "blink", "yawn", -1, 0),
    "paw0": (0, -1, 0, "open", "open", 0, 0), "paw1": (0, -1, 1, "happy", "open", 0, 1),
}
PINK, TONGUE, MOUTH = rgb("F59AA0"), rgb("EE6B7D"), rgb("7A2A3C")


def eyes(p, xs, y, kind, small=False, iris=None):
    if p.fwd:  # the eyes don't shrink: that is what makes a small one look small
        ps = [p.fwd(x, y) for x in xs]; undo = p.real()
        eyes(p, tuple(int(round(a)) for a, _ in ps), int(round(ps[0][1])), kind, small, iris); return undo()
    k = BLACK
    for i, x in enumerate(xs):
        s = -1 if i == 0 else 1
        if kind == "open":
            if small: p.flat(p.rect(x - 1, y - 1, 3, 3), k).dot(WHITE, (x - 1, y - 1))
            else:
                p.flat(p.rect(x - 1, y - 2, 3, 5) | p.rect(x - 2, y - 1, 5, 3), k)
                if iris: p.flat(p.rect(x - 1, y, 3, 2), iris).flat(p.rect(x, y - 1, 1, 3), k)
                p.dot(WHITE, (x - 1, y - 1), (x, y - 1), (x - 1, y)).dot(mix(k, WHITE, .5), (x + 1, y + 1))
        elif kind == "blink": p.flat(p.rect(x - 2, y + 1, 5, 1), k)
        elif kind == "happy": p.dot(k, (x - 2, y + 1), (x - 1, y), (x, y - 1), (x + 1, y), (x + 2, y + 1), (x - 1, y - 1 + 1))
        elif kind == "sad":
            p.flat(p.rect(x - 1, y - 1, 3, 4), k).dot(WHITE, (x - 1, y), (x, y + 1))
            p.dot(k, (x + s * 2, y - 2 + 1), (x + s, y - 3 + 1), (x, y - 3), (x - s, y - 4))
            if i == 1: p.dot(rgb("7CC8FF"), (x + 1, y + 4), (x + 1, y + 5), (x + 2, y + 5))
        elif kind == "sick": p.dot(k, (x - 1, y - 1), (x + 1, y - 1), (x, y), (x - 1, y + 1), (x + 1, y + 1), (x - 2, y - 2), (x + 2, y - 2), (x - 2, y + 2), (x + 2, y + 2))


def mouth(p, x, y, kind):
    if p.fwd:
        a, b = p.fwd(x, y); undo = p.real(); mouth(p, int(round(a)), int(round(b)), kind); return undo()
    k = p.ink
    if kind == "smile": p.dot(k, (x, y), (x - 1, y + 1), (x + 1, y + 1), (x - 2, y + 1), (x + 2, y + 1), (x - 3, y), (x + 3, y))
    elif kind == "open":
        p.flat(p.ell(x, y + 1.5, 3.2, 2.6), k).flat(p.ell(x, y + 1.6, 2.3, 1.8), MOUTH).flat(p.ell(x, y + 2.6, 1.6, 1.2), TONGUE)
    elif kind == "yawn":
        p.flat(p.ell(x, y + 2, 4.2, 4.2), k).flat(p.ell(x, y + 2, 3.3, 3.3), MOUTH).flat(p.ell(x, y + 4, 2.2, 1.4), TONGUE)
    elif kind == "chew": p.flat(p.rect(x - 2, y + 1, 5, 1), k).dot(k, (x + 3, y))
    elif kind == "flat": p.flat(p.rect(x - 2, y + 1, 5, 1), k)
    elif kind == "sad": p.dot(k, (x - 2, y + 2), (x - 1, y + 1), (x, y + 1), (x + 1, y + 1), (x + 2, y + 2))
    elif kind == "wave": p.dot(k, (x - 3, y + 1), (x - 2, y + 2), (x - 1, y + 1), (x, y + 2), (x + 1, y + 1), (x + 2, y + 2), (x + 3, y + 1))


# ------------------------------------------------------------------------------ razas

# Each look: breed, colour, then main, patch and light colours, and the marks. The app saves the
# position in the list, so new ones always go at the end.
def L(breed, color, c, d, l, **k): return dict(breed=breed, color=color, col=(c, d, l), **k)


LOOKS = {
    "perro": [
        L("Mestizo", "Caramelo", "C98B4B", "8A5A2E", "F8E6C6", mark="parche"),
        L("Mestizo", "Manchado", "F1EBE0", "7A5237", "FFFFFF", mark="parche"),
        L("Mestizo", "Negro", "57505E", "3A3542", "E0CDB4", mark="parche"),
        L("Labrador", "Dorado", "EBC78A", "D3A561", "F8E6C4"), L("Labrador", "Chocolate", "80543A", "633E2A", "986A4C"), L("Labrador", "Negro", "4B4653", "35313C", "5F5968"),
        L("Golden", "Dorado", "DD9F4E", "C07F33", "F3CC8C", fluffy=1), L("Golden", "Claro", "F2D9A8", "DDB97C", "FFF2D6", fluffy=1),
        L("Ovejero alemán", "Negro y fuego", "C98E50", "3F3841", "E2B880", ears="punta", mark="mascara", saddle=1), L("Ovejero alemán", "Negro", "4A4550", "322E38", "5C5664", ears="punta", mark="liso"),
        L("Caniche", "Blanco", "F6F1EA", "E2D8CE", "FFFFFF", ears="rulos"), L("Caniche", "Apricot", "E5AF7C", "CC8E58", "F4CFA6", ears="rulos"), L("Caniche", "Negro", "554F5D", "403B48", "6E6777", ears="rulos"),
        L("Salchicha", "Colorado", "B5683A", "8C4A26", "CF8A58", ears="larga", short=1), L("Salchicha", "Negro y fuego", "47414D", "322D38", "C98246", ears="larga", short=1, mark="fuego"),
        L("Border collie", "Blanco y negro", "443F4B", "312D37", "FFFFFF", ears="semi", mark="collie", fluffy=1), L("Border collie", "Blanco y marrón", "8C5A38", "6B4228", "FFFFFF", ears="semi", mark="collie", fluffy=1),
        L("Husky", "Gris", "8A90A2", "636A7E", "FFFFFF", ears="punta", mark="husky", iris="6CC4F5", curl=1, fluffy=1), L("Husky", "Negro", "4A4652", "343039", "FFFFFF", ears="punta", mark="husky", iris="6CC4F5", curl=1, fluffy=1), L("Husky", "Rojizo", "BE7242", "95522B", "FFFFFF", ears="punta", mark="husky", iris="6CC4F5", curl=1, fluffy=1),
        L("Beagle", "Tricolor", "B8743C", "8E5226", "FFFFFF", mark="beagle", saddle=1),
        L("Bulldog francés", "Crema", "E9CFA4", "CDAA78", "F8E8CC", ears="murcielago", mark="chato", stub=1), L("Bulldog francés", "Negro", "4E4955", "38343E", "FFFFFF", ears="murcielago", mark="chato", stub=1), L("Bulldog francés", "Atigrado", "7A5B45", "523A2C", "C9A98A", ears="murcielago", mark="chato", stub=1, stripes=1),
        L("Chihuahua", "Canela", "DDA468", "BA7F45", "F8E2C0", ears="grande", tiny=1), L("Chihuahua", "Negro y fuego", "4B4450", "35303A", "D59A62", ears="grande", tiny=1, mark="fuego"),
        L("Boxer", "Dorado", "C98C52", "4A3A38", "FFFFFF", mark="boxer", stub=1),
    ],
    "gato": [
        L("Común", "Naranja", "EC9A45", "C46C24", "FCE8CB", stripes=1), L("Común", "Gris", "A3A9BA", "737A90", "ECEEF4", stripes=1), L("Común", "Negro", "4C4858", "34303F", "787386", stripes=1, iris="FFD84A"),
        L("Común", "Blanco", "F8F5F0", "E4DDD6", "FFFFFF", iris="6CB8F0"), L("Común", "Blanco y negro", "4A4654", "35313E", "FFFFFF", mark="smoking"),
        L("Común", "Tricolor", "FAF4EA", "E58F3E", "FFFFFF", mark="tricolor"), L("Común", "Carey", "54434A", "D48A42", "8C6248", mark="carey", iris="FFD84A"),
        L("Siamés", "Clásico", "F0DFC6", "5E4438", "FBF0DF", mark="siames", iris="58B4F0"), L("Siamés", "Azul", "E6E6EA", "76809A", "F6F6F9", mark="siames", iris="58B4F0"),
        L("Persa", "Blanco", "F7F3EE", "E0D8D2", "FFFFFF", fluffy=1, iris="F0A33A"), L("Persa", "Gris", "979DB0", "757C92", "B9BECC", fluffy=1, iris="F0A33A"), L("Persa", "Crema", "F0CFA0", "DDB078", "FBE8CC", fluffy=1, iris="F0A33A"),
        L("Maine coon", "Marrón atigrado", "A17A54", "654834", "DCC09A", fluffy=1, stripes=1, tufts=1), L("Maine coon", "Plateado", "B9BDC9", "6A7084", "EEF0F4", fluffy=1, stripes=1, tufts=1),
        L("Azul ruso", "Azul", "7C89A3", "647089", "96A2B9"), L("Esfinge", "Rosado", "F0C4B0", "D99E8A", "F9DCCD", bald=1, iris="7ED0C0"),
    ],
    "pez": [L("", "Naranja", "F7853C", "FFF3DE", "FFC24B"), L("", "Azul", "3D8BE4", "BFE6FF", "FFD23F"), L("", "Rosa", "EE6FA8", "FFE0F0", "B06AE0")],
    "carpincho": [L("", "Canela", "AD7645", "82532E", "C9985F"), L("", "Chocolate", "805638", "5C3B25", "A17652"), L("", "Dorado", "CFA15A", "A67A3B", "E6C285")],
    "pony": [
        L("", "Alazán", "B8683A", "F0CB8A", "E3A878"), L("", "Zaino", "7E4F34", "342A32", "A5765A"), L("", "Tordillo", "B4B8C6", "70768A", "DDE0E8", dapple="CDD1DC"),
        L("", "Overo", "F6EFE4", "8A5636", "FFFFFF", pinto=1), L("", "Palomino", "E6B565", "FFF4DC", "F6DCA6"), L("", "Negro", "4C4753", "2F2B36", "6E6877"),
    ],
    "nubarron": [L("", "Tormenta", "8C93B8", "646B94", "5FE6F0"), L("", "Atardecer", "F0A0AE", "C9708F", "FFD75E"), L("", "Menta", "A2DCC4", "6DB59C", "B38CFF")],
}


def fluff(p, cx, cy, rx, ry, r=2.6, n=14):
    m = p.ell(cx, cy, rx, ry, n=2.2)
    for i in range(n):
        a = (i + .5) * 2 * math.pi / n; m |= p.ell(cx + (rx - r * .45) * math.cos(a), cy + (ry - r * .45) * math.sin(a), r, r)
    return m


def dog_front(p, k, c, d, l, ol, f):
    by, hx, hy, ey, mo, ear, tail = POSE[f]; wag = [0, 3, -2, 5][tail]
    mark, ears = k.get("mark", "liso"), k.get("ears", "caida"); tiny, stub, fz = k.get("tiny"), k.get("stub"), k.get("fluffy")
    X, Y = 23.5 + hx, by + hy + (4 if tiny else 0) + (2 if k.get("short") else 0)
    curly = ears == "rulos"; bx = 8 if tiny else 11.8 if stub else 10.5; bh = 7.6 if tiny else 9; B = 23.5; cy = 46 - bh + by
    white = mark in ("collie", "husky", "beagle", "boxer")
    # tail
    tx, ty = 40 + (wag if tail < 3 else 0), 32 + by + abs(wag) + (6 if tail == 3 else 0)
    if stub: p.put(p.ell(33.5, 38 + by, 2.4, 2.4), c, ol)
    elif k.get("curl"): p.put(p.ell(37 + wag * .4, 33 + by + (5 if tail == 3 else 0), 5.6, 5.4), c, ol).put(p.ell(36 + wag * .4, 33.5 + by + (5 if tail == 3 else 0), 2.6, 2.4), l, mix(c, ol, .4))
    elif curly: p.put(p.cap(31, 41 + by, tx - 2, ty + 3, 1.4), c, ol, 0, 0).put(fluff(p, tx - 1, ty + 1, 3.6, 3.6, 1.8, 7), c, ol)
    else:
        p.put(p.cap(32, 41 + by, tx, ty, 3.6 if fz else 1.9 if tiny else 2.6), d if mark in ("parche", "mascara") else c, ol)
        if mark in ("collie", "beagle"): p.flat(p.cap(tx - 1, ty + 1, tx, ty, 3 if fz else 2.4), l)
    # body
    body = fluff(p, B, cy, bx, bh, 2.4) if fz or curly else p.ell(B, cy, bx, bh)
    p.put(body, d if k.get("saddle") and mark != "beagle" else c, ol)
    if mark == "beagle": p.flat(body & (p.x > 27) , rgb("4A434C")).flat(body & (p.x < 20), rgb("4A434C"))
    if mark != "fuego": p.flat((fluff(p, B, cy - 1, 6, bh - 2, 1.8, 10) if fz else p.ell(B, cy, bx * .52, bh * .83)) & body, l if mark != "mascara" else c)
    else: p.flat(p.ell(B - 3, cy - 2, 2, 1.8) | p.ell(B + 3, cy - 2, 2, 1.8), l)
    leg = c if mark != "beagle" else l; toe = l if mark != "mascara" else c
    if white: leg = l
    h = 41 if k.get("short") or tiny else 38
    w = 2 if tiny else 3 if stub else 2.6
    for s in (-1, 1):
        o = p.ell(B + s * (bx - 1), 44 + by, 3.4 if tiny else 4.4, 2.6); p.put(fluff(p, B + s * (bx - 1), 43.6 + by, 4, 2.6, 1.8, 8) if curly else o, leg, ol)
        gap = 5.6 if stub else 3.2 if tiny else 4
        p.put(p.cap(B + s * gap, h + by, B + s * gap, 44 + by, w), leg, ol)
        if curly: p.put(fluff(p, B + s * gap, 44 + by, 2.4, 1.6, 1.5, 6), c, ol)
        p.flat(p.ell(B + s * gap, 45 + by, w, 1.6), toe)
    # ears behind the head
    for s in (-1, 1):
        e = 3 if ear < 0 else -1 if ear > 0 else 0
        if ears == "punta":
            p.put(p.poly((X + s * 3, 11 + Y), (X + s * (9.5 + e), 0 + Y + max(e, 0)), (X + s * 13, 16 + Y)), d if mark == "mascara" else c, ol).flat(p.poly((X + s * 6.5, 10 + Y), (X + s * (9.3 + e), 4 + Y + max(e, 0)), (X + s * 11, 13 + Y)), l if mark == "husky" else mix(c, PINK, .5))
        elif ears == "murcielago":
            p.put(p.ell(X + s * (8.5 + e * .6), 8 + Y + max(e, 0), 3.8, 7.6, s * (14 + e * 6)), c, ol).flat(p.ell(X + s * (8.8 + e * .6), 9 + Y + max(e, 0), 2, 5, s * (14 + e * 6)), PINK)
        elif ears == "grande":
            p.put(p.poly((X + s * 2, 13 + Y), (X + s * (14 + e), 0 + Y + max(e, 0) * 2), (X + s * 14.5, 19 + Y)), c, ol).flat(p.poly((X + s * 6, 12 + Y), (X + s * (13 + e), 4 + Y + max(e, 0) * 2), (X + s * 13, 17 + Y)), PINK)
        elif ears == "semi":
            p.put(p.poly((X + s * 3, 11 + Y), (X + s * 8.5, 2 + Y + e), (X + s * 13, 14 + Y)), d, ol).put(p.poly((X + s * 7, 2.5 + Y + e), (X + s * 15, 8 + Y + e), (X + s * 9.5, 9 + Y + e)), d, ol)
    # head
    rx, ry = (12.6, 10.6) if tiny else (14, 10.8) if mark == "chato" else (13, 11) if not fz else (12.6, 10.6)
    head = fluff(p, X, 19 + Y, rx, ry, 2.4, 16) if mark in ("collie", "husky") else p.ell(X, 19 + Y, rx, ry, n=2.3)
    if k.get("short"): head = p.ell(X, 19 + Y, 12, 10.6, n=2.2)
    p.put(head, c, ol)
    if k.get("stripes"):
        for x in (-9, -5, 4, 8): p.flat(p.rect(round(X + x), 11 + Y + abs(x) * .4, 1, 5) & head, d)
    if mark == "parche":
        p.flat(p.ell(X + 6.5, 17 + Y, 5, 6) & p.ell(X, 19 + Y, rx - 1, ry - 1, n=2.3), mix(c, d, .75))
        p.flat(p.ell(X, 25 + Y, 7, 4.8) | p.ell(X, 12 + Y, 1.6, 7) & head, l)
    elif mark in ("collie", "beagle", "boxer"):
        p.flat((p.ell(X, 26 + Y, 7.4, 5.4) | p.poly((X - 1.2, 8 + Y), (X + 1.2, 8 + Y), (X + 4.5, 24 + Y), (X - 4.5, 24 + Y))) & head, l)
        if mark == "boxer": p.flat(p.ell(X, 24.5 + Y, 6.6, 4.4), d)
    elif mark == "husky":
        p.flat((p.ell(X - 6.3, 20.5 + Y, 5.6, 5.4) | p.ell(X + 6.3, 20.5 + Y, 5.6, 5.4) | p.ell(X, 26 + Y, 9.5, 5)) & head, l)
        p.flat(p.poly((X - 2.4, 9 + Y), (X + 2.4, 9 + Y), (X + .8, 20 + Y), (X - .8, 20 + Y)), d)
    elif mark == "mascara": p.flat((p.ell(X, 25.5 + Y, 7, 5.2) | p.ell(X, 11 + Y, 6, 3.4)) & head, d)
    elif mark == "fuego":
        p.flat(p.ell(X, 25.5 + Y, 6.6, 4.4), l).flat(p.ell(X, 23 + Y, 2.6, 3), c)
        p.flat(p.rect(round(X - 7.5), 13 + Y, 3, 1) | p.rect(round(X + 5.5), 13 + Y, 3, 1), l)
    elif mark == "chato": p.flat(p.ell(X - 3, 25.5 + Y, 4.6, 3.8) | p.ell(X + 3, 25.5 + Y, 4.6, 3.8), l if not k.get("stripes") else mix(c, l, .5))
    else: p.flat(p.ell(X, 25 + Y, 6.8, 4.6), l)
    # ears on top
    for s in (-1, 1):
        e = -4 if ear > 0 else 2 if ear < 0 else 0; o = -22 if ear > 0 else 0
        if ears == "caida":
            ec = c if mark == "beagle" else mix(d, rgb("6B3E20"), .0); p.put(p.ell(X + s * (rx + (1 if ear > 0 else 0)), 19.5 + Y + e, 3.7, 8.2 if mark != "liso" else 7, s * (-16 + o)), ec, ol)
        elif ears == "larga": p.put(p.ell(X + s * (12 + (2 if ear > 0 else 0)), 21.5 + Y + e, 4, 9.4, s * (-9 + o)), d, ol)
        elif ears == "rulos": p.put(fluff(p, X + s * 13, 21 + Y + e, 4, 6.4, 2.2, 9), d, ol)
    if curly: p.put(fluff(p, X, 9.5 + Y, 7.4, 4.4, 2.6, 10), c, ol)
    muzzle = d if mark in ("mascara", "boxer") else l
    dark = sum(muzzle) < 260
    ny = 23 if mark == "chato" else 22
    p.flat(p.ell(X, ny + Y, 2 if tiny else 2.8, 1.3 if tiny else 1.8), BLACK).dot(mix(BLACK, WHITE, .6), (X - 1, ny - 1 + Y))
    # dark faces need a light rim, or the eyes get lost
    if sum(c) < 330 and mark not in ("husky", "parche") and ey == "open":
        for x in (17 + hx, 30 + hx): p.flat(p.rect(x - 2, 15 + Y, 5, 7) | p.rect(x - 3, 16 + Y, 7, 5), mix(c, WHITE, .3))
    eyes(p, (17 + hx, 30 + hx), 18 + Y, ey, iris=rgb(k["iris"]) if "iris" in k else None)
    if dark and mo in ("smile", "flat", "chew", "sad", "wave"): p.ink = mix(muzzle, WHITE, .55)
    mouth(p, 24 + hx, 25 + Y, mo)
    if mo == "smile" and mark in ("chato", "boxer"): p.flat(p.rect(X - .5, 27 + Y, 2, 2), TONGUE)
    return (X, (6 if curly else 9) + Y), 23 + Y, rx - 4


def dog_side(p, k, c, d, l, ol, f):
    n = int(f[-1]); mark, ears = k.get("mark", "liso"), k.get("ears", "caida"); tiny, stub, fz, short = (k.get(x) for x in ("tiny", "stub", "fluffy", "short"))
    curly = ears == "rulos"; white = mark in ("collie", "husky", "beagle", "boxer"); leg = l if white else c
    earc = c if mark in ("beagle", "husky") or ears in ("murcielago", "grande") else d
    black = rgb("4A434C"); top = d if mark == "mascara" else black if mark == "beagle" else c
    def head(x, y, asleep):
        r = .88 if tiny else 1
        if ears in ("punta", "grande", "murcielago", "semi"):
            for dx, cc in ((3.5, mix(earc, BLACK, .15)), (-3, earc)):
                if asleep and dx > 0: continue
                if ears == "murcielago": p.put(p.ell(x + dx, y - 9, 2.8, 5.6, 6), cc, ol).flat(p.ell(x + dx + .4, y - 8.6, 1.3, 3.6, 6), PINK)
                else:
                    t = 14 if ears == "punta" else 15 if ears == "grande" else 12
                    p.put(p.poly((x + dx - 4, y - 5), (x + dx - (2 if ears != "grande" else 4), y - t), (x + dx + 3.5, y - 6)), cc, ol)
                    if ears == "semi": p.put(p.poly((x + dx - 3, y - 12), (x + dx + 4, y - 9), (x + dx, y - 7)), cc, ol, 0, 0)
        h = p.ell(x, y, 9 * r, 8.2 * r); p.put(h, c, ol)
        mz = d if mark in ("mascara", "boxer") else l
        if mark == "chato": p.put(p.ell(x + 6, y + 3.5, 4, 4), mz, None, .12, 0)
        else: p.put(p.ell(x + 6 * r, y + 3.5, (5.4 if short else 4.6) * r, 3.7 * r), mz, ol if not white else None, .12, 0)
        if mark == "parche": p.flat(p.ell(x + 5, y + 3.5, 3, 3), mz)
        if mark in ("collie", "beagle", "boxer"): p.flat(p.poly((x + 2, y - 8), (x + 5, y - 7), (x + 9, y + 2), (x + 5, y + 3)) & h, l)
        if mark == "husky": p.flat((p.ell(x + 3.5, y + 2, 5.4, 5) | p.ell(x, y + 6, 6, 3.4)) & h, l)
        if mark == "boxer": p.flat(p.ell(x + 7, y + 3.5, 3.4, 3), d)
        nx = x + (8.6 if mark == "chato" else 9.6 if not short else 10.4) * r; p.flat(p.ell(nx, y + 1.5, 1.8, 1.5), BLACK)
        if ears == "caida": p.put(p.ell(x - 5.5 * r, y + 1, 3.3, 7.2, 14 + (n % 2) * (0 if asleep else 12)), earc, ol)
        elif ears == "larga": p.put(p.ell(x - 5, y + 3, 3.6, 8.4, 8 + (n % 2) * (0 if asleep else 12)), earc, ol)
        elif curly: p.put(fluff(p, x - 5.5, y + 2, 3.4, 5.4, 2, 8), earc, ol).put(fluff(p, x + .5, y - 8, 5.6, 3.4, 2.2, 9), c, ol)
        if asleep: p.flat(p.rect(x - 1, y, 4, 1), BLACK if sum(c) > 330 or mark == "husky" else mix(c, WHITE, .6))
        else:
            if sum(c) < 330 and mark not in ("husky", "parche"): p.flat(p.rect(x, y - 4, 5, 5), mix(c, WHITE, .3))
            eyes(p, (int(x + 2),), int(y - 2), "open", small=True)
            m = BLACK if sum(mz) > 260 else mix(mz, WHITE, .5); p.dot(m, (x + 5 * r, y + 6), (x + 6 * r, y + 6), (x + 7 * r, y + 6))
            if n % 2: p.flat(p.rect(int(x + 5 * r), int(y + 7), 2, 2), TONGUE)
    if f.startswith("sleep"):
        b = n * .9; w = 11 if tiny else 14.5; cx = 34.5 - w
        if not stub: p.put(p.cap(cx - w + 3, 41, cx - w - 1, 44, 3 if fz else 2.2), c, ol)
        o = fluff(p, cx, 38.5 - b / 2, w - .5, 7 + b, 2.4, 16) if fz or curly else p.ell(cx, 38.5 - b / 2, w, 7.2 + b)
        p.put(o, c, ol)
        if k.get("saddle"): p.flat(p.ell(cx - 1, 34 - b, w * .75, 5) & o, top)
        p.put(p.cap(26, 44.5, 33, 44.5, 2.2), leg, ol); head(34.5, 37, True); return (33, 30)
    up = [0, -1, 0, -1][n]; s = [3.2, 0, -3.2, 0][n]; lift = [0, 2, 0, 2][n]
    cy = (36 if short else 35 if tiny else 32) + up; r = 1.7 if tiny else 2.3; back, fore = (9.5, 31) if short else (16, 29) if tiny else (13.5, 30)
    if short: s *= .6
    far = mix(leg, BLACK, .25)
    p.put(p.cap(back + 3, cy + 2, back + 3 - s, 45 - (lift if n == 3 else 0), r), far, ol, 0, 0).put(p.cap(fore + 3, cy + 2, fore + 3 + s, 45 - (lift if n == 1 else 0), r), far, ol, 0, 0)
    bx = back - 3.5; w = n % 2 * 2
    if stub: p.put(p.ell(bx - 1.5, cy - 3, 2, 2), c, ol)
    elif k.get("curl"): p.put(p.ell(bx, cy - 9, 4.6, 4.6), c, ol).put(p.ell(bx + 1, cy - 8.6, 2, 2), l, mix(c, ol, .4))
    elif curly: p.put(p.cap(bx, cy - 3, bx - 3, cy - 8, 1.3), c, ol, 0, 0).put(fluff(p, bx - 3 + w, cy - 10, 3, 3, 1.6, 7), c, ol)
    elif fz: p.put(p.cap(bx, cy - 2, bx - 6, cy - 5 + w, 3.2), c, ol)
    else:
        p.put(p.cap(bx, cy - 2, bx - 5 + w, cy - (5 if short else 10), 2.3 if not tiny else 1.6), d if mark in ("parche", "mascara") else c, ol)
        if mark == "beagle": p.flat(p.cap(bx - 4.6 + w, cy - 9, bx - 5 + w, cy - 10, 2.2), l)
    legs = ((back, s, n == 1), (fore, -s, n == 3))
    for x, dx, li in legs: p.put(p.cap(x, cy + 2, x + dx, 45 - (lift if li else 0), r), leg, ol)
    if curly:
        for x, dx, li in legs: p.put(fluff(p, x + dx, 44 - (lift if li else 0), 2.2, 1.7, 1.5, 6), c, ol)
    W, H2 = (17, 5.4) if short else (10.5, 5.6) if tiny else (13, 7.4) if stub else (13, 6.8)
    o = fluff(p, 21.5, cy, W, H2, 2.2, 16) if fz or curly else p.ell(21.5 if not tiny else 22.5, cy, W, H2, n=2.6); p.put(o, c, ol)
    if mark == "parche": p.flat(p.ell(16, cy - 2, 5, 3.6), mix(c, d, .75))
    if k.get("saddle"): p.flat(p.ell(20, cy - 4, W * .8, 5.6) & o, top)
    if white: p.flat(p.ell(30, cy + 3, 6, 6) & o, l).flat(p.ell(20, cy + 6, 11, 2.4) & o, l)
    if k.get("stripes"): [p.flat(p.rect(x, cy - 7, 1, 6) & o, d) for x in (12, 16, 20, 24)]
    for x, dx, li in legs: p.flat(p.cap(x, cy + 3, x + dx, 45 - (lift if li else 0) - 2, r - .3), leg)
    if mark == "fuego": [p.flat(p.cap(x + dx, 43 - (lift if li else 0), x + dx, 45 - (lift if li else 0), r - .3), l) for x, dx, li in legs]
    hy = cy - (12 if not short else 11) + (1 if tiny else 0); head(35, hy, False)
    return (34, hy - (11 if curly else 8))


def cat_front(p, k, c, d, l, ol, f):
    by, hx, hy, ey, mo, ear, tail = POSE[f]; wag = [0, 3, -2, 5][tail]; X, Y = 23.5 + hx, by + hy; B = 23.5
    fz, mark, bald = k.get("fluffy"), k.get("mark"), k.get("bald"); persa = fz and not k.get("tufts"); sia = mark == "siames"
    r = 3.6 if fz else 1.4 if bald else 2.1; tc = d if sia else c
    t = [(33, 44), (39, 42), (41 + wag / 2, 36), (39 + wag, 30)] if tail < 3 else [(33, 44), (38, 45 - r + 2), (42, 45 - r + 2), (44, 44 - r + 2)]
    for a, b in zip(t, t[1:]): p.put(p.cap(a[0], a[1] + by, b[0], b[1] + by, r), tc, ol, 0, 0)
    for a, b in zip(t, t[1:]): p.flat(p.cap(a[0], a[1] + by, b[0], b[1] + by, r), tc)
    if not bald and mark != "smoking": p.flat(p.cap(t[3][0], t[3][1] + by, t[2][0] * .3 + t[3][0] * .7, t[2][1] * .3 + t[3][1] * .7 + by, r), rgb("4A434C") if mark == "tricolor" else d)
    if mark == "smoking": p.flat(p.ell(t[3][0], t[3][1] + by, r, r), l)
    body = fluff(p, B, 37 + by, 10, 8.8, 2.4) if fz else p.ell(B, 37 + by, 8.2 if bald else 9.3, 9.2); p.put(body, c, ol)
    p.flat((fluff(p, B, 34 + by, 6.4, 6, 2, 11) if fz else p.ell(B, 36 + by, 4.5, 7)) & body, l)
    if mark == "tricolor": p.flat(p.ell(31, 35 + by, 5, 5) & body, d)
    if mark == "carey": p.flat((p.ell(16, 36 + by, 3, 4) | p.ell(29, 40 + by, 3, 3)) & body, d)
    leg = l if mark == "smoking" else d if sia else c
    for s in (-1, 1):
        p.put(p.ell(B + s * 8, 44 + by, 4.2, 2.5), leg, ol)
        p.put(p.cap(B + s * 3.5, 38 + by, B + s * 3.5, 44.3 + by, 2.3), c if sia else leg, ol).flat(p.ell(B + s * 3.5, 45 + by, 2.3, 1.4), d if sia else l)
        e = 3 if ear < 0 else 0; tip = 1.5 if not persa else 5; big = 3 if bald else 0
        p.put(p.poly((X + s * 3, 11 + Y), (X + s * (11 + e + big), tip - big * .4 + Y + e), (X + s * 14, 17 + Y)), d if sia or (mark == "tricolor" and s > 0) else c, ol)
        p.flat(p.poly((X + s * 6.5, 10 + Y), (X + s * (10.5 + e + big), tip + 3.5 - big * .4 + Y + e), (X + s * 12, 14 + Y)), PINK if not sia else mix(d, PINK, .4))
        if k.get("tufts"): p.dot(d, *[(X + s * (11 + e) + .5, i + Y + e) for i in (-1, 0, 1, 2)])
    head = fluff(p, X, 19.5 + Y, 13, 9.8, 2.6, 18) if fz else p.ell(X, 19 + Y, 12.6 if bald else 13.6, 10.4, n=2.2); p.put(head, c, ol)
    if k.get("stripes"):
        for dx, h in ((0, 5), (-4, 3.5), (4, 3.5)): p.flat(p.rect(int(X + dx), 9.5 + Y, 2, h), d)
        for s in (-1, 1): p.flat(p.rect(int(X + .5 + s * 12 - (2 if s < 0 else 0)), 18 + Y, 3, 1) | p.rect(int(X + .5 + s * 12 - (2 if s < 0 else 0)), 21 + Y, 3, 1), d)
    if bald: [p.flat(p.rect(X - 4, y + Y, 8, 1), d) for y in (11, 13)]
    if sia: p.flat(p.ell(X, 23 + Y, 7.6, 6.4) & head, mix(c, d, .55)).flat(p.ell(X, 24 + Y, 5.8, 4.8), d)
    if mark == "smoking": p.flat((p.ell(X, 26.5 + Y, 8, 5) | p.poly((X, 13 + Y), (X + 4.5, 25 + Y), (X - 4.5, 25 + Y))) & head, l)
    if mark == "tricolor": p.flat(p.ell(X + 9, 13 + Y, 7, 7) & head, d).flat(p.ell(X - 10, 12.5 + Y, 6, 5.4) & head, rgb("4A434C"))
    if mark == "carey": p.flat((p.ell(X + 7, 14 + Y, 5, 5) | p.ell(X - 9, 22 + Y, 3.4, 3) | p.ell(X - 2, 11 + Y, 2, 2)) & head, d)
    if not sia: p.flat(p.ell(X, 25 + Y, 5.5, 3.6), l)
    ny = 1 if not persa else 0
    p.flat(p.rect(23 + hx, 21 + ny + Y, 3, 1), rgb("E8657A") if not sia else BLACK).dot(rgb("E8657A") if not sia else BLACK, (24 + hx, 22 + ny + Y))
    w = mix(ol, WHITE, .25)
    if not bald:
        for s in (-1, 1): p.dot(w, *[(24 + hx + s * i - (0 if s > 0 else 1), 24 + Y + (1 if i > 14 else 0)) for i in range(12, 18)], *[(24 + hx + s * i - (0 if s > 0 else 1), 27 + Y) for i in range(11, 16)])
    if sum(c) < 300 and ey == "open":
        for x in (17 + hx, 30 + hx): p.flat(p.rect(x - 2, 16 + Y, 5, 7) | p.rect(x - 3, 17 + Y, 7, 5), mix(c, WHITE, .3))
    eyes(p, (17 + hx, 30 + hx), 19 + Y, ey, iris=rgb(k.get("iris", "8FD85A")))
    if sia: p.ink = mix(d, WHITE, .55)
    mouth(p, 24 + hx, 24 + Y, mo)
    return (X, 10 + Y), 24 + Y, 9.5


def cat_side(p, k, c, d, l, ol, f):
    n = int(f[-1]); fz, mark, bald = k.get("fluffy"), k.get("mark"), k.get("bald"); sia = mark == "siames"; persa = fz and not k.get("tufts")
    r = 3.4 if fz else 1.3 if bald else 1.9; tc = d if sia else c; black = rgb("4A434C"); leg = l if mark == "smoking" else d if sia else c
    def coat(o, x, y):
        if k.get("stripes"): [p.flat(p.rect(X, y - 8, 2, 6) & o, d) for X in (x - 9, x - 4, x + 1)]
        if mark == "tricolor": p.flat(p.ell(x - 6, y - 3, 5, 4) & o, d).flat(p.ell(x + 4, y - 4, 4, 3.4) & o, black)
        if mark == "carey": p.flat((p.ell(x - 6, y - 2, 4, 3) | p.ell(x + 4, y + 1, 3, 3)) & o, d)
        if mark == "smoking": p.flat(p.ell(x + 9, y + 4, 6, 4) & o, l)
    def head(x, y, asleep):
        ec = d if sia else c; t = -14 if not persa else -11; g = 2 if bald else 0
        p.put(p.poly((x - 7.5, y - 4.5), (x - 6 - g, y + t - g), (x, y - 8.5)), ec, ol).put(p.poly((x, y - 8.5), (x + 6 + g, y + t + 1 - g), (x + 7, y - 3.5)), d if mark == "tricolor" else ec, ol)
        if k.get("tufts"): p.dot(d, (x - 6, y - 15), (x - 6, y - 16), (x + 6, y - 14), (x + 6, y - 15))
        h = fluff(p, x, y, 8.4, 7.2, 2.2, 13) if fz else p.ell(x, y, 9, 7.8); p.put(h, c, ol)
        if sia: p.flat(p.ell(x + 4, y + 3, 5.4, 4.6) & h, d)
        else: p.flat(p.ell(x + 4.5, y + 3.5, 3.8, 2.6), l)
        if mark == "tricolor": p.flat(p.ell(x + 2, y - 5, 5, 3.4) & h, d)
        if mark == "carey": p.flat(p.ell(x - 3, y - 3, 3.4, 3) & h, d)
        if k.get("stripes"): p.flat(p.rect(x - 2, y - 7, 1, 3) | p.rect(x + 1, y - 7, 1, 3), d)
        p.dot(rgb("E8657A") if not sia else BLACK, (x + 7, y + 1.5), (x + 6, y + 1.5)); m = BLACK if not sia else mix(d, WHITE, .5); p.dot(m, (x + 5, y + 4.5), (x + 6, y + 4.5), (x + 4, y + 3.5))
        if asleep: p.flat(p.rect(x - 4, y, 4, 1) | p.rect(x + 4, y, 3, 1), BLACK if sum(c) > 300 else mix(c, WHITE, .6))
        else:
            if sum(c) < 300: p.flat(p.rect(x, y - 3.5, 5, 5), mix(c, WHITE, .3))
            eyes(p, (int(x + 2),), int(y - 1.5), "open", small=True)
    if f.startswith("sleep"):
        b = n * .9; o = fluff(p, 22, 38.5 - b / 2, 13.6, 7 + b, 2.4, 16) if fz else p.ell(22, 38.5 - b / 2, 14.5, 7.4 + b); p.put(o, c, ol); coat(o, 22, 39 - b)
        head(35.5, 37, True); p.put(p.cap(9, 42, 26, 45 - r / 2, r), tc, ol).flat(p.cap(24, 45 - r / 2, 26, 45 - r / 2, r), d if mark != "smoking" else l); return (33, 30)
    up = [0, -1, 0, -1][n]; s = [3.2, 0, -3.2, 0][n]; lift = [0, 2, 0, 2][n]; cy = 33 + up; back, fore = 13.5, 30; far = mix(leg, BLACK, .25)
    p.put(p.cap(back + 3, cy + 2, back + 3 - s, 45 - (lift if n == 3 else 0), 1.9), far, ol, 0, 0).put(p.cap(fore + 3, cy + 2, fore + 3 + s, 45 - (lift if n == 1 else 0), 1.9), far, ol, 0, 0)
    w = n % 2 * 2; p.put(p.cap(9, cy, 5, cy - 6, r), tc, ol, 0, 0).put(p.cap(5, cy - 6, 6 + w, cy - 13, r), tc, ol, 0, 0).flat(p.cap(9, cy, 5, cy - 6, r), tc).flat(p.cap(5.5, cy - 11, 6 + w, cy - 13, r), tc if bald else l if mark == "smoking" else d)
    legs = ((back, s, n == 1), (fore, -s, n == 3))
    for x, dx, li in legs: p.put(p.cap(x, cy + 2, x + dx, 45 - (lift if li else 0), 1.9), leg, ol)
    o = fluff(p, 21.5, cy, 12.6, 6.4, 2.2, 16) if fz else p.ell(21.5, cy, 13, 5.4 if bald else 6, n=2.4); p.put(o, c, ol); coat(o, 22, cy + 1)
    for x, dx, li in legs: p.flat(p.cap(x, cy + 3, x + dx, 45 - (lift if li else 0) - 2, 1.6), c if sia else leg)
    head(35, 22.5 + up, False); return (34.5, 15 + up)


def pony_front(p, k, c, d, l, ol, f):
    by, hx, hy, ey, mo, ear, tail = POSE[f]; wag = [0, 3, -2, 5][tail]; X, Y = 23.5 + hx, by + hy; B = 23.5; hoof = rgb("4A3D45")
    dd = mix(d, BLACK, .12); T = rgb("8A5636") if k.get("pinto") else d
    p.put(p.cap(31, 33 + by, 38 + wag, 36 + by, 2.8), T, ol, 0, 0).put(p.cap(38 + wag, 36 + by, 37 + wag * 1.5, 43 + by, 2.8), T, ol).flat(p.cap(32, 33 + by, 38 + wag, 36 + by, 2.2), T)
    for s in (-1, 1): p.put(p.cap(B + s * 7.5, 38 + by, B + s * 8, 43.5 + by, 2.4), mix(c, BLACK, .18), ol, 0, 0).flat(p.cap(B + s * 8, 44 + by, B + s * 8, 44 + by, 2.4) , hoof)
    body = p.ell(B, 34.5 + by, 10.5, 8); p.put(body, c, ol)
    if k.get("pinto"): p.flat((p.ell(17, 33 + by, 5, 5) | p.ell(31, 38 + by, 4, 4)) & body, d)
    if "dapple" in k: p.dot(rgb(k["dapple"]), *[(x, y + by) for x, y in ((16, 34), (17, 34), (30, 35), (31, 35), (18, 38), (29, 39), (20, 41), (32, 32))])
    for s in (-1, 1):
        p.put(p.cap(B + s * 4, 37 + by, B + s * 4, 43.5 + by, 2.7), c, ol).flat(p.rect(round(B + s * 4 - 2.5), 43 + by, 5, 4) & p.cap(B + s * 4, 37 + by, B + s * 4, 43.5 + by, 2.7), hoof)
        e = 3 if ear < 0 else -1 if ear > 0 else 0
        p.put(p.poly((X + s * 3, 9 + Y), (X + s * (8 + e), -1 + Y + max(e, 0)), (X + s * 10.5, 11 + Y)), c, ol).flat(p.poly((X + s * 5.5, 8 + Y), (X + s * (8 + e), 3 + Y + max(e, 0)), (X + s * 9, 9 + Y)), PINK)
    # mane down one side, head, muzzle, forelock
    p.put(fluff(p, X + 10, 18 + Y, 4.4, 10, 2.4, 10), T, ol)
    head = p.ell(X, 15.5 + Y, 11.5, 10, n=2.3); p.put(head, c, ol)
    if k.get("pinto"): p.flat(p.ell(X - 8, 14 + Y, 5, 6) & head, d)
    p.put(p.ell(X, 24 + Y, 8.6, 6, n=2.4), l, ol).flat(p.rect(X - 6, 18 + Y, 12, 2), c if not k.get("pinto") else l).flat(p.ell(X, 14 + Y, 1.6, 6), WHITE if sum(c) < 640 else l)
    p.dot(mix(l, BLACK, .65), *[(X + .5 + s * 4 - (1 if s < 0 else 0), 22 + Y + j) for s in (-1, 1) for j in (0, 1)])
    p.put(p.poly((X - 6, 5 + Y), (X + 5, 4 + Y), (X + 6, 9 + Y), (X + 3, 10 + Y), (X, 15 + Y), (X - 2, 11 + Y), (X - 5, 11 + Y)), T, ol)
    if sum(c) < 330 and ey == "open":
        for x in (16 + hx, 31 + hx): p.flat(p.rect(x - 2, 13 + Y, 5, 7) | p.rect(x - 3, 14 + Y, 7, 5), mix(c, WHITE, .28))
    eyes(p, (16 + hx, 31 + hx), 16 + Y, ey); mouth(p, 24 + hx, 25 + Y, mo)
    return (X, 6 + Y), 20 + Y, 9.5


def pony_side(p, k, c, d, l, ol, f):
    n = int(f[-1]); hoof = rgb("4A3D45"); T = d
    def head(x, y, asleep):
        p.put(p.poly((x - 3, y - 4), (x - 2, y - 11), (x + 2.5, y - 5)), c, ol).put(p.ell(x, y, 6.8, 6.4), c, ol).put(p.ell(x + 6.5, y + 3, 4.8, 4), l, ol).flat(p.ell(x + 3.5, y + 2, 3, 3), c)
        p.dot(mix(l, BLACK, .65), (x + 9, y + 2)); p.dot(BLACK, (x + 6, y + 5), (x + 7, y + 5), (x + 8, y + 5))
        if asleep: p.flat(p.rect(x, y, 4, 1), BLACK if sum(c) > 330 else mix(c, WHITE, .6))
        else:
            if sum(c) < 330: p.flat(p.rect(x - 1, y - 2.5, 5, 5), mix(c, WHITE, .28))
            eyes(p, (int(x + 1),), int(y - .5), "open", small=True)
        p.put(p.poly((x - 5, y - 6.5), (x + 3, y - 7), (x + 4, y - 3), (x, y - 3.5), (x - 4, y - 1)), T, ol)
    def coat(o, x, y):
        if k.get("pinto"): p.flat((p.ell(x - 6, y - 2, 5, 5) | p.ell(x + 5, y + 2, 4, 4)) & o, d)
        if "dapple" in k: p.dot(rgb(k["dapple"]), *[(x + a, y + b) for a, b in ((-8, -2), (-7, -2), (-3, 1), (2, -3), (3, -3), (6, 1), (-5, -4), (0, 3))])
    if f.startswith("sleep"):
        b = n * .9; p.put(p.cap(6, 38, 3, 44, 2.6), T, ol); o = p.ell(19, 38 - b / 2, 14.5, 7.6 + b); p.put(o, c, ol); coat(o, 19, 37)
        p.put(p.cap(12, 45, 18, 45, 1.8), c, ol).put(p.cap(24, 45, 31, 45, 1.8), c, ol).flat(p.cap(17, 45, 18, 45, 1.6) | p.cap(30, 45, 31, 45, 1.6), hoof)
        p.put(fluff(p, 28, 34, 4.4, 5.4, 2, 9), T, ol); head(34.5, 37, True); return (33, 30)
    up = [0, -1, 0, -1][n]; s = [3.4, 0, -3.4, 0][n]; lift = [0, 2, 0, 2][n]; cy = 29 + up; far = mix(c, BLACK, .22); back, fore = 12, 27.5
    def leg(x, dx, li, cc): y = 44.5 - (lift if li else 0); m = p.cap(x, cy + 3, x + dx, y, 2.2); p.put(m, cc, ol, .15, 0).flat(m & (p.y > y - 1.5), hoof)
    leg(back + 3, -s, n == 3, far); leg(fore + 3, s, n == 1, far)
    w = n % 2 * 2; p.put(p.cap(8, cy - 3, 4 - w / 2, cy + 2, 2.6), T, ol, 0, 0).put(p.cap(4 - w / 2, cy + 2, 4.5 - w, cy + 9, 2.4), T, ol).flat(p.cap(7, cy - 2.6, 4 - w / 2, cy + 2, 2), T)
    leg(back, s, n == 1, c); leg(fore, -s, n == 3, c)
    neck = p.cap(28, cy - 2, 33, 17 + up, 4.4); p.put(neck, c, ol, 0, 0); o = p.ell(19.5, cy, 12.6, 7.2, n=2.4); p.put(o, c, ol); coat(o, 20, cy); p.flat(p.cap(28, cy - 2, 32, 18 + up, 3.8), c)
    for x, dx in ((back, s), (fore, -s)): p.flat(p.cap(x, cy + 3, x + dx * .5, cy + 8, 1.8), c)
    m = p.cap(31, 9 + up, 25, cy - 5, 3) | p.ell(25 - w / 2, cy - 5, 3.4, 3.6); p.put(m, T, ol); head(36, 14.5 + up, False); return (35, 8 + up)


def cloud(p, k, c, d, glow, ol, f):
    """A storm that is still very small. Its horns glow when it is well."""
    asleep = f.startswith("sleep"); walking = f.startswith("walk"); n = int(f[-1]) if f[-1].isdigit() else 0
    by, hx, hy, ey, mo, ear, tail = POSE.get(f, (0, 0, 0, "open", "smile", 0, 0)); Y = by + hy * .6; X = 23.5; fx = hx * 1.5
    k2 = BLACK; foot = d
    if walking: Y = [0, -1, 0, -1][n]; fx = 5
    if asleep: Y = 6; ey, mo = "blink", None
    weak = f.startswith(("sad", "sick")) or asleep; orb = mix(glow, (90, 95, 110), .55) if weak else glow
    # feet
    for s in (-1, 1):
        st = ([2.5, 0, -2.5, 0][n] * s if walking else 0); li = 2 if walking and n == (1 if s > 0 else 3) else 0
        if not asleep: p.put(p.ell(X + s * 6 + st, 44.5 + by - li, 3.6, 2.4), foot, ol)
    # horns: thin, curling outwards, with a light at the tip
    for s in (-1, 1):
        a = (X + s * 6, 17 + Y); b = (X + s * 9, 10 + Y + (4 if weak else 0)); e = (X + s * (14 + (2 if ear < 0 else 0)), 8 + Y + (8 if weak else -1 if ear > 0 else 0))
        p.put(p.cap(*a, *b, 1.1), d, ol, 0, 0).put(p.cap(*b, *e, 1.1), d, ol, 0, 0).flat(p.cap(*a, *b, 1), d)
        p.put(p.ell(*e, 2.7, 2.7), orb, ol, .1, 0).dot(WHITE, (e[0] - 1, e[1] - 1))
    w = 1 if asleep and n else 0
    body = p.ell(X, 32 + Y, 15.5 + w, 10.5 - w * .6)
    for x, y, r in ((-12, 34, 6.6), (12, 34, 6.6), (-8, 26, 7.4), (7, 25, 8), (0, 22.5, 7.4), (-7, 38, 5.8), (7, 38, 5.8)): body |= p.ell(X + x * (1.1 if asleep else 1), y + Y - (w if y < 30 else 0), r, r)
    body &= p.y < 47; p.put(body, c, ol, .16, .3)
    p.flat(body & (p.y > 39 + Y + 1.3 * np.sin(p.x / 2.4)), mix(c, d, .6))
    for x, y, r in ((-8, 25, 4), (7, 24, 4.4)): p.flat((p.ell(X + x, y + Y, r, r) & ~p.ell(X + x + 1, y + 1.2 + Y, r, r)), mix(c, WHITE, .5))
    x0 = int(X + .5 + fx)
    eyes(p, (x0 - 7, x0 + 6), int(29 + Y), ey, iris=mix(orb, BLACK, .15))
    if mo: mouth(p, x0, int(32 + Y), mo)
    else: p.flat(p.rect(x0 - 1, 34 + Y, 3, 1), k2)
    for s in (-1, 1): p.flat(p.ell(x0 + s * 11 - .5, 33.5 + Y, 1.8, 1.2), mix(c, glow, .75) if not weak else mix(c, d, .5))
    if f in ("happy0", "happy1", "idle1"):
        for x, y in ((3, 22), (43, 26), (5, 34)) if f != "happy1" else ((5, 27), (42, 19), (44, 35)): p.dot(glow, (x, y + Y), (x - 1, y + Y), (x + 1, y + Y), (x, y - 1 + Y), (x, y + 1 + Y))
    return (X, 16 + Y), 33 + Y, 11


def capy_front(p, k, c, d, l, ol, f):
    by, hx, hy, ey, mo, ear, tail = POSE[f]; X, Y = 23.5 + hx, by + hy; fy = by  # feet go up with a jump
    p.put(p.ell(23.5, 37.5 + by, 14.5, 9, n=2.4), c, ol)
    for s in (-1, 1):
        p.put(p.ell(23.5 + s * 11, 44.5 + fy, 4.2, 2.4), d, ol)
        p.put(p.cap(23.5 + s * 5, 40 + by, 23.5 + s * 5, 44.4 + fy, 2.5), d, ol)
        e = 1.5 if ear < 0 else -1 if ear > 0 else 0
        p.put(p.ell(X + s * 9.5, 8.5 + Y + e, 2.8, 2.8), d, ol)
    p.put(p.ell(X, 20 + Y, 12.6, 12.4, n=3.2), c, ol)
    p.put(p.ell(X, 26 + Y, 9.6, 6.6, n=2.8), l, None, .15, .25)
    p.flat(p.ell(X, 22.3 + Y, 5.6, 2.6, n=2.6), mix(d, BLACK, .35))
    p.dot(BLACK, *[(23.5 + hx + s * (3 + i) - .5 + (0), 22 + Y + j) for s in (-1, 1) for i in (0, .9) for j in (0, 1)])
    # calm eyes: half closed even when wide awake
    if ey == "open":
        for x in (14 + hx, 33 + hx): p.flat(p.rect(x - 1, 16 + Y, 4, 3), BLACK).flat(p.rect(x - 1, 15 + Y, 4, 1), d).dot(WHITE, (x, 16 + Y))
    else: eyes(p, (15 + hx, 32 + hx), 16 + Y, ey)
    mouth(p, 24 + hx, 27 + Y, mo); hat = (X, 8 + Y)
    return hat, 20 + Y, 10.5


def capy_side(p, k, c, d, l, ol, f):
    n = int(f[-1])
    if f.startswith("sleep"):
        b = n * .9
        p.put(p.ell(20, 37.5 - b / 2, 16.5, 8.2 + b, n=2.5), c, ol)
        p.put(p.cap(10, 45, 14, 45, 1.8), d, ol).put(p.cap(24, 45, 29, 45, 1.8), d, ol)
        p.put(p.ell(29, 30, 2.4, 2.4), d, ol).put(p.ell(35.5, 37.5, 9.8, 7.2, n=3), c, ol)
        p.put(p.ell(40.5, 39.5, 4.6, 4.8, n=2.8), l, None, .15, 0).flat(p.rect(43, 36, 2, 2), mix(d, BLACK, .4))
        p.flat(p.rect(32, 36, 4, 1), BLACK)
        return (33, 30)
    up = [0, -1, 0, -1][n]; s = [3.2, 0, -3.2, 0][n]; lift = [0, 2, 0, 2][n]; cy = 33 + up; r = 2.3; back, fore = 13.5, 30; far = mix(d, BLACK, .25)
    p.put(p.cap(back + 3, cy + 2, back + 3 - s, 45 - (lift if n == 3 else 0), r), far, ol, 0, 0).put(p.cap(fore + 3, cy + 2, fore + 3 + s, 45 - (lift if n == 1 else 0), r), far, ol, 0, 0)
    legs = ((back, s, n == 1), (fore, -s, n == 3))
    for x, dx, li in legs: p.put(p.cap(x, cy + 2, x + dx, 45 - (lift if li else 0), r), d, ol)
    p.put(p.ell(21.5, cy, 15, 8.4, n=2.6), c, ol)
    for x, dx, li in legs: p.flat(p.cap(x, cy + 3, x + dx, 45 - (lift if li else 0) - 2, r - .3), d)
    p.put(p.ell(29, 14 + up, 2.6, 2.6), d, ol).put(p.ell(35, 22.5 + up, 10.4, 8.6, n=3.2), c, ol)
    p.put(p.ell(41, 24.5 + up, 4.4, 6, n=3), l, None, .12, .2).flat(p.rect(43, 19 + up, 3, 3), mix(d, BLACK, .4)); p.dot(BLACK, (41, 28 + up), (42, 28 + up), (43, 28 + up))
    p.flat(p.rect(33, 18 + up, 4, 3), BLACK).flat(p.rect(33, 17 + up, 4, 1), d).dot(WHITE, (34, 18 + up))
    return (33, 14 + up)


DRAW = {"perro": (dog_front, dog_side), "gato": (cat_front, cat_side), "carpincho": (capy_front, capy_side), "pony": (pony_front, pony_side), "nubarron": (cloud, cloud)}


# The three ages: letter of the file, then how big the head, the body and the body's width are.
STAGES = {"bebe": ("b", .86, .56, .74), "joven": ("j", .93, .8, .86), "grande": ("", 1, 1, 1)}


def grow(p, sp, f, stage):
    _, a, b, w = STAGES[stage]
    if a == 1: return p
    if sp == "pez":
        s = (a + b) / 2; return p.warp(lambda x, y: (24 + (x - 24) / s, 24 + (y - 24) / s), lambda x, y: (24 + (x - 24) * s, 24 + (y - 24) * s))
    side = f[:4] in ("walk", "slee") and sp != "nubarron"
    # short legs under everything else; seen from the front, a small body under a big head
    low = (0 if f[:4] == "slee" else 15 if sp == "pony" else 9) if side else 18
    a2 = a - .04 if side else a
    ys = lambda y: np.where(47 - y < low * b, 47 - (47 - y) / b, 47 - low - (47 - y - low * b) / a2)
    yf = lambda y: 47 - ((47 - y) * b if 47 - y < low else low * b + (47 - y - low) * a2)
    if side:  # the neck stays put and the back is shorter
        c = 25; q = b + .08; move = (c - 4) * (1 - q) / 2 - (45 - c) * (1 - a) / 2
        return p.warp(lambda x, y: (np.where(x + move < c, c + (x + move - c) / q, c + (x + move - c) / a), ys(y)),
                      lambda x, y: (c + (x - c) * (q if x < c else a) - move, yf(y)))
    wide = lambda y: w + (a - w) * np.clip((47 - y - 12) / 8, 0, 1)
    def back(x, y): v = ys(y); return 23.5 + (x - 23.5) / wide(v), v
    return p.warp(back, lambda x, y: (23.5 + (x - 23.5) * float(wide(y)), yf(y)))


def paw(p, sp, k, c, d, l, ol, n):
    """One leg up, saying hello."""
    leg, tip, r = c, l, 2.6
    if sp == "perro":
        if k.get("mark") in ("collie", "husky", "beagle", "boxer"): leg = l
        if k.get("mark") == "mascara": tip = c
        if k.get("tiny"): r = 2
    elif sp == "gato": leg = l if k.get("mark") == "smoking" else d if k.get("mark") == "siames" else c; tip = d if k.get("mark") == "siames" else l; r = 2.3
    elif sp == "carpincho": leg = tip = d
    elif sp == "pony": tip = rgb("4A3D45")
    elif sp == "nubarron": leg = tip = d
    x, y = (8, 29) if n == 0 else (6, 33)  # on the side without the tail
    p.put(p.cap(16, 38, x, y, r), leg, ol).flat(p.ell(x, y - .6, r - .2, r - .7), tip)


def draw(sp, k, f, stage="grande"):
    """A frame of a pet, and the point where a hat goes."""
    p = grow(Pic(48, 48), sp, f, stage)
    if sp == "pez": p, hat = fish(p, k["col"], f if f[:3] != "paw" else "happy" + f[-1])
    else:
        c, d, l = map(rgb, k["col"]); ol = mix(mix(c, d, .5), (20, 10, 30), .72)
        if f[:4] in ("walk", "slee"): hat = DRAW[sp][1](p, k, c, d, l, ol, f)[-2:] if sp != "nubarron" else cloud(p, k, c, d, l, ol, f)[0]
        else:
            hat, cheek, dx = DRAW[sp][0](p, k, c, d, l, ol, f)
            if POSE[f][3] in ("happy", "open") and f != "eat0" and sp != "nubarron":
                at = [(round(23.5 + POSE[f][1] + s * dx - .5), cheek) for s in (-1, 1)]
                if p.fwd: at = [tuple(map(round, p.fwd(*q))) for q in at]
                undo = p.real(); [p.flat(p.rect(x, y, 2, 1), PINK) for x, y in at]; undo()
            if f[:3] == "paw": paw(p, sp, k, c, d, l, ol, int(f[-1]))
            if f.startswith("sick"): p.tint(rgb("8FBF7A"), .28)
    return p, p.fwd(*hat) if p.fwd else hat


def fish(p, col, f):
    c, w, t = map(rgb, col); ol = mix(c, (20, 10, 40), .68)
    n = int(f[-1]) if f[-1].isdigit() else 0; k = f.rstrip("0123")
    y = 24 + {"happy": -3 * n, "sad": 5 + n, "sleep": 12 + n * .5, "sick": 4 + n * 2, "idle": [0, 1, 0][min(n, 2)], "walk": 0}.get(k, 0)
    sw = {"idle": [-2, 2, -1][min(n, 2)], "walk": [-4, 0, 4, 0][n], "happy": [-4, 4][min(n, 1)], "sad": 1, "sick": 2, "eat": [-1, 1][min(n, 1)], "no": [-3, 3][min(n, 1)]}.get(k, 0)
    lo = {"sad": 3, "sick": 4, "sleep": 3}.get(k, 0)
    # tail, back fin, belly fin, body
    p.put(p.poly((14, y), (3, y - 9 + sw + lo), (6.5, y + sw / 2 + lo), (3, y + 9 + sw + lo), (14, y + 2)), t, ol)
    p.put(p.poly((15, y - 7), (20, y - 15 + lo), (30, y - 13 + lo), (33, y - 7)), t, ol).put(p.poly((21, y + 8), (18, y + 14), (27, y + 9)), t, ol)
    body = p.ell(25.5, y, 14, 10, n=2.2); p.put(body, c, ol)
    inn = p.ell(25.5, y, 13.2, 9.2, n=2.2)
    p.flat(p.ell(25.5, y + 8, 11, 5) & inn, mix(c, WHITE, .35))
    for x in (15, 24): p.flat(p.ell(x, y, 2.3, 12) & inn, w)
    ey = {"idle": "blink" if n == 2 else "open", "happy": "happy", "sad": "sad", "eat": "open" if n == 0 else "happy", "sleep": "blink", "sick": "sick", "no": "blink", "yawn": "blink"}.get(k, "open")
    eyes(p, (32,), int(y - 2), ey)
    if ey == "sad": p.dot(rgb("BFE6FF"), (34, int(y + 3)))
    mx, my = 37, int(y + 3)
    if k in ("happy", "yawn") or f == "eat0":
        r = 2.6 if k == "yawn" else 2; p.flat(p.ell(mx, my, r, r), BLACK).flat(p.ell(mx, my, r - 1, r - 1), TONGUE)
    elif k in ("sad", "sick"): p.dot(BLACK, (mx - 1, my + 1), (mx, my), (mx + 1, my))
    else: p.dot(BLACK, (mx - 2, my), (mx - 1, my + 1), (mx, my + 1), (mx + 1, my))
    if ey in ("open", "happy"): p.flat(p.rect(29, my, 2, 1), PINK)
    q = {"walk": sw / 2}.get(k, sw / 3)
    p.put(p.poly((25, y + 1), (18, y + 2 + q), (19, y + 7 + q), (26, y + 5)), t, ol)
    if k == "sick": p.tint(rgb("8FBF7A"), .3)
    return p, (28, y - 9 + (2 if k in ("sad", "sick") else 0))


def sheets():
    anchors, names = [], []
    for sp, looks in LOOKS.items():
        for i, k in enumerate(looks):
            names.append(f"{sp}|{k['breed']}|{k['color']}")
            for stage, (letter, *_) in STAGES.items():
                sh = Image.new("RGBA", (480, 144))
                for j, f in enumerate(FRAMES):
                    p, hat = draw(sp, k, f, stage)
                    sh.paste(p.img(), (j % 10 * 48, j // 10 * 48)); anchors.append(f"{sp}{i}{letter} {f} {round(float(hat[0]))} {round(float(hat[1]))}")
                sh.save(f"{OUT}/{sp}{i}{letter}.png")
    open(f"{OUT}/anclas.txt", "w").write("\n".join(anchors) + "\n")
    open(f"{OUT}/razas.txt", "w").write("\n".join(names) + "\n")


# ------------------------------------------------------------------------------ objetos

def things():
    """Small drawings, 16x16 each: icons for the buttons, then objects of the scene."""
    O = (50, 36, 56); R = {}
    def new(n): R[n] = Pic(16, 16); return R[n]
    p = new("comer"); p.put(p.ell(7.5, 6, 5, 3), rgb("B5733C"), O).put(p.poly((1, 7), (15, 7), (12, 14), (3, 14)), rgb("E8483F"), O).flat(p.rect(5, 10, 6, 1), WHITE).dot(rgb("7A4520"), (5, 5), (8, 4), (10, 6), (7, 6))
    p = new("jugar"); p.put(p.ell(7.5, 7.5, 6.3, 6.3), rgb("F2C230"), O).flat(p.ell(0, 7.5, 4, 6) & p.ell(7.5, 7.5, 6, 6) | p.ell(15, 7.5, 4, 6) & p.ell(7.5, 7.5, 6, 6), WHITE).put(p.ell(7.5, 7.5, 1.6, 1.6), rgb("E8483F"), None, 0, 0)
    p = new("ovillo"); p.put(p.ell(7.5, 7, 6, 6), rgb("E85A9A"), O).dot(rgb("FFC0DC"), *[(3 + i, 9 - i) for i in range(6)], *[(5 + i, 11 - i) for i in range(6)], *[(8 + i // 2, 3 + i) for i in range(4)]).dot(O, (12, 12), (13, 13), (14, 13), (15, 14)).dot(rgb("E85A9A"), (12, 13), (13, 14), (14, 14))
    p = new("banar"); p.put(p.poly((1, 7), (15, 7), (13, 13), (3, 13)), rgb("4FA8E8"), O)
    for x, y, r in ((4, 5, 2.3), (8, 4, 2.8), (12, 5, 2)): p.put(p.ell(x, y, r, r), rgb("F2FAFF"), O, .1, 0)
    p.dot(O, (4, 14), (12, 14))
    p = new("limpiar"); p.put(p.cap(12, 2, 7, 8, 1.1), rgb("D9A05B"), O, 0, 0).put(p.poly((4, 6), (10, 11), (6, 15), (0, 10)), rgb("F2C230"), O).dot(rgb("B5822A"), (4, 10), (5, 11), (6, 12), (3, 11), (4, 12))
    p = new("agua"); p.put(p.poly((7.5, 0), (13, 8), (12, 13), (7.5, 15), (3, 13), (2, 8)), rgb("4FB4F2"), O).dot(WHITE, (5, 8), (5, 9), (5, 10), (6, 11))
    p = new("pasear"); p.put(p.ell(4.5, 5, 3.4, 3.4), rgb("E8483F"), O).flat(p.ell(4.5, 5, 1.4, 1.4), O); p.put(p.cap(7, 7, 13, 13, 1.1), rgb("E8483F"), O, 0, 0).put(p.ell(12.5, 12.5, 2, 2), rgb("D8DCE8"), O)
    p = new("mimos"); p.put(p.ell(4.6, 5, 3.6, 3.4) | p.ell(10.6, 5, 3.6, 3.4) | p.poly((.9, 6), (14.3, 6), (7.6, 14)), rgb("F0506E"), O).dot(WHITE, (3, 4), (4, 3), (3, 5))
    p = new("dormir"); p.put(p.ell(7, 8, 6, 6) & ~p.ell(10, 5.5, 5, 5), rgb("FFE27A"), O).text(9, 1, ["####", "  # ", " #  ", "####"], {"#": rgb("7A6BC0")})
    p = new("despertar"); p.flat(p.rect(7, 0, 2, 16) | p.rect(0, 7, 16, 2) | p.cap(2, 2, 13, 13, .9) | p.cap(13, 2, 2, 13, .9), rgb("FFB02E")).put(p.ell(7.5, 7.5, 4, 4), rgb("FFE27A"), O)
    p = new("curar"); p.put(p.rect(2, 5, 12, 9), WHITE, O, .12, 0).put(p.rect(5, 2, 6, 2), rgb("B8BCCB"), O, 0, 0).flat(p.rect(7, 6, 2, 7) | p.rect(4.5, 8.5, 7, 2), rgb("E8483F"))
    p = new("burbujas"); p.put(p.ell(9, 6, 5.5, 5.5), rgb("8FD6F7"), O, .15, 0).put(p.ell(3.5, 12, 2.6, 2.6), rgb("8FD6F7"), O, .15, 0).flat(p.rect(6, 3, 3, 1) | p.rect(6, 3, 1, 3), WHITE).dot(WHITE, (3, 11))
    p = new("frasco"); p.put(p.rect(3, 5, 10, 10), rgb("F2FAFF"), O, .12, 0).put(p.rect(4, 1, 8, 3), rgb("3A97D8"), O).flat(p.rect(3, 9, 10, 6), rgb("FFB347")).dot(rgb("E8483F"), (4, 10), (7, 11), (10, 10), (5, 13), (9, 13), (12, 12))
    p = new("manzana"); p.put(p.ell(5.4, 9, 4, 4.8) | p.ell(9.6, 9, 4, 4.8), rgb("E8483F"), O).put(p.ell(10.5, 2.6, 2.6, 1.3, -25), rgb("5DB54A"), O, 0, 0).flat(p.rect(7, 2, 1, 3), O).dot(WHITE, (4, 7), (4, 8))
    p = new("pila"); p.put(p.rect(6, 1, 4, 2), rgb("D8DCE8"), O, 0, 0).put(p.rect(4, 3, 8, 12), rgb("3E4A66"), O).flat(p.rect(4, 3, 8, 4), rgb("5FE6F0")).flat(p.rect(7, 9, 2, 4) | p.rect(6, 10, 4, 2), WHITE)
    p = new("menu"); [p.flat(p.rect(2, y, 12, 2), WHITE) for y in (3, 7, 11)]
    p = new("mas"); p.flat(p.rect(7, 2, 2, 12) | p.rect(2, 7, 12, 2), WHITE)
    # scene
    p = new("corazon"); p.a[:] = R["mimos"].a
    p = new("caca"); p.put(p.ell(7.5, 12.5, 6, 2.4), rgb("8A5A32"), O).put(p.ell(7.5, 9.5, 4.3, 2), rgb("8A5A32"), O).put(p.ell(8, 6.5, 2.4, 1.8), rgb("8A5A32"), O).dot(rgb("B98654"), (5, 9), (4, 12), (7, 6)).dot(rgb("8A5A32"), (9, 4))
    p = new("zzz"); p.text(1, 9, ["####", "  # ", " #  ", "####"], {"#": WHITE}).text(7, 2, ["#####", "   # ", "  #  ", " #   ", "#####"], {"#": WHITE}); p.put(p.a[..., 3] > 0, WHITE, rgb("4A4380"), 0, 0)
    p = new("burbuja"); p.flat(p.ell(7.5, 7.5, 5, 5) & ~p.ell(7.5, 7.5, 4, 4), rgb("DDF4FF")).dot(WHITE, (5, 5), (6, 5), (5, 6))
    p = new("burbujita"); p.flat(p.ell(7.5, 7.5, 2.4, 2.4) & ~p.ell(7.5, 7.5, 1.4, 1.4), rgb("DDF4FF"))
    p = new("espuma"); [p.put(p.ell(x, y, r, r), rgb("F4FBFF"), rgb("A8CDE8"), .12, 0) for x, y, r in ((4, 10, 3), (11, 11, 3), (8, 7, 3.6), (8, 12, 2.6))]
    p = new("suciedad"); p.flat(p.ell(4, 5, 2.5, 1.7) | p.ell(11, 10, 3, 1.9) | p.ell(6, 12, 1.4, 1), rgb("6E5A3A"))
    p = new("mosca"); p.dot(BLACK, (7, 8), (8, 8), (7, 7)).dot((210, 225, 240), (6, 6), (9, 7), (9, 6))
    p = new("nota"); p.flat(p.ell(4.5, 12, 2.6, 2) | p.rect(6, 3, 1, 9) | p.poly((6, 3), (12, 5), (12, 8), (6, 6)), WHITE)
    p = new("brillo"); p.flat(p.rect(7, 3, 1, 9) | p.rect(3, 7, 9, 1) | p.rect(6, 6, 3, 3), rgb("FFF6B0")).dot(WHITE, (7, 7))
    p = new("gota"); p.put(p.poly((7.5, 3), (11, 9), (7.5, 12), (4, 9)), rgb("7CC8FF"), O, .1, .3)
    p = new("palito"); p.put(p.cap(3, 12, 12, 4, 1.4), rgb("9A6636"), O).put(p.cap(8, 7, 7, 3, .9), rgb("9A6636"), O, 0, 0)
    p = new("flor"); [p.put(p.ell(7.5 + 3.4 * math.cos(a), 6 + 3.4 * math.sin(a), 2, 2), WHITE, O, .1, 0) for a in [i * math.pi * 2 / 5 for i in range(5)]]; p.flat(p.ell(7.5, 6, 1.8, 1.8), rgb("FFC93C")).flat(p.rect(7, 11, 1, 5), rgb("4B9A3C"))
    p = new("piedrita"); p.put(p.ell(7.5, 10, 5, 3.6), rgb("9AA6C8"), O).dot(WHITE, (5, 8), (6, 8))
    p = new("plato"); p.put(p.poly((1, 9), (15, 9), (13, 14), (3, 14)), rgb("E8483F"), O).flat(p.rect(4, 11, 7, 1), WHITE)
    p = new("platolleno"); p.put(p.ell(7.5, 8.5, 5.4, 2.8), rgb("B5733C"), O).dot(rgb("7A4520"), (5, 7), (8, 6), (10, 8)).put(p.poly((1, 9), (15, 9), (13, 14), (3, 14)), rgb("E8483F"), O).flat(p.rect(4, 11, 7, 1), WHITE)
    p = new("pasto"); [p.put(p.cap(7.5 + dx * .7, 14, 7.5 + dx * 1.1, 14 - h, .8), rgb(c), rgb("2C5A2C"), 0, 0) for dx, h, c in ((-6, 6, "5DB54A"), (6, 7, "5DB54A"), (-2, 10, "7CCB5A"), (3, 11, "7CCB5A"), (0, 7, "5DB54A"))]
    p = new("escamas"); p.dot(rgb("FFB347"), (3, 3), (10, 5), (6, 8), (12, 10), (2, 11), (8, 13)).dot(rgb("E8483F"), (4, 3), (11, 5), (6, 9), (12, 11), (9, 13), (13, 2))
    p = new("jarabe"); p.put(p.rect(4, 6, 8, 9), rgb("C04A8A"), O).put(p.rect(6, 2, 4, 3), WHITE, O, .1, 0).flat(p.rect(5, 9, 6, 3), WHITE).flat(p.rect(7, 9, 2, 3) | p.rect(6, 10, 4, 1), rgb("E8483F"))
    # hats: the middle of the bottom edge sits on the head
    p = new("mono"); p.put(p.poly((1, 6), (7, 10), (1, 15)), rgb("F0506E"), O).put(p.poly((14.5, 6), (8, 10), (14.5, 15)), rgb("F0506E"), O).put(p.ell(7.5, 10.5, 1.9, 1.9), rgb("FF8FA5"), O, 0, 0)
    p = new("mandarina"); p.put(p.ell(7.5, 11, 5, 4.3), rgb("FF9A2E"), O).dot(rgb("4B9A3C"), (7, 6), (8, 6), (9, 5), (10, 5), (9, 6)).dot(WHITE, (5, 9), (5, 10))
    p = new("cumple"); p.put(p.poly((7.5, 1), (13, 15), (2, 15)), rgb("4FA8E8"), O).dot(rgb("FFE27A"), (7, 6), (5, 11), (9, 9), (7, 12), (10, 13), (4, 14)).put(p.ell(7.5, 2, 1.7, 1.7), rgb("F0506E"), O, 0, 0)
    p = new("corona"); p.put(p.poly((1, 15), (1, 5.5), (4.5, 10), (7.5, 4), (10.5, 10), (14, 5.5), (14, 15)), rgb("FFCB3D"), O).dot(rgb("E8483F"), (7, 12), (8, 12)).dot(rgb("4FA8E8"), (4, 13), (11, 13))
    p = new("navidad"); p.put(p.poly((2, 12), (5, 4), (11, 3), (14.5, 8), (12.4, 8.5), (13, 12)), rgb("E03A3A"), O).put(p.cap(2, 13.5, 13, 13.5, 1.6), WHITE, O, .1, 0).put(p.ell(14, 9, 1.7, 1.7), WHITE, O, .1, 0)
    # what turns up on a walk
    p = new("hoja"); p.put(p.ell(8, 7, 3.6, 6.4, 40), rgb("E8823C"), O).dot(rgb("A84E22"), *[(4 + i, 11 - i) for i in range(8)], (3, 12), (2, 13))
    p = new("pluma"); p.put(p.ell(8.5, 6.5, 2.8, 6.8, 38), rgb("6CB8F0"), O).dot(WHITE, *[(4 + i, 12 - i) for i in range(9)]).dot(O, (3, 13), (2, 14))
    p = new("huesito"); p.put(p.cap(5, 10, 10, 5, 1.5) | p.ell(3, 10.5, 2.2, 2) | p.ell(5, 12.5, 2, 2.2) | p.ell(10, 3, 2, 2.2) | p.ell(12.3, 5, 2.2, 2), rgb("FFF4DC"), O)
    p = new("caracol"); p.put(p.cap(2, 13, 13, 13, 1.4) | p.cap(13, 12, 13, 8, 1), rgb("E8C48C"), O, .1, 0).put(p.ell(7, 8.5, 4.8, 4.6), rgb("C0688A"), O).flat(p.ell(7, 8.5, 3, 2.8) & ~p.ell(7.4, 8.8, 1.8, 1.7), rgb("F2B8CC"))
    p = new("trebol"); [p.put(p.ell(7.5 + dx, 6 + dy, 2.8, 2.8), rgb("4FB457"), O, .15, .2) for dx, dy in ((-3, -1.5), (3, -1.5), (-3, 3), (3, 3))]; p.flat(p.ell(7.5, 6.6, 2.4, 2.4), rgb("4FB457")).dot(rgb("2F7A3C"), (8, 11), (8, 12), (9, 13), (9, 14))
    p = new("llave"); p.put(p.ell(4.6, 4.6, 3.4, 3.4) & ~p.ell(4.6, 4.6, 1.4, 1.4), rgb("E9B83C"), O).put(p.cap(7.4, 7.4, 13, 13, .9) | p.rect(11, 9, 2, 2) | p.rect(13, 11, 2, 2), rgb("E9B83C"), O, 0, 0)
    p = new("boton"); p.put(p.ell(7.5, 7.5, 5.6, 5.6), rgb("8E6BE0"), O).flat(p.ell(7.5, 7.5, 4, 4) & ~p.ell(7.5, 7.5, 3, 3), rgb("6B4BB8")).dot(O, (6, 6), (9, 6), (6, 9), (9, 9))
    p = new("bolita"); p.put(p.ell(7.5, 8, 5.2, 5.2), rgb("5FD0C0"), O).flat(p.ell(8, 8.5, 1.6, 4.2, 30), rgb("F0506E")).dot(WHITE, (5, 5), (4, 6), (5, 6))
    p = new("estrella"); p.put(p.poly(*[(7.5 + (7.4 if i % 2 == 0 else 3.3) * math.sin(i * math.pi / 5), 8 - (7.4 if i % 2 == 0 else 3.3) * math.cos(i * math.pi / 5)) for i in range(10)]), rgb("FFD84A"), O)
    p = new("torta"); p.put(p.rect(2, 8, 12, 7), rgb("F6D9A8"), O, .15, 0).flat(p.rect(2, 8, 12, 2) | p.rect(4, 10, 2, 1) | p.rect(9, 10, 2, 2), rgb("F78FB0")).flat(p.rect(2, 12, 12, 1), rgb("C0688A")).flat(p.rect(7, 4, 2, 4), rgb("6CB8F0")).dot(rgb("FFB02E"), (7, 2), (8, 2), (7, 3), (8, 3)).dot(rgb("FFF6B0"), (8, 3))
    p = new("candado"); p.put(p.ell(7.5, 6, 4, 4.4) & ~p.ell(7.5, 6, 2.2, 2.8), rgb("B8BCCB"), O, 0, 0).put(p.rect(2, 7, 11, 8), rgb("E9B83C"), O).flat(p.rect(7, 10, 2, 3), O)
    im = Image.new("RGBA", (16 * 8, 16 * ((len(R) + 7) // 8)))
    for i, (n, q) in enumerate(R.items()): im.paste(q.img(), (i % 8 * 16, i // 8 * 16))
    im.save(f"{OUT}/cosas.png"); open(f"{OUT}/cosas.txt", "w").write("\n".join(R) + "\n")


# ------------------------------------------------------------------------------ adornos

def decor():
    """Things for the home. Rugs lie under the pet, garlands hang and repeat sideways, the rest stands on the floor."""
    O = (50, 36, 56)
    def rug(n, c, edge, paint):
        p = Pic(94, 20); m = p.ell(46.5, 9.5, 45, 8.6); p.put(m, rgb(c), rgb(edge), .1, 0); paint(p, p.ell(46.5, 9.5, 43, 7.4)); p.img().save(f"{OUT}/deco_{n}.png")
    rug("rayas", "FFF4DC", "7A4A5A", lambda p, m: [p.flat(m & (p.x > x) & (p.x <= x + 6), rgb(c)) for x, c in zip(range(1, 92, 12), ["E8705A", "F2C230", "5DB54A", "4FA8E8"] * 2)])
    rug("corazones", "F78FB0", "9A3A60", lambda p, m: [p.flat(m & (p.ell(x - 1.6, y - .6, 2, 1.7) | p.ell(x + 1.6, y - .6, 2, 1.7) | p.poly((x - 3.8, y), (x + 3.8, y), (x, y + 3.6))), WHITE) for x, y in ((14, 9), (30, 5), (30, 13), (46, 9), (62, 5), (62, 13), (78, 9))])
    rug("cielo", "3B3F86", "1E1F4C", lambda p, m: p.dot(rgb("FFE27A"), *[(x + a, y + b) for x, y in ((14, 8), (27, 13), (36, 5), (56, 13), (66, 5), (79, 10)) for a, b in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1))]).flat(p.ell(46, 9, 5, 4) & ~p.ell(48.5, 8, 4.4, 3.5), rgb("FFF3C4")))
    rug("hojas", "7CC25A", "3E7A3A", lambda p, m: [p.flat(m & p.ell(x, y, 5, 1.7, r), rgb(c)) for x, y, r, c in ((13, 9, 20, "4B9A3C"), (25, 6, -20, "A9E07A"), (30, 13, 15, "4B9A3C"), (44, 6, 10, "A9E07A"), (50, 13, -15, "4B9A3C"), (62, 6, 25, "A9E07A"), (68, 12, -10, "4B9A3C"), (81, 9, 10, "A9E07A"))])
    def garland(n, paint, line="6A5468"):
        p = Pic(48, 18); sag = lambda x: 1 + 4 * math.sin(math.pi * (x % 48) / 48)
        for x in range(48): p.dot(rgb(line), (x, sag(x)))
        paint(p, sag); p.img().save(f"{OUT}/deco_{n}.png")
    garland("banderines", lambda p, s: [p.put(p.poly((x - 4, s(x) + 1), (x + 4, s(x) + 1), (x, s(x) + 9)), rgb(c), O) for x, c in ((6, "E8483F"), (18, "F2C230"), (30, "4FA8E8"), (42, "5DB54A"))])
    garland("luces", lambda p, s: [p.put(p.ell(x, s(x) + 3.4, 1.9, 2.5), rgb(c), None, 0, .6) for x, c in ((4, "FF6B5E"), (12, "FFE27A"), (20, "7CE0A0"), (28, "7CC8FF"), (36, "F79AD0"), (44, "FFE27A"))], "3A3448")
    garland("estrellas", lambda p, s: [p.flat(p.rect(x, s(x), 1, h), rgb("B8BCCB")).put(p.poly(*[(x + .5 + (4.2 if i % 2 == 0 else 1.9) * math.sin(i * math.pi / 5), s(x) + h + 3 - (4.2 if i % 2 == 0 else 1.9) * math.cos(i * math.pi / 5)) for i in range(10)]), rgb(c), O, 0, 0) for x, h, c in ((8, 4, "FFD84A"), (24, 2, "FFF3C4"), (40, 5, "FFD84A"))])
    def thing(n): q = Pic(32, 44); T.append((n, q)); return q
    T = []
    p = thing("maceta")
    for x, y, c in ((9, 14, "F0506E"), (16, 8, "FFC93C"), (23, 14, "F79AD0"), (12, 21, "FFC93C"), (20, 21, "F0506E")):
        p.put(p.cap(16, 32, x, y, .7), rgb("4B9A3C"), None, 0, 0); [p.put(p.ell(x + 2.6 * math.cos(a), y + 2.6 * math.sin(a), 1.8, 1.8), rgb(c), O, 0, 0) for a in [i * 2 * math.pi / 5 for i in range(5)]]; p.flat(p.ell(x, y, 2.8, 2.8), rgb(c)).flat(p.ell(x, y, 1.2, 1.2), WHITE)
    p.put(p.poly((7, 30), (25, 30), (22, 43), (10, 43)), rgb("D9683C"), O).put(p.rect(6, 28, 20, 4), rgb("E88A5A"), O)
    p = thing("casita"); p.put(p.rect(4, 22, 24, 21), rgb("D9A05B"), O); [p.flat(p.rect(5, y, 22, 1), rgb("B5803F")) for y in (27, 32, 37)]
    p.flat(p.ell(16, 35, 6.5, 8) | p.rect(9.5, 35, 13, 9), O).put(p.poly((0, 24), (16, 9), (32, 24)), rgb("E8483F"), O).put(p.ell(16, 19, 2.4, 2.4), rgb("FFF4DC"), O, 0, 0)
    p = thing("lampara"); p.put(p.rect(15, 16, 2, 25), rgb("8A7F92"), O, 0, 0).put(p.rect(9, 40, 14, 3), rgb("8A7F92"), O).put(p.poly((9, 4), (23, 4), (28, 18), (4, 18)), rgb("FFD98A"), O).flat(p.rect(7, 15, 18, 1), rgb("F2A84A"))
    p = thing("arbolito"); p.put(p.rect(13, 35, 6, 8), rgb("8A5A36"), O); [p.put(p.poly((16, t), (16 + w, b), (16 - w, b)), rgb("3E9A50"), O) for t, b, w in ((19, 37, 14), (12, 28, 11), (5, 19, 8))]
    [p.put(p.ell(x, y, 1.6, 1.6), rgb(c), None, 0, .6) for x, y, c in ((12, 16, "FF6B5E"), (19, 17, "FFE27A"), (9, 25, "7CC8FF"), (17, 25, "F79AD0"), (7, 34, "FFE27A"), (15, 33, "FF6B5E"), (24, 34, "7CC8FF"))]
    p.put(p.poly(*[(16 + (5 if i % 2 == 0 else 2.2) * math.sin(i * math.pi / 5), 5 - (5 if i % 2 == 0 else 2.2) * math.cos(i * math.pi / 5)) for i in range(10)]), rgb("FFD84A"), O, 0, 0)
    p = thing("repisa"); [p.put(p.rect(2, y, 28, 3), rgb("B5733C"), O) for y in (24, 40)]; p.put(p.rect(2, 10, 3, 33), rgb("9A5E30"), O, 0, 0).put(p.rect(27, 10, 3, 33), rgb("9A5E30"), O, 0, 0).put(p.rect(2, 7, 28, 3), rgb("B5733C"), O)
    p = thing("molinillo"); p.put(p.rect(15, 16, 2, 27), rgb("FFF4DC"), O, 0, 0)
    for i, c in enumerate(("E8483F", "F2C230", "4FA8E8", "5DB54A")): a = i * math.pi / 2; q = lambda r, t: (16 + r * math.cos(a + t), 14 + r * math.sin(a + t)); p.put(p.poly(q(0, 0), q(12, .1), q(9, .8)), rgb(c), O)
    p.put(p.ell(16, 14, 1.8, 1.8), WHITE, O, 0, 0)
    for n, q in T: q.img().save(f"{OUT}/deco_{n}.png")
    # rainbow for one of the tricks
    p = Pic(84, 46)
    for i, c in enumerate(("F0506E", "FF9A2E", "FFE27A", "5DB54A", "4FA8E8", "8E6BE0")): r = 41 - i * 2; p.flat(p.ell(41.5, 45, r, r) & ~p.ell(41.5, 45, r - 2, r - 2), rgb(c))
    p.img().save(f"{OUT}/deco_arcoiris.png")


# ------------------------------------------------------------------------------ fondos

# Other colours for the walls: main and second one.
WALLS = {"celeste": ("B5DDF0", "A6D2E8"), "verde": ("C3E2B4", "B4D7A4"), "rosa": ("F6C3CE", "F0B4C2")}

W, H, FLOOR, TOP = 200, 128, 92, 48
SKY = {"dia": ("6CC4F5", "C8EEFF"), "tarde": ("5B4B9A", "FF9E6B"), "noche": ("131638", "2C3168")}


def gradient(p, y0, y1, a, b, steps=6, m=None):
    a, b = rgb(a), rgb(b)
    for y in range(y0, y1):
        t = (y - y0) / max(1, y1 - y0) * steps; i = int(t); fr = t - i
        for odd in (0, 1):
            j = i + (1 if fr > (.66 if (y + odd) % 2 else .33) else 0)
            mm = (p.y == y) & (p.x % 2 == odd)
            p.flat(mm & m if m is not None else mm, mix(a, b, min(1, j / steps)))


def sky(p, m, when, y0, y1, cx, cy):
    gradient(p, y0, y1, *SKY[when], m=m); rnd = random.Random(5)
    if when == "dia":
        p.flat(p.ell(cx, cy, 5, 5) & m, rgb("FFE98A"))
        for x, y in ((-22, 7), (17, 12), (46, 3), (-60, 14)): p.flat((p.ell(cx + x, cy + y, 7, 2.6) | p.ell(cx + x + 2, cy + y - 2, 4, 3)) & m, WHITE)
    elif when == "tarde": p.flat(p.ell(cx - 8, cy + 14, 6, 6) & m, rgb("FFD27A"))
    else:
        p.flat(p.ell(cx, cy, 5, 5) & ~p.ell(cx + 3, cy - 2, 4.4, 4.4) & m, rgb("FFF3C4"))
        for _ in range(60):
            x, y = rnd.randrange(p.w), rnd.randrange(y0, y1)
            if m[y + p.top, x]: p.dot(rgb("CFD6FF"), (x, y))


def dim(p, when, keep=None):
    if when != "noche": return
    b = p.a.copy(); p.a[..., :3] = (p.a[..., :3] * np.array([.36, .4, .62]) + np.array([4, 6, 20])).astype(np.uint8)
    if keep is not None: p.a[keep] = b[keep]


def window(p, x, y, w, h, when):
    m = p.rect(x, y, w, h); sky(p, m, when, y, y + h, x + w * .68, y + 9); return m


def frame(p, x, y, w, h, c):
    k = p.rect(x - 3, y - 3, w + 6, h + 6) & ~p.rect(x, y, w, h) | p.rect(x + w // 2 - 1, y, 2, h) | p.rect(x, y + h // 2, w, 2)
    p.put(k, c, mix(c, BLACK, .6), .2, .2); p.put(p.rect(x - 6, y + h + 3, w + 12, 3), c, mix(c, BLACK, .6))


def plant(p, x, y, pot="D9683C"):
    O = (44, 40, 40)
    for dx, dy in ((-7, -13), (7, -14), (-3, -19), (4, -20), (-9, -7), (9, -8)): p.put(p.ell(x + dx * .7, y - 8 + dy * .7, 2.6, 5, dx * 5), rgb("4FA64B"), (30, 70, 45), .25, .2)
    p.put(p.poly((x - 6, y - 8), (x + 6, y - 8), (x + 4, y), (x - 4, y)), rgb(pot), O)


def bg_perro(when, wall=("F3D9A4", "F0CF92")):
    p = Pic(W, H + TOP, TOP); p.flat(p.rect(0, -TOP, W, H + TOP), rgb(wall[0]))
    p.flat((p.x % 16 < 8), rgb(wall[1]))
    m = window(p, 122, 34, 34, 30, when); frame(p, 122, 34, 34, 30, rgb("FFFFFF"))
    for x in (114, 164): p.put(p.poly((x - 6, 28), (x + 6, 28), (x + (3 if x < 130 else 7), 70), (x - (7 if x < 130 else 3), 70)), rgb("E8604C"), (100, 40, 50))
    # pictures: a bone and a paw
    p.put(p.rect(54, 38, 22, 17), rgb("FFF7E6"), (110, 66, 40)); p.flat(p.cap(60, 46, 69, 46, 1.6) | p.ell(59, 44.5, 2, 2) | p.ell(59, 48, 2, 2) | p.ell(70, 44.5, 2, 2) | p.ell(70, 48, 2, 2), rgb("C98B4B"))
    p.put(p.rect(28, 50, 14, 16), rgb("BFE3C8"), (110, 66, 40)); p.flat(p.ell(35, 60, 3, 2.4) | p.ell(31.5, 56, 1.3, 1.3) | p.ell(35, 54.5, 1.3, 1.3) | p.ell(38.5, 56, 1.3, 1.3), rgb("6E4A34"))
    p.flat(p.rect(0, FLOOR - 5, W, 5), WHITE).flat(p.rect(0, FLOOR - 1, W, 1), rgb("B07A48"))
    p.flat(p.rect(0, FLOOR, W, H), rgb("C98D55"))
    for i, y in enumerate((FLOOR, 99, 107, 117)): p.flat(p.rect(0, y, W, 1), rgb("A87040")); p.flat((p.y > y) & (p.y < y + 10) & ((p.x + i * 23) % 47 == 0), rgb("A87040"))
    p.put(p.ell(100, 117, 44, 8), rgb("4F9BB8"), rgb("2F5E78"), .1, 0).flat(p.ell(100, 117, 38, 5.6) & ~p.ell(100, 117, 36, 4.6), rgb("BFE8F0"))
    p.put(p.ell(40, 102, 19, 7), rgb("B5483F"), (80, 30, 40)).put(p.ell(40, 99.5, 14, 4), rgb("F6D9C0"), None, .1, 0); plant(p, 178, 98)
    dim(p, when, m & (p.a[..., 3] > 0) & ~(p.rect(138, 34, 2, 30) | p.rect(122, 49, 34, 2))); return p


def bg_gato(when, wall=("C9B8E8", "E2D6F7")):
    p = Pic(W, H + TOP, TOP); p.flat(p.rect(0, -TOP, W, H + TOP), rgb(wall[0]))
    for y in range(4 - 56, FLOOR, 14):
        for x in range(4 + ((y + 56) // 14 % 2) * 9, W, 18): p.dot(rgb(wall[1]), (x, y), (x + 1, y), (x, y + 1), (x + 1, y + 1), (x - 1, y - 1), (x + 2, y - 1))
    m = window(p, 44, 32, 38, 32, when); frame(p, 44, 32, 38, 32, rgb("A8693C"))
    for x, h in ((120, 34), (150, 46)):
        p.put(p.rect(x - 4, FLOOR + 4 - h, 8, h), rgb("D9B98A"), (90, 62, 50))
        for y in range(FLOOR + 6 - h, FLOOR + 3, 3): p.flat(p.rect(x - 4, y, 8, 1), rgb("B8935E"))
    p.put(p.rect(108, FLOOR - 34, 24, 4), rgb("7A6BC0"), (54, 40, 84)).put(p.rect(138, FLOOR - 46, 26, 4), rgb("7A6BC0"), (54, 40, 84)).dot(rgb("8E5A4A"), *[(112, FLOOR - 30 + i) for i in range(8)]).put(p.ell(112, FLOOR - 20, 2.4, 2.4), rgb("F2C230"), (54, 40, 84))
    p.flat(p.rect(0, FLOOR - 4, W, 4), rgb("F4ECFF")).flat(p.rect(0, FLOOR, W, H), rgb("8C6A9E"))
    p.flat((p.y >= FLOOR) & ((p.x + p.y * 2) % 24 < 1), rgb("7C5B8F")); p.flat((p.y >= FLOOR) & ((p.x - p.y * 2) % 24 < 1), rgb("7C5B8F"))
    p.put(p.rect(104, FLOOR + 3, 64, 5), rgb("6857A8"), (54, 40, 84))
    p.put(p.ell(94, 117, 42, 8), rgb("F2B8C6"), rgb("A8607A"), .1, 0).flat(p.ell(94, 117, 36, 5.6) & ~p.ell(94, 117, 34, 4.6), WHITE)
    p.put(p.poly((144, 106), (186, 106), (182, 117), (148, 117)), rgb("5FB8C8"), (40, 60, 90)).put(p.ell(165, 106, 19, 3.4), rgb("EFE3C8"), (40, 60, 90), 0, 0); plant(p, 22, 98, "5F8FD8")
    dim(p, when, m & ~(p.rect(62, 32, 2, 32) | p.rect(44, 48, 38, 2))); return p


def bg_pez(when):
    p = Pic(W, H + TOP, TOP); gradient(p, -TOP, H, "7FDCF2", "2A7FC4", 9)
    for i, x in enumerate((30, 78, 120, 168)): p.flat(p.poly((x + 15, -TOP), (x + 27, -TOP), (x - 4, 96), (x - 30, 96)) & ((p.x + p.y) % 2 == 0), rgb("B8F1FA"))
    # rocks and castle
    p.flat(p.ell(20, 108, 36, 26) | p.ell(188, 106, 32, 30), rgb("2C6DA8"))
    O = (52, 44, 84); S = rgb("C9A6D8")
    p.put(p.rect(140, 70, 30, 38), S, O).put(p.rect(134, 60, 12, 48), S, O).put(p.rect(164, 60, 12, 48), S, O)
    for x in (134, 164): p.put(p.poly((x - 2, 60), (x + 6, 46), (x + 14, 60)), rgb("E8604C"), O)
    for x in (142, 150, 158): p.put(p.rect(x, 65, 5, 5), S, O, 0)
    p.flat(p.ell(155, 100, 7, 12), O).flat(p.rect(138, 72, 3, 7) | p.rect(169, 72, 3, 7), O)
    for x, h, c in ((40, 58, "3FAE5C"), (48, 42, "5FCB6A"), (32, 36, "5FCB6A"), (62, 26, "E8604C"), (186, 44, "3FAE5C")):
        for i in range(0, h, 2): p.put(p.ell(x + 3 * math.sin(i / 6), 112 - i, 2.6, 2.2), rgb(c), mix(rgb(c), (10, 40, 80), .55), .15, 0)
    p.put((p.y > 107 + 2.4 * np.sin(p.x / 13) + 1.6 * np.sin(p.x / 5.3)), rgb("F2D79A"), rgb("B08A58"), 0, .4); rnd = random.Random(3)
    for _ in range(110):
        x, y = rnd.randrange(W), rnd.randrange(113, H); p.dot(rgb(rnd.choice(["D9B570", "FFF0C4", "E8A66A"])), (x, y))
    for x, y, c in ((74, 118, "F0506E"), (104, 121, "FFFFFF"), (124, 117, "8E6BE0")): p.put(p.ell(x, y, 3, 2), rgb(c), (90, 70, 80))
    if when == "tarde": p.tint((70, 40, 120), .16)
    dim(p, when); return p


def bg_carpincho(when):
    p = Pic(W, H + TOP, TOP); al = p.rect(0, -TOP, W, H + TOP); sky(p, al, when, -TOP, 72, 134, 40)
    keep = p.y < 72
    hill = (p.y > 60 + 6 * np.sin(p.x / 21) + 3 * np.sin(p.x / 9)) & (p.y < 76); p.flat(hill, rgb("6FA85C")); keep = keep & ~hill
    for x, y, r in ((18, 54, 13), (34, 58, 9), (184, 52, 14), (166, 59, 8)):
        t = p.ell(x, y, r, r * .85); p.put(p.rect(x - 2, y, 4, 22), rgb("7A5236"), (50, 40, 40)); p.put(t, rgb("4C8E4A"), (34, 70, 50), .25, .2); keep &= ~t & ~p.rect(x - 3, y, 6, 22)
    gradient(p, 74, FLOOR + 3, "8FD0E8", "4B9CC8", 5); rnd = random.Random(8)
    for _ in range(26):
        x, y = rnd.randrange(W - 10), rnd.randrange(76, 94); p.flat(p.rect(x, y, rnd.randrange(3, 9), 1), rgb("CFF0FA"))
    shore = p.y > FLOOR + 1 + 2 * np.sin(p.x / 17); p.put(shore, rgb("8CC75A"), rgb("5A8A48"), 0, .3)
    for _ in range(120):
        x, y = rnd.randrange(W), rnd.randrange(97, H); p.dot(rgb(rnd.choice(["6FAE48", "B2E07A"])), (x, y), (x, y - 1))
    for x0 in (8, 15, 24, 176, 184, 193):
        h = 24 + x0 % 7; p.flat(p.rect(x0, 98 - h, 1, h), rgb("4B7A3A")).put(p.ell(x0, 98 - h, 1.6, 4), rgb("8A5A32"), (60, 40, 40), 0, 0)
    for x, y in ((52, 106), (150, 112), (66, 121)): p.dot(WHITE, (x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)).dot(rgb("FFC93C"), (x, y))
    # a mate resting on the shore
    p.put(p.cap(163, 101, 167, 95, .7), rgb("D8DCE8"), (70, 70, 90), 0, 0).put(p.ell(161, 105, 4.6, 4.4), rgb("8A5A32"), (50, 36, 40)).flat(p.rect(158, 101, 6, 1), rgb("5DB54A"))
    dim(p, when, keep); return p


def bg_pony(when):
    """A paddock, with its stable."""
    p = Pic(W, H + TOP, TOP); al = p.rect(0, -TOP, W, H + TOP); sky(p, al, when, -TOP, 78, 96, 34); keep = p.y < 78
    hill = p.y > 64 + 5 * np.sin(p.x / 26 + 1) + 2 * np.sin(p.x / 8); p.flat(hill, rgb("9CCB72")); keep &= ~hill
    O = (66, 40, 44)
    p.put(p.rect(140, 50, 46, 46), rgb("C8503F"), O).put(p.poly((134, 52), (163, 28), (192, 52)), rgb("7A4A3E"), O)
    p.put(p.rect(153, 66, 20, 30), rgb("5A3430"), O).put(p.rect(153, 80, 20, 16), rgb("F4E9D8"), O, 0, 0)
    for i in range(16): p.dot(rgb("C8503F"), (154 + i * 18 / 16, 81 + i * 14 / 16), (171 - i * 18 / 16, 81 + i * 14 / 16))
    p.put(p.ell(163, 43, 4, 4), rgb("FFE9A8") if when != "dia" else rgb("F4E9D8"), O); keep &= ~(p.rect(139, 50, 48, 48) | p.poly((132, 53), (163, 26), (194, 53)))
    p.flat(p.y >= FLOOR - 1, rgb("86C455"))
    for y in (76, 84): p.put(p.rect(-2, y, 136, 3), rgb("F4E9D8"), O, .15, 0)
    for x in (6, 34, 62, 90, 118): p.put(p.rect(x, 71, 4, 25), rgb("F4E9D8"), O, .15, 0)
    rnd = random.Random(4)
    for _ in range(120):
        x, y = rnd.randrange(W), rnd.randrange(95, H); p.dot(rgb(rnd.choice(["6BA843", "ACDC74"])), (x, y), (x, y - 1))
    p.put(p.ell(38, 112, 15, 6.5), rgb("E9C35A"), (120, 84, 40)); [p.dot(rgb("C99A34"), (rnd.randrange(27, 50), rnd.randrange(108, 117))) for _ in range(30)]
    for x, y, c in ((70, 121, "FFFFFF"), (150, 108, "F0A0C8"), (176, 118, "FFFFFF"), (128, 122, "F0A0C8")): p.dot(rgb(c), (x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)).dot(rgb("FFC93C"), (x, y))
    dim(p, when, keep); return p


def bg_nubarron(when):
    """High up among the peaks, above the other clouds."""
    p = Pic(W, H + TOP, TOP); al = p.rect(0, -TOP, W, H + TOP); sky(p, al, when, -TOP, 90, 60, 30); keep = al.copy()
    O = (60, 56, 92)
    for x, top, w in ((30, 44, 46), (168, 34, 56), (112, 58, 40)):
        m = p.poly((x - w, 100), (x, top), (x + w, 100)); p.put(m, rgb("8088B4"), O, .2, .1)
        p.flat(m & (p.y < top + 14 + 3 * np.sin(p.x * 1.1)), WHITE); keep &= ~m
    for x, y, r in ((0, 90, 14), (24, 94, 11), (48, 90, 13), (76, 95, 11), (100, 91, 12), (126, 95, 12), (152, 90, 13), (178, 95, 12), (200, 90, 13)): m = p.ell(x, y, r * 1.5, r); p.put(m, rgb("DCE4FA"), None, .12, .3); keep &= ~m
    g = p.y > 99 + 2 * np.sin(p.x / 15); p.put(g, rgb("9AA3C4"), O, 0, .3); keep &= ~g & (p.y < 92); rnd = random.Random(6)
    for _ in range(70):
        x, y = rnd.randrange(W), rnd.randrange(104, H); p.dot(rgb(rnd.choice(["7F88AC", "BAC2DC"])), (x, y), (x + 1, y))
    for x, y in ((56, 112), (148, 110), (160, 116)): p.put(p.poly((x - 4, y + 4), (x - 1, y - 9), (x + 3, y + 4)), rgb("5FE6F0"), (40, 70, 110)).put(p.poly((x + 1, y + 4), (x + 5, y - 4), (x + 8, y + 4)), rgb("9AF2F6"), (40, 70, 110))
    dim(p, when, keep); return p


def bg_parque(when):
    """Repeats sideways, for the walks."""
    p = Pic(256, H + TOP, TOP); tau = 2 * math.pi / 256; al = p.rect(0, -TOP, 256, H + TOP); sky(p, al, when, -TOP, 80, 130, 38); keep = p.y < 80
    hill = p.y > 66 + 5 * np.sin(p.x * tau * 2) + 3 * np.sin(p.x * tau * 5); p.flat(hill, rgb("8CC47A")); keep &= ~hill
    for x, y, r in ((24, 60, 15), (70, 66, 10), (128, 58, 16), (196, 64, 12), (226, 58, 14)):
        q = p.rect(x - 2, y, 5, 32); t = p.ell(x, y, r, r) | p.ell(x - r * .5, y + r * .4, r * .7, r * .6) | p.ell(x + r * .5, y + r * .4, r * .7, r * .6)
        p.put(q, rgb("8A5A36"), (50, 40, 40)).put(t, rgb("4FA052"), (34, 74, 50), .25, .2); keep &= ~t & ~q
    p.flat(p.y >= FLOOR - 3, rgb("7CC25A"))
    for x in (92, 160): p.put(p.rect(x, 80, 24, 3) | p.rect(x, 86, 24, 3), rgb("C9824B"), (70, 44, 40)).flat(p.rect(x + 2, 89, 2, 6) | p.rect(x + 20, 89, 2, 6), (60, 50, 60))
    p.put(p.rect(50, 58, 3, 37), rgb("5A6478"), (36, 40, 54)).put(p.ell(51, 54, 4.5, 4.5), rgb("FFF2B0") if when != "dia" else WHITE, (36, 40, 54))
    lamp = p.ell(51, 54, 4.5, 4.5)
    p.put((p.y >= 101) & (p.y < 122), rgb("E8CF9A"), rgb("B79A66"), 0, .4); rnd = random.Random(2)
    for _ in range(70): p.dot(rgb(rnd.choice(["D2B47C", "F6E6BE"])), (rnd.randrange(256), rnd.randrange(104, 120)))
    for _ in range(80): p.dot(rgb("5FA544"), (rnd.randrange(256), rnd.choice([92, 94, 96, 98, 124, 126])))
    if when == "tarde": p.tint((90, 40, 110), .1)
    dim(p, when, keep | lamp); return p


def launcher():
    """The icon: the first pet, on a sunny background."""
    res = os.path.join(ROOT, "res", "drawable-nodpi"); os.makedirs(res, exist_ok=True)
    p, _ = draw("perro", LOOKS["perro"][0], "happy0")
    im = Image.new("RGBA", (432, 432)); q = p.img().resize((240, 240), 0); im.paste(q, (96, 92), q); im.save(f"{res}/icono.png")
    b = Pic(36, 36); gradient(b, 0, 36, "7FDCF2", "C8EEFF", 5); b.flat(b.y > 26 + .8 * np.sin(b.x / 2.5), rgb("8CC75A")).flat(b.y > 28, rgb("7AB84C"))
    b.img().resize((432, 432), 0).save(f"{res}/icono_fondo.png")
    # one colour, for notifications: a paw
    n = Pic(24, 24); n.flat(n.ell(11.5, 16, 6.5, 5) | n.ell(4, 10, 2.4, 3) | n.ell(9, 5.5, 2.4, 3.2) | n.ell(14.5, 5.5, 2.4, 3.2) | n.ell(19.5, 10, 2.4, 3), WHITE)
    n.img().resize((96, 96), 0).save(f"{res}/ic_aviso.png")


def main():
    sheets(); things(); decor(); launcher()
    for n, f in (("perro", bg_perro), ("gato", bg_gato), ("pez", bg_pez), ("carpincho", bg_carpincho), ("pony", bg_pony), ("nubarron", bg_nubarron), ("parque", bg_parque)):
        for when in ("dia", "tarde", "noche"): f(when).img().convert("RGB").quantize(160, dither=0).save(f"{OUT}/fondo_{n}_{when}.png", optimize=True)

    for n, (a, b) in WALLS.items():
        for when in ("dia", "tarde", "noche"):
            for sp, f, w in (("perro", bg_perro, (a, b)), ("gato", bg_gato, (b, mix_hex(a, .5)))): f(when, w).img().convert("RGB").quantize(160, dither=0).save(f"{OUT}/fondo_{sp}_{n}_{when}.png", optimize=True)


def mix_hex(h, t): return "%02X%02X%02X" % mix(rgb(h), WHITE, t)


if __name__ == "__main__": main()
