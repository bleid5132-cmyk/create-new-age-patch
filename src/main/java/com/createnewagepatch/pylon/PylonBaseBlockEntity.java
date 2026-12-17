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
 * Energy entry/exit point of a power pylon. Energy received here (from Create: New Age connectors, generators,
 * FE cables, ...) is distributed over the whole HV network and pushed into FE receivers next to every linked base.
 */
public class PylonBaseBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 100_000;
    public static final int MAX_TRANSFER = 50_000;
    /** A side that delivered energy recently is never pushed back into (stops generator/connector ping-pong). */
    private static final int INPUT_MEMORY_TICKS = 20;

    private int energy;
    private final long[] lastInputTick = new long[6];
    private final IEnergyStorage[] handlers = new IEnergyStorage[7];

    private final List<BlockPos> networkBases = new ArrayList<>();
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
            return receive(toReceive, simulate, side);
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
    }

    public void serverTick() {
        if (level == null) return;
        tickCounter++;
        if (seenTopology != PylonNetwork.version() || tickCounter % 20 == 0) refreshNetwork();
        distribute();
        if (tickCounter % 20 == 0) {
            avgInput = inputAccum / 20;
            avgOutput = outputAccum / 20;
            inputAccum = 0;
            outputAccum = 0;
            int hash = Objects.hash(energy / 250, avgInput, avgOutput, networkThroughput, towerHeight, lineCount, networkTowers, topLinked);
            if (hash != lastSyncHash) {
                lastSyncHash = hash;
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private void refreshNetwork() {
        if (level == null) return;
        seenTopology = PylonNetwork.version();
        networkBases.clear();
        BlockPos topPos = PylonNetwork.findTopAbove(level, worldPosition);
        int sections = PylonNetwork.countSectionsAbove(level, worldPosition);
        towerHeight = 1 + sections + (topPos != null ? 1 : 0);
        topLinked = topPos != null;
        lineCount = 0;
        networkTowers = 1;
        if (topPos != null && level.getBlockEntity(topPos) instanceof PylonTopBlockEntity top) {
            lineCount = top.getConnections().size();
            List<PylonTopBlockEntity> tops = PylonNetwork.collectTops(level, top);
            networkTowers = tops.size();
            for (PylonTopBlockEntity t : tops) {
                BlockPos b = PylonNetwork.findBaseBelow(level, t.getBlockPos());
                if (b != null && !networkBases.contains(b)) networkBases.add(b);
            }
        }
        if (!networkBases.contains(worldPosition)) networkBases.add(0, worldPosition);
        int total = 0;
        for (BlockPos bp : networkBases) {
            if (level.isLoaded(bp) && level.getBlockEntity(bp) instanceof PylonBaseBlockEntity b) total += b.avgOutput;
        }
        networkThroughput = total;
    }

    /**
     * v1.2.1: real energy flow through the HV network.
     * 1) This base pushes its own buffered FE into adjacent non-pylon FE receivers (input sides remembered).
     * 2) Energy is moved along base -> sections -> top -> HV wire -> top -> sections -> base into the buffers of
     *    connected network bases (and into other towers touching this base directly), from fuller bases to
     *    emptier ones, so every base really holds the energy and can push it out or be extracted from.
     */
    private void distribute() {
        if (level == null) return;
        int budget = Math.min(energy, MAX_TRANSFER);
        if (budget > 0) {
            PylonNetwork.distributing = true;
            int sent;
            try {
                sent = pushToNeighbours(budget);
            } finally {
                PylonNetwork.distributing = false;
            }
            if (sent > 0) {
                energy -= Math.min(sent, energy);
                setChanged();
            }
        }
        balanceNetwork();
    }

    /** Bases reachable from this base: over the HV wire network, plus other towers touching this base directly. */
    private List<PylonBaseBlockEntity> collectLinkedBases() {
        List<PylonBaseBlockEntity> out = new ArrayList<>();
        if (level == null) return out;
        for (BlockPos bp : networkBases) {
            if (bp.equals(worldPosition) || !level.isLoaded(bp)) continue;
            if (level.getBlockEntity(bp) instanceof PylonBaseBlockEntity b && b != this && !out.contains(b)) out.add(b);
        }
        for (Direction d : Direction.values()) {
            BlockPos np = worldPosition.relative(d);
            if (!level.isLoaded(np) || !PylonNetwork.isPylon(level.getBlockState(np))) continue;
            PylonBaseBlockEntity b = PylonNetwork.resolveBase(level, np);
            if (b != null && b != this && !out.contains(b)) out.add(b);
        }
        return out;
    }

    /**
     * Moves FE from this base into linked bases that hold less, equalising the buffers. Only a base fuller than the
     * group average sends, and it never sends more than its surplus over the average, so energy never ping-pongs
     * and is strictly conserved. Limited to MAX_TRANSFER FE/t per sending base.
     */
    private void balanceNetwork() {
        if (level == null || energy <= 0) return;
        List<PylonBaseBlockEntity> peers = collectLinkedBases();
        if (peers.isEmpty()) return;
        long sum = energy;
        for (PylonBaseBlockEntity p : peers) sum += p.energy;
        int avg = (int) (sum / (peers.size() + 1));
        int budget = Math.min(MAX_TRANSFER, energy - avg);
        if (budget <= 0) return;
        int sent = 0;
        int n = peers.size();
        int start = Math.floorMod(tickCounter, n);
        for (int k = 0; k < n && sent < budget; k++) {
            PylonBaseBlockEntity p = peers.get((start + k) % n);
            int want = Math.min(budget - sent, avg - p.energy);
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

    /** Receives FE delivered through the pylon network (sections, tops, HV wires or a touching pylon). */
    int acceptFromNetwork(int amount) {
        int accepted = Math.min(Math.max(0, amount), CAPACITY - energy);
        if (accepted <= 0) return 0;
        energy += accepted;
        inputAccum += accepted;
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
            if (!level.isLoaded(np) || PylonNetwork.isPylon(level.getBlockState(np))) continue;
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
            towerHeight = s.getInt("Height");
            lineCount = s.getInt("Lines");
            networkTowers = s.getInt("Towers");
            topLinked = s.getBoolean("Top");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Energy", energy);
        CompoundTag s = new CompoundTag();
        s.putInt("In", avgInput);
        s.putInt("Out", avgOutput);
        s.putInt("Net", networkThroughput);
        s.putInt("Height", towerHeight);
        s.putInt("Lines", lineCount);
        s.putInt("Towers", networkTowers);
        s.putBoolean("Top", topLinked);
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
        boolean linked = topLinked;
        if (level != null) {
            BlockPos topPos = PylonNetwork.findTopAbove(level, worldPosition);
            linked = topPos != null;
            height = 1 + PylonNetwork.countSectionsAbove(level, worldPosition) + (linked ? 1 : 0);
        }
        tooltip.add(line("createnewagepatch.goggles.pylon.height", height));
        tooltip.add(Component.literal("    ").append(Component.translatable(linked
                ? "createnewagepatch.goggles.pylon.top_linked" : "createnewagepatch.goggles.pylon.top_missing")
                .withStyle(linked ? ChatFormatting.GREEN : ChatFormatting.RED)));
        tooltip.add(line("createnewagepatch.goggles.pylon.lines", lineCount, networkTowers));
        tooltip.add(line("createnewagepatch.goggles.pylon.stored", fmt(energy), fmt(CAPACITY)));
        tooltip.add(line("createnewagepatch.goggles.pylon.io", fmt(avgInput), fmt(avgOutput)));
        tooltip.add(line("createnewagepatch.goggles.pylon.network", fmt(networkThroughput)).withStyle(ChatFormatting.AQUA));
        return true;
    }
}
