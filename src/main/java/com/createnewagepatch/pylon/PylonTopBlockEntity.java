package com.createnewagepatch.pylon;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Stores the HV lines of a pylon top (bidirectional links to other tops or HV connectors) and forwards FE to its base. */
public class PylonTopBlockEntity extends BlockEntity implements IHvEndpoint, IHaveGoggleInformation {
    /** Horizontal distance of each insulator from the tower axis, in blocks. */
    public static final double ARM_OFFSET = 1.0;
    /** Height of the wire clamp under the insulators, relative to the block. */
    public static final double ATTACH_Y = 4.25 / 16.0;

    private final List<BlockPos> connections = new ArrayList<>();
    private int tickCounter;
    private boolean energized;
    /** Anti-flicker hysteresis: keep "energized" for this many ticks after the last tick with energy flow. */
    private static final int ENERGIZED_HOLD_TICKS = 40;
    private long lastFlowTick = Long.MIN_VALUE / 4;

    private final IEnergyStorage energyHandler = new IEnergyStorage() {
        @Nullable
        private IEnergyStorage base() {
            if (level == null) return null;
            PylonBaseBlockEntity b = PylonNetwork.baseOf(level, worldPosition);
            return b == null ? null : b.getEnergyHandler(null);
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            IEnergyStorage b = base();
            return b == null ? 0 : b.receiveEnergy(toReceive, simulate);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            IEnergyStorage b = base();
            return b == null ? 0 : b.extractEnergy(toExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            IEnergyStorage b = base();
            return b == null ? 0 : b.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return PylonBaseBlockEntity.CAPACITY;
        }

        @Override
        public boolean canExtract() {
            return base() != null;
        }

        @Override
        public boolean canReceive() {
            return base() != null;
        }
    };

    public PylonTopBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.PYLON_TOP_BE.get(), pos, state);
    }

    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        return energyHandler;
    }

    @Override
    public BlockPos getEndpointPos() {
        return worldPosition;
    }

    @Override
    public List<BlockPos> getConnections() {
        return Collections.unmodifiableList(connections);
    }

    @Override
    public boolean isConnectedTo(BlockPos pos) {
        return connections.contains(pos);
    }

    @Override
    public boolean addConnection(BlockPos pos) {
        if (pos.equals(worldPosition) || connections.contains(pos)) return false;
        connections.add(pos.immutable());
        changed();
        return true;
    }

    @Override
    public boolean removeConnection(BlockPos pos) {
        boolean removed = connections.remove(pos);
        if (removed) changed();
        return removed;
    }

    /** Removes all lines and the reverse links on any remote HV endpoint (top or connector). Returns the number of removed lines. */
    @Override
    public int disconnectAll() {
        int n = connections.size();
        if (n == 0) return 0;
        for (BlockPos remote : new ArrayList<>(connections)) {
            if (level != null && level.isLoaded(remote) && level.getBlockEntity(remote) instanceof IHvEndpoint other) {
                other.removeConnection(worldPosition);
            }
        }
        connections.clear();
        changed();
        return n;
    }

    @Override
    public boolean isEnergized() {
        return energized && !connections.isEmpty();
    }

    @Override
    public Vec3 getWireAnchor(Vec3 towards) {
        Vec3[] pts = insulatorPoints(worldPosition, getFacing());
        return pts[0].distanceToSqr(towards) <= pts[1].distanceToSqr(towards) ? pts[0] : pts[1];
    }

    private void changed() {
        setChanged();
        PylonNetwork.bump();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    /** Periodically drops broken links and syncs energized state (for hum sound & wire sparks) to clients. */
    public void serverTick() {
        if (level == null) return;
        tickCounter++;
        if (tickCounter % 40 == 0 && !connections.isEmpty()) {
            boolean any = false;
            for (BlockPos remote : new ArrayList<>(connections)) {
                if (!level.isLoaded(remote)) continue;
                if (!(level.getBlockEntity(remote) instanceof IHvEndpoint other) || !other.isConnectedTo(worldPosition)) {
                    connections.remove(remote);
                    any = true;
                }
            }
            if (any) changed();
        }
        // Sample flow every tick; stay energized for ENERGIZED_HOLD_TICKS after the last flow so minor FE jitter
        // never makes the hum / wire glow flicker. Turns off cleanly ~2 s after flow really stops.
        {
            boolean flowing = false;
            if (!connections.isEmpty()) {
                PylonBaseBlockEntity base = PylonNetwork.baseOf(level, worldPosition);
                if (base != null) {
                    flowing = base.isActivelyTransferring();
                } else {
                    flowing = PylonNetwork.isEndpointNetworkActive(level, worldPosition);
                }
            }
            long gameTime = level.getGameTime();
            if (flowing) lastFlowTick = gameTime;
            boolean now = !connections.isEmpty() && (flowing || gameTime - lastFlowTick <= ENERGIZED_HOLD_TICKS);
            if (now != energized) {
                energized = now;
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** World positions of the two insulator clamps (left, right) of a pylon top. */
    public static Vec3[] insulatorPoints(BlockPos pos, Direction facing) {
        Direction perp = facing.getClockWise();
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + ATTACH_Y;
        double cz = pos.getZ() + 0.5;
        return new Vec3[] {
                new Vec3(cx + perp.getStepX() * ARM_OFFSET, cy, cz + perp.getStepZ() * ARM_OFFSET),
                new Vec3(cx - perp.getStepX() * ARM_OFFSET, cy, cz - perp.getStepZ() * ARM_OFFSET)
        };
    }

    public Direction getFacing() {
        BlockState s = getBlockState();
        return s.hasProperty(PylonTopBlock.FACING) ? s.getValue(PylonTopBlock.FACING) : Direction.NORTH;
    }

    // ---------------------------------------------------------------- persistence / sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        long[] arr = new long[connections.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = connections.get(i).asLong();
        tag.putLongArray("Connections", arr);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        connections.clear();
        for (long l : tag.getLongArray("Connections")) {
            BlockPos p = BlockPos.of(l);
            if (!p.equals(worldPosition) && !connections.contains(p)) connections.add(p);
        }
        if (tag.contains("Energized")) energized = tag.getBoolean("Energized");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        tag.putBoolean("Energized", energized);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---------------------------------------------------------------- goggles

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.pylon_top.header").withStyle(ChatFormatting.WHITE)));
        PylonBaseBlockEntity base = null;
        int height = 1;
        if (level != null) {
            PylonNetwork.TowerInfo info = PylonNetwork.inspectTower(level, worldPosition);
            height = Math.max(1, info.height());
            if (!info.bases().isEmpty() && level.getBlockEntity(info.bases().get(0)) instanceof PylonBaseBlockEntity be) {
                base = be;
            }
        }
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.height", height));
        tooltip.add(Component.literal("    ").append(Component.translatable(base != null
                ? "createnewagepatch.goggles.pylon.base_linked" : "createnewagepatch.goggles.pylon.base_missing")
                .withStyle(base != null ? ChatFormatting.GREEN : ChatFormatting.RED)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.line_count", connections.size(), getMaxLines()));
        int shown = 0;
        for (BlockPos remote : connections) {
            if (shown++ >= 6) break;
            double d = Math.sqrt(remote.distSqr(worldPosition));
            tooltip.add(Component.literal("      ").append(Component.translatable("createnewagepatch.goggles.pylon.line_entry",
                    remote.getX(), remote.getY(), remote.getZ(), String.format(Locale.ROOT, "%.1f", d)).withStyle(ChatFormatting.DARK_GRAY)));
        }
        int net = base != null ? base.getNetworkThroughput() : 0;
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.network", PylonBaseBlockEntity.fmt(net)).withStyle(ChatFormatting.AQUA));
        return true;
    }
}
