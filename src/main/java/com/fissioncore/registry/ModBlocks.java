package com.fissioncore.registry;

import com.fissioncore.FissionCore;
import com.fissioncore.block.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FissionCore.MODID);

    public static final DeferredBlock<ReactorBlock> REACTOR = BLOCKS.register("reactor",
            () -> new ReactorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(6.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                    .lightLevel(s -> s.getValue(ReactorBlock.ACTIVE) ? 10 : 0)));

    public static final DeferredBlock<HeatPipeBlock> HEAT_PIPE = BLOCKS.register("heat_pipe",
            () -> new HeatPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(2.5F, 6.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.COPPER).noOcclusion()
                    .lightLevel(s -> s.getValue(HeatPipeBlock.HEAT_LEVEL) == HeatLevel.HOT ? 6 : 0)));

    public static final DeferredBlock<WaterRadiatorBlock> WATER_RADIATOR = BLOCKS.register("water_radiator",
            () -> new WaterRadiatorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WATER).strength(3.0F, 6.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.GLASS).noOcclusion()
                    .isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false)));

    public static final DeferredBlock<SteamGeneratorBlock> STEAM_GENERATOR = BLOCKS.register("steam_generator",
            () -> new SteamGeneratorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE).strength(4.0F, 8.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.COPPER).noOcclusion()));

    public static final DeferredBlock<KineticSteamTurbineBlock> KINETIC_STEAM_TURBINE = BLOCKS.register("kinetic_steam_turbine",
            () -> new KineticSteamTurbineBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(4.0F, 8.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion()));

    public static final DeferredBlock<CoriumBlock> CORIUM = BLOCKS.register("corium",
            () -> new CoriumBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE).strength(25.0F, 1200.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.BASALT).lightLevel(s -> 15).pushReaction(PushReaction.BLOCK)
                    .hasPostProcess((s, l, p) -> true).emissiveRendering((s, l, p) -> true)));

    /** FissionCore's own reactor fuel rod: Cherenkov glow 0/3/6/9/12 with POWER 0..4. */
    public static final DeferredBlock<FissionReactorRodBlock> REACTOR_ROD = BLOCKS.register("reactor_rod",
            () -> new FissionReactorRodBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(5.0F, 10.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                    .lightLevel(FissionReactorRodBlock::lightFor)
                    .isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false)));

    // ---- multiblock reactor hull & core
    public static final DeferredBlock<ReactorCasingBlock> REACTOR_CASING = BLOCKS.register("reactor_casing",
            () -> new ReactorCasingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(6.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)));

    public static final DeferredBlock<ReactorGlassBlock> REACTOR_GLASS = BLOCKS.register("reactor_glass",
            () -> new ReactorGlassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE).strength(5.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(s -> s.getValue(ReactorGlassBlock.LIT) ? 9 : 0)
                    .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));

    public static final DeferredBlock<ReactorHeatPortBlock> REACTOR_HEAT_PORT = BLOCKS.register("reactor_heat_port",
            () -> new ReactorHeatPortBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(6.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion()));

    /** Roof fuel loader of the reactor (replaces Create: New Age's Reactor Fuel Acceptor). */
    public static final DeferredBlock<com.fissioncore.block.ReactorFuelLoaderBlock> FUEL_LOADER = BLOCKS.register("fuel_loader",
            () -> new com.fissioncore.block.ReactorFuelLoaderBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(5.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)
                    .lightLevel(s -> s.getValue(com.fissioncore.block.ReactorFuelLoaderBlock.LOADED) ? 4 : 0)));

    /** Pressure-vessel casing of the 3x3xH multiblock steam generator. */
    public static final DeferredBlock<com.fissioncore.block.SteamGeneratorCasingBlock> STEAM_GENERATOR_CASING = BLOCKS.register("steam_generator_casing",
            () -> new com.fissioncore.block.SteamGeneratorCasingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(5.0F, 10.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)));

    private ModBlocks() {}
}
