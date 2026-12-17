package com.createnewagepatch.pylon;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * High-voltage connector block entity: acts as both an HV wire endpoint ({@link IHvEndpoint}) and an FE buffer node
 * ({@link IHvEnergyNode}). Exchanges FE bidirectionally with the block it is mounted on and balances with the whole
 * connected HV network (pylon bases and other HV connectors).
 */
public class HvConnectorBlockEntity extends BlockEntity implements IHvEndpoint, IHvEnergyNode, IHaveGoggleInformation {
    public static final int CAPACITY = PylonBaseBlockEntity.CAPACITY;
    public static final int MAX_TRANSFER = PylonBaseBlockEntity.MAX_TRANSFER;
    private static final int INPUT_MEMORY_TICKS = 20;
    /** Distance from block center along FACING to the copper wire clamp tip. */
    private static final double TIP_OFFSET = 6.25 / 16.0;

    private int energy;
    private long lastInputTick = Long.MIN_VALUE / 4;
    private final List<BlockPos> connections = new ArrayList<>();
    private final List<BlockPos> networkNodes = new ArrayList<>();
    private long seenTopology = -1;
    private int tickCounter;
    private int inputAccum;
    private int outputAccum;
    private int lastSyncHash;

    // synced for goggles
    private int avgInput;
    private int avgOutput;
    private int networkThroughput;
    private int networkNodeCount = 1;
    private boolean energized;
    /** Anti-flicker hysteresis: keep "energized" for this many ticks after the last tick with energy flow. */
    private static final int ENERGIZED_HOLD_TICKS = 40;
    private long lastFlowTick = Long.MIN_VALUE / 4;

    private final IEnergyStorage energyHandler = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return receive(toReceive, simulate);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return extract(toExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return CAPACITY;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    };

    public HvConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.HV_CONNECTOR_BE.get(), pos, state);
    }

    public Direction getFacing() {
        BlockState s = getBlockState();
        return s.hasProperty(HvConnectorBlock.FACING) ? s.getValue(HvConnectorBlock.FACING) : Direction.UP;
    }

    /** Block position this connector is mounted onto. */
    public BlockPos getAttachedPos() {
        return worldPosition.relative(getFacing().getOpposite());
    }

    @Nullable
    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        if (side == null || side == getFacing().getOpposite()) return energyHandler;
        return energyHandler;
    }

    int receive(int max, boolean simulate) {
        if (PylonNetwork.distributing || max <= 0) return 0;
        int accepted = Math.min(Math.min(max, MAX_TRANSFER), CAPACITY - energy);
        if (accepted <= 0) return 0;
        if (!simulate) {
            energy += accepted;
            inputAccum += accepted;
            if (level != null) lastInputTick = level.getGameTime();
            setChanged();
        }
        return accepted;
    }

    int extract(int max, boolean simulate) {
        if (PylonNetwork.distributing || max <= 0) return 0;
        int extracted = Math.min(Math.min(max, MAX_TRANSFER), energy);
        if (extracted > 0 && !simulate) {
            energy -= extracted;
            outputAccum += extracted;
            setChanged();
        }
        return extracted;
    }

    // ---------------------------------------------------------------- IHvEndpoint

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
        linksChanged();
        return true;
    }

    @Override
    public boolean removeConnection(BlockPos pos) {
        boolean removed = connections.remove(pos);
        if (removed) linksChanged();
        return removed;
    }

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
        linksChanged();
        return n;
    }

    public boolean isActivelyTransferring() {
        return avgInput > 0 || avgOutput > 0 || networkThroughput > 0 || inputAccum > 0 || outputAccum > 0;
    }

    @Override
    public boolean isEnergized() {
        return energized && !connections.isEmpty();
    }

    @Override
    public Vec3 getWireAnchor(Vec3 towards) {
        Direction f = getFacing();
        return new Vec3(
                worldPosition.getX() + 0.5 + f.getStepX() * TIP_OFFSET,
                worldPosition.getY() + 0.5 + f.getStepY() * TIP_OFFSET,
                worldPosition.getZ() + 0.5 + f.getStepZ() * TIP_OFFSET);
    }

    private void linksChanged() {
        setChanged();
        PylonNetwork.bump();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    // ---------------------------------------------------------------- IHvEnergyNode

    @Override
    public BlockPos getNodePos() {
        return worldPosition;
    }

    @Override
    public int getBufferedEnergy() {
        return energy;
    }

    @Override
    public int getBufferCapacity() {
        return CAPACITY;
    }

    @Override
    public int getAvgOutput() {
        return avgOutput;
    }

    @Override
    public int acceptFromNetwork(int amount) {
        int accepted = Math.min(Math.max(0, amount), CAPACITY - energy);
        if (accepted <= 0) return 0;
        energy += accepted;
        inputAccum += accepted;
        setChanged();
        return accepted;
    }

    // ---------------------------------------------------------------- tick / transfer

    public void serverTick() {
        if (level == null) return;
        tickCounter++;
        if (tickCounter % 40 == 0 && !connections.isEmpty()) pruneBrokenLinks();
        if (seenTopology != PylonNetwork.version() || tickCounter % 20 == 0) refreshNetwork();
        distribute();
        {
            boolean flowing = !connections.isEmpty() && isActivelyTransferring();
            long gameTime = level.getGameTime();
            if (flowing) lastFlowTick = gameTime;
            boolean now = !connections.isEmpty() && (flowing || gameTime - lastFlowTick <= ENERGIZED_HOLD_TICKS);
            if (now != energized) {
                energized = now;
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        if (tickCounter % 20 == 0) {
            avgInput = inputAccum / 20;
            avgOutput = outputAccum / 20;
            inputAccum = 0;
            outputAccum = 0;
            int hash = Objects.hash(energy / 250, avgInput, avgOutput, networkThroughput, networkNodeCount, connections.size(), energized);
            if (hash != lastSyncHash) {
                lastSyncHash = hash;
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private void pruneBrokenLinks() {
        if (level == null) return;
        boolean any = false;
        for (BlockPos remote : new ArrayList<>(connections)) {
            if (!level.isLoaded(remote)) continue;
            if (!(level.getBlockEntity(remote) instanceof IHvEndpoint other) || !other.isConnectedTo(worldPosition)) {
                connections.remove(remote);
                any = true;
            }
        }
        if (any) linksChanged();
    }

    private void refreshNetwork() {
        if (level == null) return;
        seenTopology = PylonNetwork.version();
        networkNodes.clear();
        PylonNetwork.NetworkSnapshot snap = PylonNetwork.collectNetwork(level, List.of(worldPosition), null);
        networkNodes.addAll(snap.nodePositions());
        if (!networkNodes.contains(worldPosition)) networkNodes.add(0, worldPosition);
        networkNodeCount = Math.max(1, networkNodes.size());
        int total = 0;
        for (BlockPos np : networkNodes) {
            if (level.isLoaded(np) && level.getBlockEntity(np) instanceof IHvEnergyNode node) {
                total += node.getAvgOutput();
            }
        }
        networkThroughput = total;
    }

    private void distribute() {
        if (level == null) return;
        // 1) Push buffered FE into the attached external FE block (battery, machine, cable), respecting input memory.
        int budget = Math.min(energy, MAX_TRANSFER);
        if (budget > 0 && level.getGameTime() - lastInputTick >= INPUT_MEMORY_TICKS) {
            BlockPos attached = getAttachedPos();
            if (level.isLoaded(attached) && !PylonNetwork.isHvBlock(level.getBlockState(attached))) {
                PylonNetwork.distributing = true;
                int sent = 0;
                try {
                    IEnergyStorage cap = level.getCapability(Capabilities.EnergyStorage.BLOCK, attached, getFacing());
                    if (cap != null && cap.canReceive()) {
                        sent = cap.receiveEnergy(budget, false);
                    }
                } finally {
                    PylonNetwork.distributing = false;
                }
                if (sent > 0) {
                    energy -= Math.min(sent, energy);
                    outputAccum += sent;
                    setChanged();
                }
            }
        }
        // 2) Balance FE across all connected HV nodes (pylon bases + other HV connectors + directly attached pylon base).
        balanceNetwork();
    }

    private List<IHvEnergyNode> collectLinkedNodes() {
        List<IHvEnergyNode> out = new ArrayList<>();
        if (level == null) return out;
        for (BlockPos np : networkNodes) {
            if (np.equals(worldPosition) || !level.isLoaded(np)) continue;
            if (level.getBlockEntity(np) instanceof IHvEnergyNode node && node != this && !out.contains(node)) {
                out.add(node);
            }
        }
        BlockPos attached = getAttachedPos();
        if (level.isLoaded(attached) && PylonNetwork.isPylon(level.getBlockState(attached))) {
            PylonBaseBlockEntity base = PylonNetwork.resolveBase(level, attached);
            if (base != null && !out.contains(base)) out.add(base);
        }
        return out;
    }

    private void balanceNetwork() {
        if (level == null || energy <= 0) return;
        List<IHvEnergyNode> peers = collectLinkedNodes();
        if (peers.isEmpty()) return;
        long sum = energy;
        for (IHvEnergyNode p : peers) sum += p.getBufferedEnergy();
        int avg = (int) (sum / (peers.size() + 1));
        int budget = Math.min(MAX_TRANSFER, energy - avg);
        if (budget <= 0) return;
        int sent = 0;
        int n = peers.size();
        int start = Math.floorMod(tickCounter, n);
        for (int k = 0; k < n && sent < budget; k++) {
            IHvEnergyNode p = peers.get((start + k) % n);
            int want = Math.min(budget - sent, avg - p.getBufferedEnergy());
            if (want <= 0) continue;
            int accepted = p.acceptFromNetwork(want);
            if (accepted > 0) {
                sent += accepted;
                energy -= accepted;
            }
        }
        if (sent > 0) {
            outputAccum += sent;
            setChanged();
        }
    }

    // ---------------------------------------------------------------- persistence / sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy);
        long[] arr = new long[connections.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = connections.get(i).asLong();
        tag.putLongArray("Connections", arr);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = Math.max(0, Math.min(CAPACITY, tag.getInt("Energy")));
        connections.clear();
        for (long l : tag.getLongArray("Connections")) {
            BlockPos p = BlockPos.of(l);
            if (!p.equals(worldPosition) && !connections.contains(p)) connections.add(p);
        }
        if (tag.contains("Sync")) {
            CompoundTag s = tag.getCompound("Sync");
            avgInput = s.getInt("In");
            avgOutput = s.getInt("Out");
            networkThroughput = s.getInt("Net");
            networkNodeCount = Math.max(1, s.getInt("Nodes"));
            energized = s.getBoolean("Energized");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        CompoundTag s = new CompoundTag();
        s.putInt("In", avgInput);
        s.putInt("Out", avgOutput);
        s.putInt("Net", networkThroughput);
        s.putInt("Nodes", networkNodeCount);
        s.putBoolean("Energized", energized);
        tag.put("Sync", s);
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
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.hv_connector.header").withStyle(ChatFormatting.WHITE)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.line_count", connections.size(), getMaxLines()));
        int shown = 0;
        for (BlockPos remote : connections) {
            if (shown++ >= 4) break;
            double d = Math.sqrt(remote.distSqr(worldPosition));
            tooltip.add(Component.literal("      ").append(Component.translatable("createnewagepatch.goggles.pylon.line_entry",
                    remote.getX(), remote.getY(), remote.getZ(), String.format(Locale.ROOT, "%.1f", d)).withStyle(ChatFormatting.DARK_GRAY)));
        }
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.hv_connector.nodes", networkNodeCount));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.stored", PylonBaseBlockEntity.fmt(energy), PylonBaseBlockEntity.fmt(CAPACITY)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.io", PylonBaseBlockEntity.fmt(avgInput), PylonBaseBlockEntity.fmt(avgOutput)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.network", PylonBaseBlockEntity.fmt(networkThroughput)).withStyle(ChatFormatting.AQUA));
        return true;
    }
}
