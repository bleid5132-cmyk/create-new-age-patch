#!/usr/bin/env python3
"""Generates the HV power line (LEP) assets of Create: New Age Stirling Patch:
procedural Create-style textures, block/item models, blockstates, recipes, loot tables, tags and lang entries.
Run from the repository root:  python3 tools/gen_pylon_assets.py
"""
import json
import os
import random
from PIL import Image

MOD = "createnewagepatch"
RES = "src/main/resources"
ASSETS = os.path.join(RES, "assets", MOD)
DATA = os.path.join(RES, "data", MOD)


def wjson(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, d):
    return tuple(clamp(x + d) for x in c[:3]) + ((c[3],) if len(c) > 3 else (255,))


# ------------------------------------------------------------------ textures
def noise_fill(img, base, amp, seed):
    rnd = random.Random(seed)
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            px[x, y] = shade(base, rnd.randint(-amp, amp))


def panel(base, seed, rivets=True, frame=True, brushed=True):
    img = Image.new("RGBA", (16, 16))
    noise_fill(img, base, 4, seed)
    px = img.load()
    if brushed:  # horizontal brushed-metal streaks
        rnd = random.Random(seed + 1)
        for y in range(16):
            d = rnd.choice([-6, -3, 0, 0, 3, 5])
            for x in range(16):
                px[x, y] = shade(px[x, y], d)
    if frame:  # Create-like bevel: light top-left, dark bottom-right
        for i in range(16):
            px[i, 0] = shade(base, 22)
            px[0, i] = shade(base, 16)
            px[i, 15] = shade(base, -38)
            px[15, i] = shade(base, -30)
            px[i, 1] = shade(px[i, 1], 8)
            px[14, i] = shade(px[14, i], -10)
    if rivets:
        for (x, y) in [(2, 2), (13, 2), (2, 13), (13, 13)]:
            px[x, y] = shade(base, 40)
            px[x + 1, y + 1] = shade(base, -45)
            px[x + 1, y] = shade(base, 10)
            px[x, y + 1] = shade(base, -12)
    return img


def save(img, *parts):
    path = os.path.join(ASSETS, "textures", *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


STEEL = (120, 127, 138, 255)
STEEL_DARK = (74, 79, 90, 255)
BRASS = (222, 170, 80, 255)
COPPER = (196, 108, 66, 255)
ANDESITE = (146, 148, 140, 255)
PORCELAIN = (232, 236, 242, 255)


def gen_textures():
    save(panel(STEEL, 11), "block", "pylon_steel.png")
    save(panel(STEEL_DARK, 12, rivets=False), "block", "pylon_steel_dark.png")

    brass = panel(BRASS, 13, rivets=False)
    px = brass.load()
    for i in range(16):  # polished diagonal glint
        for w in range(2):
            x = (i + w) % 16
            px[x, 15 - i] = shade(px[x, 15 - i], 26)
    save(brass, "block", "pylon_brass.png")

    copper = panel(COPPER, 14, rivets=False)
    px = copper.load()
    for y in range(0, 16, 4):  # wound copper bus bars
        for x in range(16):
            px[x, y] = shade(COPPER, -34)
            px[x, (y + 1) % 16] = shade(COPPER, 22)
    save(copper, "block", "pylon_copper.png")

    # base: andesite casing with steel frame and brass corner bolts (Create andesite-casing look)
    def base_face(seed, top=False):
        img = Image.new("RGBA", (16, 16))
        noise_fill(img, ANDESITE, 7, seed)
        p = img.load()
        for i in range(16):
            for t in range(2):
                p[i, t] = shade(STEEL_DARK, 18 if t == 0 else 4)
                p[t, i] = shade(STEEL_DARK, 12 if t == 0 else 0)
                p[i, 15 - t] = shade(STEEL_DARK, -26 if t == 0 else -10)
                p[15 - t, i] = shade(STEEL_DARK, -20 if t == 0 else -6)
        for (x, y) in [(3, 3), (11, 3), (3, 11), (11, 11)]:
            for dx in range(2):
                for dy in range(2):
                    p[x + dx, y + dy] = shade(BRASS, 25 if (dx, dy) == (0, 0) else (-30 if (dx, dy) == (1, 1) else 0))
        if top:  # energy bus hatch in the middle
            for x in range(5, 11):
                for y in range(5, 11):
                    p[x, y] = shade(COPPER, 8 if (x + y) % 3 else -24)
            for i in range(5, 11):
                p[i, 5] = shade(STEEL_DARK, 20)
                p[5, i] = shade(STEEL_DARK, 14)
                p[i, 10] = shade(STEEL_DARK, -30)
                p[10, i] = shade(STEEL_DARK, -24)
        else:  # warning stripe
            for x in range(2, 14):
                for y in (7, 8):
                    p[x, y] = (226, 182, 46, 255) if ((x + y) // 2) % 2 == 0 else (40, 40, 44, 255)
        return img

    save(base_face(21, top=True), "block", "pylon_base_top.png")
    save(base_face(22), "block", "pylon_base_side.png")
    bottom = panel(STEEL_DARK, 23)
    save(bottom, "block", "pylon_base_bottom.png")

    # porcelain insulator: glazed white with ribs and a faint blue reflection
    ins = Image.new("RGBA", (16, 16))
    noise_fill(ins, PORCELAIN, 3, 31)
    p = ins.load()
    for y in range(16):
        for x in range(16):
            d = 0
            if y % 4 == 3:
                d = -42
            elif y % 4 == 0:
                d = 14
            if x in (3, 4):
                d += 10
            if x >= 12:
                d -= 14
            c = shade(PORCELAIN, d)
            if y % 4 == 1 and x in (5, 6):
                c = (206, 222, 244, 255)
            p[x, y] = c
    save(ins, "block", "pylon_insulator.png")

    # HV cable (used by the wire renderer): braided aluminium-steel strands
    cable = Image.new("RGBA", (16, 16))
    p = cable.load()
    for y in range(16):
        for x in range(16):
            strand = (x + y * 2) % 6
            v = [190, 220, 245, 230, 200, 160][strand]
            p[x, y] = (v, v, clamp(v + 6), 255)
    save(cable, "block", "hv_cable.png")

    # item: coiled HV wire (two windings) with a brass cable lug - hand-made pixel art
    art = [
        "................",
        ".....aaaaaa.....",
        "...aabbccbbaa...",
        "..abbcaaaacbba..",
        ".abcaabbbbaacba.",
        ".abaab....baaba.",
        "abcab......bacba",
        "abbab......babba",
        "abdab......badba",
        ".abaab....baaba.",
        ".abbaabbbbaabba.",
        "..abbdaaaadbbaa.",
        "...aabbddbbaabaY",
        ".....aaaaaa..ayy",
        ".............yy.",
        "................",
    ]
    pal = {"a": (34, 35, 41, 255), "b": (72, 75, 85, 255), "c": (132, 138, 150, 255), "d": (52, 54, 62, 255),
           "y": BRASS, "Y": shade(BRASS, 34)}
    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = icon.load()
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            if ch in pal:
                p[x, y] = pal[ch]
    save(icon, "item", "hv_wire.png")


# ------------------------------------------------------------------ models
def span(a, b):
    w = b - a
    if 0 <= a and b <= 16:
        return a, b
    s = a % 16
    if s + w <= 16:
        return s, s + w
    return 0, min(w, 16)


def cube(frm, to, tex, rot=None, faces=None, up=None, down=None):
    x1, y1, z1 = frm
    x2, y2, z2 = to
    ux = span(x1, x2)
    uy = span(16 - y2, 16 - y1)
    uz = span(z1, z2)
    f = {
        "north": {"uv": [ux[0], uy[0], ux[1], uy[1]], "texture": tex},
        "south": {"uv": [ux[0], uy[0], ux[1], uy[1]], "texture": tex},
        "east": {"uv": [uz[0], uy[0], uz[1], uy[1]], "texture": tex},
        "west": {"uv": [uz[0], uy[0], uz[1], uy[1]], "texture": tex},
        "up": {"uv": [ux[0], uz[0], ux[1], uz[1]], "texture": up or tex},
        "down": {"uv": [ux[0], uz[0], ux[1], uz[1]], "texture": down or tex},
    }
    if faces:
        f = {k: v for k, v in f.items() if k in faces}
    e = {"from": list(frm), "to": list(to), "faces": f}
    if rot:
        e["rotation"] = rot
    return e


def model_section():
    """Slim 12x12 lattice section ([2..14] x [2..14]) matching pylon_base top collar and pylon_top bottom collar."""
    S, B = "#steel", "#brass"
    els = []
    # Four corner posts within exact [2..14] x [2..14] bounds
    for x, z in [(2, 2), (12.25, 2), (2, 12.25), (12.25, 12.25)]:
        els.append(cube([x, 0, z], [x + 1.75, 16, z + 1.75], S))
    # Top and bottom perimeter rails flush with [2..14]
    for y0, y1 in [(0, 1.5), (14.5, 16)]:
        els.append(cube([3.75, y0, 2.2], [12.25, y1, 3.55], S))
        els.append(cube([3.75, y0, 12.45], [12.25, y1, 13.8], S))
        els.append(cube([2.2, y0, 3.75], [3.55, y1, 12.25], S))
        els.append(cube([12.45, y0, 3.75], [13.8, y1, 12.25], S))
    # Cross-bracing diagonals on all four faces
    for ang in (45, -45):
        for z in (2.3, 12.6):
            els.append(cube([3.5, 7.45, z], [12.5, 8.55, z + 1.1], S,
                            rot={"angle": ang, "axis": "z", "origin": [8, 8, z + 0.55], "rescale": True}))
        for x in (2.3, 12.6):
            els.append(cube([x, 7.45, 3.5], [x + 1.1, 8.55, 12.5], S,
                            rot={"angle": ang, "axis": "x", "origin": [x + 0.55, 8, 8], "rescale": True}))
    # Brass gusset bolts at brace intersections
    els.append(cube([7, 7, 2.0], [9, 9, 3.6], B))
    els.append(cube([7, 7, 12.4], [9, 9, 14.0], B))
    els.append(cube([2.0, 7, 7], [3.6, 9, 9], B))
    els.append(cube([12.4, 7, 7], [14.0, 9, 9], B))
    return {
        "parent": "block/block",
        "render_type": "minecraft:cutout",
        "ambientocclusion": False,
        "textures": {"particle": MOD + ":block/pylon_steel", "steel": MOD + ":block/pylon_steel", "brass": MOD + ":block/pylon_brass"},
        "elements": els,
    }


def model_fork():
    """Classic real-world LEP crossarm section: continuous 12x12 lattice trunk (identical to pylon_section)
    + symmetric horizontal lattice crossarms left/right + diagonal under-struts + hanging ribbed porcelain insulators."""
    S, D, B, I, C = "#steel", "#dark", "#brass", "#insulator", "#copper"
    els = []
    # --- Continuous central vertical steel lattice trunk [2..14] x [2..14], y 0..16 (same as pylon_section) ---
    for x, z in [(2, 2), (12.25, 2), (2, 12.25), (12.25, 12.25)]:
        els.append(cube([x, 0, z], [x + 1.75, 16, z + 1.75], S))
    for y0, y1 in [(0, 1.5), (14.5, 16)]:
        els.append(cube([3.75, y0, 2.2], [12.25, y1, 3.55], S))
        els.append(cube([3.75, y0, 12.45], [12.25, y1, 13.8], S))
        els.append(cube([2.2, y0, 3.75], [3.55, y1, 12.25], S))
        els.append(cube([12.45, y0, 3.75], [13.8, y1, 12.25], S))
    for ang in (45, -45):
        for z in (2.3, 12.6):
            els.append(cube([3.5, 7.45, z], [12.5, 8.55, z + 1.1], S,
                            rot={"angle": ang, "axis": "z", "origin": [8, 8, z + 0.55], "rescale": True}))
        for x in (2.3, 12.6):
            els.append(cube([x, 7.45, 3.5], [x + 1.1, 8.55, 12.5], S,
                            rot={"angle": ang, "axis": "x", "origin": [x + 0.55, 8, 8], "rescale": True}))
    for box in ([7, 7, 2.0, 9, 9, 3.6], [7, 7, 12.4, 9, 9, 14.0], [2.0, 7, 7, 3.6, 9, 9], [12.4, 7, 7, 14.0, 9, 9]):
        els.append(cube(box[:3], box[3:], B))

    # --- Symmetric horizontal lattice crossarms (traverses), x -14..30, y 11.5..14.5, z 6.5..9.5 ---
    els.append(cube([-14, 13.5, 6.5], [30, 14.5, 9.5], D))   # top chord
    els.append(cube([-14, 11.5, 6.5], [30, 12.5, 9.5], D))   # bottom chord
    # vertical web posts along both arms (skip the trunk interior)
    for x0 in (-12.5, -9.5, -6.5, -3.5, -0.75, 15.25, 18, 21, 24, 27):
        els.append(cube([x0, 12.5, 7.0], [x0 + 1.0, 13.5, 9.0], S))
    # diagonal lattice web between the chords on the front/back faces of each arm
    for z in (6.6, 8.9):
        for x0, x1, ang in ((-12.2, -9.8, 45), (-6.2, -3.8, 45), (18.8, 21.2, -45), (24.8, 27.2, -45),
                            (-9.2, -6.8, -45), (-3.2, -0.8, -45), (16.8, 19.2, 45), (21.8, 24.2, 45)):
            cx = (x0 + x1) / 2
            els.append(cube([x0 - 0.4, 12.55, z], [x1 + 0.4, 13.45, z + 0.5], S,
                            rot={"angle": ang, "axis": "z", "origin": [cx, 13.0, z + 0.25]}))
    # brass reinforcement gusset plates where the crossarms join the trunk
    els.append(cube([1.0, 11.25, 6.25], [2.0, 14.75, 9.75], B))
    els.append(cube([14.0, 11.25, 6.25], [15.0, 14.75, 9.75], B))
    # tapered steel end caps at the crossarm tips
    for x0, x1 in ((-14.6, -13.9), (29.9, 30.6)):
        els.append(cube([x0, 11.25, 6.25], [x1, 14.75, 9.75], S))

    # --- Diagonal under-brackets (support struts), 45 degrees, from lower trunk up to the outer arm ---
    for z in (7.25, 8.0):
        els.append(cube([-7.5, 7.75, z], [3.5, 8.85, z + 0.75], S,
                        rot={"angle": -45, "axis": "z", "origin": [-2.0, 8.3, z + 0.375], "rescale": True}))
        els.append(cube([12.5, 7.75, z], [23.5, 8.85, z + 0.75], S,
                        rot={"angle": 45, "axis": "z", "origin": [18.0, 8.3, z + 0.375], "rescale": True}))
    # brass joint plates where the struts meet the trunk and the crossarm
    for x0, x1 in ((1.4, 2.9), (13.1, 14.6)):
        els.append(cube([x0, 4.6, 7.0], [x1, 6.2, 9.0], B))
    for x0, x1 in ((-6.9, -5.3), (21.3, 22.9)):
        els.append(cube([x0, 11.0, 7.0], [x1, 12.0, 9.0], B))

    # --- Hanging ribbed porcelain insulators under both outer crossarm tips ---
    for c in (-11, 27):
        els.append(cube([c - 1, 10.75, 7], [c + 1, 11.5, 9], B))       # upper brass mounting collar
        els.append(cube([c - 1.5, 9.75, 6.5], [c + 1.5, 10.75, 9.5], B))
        for i, y in enumerate([8.75, 7.75, 6.75, 5.75, 4.75]):
            h = 2.25 if i % 2 == 0 else 1.5
            els.append(cube([c - h, y, 8 - h], [c + h, y + 1, 8 + h], I))
        els.append(cube([c - 1, 3.75, 7], [c + 1, 4.75, 9], B))         # brass bottom cap
        els.append(cube([c - 0.75, 2.75, 7.25], [c + 0.75, 3.75, 8.75], C))  # copper wire clamp

    # --- Small flat steel mounting pads on top of the left/right arms (for side tops/sections on the wings) ---
    els.append(cube([-13, 14.5, 3], [-3, 15.5, 13], S))
    els.append(cube([19, 14.5, 3], [29, 15.5, 13], S))

    return {
        "parent": "block/block",
        "render_type": "minecraft:cutout",
        "ambientocclusion": False,
        "textures": {
            "particle": MOD + ":block/pylon_steel",
            "steel": MOD + ":block/pylon_steel",
            "dark": MOD + ":block/pylon_steel_dark",
            "brass": MOD + ":block/pylon_brass",
            "insulator": MOD + ":block/pylon_insulator",
            "copper": MOD + ":block/pylon_copper",
        },
        "elements": els,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -0.5, 0], "scale": [0.34, 0.34, 0.34]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.2, 0.2, 0.2]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.36, 0.36, 0.36]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.25, 0.25, 0.25]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.3, 0.3, 0.3]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.3, 0.3, 0.3]},
        },
    }


def model_hv_connector():
    """Create-style power-line connector (default FACING=UP): flush steel mounting flange matching pylon_base
    ([1..15] base skirt + [2..14] steel collar + corner gussets + brass terminal lugs + copper busbar collar)
    transitioning smoothly into a ribbed porcelain insulator and copper wire clamp tip."""
    S, D, B, I, C = "#steel", "#dark", "#brass", "#insulator", "#copper"
    els = [
        # Flush outer mounting skirt [1..15] matching pylon_base_side/top rim so side-mounted connectors sit seamlessly
        cube([1, 0, 1], [15, 1.25, 15], "#base_side", up="#base_top", down="#base_top"),
        # Primary 12x12 steel flange [2..14] matching pylon_base top flange and pylon_section width pixel-for-pixel
        cube([2, 1.25, 2], [14, 2.5, 14], S, up="#base_top", down="#base_top"),
        # Stepped dark-steel housing [3..13] echoing pylon_base's dark core
        cube([3, 2.5, 3], [13, 3.75, 13], D),
        # Four steel corner gusset ribs echoing pylon_base's stepped corner legs
        cube([2.25, 2.5, 2.25], [4.25, 4.0, 4.25], S),
        cube([11.75, 2.5, 2.25], [13.75, 4.0, 4.25], S),
        cube([2.25, 2.5, 11.75], [4.25, 4.0, 13.75], S),
        cube([11.75, 2.5, 11.75], [13.75, 4.0, 13.75], S),
        # Four brass side terminal lugs echoing pylon_base's [6.5..9.5] brass lugs
        cube([6.5, 1.75, 1.75], [9.5, 3.5, 3.0], B),
        cube([6.5, 1.75, 13.0], [9.5, 3.5, 14.25], B),
        cube([1.75, 1.75, 6.5], [3.0, 3.5, 9.5], B),
        cube([13.0, 1.75, 6.5], [14.25, 3.5, 9.5], B),
        # Copper busbar collar echoing pylon_base's copper band + brass retaining ring
        cube([4.25, 3.75, 4.25], [11.75, 4.75, 11.75], C),
        cube([4.5, 4.75, 4.5], [11.5, 6.0, 11.5], B),
        # Ribbed porcelain insulator stack (5 alternating ribs, matching pylon_top & pylon_fork)
        cube([4.5, 6.0, 4.5], [11.5, 7.25, 11.5], I),
        cube([5.5, 7.25, 5.5], [10.5, 8.25, 10.5], I),
        cube([4.5, 8.25, 4.5], [11.5, 9.5, 11.5], I),
        cube([5.5, 9.5, 5.5], [10.5, 10.5, 10.5], I),
        cube([4.5, 10.5, 4.5], [11.5, 11.75, 11.5], I),
        # Upper brass cap + copper wire clamp tip (anchor center at y = 14.375)
        cube([5.5, 11.75, 5.5], [10.5, 12.75, 10.5], B),
        cube([6.5, 12.75, 6.5], [9.5, 15.25, 9.5], C),
        cube([6.0, 13.75, 7.0], [10.0, 15.0, 9.0], B),
    ]
    return {
        "parent": "block/block",
        "render_type": "minecraft:cutout",
        "textures": {
            "particle": MOD + ":block/pylon_base_side",
            "base_side": MOD + ":block/pylon_base_side",
            "base_top": MOD + ":block/pylon_base_top",
            "steel": MOD + ":block/pylon_steel",
            "dark": MOD + ":block/pylon_steel_dark",
            "brass": MOD + ":block/pylon_brass",
            "insulator": MOD + ":block/pylon_insulator",
            "copper": MOD + ":block/pylon_copper",
        },
        "elements": els,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0.5, 0], "scale": [0.68, 0.68, 0.68]},
        },
    }


def model_base():
    els = [cube([0, 0, 0], [16, 3, 16], "#side", up="#top", down="#bottom")]
    # stepped, inward-leaning lattice legs
    steps = [(0.5, 3, 7), (1.5, 7, 11), (2.5, 11, 14)]
    for sx in (0, 1):
        for sz in (0, 1):
            for off, y0, y1 in steps:
                x0 = off if sx == 0 else 16 - off - 3
                z0 = off if sz == 0 else 16 - off - 3
                els.append(cube([x0, y0, z0], [x0 + 3, y1, z0 + 3], "#steel"))
    els.append(cube([5, 3, 5], [11, 14, 11], "#dark"))
    els.append(cube([4.5, 8, 4.5], [11.5, 10.5, 11.5], "#copper"))
    # brass terminal lugs on all four sides
    els.append(cube([6.5, 4.5, 3], [9.5, 7, 5], "#brass"))
    els.append(cube([6.5, 4.5, 11], [9.5, 7, 13], "#brass"))
    els.append(cube([3, 4.5, 6.5], [5, 7, 9.5], "#brass"))
    els.append(cube([11, 4.5, 6.5], [13, 7, 9.5], "#brass"))
    els.append(cube([2, 14, 2], [14, 16, 14], "#steel", up="#top"))
    return {
        "parent": "block/block",
        "render_type": "minecraft:cutout",
        "textures": {
            "particle": MOD + ":block/pylon_base_side", "side": MOD + ":block/pylon_base_side",
            "top": MOD + ":block/pylon_base_top", "bottom": MOD + ":block/pylon_base_bottom",
            "steel": MOD + ":block/pylon_steel", "dark": MOD + ":block/pylon_steel_dark",
            "copper": MOD + ":block/pylon_copper", "brass": MOD + ":block/pylon_brass",
        },
        "elements": els,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
        },
    }


BASE_TEXTURES = {
    "particle": MOD + ":block/pylon_base_side", "side": MOD + ":block/pylon_base_side",
    "top": MOD + ":block/pylon_base_top", "bottom": MOD + ":block/pylon_base_bottom",
    "steel": MOD + ":block/pylon_steel", "dark": MOD + ":block/pylon_steel_dark",
    "copper": MOD + ":block/pylon_copper", "brass": MOD + ":block/pylon_brass",
}

# Cross-section shared by every junction piece exactly at the block boundary: 12x12 steel collar [2..14] x [2..14].
JUNCTION = (2, 14)


def model_base_connector_side():
    """Connecting geometry added to the NORTH face of pylon_base when a Power Line Connector is mounted there
    (rotated by y=90/180/270 for east/south/west). A stepped steel shroud grows out of the base's dark core
    (z = 5) and lattice legs toward the block boundary z = 0, ending in a 12x12 [2..14]x[2..14] collar whose
    north end-cap is omitted (it is hidden inside the seam). The connector's hv_connector_base variant starts
    with the identical 12x12 collar, so both blocks read as one continuous housing."""
    S, D, B, C = "#steel", "#dark", "#brass", "#copper"
    els = [
        # Inner dark-steel neck leaving the base core [5..11]
        cube([4.5, 4.5, 3.5], [11.5, 11.5, 5.0], D),
        # Middle stepped steel shroud
        cube([3, 3, 2], [13, 13, 3.5], S),
        # Outer 12x12 collar reaching the boundary z = 0 (end-cap omitted)
        cube([2, 2, 0], [14, 14, 2], S, faces=["south", "east", "west", "up", "down"]),
        # Copper band echoing the base's copper ring, wrapped around the middle shroud
        cube([2.75, 6.75, 1.9], [13.25, 9.25, 3.6], C),
        # Four steel corner gusset ribs on the collar
        cube([2, 2, 0], [4, 4, 2.5], S, faces=["south", "east", "west", "up", "down"]),
        cube([12, 2, 0], [14, 4, 2.5], S, faces=["south", "east", "west", "up", "down"]),
        cube([2, 12, 0], [4, 14, 2.5], S, faces=["south", "east", "west", "up", "down"]),
        cube([12, 12, 0], [14, 14, 2.5], S, faces=["south", "east", "west", "up", "down"]),
        # Brass bolted trim lugs on the four collar sides (echoing the base's brass terminal lugs)
        cube([6.5, 1.75, 0.25], [9.5, 3.25, 1.9], B),
        cube([6.5, 12.75, 0.25], [9.5, 14.25, 1.9], B),
        cube([1.75, 6.5, 0.25], [3.25, 9.5, 1.9], B),
        cube([12.75, 6.5, 0.25], [14.25, 9.5, 1.9], B),
    ]
    return {"parent": "block/block", "render_type": "minecraft:cutout", "textures": dict(BASE_TEXTURES), "elements": els}


def model_base_connector_up():
    """Top adapter: the base's top collar [2..14]x[2..14] already reaches y = 16, so this only adds four brass
    corner brackets and a copper band on the collar sides that visually clamp it to a connector mounted on top."""
    B, C = "#brass", "#copper"
    els = []
    for x, z in [(1.75, 1.75), (12.25, 1.75), (1.75, 12.25), (12.25, 12.25)]:
        els.append(cube([x, 13.75, z], [x + 2, 15.75, z + 2], B))
    els.append(cube([4.5, 14.25, 1.75], [11.5, 15.25, 2.0], C))
    els.append(cube([4.5, 14.25, 14.0], [11.5, 15.25, 14.25], C))
    els.append(cube([1.75, 14.25, 4.5], [2.0, 15.25, 11.5], C))
    els.append(cube([14.0, 14.25, 4.5], [14.25, 15.25, 11.5], C))
    return {"parent": "block/block", "render_type": "minecraft:cutout", "textures": dict(BASE_TEXTURES), "elements": els}


def model_base_connector_down():
    """Bottom adapter: a 12x12 steel sleeve inside the solid [0..16] plinth (y 0..3). It is fully enclosed by the
    plinth, so the base looks unchanged from outside, while its footprint matches the 12x12 seam cross-section."""
    els = [cube([2, 0.01, 2], [14, 2.99, 14], "#steel", faces=["up"])]
    return {"parent": "block/block", "render_type": "minecraft:cutout", "textures": dict(BASE_TEXTURES), "elements": els}


def model_hv_connector_base():
    """Seamless Power Line Connector variant used when attached_to_base=true (default orientation FACING=UP).
    Starts at y = 0 with the same 12x12 [2..14]x[2..14] steel collar (down end-cap omitted) that the pylon base
    junction pieces end with, with steel corner gussets and brass trim lugs continuing the base-side shroud,
    then steps through the dark-steel neck into the unchanged copper collar, ribbed porcelain insulator and
    copper wire clamp (tip centre y = 14.375, so the wire anchor is identical to the standalone connector)."""
    S, D, B, I, C = "#steel", "#dark", "#brass", "#insulator", "#copper"
    els = [
        # 12x12 steel collar continuing the base junction (no bottom cap)
        cube([2, 0, 2], [14, 2.5, 14], S, up="#base_top", faces=["north", "south", "east", "west", "up"]),
        # Four steel corner gusset ribs aligned with the base-side gussets
        cube([2, 2.5, 2], [4, 4.0, 4], S),
        cube([12, 2.5, 2], [14, 4.0, 4], S),
        cube([2, 2.5, 12], [4, 4.0, 14], S),
        cube([12, 2.5, 12], [14, 4.0, 14], S),
        # Brass bolted trim lugs aligned with the base-side lugs
        cube([6.5, 0.25, 1.75], [9.5, 1.75, 3.25], B),
        cube([6.5, 0.25, 12.75], [9.5, 1.75, 14.25], B),
        cube([1.75, 0.25, 6.5], [3.25, 1.75, 9.5], B),
        cube([12.75, 0.25, 6.5], [14.25, 1.75, 9.5], B),
        # Stepped dark-steel neck
        cube([3, 2.5, 3], [13, 3.75, 13], D),
    ]
    # Everything from the copper busbar collar upward is identical to the standalone connector.
    standalone = model_hv_connector()["elements"]
    els.extend(standalone[11:])
    return {
        "parent": "block/block",
        "render_type": "minecraft:cutout",
        "textures": dict(model_hv_connector()["textures"]),
        "elements": els,
        "display": model_hv_connector()["display"],
    }


def model_top():
    S, D, B, I = "#steel", "#dark", "#brass", "#insulator"
    els = [
        cube([2, 0, 2], [14, 2, 14], S),            # mounting collar on the lattice
        cube([6, 2, 6], [10, 12, 10], S),           # mast
        cube([-12, 11, 6.5], [28, 13.5, 9.5], D),   # crossarm (traverse)
        cube([6.5, 12, 6.5], [9.5, 15, 9.5], S),    # peak
        cube([7.25, 15, 7.25], [8.75, 16, 8.75], B),
        # diagonal braces mast -> crossarm
        cube([-3.5, 8, 7.25], [7.5, 9, 8.75], S, rot={"angle": -45, "axis": "z", "origin": [2, 8.5, 8]}),
        cube([8.5, 8, 7.25], [19.5, 9, 8.75], S, rot={"angle": 45, "axis": "z", "origin": [14, 8.5, 8]}),
    ]
    for c in (-8, 24):  # hanging ribbed porcelain insulator strings with brass caps
        els.append(cube([c - 1, 13.5, 7], [c + 1, 14, 9], B))
        els.append(cube([c - 1.5, 10, 6.5], [c + 1.5, 11, 9.5], B))
        for i, y in enumerate([9, 8, 7, 6, 5]):
            h = 2.25 if i % 2 == 0 else 1.5
            els.append(cube([c - h, y, 8 - h], [c + h, y + 1, 8 + h], I))
        els.append(cube([c - 1, 3.5, 7], [c + 1, 5, 9], B))
    return {
        "parent": "block/block",
        "render_type": "minecraft:cutout",
        "textures": {
            "particle": MOD + ":block/pylon_steel", "steel": MOD + ":block/pylon_steel",
            "dark": MOD + ":block/pylon_steel_dark", "brass": MOD + ":block/pylon_brass",
            "insulator": MOD + ":block/pylon_insulator",
        },
        "elements": els,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -1, 0], "scale": [0.34, 0.34, 0.34]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.2, 0.2, 0.2]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.36, 0.36, 0.36]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.25, 0.25, 0.25]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.3, 0.3, 0.3]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.3, 0.3, 0.3]},
        },
    }



def model_transformer():
    """Compact Create-style Power Line Transformer (1x1x1): dark steel base with brass anchor bolts,
    central transformer tank with visible wound copper coils behind vertical cooling fins, brass-framed
    standard FE output terminals on horizontal faces, and a top ceramic ribbed insulator bushing with a
    copper wire clamp centered at (8, 15.4, 8)."""
    els = [
        # Heavy base mounting plate (1..15, y 0..2)
        cube((1, 0, 1), (15, 2, 15), "steel_dark", up="base_top", down="base_top"),
        # 4 corner brass anchor bolts on the base flange
        cube((1.5, 2, 1.5), (3, 2.6, 3), "brass"),
        cube((13, 2, 1.5), (14.5, 2.6, 3), "brass"),
        cube((1.5, 2, 13), (3, 2.6, 14.5), "brass"),
        cube((13, 2, 13), (14.5, 2.6, 14.5), "brass"),
        # Central transformer tank core (3..13, y 2..10.5)
        cube((3, 2, 3), (13, 10.5, 13), "base_side", up="steel_dark", down="steel_dark"),
        # Wound copper coils protruding slightly between the vertical cooling fins
        cube((2.5, 3.2, 4.4), (13.5, 9.2, 11.6), "copper"),
        cube((4.4, 3.2, 2.5), (11.6, 9.2, 13.5), "copper"),
    ]
    # Vertical steel cooling fins on X-sides (east/west) and Z-sides (north/south)
    for z0, z1 in ((3.1, 4.1), (5.8, 6.8), (9.2, 10.2), (11.9, 12.9)):
        els.append(cube((2.0, 2.4, z0), (3.1, 10.2, z1), "steel_dark"))
        els.append(cube((12.9, 2.4, z0), (14.0, 10.2, z1), "steel_dark"))
    for x0, x1 in ((3.1, 4.1), (5.8, 6.8), (9.2, 10.2), (11.9, 12.9)):
        els.append(cube((x0, 2.4, 2.0), (x1, 10.2, 3.1), "steel_dark"))
        els.append(cube((x0, 2.4, 12.9), (x1, 10.2, 14.0), "steel_dark"))
    # Brass-framed standard FE output terminals on horizontal faces (prominent front north socket + side collars)
    els += [
        # Front (north) FE output plate + copper contact
        cube((5.5, 3.6, 1.8), (10.5, 8.6, 3.0), "brass"),
        cube((6.6, 4.7, 1.3), (9.4, 7.5, 1.9), "copper"),
        # South / East / West FE output plates
        cube((5.8, 4.0, 13.0), (10.2, 8.2, 14.2), "brass"),
        cube((6.8, 5.0, 14.1), (9.2, 7.2, 14.6), "copper"),
        cube((1.8, 4.0, 5.8), (3.0, 8.2, 10.2), "brass"),
        cube((1.4, 5.0, 6.8), (1.9, 7.2, 9.2), "copper"),
        cube((13.0, 4.0, 5.8), (14.2, 8.2, 10.2), "brass"),
        cube((14.1, 5.0, 6.8), (14.6, 7.2, 9.2), "copper"),
        # Top cover plate & brass trim ring
        cube((2.5, 10.5, 2.5), (13.5, 11.5, 13.5), "steel_dark", up="steel"),
        cube((3.5, 11.5, 3.5), (12.5, 12.1, 12.5), "brass"),
        # Top ceramic ribbed insulator bushing + copper wire clamp at (8, 15.4, 8)
        cube((6.5, 12.1, 6.5), (9.5, 12.8, 9.5), "steel"),
        cube((7.0, 12.8, 7.0), (9.0, 15.0, 9.0), "insulator"),
        cube((6.0, 13.1, 6.0), (10.0, 13.7, 10.0), "insulator"),
        cube((6.2, 14.1, 6.2), (9.8, 14.7, 9.8), "insulator"),
        cube((6.9, 14.9, 6.9), (9.1, 15.9, 9.1), "copper"),
    ]
    return {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": MOD + ":block/pylon_base_side",
            "steel": MOD + ":block/pylon_steel",
            "steel_dark": MOD + ":block/pylon_steel_dark",
            "brass": MOD + ":block/pylon_brass",
            "copper": MOD + ":block/pylon_copper",
            "base_side": MOD + ":block/pylon_base_side",
            "base_top": MOD + ":block/pylon_base_top",
            "insulator": MOD + ":block/pylon_insulator",
        },
        "elements": els,
    }

def gen_models():
    m = os.path.join(ASSETS, "models")
    wjson(os.path.join(m, "block", "pylon_section.json"), model_section())
    wjson(os.path.join(m, "block", "pylon_fork.json"), model_fork())
    wjson(os.path.join(m, "block", "pylon_base.json"), model_base())
    wjson(os.path.join(m, "block", "pylon_top.json"), model_top())
    wjson(os.path.join(m, "block", "hv_connector.json"), model_hv_connector())
    wjson(os.path.join(m, "block", "pylon_transformer.json"), model_transformer())
    wjson(os.path.join(m, "block", "pylon_base_connector_side.json"), model_base_connector_side())
    wjson(os.path.join(m, "block", "pylon_base_connector_up.json"), model_base_connector_up())
    wjson(os.path.join(m, "block", "pylon_base_connector_down.json"), model_base_connector_down())
    wjson(os.path.join(m, "block", "hv_connector_base.json"), model_hv_connector_base())
    for b in ("pylon_base", "pylon_section", "pylon_fork", "pylon_top", "hv_connector", "pylon_transformer"):
        wjson(os.path.join(m, "item", b + ".json"), {"parent": MOD + ":block/" + b})
    wjson(os.path.join(m, "item", "hv_wire.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": MOD + ":item/hv_wire"}})
    bs = os.path.join(ASSETS, "blockstates")
    base_parts = [{"apply": {"model": MOD + ":block/pylon_base"}}]
    for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        base_parts.append({"when": {"conn_" + d: "true"},
                           "apply": {"model": MOD + ":block/pylon_base_connector_side", **({"y": y} if y else {})}})
    base_parts.append({"when": {"conn_up": "true"}, "apply": {"model": MOD + ":block/pylon_base_connector_up"}})
    base_parts.append({"when": {"conn_down": "true"}, "apply": {"model": MOD + ":block/pylon_base_connector_down"}})
    wjson(os.path.join(bs, "pylon_base.json"), {"multipart": base_parts})
    wjson(os.path.join(bs, "pylon_section.json"), {"variants": {"": {"model": MOD + ":block/pylon_section"}}})
    wjson(os.path.join(bs, "pylon_fork.json"), {"variants": {
        "facing=" + f: {"model": MOD + ":block/pylon_fork", **({"y": y} if y else {})}
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
    }})
    wjson(os.path.join(bs, "pylon_top.json"), {"variants": {
        "facing=" + f: {"model": MOD + ":block/pylon_top", **({"y": y} if y else {})}
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
    }})
    wjson(os.path.join(bs, "pylon_transformer.json"), {"variants": {
        "facing=" + f: {"model": MOD + ":block/pylon_transformer", **({"y": y} if y else {})}
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
    }})
    hv_variants = {}
    for attached, mdl in (("false", "hv_connector"), ("true", "hv_connector_base")):
        for casing in ("none", "andesite", "brass", "copper"):
            for f, rot in (("up", {}), ("down", {"x": 180}), ("north", {"x": 90}),
                           ("south", {"x": 90, "y": 180}), ("east", {"x": 90, "y": 90}), ("west", {"x": 90, "y": 270})):
                key = f"attached_to_base={attached},casing={casing},facing={f}"
                if casing == "none":
                    hv_variants[key] = {"model": MOD + ":block/" + mdl, **rot}
                else:
                    hv_variants[key] = {"model": f"create:block/{casing}_casing"}
    wjson(os.path.join(bs, "hv_connector.json"), {"variants": hv_variants})

    uc_multipart = [
        {"when": {"casing": "none"}, "apply": {"model": MOD + ":block/underground_cable_core"}},
        {"when": {"casing": "none", "north": "true"}, "apply": {"model": MOD + ":block/underground_cable_arm"}},
        {"when": {"casing": "none", "east": "true"}, "apply": {"model": MOD + ":block/underground_cable_arm", "y": 90}},
        {"when": {"casing": "none", "south": "true"}, "apply": {"model": MOD + ":block/underground_cable_arm", "y": 180}},
        {"when": {"casing": "none", "west": "true"}, "apply": {"model": MOD + ":block/underground_cable_arm", "y": 270}},
        {"when": {"casing": "none", "up": "true"}, "apply": {"model": MOD + ":block/underground_cable_arm", "x": 270}},
        {"when": {"casing": "none", "down": "true"}, "apply": {"model": MOD + ":block/underground_cable_arm", "x": 90}},
        {"when": {"casing": "andesite"}, "apply": {"model": "create:block/andesite_casing"}},
        {"when": {"casing": "brass"}, "apply": {"model": "create:block/brass_casing"}},
        {"when": {"casing": "copper"}, "apply": {"model": "create:block/copper_casing"}},
    ]
    wjson(os.path.join(bs, "underground_cable.json"), {"multipart": uc_multipart})


# ------------------------------------------------------------------ data
def mc_recipe(pattern, key, result, count, mirrored=True):
    k = {}
    for ch, ing in key.items():
        k[ch] = {"tag": ing[1:]} if ing.startswith("#") else {"item": ing}
    return {
        "type": "create:mechanical_crafting",
        "accept_mirrored": mirrored,
        "category": "misc",
        "key": dict(sorted(k.items())),
        "pattern": pattern,
        "result": {"count": count, "id": MOD + ":" + result},
        "show_notification": False,
    }


def gen_data():
    r = os.path.join(DATA, "recipe", "mechanical_crafting")
    wjson(os.path.join(r, "pylon_base.json"), mc_recipe(
        ["IGI", "BCB", "AAA"],
        {"I": "create:iron_sheet", "G": "create:metal_girder", "B": "#c:ingots/brass",
         "C": "#c:storage_blocks/copper", "A": "create:andesite_alloy"}, "pylon_base", 1, False))
    wjson(os.path.join(r, "pylon_section.json"), mc_recipe(
        ["G G", "IAI", "G G"],
        {"G": "create:metal_girder", "I": "create:iron_sheet", "A": "create:andesite_alloy"}, "pylon_section", 4, False))
    wjson(os.path.join(r, "pylon_fork.json"), mc_recipe(
        ["G B G", " IGI ", "  G  "],
        {"G": "create:metal_girder", "B": "create:brass_sheet", "I": "create:iron_sheet"}, "pylon_fork", 2, False))
    wjson(os.path.join(r, "pylon_top.json"), mc_recipe(
        ["QIGIQ", "C B C", "  G  "],
        {"Q": "minecraft:white_terracotta", "I": "create:iron_sheet", "G": "create:metal_girder",
         "C": "create:copper_sheet", "B": "create:brass_sheet"}, "pylon_top", 1, False))
    wjson(os.path.join(r, "hv_connector.json"), mc_recipe(
        [" C ", "QBQ", "IAI"],
        {"C": "create:copper_sheet", "Q": "minecraft:white_terracotta", "B": "create:brass_sheet",
         "I": "create:iron_sheet", "A": "create:andesite_alloy"}, "hv_connector", 4, False))
    wjson(os.path.join(r, "hv_wire.json"), mc_recipe(
        ["WSW", "WAW", "WSW"],
        {"W": "create_new_age:copper_wire", "S": "create:iron_sheet", "A": "create:andesite_alloy"}, "hv_wire", 4, False))
    wjson(os.path.join(r, "pylon_transformer.json"), mc_recipe(
        [" H ", "BWB", "ICI"],
        {"H": MOD + ":hv_connector", "B": "create:brass_sheet", "W": "create_new_age:copper_wire",
         "I": "create:iron_sheet", "C": "#c:storage_blocks/copper"}, "pylon_transformer", 1, False))
    for b in ("pylon_base", "pylon_section", "pylon_fork", "pylon_top", "hv_connector", "pylon_transformer"):
        wjson(os.path.join(DATA, "loot_table", "blocks", b + ".json"), {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "bonus_rolls": 0,
                       "entries": [{"type": "minecraft:item", "name": MOD + ":" + b}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
            "random_sequence": MOD + ":blocks/" + b,
        })
    blocks = [
        MOD + ":pylon_base",
        MOD + ":pylon_section",
        MOD + ":pylon_fork",
        MOD + ":pylon_top",
        MOD + ":hv_connector",
        MOD + ":pylon_transformer",
        MOD + ":fast_heat_pipe",
        MOD + ":underground_cable",
    ]
    wjson(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"), {"replace": False, "values": blocks})
    wjson(os.path.join(RES, "data", "minecraft", "tags", "block", "needs_stone_tool.json"), {"replace": False, "values": blocks})


LANG = {
    "en_us": {
        "itemGroup.createnewagepatch": "Create: New Age Patch",
        "block.createnewagepatch.pylon_base": "Power Pylon Base",
        "block.createnewagepatch.pylon_section": "Power Pylon Section",
        "block.createnewagepatch.pylon_fork": "Pylon Fork Section",
        "block.createnewagepatch.pylon_top": "Power Pylon Top",
        "block.createnewagepatch.hv_connector": "Power Line Connector",
        "block.createnewagepatch.pylon_transformer": "Power Line Transformer",
        "item.createnewagepatch.hv_wire": "Power Line Wire",
        "createnewagepatch.hv_wire.tooltip": "Right-click two Pylon Tops, Fork Sections, Connectors, or Transformers (max %s blocks apart)",
        "createnewagepatch.hv_wire.tooltip_selected": "First point: %s, %s, %s",
        "createnewagepatch.hv_wire.first": "First connection point selected at %s, %s, %s",
        "createnewagepatch.hv_wire.first_missing": "The first connection point no longer exists",
        "createnewagepatch.hv_wire.other_dimension": "The first connection point is in another dimension",
        "createnewagepatch.hv_wire.same": "Select a different connection point",
        "createnewagepatch.hv_wire.too_far": "Too far: %s / %s blocks",
        "createnewagepatch.hv_wire.already": "These points are already connected",
        "createnewagepatch.hv_wire.full": "A connection point can hold at most %s lines",
        "createnewagepatch.hv_wire.connected": "Power line connected (%s blocks)",
        "createnewagepatch.hv_wire.cleared": "Wire selection cleared",
        "createnewagepatch.hv_wire.disconnected": "Disconnected %s power line(s)",
        "createnewagepatch.hv_wire.no_lines": "No power lines connected here",
        "createnewagepatch.goggles.pylon_base.header": "Power Pylon Base:",
        "createnewagepatch.goggles.pylon_top.header": "Power Pylon Top:",
        "createnewagepatch.goggles.pylon_fork.header": "Pylon Fork Section:",
        "createnewagepatch.goggles.hv_connector.header": "Power Line Connector:",
        "createnewagepatch.goggles.hv_connector.nodes": "Network nodes: %s",
        "createnewagepatch.goggles.pylon_transformer.header": "Power Line Transformer:",
        "createnewagepatch.goggles.pylon_transformer.output": "FE Output: %s FE/t",
        "createnewagepatch.goggles.pylon_transformer.status_active": "Status: Power flowing",
        "createnewagepatch.goggles.pylon_transformer.status_idle": "Status: Idle",
        "createnewagepatch.goggles.pylon.height": "Tower height: %s blocks",
        "createnewagepatch.goggles.pylon.top_linked": "Linked to a pylon top",
        "createnewagepatch.goggles.pylon.tops_linked": "Linked to %s pylon tops",
        "createnewagepatch.goggles.pylon.top_missing": "No pylon top above (stack sections + a top)",
        "createnewagepatch.goggles.pylon.base_linked": "Linked to a pylon base",
        "createnewagepatch.goggles.pylon.base_missing": "No pylon base below",
        "createnewagepatch.goggles.pylon.lines": "Power lines: %s, nodes in network: %s",
        "createnewagepatch.goggles.pylon.line_count": "Power lines: %s / %s",
        "createnewagepatch.goggles.pylon.line_entry": "-> %s, %s, %s (%s blocks)",
        "createnewagepatch.goggles.pylon.stored": "Buffer: %s / %s FE",
        "createnewagepatch.goggles.pylon.io": "In: %s FE/t, out: %s FE/t",
        "createnewagepatch.goggles.pylon.network": "Network throughput: %s FE/t",
        "subtitles.createnewagepatch.hv_hum": "Power line hums",
        "createnewagepatch.casing.andesite": "Andesite Casing",
        "createnewagepatch.casing.brass": "Brass Casing",
        "createnewagepatch.casing.copper": "Copper Casing",
        "createnewagepatch.goggles.casing.installed": "Casing: %s",
        "createnewagepatch.goggles.casing.remove_hint": "Right-click with empty hand or Wrench to remove",
    },
    "ru_ru": {
        "itemGroup.createnewagepatch": "Create: New Age Patch",
        "block.createnewagepatch.pylon_base": "Основание опоры ЛЭП",
        "block.createnewagepatch.pylon_section": "Секция опоры ЛЭП",
        "block.createnewagepatch.pylon_fork": "Секция-развилка опоры ЛЭП",
        "block.createnewagepatch.pylon_top": "Верхушка опоры ЛЭП",
        "block.createnewagepatch.hv_connector": "Коннектор ЛЭП",
        "block.createnewagepatch.pylon_transformer": "Трансформатор ЛЭП",
        "item.createnewagepatch.hv_wire": "Провод ЛЭП",
        "createnewagepatch.hv_wire.tooltip": "ПКМ по двум верхушкам, развилкам, коннекторам или трансформаторам ЛЭП (не дальше %s блоков)",
        "createnewagepatch.hv_wire.tooltip_selected": "Первая точка: %s, %s, %s",
        "createnewagepatch.hv_wire.first": "Выбрана первая точка ЛЭП (%s, %s, %s)",
        "createnewagepatch.hv_wire.first_missing": "Первая точка ЛЭП больше не существует",
        "createnewagepatch.hv_wire.other_dimension": "Первая точка ЛЭП в другом измерении",
        "createnewagepatch.hv_wire.same": "Выберите другую точку ЛЭП",
        "createnewagepatch.hv_wire.too_far": "Слишком далеко: %s / %s блоков",
        "createnewagepatch.hv_wire.already": "Эти точки уже соединены",
        "createnewagepatch.hv_wire.full": "К одной точке можно подключить не более %s линий",
        "createnewagepatch.hv_wire.connected": "Линия ЛЭП подключена (%s бл.)",
        "createnewagepatch.hv_wire.cleared": "Выбор точки ЛЭП сброшен",
        "createnewagepatch.hv_wire.disconnected": "Отключено линий ЛЭП: %s",
        "createnewagepatch.hv_wire.no_lines": "Здесь нет подключённых линий ЛЭП",
        "createnewagepatch.goggles.pylon_base.header": "Основание опоры ЛЭП:",
        "createnewagepatch.goggles.pylon_top.header": "Верхушка опоры ЛЭП:",
        "createnewagepatch.goggles.pylon_fork.header": "Секция-развилка опоры ЛЭП:",
        "createnewagepatch.goggles.hv_connector.header": "Коннектор ЛЭП:",
        "createnewagepatch.goggles.hv_connector.nodes": "Узлов в сети: %s",
        "createnewagepatch.goggles.pylon_transformer.header": "Трансформатор ЛЭП:",
        "createnewagepatch.goggles.pylon_transformer.output": "Выход FE: %s FE/t",
        "createnewagepatch.goggles.pylon_transformer.status_active": "Статус: идёт поток энергии",
        "createnewagepatch.goggles.pylon_transformer.status_idle": "Статус: простой",
        "createnewagepatch.goggles.pylon.height": "Высота опоры: %s бл.",
        "createnewagepatch.goggles.pylon.top_linked": "Связано с верхушкой опоры",
        "createnewagepatch.goggles.pylon.tops_linked": "Связано с верхушками опор: %s",
        "createnewagepatch.goggles.pylon.top_missing": "Нет верхушки сверху (поставьте секции и верхушку)",
        "createnewagepatch.goggles.pylon.base_linked": "Связано с основанием опоры",
        "createnewagepatch.goggles.pylon.base_missing": "Нет основания снизу",
        "createnewagepatch.goggles.pylon.lines": "Линий ЛЭП: %s, узлов в сети: %s",
        "createnewagepatch.goggles.pylon.line_count": "Линий ЛЭП: %s / %s",
        "createnewagepatch.goggles.pylon.line_entry": "-> %s, %s, %s (%s бл.)",
        "createnewagepatch.goggles.pylon.stored": "Буфер: %s / %s FE",
        "createnewagepatch.goggles.pylon.io": "Вход: %s FE/t, выход: %s FE/t",
        "createnewagepatch.goggles.pylon.network": "Пропускная способность сети: %s FE/t",
        "subtitles.createnewagepatch.hv_hum": "Гул ЛЭП",
        "createnewagepatch.casing.andesite": "Андезитовый корпус",
        "createnewagepatch.casing.brass": "Латунный корпус",
        "createnewagepatch.casing.copper": "Медный корпус",
        "createnewagepatch.goggles.casing.installed": "Обшивка: %s",
        "createnewagepatch.goggles.casing.remove_hint": "ПКМ пустой рукой или гаечным ключом — снять обшивку",
    },
}

def gen_lang():
    for code, entries in LANG.items():
        path = os.path.join(ASSETS, "lang", code + ".json")
        cur = {}
        if os.path.exists(path):
            with open(path, encoding="utf-8") as f:
                cur = json.load(f)
        cur.update(entries)
        wjson(path, cur)


if __name__ == "__main__":
    gen_textures()
    gen_models()
    gen_data()
    gen_lang()
    print("LEP assets generated")
