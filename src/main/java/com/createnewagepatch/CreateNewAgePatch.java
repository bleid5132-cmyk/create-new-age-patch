package com.createnewagepatch;

import com.createnewagepatch.network.SetStirlingHeatPayload;
import com.createnewagepatch.pylon.PylonRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.createnewagepatch.menu.client.PatchClientConfig;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Create: New Age Stirling Patch - adjustable heat consumption (100..6000 T) for the CNA Stirling Engine + HV power lines (LEP). */
@Mod(CreateNewAgePatch.MODID)
public class CreateNewAgePatch {
    public static final String MODID = "createnewagepatch";

    public CreateNewAgePatch(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, PatchClientConfig.SPEC);
        modBus.addListener(this::registerPayloads);
        PylonRegistry.register(modBus);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SetStirlingHeatPayload.TYPE, SetStirlingHeatPayload.STREAM_CODEC, SetStirlingHeatPayload::handle);
    }
}
