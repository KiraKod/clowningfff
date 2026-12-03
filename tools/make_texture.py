"""Génère textures/entity/clown_boss.png (128x128). Pillow requis : pip install pillow"""
from PIL import Image
import os, random

random.seed(13)
img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
px = img.load()

def put(x, y, c):
    px[x, y] = tuple(c) + (255,)

def jitter(c, a=10):
    d = random.randint(-a, a)
    return tuple(max(0, min(255, v + d)) for v in c)

def rect(x, y, w, h, c, noise=0):
    for i in range(x, x + w):
        for j in range(y, y + h):
            put(i, j, jitter(c, noise) if noise else c)

def dots(ox, oy, pts, c):
    for (x, y) in pts:
        put(ox + x, oy + y, c)

PALE = (232, 232, 236)
RED = (200, 15, 35)
DARK = (22, 22, 26)
HAIR = [(240, 170, 0), (190, 20, 20), (35, 80, 200), (110, 50, 180)]

MOUTH = [
    ([(0, 6), (7, 6)] + [(x, 7) for x in range(1, 7)], RED),                                  # joie : sourire jusqu'aux joues
    ([(x, 6) for x in range(1, 7)] + [(0, 7), (7, 7)], (120, 0, 0)),                          # colère
    ([(3, 6), (4, 6), (2, 7), (5, 7)], (30, 40, 120)),                                        # tristesse
    ([(0, 7), (1, 6), (2, 7), (3, 6), (4, 7), (5, 6), (6, 7), (7, 6)], (110, 0, 160)),        # folie
]

for i in range(4):
    u = i * 32
    h = HAIR[i]
    # ---- crâne 8x8x8 en (u,0) ----
    rect(u + 8, 0, 8, 8, h, 8)                 # dessus
    rect(u + 16, 0, 8, 8, PALE, 6)             # dessous
    rect(u, 8, 8, 8, PALE, 6);  rect(u, 8, 8, 4, h, 8)         # côté
    rect(u + 16, 8, 8, 8, PALE, 6); rect(u + 16, 8, 8, 4, h, 8)
    rect(u + 24, 8, 8, 8, h, 8)                # arrière
    rect(u + 8, 8, 8, 8, PALE, 6)              # visage
    rect(u + 8, 8, 8, 1, h)                    # frange
    dots(u + 8, 8, [(0, 4), (7, 3), (1, 5)], (170, 170, 180))   # craquelures
    dots(u + 8, 8, [(0, 6), (7, 6)], (255, 150, 170)) if i == 0 else None
    dots(u + 8, 8, MOUTH[i][0], MOUTH[i][1])
    # traces noires sous les yeux (visibles sous le masque)
    dots(u + 8, 8, [(1, 6), (1, 7), (6, 6), (6, 7)], (60, 140, 255)) if i == 2 else None

    # ---- masque 9x4x1 en (u,16) ----
    rect(u, 16, 20, 5, DARK)
    mx, my = u + 1, 17
    rect(mx, my, 9, 1, h)
    if i == 0:
        dots(mx, my, [(1, 2), (2, 1), (3, 2), (5, 2), (6, 1), (7, 2)], (255, 230, 80))
    elif i == 1:
        dots(mx, my, [(1, 0), (2, 1), (3, 1), (7, 0), (6, 1), (5, 1)], (255, 40, 40))
        dots(mx, my, [(2, 2), (3, 2), (5, 2), (6, 2)], (255, 30, 30))
        dots(mx, my, [(3, 2), (5, 2)], (255, 220, 0))
    elif i == 2:
        rect(mx + 1, my + 1, 3, 2, (225, 235, 255)); rect(mx + 5, my + 1, 3, 2, (225, 235, 255))
        dots(mx, my, [(2, 2), (6, 2)], (0, 0, 0))
        dots(mx, my, [(1, 3), (7, 3)], (120, 200, 255))
    else:
        rect(mx + 1, my, 3, 3, (245, 245, 245)); dots(mx, my, [(3, 2)], (255, 0, 200))
        dots(mx, my, [(6, 2)], (245, 245, 245)); dots(mx, my, [(7, 0)], (255, 0, 200))

    # ---- nez 2x2x2 en (u+20,16) : zone 8x4 ----
    rect(u + 20, 16, 8, 4, RED)
    dots(u + 20, 16, [(2, 2), (3, 3)], (255, 120, 120))
    # ---- dents 6x1x1 en (u+12,22) : zone 14x2 ----
    rect(u + 12, 22, 14, 2, (225, 215, 170))
    for k in range(0, 6, 2):
        dots(u + 12, 22, [(1 + k, 1)], (60, 50, 30))
    # ---- touffes 3x3x3 en (u,22) : zone 12x6 ----
    rect(u, 22, 12, 6, h, 14)

# ---- tronc 8x16x4 en (0,32) : zone 24x20 (costume sale à damier) ----
for x in range(0, 24):
    for y in range(32, 52):
        c = (165, 18, 30) if ((x // 3 + y // 3) % 2 == 0) else (215, 200, 150)
        put(x, y, jitter(c, 12))
# ---- collerette 12x3x8 en (0,52) : zone 40x11 ----
for x in range(0, 40):
    for y in range(52, 63):
        put(x, y, jitter((225, 225, 230), 8) if (x // 2) % 2 == 0 else jitter((190, 40, 60), 8))
# ---- bras 2x18x2 (40,32) & (48,32) : zone 8x20 ----
for x in range(40, 56):
    for y in range(32, 52):
        put(x, y, jitter((35, 80, 200), 8) if (y // 3) % 2 == 0 else jitter((235, 235, 240), 6))
# ---- gants 4x4x4 en (56,32) : zone 16x8 ----
rect(56, 32, 16, 8, (240, 240, 245), 6)
for x in range(56, 72, 2):
    put(x, 36, (150, 150, 160))
# ---- jambes 2x14x2 (72,32) & (80,32) : zone 8x16 ----
for x in range(72, 88):
    for y in range(32, 48):
        put(x, y, jitter((110, 50, 180), 8) if (y // 2) % 2 == 0 else jitter((50, 170, 70), 8))
# ---- chaussures 4x3x8 en (0,64) : zone 24x11 ----
rect(0, 64, 24, 11, (190, 20, 25), 8)
rect(0, 64, 24, 2, (250, 220, 40))
# ---- pompons 2x2x1 en (24,64) : zone 6x3 ----
rect(24, 64, 6, 3, (40, 120, 255))

out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                   "src/main/resources/assets/clownmod/textures/entity/clown_boss.png")
img.save(out)
print("écrit :", os.path.abspath(out))
