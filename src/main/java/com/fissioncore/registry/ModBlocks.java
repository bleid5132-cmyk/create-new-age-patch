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
                    .lightLevel(s -> s.getValue(ReactorBlock.ACTIVE) ? 11 : 0)));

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

    // ---- multiblock reactor hull & core
    public static final DeferredBlock<ReactorCasingBlock> REACTOR_CASING = BLOCKS.register("reactor_casing",
            () -> new ReactorCasingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(6.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)));

    public static final DeferredBlock<ReactorGlassBlock> REACTOR_GLASS = BLOCKS.register("reactor_glass",
            () -> new ReactorGlassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE).strength(5.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.GLASS).noOcclusion()
                    .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));

    public static final DeferredBlock<GraphiteModeratorBlock> GRAPHITE_MODERATOR_BLOCK = BLOCKS.register("graphite_moderator_block",
            () -> new GraphiteModeratorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK).strength(3.5F, 6.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.DEEPSLATE)));

    public static final DeferredBlock<ReactorHeatPortBlock> REACTOR_HEAT_PORT = BLOCKS.register("reactor_heat_port",
            () -> new ReactorHeatPortBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(6.0F, 12.0F).requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion()));

    private ModBlocks() {}
}
