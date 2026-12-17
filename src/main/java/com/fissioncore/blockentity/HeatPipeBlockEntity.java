package com.fissioncore.blockentity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.LiquidBlock;
import com.fissioncore.block.HeatLevel;
import com.fissioncore.block.HeatPipeBlock;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import java.util.List;

public class HeatPipeBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider, IHaveGoggleInformation {
    /** Client sync thresholds: only send when the visible values really changed (light network traffic). */
    private static final double SYNC_TEMP_DELTA = 4.0;
    private static final double SYNC_FLOW_DELTA = 4.0;
    private double syncedTemperature = Double.NaN;
    private double syncedThroughput = Double.NaN;
    private double syncedCooling = Double.NaN;
    private int syncCooldown;
    private boolean connectionsChecked;
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private double throughputAccumulator;
    private double lastThroughput;
    private double lastWaterCooling;
    private int lastWaterContacts;
    private boolean lastImmersed;
    /** Primary water of a RUNNING reactor flows through this pipe (stamped by the heat port every second). */
    private long circulatingUntil;
    private boolean circulating;

    public HeatPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HEAT_PIPE.get(), pos, state);
    }

    public void serverTick() {
        if (level == null) return;
        if (!connectionsChecked) {
            // Repairs pipes saved by <=0.2.0 (boolean sides) and picks up IHeatNode neighbours.
            connectionsChecked = true;
            BlockState fixed = HeatPipeBlock.withConnections(getBlockState(), level, worldPosition);
            if (fixed != getBlockState()) level.setBlock(worldPosition, fixed, 3);
        }
        if (syncCooldown > 0) syncCooldown--;
        refreshCirculation();
        if (!ThermalNetwork.isThermalTick(level)) return;
        lastThroughput = throughputAccumulator;
        throughputAccumulator = 0;
        ThermalNetwork.diffuse(level, worldPosition, this);
        BlockState state = getBlockState();
        coolInWater(state);
        HeatLevel heatLevel = HeatLevel.fromTemperature(temperature);
        if (state.getValue(HeatPipeBlock.HEAT_LEVEL) != heatLevel) {
            level.setBlock(worldPosition, state.setValue(HeatPipeBlock.HEAT_LEVEL, heatLevel), 3);
        }
        setChanged();
        maybeSync();
    }

    /** Waterlogged pipe + every adjacent vanilla water block (FluidTags.WATER, all 6 sides) remove heat directly. */
    private void coolInWater(BlockState state) {
        boolean immersed = state.hasProperty(HeatPipeBlock.WATERLOGGED) && state.getValue(HeatPipeBlock.WATERLOGGED);
        int contacts = 0;
        for (Direction d : Direction.values()) {
            BlockPos p = worldPosition.relative(d);
            if (!level.isLoaded(p)) continue;
            BlockState n = level.getBlockState(p);
            if (n.getBlock() instanceof LiquidBlock && n.getFluidState().is(FluidTags.WATER)) contacts++;
        }
        lastImmersed = immersed;
        lastWaterContacts = contacts;
        lastWaterCooling = removeHeat(ReactorPhysics.pipeWaterCooling(temperature, immersed, contacts));
        if (circulating && lastWaterCooling > 50.0 && temperature > ReactorPhysics.BOILING_POINT && level instanceof ServerLevel server) {
            int count = (int) Math.min(4, 1 + lastWaterCooling / 300.0);
            double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 0.5, z = worldPosition.getZ() + 0.5;
            server.sendParticles(ParticleTypes.CLOUD, x, y + 0.6, z, count, 0.3, 0.1, 0.3, 0.005);
            if (immersed) server.sendParticles(ParticleTypes.BUBBLE, x, y, z, count * 2, 0.3, 0.3, 0.3, 0.05);
        }
    }

    /**
     * Client: a hot pipe (above the boiling point, ˚T) with an open end blows dense steam and smoke out of it —
     * campfire-style billowing smoke, steam clouds and occasional large smoke, streaming outward.
     */
    public void clientTick() {
        if (level == null || !isSteaming()) return; // reactor off / valve closed / no flow: NO steam at all
        java.util.Set<Direction> open = HeatPipeBlock.openEnds(getBlockState());
        if (open.isEmpty()) return;
        net.minecraft.util.RandomSource rnd = level.random;
        double k = Math.min(1.0, (temperature - ReactorPhysics.BOILING_POINT) / 600.0);
        for (Direction d : open) {
            if (d == Direction.DOWN && open.size() > 1) continue; // lone vertical pipe: smoke rises from the top
            double ox = worldPosition.getX() + 0.5 + d.getStepX() * 0.56;
            double oy = worldPosition.getY() + 0.5 + d.getStepY() * 0.56;
            double oz = worldPosition.getZ() + 0.5 + d.getStepZ() * 0.56;
            double speed = 0.05 + 0.10 * k;
            if (rnd.nextDouble() < 0.55 + 0.45 * k) {
                level.addParticle(ParticleTypes.CLOUD, ox + jitter(rnd, d.getAxis() != Direction.Axis.X), oy + jitter(rnd, d.getAxis() != Direction.Axis.Y),
                        oz + jitter(rnd, d.getAxis() != Direction.Axis.Z), d.getStepX() * speed, d.getStepY() * speed + 0.015, d.getStepZ() * speed);
            }
            if (rnd.nextDouble() < 0.10 + 0.25 * k) {
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, ox, oy, oz,
                        d.getStepX() * speed * 0.6, d.getStepY() * speed * 0.6 + 0.04, d.getStepZ() * speed * 0.6);
            }
            if (rnd.nextDouble() < 0.03 + 0.12 * k) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, ox, oy, oz, d.getStepX() * speed, d.getStepY() * speed + 0.02, d.getStepZ() * speed);
            }
        }
    }

    private static double jitter(net.minecraft.util.RandomSource rnd, boolean spread) {
        return spread ? (rnd.nextDouble() - 0.5) * 0.3 : 0.0;
    }

    /** Called by {@link com.fissioncore.multiblock.CoolantLoop}: {@code until = 0} stops the flow (and the steam) at once. */
    public void setCirculation(long until) {
        circulatingUntil = until;
        refreshCirculation();
    }

    private void refreshCirculation() {
        if (level == null || level.isClientSide) return;
        boolean now = level.getGameTime() < circulatingUntil;
        if (now != circulating) {
            circulating = now;
            syncNow();
        }
    }

    /** Primary water circulates through this pipe (client: synced). */
    public boolean isCirculating() {
        return circulating;
    }

    /** Steam only while a running reactor pushes boiling (>= 100 ˚T) primary water through the pipe. */
    public boolean isSteaming() {
        return circulating && temperature >= ReactorPhysics.BOILING_POINT;
    }

    private void maybeSync() {
        if (syncCooldown > 0 || level == null) return;
        boolean changed = Double.isNaN(syncedTemperature)
                || Math.abs(temperature - syncedTemperature) > SYNC_TEMP_DELTA
                || Math.abs(lastThroughput - syncedThroughput) > SYNC_FLOW_DELTA
                || Math.abs(lastWaterCooling - syncedCooling) > SYNC_FLOW_DELTA;
        if (changed) syncNow();
    }

    /** Pushes temperature / throughput / cooling to watching clients (steam renderer + goggles). */
    public void syncNow() {
        if (level == null || level.isClientSide) return;
        syncedTemperature = temperature;
        syncedThroughput = lastThroughput;
        syncedCooling = lastWaterCooling;
        syncCooldown = 10;
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, 2);
    }

    public double getLastThroughput() {
        return lastThroughput;
    }

    public double getLastWaterCooling() {
        return lastWaterCooling;
    }

    @Override
    public double getTemperature() {
        return temperature;
    }

    @Override
    public void setTemperature(double temperature) {
        this.temperature = Math.max(ReactorPhysics.AMBIENT_TEMPERATURE, temperature);
    }

    @Override
    public double getThermalCapacity() {
        return ReactorPhysics.PIPE_CAPACITY;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return HeatPipeBlock.isConnected(getBlockState(), side);
    }

    @Override
    public void onHeatTransferred(double heat) {
        if (heat > 0) throughputAccumulator += heat;
    }

    @Override
    public Component getStatusLine() {
        return Component.translatable("fissioncore.status.heat_pipe", ReactorPhysics.fmt(temperature),
                ReactorPhysics.fmt(lastThroughput),
                Component.translatable("fissioncore.heat_level." + HeatLevel.fromTemperature(temperature).getSerializedName()))
                .withStyle(temperature > ReactorPhysics.OVERHEAT ? ChatFormatting.GOLD : ChatFormatting.YELLOW)
                .append(lastImmersed || lastWaterContacts > 0 ? Component.literal(" ").append(Component.translatable(
                        "fissioncore.status.heat_pipe_water", ReactorPhysics.fmt(lastWaterCooling),
                        Component.translatable(lastImmersed ? "gui.yes" : "gui.no"), lastWaterContacts)
                        .withStyle(ChatFormatting.AQUA)) : Component.empty());
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("fissioncore.goggles.heat_pipe")
                .withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal("     ").append(Component.translatable("fissioncore.goggles.temperature",
                ReactorPhysics.fmt(temperature)).withStyle(temperature > ReactorPhysics.OVERHEAT ? ChatFormatting.GOLD
                : ChatFormatting.YELLOW)));
        tooltip.add(Component.literal("     ").append(Component.translatable("fissioncore.goggles.throughput",
                ReactorPhysics.fmt(lastThroughput)).withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("     ").append(Component.translatable("fissioncore.goggles.water_cooling",
                ReactorPhysics.fmt(lastWaterCooling)).withStyle(ChatFormatting.AQUA)));
        tooltip.add(Component.literal("     ").append(Component.translatable(circulating ? "fissioncore.goggles.circulation_on"
                : "fissioncore.goggles.circulation_off").withStyle(circulating ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
        tooltip.add(Component.literal("     ").append(Component.translatable(isSteaming() ? "fissioncore.goggles.steam_active"
                : circulating ? "fissioncore.goggles.water_flow" : "fissioncore.goggles.steam_none")
                .withStyle(isSteaming() ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY)));
        if (getBlockState().getValue(HeatPipeBlock.WINDOWED)) {
            tooltip.add(Component.literal("     ").append(Component.translatable("fissioncore.goggles.windowed")
                    .withStyle(ChatFormatting.GRAY)));
        }
        return true;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putDouble("Temperature", temperature);
        tag.putDouble("Throughput", lastThroughput);
        tag.putDouble("WaterCooling", lastWaterCooling);
        tag.putBoolean("Circulating", circulating);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
        if (tag.contains("Throughput")) lastThroughput = tag.getDouble("Throughput");
        if (tag.contains("WaterCooling")) lastWaterCooling = tag.getDouble("WaterCooling");
        if (tag.contains("Circulating")) circulating = tag.getBoolean("Circulating");
    }
}
