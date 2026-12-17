#!/usr/bin/env python3
"""Generates the assets of fissioncore:reactor_rod (v0.3.0): textures, models, blockstate, item model, recipe,
loot table, tags. Original FissionCore art (light steel + brass frame around a glass fuel core, Cherenkov glow)."""
import json, math, pathlib
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent / 'src' / 'main' / 'resources'
A = ROOT / 'assets' / 'fissioncore'
D = ROOT / 'data'
TEX = A / 'textures' / 'block' / 'reactor_rod'
MOD = A / 'models' / 'block' / 'reactor_rod'
TEX.mkdir(parents=True, exist_ok=True)
MOD.mkdir(parents=True, exist_ok=True)

STEEL = [(222, 226, 231), (198, 203, 210), (172, 178, 187), (141, 147, 157), (108, 113, 123), (78, 82, 91)]
BRASS = [(250, 214, 128), (230, 184, 88), (200, 150, 60), (160, 112, 42), (118, 80, 30)]


def clamp(v):
    return max(0, min(255, int(round(v))))


def frame_tex():
    """Steel post texture: lit left edge, shaded right edge, rivets, brushed grain."""
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            col = x % 4
            c = STEEL[[1, 2, 2, 4][col]]
            grain = ((x * 7 + y * 13) % 5) - 2
            c = tuple(clamp(v + grain * 2) for v in c)
            if y in (0, 15):
                c = STEEL[4]
            im.putpixel((x, y), c + (255,))
    for y in (3, 12):
        for x in range(1, 16, 4):
            im.putpixel((x, y), STEEL[0] + (255,))
            im.putpixel((x, y + 1), STEEL[5] + (255,))
    return im


def band_tex():
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            row = y % 4
            c = BRASS[[0, 1, 2, 3][row]]
            if (x + y) % 6 == 0:
                c = tuple(clamp(v + 12) for v in c)
            im.putpixel((x, y), c + (255,))
    return im


def cap_tex():
    """End cap plate: steel with a brass ring and a dark bore."""
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if x in (0, 15) or y in (0, 15):
                c = STEEL[4]
            elif d < 2.6:
                c = (34, 40, 52)
            elif d < 3.6:
                c = BRASS[3]
            elif d < 5.0:
                c = BRASS[1] if (x + y) % 3 else BRASS[0]
            elif d < 5.8:
                c = BRASS[3]
            else:
                c = STEEL[1] if (x * 3 + y) % 7 else STEEL[2]
            im.putpixel((x, y), c + (255,))
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        im.putpixel((x, y), STEEL[0] + (255,))
        im.putpixel((x + (1 if x < 8 else -1), y + (1 if y < 8 else -1)), STEEL[5] + (255,))
    return im


def core_frame(power, phase):
    """Glass fuel core: 6 px wide band (u 5..11) of stacked pellets behind glass; power 0 dark, 1..4 Cherenkov blue."""
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            gx = (x - 5) if 5 <= x <= 10 else None
            if gx is None:
                c = (44, 54, 70)
            elif gx in (0, 5):
                c = (70, 88, 110) if power == 0 else (60, 110, 170)
            else:
                seam = (y % 4 == 3)
                if power == 0:
                    base = (52, 66, 84) if not seam else (32, 40, 52)
                    if gx == 1:
                        base = tuple(v + 14 for v in base)
                    c = base
                else:
                    k = power / 4.0
                    wave = 0.5 + 0.5 * math.sin((y + phase * 2) * math.pi / 4.0 + gx * 0.4)
                    centre = 1.0 - abs(gx - 2.5) / 2.5
                    lum = 0.35 + 0.45 * k + 0.2 * wave * k + 0.15 * centre
                    if seam:
                        lum *= 0.72
                    r = 30 + 150 * lum * lum
                    g = 90 + 150 * lum
                    b = 190 + 70 * lum
                    if gx == 1:
                        r, g, b = r + 40, g + 25, b + 10
                    c = (clamp(r), clamp(g), clamp(b))
            im.putpixel((x, y), c + (255,))
    return im


def save_anim(name, frames, frametime=3):
    sheet = Image.new('RGBA', (16, 16 * len(frames)))
    for i, f in enumerate(frames):
        sheet.paste(f, (0, 16 * i))
    sheet.save(TEX / (name + '.png'))
    (TEX / (name + '.png.mcmeta')).write_text(json.dumps({'animation': {'frametime': frametime, 'interpolate': True}}, indent=2) + '\n')


frame_tex().save(TEX / 'frame.png')
band_tex().save(TEX / 'band.png')
cap_tex().save(TEX / 'cap.png')
core_frame(0, 0).save(TEX / 'core_0.png')
m = TEX / 'core_0.png.mcmeta'
if m.exists():
    m.unlink()
for p in range(1, 5):
    save_anim('core_%d' % p, [core_frame(p, ph) for ph in range(8)], frametime=max(1, 5 - p))

T = 'fissioncore:block/reactor_rod/'


def faces(tex, uvs, skip=()):
    return {f: {'texture': tex, 'uv': uvs[f]} for f in ('north', 'south', 'east', 'west', 'up', 'down') if f not in skip}


def box(fr, to, tex, side_uv=None, end_uv=None, skip=(), extra=None):
    x0, y0, z0 = fr
    x1, y1, z1 = to
    uv = {
        'north': side_uv or [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        'south': side_uv or [x0, 16 - y1, x1, 16 - y0],
        'east': side_uv or [16 - z1, 16 - y1, 16 - z0, 16 - y0],
        'west': side_uv or [z0, 16 - y1, z1, 16 - y0],
        'up': end_uv or [x0, z0, x1, z1],
        'down': end_uv or [x0, 16 - z1, x1, 16 - z0],
    }
    e = {'from': list(fr), 'to': list(to), 'faces': faces(tex, uv, skip)}
    if extra:
        e.update(extra)
    return e


def write_model(name, elements, textures, extra=None):
    m = {'textures': dict(textures), 'elements': elements}
    m['textures'].setdefault('particle', T + 'frame')
    m['render_type'] = 'minecraft:cutout'
    if extra:
        m.update(extra)
    (MOD / (name + '.json')).write_text(json.dumps(m, indent=2) + '\n')


posts = []
for (x, z) in ((3, 3), (11, 3), (3, 11), (11, 11)):
    posts.append(box((x, 0, z), (x + 2, 16, z + 2), '#frame', side_uv=[x, 0, x + 2, 16], end_uv=[x, z, x + 2, z + 2]))
bands = []
for y0 in (1, 7, 13):
    bands += [
        box((5, y0, 4), (11, y0 + 2, 5), '#band', side_uv=[5, y0, 11, y0 + 2], end_uv=[5, 4, 11, 5]),
        box((5, y0, 11), (11, y0 + 2, 12), '#band', side_uv=[5, y0, 11, y0 + 2], end_uv=[5, 11, 11, 12]),
        box((4, y0, 5), (5, y0 + 2, 11), '#band', side_uv=[5, y0, 11, y0 + 2], end_uv=[4, 5, 5, 11]),
        box((11, y0, 5), (12, y0 + 2, 11), '#band', side_uv=[5, y0, 11, y0 + 2], end_uv=[11, 5, 12, 11]),
    ]
write_model('frame', posts + bands, {'frame': T + 'frame', 'band': T + 'band'})

for p in range(5):
    extra = {'neoforge_data': {'block_light': 15, 'sky_light': 15}} if p > 0 else None
    core = box((5, 0, 5), (11, 16, 11), '#core', side_uv=[5, 0, 11, 16], end_uv=[5, 5, 11, 11], extra=extra)
    if p > 0:
        core['shade'] = False
    write_model('core_%d' % p, [core], {'core': T + 'core_%d' % p, 'particle': T + 'core_%d' % p})

cap_bottom = box((2, 0, 2), (14, 2, 14), '#cap', side_uv=[2, 14, 14, 16], end_uv=[2, 2, 14, 14])
cap_top = box((2, 14, 2), (14, 16, 14), '#cap', side_uv=[2, 0, 14, 2], end_uv=[2, 2, 14, 14])
for e in (cap_bottom, cap_top):
    for f in ('north', 'south', 'east', 'west'):
        e['faces'][f]['texture'] = '#frame'
write_model('cap_bottom', [cap_bottom], {'cap': T + 'cap', 'frame': T + 'frame'})
write_model('cap_top', [cap_top], {'cap': T + 'cap', 'frame': T + 'frame'})

item_core = box((5, 0, 5), (11, 16, 11), '#core', side_uv=[5, 0, 11, 16], end_uv=[5, 5, 11, 11])
item = {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
        'textures': {'frame': T + 'frame', 'band': T + 'band', 'cap': T + 'cap', 'core': T + 'core_2', 'particle': T + 'frame'},
        'elements': [item_core] + posts + bands + [cap_bottom, cap_top]}
(MOD / 'item.json').write_text(json.dumps(item, indent=2) + '\n')
(A / 'models' / 'item' / 'reactor_rod.json').write_text(json.dumps({'parent': 'fissioncore:block/reactor_rod/item'}, indent=2) + '\n')

mp = [{'apply': {'model': 'fissioncore:block/reactor_rod/frame'}}]
for p in range(5):
    mp.append({'when': {'power': str(p)}, 'apply': {'model': 'fissioncore:block/reactor_rod/core_%d' % p}})
mp.append({'when': {'up': 'false'}, 'apply': {'model': 'fissioncore:block/reactor_rod/cap_top'}})
mp.append({'when': {'down': 'false'}, 'apply': {'model': 'fissioncore:block/reactor_rod/cap_bottom'}})
(A / 'blockstates' / 'reactor_rod.json').write_text(json.dumps({'multipart': mp}, indent=2) + '\n')

recipe = {
    'type': 'minecraft:crafting_shaped', 'category': 'misc',
    'pattern': ['SBS', 'GTG', 'SBS'],
    'key': {'S': {'item': 'create:iron_sheet'}, 'B': {'item': 'create:brass_ingot'},
            'G': {'tag': 'c:glass_blocks'}, 'T': {'item': 'create_new_age:thorium'}},
    'result': {'id': 'fissioncore:reactor_rod', 'count': 2},
}
(D / 'fissioncore' / 'recipe' / 'reactor_rod.json').write_text(json.dumps(recipe, indent=2) + '\n')
loot = {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'fissioncore:reactor_rod'}],
        'conditions': [{'condition': 'minecraft:survives_explosion'}]}], 'random_sequence': 'fissioncore:blocks/reactor_rod'}
(D / 'fissioncore' / 'loot_table' / 'blocks' / 'reactor_rod.json').write_text(json.dumps(loot, indent=2) + '\n')
for tag in ('minecraft/tags/block/mineable/pickaxe.json', 'minecraft/tags/block/needs_iron_tool.json'):
    p = D / tag
    j = json.loads(p.read_text())
    if 'fissioncore:reactor_rod' not in j['values']:
        j['values'].append('fissioncore:reactor_rod')
        p.write_text(json.dumps(j, indent=2) + '\n')
print('reactor_rod assets written')
