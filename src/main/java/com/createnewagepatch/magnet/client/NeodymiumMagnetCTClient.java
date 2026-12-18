package com.createnewagepatch.magnet.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTModel;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import com.simibubi.create.foundation.block.connected.SimpleCTBehaviour;
import java.util.Map;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * Purely visual connected textures (Create CTM, OMNIDIRECTIONAL) for the Neodymium Magnet.
 * Adjacent neodymium magnets visually merge into one monolith; block mechanics and magnetic strength (72) are untouched.
 * The item model (inventory / hand) keeps the standalone framed texture.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class NeodymiumMagnetCTClient {
    private static final ResourceLocation MAGNET_ID =
            ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "neodymium_magnet");

    /**
     * Registered during mod loading (before the first texture atlas stitch). Catnip's StitchedSprite records the
     * target location; both textures live under textures/block and are stitched into the block atlas automatically,
     * and the sprite handles are resolved after stitching.
     */
    public static final CTSpriteShiftEntry NEODYMIUM_MAGNET_CT = CTSpriteShifter.getCT(
            AllCTTypes.OMNIDIRECTIONAL,
            ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "block/neodymium_magnet"),
            ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "block/neodymium_magnet_connected"));

    private NeodymiumMagnetCTClient() {}

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        for (Map.Entry<ModelResourceLocation, BakedModel> entry : models.entrySet()) {
            ModelResourceLocation key = entry.getKey();
            if (MAGNET_ID.equals(key.id()) && !ModelResourceLocation.INVENTORY_VARIANT.equals(key.variant())
                    && !(entry.getValue() instanceof CTModel)) {
                entry.setValue(new CTModel(entry.getValue(), new SimpleCTBehaviour(NEODYMIUM_MAGNET_CT)));
            }
        }
    }
}
