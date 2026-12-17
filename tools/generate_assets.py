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

# Create industrial + nuclear palette
STEEL_DARK = hexc("#8E98A3")
STEEL = hexc("#A3ACB6")
STEEL_MID = hexc("#BCC4CC")
STEEL_LIGHT = hexc("#D2D8DF")
STEEL_HI = hexc("#E6EBF0")
GRIME = hexc("#6F7884")          # seams
RUST = hexc("#B38332")
RUST_LIGHT = hexc("#D9AA4E")
RUST_DARK = hexc("#9A7030")
RUST_HI = hexc("#EBC878")
HAZARD_Y = hexc("#F0C646")
HAZARD_Y_DARK = hexc("#C9A232")
HAZARD_K = hexc("#2B3038")
U_GLOW = hexc("#47F556")
U_MID = hexc("#2AD13C")
U_DARK = hexc("#1E9A2C")
U_DEEP = hexc("#14601E")
COPPER = hexc("#C77D4E")
COPPER_LIGHT = hexc("#E09A6A")
COPPER_DARK = hexc("#9E5A33")
BRASS = hexc("#D9AA4E")
BRASS_MID = hexc("#C99A40")
BRASS_LIGHT = hexc("#EBC878")
BRASS_DARK = hexc("#B38332")
HOT = hexc("#FF6A1A")
HOT_LIGHT = hexc("#FFB347")
HOT_DARK = hexc("#9C2E0B")
RED = hexc("#C8231E")
RED_LIGHT = hexc("#FF5A4A")
RED_DARK = hexc("#6E1010")
AMBER = hexc("#FFB000")
WATER = hexc("#3F88E8", 175)
WATER_LIGHT = hexc("#8EC9FF", 185)
WATER_DARK = hexc("#2E6FC9", 175)
WATER_MID = hexc("#569FF5", 178)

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
        """Horizontally brushed metal (subtle, clean)."""
        var, streak = max(1, var // 4), max(1, streak // 3)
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
        return  # clean Create: New Age look: no grime / rust speckles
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



# ============================================================================= reused helpers (pipes, items)
def animated(fn, frames, name, folder, frametime=4, interpolate=True):
    strip = Tex(16, 16 * frames)
    for f in range(frames):
        strip.im.paste(fn(f).im, (0, 16 * f))
    strip.save(folder, name, frames=frames, frametime=frametime, interpolate=interpolate)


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



# ============================================================================= generic model helpers
DIRS = ["north", "south", "east", "west", "up", "down"]
OPP = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}
AXIS = {"east": 0, "west": 0, "up": 1, "down": 1, "south": 2, "north": 2}
POS = {"east": True, "west": False, "up": True, "down": False, "south": True, "north": False}
ROT4 = {"north": 0, "east": 90, "south": 180, "west": 270}
ROT6 = {"north": {}, "south": {"y": 180}, "east": {"y": 90}, "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
BLOCK_PARENT = "minecraft:block/block"


def T(name):
    return f"{MOD}:block/{name}"


def default_uv(face, fr, to):
    """Vanilla projected UV (texture pixel == block pixel), clamped into the sprite."""
    x0, y0, z0 = fr
    x1, y1, z1 = to
    if face == "down":
        uv = [x0, 16 - z1, x1, 16 - z0]
    elif face == "up":
        uv = [x0, z0, x1, z1]
    elif face == "north":
        uv = [16 - x1, 16 - y1, 16 - x0, 16 - y0]
    elif face == "south":
        uv = [x0, 16 - y1, x1, 16 - y0]
    elif face == "west":
        uv = [z0, 16 - y1, z1, 16 - y0]
    else:
        uv = [16 - z1, 16 - y1, 16 - z0, 16 - y0]
    uv = [max(0.0, min(16.0, float(v))) for v in uv]
    for a, b in ((0, 2), (1, 3)):
        if uv[b] - uv[a] < 1.0:
            if uv[a] >= 15.0:
                uv[a] = uv[b] - 1.0
            else:
                uv[b] = uv[a] + 1.0
    return [round(v, 3) for v in uv]


def touches(face, fr, to):
    return ((face == "north" and fr[2] <= 0) or (face == "south" and to[2] >= 16) or
            (face == "west" and fr[0] <= 0) or (face == "east" and to[0] >= 16) or
            (face == "down" and fr[1] <= 0) or (face == "up" and to[1] >= 16))


def cube(fr, to, tex, faces_=None, cull="auto", uvs=None, light=None, name=None, rot=None):
    """Element with projected UVs. tex: '#var' or {face: '#var' | None}."""
    e = {"from": [round(v, 3) for v in fr], "to": [round(v, 3) for v in to], "faces": {}}
    for f in (faces_ or DIRS):
        t = tex.get(f) if isinstance(tex, dict) else tex
        if t is None:
            continue
        face = {"uv": (uvs or {}).get(f) or default_uv(f, fr, to), "texture": t}
        if (cull == "auto" and touches(f, fr, to)) or (isinstance(cull, (list, tuple, set)) and f in cull):
            face["cullface"] = f
        e["faces"][f] = face
    if light:
        e["neoforge_data"] = {"block_light": light, "sky_light": light}
    if name:
        e["name"] = name
    if rot:
        e["rotation"] = rot
    return e


# ============================================================================= connected-texture geometry
def edges_of(face):
    return [d for d in DIRS if AXIS[d] != AXIS[face]]


def corner_pairs(face):
    es = edges_of(face)
    return [(a, b) for i, a in enumerate(es) for b in es[i + 1:] if AXIS[a] != AXIS[b]]


def slab(face, depth):
    fr, to = [0.0, 0.0, 0.0], [16.0, 16.0, 16.0]
    a = AXIS[face]
    if POS[face]:
        fr[a], to[a] = 16.0, 16.0 + depth
    else:
        fr[a], to[a] = -depth, 0.0
    return fr, to


def restrict(fr, to, edge, width):
    a = AXIS[edge]
    if POS[edge]:
        fr[a] = 16.0 - width
    else:
        to[a] = width


def strip_el(face, edge, width, depth, tex="#strip"):
    fr, to = slab(face, depth)
    restrict(fr, to, edge, width)
    return cube(fr, to, tex, faces_=[f for f in DIRS if f != OPP[face]], name=f"frame_{face}_{edge}")


def corner_el(face, e1, e2, size, depth, tex="#corner"):
    fr, to = slab(face, depth)
    restrict(fr, to, e1, size)
    restrict(fr, to, e2, size)
    return cube(fr, to, tex, faces_=[f for f in DIRS if f != OPP[face]], name=f"cap_{face}_{e1}_{e2}")


class CTM:
    """Connected textures: seamless base + exterior frame strips/corner caps toggled by the 6 connection props."""

    def __init__(self, prefix, frame_tex, corner_tex, particle, width, depth=0.25, corner=4, cdepth=0.5,
                 render_type=None):
        self.prefix, self.frame, self.corner, self.particle = prefix, frame_tex, corner_tex, particle
        self.width, self.depth, self.csize, self.cdepth, self.rt = width, depth, corner, cdepth, render_type

    def _model(self, elements, textures):
        m = {"parent": BLOCK_PARENT, "textures": dict({"particle": T(self.particle)}, **textures), "elements": elements}
        if self.rt:
            m["render_type"] = self.rt
        return m

    def write_parts(self):
        for f in DIRS:
            for e in edges_of(f):
                write_json(MODELS_BLOCK, f"{self.prefix}_frame_{f}_{e}",
                           self._model([strip_el(f, e, self.width, self.depth)], {"strip": T(self.frame)}))
            for e1, e2 in corner_pairs(f):
                write_json(MODELS_BLOCK, f"{self.prefix}_cap_{f}_{e1}_{e2}",
                           self._model([corner_el(f, e1, e2, self.csize, self.cdepth)], {"corner": T(self.corner)}))

    def multipart(self):
        parts = []
        for f in DIRS:
            for e in edges_of(f):
                parts.append({"when": {f: "false", e: "false"}, "apply": {"model": T(f"{self.prefix}_frame_{f}_{e}")}})
            for e1, e2 in corner_pairs(f):
                parts.append({"when": {f: "false", e1: "false", e2: "false"},
                              "apply": {"model": T(f"{self.prefix}_cap_{f}_{e1}_{e2}")}})
        return parts

    def all_frame_elements(self):
        els = []
        for f in DIRS:
            for e in edges_of(f):
                els.append(strip_el(f, e, self.width, self.depth))
            for e1, e2 in corner_pairs(f):
                els.append(corner_el(f, e1, e2, self.csize, self.cdepth))
        return els

    def item_model(self, base_elements, base_textures):
        tex = dict(base_textures)
        tex.update({"strip": T(self.frame), "corner": T(self.corner)})
        return self._model(base_elements + self.all_frame_elements(), tex)


# ============================================================================= texture building blocks
def plate(t, x0, y0, x1, y1, base=STEEL, var=6, streak=3):
    t.brushed(x0, y0, x1, y1, base, var=var, streak=streak)


def bolt(t, x, y, c=STEEL_HI, ring=GRIME):
    """2x2 domed hex bolt."""
    t.px(x, y, c)
    t.px(x + 1, y, mix(c, STEEL_LIGHT, 0.5))
    t.px(x, y + 1, mix(c, STEEL_LIGHT, 0.6))
    t.px(x + 1, y + 1, ring)


def brass_bolt(t, x, y):
    bolt(t, x, y, BRASS_LIGHT, BRASS_DARK)


def rust_drip(t, x, y, length, strength=0.7):
    return  # clean look
    for i in range(length):
        k = strength * (1.0 - i / float(length + 1))
        c = t.get(x, (y + i) % t.h)
        t.px(x, (y + i) % t.h, mix(c, RUST if i % 2 == 0 else RUST_LIGHT, k))
        if i == 0:
            t.px(x + 1, y, mix(t.get((x + 1) % t.w, y), RUST_DARK, k * 0.6))


def rust_patch(t, cx, cy, r, rng):
    return  # clean look
    for y in range(int(cy - r - 1), int(cy + r + 2)):
        for x in range(int(cx - r - 1), int(cx + r + 2)):
            d = math.hypot(x - cx, y - cy) + rng.random() * 0.9
            if d <= r:
                c = t.get(x % t.w, y % t.h)
                pick = RUST_HI if d < r * 0.3 else (RUST_LIGHT if d < r * 0.65 else RUST_DARK)
                t.px(x % t.w, y % t.h, mix(c, pick, 0.75))


def weather(t, n, rust=True):
    t.grime(n, rust=rust)


def write_tex(t, name, folder=None):
    t.save(folder or TEX_BLOCK, name)


def animate(fn, frames, name, frametime=4, interpolate=False, folder=None):
    strip = Tex(16, 16 * frames)
    for f in range(frames):
        strip.im.paste(fn(f).im, (0, 16 * f))
    strip.save(folder or TEX_BLOCK, name, frames=frames, frametime=frametime, interpolate=interpolate)


# ============================================================================= reactor casing (forged shell)
def casing_base(stencil=False):
    """Seamless forged steel plating: staggered 16x8 plates, horizontal weld seam, bolts, rust drips."""
    t = Tex(seed=101)
    plate(t, 0, 0, 15, 15, STEEL)
    for x in range(16):
        t.px(x, 7, shade(STEEL_LIGHT, -6))          # top plate lower lip highlight
        t.px(x, 8, GRIME)                           # weld seam
        t.px(x, 9, shade(STEEL_DARK, 4))
    for y in range(0, 7):
        t.px(11, y, GRIME)
        t.px(12, y, STEEL_MID)
    for y in range(9, 16):
        t.px(3, y, GRIME)
        t.px(4, y, STEEL_MID)
    for (x, y) in ((9, 2), (13, 2), (9, 5), (13, 5), (1, 11), (5, 11), (1, 14), (5, 14)):
        bolt(t, x, y)
    rng = random.Random(102)
    rust_drip(t, 13, 7, 0)
    rust_drip(t, 9, 7, 5, 0.55)
    rust_drip(t, 13, 4, 3, 0.5)
    rust_drip(t, 5, 13, 3, 0.6)
    rust_patch(t, 7.5, 12.5, 1.8, rng)
    rust_patch(t, 1.5, 3.5, 1.2, rng)
    weather(t, 22)
    if stencil:  # worn yellow trefoil stencil
        st = Tex(seed=103)
        st.trefoil(5.0, 3.8, 2.6)
        for y in range(16):
            for x in range(16):
                c = st.get(x, y)
                if c[3] and (x + y * 3) % 7 != 0:
                    t.px(x, y, mix(t.get(x, y), c, 0.78))
    return t


def shell_frame():
    """Exterior perimeter band of the shell (used only where the shell ends): hazard chevrons + seam."""
    t = Tex(seed=110)
    plate(t, 0, 0, 15, 15, STEEL_DARK)
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y)
            if d == 0:
                t.px(x, y, shade(STEEL_LIGHT, t.rng.randint(-6, 4)))
            elif d in (1, 2):
                on = ((x + y) // 2) % 2 == 0
                c = HAZARD_Y if on else HAZARD_K
                t.px(x, y, shade(c, t.rng.randint(-10, 3)))
            elif d == 3:
                t.px(x, y, GRIME)
    for i in (1, 6, 9, 14):  # scuffs
        t.px(i, 1, mix(t.get(i, 1), STEEL_MID, 0.6))
        t.px(14, i, mix(t.get(14, i), RUST, 0.5))
    return t


def shell_corner():
    """Forged corner caps: brass-trimmed steel blocks with a heavy bolt (sampled per corner)."""
    t = Tex(seed=120)
    plate(t, 0, 0, 15, 15, STEEL)
    for (x0, y0) in ((0, 0), (12, 0), (0, 12), (12, 12)):
        t.brushed(x0, y0, x0 + 3, y0 + 3, STEEL_MID, var=6)
        t.bevel(x0, y0, x0 + 3, y0 + 3, STEEL_HI, GRIME)
        brass_bolt(t, x0 + 1, y0 + 1)
    t.grime(6)
    return t


# ============================================================================= controller console
def console(active):
    """Front of the controller: recessed instrument panel set into the same forged plating."""
    t = casing_base()
    rng = random.Random(130)
    t.brushed(2, 2, 13, 13, STEEL_DARK, var=4, streak=2)
    t.bevel(1, 1, 14, 14, GRIME, STEEL_LIGHT)                   # recess: dark top-left, lit bottom-right
    t.bevel(2, 2, 13, 13, shade(STEEL_DARK, -6), STEEL_MID)
    # brass bezel around the CRT (CRT itself is a 3D element)
    t.rect(2, 2, 13, 8, BRASS_MID)
    t.bevel(2, 2, 13, 8, BRASS_LIGHT, BRASS_DARK)
    t.rect(3, 3, 12, 7, GRIME)
    # SCRAM hazard base area (3D button sits on top), left-bottom
    t.hazard(3, 9, 6, 12, phase=1, width=1)
    # status LEDs (green / amber / red)
    leds = [(8, 10, U_GLOW if active else U_DARK), (10, 10, AMBER if active else hexc("#5A4210")),
            (12, 10, hexc("#5A1010") if active else RED)]
    for (x, y, c) in leds:
        t.px(x, y, c)
        t.px(x, y - 1, GRIME)
    # bar gauge
    for x in range(8, 13):
        t.px(x, 12, U_MID if (active and x < 12) else (U_DEEP if not active else GRIME))
    t.px(7, 12, BRASS_DARK)
    t.px(13, 12, BRASS_DARK)
    # brass push buttons
    t.px(8, 13, BRASS_LIGHT)
    t.px(10, 13, BRASS_LIGHT)
    t.px(12, 13, BRASS)
    t.px(9, 13, BRASS_DARK)
    t.px(11, 13, BRASS_DARK)
    # tiny trefoil plate top-right on the bezel
    t.px(12, 9, HAZARD_Y)
    t.px(13, 9, HAZARD_Y_DARK)
    return t


def screen(active, frame=0):
    """CRT content in the top 16x8 of the sprite (the screen element maps uv 0..16 x 0..8)."""
    t = Tex(seed=140)
    for y in range(16):
        for x in range(16):
            base = hexc("#08140A") if active else hexc("#070B08")
            t.px(x, y, shade(base, 3 if y % 2 == 0 else -2))
    if active:
        # moving sine trace
        for x in range(1, 15):
            y = 4 + int(round(2.2 * math.sin((x + frame * 2) / 15.0 * 2 * math.pi)))
            t.px(x, y, U_GLOW)
            t.px(x, y + 1, mix(U_DARK, hexc("#08140A"), 0.3))
        # power bars at the right edge, changing with frame
        for i, x in enumerate((12, 13, 14)):
            hgt = 2 + (frame + i * 3) % 5
            for y in range(7 - hgt, 7):
                t.px(x, y, U_MID if y > 3 else U_GLOW)
        # text row
        for x in range(1, 9):
            if (x + frame) % 3:
                t.px(x, 1, U_DARK)
        t.px(1 + frame % 8, 6, U_GLOW)
    else:
        for x in range(2, 14):
            t.px(x, 4, hexc("#123A16"))
        if frame % 2 == 0:
            t.px(2, 2, U_DARK)
            t.px(3, 2, U_DARK)
    # glass glare & rounded CRT corners
    t.px(1, 1, mix(t.get(1, 1), hexc("#C8FFD0"), 0.25))
    t.px(2, 1, mix(t.get(2, 1), hexc("#C8FFD0"), 0.15))
    for (x, y) in ((0, 0), (15, 0), (0, 7), (15, 7)):
        t.px(x, y, GRIME)
    return t


def scram_cap():
    t = Tex(seed=150)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 6.0, y - 6.0)
            t.px(x, y, shade(mix(RED_LIGHT, RED_DARK, min(1.0, d / 14.0)), t.rng.randint(-6, 6)))
    return t


def hazard_tex(seed=151):
    t = Tex(seed=seed)
    t.hazard(0, 0, 15, 15, width=3)
    t.bevel(0, 0, 15, 15, HAZARD_Y_DARK, GRIME)
    return t


def brass_tex(seed=152):
    t = Tex(seed=seed)
    t.brushed(0, 0, 15, 15, BRASS, var=10, streak=4)
    for x in range(16):
        t.px(x, 0, BRASS_LIGHT)
        t.px(x, 15, BRASS_DARK)
    return t


# ============================================================================= armoured glass
def glass_core():
    """Seamless wired reactor glass (translucent, diagonal reinforcement mesh)."""
    t = Tex(seed=160)
    for y in range(16):
        for x in range(16):
            t.px(x, y, (150, 200, 175, 46))
    for y in range(16):
        for x in range(16):
            if (x + y) % 8 == 0 or (x - y) % 8 == 0:
                t.px(x, y, (40, 48, 56, 150))
    for i in range(4):  # glare streaks
        t.px(3 + i, 2 + i, (220, 255, 235, 110))
        t.px(10 + i // 2, 9 + i, (220, 255, 235, 70))
    return t


def glass_frame():
    t = Tex(seed=170)
    plate(t, 0, 0, 15, 15, STEEL_MID)
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y)
            if d == 0:
                t.px(x, y, STEEL_HI)
            elif d == 1:
                t.px(x, y, shade(STEEL_MID, t.rng.randint(-6, 6)))
            elif d == 2:
                t.px(x, y, GRIME)
    for i in (3, 7, 11):  # bolts along the band
        for (x, y) in ((i, 1), (1, i), (i + 1, 14), (14, i + 1)):
            t.px(x, y, BRASS_LIGHT)
    rng = random.Random(171)
    for _ in range(6):
        x, y = rng.randint(0, 15), rng.choice((0, 1, 14, 15))
        t.px(x, y, RUST_LIGHT)
        t.px(y, x, RUST)
    return t


def glass_corner():
    t = shell_corner()
    return t


# ============================================================================= water radiator
def radiator_water(frame):
    """Clean translucent Minecraft-like water: smooth diagonal swell + soft shimmer, no speckles."""
    t = Tex(seed=180)
    for y in range(16):
        for x in range(16):
            w = 0.5 + 0.5 * math.sin((x * 0.5 + y + frame * 2) / 16.0 * 2 * math.pi)
            c = mix(WATER_DARK, WATER_MID, 0.35 + 0.5 * w)
            t.px(x, y, c)
    for i in range(5):  # soft shimmer streak, moves with the frame
        x = (3 + i + frame * 2) % 16
        y = (4 + i // 2 + frame) % 16
        t.px(x, y, mix(t.get(x, y), WATER_LIGHT, 0.55))
        x2 = (11 + i + frame * 2) % 16
        y2 = (11 + i // 2 + frame) % 16
        t.px(x2, y2, mix(t.get(x2, y2), WATER_LIGHT, 0.4))
    return t


def radiator_fin():
    """Seamless vertical copper fin (continues across stacked radiators)."""
    t = Tex(seed=190)
    for y in range(16):
        for x in range(16):
            band = (y % 4)
            c = [COPPER_LIGHT, COPPER, COPPER, COPPER_DARK][band]
            t.px(x, y, shade(c, t.rng.randint(-6, 6)))
    for y in range(0, 16, 4):
        for x in range(16):
            if (x * 7 + y) % 11 == 0:
                t.px(x, y, mix(t.get(x, y), hexc("#4F8F6A"), 0.5))  # verdigris
    return t


def radiator_frame():
    t = Tex(seed=200)
    plate(t, 0, 0, 15, 15, STEEL)
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y)
            if d == 0:
                t.px(x, y, COPPER_LIGHT)
            elif d == 1:
                t.px(x, y, shade(COPPER, t.rng.randint(-8, 6)))
            elif d == 2:
                t.px(x, y, COPPER_DARK)
    for i in (2, 6, 10, 13):
        for (x, y) in ((i, 1), (1, i), (i, 14), (14, i)):
            t.px(x, y, BRASS_LIGHT)
    return t


def radiator_corner():
    t = Tex(seed=210)
    t.brushed(0, 0, 15, 15, BRASS, var=8)
    for (x0, y0) in ((0, 0), (12, 0), (0, 12), (12, 12)):
        t.bevel(x0, y0, x0 + 3, y0 + 3, BRASS_LIGHT, BRASS_DARK)
        bolt(t, x0 + 1, y0 + 1, STEEL_HI, GRIME)
    return t


# ============================================================================= heat port
def heat_port_face():
    t = casing_base()
    rng = random.Random(220)
    # hazard ring
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if 6.0 <= d < 7.4:
                ang = math.atan2(y + 0.5 - 8, x + 0.5 - 8)
                on = int((ang + math.pi) / (math.pi / 6)) % 2 == 0
                t.px(x, y, HAZARD_Y if on else HAZARD_K)
            elif 4.2 <= d < 6.0:
                t.px(x, y, mix(COPPER_DARK, COPPER_LIGHT, 0.3 + 0.5 * (x + y) / 30.0))
            elif d < 4.2:
                t.px(x, y, mix(hexc("#2A1408"), HOT, max(0.0, 0.6 - d / 7.0)))
    for (x, y) in ((7, 2), (2, 7), (12, 7), (7, 12)):
        brass_bolt(t, x, y)
    t.px(7, 7, HOT_LIGHT)
    t.px(8, 8, HOT)
    return t


def copper_tex(seed=230):
    t = Tex(seed=seed)
    t.brushed(0, 0, 15, 15, COPPER, var=10, streak=4)
    t.bevel(0, 0, 15, 15, COPPER_LIGHT, COPPER_DARK)
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        brass_bolt(t, x, y)
    return t


# ============================================================================= steam generator
def sg_base():
    t = Tex(seed=300)
    plate(t, 0, 0, 15, 15, STEEL_MID)
    t.bevel(0, 0, 15, 15, STEEL_HI, GRIME)
    for x in range(1, 15, 3):
        bolt(t, x, 1)
        bolt(t, x, 13)
    t.hazard(2, 5, 13, 9, width=2)  # hazard band on the plinth (visible 3px high)
    weather(t, 12)
    return t


def sg_drum():
    """Boiler drum: dark riveted steel with brass bands at rows 2-3 and 12-13 and pressure seams."""
    t = Tex(seed=310)
    prof = [0.2, 0.4, 0.6, 0.75, 0.85, 0.9, 0.85, 0.75, 0.65, 0.55, 0.45, 0.4, 0.35, 0.3, 0.25, 0.2]
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(mix(STEEL_DARK, STEEL_LIGHT, prof[x] * 0.7), t.rng.randint(-5, 5)))
    for y in (2, 3, 12, 13):
        for x in range(16):
            t.px(x, y, mix(BRASS_DARK, BRASS_LIGHT, prof[x]) if y in (2, 12) else mix(BRASS_DARK, BRASS, prof[x]))
    for x in range(1, 16, 3):
        t.px(x, 7, STEEL_HI)
        t.px(x, 8, GRIME)
    rust_drip(t, 4, 8, 3, 0.5)
    rust_drip(t, 11, 4, 4, 0.45)
    weather(t, 10)
    return t


def sg_top():
    t = Tex(seed=320)
    plate(t, 0, 0, 15, 15, STEEL)
    t.bevel(0, 0, 15, 15, STEEL_HI, GRIME)
    t.bevel(4, 4, 11, 11, GRIME, STEEL_LIGHT)
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13), (7, 1), (1, 7), (13, 7), (7, 13)):
        bolt(t, x, y)
    weather(t, 10)
    return t


def sg_gauge():
    t = Tex(seed=330)
    t.rect(0, 0, 15, 15, BRASS_MID)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 7.8:
                t.px(x, y, BRASS_LIGHT if d > 6.6 else (BRASS_DARK if d > 5.8 else hexc("#EDE6CF")))
    for a in range(-135, 136, 45):
        r = math.radians(a - 90)
        t.px(int(8 + 4.8 * math.cos(r)), int(8 + 4.8 * math.sin(r)), GRIME)
    for i in range(5):  # needle into the red zone
        t.px(8 + i, 8 - i // 2, RED)
    for y in range(9, 13):  # red zone arc
        t.px(13, y - 4, RED)
    t.px(7, 7, GRIME)
    t.px(8, 8, GRIME)
    return t


def sg_valve():
    t = Tex(seed=340)
    t.rect(0, 0, 15, 15, RED_DARK)
    for y in range(16):
        for x in range(16):
            if (x + y) % 5 == 0:
                t.px(x, y, RED)
    t.bevel(0, 0, 15, 15, RED_LIGHT, RED_DARK)
    return t


# ============================================================================= turbine
def turbine_housing():
    t = Tex(seed=400)
    prof = [0.25, 0.45, 0.65, 0.8, 0.9, 0.85, 0.75, 0.65, 0.55, 0.5, 0.45, 0.4, 0.35, 0.3, 0.25, 0.2]
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(mix(STEEL_DARK, STEEL_LIGHT, prof[y] * 0.75), t.rng.randint(-5, 5)))
    # recessed stator vents
    for y in (4, 7, 10):
        for x in range(4, 12):
            t.px(x, y, GRIME)
            t.px(x, y + 1, STEEL_DARK)
    t.bevel(3, 3, 12, 12, GRIME, STEEL_HI)
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        bolt(t, x, y)
    rust_drip(t, 13, 3, 4, 0.5)
    weather(t, 10)
    return t


def turbine_panel():
    t = Tex(seed=410)
    plate(t, 0, 0, 15, 15, STEEL_MID)
    t.bevel(0, 0, 15, 15, STEEL_HI, GRIME)
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        brass_bolt(t, x, y)
    for x in range(4, 12):
        t.px(x, 7, HAZARD_Y if (x // 2) % 2 else HAZARD_K)
    return t


def turbine_rib():
    t = Tex(seed=420)
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(mix(STEEL_MID, STEEL_HI, 0.5 if (x + y) % 16 < 8 else 0.2), t.rng.randint(-6, 6)))
    return t


def turbine_back():
    t = Tex(seed=430)
    t.brushed(0, 0, 15, 15, BRASS_MID, var=8)
    t.bevel(0, 0, 15, 15, BRASS_LIGHT, BRASS_DARK)
    t.rect(3, 3, 12, 12, STEEL_DARK)
    for y in range(4, 12):
        for x in range(4, 12):
            if (x + y) % 3 == 0:
                t.px(x, y, GRIME)   # intake grille
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13), (7, 1), (1, 7), (13, 7), (7, 13)):
        bolt(t, x, y, STEEL_HI, BRASS_DARK)
    return t


def turbine_front():
    t = Tex(seed=440)
    t.brushed(0, 0, 15, 15, STEEL, var=6)
    t.bevel(0, 0, 15, 15, STEEL_HI, GRIME)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if 5.0 <= d < 7.2:
                t.px(x, y, mix(BRASS_DARK, BRASS_LIGHT, 0.3 + 0.5 * (16 - x - y) / 30.0 + 0.2))
    for (x, y) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        bolt(t, x, y)
    return t


def turbine_shaft():
    t = Tex(seed=450)
    for y in range(16):
        for x in range(16):
            t.px(x, y, mix(STEEL_MID, STEEL_HI, 0.5 + 0.4 * math.sin(x / 16.0 * math.pi)))
    for x in range(16):
        t.px(x, 7, GRIME)
    return t


# ============================================================================= corium
def corium(frame):
    t = Tex(seed=500)
    for y in range(16):
        for x in range(16):
            t.px(x, y, shade(hexc("#3A3530"), t.rng.randint(-3, 3)))
    rng = random.Random(501)
    cracks = []
    for _ in range(6):
        x, y = rng.randint(0, 15), rng.randint(0, 15)
        for _ in range(8):
            cracks.append((x % 16, y % 16))
            x += rng.choice((-1, 0, 1))
            y += rng.choice((0, 1))
    g = 0.5 + 0.5 * math.sin(frame / 6.0 * 2 * math.pi)
    for i, (x, y) in enumerate(cracks):
        k = (i % 4) / 3.0
        t.px(x, y, mix(U_DARK, U_GLOW, 0.35 + 0.65 * g * k))
    for (x, y) in ((3, 4), (11, 2), (6, 12), (13, 10)):
        t.px(x, y, mix(HOT_DARK, HOT_LIGHT, g))
    return t


def logo():
    big = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    base = console(True).im.copy()
    scr = screen(True, 2).im
    for y in range(3, 8):
        for x in range(3, 13):
            base.putpixel((x, y), scr.getpixel((x, y - 2)))
    big.paste(base.resize((128, 128), Image.NEAREST), (0, 0))
    return big


# ============================================================================= models
SHELL = CTM("shell", "reactor_shell_frame", "reactor_shell_corner", "reactor_casing", width=4)
GLASS = CTM("glass", "reactor_glass_frame", "reactor_glass_corner", "reactor_glass", width=3,
            render_type="minecraft:translucent")
RADIATOR = CTM("radiator", "water_radiator_frame", "water_radiator_corner", "water_radiator_fin", width=3,
               render_type="minecraft:translucent")


def casing_base_model(stencil):
    tex = T("reactor_casing_stencil" if stencil else "reactor_casing")
    return {"parent": BLOCK_PARENT, "textures": {"particle": tex, "base": tex},
            "elements": [cube([0, 0, 0], [16, 16, 16], "#base")]}


def controller_elements(active):
    light = 15 if active else None
    els = [
        cube([0, 0, 0], [16, 16, 16], {"north": "#console", "south": "#base", "east": "#base", "west": "#base",
                                       "up": "#base", "down": "#base"}, name="hull"),
        cube([3.5, 8.5, -0.6], [12.5, 13, 0], {"north": "#screen", "east": "#brass", "west": "#brass",
                                               "up": "#brass", "down": "#brass"},
             uvs={"north": [0, 0, 16, 8]}, light=light, cull=None, name="crt"),
        cube([9, 3, -0.4], [13, 7, 0], {"north": "#hazard", "east": "#hazard", "west": "#hazard", "up": "#hazard",
                                         "down": "#hazard"}, uvs={"north": [0, 0, 16, 16]}, cull=None, name="scram_base"),
        cube([9.75, 3.75, -1.4], [12.25, 6.25, -0.4], {"north": "#scram", "east": "#scram", "west": "#scram",
                                                       "up": "#scram", "down": "#scram"}, cull=None, name="scram"),
        cube([2.5, 4.5, -0.3], [7.5, 5.5, 0], "#brass", faces_=["north", "east", "west", "up", "down"], cull=None,
             name="handle"),
    ]
    return els


def controller_textures(active):
    return {"particle": T("reactor_casing"), "base": T("reactor_casing"),
            "console": T("reactor_console_active" if active else "reactor_console"),
            "screen": T("reactor_screen_active" if active else "reactor_screen"),
            "hazard": T("reactor_hazard"), "scram": T("reactor_scram"), "brass": T("reactor_brass")}


def glass_base_model():
    return {"parent": BLOCK_PARENT, "render_type": "minecraft:translucent",
            "textures": {"particle": T("reactor_glass"), "glass": T("reactor_glass")},
            "elements": [cube([0, 0, 0], [16, 16, 16], "#glass")]}


def radiator_base_elements():
    """Water cube + copper fins inset from every face of the cube (no coplanar faces -> no z-fighting)."""
    els = [cube([0, 0, 0], [16, 16, 16], "#water", name="water")]
    for x in (3, 7.5, 12):
        els.append(cube([x, 0.5, 0.5], [x + 1, 15.5, 15.5], "#fin", cull=None, name="fin"))
    return els


def radiator_textures():
    return {"particle": T("water_radiator_fin"), "water": T("water_radiator_water"), "fin": T("water_radiator_fin")}


def heat_port_model():
    return {"parent": BLOCK_PARENT,
            "textures": {"particle": T("reactor_casing"), "base": T("reactor_casing"),
                         "port": T("reactor_heat_port"), "copper": T("reactor_copper")},
            "elements": [
                cube([0, 0, 0], [16, 16, 16], {"north": "#port", "south": "#base", "east": "#base", "west": "#base",
                                               "up": "#base", "down": "#base"}, name="hull"),
                cube([3, 3, -1], [13, 13, 0], {"north": None, "east": "#copper", "west": "#copper", "up": "#copper",
                                               "down": "#copper"}, cull=None, name="flange_ring"),
            ]}


def steam_generator_model():
    """Boiler: riveted plinth, brass corner collars, banded drum with ribs, gauge, intake flanges, steam manifold."""
    e = [
        cube([0, 0, 0], [16, 3, 16], "#base", name="plinth"),
        cube([2, 3, 2], [14, 13, 14], {"north": "#drum", "south": "#drum", "east": "#drum", "west": "#drum",
                                       "up": None, "down": None}, name="drum"),
        cube([0, 13, 0], [16, 15, 16], {"north": "#base", "south": "#base", "east": "#base", "west": "#base",
                                        "up": "#top", "down": "#top"}, name="top_chassis"),
    ]
    for (x, z) in ((0, 0), (13, 0), (0, 13), (13, 13)):
        e.append(cube([x, 3, z], [x + 3, 13, z + 3], "#brass", name="collar"))
    for y in (5, 9):
        e.append(cube([1.5, y, 1.5], [14.5, y + 1, 14.5], {"north": "#rib", "south": "#rib", "east": "#rib",
                                                           "west": "#rib", "up": "#rib", "down": "#rib"}, name="rib"))
    e += [
        cube([5, 6, 1], [11, 12, 2], {"north": "#gauge", "east": "#brass", "west": "#brass", "up": "#brass",
                                      "down": "#brass"}, uvs={"north": [0, 0, 16, 16]}, name="gauge"),
        cube([0, 5, 5], [1, 11, 11], {"west": "#copper", "north": "#copper", "south": "#copper", "up": "#copper",
                                      "down": "#copper"}, uvs={"west": [0, 0, 16, 16]}, name="intake_w"),
        cube([15, 5, 5], [16, 11, 11], {"east": "#copper", "north": "#copper", "south": "#copper", "up": "#copper",
                                        "down": "#copper"}, uvs={"east": [0, 0, 16, 16]}, name="intake_e"),
        cube([5, 15, 5], [11, 16, 11], "#brass", name="manifold"),
        cube([6.5, 16, 6.5], [9.5, 17.5, 9.5], "#brass", name="nozzle"),
        cube([6, 17.5, 7.5], [10, 18, 8.5], "#valve", name="valve_wheel"),
    ]
    return {"parent": BLOCK_PARENT,
            "textures": {"particle": T("steam_generator_drum"), "base": T("steam_generator_base"),
                         "drum": T("steam_generator_drum"), "top": T("steam_generator_top"),
                         "brass": T("reactor_brass"), "rib": T("reactor_brass"), "gauge": T("steam_generator_gauge"),
                         "copper": T("reactor_copper"), "valve": T("steam_generator_valve")},
            "elements": e}


def turbine_model():
    """Heavy turbine housing; shaft exits the north face (rotated by FACING in the blockstate)."""
    e = [
        cube([1, 1, 2.5], [15, 15, 14], {"north": None, "south": None, "east": "#housing", "west": "#housing",
                                         "up": "#housing", "down": "#housing"}, name="housing"),
        cube([0, 0, 14], [16, 16, 16], {"north": "#back", "south": "#back", "east": "#brass", "west": "#brass",
                                        "up": "#brass", "down": "#brass"}, uvs={"north": [0, 0, 16, 16],
                                                                                 "south": [0, 0, 16, 16]},
             name="end_cap"),
        cube([0, 0, 1], [16, 16, 2.5], {"north": "#front", "south": "#front", "east": "#brass", "west": "#brass",
                                        "up": "#brass", "down": "#brass"}, uvs={"north": [0, 0, 16, 16],
                                                                                 "south": [0, 0, 16, 16]},
             name="front_flange"),
        cube([4.5, 4.5, 0.25], [11.5, 11.5, 1], "#brass", name="bearing_collar"),
        cube([6, 6, 0], [10, 10, 2], {"north": "#shaft", "east": "#shaft", "west": "#shaft", "up": "#shaft",
                                      "down": "#shaft"}, name="shaft"),
    ]
    for (z0, inset) in ((4, 0.5), (7, 0.25), (10, 0.5)):
        e.append(cube([inset, inset, z0], [16 - inset, 16 - inset, z0 + 1.5],
                      {"north": "#rib", "south": "#rib", "east": "#rib", "west": "#rib", "up": "#rib", "down": "#rib"},
                      cull=None, name="cooling_rib"))
    e.append(cube([15, 5, 5.5], [15.5, 11, 6.5], "#brass", faces_=["east", "north", "south", "up", "down"], cull=None,
                  name="band_e"))
    e.append(cube([0.5, 5, 8.5], [1, 11, 9.5], "#brass", faces_=["west", "north", "south", "up", "down"], cull=None,
                  name="band_w"))
    e.append(cube([5, 15, 11.5], [11, 15.4, 13.5], "#panel", faces_=["up", "north", "south", "east", "west"],
                  uvs={"up": [0, 0, 16, 16]}, cull=None, name="inspection_panel"))
    return {"parent": BLOCK_PARENT,
            "textures": {"particle": T("turbine_housing"), "housing": T("turbine_housing"), "back": T("turbine_back"),
                         "front": T("turbine_front"), "brass": T("reactor_brass"), "shaft": T("turbine_shaft"),
                         "rib": T("turbine_rib"), "panel": T("turbine_panel")},
            "elements": e}


# ============================================================================= heat pipe (Create Fluid Pipe 1:1)

def _create_jar():
    import glob as _g
    hits = _g.glob(os.path.expanduser("~/.gradle/caches/modules-2/files-2.1/com.simibubi.create/create-1.21.1/*/*/create-1.21.1-*.jar"))
    hits = [h for h in hits if not h.endswith("-sources.jar")]
    if not hits:
        raise SystemExit("Create 1.21.1 jar not found in ~/.gradle (run ./gradlew build once)")
    return sorted(hits)[-1]


_CREATE_CACHE = {}


def create_asset(path):
    """Reads an asset of Create 6.0.11 (geometry reference for the 1:1 heat pipe model)."""
    import zipfile, io
    if path not in _CREATE_CACHE:
        with zipfile.ZipFile(_create_jar()) as z:
            _CREATE_CACHE[path] = z.read("assets/create/" + path)
    return _CREATE_CACHE[path]


def create_json(path):
    return json.loads(create_asset(path).decode("utf-8"))


def create_png(name):
    import io
    return Image.open(io.BytesIO(create_asset("textures/block/" + name + ".png"))).convert("RGBA")


# heat-level palettes (dark, mid, light) - the FissionCore heat pipe colours
PIPE_RAMPS = {
    "cold": (hexc("#5E6873"), STEEL, STEEL_HI),
    "warm": (hexc("#2A1A14"), hexc("#6A4434"), hexc("#B07A58")),
    "hot": (HOT_DARK, HOT, hexc("#FFE2A6")),
}
BRASS_RAMP = (hexc("#7A5A22"), BRASS, hexc("#F6DA92"))


def _ramp(r3, t):
    t = max(0.0, min(1.0, t))
    if t < 0.5:
        return mix(r3[0], r3[1], t * 2)
    return mix(r3[1], r3[2], (t - 0.5) * 2)


def _lum(c):
    return (0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]) / 255.0


def _brass_px(name, x, y):
    """Brass parts of Create's pipes.png layout: rims, drain, collar rings (rim connector)."""
    if name != "pipes":
        return False
    if x >= 18 and y >= 22:              # rim faces + rim side strips
        return True
    if x >= 24 and 16 <= y < 22:         # drain spout
        return True
    if 8 <= x < 16 and (y < 4 or 12 <= y < 16):  # collar rings / rim connector band
        return True
    return False


def pipe_texture(name, level, frame=0, frames=1):
    """FissionCore heat pipe texture in Create's {pipes, pipes_connected} layout (UVs match the 1:1 geometry)."""
    src = create_png(name)
    w, h = src.size
    lums = [_lum(src.getpixel((x, y))) for y in range(h) for x in range(w) if src.getpixel((x, y))[3] > 0]
    lo, hi = min(lums), max(lums)
    pulse = 0.5 + 0.5 * math.sin(frame / max(1, frames) * 2 * math.pi)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    for y in range(h):
        for x in range(w):
            c = src.getpixel((x, y))
            if c[3] == 0:
                continue
            t = (_lum(c) - lo) / max(1e-6, hi - lo)
            if t < 0.12 and name == "pipes" and x >= 22 and y >= 22:   # bore of the rim / drain
                col = hexc("#1B1F24")
            elif _brass_px(name, x, y):
                col = _ramp(BRASS_RAMP, t)
            else:
                ramp = PIPE_RAMPS[level]
                if level == "hot":
                    ramp = (ramp[0], mix(ramp[1], HOT_LIGHT, 0.35 * pulse), ramp[2])
                col = _ramp(ramp, t * 0.92 + 0.04)
            out.putpixel((x, y), (col[0], col[1], col[2], c[3]))
    return out


def pipe_glass_texture(name):
    """Glass version: the dark seams/edges of the pipe stay metal, the bright wall becomes clear reactor glass."""
    src = create_png(name)
    metal = pipe_texture(name, "cold")
    w, h = src.size
    lums = [_lum(src.getpixel((x, y))) for y in range(h) for x in range(w) if src.getpixel((x, y))[3] > 0]
    lo, hi = min(lums), max(lums)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    for y in range(h):
        for x in range(w):
            c = src.getpixel((x, y))
            if c[3] == 0:
                continue
            t = (_lum(c) - lo) / max(1e-6, hi - lo)
            if t > 0.55 and not _brass_px(name, x, y):
                g = int(70 + 60 * (t - 0.55))
                hl = (t > 0.9)
                out.putpixel((x, y), (205, 240, 230, 120) if hl else (165, 212, 200, g))
            else:
                out.putpixel((x, y), metal.getpixel((x, y)))
    return out


def save_png(img, name, frames_imgs=None, frametime=6):
    os.makedirs(TEX_BLOCK, exist_ok=True)
    path = os.path.join(TEX_BLOCK, name + ".png")
    if frames_imgs:
        w, h = frames_imgs[0].size
        strip = Image.new("RGBA", (w, h * len(frames_imgs)))
        for i, f in enumerate(frames_imgs):
            strip.paste(f, (0, h * i))
        strip.save(path)
        with open(path + ".mcmeta", "w", encoding="utf-8") as fh:
            json.dump({"animation": {"frametime": frametime, "interpolate": True}}, fh, indent=2)
            fh.write("\n")
    else:
        img.save(path)


def steam_texture():
    """Animated steam for the glass pipe: soft tiling cloud noise that scrolls 1 px per frame (16 frames)."""
    rng = random.Random(77)
    grid = [[rng.random() for _ in range(4)] for _ in range(4)]

    def noise(x, y):
        gx, gy = x / 4.0, y / 4.0
        x0, y0 = int(math.floor(gx)) % 4, int(math.floor(gy)) % 4
        x1, y1 = (x0 + 1) % 4, (y0 + 1) % 4
        fx, fy = gx - math.floor(gx), gy - math.floor(gy)
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        a = grid[y0][x0] * (1 - fx) + grid[y0][x1] * fx
        b = grid[y1][x0] * (1 - fx) + grid[y1][x1] * fx
        return a * (1 - fy) + b * fy

    frames = []
    for f in range(16):
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                n = 0.65 * noise(x, (y + f) % 16) + 0.35 * noise((x * 2) % 16, ((y + 2 * f) * 2) % 16)
                a = int(120 + 120 * n)
                v = int(225 + 30 * n)
                im.putpixel((x, y), (v, v, min(255, v + 6), a))
        frames.append(im)
    return frames


PIPE_VARIANTS = ("cold", "warm", "hot", "glass")
CORE_PLANES = [f"{c}_{a}" for a in ("x", "y", "z") for c in ("lu", "ru", "ld", "rd", "ud", "u", "d", "lr", "l", "r")]


def _pipe_model(src_path, tex0, translucent=False, inner=False):
    src = create_json(src_path)
    elements = []
    for e in src["elements"]:
        e2 = json.loads(json.dumps(e))
        elements.append(e2)
        if inner:  # inward-facing copy (Create window trick: swapped from/to) so the far wall shows through the glass
            faces_ = e2["faces"].keys()
            axes = set()
            for d in faces_:
                axes.add(AXIS[d])
            inv = json.loads(json.dumps(e2))
            for ax in axes:
                lo_, hi_ = e2["from"][ax], e2["to"][ax]
                inv["from"][ax], inv["to"][ax] = hi_ - 0.1, lo_ + 0.1
            inv.pop("name", None)
            elements.append(inv)
    m = {"parent": BLOCK_PARENT, "textures": {"0": tex0, "particle": tex0}, "elements": elements}
    m["render_type"] = "minecraft:translucent" if translucent else "minecraft:cutout"
    return m


def write_heat_pipe():
    # v0.3.4: heat pipe assets are rebuilt 1:1 from Create's fluid pipe by tools/gen_heat_pipe.py
    save_png(None, "heat_pipe_steam", steam_texture(), frametime=2)
    import importlib.util as _u
    _spec = _u.spec_from_file_location("gen_heat_pipe", os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_heat_pipe.py"))
    _g = _u.module_from_spec(_spec); _spec.loader.exec_module(_g)
    _g.build_textures(); _g.build_models(); _g.build_blockstate()
    return

    """Heat pipe = Create 6.0.11 Fluid Pipe geometry 1:1 (core planes, connections, rims, rim connectors, drains),
    FissionCore textures in Create's UV layout, the same multipart logic (open ends included)."""
    import shutil
    sub = os.path.join(MODELS_BLOCK, "heat_pipe")
    if os.path.isdir(sub):
        shutil.rmtree(sub)
    # textures
    for lvl in ("cold", "warm"):
        save_png(pipe_texture("pipes", lvl), f"heat_pipe_{lvl}")
        save_png(pipe_texture("pipes_connected", lvl), f"heat_pipe_connected_{lvl}")
    save_png(None, "heat_pipe_hot", [pipe_texture("pipes", "hot", f, 3) for f in range(3)])
    save_png(None, "heat_pipe_connected_hot", [pipe_texture("pipes_connected", "hot", f, 3) for f in range(3)])
    save_png(pipe_glass_texture("pipes"), "heat_pipe_glass")
    save_png(pipe_glass_texture("pipes_connected"), "heat_pipe_connected_glass")
    save_png(None, "heat_pipe_steam", steam_texture(), frametime=2)

    def tex(kind, v):
        return f"{MOD}:block/heat_pipe_{kind + '_' if kind else ''}{v}"

    for v in PIPE_VARIANTS:
        glass = v == "glass"
        folder = os.path.join(sub, v)
        for name in CORE_PLANES:
            write_json(folder, name, _pipe_model(f"models/block/fluid_pipe/{name}.json", tex("connected", v), glass, glass))
        for d in DIRS:
            write_json(folder, f"connection_{d}", _pipe_model(f"models/block/fluid_pipe/connection/{d}.json", tex("", v), glass, glass))
            if not glass:
                write_json(folder, f"rim_connector_{d}", _pipe_model(f"models/block/fluid_pipe/rim_connector/{d}.json", tex("", v)))
                write_json(folder, f"rim_{d}", _pipe_model(f"models/block/fluid_pipe/rim/{d}.json", tex("", v)))
                write_json(folder, f"drain_{d}", _pipe_model(f"models/block/fluid_pipe/drain/{d}.json", tex("", v)))
    item = create_json("models/block/fluid_pipe/item.json")
    item["parent"] = BLOCK_PARENT
    item["textures"] = {"1": tex("", "cold"), "particle": tex("", "cold")}
    write_json(MODELS_BLOCK, "heat_pipe_inventory", item)

    # multipart: Create's per-plane core logic on the EFFECTIVE connections (pipe | flange | open end)
    def open_ends(mask):
        conn = [d for d in DIRS if d in mask]
        if len(conn) == 1:
            return {OPP[conn[0]]}
        if not conn:
            return {"up", "down"}
        return set()

    masks = []
    for bits in range(64):
        mask = {d for i, d in enumerate(DIRS) if bits >> i & 1}
        masks.append((mask, mask | open_ends(mask), open_ends(mask)))

    def base(mask):
        return {d: ("pipe|flange" if d in mask else "none") for d in DIRS}

    create_state = create_json("blockstates/fluid_pipe.json")["multipart"]
    multipart = []

    def add(model, conds):
        if conds:
            multipart.append({"when": {"OR": conds} if len(conds) > 1 else conds[0], "apply": {"model": model}})

    for part in create_state:
        name = part["apply"]["model"].split("/")[-1]
        want = part["when"]
        hits = [mask for mask, eff, _ in masks if all((d in eff) == (val == "true") for d, val in want.items())]
        for lvl in ("cold", "warm", "hot"):
            add(T(f"heat_pipe/{lvl}/{name}"), [dict(base(m), windowed="false", heat_level=lvl) for m in hits])
        add(T(f"heat_pipe/glass/{name}"), [dict(base(m), windowed="true") for m in hits])
    for d in DIRS:
        for lvl in ("cold", "warm", "hot"):
            add(T(f"heat_pipe/{lvl}/connection_{d}"), [{d: "pipe", "windowed": "false", "heat_level": lvl}])
            add(T(f"heat_pipe/{lvl}/rim_connector_{d}"), [{d: "flange", "heat_level": lvl}])
            add(T(f"heat_pipe/{lvl}/rim_{d}"), [{d: "flange", "heat_level": lvl}])
            opens = [dict(base(m), heat_level=lvl) for m, _, op in masks if d in op]
            add(T(f"heat_pipe/{lvl}/rim_connector_{d}"), opens)
            add(T(f"heat_pipe/{lvl}/drain_{d}"), opens)
        add(T(f"heat_pipe/glass/connection_{d}"), [{d: "pipe", "windowed": "true"}])
    write_json(BLOCKSTATES, "heat_pipe", {"multipart": multipart})
    write_json(MODELS_ITEM, "heat_pipe", {"parent": T("heat_pipe_inventory")})


# ============================================================================= main
def clean_dir(folder, exts):
    if not os.path.isdir(folder):
        return
    for f in os.listdir(folder):
        if any(f.endswith(x) for x in exts):
            os.remove(os.path.join(folder, f))


def main():
    for d in (TEX_BLOCK, TEX_ITEM, MODELS_BLOCK, MODELS_ITEM, BLOCKSTATES):
        os.makedirs(d, exist_ok=True)
    clean_dir(TEX_BLOCK, (".png", ".mcmeta"))
    clean_dir(TEX_ITEM, (".png", ".mcmeta"))
    clean_dir(MODELS_BLOCK, (".json",))
    clean_dir(MODELS_ITEM, (".json",))
    clean_dir(BLOCKSTATES, (".json",))

    # ---- textures
    casing_base().save(TEX_BLOCK, "reactor_casing")
    casing_base(stencil=True).save(TEX_BLOCK, "reactor_casing_stencil")
    shell_frame().save(TEX_BLOCK, "reactor_shell_frame")
    shell_corner().save(TEX_BLOCK, "reactor_shell_corner")
    console(False).save(TEX_BLOCK, "reactor_console")
    console(True).save(TEX_BLOCK, "reactor_console_active")
    animate(lambda f: screen(False, f), 2, "reactor_screen", frametime=20)
    animate(lambda f: screen(True, f), 8, "reactor_screen_active", frametime=3)
    scram_cap().save(TEX_BLOCK, "reactor_scram")
    hazard_tex().save(TEX_BLOCK, "reactor_hazard")
    brass_tex().save(TEX_BLOCK, "reactor_brass")
    copper_tex().save(TEX_BLOCK, "reactor_copper")
    glass_core().save(TEX_BLOCK, "reactor_glass")
    glass_frame().save(TEX_BLOCK, "reactor_glass_frame")
    glass_corner().save(TEX_BLOCK, "reactor_glass_corner")
    animate(radiator_water, 8, "water_radiator_water", frametime=4, interpolate=True)
    radiator_fin().save(TEX_BLOCK, "water_radiator_fin")
    radiator_frame().save(TEX_BLOCK, "water_radiator_frame")
    radiator_corner().save(TEX_BLOCK, "water_radiator_corner")
    heat_port_face().save(TEX_BLOCK, "reactor_heat_port")
    sg_base().save(TEX_BLOCK, "steam_generator_base")
    sg_drum().save(TEX_BLOCK, "steam_generator_drum")
    sg_top().save(TEX_BLOCK, "steam_generator_top")
    sg_gauge().save(TEX_BLOCK, "steam_generator_gauge")
    sg_valve().save(TEX_BLOCK, "steam_generator_valve")
    turbine_housing().save(TEX_BLOCK, "turbine_housing")
    turbine_panel().save(TEX_BLOCK, "turbine_panel")
    turbine_rib().save(TEX_BLOCK, "turbine_rib")
    turbine_back().save(TEX_BLOCK, "turbine_back")
    turbine_front().save(TEX_BLOCK, "turbine_front")
    turbine_shaft().save(TEX_BLOCK, "turbine_shaft")
    animate(corium, 6, "corium", frametime=6, interpolate=True)
    diag_rod(102, hexc("#3B3F45"), hexc("#9AA3AD"), hexc("#1A1C20"), cap=hexc("#C23B3B"), tag=False).save(TEX_ITEM, "control_rod")
    logo().save(os.path.join(RES, "fissioncore_logo.png"))

    # ---- connected-texture part models
    for c in (SHELL, GLASS, RADIATOR):
        c.write_parts()

    # reactor casing
    write_json(MODELS_BLOCK, "reactor_casing", casing_base_model(False))
    write_json(MODELS_BLOCK, "reactor_casing_stencil", casing_base_model(True))
    write_json(BLOCKSTATES, "reactor_casing", {"multipart": [
        {"apply": [{"model": T("reactor_casing"), "weight": 5}, {"model": T("reactor_casing_stencil"), "weight": 1}]}
    ] + SHELL.multipart()})
    write_json(MODELS_ITEM, "reactor_casing", SHELL.item_model(casing_base_model(True)["elements"],
                                                              {"base": T("reactor_casing_stencil")}))

    # controller
    for active in (False, True):
        name = "reactor_controller" + ("_active" if active else "")
        write_json(MODELS_BLOCK, name, {"parent": BLOCK_PARENT, "textures": controller_textures(active),
                                       "elements": controller_elements(active)})
    parts = []
    for f, r in ROT4.items():
        for active in ("false", "true"):
            apply = {"model": T("reactor_controller" + ("_active" if active == "true" else ""))}
            if r:
                apply["y"] = r
            parts.append({"when": {"facing": f, "active": active}, "apply": apply})
    write_json(BLOCKSTATES, "reactor", {"multipart": parts + SHELL.multipart()})
    write_json(MODELS_ITEM, "reactor", SHELL.item_model(controller_elements(True), controller_textures(True)))

    # glass
    write_json(MODELS_BLOCK, "reactor_glass", glass_base_model())
    write_json(BLOCKSTATES, "reactor_glass", {"multipart": [{"apply": {"model": T("reactor_glass")}}] + GLASS.multipart()})
    write_json(MODELS_ITEM, "reactor_glass", GLASS.item_model(glass_base_model()["elements"], {"glass": T("reactor_glass")}))

    # water radiator
    write_json(MODELS_BLOCK, "water_radiator", {"parent": BLOCK_PARENT, "render_type": "minecraft:translucent",
                                               "textures": radiator_textures(), "elements": radiator_base_elements()})
    write_json(BLOCKSTATES, "water_radiator", {"multipart": [{"apply": {"model": T("water_radiator")}}] + RADIATOR.multipart()})
    write_json(MODELS_ITEM, "water_radiator", RADIATOR.item_model(radiator_base_elements(), radiator_textures()))

    # heat port
    write_json(MODELS_BLOCK, "reactor_heat_port", heat_port_model())
    write_json(BLOCKSTATES, "reactor_heat_port", {"variants": {
        f"facing={f}": dict({"model": T("reactor_heat_port")}, **r) for f, r in ROT6.items()}})
    write_json(MODELS_ITEM, "reactor_heat_port", {"parent": T("reactor_heat_port")})

    # heat pipe (Create Fluid Pipe geometry 1:1)
    write_heat_pipe()

    # steam generator & turbine
    write_json(MODELS_BLOCK, "steam_generator", steam_generator_model())
    write_json(BLOCKSTATES, "steam_generator", {"variants": {
        f"facing={f}": dict({"model": T("steam_generator")}, **({"y": r} if r else {})) for f, r in ROT4.items()}})
    write_json(MODELS_ITEM, "steam_generator", {"parent": T("steam_generator")})
    write_json(MODELS_BLOCK, "kinetic_steam_turbine", turbine_model())
    write_json(BLOCKSTATES, "kinetic_steam_turbine", {"variants": {
        f"facing={f}": dict({"model": T("kinetic_steam_turbine")}, **r) for f, r in ROT6.items()}})
    write_json(MODELS_ITEM, "kinetic_steam_turbine", {"parent": T("kinetic_steam_turbine")})

    # corium
    write_json(MODELS_BLOCK, "corium", {"parent": "minecraft:block/cube_all", "textures": {"all": T("corium")}})
    write_json(BLOCKSTATES, "corium", {"variants": {"": {"model": T("corium")}}})
    write_json(MODELS_ITEM, "corium", {"parent": T("corium")})

    # items
    write_json(MODELS_ITEM, "control_rod", {"parent": "minecraft:item/generated",
                                            "textures": {"layer0": f"{MOD}:item/control_rod"}})
    gui_reactor()
    print("FissionCore assets generated in", ASSETS)


# ============================================================================= GUI
TEX_GUI = os.path.join(ASSETS, "textures", "gui")


def gui_reactor():
    """256x256 sheet, controller panel 176x240 at (0,0): dark steel, brass bevel, recessed gauges/CRT/slots."""
    t = Tex(256, 256, seed=900)
    W, H = 256, 240
    t.brushed(0, 0, W - 1, H - 1, STEEL, var=5, streak=2)
    t.bevel(0, 0, W - 1, H - 1, BRASS_LIGHT, BRASS_DARK, 1)
    t.bevel(1, 1, W - 2, H - 2, BRASS_MID, GRIME, 1)
    t.bevel(2, 2, W - 3, H - 3, STEEL_LIGHT, STEEL_DARK, 1)
    for (x, y) in ((0, 0), (W - 1, 0), (0, H - 1), (W - 1, H - 1)):
        t.px(x, y, (0, 0, 0, 0))
    for (x, y) in ((4, 4), (W - 6, 4), (4, H - 6), (W - 6, H - 6)):
        brass_bolt(t, x, y)
    t.grime(40, 3, 3, W - 4, H - 4)
    # hazard band under the title
    for x in range(6, W - 6):
        for y in (15, 16):
            t.px(x, y, HAZARD_Y if ((x + y) // 3) % 2 == 0 else HAZARD_K)

    def recess(x0, y0, x1, y1, fill):
        t.rect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill)
        t.bevel(x0, y0, x1, y1, GRIME, STEEL_HI, 1)

    # temperature gauges (inner 11..19 / 27..35 x 30..124)
    recess(10, 29, 20, 125, hexc("#0C0E10"))
    recess(26, 29, 36, 125, hexc("#0C0E10"))
    for y in range(30, 125, 5):
        t.px(21, y, STEEL_HI)
        t.px(37, y, STEEL_HI)
    # CRT
    recess(42, 18, 146, 84, hexc("#07120A"))
    for y in range(19, 84, 2):
        for x in range(43, 146):
            t.px(x, y, hexc("#0A170D"))
    t.bevel(41, 17, 147, 85, BRASS_LIGHT, BRASS_DARK, 1)
    for (x, y) in ((43, 19), (144, 19), (43, 82), (144, 82)):
        t.px(x, y, GRIME)
    # control rod bar
    recess(42, 86, 146, 97, hexc("#101418"))
    # fuel slot + trefoil plate
    recess(152, 20, 169, 37, STEEL_DARK)
    tr = Tex(16, 16, seed=901)
    tr.trefoil(8, 8, 6)
    t.im.alpha_composite(tr.im, (153, 52))
    # right column: per-rod list + telemetry wells (dark so the green text stays readable)
    recess(177, 17, 253, 101, hexc("#07120A"))
    recess(177, 102, 253, 141, hexc("#0B1410"))
    t.bevel(176, 16, 254, 142, BRASS_LIGHT, BRASS_DARK, 1)
    # decorative hazard plate with trefoil under the right column
    t.rect(182, 152, 248, 230, HAZARD_K)
    for y in range(152, 231):
        for x in range(182, 249):
            if x < 186 or x > 244 or y < 156 or y > 226:
                t.px(x, y, HAZARD_Y if ((x + y) // 4) % 2 == 0 else HAZARD_K)
    big = Tex(32, 32, seed=902)
    big.trefoil(16, 16, 13)
    t.im.alpha_composite(big.im, (199, 175))
    # button wells
    recess(41, 100, 171, 118, STEEL_DARK)
    recess(41, 120, 171, 138, STEEL_DARK)
    # divider + player inventory
    for x in range(6, W - 6):
        t.px(x, 143, BRASS_DARK)
        t.px(x, 144, BRASS_LIGHT)
    for row in range(3):
        for col in range(9):
            recess(7 + col * 18, 157 + row * 18, 24 + col * 18, 174 + row * 18, STEEL_DARK)
    for col in range(9):
        recess(7 + col * 18, 215, 24 + col * 18, 232, STEEL_DARK)
    os.makedirs(TEX_GUI, exist_ok=True)
    t.im.save(os.path.join(TEX_GUI, "reactor_controller.png"))


if __name__ == "__main__":
    main()
