package com.createnewagepatch.pylon;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.heat.FastHeatPipeBlock;
import com.createnewagepatch.cable.WallCableBlock;
import com.createnewagepatch.cable.WallCableBlockEntity;
import com.createnewagepatch.cable.WallCableTier;
import com.createnewagepatch.heat.FastHeatPipeBlockEntity;
import com.createnewagepatch.magnet.NeodymiumMagnetBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration of the power line (LEP) blocks, items, block entities, creative tab and capabilities. */
public final class PylonRegistry {
    private PylonRegistry() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateNewAgePatch.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateNewAgePatch.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateNewAgePatch.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateNewAgePatch.MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, CreateNewAgePatch.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> HV_HUM = SOUNDS.register("hv_hum",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "hv_hum")));

    public static final DeferredHolder<SoundEvent, SoundEvent> NEODYMIUM_TINNITUS = SOUNDS.register("neodymium_tinnitus",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "neodymium_tinnitus")));

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.5F, 8.0F)
                .requiresCorrectToolForDrops()
                .sound(SoundType.NETHERITE_BLOCK)
                .pushReaction(PushReaction.BLOCK)
                .noOcclusion();
    }

    public static final DeferredBlock<PylonBaseBlock> PYLON_BASE = BLOCKS.register("pylon_base", () -> new PylonBaseBlock(metal()));
    public static final DeferredBlock<PylonSectionBlock> PYLON_SECTION = BLOCKS.register("pylon_section", () -> new PylonSectionBlock(metal().strength(2.5F, 6.0F)));
    public static final DeferredBlock<PylonForkBlock> PYLON_FORK = BLOCKS.register("pylon_fork", () -> new PylonForkBlock(metal().strength(3.0F, 7.0F)));
    public static final DeferredBlock<PylonTopBlock> PYLON_TOP = BLOCKS.register("pylon_top", () -> new PylonTopBlock(metal()));
    public static final DeferredBlock<HvConnectorBlock> HV_CONNECTOR = BLOCKS.register("hv_connector", () -> new HvConnectorBlock(metal().strength(2.5F, 6.0F)));
    public static final DeferredBlock<PylonTransformerBlock> PYLON_TRANSFORMER = BLOCKS.register("pylon_transformer", () -> new PylonTransformerBlock(metal().strength(3.5F, 8.0F)));
    public static final DeferredBlock<UndergroundCableBlock> UNDERGROUND_CABLE = BLOCKS.register("underground_cable", () -> new UndergroundCableBlock(
            metal().strength(3.5F, 8.0F).lightLevel(state -> (!state.getValue(UndergroundCableBlock.CASING).isEncased() && state.getValue(UndergroundCableBlock.ENERGIZED)) ? 6 : 0)));

    private static BlockBehaviour.Properties wallCableProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(2.5F, 6.0F)
                .requiresCorrectToolForDrops()
                .sound(SoundType.METAL)
                .noOcclusion();
    }

    public static final DeferredBlock<WallCableBlock> COPPER_CABLE = BLOCKS.register("copper_cable", () -> new WallCableBlock(WallCableTier.COPPER, wallCableProps()));
    public static final DeferredBlock<WallCableBlock> IRON_CABLE = BLOCKS.register("iron_cable", () -> new WallCableBlock(WallCableTier.IRON, wallCableProps()));
    public static final DeferredBlock<WallCableBlock> GOLDEN_CABLE = BLOCKS.register("golden_cable", () -> new WallCableBlock(WallCableTier.GOLD, wallCableProps()));
    public static final DeferredBlock<WallCableBlock> DIAMOND_CABLE = BLOCKS.register("diamond_cable", () -> new WallCableBlock(WallCableTier.DIAMOND, wallCableProps()));

    public static final DeferredBlock<NeodymiumMagnetBlock> NEODYMIUM_MAGNET = BLOCKS.register("neodymium_magnet", () -> new NeodymiumMagnetBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLUE)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)));

    public static final DeferredBlock<FastHeatPipeBlock> FAST_HEAT_PIPE = BLOCKS.register("fast_heat_pipe", () -> new FastHeatPipeBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .strength(3.0F, 8.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)
                    .lightLevel(state -> 6)
                    .noOcclusion()));

    public static final DeferredItem<BlockItem> PYLON_BASE_ITEM = ITEMS.registerSimpleBlockItem(PYLON_BASE);
    public static final DeferredItem<BlockItem> PYLON_SECTION_ITEM = ITEMS.registerSimpleBlockItem(PYLON_SECTION);
    public static final DeferredItem<BlockItem> PYLON_FORK_ITEM = ITEMS.registerSimpleBlockItem(PYLON_FORK);
    public static final DeferredItem<BlockItem> PYLON_TOP_ITEM = ITEMS.registerSimpleBlockItem(PYLON_TOP);
    public static final DeferredItem<BlockItem> HV_CONNECTOR_ITEM = ITEMS.registerSimpleBlockItem(HV_CONNECTOR);
    public static final DeferredItem<BlockItem> PYLON_TRANSFORMER_ITEM = ITEMS.registerSimpleBlockItem(PYLON_TRANSFORMER);
    public static final DeferredItem<BlockItem> UNDERGROUND_CABLE_ITEM = ITEMS.registerSimpleBlockItem(UNDERGROUND_CABLE);
    public static final DeferredItem<BlockItem> FAST_HEAT_PIPE_ITEM = ITEMS.registerSimpleBlockItem(FAST_HEAT_PIPE);
    public static final DeferredItem<BlockItem> COPPER_CABLE_ITEM = ITEMS.registerSimpleBlockItem(COPPER_CABLE);
    public static final DeferredItem<BlockItem> IRON_CABLE_ITEM = ITEMS.registerSimpleBlockItem(IRON_CABLE);
    public static final DeferredItem<BlockItem> GOLDEN_CABLE_ITEM = ITEMS.registerSimpleBlockItem(GOLDEN_CABLE);
    public static final DeferredItem<BlockItem> DIAMOND_CABLE_ITEM = ITEMS.registerSimpleBlockItem(DIAMOND_CABLE);
    public static final DeferredItem<HvWireItem> HV_WIRE = ITEMS.register("hv_wire", () -> new HvWireItem(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<BlockItem> NEODYMIUM_MAGNET_ITEM = ITEMS.registerSimpleBlockItem(NEODYMIUM_MAGNET);
    public static final DeferredItem<Item> NEODYMIUM_INGOT = ITEMS.register("neodymium_ingot", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> BORON_DUST = ITEMS.register("boron_dust", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> CHARGED_NETHERITE_INGOT = ITEMS.register("charged_netherite_ingot", () -> new Item(
            new Item.Properties().stacksTo(64).component(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)));
    public static final DeferredItem<Item> NEODYMIUM_MAGNET_BLANK = ITEMS.register("neodymium_magnet_blank", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> NETHERITE_MAGNETIC_CORE = ITEMS.register("netherite_magnetic_core", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> OBSIDIAN_FLUX_FRAME = ITEMS.register("obsidian_flux_frame", () -> new Item(new Item.Properties().stacksTo(64)));
    public static final DeferredItem<Item> STABILIZED_NEODYMIUM_ASSEMBLY = ITEMS.register("stabilized_neodymium_assembly", () -> new Item(new Item.Properties().stacksTo(64)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PylonBaseBlockEntity>> PYLON_BASE_BE =
            BLOCK_ENTITIES.register("pylon_base", () -> BlockEntityType.Builder.of(PylonBaseBlockEntity::new, PYLON_BASE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PylonTopBlockEntity>> PYLON_TOP_BE =
            BLOCK_ENTITIES.register("pylon_top", () -> BlockEntityType.Builder.of(PylonTopBlockEntity::new, PYLON_TOP.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PylonForkBlockEntity>> PYLON_FORK_BE =
            BLOCK_ENTITIES.register("pylon_fork", () -> BlockEntityType.Builder.of(PylonForkBlockEntity::new, PYLON_FORK.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HvConnectorBlockEntity>> HV_CONNECTOR_BE =
            BLOCK_ENTITIES.register("hv_connector", () -> BlockEntityType.Builder.of(HvConnectorBlockEntity::new, HV_CONNECTOR.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PylonTransformerBlockEntity>> PYLON_TRANSFORMER_BE =
            BLOCK_ENTITIES.register("pylon_transformer", () -> BlockEntityType.Builder.of(PylonTransformerBlockEntity::new, PYLON_TRANSFORMER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UndergroundCableBlockEntity>> UNDERGROUND_CABLE_BE =
            BLOCK_ENTITIES.register("underground_cable", () -> BlockEntityType.Builder.of(UndergroundCableBlockEntity::new, UNDERGROUND_CABLE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallCableBlockEntity>> WALL_CABLE_BE =
            BLOCK_ENTITIES.register("wall_cable", () -> BlockEntityType.Builder.of(
                    WallCableBlockEntity::new,
                    COPPER_CABLE.get(), IRON_CABLE.get(), GOLDEN_CABLE.get(), DIAMOND_CABLE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FastHeatPipeBlockEntity>> FAST_HEAT_PIPE_BE =
            BLOCK_ENTITIES.register("fast_heat_pipe", () -> BlockEntityType.Builder.of(FastHeatPipeBlockEntity::new, FAST_HEAT_PIPE.get()).build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.createnewagepatch"))
            .icon(() -> new ItemStack(PYLON_TOP_ITEM.get()))
            .displayItems((params, output) -> {
                output.accept(PYLON_BASE_ITEM.get());
                output.accept(PYLON_SECTION_ITEM.get());
                output.accept(PYLON_FORK_ITEM.get());
                output.accept(PYLON_TOP_ITEM.get());
                output.accept(HV_CONNECTOR_ITEM.get());
                output.accept(PYLON_TRANSFORMER_ITEM.get());
                output.accept(UNDERGROUND_CABLE_ITEM.get());
                output.accept(HV_WIRE.get());
                output.accept(COPPER_CABLE_ITEM.get());
                output.accept(IRON_CABLE_ITEM.get());
                output.accept(GOLDEN_CABLE_ITEM.get());
                output.accept(DIAMOND_CABLE_ITEM.get());
                output.accept(FAST_HEAT_PIPE_ITEM.get());
                output.accept(NEODYMIUM_MAGNET_ITEM.get());
                output.accept(NEODYMIUM_INGOT.get());
                output.accept(BORON_DUST.get());
                output.accept(CHARGED_NETHERITE_INGOT.get());
                output.accept(NETHERITE_MAGNETIC_CORE.get());
                output.accept(OBSIDIAN_FLUX_FRAME.get());
                output.accept(NEODYMIUM_MAGNET_BLANK.get());
                output.accept(STABILIZED_NEODYMIUM_ASSEMBLY.get());
            })
            .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(PylonRegistry::registerCapabilities);
        modBus.addListener(PowerLineChunkLoader::registerTicketControllers);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PYLON_BASE_BE.get(), PylonBaseBlockEntity::getEnergyHandler);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PYLON_TOP_BE.get(), PylonTopBlockEntity::getEnergyHandler);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PYLON_FORK_BE.get(), PylonForkBlockEntity::getEnergyHandler);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, HV_CONNECTOR_BE.get(), HvConnectorBlockEntity::getEnergyHandler);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PYLON_TRANSFORMER_BE.get(), PylonTransformerBlockEntity::getEnergyHandler);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, WALL_CABLE_BE.get(), WallCableBlockEntity::getEnergyHandler);
    }
}
