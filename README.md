# Create: New Age Stirling Patch

A small patch for **Create: New Age** on Minecraft **1.21.1** (NeoForge 21.1.219, Create 6.0.11, Create: New Age 1.2.0).

## v1.2.21 — All of Create Main Menu: pixel-art buttons and lowered logo

- Standard text buttons on the main menu (Singleplayer, Multiplayer, Mods, Realms / Rent a Server, Options, Quit Game and other text buttons) get a custom pixel-art look matching the Timber Aqueduct background: dark night timber/iron body, riveted aged-brass frame, warm golden frame with glowing rivets and golden text on hover, muted slate for disabled buttons. Drawn as a crisp 9-slice, so full-width (200x20) and half-width (98x20) buttons keep sharp corners.
- Button positions, sizes and click behaviour are unchanged. Small icon buttons (language, accessibility, Create, Deep Create Config, 30 px wide or less) keep their original look.
- The ALL OF CREATE / CUSTOM EDITION logo is moved 12 GUI pixels lower (y = 26) into the night sky above the bridge, and is always kept above the Singleplayer button.
- New client config options in config/createnewagepatch-client.toml: mainMenuCustomButtonsEnabled (default true), mainMenuLogoOffsetY (-30..60, default 12).
- Everything from v1.2.20 is unchanged.

### По-русски (v1.2.21)

- Текстовые кнопки главного меню (Singleplayer, Multiplayer, Mods, Realms / Rent a Server, Options, Quit Game и другие) получили новый пиксель-арт дизайн в стиле фона «Мост и акведук»: тёмный корпус из ночного дерева и железа, клёпаная рамка из состаренной латуни, при наведении — золотая рамка со светящимися заклёпками и золотой текст, неактивные кнопки — приглушённый тёмный сланец. Кнопки рисуются чётко через 9-slice, поэтому и широкие (200x20), и половинные (98x20) кнопки сохраняют резкие углы.
- Расположение, размеры и нажатие кнопок не изменены. Маленькие кнопки-иконки (язык, доступность, Create, Deep Create Config, шириной до 30 px) остаются как были.
- Логотип ALL OF CREATE / CUSTOM EDITION опущен на 12 GUI-пикселей ниже (y = 26), в ночное небо над мостом, и всегда остаётся выше кнопки Singleplayer.
- Новые настройки в config/createnewagepatch-client.toml: mainMenuCustomButtonsEnabled (по умолчанию true), mainMenuLogoOffsetY (-30..60, по умолчанию 12).
- Всё из v1.2.20 сохранено.

## v1.2.20 — All of Create Main Menu Customization

- Flat custom main menu background replaces the rotating panorama. Variants: 1 Forest Mill, 2 Canopy Workshop, 3 Timber Aqueduct (default). Drawn with an aspect-preserving center crop.
- The mod draws its own golden blocky ALL OF CREATE / CUSTOM EDITION logo at the top center of the main menu, independent of Paxi resource pack logo textures.
- Client config config/createnewagepatch-client.toml: mainMenuCustomBackgroundEnabled (default true), mainMenuBackgroundVariant (1..3, default 3), moveDeepCreateConfigButtonToBottomLeft (default true).
- The Deep Create Config (Create Deep Seas) button is moved to the bottom-left corner of the main menu, next to the Create button if it is there.
- Menu buttons (Singleplayer, Multiplayer, Mods, Realms, Rent a Server, Options, Quit Game) are not moved or restyled.

### По-русски (v1.2.20)

- Вращающаяся панорама главного меню заменена плоским фоном. Варианты: 1 — лесная мельница, 2 — лесная мастерская, 3 — мост и акведук (по умолчанию). Фон обрезается по центру с сохранением пропорций.
- Сверху по центру мод сам рисует золотой блочный логотип ALL OF CREATE с надписью CUSTOM EDITION, независимо от текстур логотипа в ресурспаках Paxi.
- Кнопка Deep Create Config перенесена в левый нижний угол главного меню, рядом с кнопкой Create, если она там есть.
- Кнопки меню (Singleplayer, Multiplayer, Mods, Rent a Server, Options, Quit Game) не тронуты.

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

## v1.2.1 — HV Power Line transfer fix + smooth Stirling ramp-down

- **ЛЭП:** исправлена передача энергии между опорами. Раньше основание только выталкивало FE в соседние не-опорные приёмники удалённых оснований, но не записывало энергию в их буфер — вторая опора оставалась на 0 FE. Теперь энергия реально переходит по цепочке **основание → секции → верхушка → провод → верхушка → секции → основание** (и между соприкасающимися опорами): более заполненные основания выравнивают заряд с менее заполненными (до 50 000 FE/т), вторая опора заряжается, отдаёт энергию соседям и из неё можно забирать FE. Без дублирования и пинг-понга.
- **Stirling Engine:** при нехватке тепла обороты и доступная мощность снижаются плавно и линейно (коэффициент выхода меняется не быстрее 12,5% в секунду, SU = 25 × T × коэффициент) вместо резкого обвала (например, 75000 → ~150 SU), и так же плавно возвращаются. При полном тепле выдача прежняя.

## v1.2.0 — High-Speed Heat Pipes (`createnewagepatch:fast_heat_pipe`)

### Why: how Create: New Age moves heat (from the CNA 1.2.0 bytecode)

- Every heat block implements `org.antarcticgardens.cna.content.heat.HeatBlockEntity` (`getHeat` / `addHeat` / `setHeat`, `canConnect(dir)`, `maxHeat()` = 10 000 by default, 26 000 for reactor rods).
- Heat moves **only by local averaging**: once every **20 ticks** a pipe / vent / Stirling engine calls `HeatBlockEntity.transferAround`, which sets itself and every connected neighbour to their mean. So heat crawls about **one block per second** and the flow through an N-block pipe run drops roughly with N. CNA heat pipes also lose `passivePipeHeatLoss` per second.
- Reactor heat vents pull heat out of the rods behind them (up to 10 000 T in the vent) and then average with non-rod neighbours, also once per second.
- The Stirling engine only accepts heat **from below** (`canConnect` is true only for the pipe/block underneath it) and every second it averages with that block and burns its target heat (T from the slider) if it holds more than T.
- Result: with a long pipe run from the upper vents, the engine sees only a fraction of the heat the 5–7 rods make, and its output falls from ~100k SU to 10–50k SU.

### What the fast heat pipe does

Contiguous fast heat pipes form a **thermal bus** that runs **every tick**, once per connected run (BFS up to 128 pipes, O(N), never twice per tick):

1. Collects every adjacent CNA heat block using exactly CNA's connection rule (`instanceof HeatBlockEntity && canConnect(direction)`).
2. Exchanges heat with each of them toward the pairwise equilibrium between that block and the whole run (50 % of the gap per tick): pulls from hotter blocks (vents, rods, heaters, CNA pipes), pushes into cooler ones (the Stirling engine, CNA pipes...). Strictly conserved — what one side gains the other loses, nothing goes below 0, and a sink is never pushed above 95 % of its own overheat limit.
3. Sets every pipe of the run to the exact conserved average.

So heat from the top of the reactor reaches the engine in the same tick instead of after many seconds, and the engine stays fed as long as the rods actually produce at least T per second. Fast pipes implement CNA's `HeatBlockEntity`, so ordinary `create_new_age:heat_pipe`, vents, heaters and engines connect to them visually and thermally. No passive heat loss; they melt only above 30 000 T × CNA overheating multiplier. Engineer's Goggles show temperature, network size, attached heat blocks and heat in/out per second. Waterloggable. Place the pipe **directly under** the Stirling engine.

### Recipe (`create:mechanical_crafting`, gives 4)

```
B S D S B      B = create:brass_sheet
H P R P H      S = create_new_age:overcharged_golden_sheet
B S C S B      D = create_new_age:overcharged_diamond
               H = create_new_age:heat_pipe
               P = create:precision_mechanism
               R = minecraft:blaze_rod
               C = minecraft:copper_block
```

Assets are generated by `tools/gen_fast_heat_pipe_assets.py`.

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

## Высокоскоростные тепловые трубы (v1.2.0)

- **Высокоскоростная тепловая труба** (`createnewagepatch:fast_heat_pipe`): тёмная усиленная сталь, латунные фланцы, медно-золотые рёбра и светящиеся оранжевые кольца.
- В Create: New Age тепло идёт только усреднением с соседями раз в секунду (≈1 блок/с), поэтому от верхних стержней до двигателя Стирлинга оно доходит с большой задержкой. Сплошная линия быстрых труб **каждый тик** забирает тепло у более горячих соседей (вентиляция реактора, стержни, нагреватели, обычные трубы), отдаёт более холодным (двигатель Стирлинга и т.д.) и выравнивает температуру по всей линии (до 128 труб). Тепло строго сохраняется — ничего не дублируется.
- Двигатель Стирлинга принимает тепло только **снизу** — ставьте трубу прямо под ним.
- Рецепт на механическом сборщике (4 шт.): `BSDSB / HPRPH / BSCSB` — латунный лист, перезаряженный золотой лист, перезаряженный алмаз, тепловая труба CNA, точный механизм, огненный стержень, медный блок.

## v1.2.3 — Classic Pylon Crossarm Fork, Continuous Dual-Wire Power Flow & Steady Hum

- **Classic pylon_fork crossarm redesign:** the triangular Y-fork model is replaced by a classic real-world transmission-tower crossarm section — a continuous 12×12 steel lattice trunk (identical to pylon_section, so it stacks seamlessly on pylon_base/pylon_section and accepts sections, forks or tops on top), symmetric horizontal lattice crossarms extending left and right, diagonal under-struts (45°), hanging ribbed porcelain insulators with brass caps and copper clamps under both arm tips, and small steel mounting pads on the arms for side tops/sections. Block ID, branching network logic and recipe are unchanged.
- **Two wires per ЛЭП line (forward + return):** every HV connection now renders two parallel sagging wires — top ↔ top via the two insulator clamps, top ↔ HV connector from both insulator clamps to two clamps ±0.09 blocks apart on the connector tip, connector ↔ connector as two parallel wires offset ±0.09 blocks.
- **Continuous electric flow:** while energy flows, each wire shows a continuous delicate pale cyan glowing sheath plus a steady train of bright pulses and tiny spark ripples gliding without interruption — wire 1 flows A → B (forward), wire 2 flows B → A (return). Fully off when no energy flows.
- **Steady hum:** the quiet electrical-panel hum plays continuously at a steady low volume while the line is energized; server-side anti-flicker hysteresis keeps the energized state for ~2 s after the last energy flow, so neither hum nor glow stutters on minor FE jitter, and both switch off cleanly when power stops.

## v1.2.2 — HV Connector, Slim Pylon Sections & Pylon Fork Section

- **High-Voltage Connector** (`createnewagepatch:hv_connector` / «Высоковольтный коннектор ЛЭП»): dedicated Create-style HV connector mountable on any of the 6 faces of a Carbon Energy Storage, pylon base, generator, or FE machine. Connects via `hv_wire` to pylon tops and other HV connectors (up to 35 blocks, up to 8 wires) with full bidirectional FE balancing (`100 000 FE` buffer, `50 000 FE/t`), catenary wire rendering, and goggles telemetry.
  - Mechanical Crafting (4x): ` C  / QBQ / IAI` (copper sheet, white terracotta, brass sheet, iron sheet, andesite alloy).
- **Slimmer Pylon Sections** (`createnewagepatch:pylon_section`): slimmed from `14×14` to `12×12` pixels (`[2..14]`) so stacked sections align flush with the `12×12` upper collar of `pylon_base` and lower collar of `pylon_top`.
- **Pylon Fork Section** (`createnewagepatch:pylon_fork` / «Секция-развилка опоры ЛЭП»): triangular Y-fork truss section (horizontal `FACING`, rotatable with Create wrench) with a `12×12` bottom collar and three `12×12` top mounting pads (left, center, right) so a single tower can branch into 2 or 3 `pylon_top` heads (or extended section arms) sharing one base with zero energy breaks.
  - Mechanical Crafting (2x): `G B G /  IGI  /   G  ` (metal girder, brass sheet, iron sheet).
- **Subtle Electrical Hum & Traveling Wire Sparks:** energized HV lines (only while FE is actively flowing) emit a soft, non-intrusive 50/100/150Hz electrical-panel hum (`createnewagepatch:hv_hum`, smooth fade-in/out) and display delicate pale cyan/blue-white electrical pulses and brief micro-sparks gliding along the sagging wires; completely silent and static when idle.

## v1.2.4 — True Per-Tick Live Glow & Hum, Fork Wire Connections, Single Connector Wire, Seamless Base Flange & Neutral Naming

- **Live per-tick wire glow & continuous hum (no timeouts):** removed the 40-tick hysteresis timeout, 20-tick integer-division accumulator checks, and local-only node checks. Every tick, each power-line endpoint checks whether any FE node in its connected network actually moved FE on that tick and syncs flips immediately. Wire glow and the transformer hum now stay on continuously for the entire duration of power flow and stop immediately when flow ceases (with no fade-out or pause).
- **Pylon Fork Section (`createnewagepatch:pylon_fork`) is now a full wire endpoint:** added `PylonForkBlockEntity`, renderer, and goggle info so you can connect `hv_wire` directly between fork crossarms, pylon tops, and power-line connectors (anchors on the two hanging insulators, Shift+right-click disconnects and refunds wires, breaking drops wires).
- **Single wire for Power Line Connector:** any connection involving a Power Line Connector (`connector <-> connector`, `connector <-> pylon_top`, `connector <-> pylon_fork`) now renders **one** sagging wire instead of two. Dual parallel wires with opposite-direction flow remain on pylon-to-pylon spans (`pylon_top` / `pylon_fork`).
- **Seamless Power Line Connector flange:** redesigned the `hv_connector` 3D model so its mounting skirt, 12×12 steel flange, corner gussets, brass terminal lugs, and copper busbar collar match `pylon_base` in proportions and textures, reading as one continuous structure when mounted against a pylon base (and clean in all 6 directions on any FE block).
- **Neutral FE-based naming:** removed "High-Voltage" / "HV" / "высоковольтный" from all user-facing display names, tooltips, and goggles text ("Power Line Connector" / «Коннектор ЛЭП», "Power Line Wire" / «Провод ЛЭП») while keeping internal registry IDs unchanged so existing worlds stay compatible.

### По-русски (v1.2.4)

- **Непрерывное свечение проводов и постоянный гул без таймаутов:** убраны 40-тиковый гистерезис, сброс флага по 20-тиковому счётчику и проверка только локального узла. Теперь каждая точка ЛЭП каждый тик проверяет живой поток FE по всей подключённой сети и сразу синхронизирует изменения: свечение и гул работают постоянно, пока течёт энергия, и мгновенно отключаются при остановке потока.
- **Секция-развилка (`pylon_fork`) принимает провод ЛЭП:** добавлены `PylonForkBlockEntity`, рендер проводов от подвесных изоляторов траверсы и вывод в очках инженера — можно соединять развилки с верхушками, коннекторами и другими развилками (Shift+ПКМ снимает провода с возвратом).
- **Один провод на коннекторе ЛЭП:** любое соединение с участием `hv_connector` теперь рисует ровно один провод; два встречных провода остались только между опорами (верхушки и развилки).
- **Плавный стык коннектора с основанием опоры:** переработана 3D-модель `hv_connector` — его фланец, пропорции, стальные рёбра, латунные клеммы и медное кольцо подогнаны под `pylon_base`, чтобы при установке вплотную они читались как единая конструкция.
- **Нейтральные названия без «высоковольтный»:** во всех отображаемых названиях, подсказках и очках инженера используется нейтральная терминология ЛЭП («Коннектор ЛЭП», «Провод ЛЭП») без смены внутренних ID блоков.

## v1.2.5 — Power Line Transformer (`createnewagepatch:pylon_transformer`)

- Added **Power Line Transformer** (RU: **Трансформатор ЛЭП**, `createnewagepatch:pylon_transformer`): a compact Create-style block that extracts FE from the power-line network out into standard Create: New Age networks (connectors, accumulators, cables, machines).
- Clean power-line flow separation:
  - **Power Line Connector** (`hv_connector`) is the power-line **input** and wire-link node (accepts external FE and balances it into the power-line grid).
  - **Power Pylon Base** (`pylon_base`) relays and balances FE strictly within the power-line grid.
  - **Power Line Transformer** (`pylon_transformer`) receives FE from a connected **Power Line Wire** (top insulator bushing, single sagging wire with continuous per-tick glow and hum) or from an adjacent Connector / Pylon Base, and outputs standard FE on its horizontal and bottom faces.
- Crafted in the Create **Mechanical Crafter** (` H / BWB / ICI ` — Power Line Connector, Brass Sheets, Copper Wire, Iron Sheets, Block of Copper).

## v1.2.8 — Reinforced Energiser 8x Throughput
- Create: New Age **Reinforced Energiser** (RU: «Укреплённый электризатор», tier 3) now processes energy **8x faster**. Vanilla formula (from the CNA 1.2.0 bytecode): getStrength(tier) = 4^tier, so 64 for tier 3, and per-tick rate eSpeed = getStrength(tier) × floor(|RPM| / 10) → 64 × 25 = **1600 FE/t** at 256 RPM (32000 FE/s).
- Mixin EnergiserBlockMixin multiplies EnergiserBlock.getStrength(int) by 8 for tier 3 only (64 → **512**). Because both recipe charging (tick()) and item charging (itemHeld(), capacitor mode) use EnergiserBehaviour.eSpeed(), consumption and charging progress scale together: at 256 RPM **12800 FE/t** (256000 FE/s).
- Engineer's Goggles show lastCharged, the FE actually moved that tick, so they display the boosted value automatically. The Reinforced Energiser item tooltip now shows 512 per 10 RPM.
- Basic and Advanced Energisers are unchanged. The energiser buffer (SimpleEnergyStorage) has maxInsert = Long.MAX_VALUE, so input is not capped below the boosted rate.

### По-русски (v1.2.8)
- **Укреплённый электризатор** из Create: New Age теперь работает в **8 раз** быстрее: его сила повышена с 64 до 512 FE/т на каждые 10 об/мин, поэтому при 256 об/мин он потребляет и заряжает **12800 FE/т** (256000 FE/с) вместо 1600 FE/т (32000 FE/с). Прогресс рецепта и зарядка предметов ускоряются одинаково.
- Очки инженера показывают реально переданную за тик энергию, поэтому отображают новое значение. В подсказке предмета теперь «512 ⚡/с в 10 ВВМ» (это значение за тик).
- Обыкновенный и продвинутый электризаторы не изменены. Ограничения на вход энергии у буфера электризатора нет.

## v1.2.7 — Seamless Dynamic Junction: Power Pylon Base + Power Line Connector
- **Power Pylon Base** (`createnewagepatch:pylon_base`) now has six hidden connection flags (`conn_north/south/east/west/up/down`, default `false`). When a **Power Line Connector** is mounted on a face, the base adds connecting geometry on that face: on the sides a stepped steel shroud with corner gussets and brass bolted lugs grows out of the base body to the block boundary; on top, brass corner brackets and a copper band clamp the top collar. With no connector attached the base looks exactly as before.
- **Power Line Connector** (`createnewagepatch:hv_connector`) gets an `attached_to_base` flag. When mounted on a pylon base it uses a seamless variant whose 12×12 `[2..14]×[2..14]` steel collar starts exactly at the block boundary with the same cross-section, materials and textures as the base-side shroud, so both blocks read as one continuous structure with no gap or step. Mounted on accumulators, machines, transformers or walls it keeps its previous model.
- Bases and connectors built in older versions are upgraded automatically.

### По-русски (v1.2.7)
- **Основание опоры ЛЭП** теперь определяет, установлен ли на его грани **Коннектор ЛЭП**. При подключении на этой грани появляются соединительные грани: сбоку ступенчатый стальной кожух с угловыми косынками и латунными накладками вырастает из корпуса основания до границы блока, сверху — латунные угловые скобы и медный поясок. Без коннектора основание выглядит точно как раньше.
- **Коннектор ЛЭП**, установленный на основание опоры, использует бесшовную модель: его стальной воротник 12×12 `[2..14]×[2..14]` начинается ровно на границе блока с тем же сечением и текстурами, что и кожух основания, поэтому оба блока читаются как единая конструкция без зазора и ступеньки. На аккумуляторах, машинах, трансформаторах и стенах коннектор сохраняет прежнюю модель.
- Уже построенные основания и коннекторы обновляются автоматически.

## v1.2.6 — Consumer-Directed Wire Flow Animation

- Wire electricity flow animation now moves strictly **toward the energy consumer** on **both** parallel wires of pylon-to-pylon spans as well as single wires on Power Line Connectors and Power Line Transformers.
- When multiple consumers are active on different branches, the animation automatically **branches/splits** along each wire toward every consumer (computed live on the server via 0-1 multi-source BFS from active sources/consumers).
- Continuous per-tick live glow and hum remain completely unchanged.

## v1.2.9 — Underground Power Line Cable, Direct Create: New Age Wires on Transformer & Persistent Chunk Force-Loading

- **Underground Power Line Cable (`createnewagepatch:underground_cable`):** placed block-by-block in the ground with 6-way auto-connection and no air gaps; crafted via Create Mechanical Crafting (5×3 → 8 cables).
- **Warm Emissive Pulsation:** emits warm light and a traveling golden-amber / copper-orange emissive pulsation wave along connected sleeves strictly while FE is flowing (zero timeouts; completely off when idle).
- **Direct Power Line Junctions:** connects directly to `pylon_base`, `hv_connector`, `pylon_transformer`, and adjacent `underground_cable` blocks without transition blocks, and NEVER connects directly to dynamos or standard FE blocks (exposes no external FE capability).
- **Direct Create: New Age Wire Support on Power Line Transformer:** `PylonTransformerBlockEntity` now extends Create: New Age's `AbstractElectricalConnector`, allowing copper and overcharged iron/gold/diamond wires from Create: New Age to connect directly to the Transformer without a separate CNA connector, rendering natively and transferring FE at full wire conductivity.
- **Persistent Chunk Force-Loading:** `PowerLineChunkLoader` (`SavedData` NBT + NeoForge `TicketController`) force-loads ticking chunks along all underground cable runs and overhead wire spans (2D supercover traversal), cleanly releases chunks on removal, and restores all tickets automatically on server restart.

## v1.2.10 — Create-Style Encasing & Hiding for Underground Cable & Power Line Wires

- **Create-Style Encasing (`CableCasing`):** right-click an **Underground Power Line Cable** (`createnewagepatch:underground_cable`) or **Power Line Connector** (`createnewagepatch:hv_connector`) with a Create **Andesite Casing**, **Brass Casing**, or **Copper Casing** to wrap it into a solid 1×1×1 wall block while keeping FE transfer and chunk loading 100% active.
- **Hidden Wires, Glow & Hum:** encasing an `underground_cable` hides its core/arms, disables its light emission (`lightLevel=0`), and skips its emissive pulse renderer; encasing an `hv_connector` hides the connector, suppresses its hum, and hides all connected `hv_wire` spans (including glow/pulses) on both sides while power continues flowing seamlessly.
- **Removable & Survival-Friendly:** right-click with an empty hand or a Create Wrench to strip the casing and get the casing item back (breaking an encased block in survival also drops the casing item cleanly without duplication). Engineer's Goggles show the installed casing and removal hint.
