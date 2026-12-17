# Create: New Age Stirling Patch

A small patch for **Create: New Age** on Minecraft **1.21.1** (NeoForge 21.1.219, Create 6.0.11, Create: New Age 1.2.0).

## What it does

- **Right-click** a Create: New Age **Stirling Engine** (`create_new_age:stirling_engine`) with an **empty main hand** (not sneaking) to open a GUI with a slider.
- The slider sets the engine's **target heat consumption** from **100 T** (vanilla) to **6000 T**, in steps of 50 T. There are `-100` / `+100` buttons and presets `100`, `1000`, `2000`, `3000`, `6000`.
- The setting is stored **per engine** in its block entity NBT (`CnaPatchTargetHeat`) and synced to clients.

## How the Stirling Engine works in Create: New Age 1.2.0

Once per second (every 20 ticks) the engine averages its heat with neighbouring heat blocks, then:

| Stored heat | Consumed per second | Generated speed |
|---|---|---|
| > 100 T | 100 T | 32 RPM |
| > 50 T | 50 T | 16 RPM |
| otherwise | 0 | 0 RPM |

The stress capacity is a constant **32 SU per RPM** (1024 SU at 32 RPM, 512 SU at 16 RPM).

## What the patch changes

With target heat **T** (100..6000):

| Stored heat | Consumed per second | Speed | Stress capacity |
|---|---|---|---|
| > T | T | full-tier RPM | 25 × T SU |
| > T/2 | T/2 | half-tier RPM | about half of the full-tier SU |
| otherwise | 0 | 0 | 0 |

- At **T = 100** the engine behaves exactly like vanilla Create: New Age.
- The goggle tiers shown by Create: New Age are scaled to T/2 and T, and an extra line shows the configured target heat, multiplier, full-tier RPM and SU.

## v1.0.1 — speed and power scale together

- Full-tier speed: `round(32 + (T - 100) × 224 / 2900)` RPM, from **32 RPM** at 100 T to **256 RPM** at 3000 T (Create's maximum speed).
- Half-tier speed: `max(16, fullRpm / 2)` RPM (16..128 RPM).
- Total stress capacity at the full tier: `1024 × T/100` SU. Create computes capacity as base × speed, so the base returned by the engine is `(1024 × T/100) / fullRpm`.
- Changing the slider updates the running engine's speed immediately.

| Target heat | Full-tier speed | Half-tier speed | Full-tier SU (25 × T) | Half-tier SU |
|---|---|---|---|---|
| 100 T | 32 RPM | 16 RPM | 2 500 SU | 1 250 SU |
| 600 T | 51 RPM | 25 RPM | 15 000 SU | 7 352.9 SU |
| 1000 T | 66 RPM | 33 RPM | 25 000 SU | 12 500 SU |
| 2000 T | 104 RPM | 52 RPM | 50 000 SU | 25 000 SU |
| 3000 T | 142 RPM | 71 RPM | 75 000 SU | 37 500 SU |
| 4000 T | 180 RPM | 90 RPM | 100 000 SU | 50 000 SU |
| 5000 T | 218 RPM | 109 RPM | 125 000 SU | 62 500 SU |
| 6000 T | 256 RPM | 128 RPM | 150 000 SU | 75 000 SU |

## v1.0.2 — slider up to 6000 T, 150 000 SU at 6000 T

- The slider maximum is raised from 3000 T to **6000 T** (about 10 reactor rods at 600 ˚T/s each).
- Full-tier speed: `round(32 + (T - 100) × 224 / 5900)` RPM, from **32 RPM** at 100 T to **256 RPM** at 6000 T.
- Half-tier speed: `max(16, fullRpm / 2)` RPM (16..128 RPM).
- Full-tier total SU: `1024` at 100 T, `round(1024 + (T - 100) / 5900 × (150000 - 1024))` in between, and exactly **150 000 SU** at 6000 T.
- The base capacity is `fullTierSU / fullRpm` (at 6000 T: `150000 / 256 = 585.9375`, and `585.9375 × 256 = 150000` exactly).
- The half-tier SU is the base capacity × half-tier RPM; when the full-tier RPM is odd it is slightly below half.

## v1.0.3 — strictly proportional SU = 25 × T

- Full-tier total SU = `25 × T`: 2 500 SU at 100 T, 15 000 SU at 600 T (1 rod), 25 000 SU at 1000 T, 50 000 SU at 2000 T, 75 000 SU at 3000 T (5 rods), **150 000 SU** at 6000 T (10 rods).
- The base capacity is `25 × T / fullRpm` (at 6000 T: `150000 / 256 = 585.9375`, and `585.9375 × 256 = 150000` exactly).
- The slider range (100..6000 T) and the RPM scaling (32..256 RPM full tier, 16..128 RPM half tier) are unchanged from v1.0.2.
- Note: at 100 T the engine now provides 2 500 SU instead of the vanilla 1 024 SU.

## v1.1.0 — High-Voltage Power Lines (ЛЭП)

A modular power line system for moving FE (Create: New Age electricity) over long distances. All parts are in the **Create: New Age Patch** creative tab.

### Building a pylon

```
   [ Power Pylon Top ]      <- crossarms + 2 porcelain insulators, faces the way you look when placing
   [ Power Pylon Section ]  <- stack as many as you like (tower height up to 256 blocks)
   [ Power Pylon Section ]
   [ Power Pylon Base ]     <- energy input/output (FE on all 6 sides)
```

- **Power Pylon Base** (`createnewagepatch:pylon_base`): exposes NeoForge `Capabilities.EnergyStorage.BLOCK` on every side. Create: New Age connectors (they find neighbours through ESL → NeoForge FE capability), generator coils, FE cables and machines plug straight in. Buffer **100 000 FE**, up to **50 000 FE/t** in and out.
- **Power Pylon Section** (`createnewagepatch:pylon_section`): steel lattice truss; a continuous stack links the base to the top.
- **Power Pylon Top** (`createnewagepatch:pylon_top`): stores its HV lines (max 8 per top), also accepts FE directly and forwards it to its base.

### Stringing wires

- Take **High-Voltage Power Wire** (`createnewagepatch:hv_wire`), right-click the first pylon top, then the second one (same dimension, **max 35 blocks**, straight 3D distance). One wire is used per line.
- **Shift + right-click** a pylon top with an empty hand, a Create Wrench or the wire: removes all its lines and refunds the wires. Shift + right-click in the air with the wire clears the selected first pylon.
- Breaking a top removes its lines on both ends and drops the wires.
- Two parallel sagging wires are rendered between matching insulators.

### Energy flow

Energy entering any base (or top) is spread over the whole connected network (up to 64 hops) and pushed into FE receivers next to **every** base of the network (round-robin, up to 50 000 FE/t per tick per source base). A side that has delivered energy within the last second is never pushed back into, so generators/connectors do not ping-pong. Engineer's Goggles show tower height, linked top/base, lines and distances, buffer, input/output and network throughput.

### Mechanical Crafter recipes (`create:mechanical_crafting`)

| Result | Pattern | Key |
|---|---|---|
| 1 × Pylon Base | `IGI / BCB / AAA` | I iron sheet, G metal girder, B brass ingot, C copper block, A andesite alloy |
| 4 × Pylon Section | `G G / IAI / G G` | G metal girder, I iron sheet, A andesite alloy |
| 1 × Pylon Top | `QIGIQ / C B C / __G__` | Q white terracotta (insulator), I iron sheet, G metal girder, C copper sheet, B brass sheet |
| 4 × HV Wire | `WSW / WAW / WSW` | W Create: New Age copper wire, S iron sheet, A andesite alloy |

Assets are generated by `tools/gen_pylon_assets.py`.

## Requirements

- Minecraft 1.21.1, NeoForge 21.1.219+
- Create 6.0.x
- Create: New Age 1.2.0+

Put `createnewagepatch-<version>.jar` into the `mods` folder together with Create and Create: New Age.

## Build

```
./gradlew build
```

The jar is written to `build/libs/`. Pushing to `main` builds the mod in GitHub Actions and publishes a GitHub Release `v<mod_version>`.

---

# Патч для Create: New Age — двигатель Стирлинга

- **ПКМ пустой рукой** по двигателю Стирлинга Create: New Age открывает интерфейс с ползунком.
- Ползунком задаётся потребляемое тепло от **100 T** до **6000 T** (шаг 50 T).
- Мощность (SU) растёт пропорционально: строго линейно: SU = 25 × T (2 500 SU при 100 T, 75 000 SU при 3000 T, ровно 150 000 SU при 6000 T).
- Скорость вращения тоже растёт вместе с потреблением тепла: от 32 RPM при 100 T до 256 RPM при 6000 T (половинный режим — от 16 до 128 RPM).
- В окне ползунка и в инженерных очках показываются и RPM, и SU.
- Настройка хранится отдельно для каждого двигателя и отображается в инженерных очках.

## ЛЭП (v1.1.0)

- **Опора** собирается снизу вверх: **основание опоры ЛЭП** → любое количество **секций** (чем больше секций, тем выше опора) → **верхушка** с траверсами и изоляторами.
- **Основание** принимает и отдаёт энергию (FE) со всех сторон: к нему напрямую подключаются коннекторы Create: New Age, генераторы, кабели и машины. Буфер 100 000 FE, до 50 000 FE/t.
- **Провод ЛЭП**: ПКМ по первой верхушке, затем по второй (не дальше **35 блоков**). Между изоляторами натягиваются два провисающих провода, энергия передаётся по всей сети и выходит из всех оснований.
- **Shift + ПКМ** по верхушке пустой рукой, ключом Create или проводом — отключить линии (провода возвращаются). При разрушении верхушки провода выпадают.
- Все детали крафтятся на **механическом сборщике** (см. таблицу выше). Инженерные очки показывают высоту опоры, линии, расстояния и поток энергии.
