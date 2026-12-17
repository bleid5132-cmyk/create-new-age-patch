package com.fissioncore;

import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.registry.ModBlockEntities;
import com.fissioncore.registry.ModBlocks;
import com.fissioncore.registry.ModCreativeTabs;
import com.fissioncore.registry.ModItems;
import com.fissioncore.registry.ModMenus;
import com.fissioncore.network.ModNetwork;
import com.simibubi.create.api.stress.BlockStressValues;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FissionCore: nuclear fission addon for Create.
 * Chain: reactor -> heat pipes -> (water radiators | steam generator -> kinetic steam turbine -> Create shafts).
 */
@Mod(FissionCore.MODID)
public class FissionCore {
    public static final String MODID = "fissioncore";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    public FissionCore(IEventBus modBus, ModContainer container) {
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        ModMenus.MENUS.register(modBus);
        modBus.addListener(ModNetwork::register);

        modBus.addListener(this::registerCapabilities);
        modBus.addListener(this::commonSetup);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        // Lets Create fluid pipes / pumps (and any mod) push water into the steam generator.
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.STEAM_GENERATOR.get(),
                (be, side) -> be.getFluidHandler());
        // Secondary water through the casing of a formed multiblock steam generator.
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.STEAM_GENERATOR_CASING.get(),
                (be, side) -> be.getFluidHandler());
        // Primary coolant water: Create pipes / pumps fill the reactor through the controller or a heat port (roof, side wall or floor).
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.REACTOR.get(),
                (be, side) -> be.getCoolantInput());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.REACTOR_HEAT_PORT.get(),
                (be, side) -> be.getCoolantInput());
        // Hoppers / Create funnels / chutes / belts insert fuel into the roof fuel loader (insert-only).
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.FUEL_LOADER.get(),
                (be, side) -> be.getAutomationHandler());
        // Hoppers / Create funnels can insert Create: New Age fuel into the controller's fuel slot.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.REACTOR.get(),
                (be, side) -> be.getFuelSlot());
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // Create 6.x stress API: capacity is expressed in SU per RPM.
            BlockStressValues.CAPACITIES.register(ModBlocks.KINETIC_STEAM_TURBINE.get(),
                    () -> ReactorPhysics.TURBINE_NOMINAL_CAPACITY_PER_RPM);
            BlockStressValues.RPM.register(ModBlocks.KINETIC_STEAM_TURBINE.get(),
                    new BlockStressValues.GeneratedRpm((int) ReactorPhysics.TURBINE_MAX_RPM, true));
            LOGGER.info("FissionCore: registered kinetic steam turbine stress values");
        });
    }
}
