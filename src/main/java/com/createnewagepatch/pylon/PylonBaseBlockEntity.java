package com.createnewagepatch.pylon;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Energy entry/exit point of a power pylon. Energy received here (from Create: New Age connectors, power line
 * connectors, generators, FE cables, ...) is balanced over the whole connected network (pylon bases and connectors,
 * including multi-top and forked towers) and pushed into adjacent FE receivers.
 */
public class PylonBaseBlockEntity extends BlockEntity implements IHvEnergyNode, IHaveGoggleInformation {
    public static final int CAPACITY = 100_000;
    public static final int MAX_TRANSFER = 50_000;
    /** A side that delivered energy recently is never pushed back into (stops generator/connector ping-pong). */
    private static final int INPUT_MEMORY_TICKS = 20;

    private int energy;
    private final long[] lastInputTick = new long[6];
    private final IEnergyStorage[] handlers = new IEnergyStorage[7];
    private long lastMovedGameTime = Long.MIN_VALUE / 4;

    private final List<BlockPos> networkNodes = new ArrayList<>();
    private long seenTopology = -1;
    private int tickCounter;
    private int inputAccum;
    private int outputAccum;
    private int lastSyncHash;

    // synced to the client for the goggles
    private int avgInput;
    private int avgOutput;
    private int networkThroughput;
    private int towerHeight = 1;
    private int lineCount;
    private int networkTowers = 1;
    private int topCount;
    private boolean topLinked;

    public PylonBaseBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.PYLON_BASE_BE.get(), pos, state);
        Arrays.fill(lastInputTick, Long.MIN_VALUE / 4);
    }

    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        int i = side == null ? 6 : side.get3DDataValue();
        if (handlers[i] == null) handlers[i] = new Handler(side);
        return handlers[i];
    }

    public int getEnergy() {
        return energy;
    }

    public int getNetworkThroughput() {
        return networkThroughput;
    }

    private void markMoved() {
        if (level != null) lastMovedGameTime = level.getGameTime();
    }

    @Override
    public boolean flowedThisTick(long currentGameTime) {
        return currentGameTime - lastMovedGameTime <= 1L;
    }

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

    int receive(int max, boolean simulate, @Nullable Direction side) {
        if (PylonNetwork.distributing || max <= 0) return 0;
        int accepted = Math.min(Math.min(max, MAX_TRANSFER), CAPACITY - energy);
        if (accepted <= 0) return 0;
        if (!simulate) {
            energy += accepted;
            inputAccum += accepted;
            markMoved();
            if (side != null && level != null) lastInputTick[side.get3DDataValue()] = level.getGameTime();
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
            markMoved();
            setChanged();
        }
        return extracted;
    }

    private final class Handler implements IEnergyStorage {
        @Nullable
        private final Direction side;

        Handler(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return 0;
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
            return false;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    }

    public void serverTick() {
        if (level == null) return;
        tickCounter++;
        // Keep the dynamic connector-junction flags in sync (also upgrades bases saved before v1.2.7).
        if (tickCounter == 1 || tickCounter % 20 == 0) PylonBaseBlock.refreshConnections(level, worldPosition);
        if (seenTopology != PylonNetwork.version()) refreshNetwork();
        distribute();
        if (tickCounter % 20 == 0) {
            avgInput = inputAccum / 20;
            avgOutput = outputAccum / 20;
            inputAccum = 0;
            outputAccum = 0;
            refreshNetwork();
            int hash = Objects.hash(energy / 250, avgInput, avgOutput, networkThroughput, towerHeight, lineCount, networkTowers, topCount, topLinked);
            if (hash != lastSyncHash) {
                lastSyncHash = hash;
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private void refreshNetwork() {
        if (level == null) return;
        seenTopology = PylonNetwork.version();
        networkNodes.clear();

        PylonNetwork.TowerInfo tower = PylonNetwork.inspectTower(level, worldPosition);
        towerHeight = Math.max(1, tower.height());
        topCount = tower.tops().size();
        topLinked = topCount > 0 || !tower.forks().isEmpty();

        int lines = 0;
        for (BlockPos tp : tower.tops()) {
            if (level.isLoaded(tp) && level.getBlockEntity(tp) instanceof PylonTopBlockEntity top) {
                lines += top.getConnections().size();
            }
        }
        for (BlockPos fp : tower.forks()) {
            if (level.isLoaded(fp) && level.getBlockEntity(fp) instanceof PylonForkBlockEntity fork) {
                lines += fork.getConnections().size();
            }
        }
        for (Direction d : Direction.values()) {
            BlockPos np = worldPosition.relative(d);
            if (level.isLoaded(np) && level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(worldPosition)) {
                lines += conn.getConnections().size();
            }
        }
        lineCount = lines;

        PylonNetwork.NetworkSnapshot snap = PylonNetwork.collectNetwork(level, List.of(), worldPosition);
        networkNodes.addAll(snap.nodePositions());
        if (!networkNodes.contains(worldPosition)) networkNodes.add(0, worldPosition);
        networkTowers = Math.max(1, networkNodes.size());

        int total = 0;
        for (BlockPos bp : networkNodes) {
            if (level.isLoaded(bp) && level.getBlockEntity(bp) instanceof IHvEnergyNode node) {
                total += node.getAvgOutput();
            }
        }
        networkThroughput = total;
    }

    private void distribute() {
        if (level == null) return;
        // Pylon Base relays and balances FE strictly within the power-line network
        // (fed via Power Line Connector + Wire, extracted via Power Line Transformer).
        balanceNetwork();
    }

    /** All energy nodes reachable from this base: over the wire network, directly attached connectors, plus touching towers. */
    private List<IHvEnergyNode> collectLinkedNodes() {
        List<IHvEnergyNode> out = new ArrayList<>();
        if (level == null) return out;
        for (BlockPos np : networkNodes) {
            if (np.equals(worldPosition) || !level.isLoaded(np)) continue;
            if (level.getBlockEntity(np) instanceof IHvEnergyNode node && node != this && !out.contains(node)) {
                out.add(node);
            }
        }
        for (Direction d : Direction.values()) {
            BlockPos np = worldPosition.relative(d);
            if (!level.isLoaded(np)) continue;
            BlockState ns = level.getBlockState(np);
            if (PylonNetwork.isPylon(ns)) {
                PylonBaseBlockEntity b = PylonNetwork.resolveBase(level, np);
                if (b != null && b != this && !out.contains(b)) out.add(b);
            } else if (level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(worldPosition)) {
                if (!out.contains(conn)) out.add(conn);
            } else if (level.getBlockEntity(np) instanceof PylonTransformerBlockEntity tr) {
                if (!out.contains(tr)) out.add(tr);
            }
        }
        for (Direction d : Direction.values()) {
            BlockPos np = worldPosition.relative(d);
            if (level.isLoaded(np) && level.getBlockEntity(np) instanceof UndergroundCableBlockEntity cable && !out.contains(cable)) {
                out.add(cable);
            }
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
            markMoved();
            setChanged();
        }
    }

    /** Receives FE delivered through the pylon network (sections, forks, tops, wires, connectors or touching pylons). */
    @Override
    public int acceptFromNetwork(int amount) {
        int accepted = Math.min(Math.max(0, amount), CAPACITY - energy);
        if (accepted <= 0) return 0;
        energy += accepted;
        inputAccum += accepted;
        markMoved();
        setChanged();
        return accepted;
    }

    private int pushToNeighbours(int max) {
        if (level == null) return 0;
        int sent = 0;
        long now = level.getGameTime();
        for (Direction d : Direction.values()) {
            if (sent >= max) break;
            if (now - lastInputTick[d.get3DDataValue()] < INPUT_MEMORY_TICKS) continue;
            BlockPos np = worldPosition.relative(d);
            if (!level.isLoaded(np) || PylonNetwork.isHvBlock(level.getBlockState(np))) continue;
            IEnergyStorage cap = level.getCapability(Capabilities.EnergyStorage.BLOCK, np, d.getOpposite());
            if (cap == null || !cap.canReceive()) continue;
            int accepted = cap.receiveEnergy(max - sent, false);
            if (accepted > 0) {
                sent += accepted;
                outputAccum += accepted;
            }
        }
        return sent;
    }

    // ---------------------------------------------------------------- persistence / sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = Math.max(0, Math.min(CAPACITY, tag.getInt("Energy")));
        if (tag.contains("Sync")) {
            CompoundTag s = tag.getCompound("Sync");
            avgInput = s.getInt("In");
            avgOutput = s.getInt("Out");
            networkThroughput = s.getInt("Net");
            towerHeight = Math.max(1, s.getInt("Height"));
            lineCount = s.getInt("Lines");
            networkTowers = Math.max(1, s.getInt("Towers"));
            topCount = s.getInt("Tops");
            topLinked = s.getBoolean("Linked");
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
        s.putInt("Height", towerHeight);
        s.putInt("Lines", lineCount);
        s.putInt("Towers", networkTowers);
        s.putInt("Tops", topCount);
        s.putBoolean("Linked", topLinked);
        tag.put("Sync", s);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---------------------------------------------------------------- goggles

    static String fmt(long v) {
        return String.format(Locale.ROOT, "%,d", v).replace(',', ' ');
    }

    static MutableComponent line(String key, Object... args) {
        return Component.literal("    ").append(Component.translatable(key, args).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.pylon_base.header").withStyle(ChatFormatting.WHITE)));
        int height = towerHeight;
        int tops = topCount;
        boolean linked = topLinked;
        if (level != null) {
            PylonNetwork.TowerInfo info = PylonNetwork.inspectTower(level, worldPosition);
            height = Math.max(1, info.height());
            tops = info.tops().size();
            linked = tops > 0 || !info.forks().isEmpty();
        }
        tooltip.add(line("createnewagepatch.goggles.pylon.height", height));
        if (linked && tops > 1) {
            tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.pylon.tops_linked", tops).withStyle(ChatFormatting.GREEN)));
        } else {
            tooltip.add(Component.literal("    ").append(Component.translatable(linked
                    ? "createnewagepatch.goggles.pylon.top_linked" : "createnewagepatch.goggles.pylon.top_missing")
                    .withStyle(linked ? ChatFormatting.GREEN : ChatFormatting.RED)));
        }
        tooltip.add(line("createnewagepatch.goggles.pylon.lines", lineCount, networkTowers));
        tooltip.add(line("createnewagepatch.goggles.pylon.stored", fmt(energy), fmt(CAPACITY)));
        tooltip.add(line("createnewagepatch.goggles.pylon.io", fmt(avgInput), fmt(avgOutput)));
        tooltip.add(line("createnewagepatch.goggles.pylon.network", fmt(networkThroughput)).withStyle(ChatFormatting.AQUA));
        return true;
    }
}
