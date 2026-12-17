package com.fissioncore.registry;

import com.fissioncore.blockentity.ReactorHeatPortBlockEntity;
import com.fissioncore.FissionCore;
import com.fissioncore.blockentity.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, FissionCore.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorBlockEntity>> REACTOR =
            BLOCK_ENTITY_TYPES.register("reactor", () -> BlockEntityType.Builder
                    .of(ReactorBlockEntity::new, ModBlocks.REACTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatPipeBlockEntity>> HEAT_PIPE =
            BLOCK_ENTITY_TYPES.register("heat_pipe", () -> BlockEntityType.Builder
                    .of(HeatPipeBlockEntity::new, ModBlocks.HEAT_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WaterRadiatorBlockEntity>> WATER_RADIATOR =
            BLOCK_ENTITY_TYPES.register("water_radiator", () -> BlockEntityType.Builder
                    .of(WaterRadiatorBlockEntity::new, ModBlocks.WATER_RADIATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamGeneratorBlockEntity>> STEAM_GENERATOR =
            BLOCK_ENTITY_TYPES.register("steam_generator", () -> BlockEntityType.Builder
                    .of(SteamGeneratorBlockEntity::new, ModBlocks.STEAM_GENERATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KineticSteamTurbineBlockEntity>> KINETIC_STEAM_TURBINE =
            BLOCK_ENTITY_TYPES.register("kinetic_steam_turbine", () -> BlockEntityType.Builder
                    .of((pos, state) -> new KineticSteamTurbineBlockEntity(ModBlockEntities.KINETIC_STEAM_TURBINE.get(), pos, state),
                            ModBlocks.KINETIC_STEAM_TURBINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorHeatPortBlockEntity>> REACTOR_HEAT_PORT =
            BLOCK_ENTITY_TYPES.register("reactor_heat_port", () -> BlockEntityType.Builder
                    .of(ReactorHeatPortBlockEntity::new, ModBlocks.REACTOR_HEAT_PORT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FissionReactorRodBlockEntity>> REACTOR_ROD =
            BLOCK_ENTITY_TYPES.register("reactor_rod", () -> BlockEntityType.Builder
                    .of(FissionReactorRodBlockEntity::new, ModBlocks.REACTOR_ROD.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fissioncore.blockentity.ReactorFuelLoaderBlockEntity>> FUEL_LOADER =
            BLOCK_ENTITY_TYPES.register("fuel_loader", () -> BlockEntityType.Builder
                    .of(com.fissioncore.blockentity.ReactorFuelLoaderBlockEntity::new, ModBlocks.FUEL_LOADER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fissioncore.blockentity.SteamGeneratorCasingBlockEntity>> STEAM_GENERATOR_CASING =
            BLOCK_ENTITY_TYPES.register("steam_generator_casing", () -> BlockEntityType.Builder
                    .of(com.fissioncore.blockentity.SteamGeneratorCasingBlockEntity::new, ModBlocks.STEAM_GENERATOR_CASING.get()).build(null));

    private ModBlockEntities() {}
}
