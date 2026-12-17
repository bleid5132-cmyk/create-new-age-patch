package com.createnewagepatch.heat;

import com.createnewagepatch.pylon.PylonRegistry;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;

/** Block entity of the High-Speed Heat Pipe. Implements Create: New Age's own HeatBlockEntity interface. */
public class FastHeatPipeBlockEntity extends BlockEntity implements HeatBlockEntity, IHaveGoggleInformation {
    /** Pipes melt only above this (x CNA overheating multiplier) - above a reactor rod's own 26000 limit. */
    public static final float MAX_HEAT = 30000.0F;

    float heat;
    /** Synced network statistics (heat units per second, smoothed). */
    int networkSize = 1;
    int endpoints;
    float inPerSecond;
    float outPerSecond;

    private float lastSyncedHeat = Float.NaN;
    private int lastSyncedSize = -1;
    private long lastSyncTime;

    public FastHeatPipeBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.FAST_HEAT_PIPE_BE.get(), pos, state);
    }

    // ---- HeatBlockEntity (Create: New Age) ----

    @Override
    public float getHeat() {
        return heat;
    }

    @Override
    public void addHeat(float amount) {
        heat = Math.max(0.0F, heat + amount);
        setChanged();
    }

    @Override
    public void setHeat(float value) {
        heat = Math.max(0.0F, value);
        setChanged();
    }

    @Override
    public boolean canConnect(Direction direction) {
        return true;
    }

    @Override
    public float maxHeat() {
        return MAX_HEAT;
    }

    // ---- ticking ----

    void serverTick() {
        if (level == null || level.isClientSide) return;
        FastHeatNetwork.tick(this);
        if ((level.getGameTime() + worldPosition.asLong()) % 20L == 0L) {
            HeatBlockEntity.handleOverheat(this);
        }
    }

    /** Throttled client sync: at most every 10 ticks, and only on a meaningful change (or every 5 s as a keep-alive). */
    void syncIfNeeded(long gameTime) {
        if (level == null || level.isClientSide) return;
        if (gameTime - lastSyncTime < 10L) return;
        boolean changed = Float.isNaN(lastSyncedHeat)
                || Math.abs(heat - lastSyncedHeat) > Math.max(1.0F, Math.abs(lastSyncedHeat) * 0.01F)
                || networkSize != lastSyncedSize;
        if (!changed && gameTime - lastSyncTime < 100L) return;
        lastSyncTime = gameTime;
        lastSyncedHeat = heat;
        lastSyncedSize = networkSize;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- persistence + sync ----

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("heat", heat);
        tag.putInt("NetworkSize", networkSize);
        tag.putInt("Endpoints", endpoints);
        tag.putFloat("InPerSecond", inPerSecond);
        tag.putFloat("OutPerSecond", outPerSecond);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heat = Math.max(0.0F, tag.getFloat("heat"));
        networkSize = Math.max(1, tag.getInt("NetworkSize"));
        endpoints = tag.getInt("Endpoints");
        inPerSecond = tag.getFloat("InPerSecond");
        outPerSecond = tag.getFloat("OutPerSecond");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- goggles ----

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.fast_heat_pipe.header"))
                .withStyle(ChatFormatting.GOLD));
        HeatBlockEntity.addToolTips(this, tooltip);
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.fast_heat_pipe.network",
                networkSize, FastHeatNetwork.MAX_PIPES, endpoints)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.fast_heat_pipe.flow",
                fmt(inPerSecond), fmt(outPerSecond))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.fast_heat_pipe.status"))
                .withStyle(ChatFormatting.YELLOW));
        return true;
    }

    private static String fmt(float v) {
        return String.format(Locale.ROOT, "%.0f", v);
    }
}
