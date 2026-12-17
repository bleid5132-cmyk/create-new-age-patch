package com.createnewagepatch;

import com.createnewagepatch.network.SetStirlingHeatPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Create: New Age Stirling Patch - adjustable heat consumption (100..3000 T) for the CNA Stirling Engine. */
@Mod(CreateNewAgePatch.MODID)
public class CreateNewAgePatch {
    public static final String MODID = "createnewagepatch";

    public CreateNewAgePatch(IEventBus modBus) {
        modBus.addListener(this::registerPayloads);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SetStirlingHeatPayload.TYPE, SetStirlingHeatPayload.STREAM_CODEC, SetStirlingHeatPayload::handle);
    }
}
