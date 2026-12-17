package com.createnewagepatch.pylon;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.ArrayList;
import java.util.Arrays;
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

/**
 * Block entity for {@link PylonForkBlock}: makes the crossarm's hanging insulators full power-line wire endpoints
 * (accepting wires to/from pylon tops, other forks, and power-line connectors) and forwards FE to the tower's base.
 */
public class PylonForkBlockEntity extends BlockEntity implements IHvEndpoint, IHaveGoggleInformation {
    /** Horizontal distance of each hanging insulator on the crossarm from the trunk axis (model x=-11 / 27 -> +/-19 px). */
    public static final double ARM_OFFSET = 19.0 / 16.0;
    /** Height of the copper wire clamp under the hanging insulators (model y=2.75..3.75 -> 3.25 px). */
    public static final double ATTACH_Y = 3.25 / 16.0;

    private final List<BlockPos> connections = new ArrayList<>();
    private final List<BlockPos> networkNodes = new ArrayList<>();
    private long seenTopology = -1;
    private int tickCounter;
    private boolean energized;
    private byte[] connectionDirs = new byte[0];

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

    public PylonForkBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.PYLON_FORK_BE.get(), pos, state);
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
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            for (BlockPos remote : connections) {
                PowerLineChunkLoader.registerWireSpan(level, worldPosition, remote);
            }
        }
    }

    @Override
    public boolean addConnection(BlockPos pos) {
        if (pos.equals(worldPosition) || connections.contains(pos)) return false;
        connections.add(pos.immutable());
        if (level != null && !level.isClientSide) {
            PowerLineChunkLoader.registerWireSpan(level, worldPosition, pos);
        }
        changed();
        return true;
    }

    @Override
    public boolean removeConnection(BlockPos pos) {
        boolean removed = connections.remove(pos);
        if (removed) {
            if (level != null && !level.isClientSide) {
                PowerLineChunkLoader.unregisterWireSpan(level, worldPosition, pos);
            }
            changed();
        }
        return removed;
    }

    @Override
    public int disconnectAll() {
        int n = connections.size();
        if (n == 0) return 0;
        for (BlockPos remote : new ArrayList<>(connections)) {
            if (level != null && !level.isClientSide) {
                PowerLineChunkLoader.unregisterWireSpan(level, worldPosition, remote);
            }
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
    public int getFlowDirection(BlockPos remote) {
        int idx = connections.indexOf(remote);
        if (idx >= 0 && idx < connectionDirs.length && connectionDirs[idx] != 0) return connectionDirs[idx];
        return 1;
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

    /** Periodically drops broken links and syncs live per-tick FE flow state (for hum & wire glow) to clients. */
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
        if (seenTopology != PylonNetwork.version() || tickCounter % 40 == 0) {
            seenTopology = PylonNetwork.version();
            networkNodes.clear();
            if (!connections.isEmpty()) {
                networkNodes.addAll(PylonNetwork.collectNetwork(level, List.of(worldPosition), null).nodePositions());
            }
        }
        long nowTick = level.getGameTime();
        boolean now = !connections.isEmpty() && PylonNetwork.isNetworkFlowing(level, networkNodes, nowTick);
        byte[] dirs = now ? PylonNetwork.computeFlowDirections(level, worldPosition, connections, nowTick) : new byte[0];
        if (now != energized || !Arrays.equals(dirs, connectionDirs)) {
            energized = now;
            connectionDirs = dirs;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** World positions of the two hanging insulator clamps (left, right) under the fork's crossarm tips. */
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
        return s.hasProperty(PylonForkBlock.FACING) ? s.getValue(PylonForkBlock.FACING) : Direction.NORTH;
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
        if (tag.contains("FlowDirs")) connectionDirs = tag.getByteArray("FlowDirs");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        tag.putBoolean("Energized", energized);
        tag.putByteArray("FlowDirs", connectionDirs);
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
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.pylon_fork.header").withStyle(ChatFormatting.WHITE)));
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
