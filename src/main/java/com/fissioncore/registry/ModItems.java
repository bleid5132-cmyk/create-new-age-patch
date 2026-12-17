package com.fissioncore.registry;

import com.fissioncore.FissionCore;
import com.fissioncore.item.*;
import com.fissioncore.multiblock.ReactorPhysics;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FissionCore.MODID);

    // Block items
    public static final DeferredItem<BlockItem> REACTOR = ITEMS.registerSimpleBlockItem("reactor", ModBlocks.REACTOR);
    public static final DeferredItem<BlockItem> REACTOR_CASING = ITEMS.registerSimpleBlockItem("reactor_casing", ModBlocks.REACTOR_CASING);
    public static final DeferredItem<BlockItem> REACTOR_GLASS = ITEMS.registerSimpleBlockItem("reactor_glass", ModBlocks.REACTOR_GLASS);
    public static final DeferredItem<BlockItem> GRAPHITE_MODERATOR_BLOCK = ITEMS.registerSimpleBlockItem("graphite_moderator_block", ModBlocks.GRAPHITE_MODERATOR_BLOCK);
    public static final DeferredItem<BlockItem> REACTOR_HEAT_PORT = ITEMS.registerSimpleBlockItem("reactor_heat_port", ModBlocks.REACTOR_HEAT_PORT);
    public static final DeferredItem<BlockItem> HEAT_PIPE = ITEMS.registerSimpleBlockItem("heat_pipe", ModBlocks.HEAT_PIPE);
    public static final DeferredItem<BlockItem> WATER_RADIATOR = ITEMS.registerSimpleBlockItem("water_radiator", ModBlocks.WATER_RADIATOR);
    public static final DeferredItem<BlockItem> STEAM_GENERATOR = ITEMS.registerSimpleBlockItem("steam_generator", ModBlocks.STEAM_GENERATOR);
    public static final DeferredItem<BlockItem> KINETIC_STEAM_TURBINE = ITEMS.registerSimpleBlockItem("kinetic_steam_turbine", ModBlocks.KINETIC_STEAM_TURBINE);
    public static final DeferredItem<BlockItem> CORIUM = ITEMS.registerSimpleBlockItem("corium", ModBlocks.CORIUM);

    // Items
    public static final DeferredItem<UraniumFuelRodItem> URANIUM_FUEL_ROD = ITEMS.register("uranium_fuel_rod",
            () -> new UraniumFuelRodItem(new Item.Properties().durability(ReactorPhysics.FUEL_ROD_LIFETIME).rarity(Rarity.UNCOMMON)));
    public static final DeferredItem<DepletedFuelRodItem> DEPLETED_FUEL_ROD = ITEMS.register("depleted_fuel_rod",
            () -> new DepletedFuelRodItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<ControlRodItem> CONTROL_ROD = ITEMS.register("control_rod",
            () -> new ControlRodItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<GraphiteModeratorItem> GRAPHITE_MODERATOR = ITEMS.register("graphite_moderator",
            () -> new GraphiteModeratorItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<ThermalWrenchItem> THERMAL_WRENCH = ITEMS.register("thermal_wrench",
            () -> new ThermalWrenchItem(new Item.Properties().stacksTo(1)));

    private ModItems() {}
}
