#!/usr/bin/env python3
"""Generates the High-Speed Heat Pipe (createnewagepatch:fast_heat_pipe) assets of Create: New Age Stirling Patch:
procedural textures (dark reinforced steel, brass flanges, copper-gold thermal fins, animated glowing core rings),
block/item models, multipart blockstate, mechanical crafting recipe, loot table.
Run from the repository root:  python3 tools/gen_fast_heat_pipe_assets.py
"""
import json
import os
import random
from PIL import Image

MOD = "createnewagepatch"
RES = "src/main/resources"
ASSETS = os.path.join(RES, "assets", MOD)
DATA = os.path.join(RES, "data", MOD)
TEX = os.path.join(ASSETS, "textures", "block")
NAME = "fast_heat_pipe"


def wjson(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def clamp(v):
    return max(0, min(255, int(round(v))))


def rgb(c, d=0, a=255):
    return (clamp(c[0] + d), clamp(c[1] + d), clamp(c[2] + d), a)


def mix(a, b, t):
    return tuple(clamp(a[i] * (1 - t) + b[i] * t) for i in range(3)) + (255,)


STEEL = (52, 56, 64)
STEEL_LIGHT = (84, 90, 101)
STEEL_DARK = (30, 32, 38)
BRASS = (205, 150, 62)
BRASS_LIGHT = (246, 205, 112)
BRASS_DARK = (128, 84, 32)
COPPER_GOLD = (236, 168, 72)
HOT = (255, 150, 40)
HOT_CORE = (255, 228, 140)


def noisy(base, amp, seed, size=16):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            px[x, y] = rgb(base, rnd.randint(-amp, amp))
    return img


def bevel(px, x0, y0, x1, y1, base, hi=24, lo=-30):
    for i in range(x0, x1 + 1):
        px[i, y0] = rgb(base, hi)
        px[i, y1] = rgb(base, lo)
    for j in range(y0, y1 + 1):
        px[x0, j] = rgb(base, hi - 6)
        px[x1, j] = rgb(base, lo + 6)


def tex_steel():
    """Dark reinforced steel - pipe tube walls (position-based UVs, so it tiles on any face)."""
    img = noisy(STEEL, 3, 11)
    px = img.load()
    rnd = random.Random(12)
    for y in range(16):  # brushed streaks
        d = rnd.choice([-4, -2, 0, 0, 2, 4])
        for x in range(16):
            px[x, y] = rgb(px[x, y], d)
    for i in range(16):  # reinforcement seams every 8 px (meet the 5..11 tube edges nicely)
        px[i, 5] = rgb(STEEL_LIGHT, -6)
        px[i, 10] = rgb(STEEL_DARK, 0)
        px[5, i] = rgb(px[5, i], 10)
        px[10, i] = rgb(px[10, i], -14)
    return img


def tex_core():
    """Hub faces: dark steel plate framed by a brass border with 4 rivets and a hot center grille."""
    img = noisy(STEEL_DARK, 3, 21)
    px = img.load()
    bevel(px, 4, 4, 11, 11, BRASS, 30, -40)
    for (x, y) in [(5, 5), (10, 5), (5, 10), (10, 10)]:
        px[x, y] = rgb(BRASS_LIGHT)
    for y in range(6, 10):  # glowing slot grille
        for x in range(6, 10):
            t = 0.35 if (x + y) % 2 else 0.0
            px[x, y] = mix(HOT, (90, 40, 10), t)
    px[7, 7] = rgb(HOT_CORE)
    px[8, 8] = rgb(HOT_CORE)
    return img


def tex_brass():
    """Brass flange sides with Create-style bevel."""
    img = noisy(BRASS, 5, 31)
    px = img.load()
    for y in range(16):
        for x in range(16):
            if y % 4 == 0:
                px[x, y] = rgb(px[x, y], 14)
            elif y % 4 == 3:
                px[x, y] = rgb(px[x, y], -18)
    bevel(px, 4, 4, 11, 11, BRASS, 34, -46)
    return img


def tex_end():
    """Outer flange face: brass ring, bolt heads, glowing orange-gold thermal core."""
    img = noisy(BRASS, 4, 41)
    px = img.load()
    bevel(px, 4, 4, 11, 11, BRASS, 36, -50)
    for (x, y) in [(5, 5), (10, 5), (5, 10), (10, 10)]:
        px[x, y] = rgb(BRASS_DARK, -10)
    for y in range(6, 10):
        for x in range(6, 10):
            edge = x in (6, 9) or y in (6, 9)
            px[x, y] = rgb(HOT) if edge else rgb(HOT_CORE)
    return img


def tex_fin():
    """Copper-gold thermal fins."""
    img = noisy(COPPER_GOLD, 6, 51)
    px = img.load()
    for y in range(16):
        for x in range(16):
            if (x + y) % 3 == 0:
                px[x, y] = rgb(px[x, y], 18)
    bevel(px, 0, 0, 15, 15, COPPER_GOLD, 26, -40)
    return img


def tex_glow():
    """Animated glowing orange-gold core rings (4 frames, interpolated)."""
    frames = 4
    img = Image.new("RGBA", (16, 16 * frames))
    px = img.load()
    for f in range(frames):
        pulse = [0.0, 0.45, 0.85, 0.45][f]
        rnd = random.Random(60 + f)
        for y in range(16):
            for x in range(16):
                band = abs((y % 4) - 1.5) / 1.5  # bright center lines every 4 px
                c = mix(HOT_CORE, HOT, min(1.0, band * 0.8 + (1 - pulse) * 0.35))
                px[x, f * 16 + y] = rgb(c, rnd.randint(-8, 8))
    return img


# ------------------------------------------------------------------ models
EMISSIVE = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
T = {
    "steel": f"{MOD}:block/{NAME}_steel",
    "core": f"{MOD}:block/{NAME}_core",
    "brass": f"{MOD}:block/{NAME}_brass",
    "end": f"{MOD}:block/{NAME}_end",
    "fin": f"{MOD}:block/{NAME}_fin",
    "glow": f"{MOD}:block/{NAME}_glow",
}
TEXTURES = {k: v for k, v in T.items()}
TEXTURES["particle"] = T["steel"]

DIRS = ["up", "down", "north", "south", "east", "west"]
OPP = {"up": "down", "down": "up", "north": "south", "south": "north", "east": "west", "west": "east"}


def xf(d, p):
    """Map a point of the 'up'-pointing arm onto direction d (proper rotations, axis-aligned)."""
    x, y, z = p
    return {
        "up": (x, y, z),
        "down": (x, 16 - y, 16 - z),
        "north": (x, z, 16 - y),
        "south": (x, 16 - z, y),
        "east": (y, 16 - x, z),
        "west": (16 - y, x, z),
    }[d]


def face(tex, glow=False):
    f = {"texture": "#" + tex}
    if glow:
        f["neoforge_data"] = dict(EMISSIVE)
    return f


def element(frm, to, out=None, inner=None, side=None, glow=False, d="up"):
    """Box defined in the 'up' frame; out = +axis face (towards the pipe end), inner = -axis face."""
    a = xf(d, frm)
    b = xf(d, to)
    lo = [round(min(a[i], b[i]), 4) for i in range(3)]
    hi = [round(max(a[i], b[i]), 4) for i in range(3)]
    faces = {}
    for fd in DIRS:
        if fd == d:
            tex = out
        elif fd == OPP[d]:
            tex = inner
        else:
            tex = side
        if tex:
            faces[fd] = face(tex, glow)
    return {"from": lo, "to": hi, "faces": faces}


def arm_elements(d):
    return [
        element([5, 12, 5], [11, 14, 11], side="steel", d=d),                                     # reinforced tube
        element([4.25, 12.5, 4.25], [11.75, 13.0, 11.75], out="fin", inner="fin", side="fin", d=d),  # thermal fin
        element([4.6, 13.35, 4.6], [11.4, 13.85, 11.4], side="glow", glow=True, d=d),              # glowing ring
        element([4, 14, 4], [12, 16, 12], out="end", inner="brass", side="brass", d=d),            # brass flange
    ]


def core_elements():
    els = [element([4, 4, 4], [12, 12, 12], out="core", inner="core", side="core")]
    # glowing equator ring around the hub
    els.append({"from": [3.75, 7, 3.75], "to": [12.25, 9, 12.25],
                "faces": {fd: face("glow", True) for fd in DIRS}})
    # brass corner caps (reinforced hub)
    for cx in (3.75, 10.75):
        for cy in (3.75, 10.75):
            for cz in (3.75, 10.75):
                els.append({"from": [cx, cy, cz], "to": [cx + 1.5, cy + 1.5, cz + 1.5],
                            "faces": {fd: face("brass") for fd in DIRS}})
    return els


DISPLAY = {
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]},
    "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "gui": {"rotation": [30, 225, 0], "scale": [0.625, 0.625, 0.625]},
    "fixed": {"scale": [0.5, 0.5, 0.5]},
}


def main():
    os.makedirs(TEX, exist_ok=True)
    tex_steel().save(os.path.join(TEX, f"{NAME}_steel.png"))
    tex_core().save(os.path.join(TEX, f"{NAME}_core.png"))
    tex_brass().save(os.path.join(TEX, f"{NAME}_brass.png"))
    tex_end().save(os.path.join(TEX, f"{NAME}_end.png"))
    tex_fin().save(os.path.join(TEX, f"{NAME}_fin.png"))
    tex_glow().save(os.path.join(TEX, f"{NAME}_glow.png"))
    wjson(os.path.join(TEX, f"{NAME}_glow.png.mcmeta"), {"animation": {"frametime": 5, "interpolate": True}})

    mdir = os.path.join(ASSETS, "models", "block", NAME)
    wjson(os.path.join(mdir, "core.json"), {"textures": TEXTURES, "elements": core_elements()})
    for d in DIRS:
        wjson(os.path.join(mdir, f"arm_{d}.json"), {"textures": TEXTURES, "elements": arm_elements(d)})
    item_els = core_elements() + arm_elements("east") + arm_elements("west")
    wjson(os.path.join(ASSETS, "models", "item", f"{NAME}.json"),
          {"textures": TEXTURES, "elements": item_els, "display": DISPLAY})

    multipart = [{"apply": {"model": f"{MOD}:block/{NAME}/core"}}]
    for d in DIRS:
        multipart.append({"when": {d: "true"}, "apply": {"model": f"{MOD}:block/{NAME}/arm_{d}"}})
    wjson(os.path.join(ASSETS, "blockstates", f"{NAME}.json"), {"multipart": multipart})

    wjson(os.path.join(DATA, "loot_table", "blocks", f"{NAME}.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "bonus_rolls": 0,
                   "entries": [{"type": "minecraft:item", "name": f"{MOD}:{NAME}"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": f"{MOD}:blocks/{NAME}",
    })

    # Expensive Mechanical Crafter recipe (every id verified in vanilla 1.21.1 / Create 6.0.11 / CNA 1.2.0 jars).
    wjson(os.path.join(DATA, "recipe", "mechanical_crafting", f"{NAME}.json"), {
        "type": "create:mechanical_crafting",
        "accept_mirrored": False,
        "category": "misc",
        "key": {
            "B": {"item": "create:brass_sheet"},
            "S": {"item": "create_new_age:overcharged_golden_sheet"},
            "D": {"item": "create_new_age:overcharged_diamond"},
            "H": {"item": "create_new_age:heat_pipe"},
            "P": {"item": "create:precision_mechanism"},
            "R": {"item": "minecraft:blaze_rod"},
            "C": {"item": "minecraft:copper_block"},
        },
        "pattern": [
            "BSDSB",
            "HPRPH",
            "BSCSB",
        ],
        "result": {"count": 4, "id": f"{MOD}:{NAME}"},
        "show_notification": False,
    })
    print("fast_heat_pipe assets generated")


if __name__ == "__main__":
    main()
