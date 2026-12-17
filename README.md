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
| > T | T | 32 RPM | 1024 × T/100 SU |
| > T/2 | T/2 | 16 RPM | 512 × T/100 SU |
| otherwise | 0 | 0 | 0 |

- At **T = 100** the engine behaves exactly like vanilla Create: New Age.
- At **T = 3000** the full tier consumes 3000 T/s and provides **30 720 SU** (x30).
- Speed is deliberately kept at 16/32 RPM; only the stress capacity scales, so kinetic networks stay within Create's speed limits.
- The goggle tiers shown by Create: New Age are scaled to T/2 and T, and an extra line shows the configured target heat and multiplier.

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
- Мощность (SU) растёт пропорционально: x1 при 100 T, x30 при 3000 T. Скорость остаётся 16/32 RPM.
- Настройка хранится отдельно для каждого двигателя и отображается в инженерных очках.
