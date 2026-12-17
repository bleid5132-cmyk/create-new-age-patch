package com.fissioncore.network;

import com.fissioncore.FissionCore;
import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.menu.ReactorMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: a button of the reactor controller GUI (start/stop, SCRAM, auto-SCRAM, control rods). */
public record ReactorControlPayload(BlockPos pos, int action, int value) implements CustomPacketPayload {
    public static final Type<ReactorControlPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FissionCore.MODID, "reactor_control"));
    public static final StreamCodec<ByteBuf, ReactorControlPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ReactorControlPayload::pos,
            ByteBufCodecs.VAR_INT, ReactorControlPayload::action,
            ByteBufCodecs.VAR_INT, ReactorControlPayload::value,
            ReactorControlPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ReactorControlPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (!(player.containerMenu instanceof ReactorMenu menu) || !menu.pos.equals(payload.pos())) return;
            if (player.distanceToSqr(payload.pos().getCenter()) > 64.0) return;
            if (player.level().getBlockEntity(payload.pos()) instanceof ReactorBlockEntity reactor) {
                reactor.handleAction(player, payload.action(), payload.value());
            }
        });
    }
}
