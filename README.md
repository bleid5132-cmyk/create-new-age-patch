# Create: New Age Stirling Patch

A small mixin patch for **Create: New Age** on Minecraft **1.21.1** (NeoForge 21.1.219, Create 6.0.11, Create: New Age 1.2.0).

## What it does

- **Right-click** a Create: New Age **Stirling Engine** (`create_new_age:stirling_engine`) with an **empty main hand** (not sneaking) to open a GUI with a slider.
- The slider sets the engine's **target heat consumption** from **100 T** (vanilla) to **3000 T**, in steps of 50 T. There are `-100` / `+100` buttons and presets `100`, `500`, `1000`, `2000`, `3000`.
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

With target heat **T** (100..3000):

| Stored heat | Consumed per second | Speed | Stress capacity |
|---|---|---|---|
| > T | T | full-tier RPM | 1024 × T/100 SU |
| > T/2 | T/2 | half-tier RPM | 512 × T/100 SU |
| otherwise | 0 | 0 | 0 |

- At **T = 100** the engine behaves exactly like vanilla Create: New Age.
- The goggle tiers shown by Create: New Age are scaled to T/2 and T, and an extra line shows the configured target heat, multiplier, full-tier RPM and SU.

## v1.0.1 — speed and power scale together

- Full-tier speed: `round(32 + (T - 100) × 224 / 2900)` RPM, from **32 RPM** at 100 T to **256 RPM** at 3000 T (Create's maximum speed).
- Half-tier speed: `max(16, fullRpm / 2)` RPM (16..128 RPM).
- Total stress capacity at the full tier: `1024 × T/100` SU. Create computes capacity as base × speed, so the base returned by the engine is `(1024 × T/100) / fullRpm`.
- Changing the slider updates the running engine's speed immediately.

| Target heat | Full-tier speed | Half-tier speed | Full-tier SU | Half-tier SU |
|---|---|---|---|---|
| 100 T | 32 RPM | 16 RPM | 1 024 SU | 512 SU |
| 500 T | 63 RPM | 31 RPM | 5 120 SU | 2 560 SU |
| 1000 T | 102 RPM | 51 RPM | 10 240 SU | 5 120 SU |
| 1500 T | 140 RPM | 70 RPM | 15 360 SU | 7 680 SU |
| 2000 T | 179 RPM | 89 RPM | 20 480 SU | 10 240 SU |
| 2500 T | 217 RPM | 108 RPM | 25 600 SU | 12 800 SU |
| 3000 T | 256 RPM | 128 RPM | 30 720 SU | 15 360 SU |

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
- Ползунком задаётся потребляемое тепло от **100 T** до **3000 T** (шаг 50 T).
- Мощность (SU) растёт пропорционально: 1024 SU при 100 T ... 30 720 SU при 3000 T.
- Скорость вращения тоже растёт вместе с потреблением тепла: от 32 RPM при 100 T до 256 RPM при 3000 T (половинный режим — от 16 до 128 RPM).
- В окне ползунка и в инженерных очках показываются и RPM, и SU.
- Настройка хранится отдельно для каждого двигателя и отображается в инженерных очках.
