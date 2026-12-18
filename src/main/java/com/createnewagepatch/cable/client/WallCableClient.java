package com.createnewagepatch.cable.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.cable.WallCableBlock;
import com.createnewagepatch.cable.WallCableBlockEntity;
import com.createnewagepatch.cable.WallCableTier;
import com.createnewagepatch.pylon.PylonRegistry;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * Client-side model wrapper & biome/block color delegation for {@link WallCableBlock} facades.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class WallCableClient {
    private WallCableClient() {}

    static {
        com.createnewagepatch.cable.CableClientHooks.hiddenCableHighlight = HiddenCableHighlightClient::onClientCableInteract;
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Set<ResourceLocation> cableIds = new HashSet<>();
        for (WallCableTier tier : WallCableTier.values()) {
            cableIds.add(ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, tier.getId()));
        }

        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        for (Map.Entry<ModelResourceLocation, BakedModel> entry : models.entrySet()) {
            ModelResourceLocation key = entry.getKey();
            if (!"inventory".equals(key.variant()) && cableIds.contains(key.id())) {
                entry.setValue(new WallCableFacadeBakedModel(entry.getValue()));
            }
        }
    }

    @SubscribeEvent
    public static void onRegisterBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> {
            if (level != null && pos != null
                    && state.hasProperty(WallCableBlock.ENCASED) && state.getValue(WallCableBlock.ENCASED)
                    && level.getBlockEntity(pos) instanceof WallCableBlockEntity be) {
                BlockState facade = be.getFacadeState();
                if (facade != null) {
                    return Minecraft.getInstance().getBlockColors().getColor(facade, level, pos, tintIndex);
                }
            }
            return -1;
        }, PylonRegistry.COPPER_CABLE.get(),
                PylonRegistry.IRON_CABLE.get(),
                PylonRegistry.GOLDEN_CABLE.get(),
                PylonRegistry.DIAMOND_CABLE.get());
    }
}
