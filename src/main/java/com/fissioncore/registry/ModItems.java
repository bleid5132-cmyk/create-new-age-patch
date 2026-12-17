package com.fissioncore.registry;

import com.fissioncore.FissionCore;
import com.fissioncore.item.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FissionCore.MODID);

    // Block items
    public static final DeferredItem<BlockItem> REACTOR = ITEMS.registerSimpleBlockItem("reactor", ModBlocks.REACTOR);
    public static final DeferredItem<BlockItem> REACTOR_CASING = ITEMS.registerSimpleBlockItem("reactor_casing", ModBlocks.REACTOR_CASING);
    public static final DeferredItem<BlockItem> REACTOR_GLASS = ITEMS.registerSimpleBlockItem("reactor_glass", ModBlocks.REACTOR_GLASS);
    public static final DeferredItem<BlockItem> REACTOR_ROD = ITEMS.registerSimpleBlockItem("reactor_rod", ModBlocks.REACTOR_ROD);
    public static final DeferredItem<BlockItem> REACTOR_HEAT_PORT = ITEMS.registerSimpleBlockItem("reactor_heat_port", ModBlocks.REACTOR_HEAT_PORT);
    public static final DeferredItem<BlockItem> HEAT_PIPE = ITEMS.registerSimpleBlockItem("heat_pipe", ModBlocks.HEAT_PIPE);
    public static final DeferredItem<BlockItem> WATER_RADIATOR = ITEMS.registerSimpleBlockItem("water_radiator", ModBlocks.WATER_RADIATOR);
    public static final DeferredItem<BlockItem> STEAM_GENERATOR = ITEMS.registerSimpleBlockItem("steam_generator", ModBlocks.STEAM_GENERATOR);
    public static final DeferredItem<BlockItem> KINETIC_STEAM_TURBINE = ITEMS.registerSimpleBlockItem("kinetic_steam_turbine", ModBlocks.KINETIC_STEAM_TURBINE);
    public static final DeferredItem<BlockItem> CORIUM = ITEMS.registerSimpleBlockItem("corium", ModBlocks.CORIUM);

    public static final DeferredItem<BlockItem> FUEL_LOADER = ITEMS.registerSimpleBlockItem("fuel_loader", ModBlocks.FUEL_LOADER);
    public static final DeferredItem<BlockItem> STEAM_GENERATOR_CASING = ITEMS.registerSimpleBlockItem("steam_generator_casing", ModBlocks.STEAM_GENERATOR_CASING);

    // Items (fuel comes exclusively from Create: New Age)
    public static final DeferredItem<ControlRodItem> CONTROL_ROD = ITEMS.register("control_rod",
            () -> new ControlRodItem(new Item.Properties().stacksTo(16)));

    private ModItems() {}
}
