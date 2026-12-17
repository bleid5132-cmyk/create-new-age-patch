package com.createnewagepatch.pylon.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.pylon.PylonRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class PylonClient {
    private PylonClient() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PylonRegistry.PYLON_TOP_BE.get(), PylonTopRenderer::new);
        event.registerBlockEntityRenderer(PylonRegistry.PYLON_FORK_BE.get(), PylonForkRenderer::new);
        event.registerBlockEntityRenderer(PylonRegistry.HV_CONNECTOR_BE.get(), HvConnectorRenderer::new);
        event.registerBlockEntityRenderer(PylonRegistry.PYLON_TRANSFORMER_BE.get(), PylonTransformerRenderer::new);
        event.registerBlockEntityRenderer(PylonRegistry.UNDERGROUND_CABLE_BE.get(), UndergroundCableRenderer::new);
    }
}
