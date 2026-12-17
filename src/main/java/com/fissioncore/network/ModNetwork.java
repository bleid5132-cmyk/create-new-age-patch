package com.fissioncore.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(ReactorControlPayload.TYPE, ReactorControlPayload.STREAM_CODEC, ReactorControlPayload::handle);
        registrar.playToServer(HeatPortValvePayload.TYPE, HeatPortValvePayload.STREAM_CODEC, HeatPortValvePayload::handle);
    }
}
