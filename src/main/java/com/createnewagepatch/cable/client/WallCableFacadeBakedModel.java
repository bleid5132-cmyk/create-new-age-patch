package com.createnewagepatch.cable.client;

import com.createnewagepatch.cable.WallCableBlock;
import com.createnewagepatch.cable.WallCableBlockEntity;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Dynamic baked model wrapper for {@link WallCableBlock}.
 * When {@code encased=true} and a facade {@link BlockState} is present in {@link ModelData},
 * delegates quads, render types, and particle icon directly to the facade block's baked model.
 */
public class WallCableFacadeBakedModel extends BakedModelWrapper<BakedModel> {
    public WallCableFacadeBakedModel(BakedModel originalModel) {
        super(originalModel);
    }

    @Nullable
    private static BlockState getFacade(@Nullable BlockState state, ModelData data) {
        if (state != null && state.hasProperty(WallCableBlock.ENCASED) && !state.getValue(WallCableBlock.ENCASED)) {
            return null;
        }
        return data.get(WallCableBlockEntity.FACADE_STATE);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData extraData, @Nullable RenderType renderType) {
        BlockState facade = getFacade(state, extraData);
        if (facade != null) {
            BakedModel facadeModel = Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
            if (renderType == null || facadeModel.getRenderTypes(facade, rand, ModelData.EMPTY).contains(renderType)) {
                return facadeModel.getQuads(facade, side, rand, ModelData.EMPTY, renderType);
            }
            return Collections.emptyList();
        }
        return super.getQuads(state, side, rand, extraData, renderType);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        BlockState facade = getFacade(state, data);
        if (facade != null) {
            BakedModel facadeModel = Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
            return facadeModel.getRenderTypes(facade, rand, ModelData.EMPTY);
        }
        return super.getRenderTypes(state, rand, data);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        BlockState facade = data.get(WallCableBlockEntity.FACADE_STATE);
        if (facade != null) {
            BakedModel facadeModel = Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
            return facadeModel.getParticleIcon(ModelData.EMPTY);
        }
        return super.getParticleIcon(data);
    }
}
