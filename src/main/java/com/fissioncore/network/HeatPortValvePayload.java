package com.fissioncore.network;

import com.fissioncore.FissionCore;
import com.fissioncore.blockentity.ReactorHeatPortBlockEntity;
import com.fissioncore.menu.HeatPortMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: the OPEN / CLOSED valve button of the heat port GUI. */
public record HeatPortValvePayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<HeatPortValvePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(FissionCore.MODID, "heat_port_valve"));
    public static final StreamCodec<ByteBuf, HeatPortValvePayload> STREAM_CODEC =
            BlockPos.STREAM_CODEC.map(HeatPortValvePayload::new, HeatPortValvePayload::pos);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(HeatPortValvePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (!(player.containerMenu instanceof HeatPortMenu menu) || !menu.pos.equals(payload.pos())) return;
            if (player.distanceToSqr(payload.pos().getCenter()) > 64.0) return;
            if (player.level().getBlockEntity(payload.pos()) instanceof ReactorHeatPortBlockEntity port) port.toggleValve(player);
        });
    }
}
