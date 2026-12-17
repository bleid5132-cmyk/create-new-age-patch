package com.fissioncore.client;

import com.fissioncore.FissionCore;
import com.fissioncore.registry.ModBlockEntities;
import com.fissioncore.registry.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only registrations (never loaded on a dedicated server). */
@EventBusSubscriber(modid = FissionCore.MODID, value = Dist.CLIENT)
public final class FissionCoreClient {
    private FissionCoreClient() {}

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.REACTOR.get(), ReactorScreen::new);
        event.register(ModMenus.HEAT_PORT.get(), HeatPortScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.REACTOR.get(), ReactorControllerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HEAT_PIPE.get(), HeatPipeRenderer::new);
    }
}
