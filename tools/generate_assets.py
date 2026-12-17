#!/usr/bin/env python3
"""
FissionCore procedural asset generator.

Generates hand-tuned 16x16 pixel-art textures (Create-style forged steel, rivets, copper & brass
flanges + nuclear identity: green uranium glow, radiation trefoils, yellow/black hazard stripes),
.png.mcmeta animations, 3D multi-element block models, item models and blockstates.

Usage:  python3 tools/generate_assets.py      (requires Pillow: pip install Pillow)
Deterministic: every texture uses a fixed random seed, so re-running gives identical files.
"""
import json
import math
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.normpath(os.path.join(HERE, "..", "src", "main", "resources"))
ASSETS = os.path.join(RES, "assets", "fissioncore")
TEX_BLOCK = os.path.join(ASSETS, "textures", "block")
TEX_ITEM = os.path.join(ASSETS, "textures", "item")
MODELS_BLOCK = os.path.join(ASSETS, "models", "block")
MODELS_ITEM = os.path.join(ASSETS, "models", "item")
BLOCKSTATES = os.path.join(ASSETS, "blockstates")
MOD = "fissioncore"

# ----------------------------------------------------------------------------- palette
def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

STEEL_DARK = hexc("#1E2226")
STEEL = hexc("#2B3036")
STEEL_MID = hexc("#3A4149")
STEEL_LIGHT = hexc("#58626D")
STEEL_HI = hexc("#7D8894")
RUST = hexc("#6B3A1E")
RUST_LIGHT = hexc("#8A4F27")
GRIME = hexc("#15181B")
HAZARD_Y = hexc("#E8B923")
HAZARD_Y_DARK = hexc("#B88E14")
HAZARD_K = hexc("#1B1D20")
U_GLOW = hexc("#39FF14")      # uranium core glow
U_MID = hexc("#5CE638")
U_DARK = hexc("#1D8A24")
U_DEEP = hexc("#0E4A14")
COPPER = hexc("#C46A3C")
COPPER_LIGHT = hexc("#E8955E")
COPPER_DARK = hexc("#7E3F22")
BRASS = hexc("#D9A441")
BRASS_LIGHT = hexc("#F5D27A")
BRASS_DARK = hexc("#8C6420")
HOT = hexc("#FF6A1A")
HOT_LIGHT = hexc("#FFB347")
HOT_DARK = hexc("#9C2E0B")
WATER = hexc("#2F6FD6", 190)
WATER_LIGHT = hexc("#6FA8FF", 200)
WATER_DARK = hexc("#1B3F8A", 200)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))


def shade(c, d):
    return (max(0, min(255, c[0] + d)), max(0, min(255, c[1] + d)), max(0, min(255, c[2] + d)), c[3])


class Tex:
    def __init__(self, w=16, h=16, seed=0):
        self.im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.w, self.h = w, h
        self.rng = random.Random(seed)

    def px(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.im.putpixel((int(x), int(y)), c)

    def get(self, x, y):
        return self.im.getpixel((int(x), int(y)))

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.px(x, y, c)

    def brushed(self, x0, y0, x1, y1, base, var=7, streak=5):
        """Horizontally brushed forged metal."""
        for y in range(y0, y1 + 1):
            row = self.rng.randint(-streak, streak)
            for x in range(x0, x1 + 1):
                self.px(x, y, shade(base, row + self.rng.randint(-var, var) // 2))

    def bevel(self, x0, y0, x1, y1, light, dark, t=1):
        for i in range(t):
            for x in range(x0 + i, x1 - i + 1):
                self.px(x, y0 + i, light)
                self.px(x, y1 - i, dark)
            for y in range(y0 + i, y1 - i + 1):
                self.px(x0 + i, y, light)
                self.px(x1 - i, y, dark)

    def rivet(self, x, y, heavy=False):
        if heavy:  # 2x2 domed rivet
            self.px(x, y, STEEL_HI)
            self.px(x + 1, y, STEEL_LIGHT)
            self.px(x, y + 1, STEEL_LIGHT)
            self.px(x + 1, y + 1, GRIME)
        else:
            self.px(x, y, STEEL_HI)
            self.px(x + 1, y + 1, GRIME)

    def grime(self, n, x0=0, y0=0, x1=15, y1=15, rust=True):
        for _ in range(n):
            x, y = self.rng.randint(x0, x1), self.rng.randint(y0, y1)
            c = self.get(x, y)
            if c[3] == 0:
                continue
            r = self.rng.random()
            if rust and r < 0.35:
                self.px(x, y, mix(c, RUST if r < 0.2 else RUST_LIGHT, 0.6))
            else:
                self.px(x, y, mix(c, GRIME, 0.45))

    def hazard(self, x0, y0, x1, y1, phase=0, width=2):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                on = ((x + y + phase) // width) % 2 == 0
                c = HAZARD_Y if on else HAZARD_K
                self.px(x, y, shade(c, self.rng.randint(-8, 4)))
        # worn edges
        for x in range(x0, x1 + 1):
            self.px(x, y0, mix(self.get(x, y0), STEEL_HI, 0.25))
            self.px(x, y1, mix(self.get(x, y1), GRIME, 0.5))

    def trefoil(self, cx, cy, r, fg=HAZARD_K, bg=HAZARD_Y, disc=True):
        """Radiation trefoil: centre dot + three 60-degree blades (one pointing up)."""
        for y in range(self.h):
            for x in range(self.w):
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                d = math.hypot(dx, dy)
                if disc and d <= r + 1.0:
                    edge = d > r + 0.3
                    self.px(x, y, HAZARD_Y_DARK if edge else bg)
                if d <= r:
                    ang = (math.degrees(math.atan2(-dy, dx)) + 360) % 360
                    blade = any(abs(((ang - a + 180) % 360) - 180) <= 30 for a in (90, 210, 330))
                    if d <= 1.0 or (blade and d >= 1.7):
                        self.px(x, y, fg)

    def save(self, folder, name, frames=None, frametime=4, interpolate=False):
        os.makedirs(folder, exist_ok=True)
        path = os.path.join(folder, name + ".png")
        self.im.save(path)
        if frames:
            with open(path + ".mcmeta", "w", encoding="utf-8") as f:
                json.dump({"animation": {"frametime": frametime, "interpolate": interpolate}}, f, indent=2)
                f.write("\n")
        return path


def armored_plate(seed, base=STEEL, heavy=True):
    t = Tex(seed=seed)
    t.brushed(0, 0, 15, 15, base)
    t.bevel(0, 0, 15, 15, STEEL_LIGHT, GRIME, 1)
    if heavy:
        t.bevel(1, 1, 14, 14, STEEL_MID, STEEL_DARK, 1)
        for (x, y) in ((2, 2), (12, 2), (2, 12), (12, 12)):
            t.rivet(x, y, heavy=True)
    else:
        for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
            t.rivet(x, y)
    return t

# ----------------------------------------------------------------------------- block textures
def reactor_side():
    t = armored_plate(11)
    t.trefoil(8, 8, 4.2)
    t.grime(16)
    for y in (4, 11):  # weld seams
        for x in (2, 13):
            t.px(x, y, STEEL_HI)
    return t


def reactor_plate():
    t = armored_plate(12)
    for y in (5, 10):
        for x in range(2, 14):
            t.px(x, y, STEEL_DARK)
            t.px(x, y + 1, STEEL_MID)
    t.grime(20)
    return t


def reactor_top():
    t = armored_plate(13)
    # brass hatch ring
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if 3.6 <= d <= 5.4:
                t.px(x, y, mix(BRASS, BRASS_DARK, (x + y) / 30.0))
            elif d < 3.6:
                t.px(x, y, STEEL_DARK)
    for (x, y) in ((8, 3), (3, 8), (12, 8), (8, 12)):
        t.px(x, y, BRASS_LIGHT)
    # green inspection cross
    for i in range(-2, 3):
        t.px(8 + i - (1 if i < 0 else 0), 8, U_DARK)
        t.px(8, 8 + i - (1 if i < 0 else 0), U_DARK)
    t.px(7, 7, U_MID); t.px(8, 8, U_GLOW); t.px(7, 8, U_MID); t.px(8, 7, U_MID)
    t.grime(14)
    return t


def reactor_bottom():
    t = armored_plate(14, base=STEEL_DARK)
    t.grime(24)
    return t


def reactor_trim():
    t = Tex(seed=15)
    t.hazard(0, 0, 15, 15, phase=0, width=2)
    t.bevel(0, 0, 15, 15, STEEL_HI, GRIME, 1)
    t.grime(10, rust=False)
    return t


def viewport(active, frame=0, seed=16):
    t = Tex(seed=seed + frame)
    pulse = 0.5 + 0.5 * math.sin(frame / 4.0 * 2 * math.pi)
    for y in range(16):
        for x in range(16):
            if active:
                d = math.hypot(x + 0.5 - 8, y + 0.5 - 8) / 8.0
                base = mix(U_GLOW, U_DARK, d * (1.1 - 0.35 * pulse))
                t.px(x, y, shade(base, t.rng.randint(-10, 10)))
            else:
                t.px(x, y, shade(mix(hexc("#1E2A24"), hexc("#26342C"), y / 15.0), t.rng.randint(-4, 4)))
    # fuel channels (vertical) and lattice
    for x in (3, 6, 9, 12):
        for y in range(1, 15):
            if active:
                c = mix(hexc("#D8FFC8"), U_GLOW, 0.3 + 0.4 * ((y + frame * 2) % 5) / 4.0)
            else:
                c = hexc("#3B4A3F")
            t.px(x, y, c)
    for y in (4, 11):
        for x in range(16):
            t.px(x, y, STEEL_DARK if not active else mix(STEEL_DARK, U_DARK, 0.3))
    # glass reflection
    for i in range(4):
        t.px(1 + i, 13 - i - 1, mix(t.get(1 + i, 12 - i), hexc("#FFFFFF"), 0.35))
    t.bevel(0, 0, 15, 15, STEEL_DARK, GRIME, 1)
    return t


def animated(fn, frames, name, folder, frametime=4, interpolate=True):
    strip = Tex(16, 16 * frames)
    for f in range(frames):
        strip.im.paste(fn(f).im, (0, 16 * f))
    strip.save(folder, name, frames=frames, frametime=frametime, interpolate=interpolate)


def heat_pipe(level, frame=0):
    t = Tex(seed=20 + frame)
    if level == "cold":
        body, light, dark = STEEL_MID, STEEL_HI, STEEL_DARK
    elif level == "warm":
        body, light, dark = hexc("#5A3A2E"), hexc("#9A6A4E"), hexc("#2A1A14")
    else:
        g = 0.5 + 0.5 * math.sin(frame / 3.0 * 2 * math.pi)
        body, light, dark = mix(HOT, HOT_DARK, 0.35 - 0.25 * g), mix(HOT_LIGHT, hexc("#FFF1C2"), g * 0.5), HOT_DARK
    # cylindrical shading across rows, pipe runs along X
    prof = [0.0, 0.1, 0.25, 0.45, 0.7, 0.9, 1.0, 0.95, 0.8, 0.65, 0.5, 0.35, 0.22, 0.12, 0.05, 0.0]
    for y in range(16):
        for x in range(16):
            c = mix(dark, light, prof[y] * 0.85)
            c = mix(c, body, 0.45)
            t.px(x, y, shade(c, t.rng.randint(-5, 5)))
    # copper/brass rings every 8 px
    for x0 in (0, 8):
        for y in range(16):
            ring = BRASS if level != "hot" else mix(BRASS, HOT_LIGHT, 0.5)
            t.px(x0, y, mix(mix(BRASS_DARK, BRASS_LIGHT, prof[y]), ring, 0.4))
            t.px(x0 + 1, y, mix(BRASS_DARK, ring, prof[y] * 0.7))
    if level != "cold":
        t.grime(6, rust=False)
    else:
        t.grime(8)
    return t


def heat_pipe_flange():
    t = Tex(seed=30)
    t.brushed(0, 0, 15, 15, BRASS, var=10)
    t.bevel(0, 0, 15, 15, BRASS_LIGHT, BRASS_DARK, 1)
    t.bevel(4, 4, 11, 11, BRASS_DARK, BRASS_LIGHT, 1)
    t.rect(5, 5, 10, 10, STEEL_DARK)
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        t.rivet(x, y)
    return t


def radiator_frame():
    t = Tex(seed=40)
    t.brushed(0, 0, 15, 15, STEEL, var=8)
    t.bevel(0, 0, 15, 15, STEEL_LIGHT, GRIME, 1)
    for y in (2, 7, 12):
        t.rivet(1, y, heavy=False)
        t.rivet(13, y, heavy=False)
    for y in range(16):
        t.px(7, y, COPPER_DARK)
        t.px(8, y, COPPER)
    t.grime(14)
    return t


def radiator_glass():
    t = Tex(seed=41)
    for y in range(16):
        for x in range(16):
            t.px(x, y, (190, 225, 255, 38))
    t.bevel(0, 0, 15, 15, (220, 240, 255, 150), (80, 110, 140, 140), 1)
    for i in range(5):
        t.px(3 + i, 11 - i, (255, 255, 255, 110))
        t.px(4 + i, 11 - i, (255, 255, 255, 70))
    t.px(11, 3, (255, 255, 255, 120))
    return t


def radiator_water(frame):
    t = Tex(seed=42 + frame)
    for y in range(16):
        for x in range(16):
            w = math.sin((x + frame * 2) / 16.0 * 2 * math.pi * 2 + y * 0.6) * 0.5 + 0.5
            c = mix(WATER_DARK, WATER_LIGHT, 0.25 + 0.5 * w)
            t.px(x, y, shade(c, t.rng.randint(-6, 6)))
    for _ in range(4):  # bubbles rising
        bx = t.rng.randint(1, 14)
        by = (t.rng.randint(0, 15) - frame * 3) % 16
        t.px(bx, by, (210, 235, 255, 220))
    return t


def radiator_fin():
    t = Tex(seed=43)
    for y in range(16):
        for x in range(16):
            c = mix(COPPER_DARK, COPPER_LIGHT, 0.35 + 0.3 * math.sin(x * 1.4))
            t.px(x, y, shade(c, t.rng.randint(-8, 8)))
    for y in range(0, 16, 4):
        for x in range(16):
            t.px(x, y, COPPER_DARK)
    t.grime(6, rust=False)
    return t


def steam_side():
    t = Tex(seed=50)
    prof = [0.1, 0.25, 0.4, 0.55, 0.68, 0.8, 0.9, 1.0, 0.95, 0.85, 0.72, 0.58, 0.44, 0.3, 0.18, 0.08]
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(mix(STEEL_DARK, STEEL_LIGHT, prof[x]), t.rng.randint(-5, 5)))
    for y in range(16):  # copper seam
        t.px(4, y, mix(COPPER_DARK, COPPER, prof[4]))
        t.px(11, y, mix(COPPER_DARK, COPPER_LIGHT, prof[11]))
    for y in (1, 5, 9, 13):
        t.rivet(5, y)
        t.rivet(12, y)
    t.grime(12)
    return t


def steam_top():
    t = armored_plate(51, base=STEEL, heavy=False)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 5.5:
                t.px(x, y, mix(COPPER_LIGHT, COPPER_DARK, d / 5.5))
            if d <= 2.2:
                t.px(x, y, STEEL_DARK)
    t.px(7, 7, STEEL_HI)
    t.grime(8)
    return t


def steam_band():
    t = Tex(seed=52)
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(mix(COPPER_LIGHT, COPPER_DARK, abs(y - 5) / 10.0), t.rng.randint(-8, 8)))
    for x in (1, 5, 9, 13):
        t.rivet(x, 7, heavy=True)
    t.bevel(0, 0, 15, 15, COPPER_LIGHT, COPPER_DARK, 1)
    return t


def steam_gauge():
    t = Tex(seed=53)
    t.brushed(0, 0, 15, 15, STEEL_DARK)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 7.2:
                t.px(x, y, mix(BRASS_LIGHT, BRASS_DARK, (x + y) / 30.0))
            if d <= 5.6:
                t.px(x, y, hexc("#E9E4D4"))
    for a in range(0, 360, 45):  # ticks
        r = math.radians(a)
        t.px(8 + 4.6 * math.cos(r) - 0.5, 8 + 4.6 * math.sin(r) - 0.5, HAZARD_K)
    # needle in the red zone + red arc
    for i in range(5):
        t.px(8 + i * 0.8 - 0.5, 8 - i * 0.6 - 0.5, hexc("#D21F1F"))
    t.px(7, 7, HAZARD_K)
    t.px(11, 3, hexc("#D21F1F")); t.px(12, 4, hexc("#D21F1F"))
    return t


def turbine_housing():
    t = armored_plate(60, base=STEEL, heavy=True)
    for y in range(4, 12, 2):  # vents
        for x in range(4, 12):
            t.px(x, y, GRIME)
            t.px(x, y + 1, STEEL_LIGHT)
    for x in range(2, 14):
        t.px(x, 13, BRASS_DARK)
        t.px(x, 2, BRASS)
    t.grime(12)
    return t


def turbine_front():
    t = Tex(seed=61)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 7.6:
                c = mix(BRASS_LIGHT, BRASS_DARK, (x + y) / 30.0)
            else:
                c = STEEL
            if d <= 4.2:
                c = STEEL_DARK
            if d <= 2.4:
                c = GRIME
            t.px(x, y, shade(c, t.rng.randint(-6, 6)))
    for a in range(0, 360, 60):
        r = math.radians(a + 30)
        t.rivet(int(8 + 5.8 * math.cos(r)) - 1, int(8 + 5.8 * math.sin(r)) - 1)
    t.bevel(0, 0, 15, 15, STEEL_LIGHT, GRIME, 1)
    return t


def turbine_back():
    t = armored_plate(62)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 4.5:
                t.px(x, y, mix(COPPER_LIGHT, COPPER_DARK, d / 4.5))
            if d <= 2.5:
                t.px(x, y, GRIME)
    t.hazard(2, 13, 13, 13, width=2)
    t.grime(10)
    return t


def turbine_shaft():
    t = Tex(seed=63)
    for y in range(16):
        for x in range(16):
            band = ((y // 2) % 2) == 0
            c = mix(hexc("#8F9790"), hexc("#5E655F"), abs(x - 7) / 8.0)
            t.px(x, y, shade(c, 8 if band else -6))
    return t


def corium(frame):
    t = Tex(seed=70)  # same base every frame, only glow moves
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(hexc("#2A1D17"), t.rng.randint(-8, 8)))
    rng = random.Random(71)
    cracks = []
    for _ in range(5):
        x, y = rng.randint(0, 15), rng.randint(0, 15)
        for _ in range(7):
            cracks.append((x % 16, y % 16))
            x += rng.choice((-1, 0, 1)); y += rng.choice((0, 1))
    g = 0.5 + 0.5 * math.sin(frame / 4.0 * 2 * math.pi)
    for i, (x, y) in enumerate(cracks):
        t.px(x, y, mix(HOT, HOT_LIGHT, g * ((i % 3) / 2.0)))
    for (x, y) in ((3, 4), (11, 2), (6, 12), (13, 10)):  # radioactive specks
        t.px(x, y, mix(U_DARK, U_GLOW, g))
    return t

# ----------------------------------------------------------------------------- item textures
def diag_rod(seed, core, core_hi, core_dark, cap=STEEL_LIGHT, tag=True):
    t = Tex(seed=seed)
    for i in range(12):  # from bottom-left (2,13) to top-right (13,2)
        x, y = 2 + i, 13 - i
        is_cap = i < 2 or i > 9
        for o, c in ((-1, None), (0, None), (1, None)):
            pass
        if is_cap:
            t.px(x, y, cap); t.px(x - 1, y, STEEL_DARK); t.px(x, y + 1, STEEL_DARK)
            t.px(x + 1, y, STEEL_MID); t.px(x, y - 1, STEEL_HI)
        else:
            t.px(x, y, core_hi); t.px(x + 1, y, core); t.px(x, y - 1, core)
            t.px(x - 1, y, core_dark); t.px(x, y + 1, core_dark)
    # outline
    base = t.im.copy()
    for y in range(16):
        for x in range(16):
            if base.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and base.getpixel((nx, ny))[3] > 0:
                        t.px(x, y, (12, 14, 16, 255))
                        break
    if tag:  # tiny yellow radiation tag
        t.px(9, 8, HAZARD_Y); t.px(10, 8, HAZARD_Y); t.px(9, 9, HAZARD_Y_DARK); t.px(10, 9, HAZARD_K)
    return t


def graphite():
    t = Tex(seed=80)
    # isometric graphite block
    for y in range(3, 14):
        for x in range(2, 14):
            top = y < 6 + abs(x - 8) // 3 and y < 7
            c = hexc("#4A4D52") if top else (hexc("#2E3034") if x < 8 else hexc("#3A3D42"))
            t.px(x, y, shade(c, t.rng.randint(-6, 6)))
    for (x, y) in ((5, 9), (10, 9), (5, 12), (10, 12)):
        t.px(x, y, hexc("#16171A"))
    for x in range(3, 13):
        t.px(x, 3, hexc("#6B7078"))
    t.px(8, 4, hexc("#9AA0A8"))
    t.bevel(2, 3, 13, 13, hexc("#55595F"), hexc("#141518"), 1)
    return t


def wrench():
    t = Tex(seed=90)
    for i in range(9):  # handle
        x, y = 3 + i, 12 - i
        t.px(x, y, STEEL_LIGHT); t.px(x + 1, y, STEEL_DARK); t.px(x, y + 1, STEEL_DARK)
    for (x, y) in ((11, 2), (12, 2), (13, 2), (13, 3), (13, 4), (10, 3), (11, 5), (12, 5), (10, 4)):
        t.px(x, y, BRASS)
    t.px(12, 3, (0, 0, 0, 0)); t.px(12, 4, (0, 0, 0, 0)); t.px(11, 3, BRASS_LIGHT)
    for (x, y) in ((2, 13), (3, 13), (2, 12)):
        t.px(x, y, BRASS_DARK)
    # thermometer bulb on the handle
    t.px(6, 10, hexc("#D21F1F")); t.px(7, 9, hexc("#FF4A4A")); t.px(5, 11, hexc("#8E1010"))
    return t


def logo():
    big = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    big.paste(reactor_side().im.resize((128, 128), Image.NEAREST), (0, 0))
    return big

# ----------------------------------------------------------------------------- models
def write_json(folder, name, data):
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, name + ".json"), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def faces(tex, uv=None, cull=None, skip=(), per=None):
    out = {}
    for d in ("north", "south", "east", "west", "up", "down"):
        if d in skip:
            continue
        f = {"texture": (per or {}).get(d, tex)}
        if uv is not None:
            f["uv"] = uv(d) if callable(uv) else uv
        if cull and d in cull:
            f["cullface"] = d
        out[d] = f
    return out


def el(fr, to, fcs, name=None):
    e = {"from": fr, "to": to, "faces": fcs}
    if name:
        e["name"] = name
    return e


def auto_uv(fr, to):
    """Uses the box' own projected coordinates for UVs (texture pixels map 1:1 to model pixels)."""
    x0, y0, z0 = fr
    x1, y1, z1 = to

    def uv(d):
        if d in ("north", "south"):
            return [x0, 16 - y1, x1, 16 - y0]
        if d in ("east", "west"):
            return [z0, 16 - y1, z1, 16 - y0]
        return [x0, z0, x1, z1]
    return uv


def box(fr, to, tex, per=None, cull=None, skip=(), name=None):
    return el(fr, to, faces(tex, auto_uv(fr, to), cull=cull, skip=skip, per=per), name)


def reactor_model():
    side, plate, trim, top, bottom = "#side", "#plate", "#trim", "#top", "#bottom"
    elements = [
        box([0, 0, 0], [16, 3, 16], trim, per={"up": bottom, "down": bottom}, cull=("north", "south", "east", "west", "down"), name="hazard_plinth"),
        box([1, 3, 2], [15, 13, 15], side, per={"north": "#viewport"}, name="core_vessel"),
        box([0, 13, 0], [16, 16, 16], plate, per={"up": top, "down": bottom}, cull=("north", "south", "east", "west", "up"), name="armored_cap"),
        box([0, 3, 0], [2, 13, 2], plate, name="pillar_nw"),
        box([14, 3, 0], [16, 13, 2], plate, name="pillar_ne"),
        box([0, 3, 14], [2, 13, 16], plate, name="pillar_sw"),
        box([14, 3, 14], [16, 13, 16], plate, name="pillar_se"),
        box([2, 7.5, 1], [14, 8.5, 2], "#plate", name="viewport_bar"),
        box([7.5, 3, 1], [8.5, 13, 2], "#plate", name="viewport_bar_v"),
        box([0.5, 12, 0.5], [15.5, 13, 15.5], trim, skip=("up", "down"), name="hazard_band"),
    ]
    return {
        "parent": "minecraft:block/block",
        "ambientocclusion": True,
        "textures": {
            "particle": f"{MOD}:block/reactor_side",
            "side": f"{MOD}:block/reactor_side",
            "plate": f"{MOD}:block/reactor_plate",
            "trim": f"{MOD}:block/reactor_trim",
            "top": f"{MOD}:block/reactor_top",
            "bottom": f"{MOD}:block/reactor_bottom",
            "viewport": f"{MOD}:block/reactor_viewport",
        },
        "elements": elements,
    }


def pipe_core(level):
    return {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{MOD}:block/heat_pipe_{level}", "pipe": f"{MOD}:block/heat_pipe_{level}",
                     "flange": f"{MOD}:block/heat_pipe_flange"},
        "elements": [
            el([5, 5, 5], [11, 11, 11], faces("#pipe", [5, 5, 11, 11]), "core"),
            el([4.5, 6, 6], [11.5, 10, 10], faces("#flange", [4, 6, 12, 10], skip=("north", "south")), "collar_x"),
        ],
    }


def pipe_arm(level):
    side = lambda d: [0, 6, 5, 10] if d in ("east", "west") else ([6, 0, 10, 5] if d in ("up", "down") else [6, 6, 10, 10])
    arm_faces = faces("#pipe", side, skip=("south",), per={"north": "#flange"})
    for d in ("up", "down"):
        arm_faces[d]["uv"] = [0, 6, 5, 10]
        arm_faces[d]["rotation"] = 90
    return {
        "textures": {"particle": f"{MOD}:block/heat_pipe_{level}", "pipe": f"{MOD}:block/heat_pipe_{level}",
                     "flange": f"{MOD}:block/heat_pipe_flange"},
        "elements": [
            el([6, 6, 0], [10, 10, 5], arm_faces, "arm"),
            el([5, 5, 0], [11, 11, 1], faces("#flange", auto_uv([5, 5, 0], [11, 11, 1]), cull=("north",)), "flange"),
        ],
    }


def pipe_item():
    arm_e = faces("#pipe", [0, 6, 16, 10], per={"east": "#flange", "west": "#flange"})
    return {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{MOD}:block/heat_pipe_cold", "pipe": f"{MOD}:block/heat_pipe_cold",
                     "flange": f"{MOD}:block/heat_pipe_flange"},
        "elements": [
            el([0, 6, 6], [16, 10, 10], arm_e, "pipe"),
            el([0, 5, 5], [1, 11, 11], faces("#flange", [5, 5, 11, 11]), "flange_w"),
            el([15, 5, 5], [16, 11, 11], faces("#flange", [5, 5, 11, 11]), "flange_e"),
            el([5, 5, 5], [11, 11, 11], faces("#pipe", [5, 5, 11, 11]), "core"),
        ],
    }


def radiator_model():
    F, G, W, C = "#frame", "#glass", "#water", "#fin"
    e = []
    for (x, z) in ((0, 0), (14, 0), (0, 14), (14, 14)):
        e.append(box([x, 0, z], [x + 2, 16, z + 2], F, name="post"))
    for y in (0, 14):
        e.append(box([2, y, 0], [14, y + 2, 2], F, name="rail_n"))
        e.append(box([2, y, 14], [14, y + 2, 16], F, name="rail_s"))
        e.append(box([0, y, 2], [2, y + 2, 14], F, name="rail_w"))
        e.append(box([14, y, 2], [16, y + 2, 14], F, name="rail_e"))
    for x in (4, 7.5, 11):
        e.append(box([x, 2, 2.5], [x + 1, 14, 13.5], C, name="copper_fin"))
    e.append(box([1.5, 2, 1.5], [14.5, 13.5, 14.5], W, name="water_core"))
    e.append(box([0.5, 0.5, 0.5], [15.5, 15.5, 15.5], G, name="glass_shell"))
    return {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:translucent",
        "ambientocclusion": False,
        "textures": {"particle": f"{MOD}:block/water_radiator_frame", "frame": f"{MOD}:block/water_radiator_frame",
                     "glass": f"{MOD}:block/water_radiator_glass", "water": f"{MOD}:block/water_radiator_water",
                     "fin": f"{MOD}:block/water_radiator_fin"},
        "elements": e,
    }


def steam_generator_model():
    return {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{MOD}:block/steam_generator_side", "side": f"{MOD}:block/steam_generator_side",
                     "top": f"{MOD}:block/steam_generator_top", "band": f"{MOD}:block/steam_generator_band",
                     "gauge": f"{MOD}:block/steam_generator_gauge", "base": f"{MOD}:block/reactor_bottom",
                     "flange": f"{MOD}:block/heat_pipe_flange"},
        "elements": [
            box([0, 0, 0], [16, 2, 16], "#base", cull=("north", "south", "east", "west", "down"), name="base_plate"),
            box([1, 2, 1], [15, 14, 15], "#side", per={"up": "#top", "down": "#base"}, name="boiler_drum"),
            box([0.5, 4, 0.5], [15.5, 5.5, 15.5], "#band", skip=("up", "down"), name="copper_band_low"),
            box([0.5, 10, 0.5], [15.5, 11.5, 15.5], "#band", skip=("up", "down"), name="copper_band_high"),
            box([5, 14, 5], [11, 15.5, 11], "#flange", name="steam_dome"),
            box([7, 15.5, 7], [9, 16, 9], "#band", name="safety_valve"),
            box([5, 6, 0.25], [11, 10, 1], "#band", per={"north": "#gauge"}, name="pressure_gauge"),
        ],
    }


def turbine_model():
    return {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{MOD}:block/turbine_housing", "housing": f"{MOD}:block/turbine_housing",
                     "front": f"{MOD}:block/turbine_front", "back": f"{MOD}:block/turbine_back",
                     "shaft": f"{MOD}:block/turbine_shaft", "band": f"{MOD}:block/steam_generator_band"},
        "elements": [
            box([1, 1, 3], [15, 15, 16], "#housing", per={"south": "#back"}, cull=("south",), name="housing"),
            box([0, 0, 1.5], [16, 16, 3], "#band", per={"north": "#front", "south": "#front"}, name="brass_flange"),
            box([0.5, 4, 5], [15.5, 5, 14], "#band", skip=("north", "south"), name="rib_low"),
            box([0.5, 11, 5], [15.5, 12, 14], "#band", skip=("north", "south"), name="rib_high"),
            el([6, 6, 0], [10, 10, 1.5], faces("#shaft", [6, 0, 10, 16], cull=("north",)), "shaft"),
        ],
    }

# ----------------------------------------------------------------------------- multiblock reactor (v0.1.0 multiblock)
def casing_side():
    """Heavy forged hull plate: thick bevel, corner rivets, hazard trim bands at the top/bottom block seams."""
    t = Tex(seed=200)
    t.brushed(0, 0, 15, 15, STEEL_DARK, var=8, streak=4)
    t.hazard(0, 0, 15, 1, phase=0, width=2)
    t.hazard(0, 14, 15, 15, phase=1, width=2)
    t.bevel(0, 2, 15, 13, STEEL_MID, GRIME, 1)
    t.bevel(1, 3, 14, 12, STEEL_LIGHT, STEEL_DARK, 1)
    for x in range(3, 13):  # horizontal weld seam
        t.px(x, 8, GRIME)
        t.px(x, 7, STEEL_MID)
    for (x, y) in ((2, 4), (12, 4), (2, 10), (12, 10)):
        t.rivet(x, y, heavy=True)
    t.grime(26)
    return t


def casing_top():
    t = armored_plate(201, base=STEEL_DARK)
    for i in range(3, 13):
        t.px(i, 7, GRIME); t.px(i, 8, STEEL_MID)
        t.px(7, i, GRIME); t.px(8, i, STEEL_MID)
    for (x, y) in ((5, 5), (10, 5), (5, 10), (10, 10)):
        t.px(x, y, BRASS_LIGHT); t.px(x + 1, y + 1, BRASS_DARK)
    t.grime(22)
    return t


def reactor_glass_tex():
    """Thick dark-steel armored border, bolts, reinforcement wires and cyan-tinted translucent glass."""
    t = Tex(seed=210)
    glass = hexc("#7FD6E0", 70)
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(glass, t.rng.randint(-6, 6)))
    for (x, y) in ((2 + i, 12 - i) for i in range(7)):  # diagonal reflections
        t.px(x, y, hexc("#E8FFFF", 130)); t.px(x + 1, y, hexc("#C8F4FA", 100))
    for (x, y) in ((8 + i, 13 - i) for i in range(4)):
        t.px(x, y, hexc("#E8FFFF", 110))
    for i in range(2, 14):  # reinforcement wire mesh
        if i % 4 == 0:
            for j in range(2, 14):
                t.px(i, j, hexc("#20303A", 190)); t.px(j, i, hexc("#20303A", 190))
    t.brushed(0, 0, 15, 1, STEEL_DARK); t.brushed(0, 14, 15, 15, STEEL_DARK)
    t.brushed(0, 0, 1, 15, STEEL_DARK); t.brushed(14, 0, 15, 15, STEEL_DARK)
    t.bevel(0, 0, 15, 15, STEEL_LIGHT, GRIME, 1)
    t.bevel(1, 1, 14, 14, GRIME, STEEL_MID, 1)
    for (x, y) in ((0, 0), (7, 0), (14, 0), (0, 7), (14, 7), (0, 14), (7, 14), (14, 14)):
        t.px(x, y, HAZARD_Y if (x + y) % 14 == 0 else STEEL_HI)
        t.px(x + 1, y + 1, GRIME)
    return t


def graphite_side():
    """Machined graphite with hexagonal grooves; the clamp bands are separate 3D elements."""
    t = Tex(seed=220)
    base = hexc("#2A2D30")
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(base, t.rng.randint(-5, 5)))
    for y in range(16):  # staggered hex groove lattice
        for x in range(16):
            row = y // 4
            off = 2 if row % 2 else 0
            if y % 4 == 0 or ((x + off) % 4 == 0 and y % 4 != 0):
                t.px(x, y, hexc("#16181A"))
            elif y % 4 == 1:
                t.px(x, y, hexc("#3C4044"))
    t.bevel(0, 0, 15, 15, hexc("#4A4F54"), hexc("#0E0F10"), 1)
    return t


def graphite_top():
    t = Tex(seed=221)
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(hexc("#26292C"), t.rng.randint(-5, 5)))
    for (cx, cy) in ((4, 4), (11, 4), (4, 11), (11, 11), (8, 8)):  # moderator channels
        for y in range(16):
            for x in range(16):
                d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                if d <= 1.6:
                    t.px(x, y, hexc("#0B0C0D"))
                elif d <= 2.3:
                    t.px(x, y, hexc("#454A4F"))
    t.bevel(0, 0, 15, 15, hexc("#4A4F54"), hexc("#0E0F10"), 1)
    return t


def clamp_band():
    t = Tex(seed=222)
    t.brushed(0, 0, 15, 15, BRASS, var=8)
    for y in range(16):
        t.px(0, y, BRASS_LIGHT); t.px(15, y, BRASS_DARK)
    for x in range(16):
        t.px(x, 0, BRASS_LIGHT); t.px(x, 15, BRASS_DARK)
    for (x, y) in ((3, 7), (12, 7)):
        t.px(x, y, STEEL_HI); t.px(x + 1, y + 1, GRIME)
    return t


def heat_port_face():
    """Casing plate with a recessed copper/steel thermal socket (aligned with the 5..11 heat pipe arm)."""
    t = casing_side()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 3.0:
                t.px(x, y, mix(GRIME, HOT_DARK, 0.25 * (1 - d / 3.0)))
            elif d <= 5.6:
                t.px(x, y, mix(COPPER_LIGHT, COPPER_DARK, (x + y) / 30.0))
            elif d <= 6.4:
                t.px(x, y, BRASS_DARK)
    for (x, y) in ((8, 2), (2, 8), (13, 8), (8, 13)):
        t.px(x, y, BRASS_LIGHT)
    return t


def port_flange():
    t = Tex(seed=231)
    t.brushed(0, 0, 15, 15, COPPER, var=10)
    t.bevel(0, 0, 15, 15, COPPER_LIGHT, COPPER_DARK, 1)
    t.bevel(5, 5, 10, 10, COPPER_DARK, COPPER_LIGHT, 1)
    t.rect(6, 6, 9, 9, GRIME)
    for (x, y) in ((2, 2), (12, 2), (2, 12), (12, 12)):
        t.rivet(x, y)
    return t


def controller_front():
    t = casing_side()
    t.trefoil(5, 5, 2.6)
    return t


def controller_screen(active, frame=0):
    t = Tex(seed=240 + frame)
    for y in range(16):
        for x in range(16):
            if active:
                c = mix(U_DEEP, U_DARK, 0.3 + 0.2 * math.sin((y + frame) * 1.3))
            else:
                c = hexc("#0F1712")
            t.px(x, y, shade(c, t.rng.randint(-4, 4)))
    if active:  # scrolling green telemetry bars + waveform
        for i, h in enumerate((5, 9, 7, 12, 10, 6, 11)):
            x = 2 + i * 2
            hh = max(2, (h + frame * 3 + i) % 12)
            for y in range(14 - hh, 14):
                t.px(x, y, U_GLOW if y > 14 - hh + 1 else hexc("#D8FFC8"))
        for x in range(16):
            y = 3 + int(1.5 + 1.5 * math.sin((x + frame * 2) / 2.0))
            t.px(x, y, U_MID)
    else:
        for x in range(2, 14, 3):
            t.px(x, 12, hexc("#22382A"))
    t.bevel(0, 0, 15, 15, GRIME, STEEL_MID, 1)
    return t


def scram_button():
    t = Tex(seed=250)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8) / 8.0
            t.px(x, y, mix(hexc("#FF5A4A"), hexc("#7A1010"), d))
    t.bevel(0, 0, 15, 15, hexc("#FF8A7A"), hexc("#4A0808"), 1)
    return t


def casing_model():
    return {"parent": "minecraft:block/cube_bottom_top",
            "textures": {"side": f"{MOD}:block/reactor_casing_side", "top": f"{MOD}:block/reactor_casing_top",
                         "bottom": f"{MOD}:block/reactor_casing_top", "particle": f"{MOD}:block/reactor_casing_side"}}


def glass_model():
    return {"parent": "minecraft:block/cube_all", "render_type": "minecraft:translucent",
            "textures": {"all": f"{MOD}:block/reactor_glass", "particle": f"{MOD}:block/reactor_glass"}}


def graphite_model():
    S, T, B = "#side", "#top", "#band"
    e = [box([0, 0, 0], [16, 16, 16], S, per={"up": T, "down": T}, cull=("north", "south", "east", "west", "up", "down"), name="graphite_body")]
    for (y0, y1) in ((2, 4), (12, 14)):
        e.append(box([-0.25, y0, -0.25], [16.25, y1, 16.25], B, skip=("up", "down"), name="clamp_band"))
    for (x, z) in ((-0.5, 7), (16, 7), (7, -0.5), (7, 16)):  # clamp bolts
        e.append(box([x, 12.25, z], [x + 0.5 if x != 7 else x + 2, 13.75, z + 2 if x != 7 else z + 0.5], B, name="clamp_bolt"))
    return {"parent": "minecraft:block/block", "ambientocclusion": True,
            "textures": {"particle": f"{MOD}:block/graphite_moderator_side", "side": f"{MOD}:block/graphite_moderator_side",
                         "top": f"{MOD}:block/graphite_moderator_top", "band": f"{MOD}:block/graphite_clamp_band"},
            "elements": e}


def heat_port_model():
    C, F, P, T = "#casing", "#face", "#flange", "#top"
    e = [
        box([0, 0, 0], [16, 16, 16], C, per={"north": F, "up": T, "down": T}, cull=("north", "south", "east", "west", "up", "down"), name="hull"),
        box([3, 3, -1], [13, 13, 0], P, skip=("south",), name="copper_flange"),
        box([5.5, 5.5, -1.75], [10.5, 10.5, -1], "#socket", skip=("south",), name="thermal_socket"),
    ]
    return {"parent": "minecraft:block/block", "ambientocclusion": True,
            "textures": {"particle": f"{MOD}:block/reactor_casing_side", "casing": f"{MOD}:block/reactor_casing_side",
                         "top": f"{MOD}:block/reactor_casing_top", "face": f"{MOD}:block/reactor_heat_port_face",
                         "flange": f"{MOD}:block/reactor_heat_port_flange", "socket": f"{MOD}:block/heat_pipe_flange"},
            "elements": e}


def controller_model():
    C, F, T, SC, BT, TR = "#casing", "#front", "#top", "#screen", "#button", "#trim"
    e = [
        box([0, 0, 0], [16, 16, 16], C, per={"north": F, "up": T, "down": T}, cull=("north", "south", "east", "west", "up", "down"), name="hull"),
        box([7.5, 7.5, -0.75], [14.5, 14.5, 0], TR, skip=("south",), name="screen_bezel"),
        box([8, 8, -1], [14, 14, -0.75], SC, skip=("south",), name="screen"),
        box([10, 2, -1.25], [13.5, 5.5, 0], BT, skip=("south",), name="scram_button"),
        box([2, 2, -0.5], [8, 3, 0], TR, skip=("south",), name="hazard_rail"),
    ]
    return {"parent": "minecraft:block/block", "ambientocclusion": True,
            "textures": {"particle": f"{MOD}:block/reactor_casing_side", "casing": f"{MOD}:block/reactor_casing_side",
                         "top": f"{MOD}:block/reactor_casing_top", "front": f"{MOD}:block/reactor_controller_front",
                         "screen": f"{MOD}:block/reactor_controller_screen", "button": f"{MOD}:block/reactor_scram_button",
                         "trim": f"{MOD}:block/reactor_trim"},
            "elements": e}


def multiblock_assets():
    casing_side().save(TEX_BLOCK, "reactor_casing_side")
    casing_top().save(TEX_BLOCK, "reactor_casing_top")
    reactor_glass_tex().save(TEX_BLOCK, "reactor_glass")
    graphite_side().save(TEX_BLOCK, "graphite_moderator_side")
    graphite_top().save(TEX_BLOCK, "graphite_moderator_top")
    clamp_band().save(TEX_BLOCK, "graphite_clamp_band")
    heat_port_face().save(TEX_BLOCK, "reactor_heat_port_face")
    port_flange().save(TEX_BLOCK, "reactor_heat_port_flange")
    controller_front().save(TEX_BLOCK, "reactor_controller_front")
    controller_screen(False).save(TEX_BLOCK, "reactor_controller_screen")
    animated(lambda f: controller_screen(True, f), 4, "reactor_controller_screen_active", TEX_BLOCK, frametime=6)
    scram_button().save(TEX_BLOCK, "reactor_scram_button")

    write_json(MODELS_BLOCK, "reactor_casing", casing_model())
    write_json(MODELS_BLOCK, "reactor_glass", glass_model())
    write_json(MODELS_BLOCK, "graphite_moderator_block", graphite_model())
    write_json(MODELS_BLOCK, "reactor_heat_port", heat_port_model())
    write_json(MODELS_BLOCK, "reactor", controller_model())
    write_json(MODELS_BLOCK, "reactor_on", {"parent": f"{MOD}:block/reactor",
                                             "textures": {"screen": f"{MOD}:block/reactor_controller_screen_active"}})
    for b in ("reactor_casing", "reactor_glass", "graphite_moderator_block"):
        write_json(BLOCKSTATES, b, {"variants": {"": {"model": f"{MOD}:block/{b}"}}})
    rot6 = {"north": {}, "south": {"y": 180}, "east": {"y": 90}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
    write_json(BLOCKSTATES, "reactor_heat_port", {"variants": {
        f"facing={f}": dict({"model": f"{MOD}:block/reactor_heat_port"}, **r) for f, r in rot6.items()}})
    for b in ("reactor_casing", "reactor_glass", "graphite_moderator_block", "reactor_heat_port"):
        write_json(MODELS_ITEM, b, {"parent": f"{MOD}:block/{b}"})


# ----------------------------------------------------------------------------- main
def main():
    os.makedirs(TEX_BLOCK, exist_ok=True)
    os.makedirs(TEX_ITEM, exist_ok=True)
    # block textures
    reactor_side().save(TEX_BLOCK, "reactor_side")
    reactor_plate().save(TEX_BLOCK, "reactor_plate")
    reactor_top().save(TEX_BLOCK, "reactor_top")
    reactor_bottom().save(TEX_BLOCK, "reactor_bottom")
    reactor_trim().save(TEX_BLOCK, "reactor_trim")
    viewport(False).save(TEX_BLOCK, "reactor_viewport")
    animated(lambda f: viewport(True, f), 4, "reactor_viewport_active", TEX_BLOCK, frametime=5)
    heat_pipe("cold").save(TEX_BLOCK, "heat_pipe_cold")
    heat_pipe("warm").save(TEX_BLOCK, "heat_pipe_warm")
    animated(lambda f: heat_pipe("hot", f), 3, "heat_pipe_hot", TEX_BLOCK, frametime=6)
    heat_pipe_flange().save(TEX_BLOCK, "heat_pipe_flange")
    radiator_frame().save(TEX_BLOCK, "water_radiator_frame")
    radiator_glass().save(TEX_BLOCK, "water_radiator_glass")
    animated(radiator_water, 4, "water_radiator_water", TEX_BLOCK, frametime=4)
    radiator_fin().save(TEX_BLOCK, "water_radiator_fin")
    steam_side().save(TEX_BLOCK, "steam_generator_side")
    steam_top().save(TEX_BLOCK, "steam_generator_top")
    steam_band().save(TEX_BLOCK, "steam_generator_band")
    steam_gauge().save(TEX_BLOCK, "steam_generator_gauge")
    turbine_housing().save(TEX_BLOCK, "turbine_housing")
    turbine_front().save(TEX_BLOCK, "turbine_front")
    turbine_back().save(TEX_BLOCK, "turbine_back")
    turbine_shaft().save(TEX_BLOCK, "turbine_shaft")
    animated(corium, 4, "corium", TEX_BLOCK, frametime=8)
    # item textures
    diag_rod(100, U_MID, U_GLOW, U_DARK).save(TEX_ITEM, "uranium_fuel_rod")
    diag_rod(101, hexc("#4C5A4A"), hexc("#6E7C6B"), hexc("#2C352B")).save(TEX_ITEM, "depleted_fuel_rod")
    diag_rod(102, hexc("#3B3F45"), hexc("#9AA3AD"), hexc("#1A1C20"), cap=hexc("#C23B3B"), tag=False).save(TEX_ITEM, "control_rod")
    graphite().save(TEX_ITEM, "graphite_moderator")
    wrench().save(TEX_ITEM, "thermal_wrench")
    logo().save(os.path.join(RES, "fissioncore_logo.png"))

    # block models
    write_json(MODELS_BLOCK, "reactor", reactor_model())
    write_json(MODELS_BLOCK, "reactor_on", {"parent": f"{MOD}:block/reactor",
                                             "textures": {"viewport": f"{MOD}:block/reactor_viewport_active"}})
    for lvl in ("cold", "warm", "hot"):
        write_json(MODELS_BLOCK, f"heat_pipe_core_{lvl}", pipe_core(lvl))
        write_json(MODELS_BLOCK, f"heat_pipe_arm_{lvl}", pipe_arm(lvl))
    write_json(MODELS_BLOCK, "heat_pipe_inventory", pipe_item())
    write_json(MODELS_BLOCK, "water_radiator", radiator_model())
    write_json(MODELS_BLOCK, "steam_generator", steam_generator_model())
    write_json(MODELS_BLOCK, "kinetic_steam_turbine", turbine_model())
    write_json(MODELS_BLOCK, "corium", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{MOD}:block/corium"}})

    # blockstates
    hy = {"north": 0, "east": 90, "south": 180, "west": 270}
    write_json(BLOCKSTATES, "reactor", {"variants": {
        f"active={a},facing={f}": dict({"model": f"{MOD}:block/reactor" + ("_on" if a == "true" else "")},
                                      **({"y": r} if r else {}))
        for a in ("false", "true") for f, r in hy.items()}})
    write_json(BLOCKSTATES, "steam_generator", {"variants": {
        f"facing={f}": dict({"model": f"{MOD}:block/steam_generator"}, **({"y": r} if r else {})) for f, r in hy.items()}})
    rot6 = {"north": {}, "south": {"y": 180}, "east": {"y": 90}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
    write_json(BLOCKSTATES, "kinetic_steam_turbine", {"variants": {
        f"facing={f}": dict({"model": f"{MOD}:block/kinetic_steam_turbine"}, **r) for f, r in rot6.items()}})
    multipart = []
    for lvl in ("cold", "warm", "hot"):
        multipart.append({"when": {"heat_level": lvl}, "apply": {"model": f"{MOD}:block/heat_pipe_core_{lvl}"}})
        for d, r in rot6.items():
            multipart.append({"when": {d: "true", "heat_level": lvl},
                              "apply": dict({"model": f"{MOD}:block/heat_pipe_arm_{lvl}"}, **r)})
    write_json(BLOCKSTATES, "heat_pipe", {"multipart": multipart})
    write_json(BLOCKSTATES, "water_radiator", {"variants": {"": {"model": f"{MOD}:block/water_radiator"}}})
    write_json(BLOCKSTATES, "corium", {"variants": {"": {"model": f"{MOD}:block/corium"}}})

    # item models
    for b in ("reactor", "water_radiator", "steam_generator", "kinetic_steam_turbine", "corium"):
        write_json(MODELS_ITEM, b, {"parent": f"{MOD}:block/{b}"})
    write_json(MODELS_ITEM, "heat_pipe", {"parent": f"{MOD}:block/heat_pipe_inventory"})
    for i in ("uranium_fuel_rod", "depleted_fuel_rod", "control_rod", "graphite_moderator"):
        write_json(MODELS_ITEM, i, {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{i}"}})
    write_json(MODELS_ITEM, "thermal_wrench", {"parent": "minecraft:item/handheld",
                                               "textures": {"layer0": f"{MOD}:item/thermal_wrench"}})
    multiblock_assets()  # overrides the old single-block reactor model with the controller model
    print("FissionCore assets generated in", ASSETS)


if __name__ == "__main__":
    main()
