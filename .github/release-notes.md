**v1.2.21 — All of Create main menu: pixel-art buttons and lowered logo:**
- **Custom pixel-art main menu buttons** in the style of the Timber Aqueduct (bridge and aqueduct) background: dark night timber/iron body, riveted aged-brass frame with a crisp pixel bevel. On hover the frame turns bright gold with glowing corner rivets and the text turns golden; disabled buttons are muted dark slate. Applies to Singleplayer, Multiplayer, Mods, Realms / Rent a Server, Options, Quit Game and other text buttons on the main menu.
- Buttons are drawn as a nearest-neighbour **9-slice**, so both full-width (200x20) and half-width (98x20) buttons keep sharp, unstretched corner rivets. Text: warm parchment normally, bright gold on hover/focus, muted grey when disabled.
- **Positions, sizes and click behaviour of all buttons are unchanged.** Small icon buttons (language, accessibility, Create, Deep Create Config; 30 px wide or less) keep their original icons.
- **Logo lowered:** ALL OF CREATE / CUSTOM EDITION now sits 12 GUI pixels lower (y = 26), in the night sky above the bridge, and is always kept above the Singleplayer button.
- **Client config** (config/createnewagepatch-client.toml): new mainMenuCustomButtonsEnabled (default true) and mainMenuLogoOffsetY (-30..60, default 12).
- Everything from v1.2.20 is unchanged: the three custom backgrounds (default 3, Timber Aqueduct), the Deep Create Config button in the bottom-left corner, and all earlier features.

**v1.2.21:** кнопки главного меню All of Create получили пиксель-арт дизайн в стиле фона «Мост и акведук» (тёмное дерево и железо, клёпаная латунная рамка, золотая подсветка при наведении), их расположение и размеры не изменены, маленькие кнопки-иконки не тронуты. Логотип ALL OF CREATE / CUSTOM EDITION опущен чуть ниже, в ночное небо над мостом.

**v1.2.20 — All of Create main menu: custom background, ALL OF CREATE logo, Deep Create Config button moved:**
- **Custom flat main menu background** instead of the rotating panorama. Three backgrounds from the first preview batch are included:
  1. **Forest Mill** — night water mill by the river.
  2. **Canopy Workshop** — jungle workshop with gears.
  3. **Timber Aqueduct** — bridge and wooden aqueduct **(default)**.
  The image is drawn full-screen with an aspect-preserving center crop, so it never stretches on ultrawide or 4:3 screens.
- **Golden blocky ALL OF CREATE + CUSTOM EDITION logo** is drawn by the mod itself at the top center of the main menu, above the buttons. It does not depend on resource pack (Paxi) logo textures.
- **Client config** (config/createnewagepatch-client.toml):
  - mainMenuCustomBackgroundEnabled (default true) — set to false to restore the vanilla panorama and logo.
  - mainMenuBackgroundVariant (1..3, default 3).
  - moveDeepCreateConfigButtonToBottomLeft (default true).
- **Deep Create Config button** (Create Deep Seas goggles icon) on the main menu is moved to the **bottom-left corner**, right next to the Create button if that one sits in the bottom-left, without overlapping other widgets.
- **Menu buttons are untouched:** Singleplayer, Multiplayer, Mods, Realms, Rent a Server, Options and Quit Game keep their positions, sizes and rendering.
- Everything from v1.2.19 is unchanged.

**v1.2.19 — Neodymium Magnet: 3-stage craft, seamless monolith textures, magnetic field effects:**
- **Simplified 3-stage Mechanical Crafter chain** (no Ancient Debris, no Nether Star), using the **Neodymium Ingot** and **Boron Dust**:
  1. **Netherite Magnetic Core** (3x3): 1 Charged Netherite Ingot (centre) + 4 Neodymium Ingots (`#c:ingots/neodymium`, edges) + 4 Redstone (corners).
  2. **Obsidian Flux Frame** (3x3): 4 Obsidian (corners) + 4 Nether Quartz (edges) + 1 Boron Dust (`#c:dusts/boron`, centre).
  3. **Neodymium Magnet** (3x3): 1 Netherite Magnetic Core (centre) + 2 Obsidian Flux Frames + 2 Neodymium Ingots + 2 Fluxuated Magnetite + 2 Boron Dust, output **2 Neodymium Magnets**. The final assembly still takes 60 seconds.
  - The obsolete Neodymium Magnet Blank and Stabilized Neodymium Assembly recipes are removed; both items stay registered so existing worlds keep them.
- **Neodymium Magnet strength stays 72** per block; coils count every magnet in the structure.
- **Seamless connected textures:** adjacent Neodymium Magnets now form one continuous dark brushed-metal monolith. Inner seams, vertical divider columns and repeating polarity bands are gone; the riveted steel frame with subtle magenta (top) and cyan (bottom) polarity trim stays only on the outer perimeter, and small corner rivets mark missing diagonal neighbours. Visual only.
- **Magnetic field effects:** survival/adventure players within 4 blocks of a Neodymium Magnet get **Slowness II** and **Nausea**. After 4 seconds (80 ticks) of continuous exposure, a **ringing in the ears** sound fades in and an electromagnetic **static / ripple** overlay appears on the screen. Both fade away shortly after leaving the field. Creative and spectator players are not affected.
- Everything else is unchanged: Charged Netherite Ingot (Energiser), detailed Create-style wall cable textures, the original power line wire texture and model, consumer-directed wire animation, the 4-second Engineering Goggles highlight of hidden cables, Shift+RMB hiding of Create: New Age wires, and the universal block-mask camouflage on wall cables.

**v1.2.19:** крафт **Неодимового магнита** (сила **72**) упрощён до 3 этапов на механическом сборщике: незеритовое магнитное ядро (заряженный незеритовый слиток + неодимовые слитки + редстоун) → обсидиановый каркас потока (обсидиан + кварц Нижнего мира + порошок бора) → 2 неодимовых магнита. Древние обломки убраны. Стоящие рядом магниты теперь выглядят как единый бесшовный монолит с окантовкой только по внешнему краю. В радиусе 4 блоков от магнита игрок получает медлительность II и тошноту, а после 4 секунд — шум в ушах и рябь на экране. Все прежние функции и исправления сохранены.

**v1.2.18 — Neodymium Magnet connected textures (visual only):**
- **Connected textures for the Neodymium Magnet** (`createnewagepatch:neodymium_magnet`): when several Neodymium Magnets are placed next to each other, they visually merge into one monolith, like vanilla glass or fences. Each block checks its neighbours on every face and picks the matching tile from a new 128x128 connected-texture sheet (`neodymium_magnet_connected.png`, Create's omnidirectional connected-texture layout), using Create's native connected-texture model.
- The riveted dark steel frame stays only on the outer perimeter of the group; the seams and inner frame lines between adjacent magnets disappear. Rows, columns, 2x2 and 3x3 walls, L-shapes, T-junctions, crosses, rings with inner corners, and vertical stacks all connect on all 6 faces.
- The item in the inventory and in hand keeps the standalone framed Neodymium Magnet texture.
- **Purely visual:** every Neodymium Magnet stays a separate block with magnetic strength **72**. Nothing is merged, absorbed or stacked, and the 5-stage Mechanical Crafter chain and the 60-second final assembly from v1.2.17 are unchanged.
- Everything else from v1.2.12–v1.2.17 is unchanged: Charged Netherite Ingot, detailed Create-style wall cable textures, the original power line wire texture and model, consumer-directed wire animation, the 4-second Engineering Goggles highlight of hidden cables, Shift+RMB hiding of Create: New Age wires, and the universal block-mask camouflage on wall cables.

**v1.2.18:** у **Неодимового магнита** появились connected textures — чисто визуальный эффект. Стоящие рядом неодимовые магниты визуально сливаются в один монолит, как стекло или заборы: рамка остаётся только по внешнему периметру группы, а стыки между соседними магнитами исчезают. Каждый магнит остаётся отдельным блоком с силой **72**, механика и 5-этапный крафт из v1.2.17 не изменены. Все прежние функции и исправления сохранены.

**v1.2.17 — Neodymium Magnet: 5-stage Mechanical Crafter endgame chain (strength 72):**
- The previous two-stage Mechanical Crafting recipes are replaced by a **5-stage `create:mechanical_crafting` chain**; each stage yields its own intermediate item. No Nether Star is required.
  1. **Netherite Magnetic Core** (`createnewagepatch:netherite_magnetic_core`), 3x3: 1 Charged Netherite Ingot (centre) + 4 Ancient Debris (corners) + 4 Blocks of Redstone (edges).
  2. **Obsidian Flux Frame** (`createnewagepatch:obsidian_flux_frame`), 3x3: 1 Netherite Magnetic Core (centre) + 4 Obsidian (edges) + 4 Crying Obsidian (corners).
  3. **Neodymium Magnet Blank** (`createnewagepatch:neodymium_magnet_blank`), 3x3: 1 Obsidian Flux Frame (centre) + 2 Charged Netherite Ingots (sides) + 2 Netherite Magnets (`create_new_age:netherite_magnet`, top/bottom) + 4 Overcharged Diamonds (`create_new_age:overcharged_diamond`, corners).
  4. **Stabilized Neodymium Assembly** (`createnewagepatch:stabilized_neodymium_assembly`), 3x3: 1 Neodymium Magnet Blank (centre) + 2 Blocks of Netherite (sides) + 2 Blocks of Redstone (top/bottom) + 4 Fluxuated Magnetite (`create_new_age:fluxuated_magnetite`, corners).
  5. **Neodymium Magnet** (`createnewagepatch:neodymium_magnet`), 5x5: 1 Stabilized Neodymium Assembly (centre) + 4 Charged Netherite Ingots + 4 Blocks of Netherite + 8 Ancient Debris + 4 Obsidian (corners) + 4 Blocks of Quartz. The final assembly still takes **60 seconds (1200 ticks)** of running time in the Mechanical Crafter.
- **Neodymium Magnet strength stays 72** (3x Netherite Magnet = 24). Charged Netherite Ingot (Energiser, 80000 FE) is used in stages 1, 3 and 5.
- The 3 new intermediates are registered, shown in the `createnewagepatch` creative tab, and have item models, EN/RU names and new 16x16 Create-style textures.
- Everything else is unchanged: detailed Create-style wall cable textures, the original power line wire texture and model, consumer-directed wire animation, the 4-second Engineering Goggles highlight of hidden cables, Shift+RMB hiding of Create: New Age wires, and the universal block-mask camouflage on wall cables.

**v1.2.17:** крафт **Неодимового магнита** (сила **72**) стал 5-этапной цепочкой на механическом сборщике со своим полуфабрикатом на каждом этапе: незеритовое магнитное ядро → обсидиановый каркас потока → заготовка неодимового магнита → стабилизированный неодимовый узел → неодимовый магнит (5×5, финальная сборка 60 секунд). Используются заряженные незеритовые слитки, древние обломки, незеритовые блоки, обсидиан, плачущий обсидиан, редстоуновые и кварцевые блоки, незеритовые магниты, заряженные алмазы и флюксированный магнетит. Все прежние функции и исправления сохранены.

**v1.2.16 — Charged Netherite Ingot & Neodymium Magnet strength 72 with two-stage craft:**
- **Charged Netherite Ingot (`createnewagepatch:charged_netherite_ingot`):** new material charged in the Create: New Age Energiser (`create_new_age:energising`, 80000 FE) from a Netherite Ingot, with a glowing charged texture and enchantment glint.
- **Neodymium Magnet strength 72:** magnetic force raised from 14 to **72** (3x Netherite Magnet = 24). Native Create: New Age coil integration and magnetic-force tooltip are unchanged.
- **Two-stage Mechanical Crafting:** Stage 1 — Charged Netherite Ingot + 2 Redstone (`RNR`) → 1 Neodymium Magnet Blank (`createnewagepatch:neodymium_magnet_blank`). Stage 2 — Neodymium Magnet Blank + 2 Nether Quartz (`QBQ`) → 1 Neodymium Magnet. The final assembly in the Mechanical Crafter takes **60 seconds (1200 ticks)** of running time; other Mechanical Crafter recipes are unchanged.
- Power line wire texture and model are untouched (original detailed look). The 4 wall cables keep their detailed Create-style textures. All v1.2.12–v1.2.15 features remain: consumer-directed wire animation, 4-second Engineering Goggles highlight of hidden cables, Shift+RMB hiding of Create: New Age wires, and universal block-mask camouflage on wall cables.

**v1.2.16:** добавлен **Заряженный незеритовый слиток** (заряжается в электризаторе Create: New Age); сила **Неодимового магнита** поднята до **72**; крафт магнита стал двухэтапным на механическом сборщике: заряженный незеритовый слиток + 2 редстоуна → заготовка неодимового магнита, затем заготовка + 2 кварца Нижнего мира → неодимовый магнит, финальная сборка длится 60 секунд. Провод ЛЭП не изменён, детализированные текстуры настенных кабелей и все прежние исправления сохранены.

**v1.2.15 — Neodymium Magnet & Create-style cable/wire texture update:**
- **Neodymium Magnet (`createnewagepatch:neodymium_magnet`):** new generator magnet tier with **magnetic force 14** (vs Fluxuated Magnetite = 8, +75% balanced upgrade below Netherite Magnet = 24). Extends Create: New Age's `ImplementedMagnetBlock` and is registered in `create_new_age:magnet` block & item tags so it works natively with Generator Coils, magnet placement helpers, and magnetic force tooltips.
- **Craftable ingredients & Mechanical Crafting recipe:** added **Neodymium Ingot** (`createnewagepatch:neodymium_ingot`, tagged `#c:ingots/neodymium`) and **Boron Dust** (`createnewagepatch:boron_dust`, tagged `#c:dusts/boron`), both craftable via heated Create Mixing, plus a 5×5 **Create Mechanical Crafting** recipe for Neodymium Magnet using Neodymium, Iron, Boron, and Fluxuated Magnetite in the core.
- **Texture updates:** restored the original power line wire textures (`hv_cable` and `hv_wire`) and upgraded all 4 wall cables (`copper_cable`, `iron_cable`, `golden_cable`, `diamond_cable`) to detailed, non-flat Create-style industrial textures with brushed cylindrical shading, beveled collars, and shaded tier-colored metallic accents.
- Preserves all v1.2.13–v1.2.14 fixes (consumer-directed power line wire animation at the Power Line Transformer and 4-second Engineering Goggles X-ray highlight for hidden wall cables).

**v1.2.15:** добавлен **Неодимовый магнит** (магнитная сила **14** против 8 у флюксированного магнетита — ощутимый прирост +75% для динамо-катушек Create: New Age без поломки баланса) с крафтом на механическом сборщике из неодима, железа, бора и флюксированного магнетита, а также крафтящиеся ингредиенты — **Неодимовый слиток** (`#c:ingots/neodymium`) и **Порошок бора** (`#c:dusts/boron`). Восстановлена оригинальная текстура провода ЛЭП, а текстуры всех 4 настенных кабелей (медь, железо, золото, алмаз) обновлены до детализированных объёмных текстур в стиле Create. Все фиксы v1.2.13–v1.2.14 (направление анимации тока к потребителю и подсветка скрытых кабелей в инженерных очках) сохранены.

**v1.2.14 — Hidden cable goggles highlight fix & clean minimalist cable textures:**
- Fixed: hidden (encased) wall cables were not highlighted at all when right-clicked while wearing Create's Engineering Goggles. Root cause: the highlight renderer ran in `RenderLevelStageEvent.Stage.AFTER_LEVEL`, which NeoForge 1.21.1 fires with a null PoseStack, so it failed every frame before drawing anything. It now renders in `AFTER_PARTICLES` (valid PoseStack, camera transform still applied) onto the main framebuffer, with depth test disabled so the X-ray outline/glow shows through the wall for 4 seconds (80 ticks) and fades out. The cable interaction hooks also trigger the highlight on the client as a backup.
- Clean, minimalist textures: the 4 wall cables (`copper_cable`, `iron_cable`, `golden_cable`, `diamond_cable`) now have a flat matte black body with one clean flat tier-colored stripe/core; the power line wire, its item icon and the Underground Power Line Cable now use smooth flat single-tone surfaces without rivets, bevels, noise or specular highlights. Pylon textures are unchanged (the underground cable now uses its own dedicated flat textures).
- Includes the v1.2.13 fix for the power line wire electricity animation direction at the Power Line Transformer.

**v1.2.14:** исправлена подсветка скрытых настенных кабелей по ПКМ в инженерных очках (раньше блоки не подсвечивались вообще) — теперь скрытый кабель в стене подсвечивается на 4 секунды; текстуры настенных кабелей (медь, железо, золото, алмаз), провода ЛЭП и подземного кабеля ЛЭП упрощены до ровной матовой однотонной поверхности без заклёпок, граней и бликов, тиры различаются чистой цветной полосой.

**v1.2.13 — Fix: power line wire electricity animation direction at the Power Line Transformer:**
- Fixed: the electricity glow on power line wires could run outward from the Power Line Transformer (away from the consumer) instead of toward it. Cause: the transformer block entity extends Create: New Age's SmartBlockEntity-based connector, whose update tag is serialized with `clientPacket=false`, so the computed `FlowDirs` (written only for client packets) never reached the client. Whenever the transformer itself drew a wire (its packed position smaller than the other endpoint's), the client fell back to direction +1, i.e. from the transformer outward. `FlowDirs` is now synced on every update path, so the pulse travels from the source toward the consumer on both parallel pylon wires and single connector/transformer wires.
- All other behaviour unchanged: live per-tick FE glow & hum, dual parallel pylon-to-pylon wires, single wires on connectors/transformers, multi-consumer branching, and all v1.2.12 wall cable / camouflage / goggles highlight / wire hiding features.

**v1.2.13:** исправлено направление анимации электричества на проводах ЛЭП у Трансформатора ЛЭП — свечение могло бежать от трансформатора наружу, потому что рассчитанные направления потока не синхронизировались на клиент. Теперь импульс всегда идёт от источника к потребителю на обоих параллельных проводах между опорами и на одиночных проводах коннекторов/трансформаторов. Остальное поведение не изменено.

**v1.2.12 — Create: New Age Wall Cables, Universal Block Mask, Goggles Highlight & Wire Hiding:**
- Added 4 wall-routable Create: New Age cable blocks (`copper_cable` 1024 FE/t, `iron_cable` 2048 FE/t, `golden_cable` 4096 FE/t, `diamond_cable` 8192 FE/t) in Create's black industrial shaft style with tier color accents and `create:mechanical_crafting` recipes.
- Cables route through solid walls as full blocks and connect directly on all 6 sides to Create: New Age electrical connectors, Pylon Base, and Pylon Transformer.
- Universal decorative camouflage: right-click an uncased cable with any solid non-container block to copy its model & textures (`encased=true/false`, invariant full-block hitbox, continuous FE flow). Breaking an encased cable drops the mask block and reveals the cable; breaking the uncased cable drops the cable.
- Temporary Goggles highlight: wearing Create's Engineering Goggles and right-clicking a hidden cable highlights the connected hidden cable path through walls for 4 seconds (80 ticks), then fades out.
- Shift+RMB on standard Create: New Age electrical connectors hides/shows connected standard New Age wires without affecting power-line wires or energy transfer.

**Create: New Age Stirling Patch v1.2.14** for Minecraft 1.21.1 (NeoForge 21.1.219), Create 6.0.x, Create: New Age 1.2.0+.

- Right-click a Create: New Age **Stirling Engine** with an **empty hand** to open a slider GUI.
- The slider sets the engine's heat consumption from **100 T** (vanilla) up to **6000 T** (step 50 T, -100/+100 buttons, presets).
- Stress capacity is strictly proportional: **SU = 25 × T** (2500 SU at 100 T, 75000 SU at 3000 T, exactly **150000 SU** at 6000 T).
- Rotation speed scales too: 32 RPM at 100 T up to 256 RPM at 6000 T (full tier), 16 ... 128 RPM (low tier). The engine changes speed immediately when the slider is applied.
- The setting is saved per engine in NBT and shown in Engineer's Goggles.

**Power Lines (v1.1.0+):**
- Modular pylons: **Power Pylon Base** (FE in/out on all sides, 100 000 FE buffer, 50 000 FE/t) + stackable **Power Pylon Sections** (taller tower) + **Power Pylon Top** with steel crossarms and porcelain insulators.
- Dedicated **Power Line Wire**: right-click two pylon tops up to **35 blocks** apart; two sagging wires are rendered between the insulators. Shift+right-click a top (empty hand / Create Wrench / wire) to disconnect and refund.
- Energy entering any base flows across the whole network (up to 64 hops) and out of every base into adjacent FE receivers (Create: New Age connectors, FE cables, machines). Goggles show height, lines, buffer and throughput.
- All parts are crafted in the Create **Mechanical Crafter**.

**v1.2.1 - Power Line transfer fix + smooth Stirling ramp-down:**
- Fixed: energy did not reach the next pylon. Previously a base only pushed FE into non-pylon receivers next to remote bases, never into their buffers, so Tower 2 stayed at 0 FE and anything pulling from it got nothing. Now FE really moves along base -> sections -> top -> power line wire -> next top -> sections -> next base (and between pylons touching each other): fuller bases equalize into emptier connected bases (up to 50 000 FE/t), so Tower 2 fills up, pushes into its neighbours and can be extracted from. No duplication, no ping-pong.
- Stirling Engine: on heat deficit, RPM and available SU now ramp down smoothly and linearly (output factor moves at most 12.5% per second, SU = 25 x T x factor) instead of dropping abruptly (e.g. 75000 SU -> ~150 SU), and ramp back up smoothly when heat returns. At full heat the output is unchanged (SU = 25 x T, full RPM).

**High-Speed Heat Pipes (v1.2.0+):**
- New **High-Speed Heat Pipe** (`createnewagepatch:fast_heat_pipe`): a connected run equalizes heat across up to 128 pipes **every tick**, pulling from hotter CNA heat blocks (reactor vents, rods, heaters, CNA pipes) and pushing into cooler ones (Stirling engine), strictly heat-conserving. Fixes the slow 1-block-per-second CNA heat diffusion that starved high-T Stirling engines.
- Mechanical Crafter recipe (x4): `BSDSB / HPRPH / BSCSB` - brass sheet, overcharged golden sheet, overcharged diamond, CNA heat pipe, precision mechanism, blaze rod, copper block. Place the pipe directly under the Stirling engine.

---

- ПКМ **пустой рукой** по **двигателю Стирлинга** Create: New Age открывает интерфейс с ползунком.
- Ползунок задаёт потребление тепла двигателем от **100 T** (ванильное) до **6000 T**.
- Вырабатываемая мощность (SU) растёт строго линейно: SU = 25 × T (2500 SU при 100 T, 75000 SU при 3000 T, ровно 150000 SU при 6000 T).
- Скорость вращения тоже растёт: от 32 RPM при 100 T до 256 RPM при 6000 T (полный режим), 16 ... 128 RPM (половинный).

**ЛЭП (v1.1.0+):** опоры из основания, секций (чем больше, тем выше) и верхушки с траверсами и изоляторами; отдельный провод ЛЭП (до 35 блоков между опорами), передача энергии (FE) по всей сети; крафт на механическом сборщике.

**v1.2.1:** исправлена передача энергии между опорами ЛЭП (энергия реально записывается в буфер основания второй опоры по цепочке основание → секции → верхушка → провод → верхушка → секции → основание); двигатель Стирлинга при нехватке тепла плавно и линейно снижает обороты и мощность вместо резкого обвала, при полном тепле выдача прежняя.

**v1.2.10 — Create-style encasing & hiding for Underground Cable & Power Line Wires:**
- Right-click an **Underground Power Line Cable** (`createnewagepatch:underground_cable`) or **Power Line Connector** (`createnewagepatch:hv_connector`) with a Create **Andesite**, **Brass**, or **Copper Casing** to hide the cable/connector (and connected power-line wires, glow, and hum) inside a solid 1×1×1 wall block while FE transfer and chunk loading keep working at full speed.
- Right-click with an empty hand or Create Wrench to remove the casing and return the item cleanly (breaking in survival also drops the casing). Engineer's Goggles show the installed casing and removal hint.

**v1.2.10:** добавлена обшивка и скрытие проводов/кабеля ЛЭП в стиле Create — ПКМ **андезитовым**, **латунным** или **медным корпусом** Create по **Подземному кабелю ЛЭП** или **Коннектору ЛЭП** превращает блок в сплошную стену 1×1×1 и скрывает сам кабель, коннектор, подключённые провода ЛЭП, свечение и гул, оставляя передачу FE и прогрузку чанков полностью рабочими; ПКМ пустой рукой или гаечным ключом Create снимает обшивку и возвращает корпус.

**v1.2.9:** добавлен **Подземный кабель ЛЭП** (`createnewagepatch:underground_cable`, крафт 5×3 на механическом сборщике → 8 шт.) — прокладывается блоками в земле без воздушных разрывов с 6-сторонней автостыковкой, тёплым золотисто-медным свечением и пульсацией при живом потоке FE, прямой стыковкой с опорами/коннекторами/трансформаторами ЛЭП и запретом подключения напрямую к динамо-машинам; **Трансформатор ЛЭП** теперь принимает обычные провода Create: New Age (медный, заряженный железный/золотой/алмазный) напрямую без отдельного коннектора; реализована постоянная прогрузка чанков (force-loading через `TicketController` + `SavedData` NBT) вдоль трасс подземного кабеля и воздушных пролётов ЛЭП с восстановлением после рестарта сервера.

**v1.2.8:** **Reinforced Energiser** (Create: New Age "Укреплённый электризатор", tier 3) throughput boosted **8x**: its strength goes from 64 to 512 FE/t per 10 RPM, so at 256 RPM it consumes and charges **12800 FE/t** (256000 FE/s) instead of 1600 FE/t (32000 FE/s). Recipe progress and item charging scale together; Engineer's Goggles show the real boosted usage; Basic and Advanced Energisers unchanged; the energiser buffer has no input cap. / **Укреплённый электризатор** ускорен в **8 раз**: при 256 об/мин он потребляет и заряжает 12800 FE/т (256000 FE/с) вместо 1600 FE/т; обычный и продвинутый электризаторы не изменены.

**v1.2.7:** seamless dynamic junction between **Power Pylon Base** and **Power Line Connector** — when a connector is mounted on a base face, the base grows connecting steel shroud geometry out to the block boundary and the connector switches to a seamless variant with the identical 12x12 collar cross-section and textures, so they read as one continuous structure without gap or step; without a connector the base is unchanged. / При установке коннектора ЛЭП на основание опоры на стыке появляются соединительные грани: основание вырастает в коннектор, и они выглядят как единая конструкция без шва; без коннектора основание не меняется.

**v1.2.6:** consumer-directed wire electricity flow animation — both parallel wires on pylon-to-pylon spans (and single wires on Power Line Connector / Power Line Transformer spans) now animate strictly toward the energy consumer, automatically branching along every wire toward each active consumer when multiple consumers exist (continuous per-tick live glow and hum unchanged). Includes the **Power Line Transformer** (`createnewagepatch:pylon_transformer`) registered in the Creative Tab with its Create Mechanical Crafter recipe.

**v1.2.6:** анимация потока электричества на проводах ЛЭП теперь на обоих параллельных проводах (и на одиночных проводах коннекторов и трансформаторов) всегда идёт строго в сторону потребителя энергии и автоматически ветвится к каждому потребителю при разветвлённой сети (постоянное потиковое свечение и непрерывный гул не менялись). Включает **Трансформатор ЛЭП** (`createnewagepatch:pylon_transformer`) в креатив-табе и с рецептом на механическом сборщике.

**v1.2.5:** added **Power Line Transformer** (`createnewagepatch:pylon_transformer`) — compact Create-style block for extracting FE out of the power-line grid into standard Create: New Age networks (connectors, accumulators, cables, machines). Power-line flow is now cleanly separated: **Power Line Connector** (`hv_connector`) feeds FE into the power-line network, **Power Pylon Base** relays energy inside the power-line grid, and **Power Line Transformer** receives FE via Power Line Wire (top ceramic bushing, single sagging wire with continuous per-tick glow & hum) or adjacent Connector/Pylon Base and outputs standard FE on its horizontal and bottom faces. Crafted in the Create Mechanical Crafter (` H / BWB / ICI `).

**v1.2.5:** добавлен **Трансформатор ЛЭП** (`createnewagepatch:pylon_transformer`) — компактный блок в стиле Create для вывода энергии из сети ЛЭП наружу, в обычную сеть Create: New Age (коннекторы, накопители, кабели, машины). Логика потока разделена: **Коннектор ЛЭП** (`hv_connector`) принимает FE на вход в ЛЭП, **Основание опоры ЛЭП** передаёт энергию внутри сети ЛЭП, а **Трансформатор ЛЭП** получает энергию через Провод ЛЭП (верхний керамический ввод, один провод с непрерывным потиковым свечением и гулом) или от стоящего рядом Коннектора/Основания опоры и выдаёт стандартный FE через боковые и нижнюю стороны. Крафт на механическом сборщике.

**v1.2.4:** fixed wire glow & transformer hum turning off after a few seconds — removed all timeout/hysteresis and 20-tick accumulator dependencies in favour of pure per-tick live FE flow detection across the whole connected network (continuous steady hum and wire glow while power flows, immediate stop when flow stops); made `pylon_fork` a full wire endpoint (`PylonForkBlockEntity` + renderer + goggles, connects to tops, connectors, and other forks); Power Line Connector links now render a single wire (dual opposite-direction wires remain on pylon-to-pylon spans); redesigned `hv_connector` flange and textures to flow seamlessly into `pylon_base`; removed the old voltage-related wording from all user-facing display names and tooltips (registry IDs unchanged).

**v1.2.4:** исправлено выключение свечения проводов и гула ЛЭП через несколько секунд — убраны все таймауты, гистерезис и привязка к 20-тиковому счётчику, теперь проверка живого потока FE идёт каждый тик по всей сети (свечение и гул работают непрерывно, пока идёт энергия, и сразу выключаются при остановке потока); секция-развилка (`pylon_fork`) теперь принимает провод ЛЭП (полноценная точка подключения с рендером от изоляторов и очками инженера); соединения с Коннектором ЛЭП рисуют ровно один провод (два встречных провода остались только между опорами); фланец и текстуры Коннектора ЛЭП подогнаны под основание опоры для плавного стыка; из всех отображаемых названий и подсказок убрано прежнее обозначение напряжения («Коннектор ЛЭП», «Провод ЛЭП», ID блоков не менялись).

**v1.2.3:** модель секции-развилки (createnewagepatch:pylon_fork) переделана под классическую траверсу ЛЭП — сплошной решётчатый ствол 12×12, симметричные горизонтальные траверсы по бокам, диагональные подкосы и подвесные фарфоровые изоляторы; каждая линия ЛЭП теперь состоит из двух параллельных проводов (прямой и обратный) с непрерывным свечением/искрением в противоположные стороны, а тихий гул звучит непрерывно и ровно, пока по линии идёт энергия (с защитой от моргания ~2 с).

**v1.2.2:** добавлен коннектор ЛЭП (`createnewagepatch:hv_connector`) — крепится на любую сторону углеродного накопителя, основания опоры или FE-машины и соединяется проводом ЛЭП с верхушками опор и другими коннекторами; прямоугольные секции опоры заужены до 12×12 ровно по верхнему фланцу основания; добавлена треугольная секция-развилка (`createnewagepatch:pylon_fork`), позволяющая ветвить одну опору на 2 или 3 верхушки с проводами без разрывов энергии; крафт обоих блоков через механический сборщик; добавлен тихий мягкий электрический гул и деликатные бегущие искры вдоль проводов ЛЭП (активны только когда по линии реально идёт энергия).

**Высокоскоростные тепловые трубы (v1.2.0+):** вся линия труб выравнивает тепло каждый тик, быстро доставляя тепло от стержней реактора к двигателю Стирлинга; дорогой крафт на механическом сборщике.

Download `createnewagepatch-1.2.14.jar` below.
