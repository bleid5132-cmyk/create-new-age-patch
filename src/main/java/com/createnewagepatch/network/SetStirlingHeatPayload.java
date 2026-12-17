package com.createnewagepatch.network;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.IStirlingHeatControl;
import com.createnewagepatch.StirlingHeat;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: apply the slider value to the Stirling Engine at {@code pos}. */
public record SetStirlingHeatPayload(BlockPos pos, int targetHeat) implements CustomPacketPayload {
    public static final Type<SetStirlingHeatPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "set_stirling_heat"));
    public static final StreamCodec<ByteBuf, SetStirlingHeatPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetStirlingHeatPayload::pos,
            ByteBufCodecs.VAR_INT, SetStirlingHeatPayload::targetHeat,
            SetStirlingHeatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetStirlingHeatPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null || player.isSpectator()) return;
            BlockPos pos = payload.pos();
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 8.0 * 8.0) return;
            if (!player.level().isLoaded(pos)) return;
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be == null || !(be instanceof IStirlingHeatControl control)) return;
            ResourceLocation id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
            if (id == null || !StirlingHeat.STIRLING_ENGINE_ID.equals(id.toString())) return;
            control.cnap$setTargetHeat(StirlingHeat.snap(payload.targetHeat()));
        });
    }
}
