package com.createnewagepatch.pylon;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.ArrayList;
import java.util.List;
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

/**
 * Block entity for {@link UndergroundCableBlock}.
 * <p>
 * Participates purely inside the power-line network ({@link IHvEnergyNode}) and NEVER exposes external
 * {@code Capabilities.EnergyStorage.BLOCK}, so it cannot connect directly to dynamos or standard FE blocks.
 */
public class UndergroundCableBlockEntity extends BlockEntity implements IHvEnergyNode, IHaveGoggleInformation {
    public static final int CAPACITY = 100_000;
    public static final int MAX_TRANSFER = 50_000;

    private int energy;
    private final List<BlockPos> networkNodes = new ArrayList<>();
    private long lastMovedGameTime = Long.MIN_VALUE / 4;
    private long seenTopology = -1;
    private int tickCounter;
    private int lastSyncHash;

    // synced to client
    private boolean energized;
    private int networkThroughput;
    private int networkNodeCount = 1;
    private int forcedChunkCount;

    public UndergroundCableBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.UNDERGROUND_CABLE_BE.get(), pos, state);
    }

    private void markMoved() {
        if (level != null) lastMovedGameTime = level.getGameTime();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            PowerLineChunkLoader.registerCable(level, worldPosition);
        }
    }

    public boolean isEnergized() {
        return energized;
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
        return 0;
    }

    @Override
    public int acceptFromNetwork(int amount) {
        int accepted = Math.min(Math.max(0, amount), CAPACITY - energy);
        if (accepted <= 0) return 0;
        energy += accepted;
        markMoved();
        setChanged();
        return accepted;
    }

    @Override
    public boolean flowedThisTick(long currentGameTime) {
        return currentGameTime - lastMovedGameTime <= 1L;
    }

    // ---------------------------------------------------------------- ticking & balancing

    public void serverTick() {
        if (level == null) return;
        tickCounter++;
        if (seenTopology != PylonNetwork.version()) refreshNetwork();
        balanceNetwork();

        // Pure live per-tick FE flow detection (zero timeouts or hysteresis)
        long nowTick = level.getGameTime();
        boolean nowEnergized = networkNodes.size() > 1 && PylonNetwork.isNetworkFlowing(level, networkNodes, nowTick);
        if (nowEnergized != energized) {
            energized = nowEnergized;
            BlockState state = getBlockState();
            if (state.hasProperty(UndergroundCableBlock.ENERGIZED) && state.getValue(UndergroundCableBlock.ENERGIZED) != energized) {
                level.setBlock(worldPosition, state.setValue(UndergroundCableBlock.ENERGIZED, energized), Block.UPDATE_CLIENTS);
            } else {
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
        }

        if (tickCounter % 20 == 0) {
            refreshNetwork();
            forcedChunkCount = PowerLineChunkLoader.getForcedChunkCount(level);
            int hash = Objects.hash(energy / 500, networkThroughput, networkNodeCount, forcedChunkCount, energized);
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
        PylonNetwork.NetworkSnapshot snap = PylonNetwork.collectNetworkFromCable(level, worldPosition);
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
                PylonBaseBlockEntity base = PylonNetwork.resolveBase(level, np);
                if (base != null && !out.contains(base)) out.add(base);
            } else if (level.getBlockEntity(np) instanceof IHvEnergyNode node && node != this && !out.contains(node)) {
                out.add(node);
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
            markMoved();
            setChanged();
        }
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
            energized = s.getBoolean("Energized");
            networkThroughput = s.getInt("Net");
            networkNodeCount = Math.max(1, s.getInt("Nodes"));
            forcedChunkCount = s.getInt("Chunks");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        CompoundTag s = new CompoundTag();
        s.putBoolean("Energized", energized);
        s.putInt("Net", networkThroughput);
        s.putInt("Nodes", networkNodeCount);
        s.putInt("Chunks", forcedChunkCount);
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
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.underground_cable.header").withStyle(ChatFormatting.WHITE)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.stored", PylonBaseBlockEntity.fmt(energy), PylonBaseBlockEntity.fmt(CAPACITY)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.network", PylonBaseBlockEntity.fmt(networkThroughput)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.underground_cable.chunks", forcedChunkCount));
        tooltip.add(PylonBaseBlockEntity.line(energized
                ? "createnewagepatch.goggles.underground_cable.status_active"
                : "createnewagepatch.goggles.underground_cable.status_idle")
                .withStyle(energized ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        CableCasing casing = getBlockState().hasProperty(UndergroundCableBlock.CASING)
                ? getBlockState().getValue(UndergroundCableBlock.CASING)
                : CableCasing.NONE;
        if (casing.isEncased()) {
            tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.casing.installed", casing.getDisplayName())
                    .withStyle(ChatFormatting.YELLOW));
            tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.casing.remove_hint")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return true;
    }
}
