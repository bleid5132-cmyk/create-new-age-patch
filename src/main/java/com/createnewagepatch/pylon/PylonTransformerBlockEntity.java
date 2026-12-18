package com.createnewagepatch.pylon;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.lang.reflect.Method;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.antarcticgardens.cna.content.electricity.connector.AbstractElectricalConnector;
import org.antarcticgardens.cna.content.electricity.network.ElectricalNetwork;
import org.antarcticgardens.cna.content.electricity.wire.WireType;

/**
 * Power Line Transformer block entity:
 * <ul>
 *   <li>Receives FE strictly from the power-line network (wires attached to its top bushing, or adjacent
 *       Underground Power Line Cables / Power Line Connectors / Pylon Bases).</li>
 *   <li>Outputs standard FE on its horizontal faces and bottom face to external Create: New Age blocks
 *       AND directly through attached Create: New Age wires (copper, overcharged iron/gold/diamond)
 *       without needing a separate Create: New Age electrical connector.</li>
 *   <li>Tracks live per-tick FE flow with zero timeouts so connected wires glow and hum continuously while
 *       power is flowing and stop immediately when idle.</li>
 * </ul>
 */
public class PylonTransformerBlockEntity extends AbstractElectricalConnector implements IHvEndpoint, IHvEnergyNode, IHaveGoggleInformation {
    public static final int CAPACITY = 100_000;
    public static final int MAX_TRANSFER = 50_000;

    private int energy;
    private final List<BlockPos> connections = new ArrayList<>();
    private final List<BlockPos> networkNodes = new ArrayList<>();
    private final IEnergyStorage outputHandler = new OutputHandler();
    private long lastMovedGameTime = Long.MIN_VALUE / 4;
    private long lastExternalOutTick = Long.MIN_VALUE / 4;

    private long seenTopology = -1;
    private int tickCounter;
    private int inputAccum;
    private int outputAccum;
    private int lastSyncHash;

    // synced to client
    private int avgInput;
    private int avgOutput;
    private int networkThroughput;
    private int networkNodeCount = 1;
    private boolean energized;
    private byte[] connectionDirs = new byte[0];

    public PylonTransformerBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.PYLON_TRANSFORMER_BE.get(), pos, state);
    }

    // ---------------------------------------------------------------- AbstractElectricalConnector (CNA wires)

    @Override
    public Direction getFacing() {
        return Direction.UP;
    }

    /**
     * Points to self with facing UP where {@link #getEnergyHandler(Direction)} returns {@code null},
     * so CNA's {@code ElectricalNetwork.updateConsumersAndSources()} safely skips {@code ElectricalConnectorBlock.MODE}
     * while still keeping this transformer as a full network node that pushes FE into {@link #network}.
     */
    @Override
    public BlockPos getSupportingBlockPos() {
        return worldPosition;
    }

    /** Block-local attachment point for Create: New Age wires on the top bushing. */
    @Override
    public Vec3 getConnectionPoint() {
        return new Vec3(0.5, 15.0 / 16.0, 0.5);
    }

    @Override
    public void connect(AbstractElectricalConnector other, WireType wireType) {
        if (this.network == null) setNetwork(new ElectricalNetwork(this));
        if (other.getNetwork() == null) other.setNetwork(new ElectricalNetwork(other));
        super.connect(other, wireType);
    }

    @Override
    public void remove(Level level) {
        if (this.network == null && !level.isClientSide) {
            setNetwork(new ElectricalNetwork(this));
        }
        super.remove(level);
    }

    // ---------------------------------------------------------------- FE output capability

    /** Exposes extract-only standard FE on horizontal faces and bottom; top face is the power-line bushing. */
    @Nullable
    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        if (side == Direction.UP) return null;
        return outputHandler;
    }

    private void markMoved() {
        if (level != null) lastMovedGameTime = level.getGameTime();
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
    public boolean flowedThisTick(long currentGameTime) {
        return currentGameTime - lastMovedGameTime <= 1L;
    }

    @Override
    public boolean isConsumingThisTick(long currentGameTime) {
        return currentGameTime - lastExternalOutTick <= 1L;
    }

    @Override
    public int getFlowDirection(BlockPos remote) {
        int idx = connections.indexOf(remote);
        if (idx >= 0 && idx < connectionDirs.length && connectionDirs[idx] != 0) return connectionDirs[idx];
        return 1;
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
        if (pos.equals(worldPosition) || connections.contains(pos) || connections.size() >= getMaxLines()) return false;
        connections.add(pos.immutable());
        if (level != null && !level.isClientSide) {
            PowerLineChunkLoader.registerWireSpan(level, worldPosition, pos);
        }
        linksChanged();
        return true;
    }

    @Override
    public boolean removeConnection(BlockPos pos) {
        if (!connections.remove(pos)) return false;
        if (level != null && !level.isClientSide) {
            PowerLineChunkLoader.unregisterWireSpan(level, worldPosition, pos);
        }
        linksChanged();
        return true;
    }

    @Override
    public int disconnectAll() {
        int n = connections.size();
        if (n == 0) return 0;
        List<BlockPos> copy = new ArrayList<>(connections);
        connections.clear();
        if (level != null && !level.isClientSide) {
            for (BlockPos remote : copy) {
                PowerLineChunkLoader.unregisterWireSpan(level, worldPosition, remote);
                if (level.isLoaded(remote) && level.getBlockEntity(remote) instanceof IHvEndpoint other) {
                    other.removeConnection(worldPosition);
                }
            }
        }
        linksChanged();
        return n;
    }

    private void linksChanged() {
        PylonNetwork.bump();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** World-space anchor point at the top copper wire clamp of the transformer bushing. */
    @Override
    public Vec3 getWireAnchor(Vec3 towards) {
        return new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 15.4 / 16.0, worldPosition.getZ() + 0.5);
    }

    @Override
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
        return avgOutput;
    }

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

    private int extractExternal(int max, boolean simulate) {
        if (PylonNetwork.distributing || max <= 0) return 0;
        int extracted = Math.min(Math.min(max, MAX_TRANSFER), energy);
        if (extracted > 0 && !simulate) {
            energy -= extracted;
            outputAccum += extracted;
            markMoved();
            if (level != null) lastExternalOutTick = level.getGameTime();
            setChanged();
        }
        return extracted;
    }

    private final class OutputHandler implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return extractExternal(toExtract, simulate);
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
            return false;
        }
    }

    // ---------------------------------------------------------------- ticking & distribution

    @Override
    public void serverTick() {
        if (level == null) return;
        super.serverTick();
        tickCounter++;
        if (seenTopology != PylonNetwork.version()) refreshNetwork();
        if (tickCounter % 40 == 0 && !connections.isEmpty()) pruneBrokenLinks();
        distribute();

        // Live per-tick energized check (zero timers or timeouts)
        long nowTick = level.getGameTime();
        boolean hasLink = !connections.isEmpty() || networkNodes.size() > 1 || !getConnectorPositions().isEmpty();
        boolean nowEnergized = hasLink && PylonNetwork.isNetworkFlowing(level, networkNodes, nowTick);
        byte[] dirs = (nowEnergized && !connections.isEmpty())
                ? PylonNetwork.computeFlowDirections(level, worldPosition, connections, nowTick)
                : new byte[0];
        if (nowEnergized != energized || !Arrays.equals(dirs, connectionDirs)) {
            energized = nowEnergized;
            connectionDirs = dirs;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        if (tickCounter % 20 == 0) {
            avgInput = inputAccum / 20;
            avgOutput = outputAccum / 20;
            inputAccum = 0;
            outputAccum = 0;
            refreshNetwork();
            int hash = Objects.hash(energy / 250, avgInput, avgOutput, networkThroughput, networkNodeCount, energized, connections.size(), getConnectorPositions().size());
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
                PowerLineChunkLoader.unregisterWireSpan(level, worldPosition, remote);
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
        // 1) Push buffered FE directly through attached Create: New Age wires (copper / overcharged iron, gold, diamond).
        if (this.network != null && !getConnectorPositions().isEmpty() && energy > 0) {
            int cnaBudget = Math.min(energy, MAX_TRANSFER);
            long sentCna = pushToCnaWireNetwork(this.network, this, cnaBudget);
            if (sentCna > 0) {
                int s = (int) Math.min(sentCna, energy);
                energy -= s;
                outputAccum += s;
                markMoved();
                lastExternalOutTick = level.getGameTime();
                setChanged();
            }
        }

        // 2) Push buffered FE out to adjacent external (non-power-line) FE receivers on horizontal & bottom faces.
        int budget = Math.min(energy, MAX_TRANSFER);
        if (budget > 0) {
            PylonNetwork.distributing = true;
            int sent;
            try {
                sent = pushToExternalNeighbours(budget);
            } finally {
                PylonNetwork.distributing = false;
            }
            if (sent > 0) {
                energy -= Math.min(sent, energy);
                outputAccum += sent;
                markMoved();
                lastExternalOutTick = level.getGameTime();
                setChanged();
            }
        }

        // 3) Balance remaining FE across linked power-line nodes (supports chained transformers & cables).
        balanceNetwork();
    }


    // Cached reflection handles for CNA's jar-in-jarred ESL transaction API
    private static volatile boolean cnaBridgeInit;
    private static Method mStackGet;
    private static Method mOpenOuter;
    private static Method mNetInsert;
    private static Method mTxCommit;
    private static Method mTxClose;

    private static void initCnaBridge() {
        if (cnaBridgeInit) return;
        synchronized (PylonTransformerBlockEntity.class) {
            if (cnaBridgeInit) return;
            try {
                Class<?> stackCls = Class.forName("org.antarcticgardens.esl.transaction.TransactionStack");
                Class<?> txCls = Class.forName("org.antarcticgardens.esl.transaction.Transaction");
                Class<?> txCtxCls = Class.forName("org.antarcticgardens.esl.transaction.TransactionContext");
                mStackGet = stackCls.getMethod("get");
                mOpenOuter = stackCls.getMethod("openOuter");
                mNetInsert = ElectricalNetwork.class.getMethod("insert", AbstractElectricalConnector.class, long.class, txCtxCls);
                mTxCommit = txCls.getMethod("commit");
                mTxClose = txCls.getMethod("close");
            } catch (Throwable ignored) {
                mStackGet = null;
            }
            cnaBridgeInit = true;
        }
    }

    private static long pushToCnaWireNetwork(ElectricalNetwork net, AbstractElectricalConnector source, long amount) {
        initCnaBridge();
        if (mStackGet == null || mOpenOuter == null || mNetInsert == null || mTxCommit == null || mTxClose == null) {
            return 0L;
        }
        PylonNetwork.distributing = true;
        Object tx = null;
        try {
            Object stack = mStackGet.invoke(null);
            tx = mOpenOuter.invoke(stack);
            long inserted = (Long) mNetInsert.invoke(net, source, amount, tx);
            if (inserted > 0L) {
                mTxCommit.invoke(tx);
            }
            return inserted;
        } catch (Throwable ignored) {
            return 0L;
        } finally {
            if (tx != null) {
                try {
                    mTxClose.invoke(tx);
                } catch (Throwable ignored) {}
            }
            PylonNetwork.distributing = false;
        }
    }

    private int pushToExternalNeighbours(int max) {
        if (level == null) return 0;
        int sent = 0;
        for (Direction d : Direction.values()) {
            if (d == Direction.UP) continue;
            if (sent >= max) break;
            BlockPos np = worldPosition.relative(d);
            if (!level.isLoaded(np)) continue;
            if (PylonNetwork.isHvBlock(level.getBlockState(np))) continue;
            IEnergyStorage cap = level.getCapability(Capabilities.EnergyStorage.BLOCK, np, d.getOpposite());
            if (cap == null || !cap.canReceive()) continue;
            int pushed = cap.receiveEnergy(max - sent, false);
            if (pushed > 0) sent += pushed;
        }
        return sent;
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
                PylonBaseBlockEntity b = PylonNetwork.resolveBase(level, np);
                if (b != null && !out.contains(b)) out.add(b);
            } else if (level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(worldPosition)) {
                if (!out.contains(conn)) out.add(conn);
            } else if (level.getBlockEntity(np) instanceof PylonTransformerBlockEntity other && other != this) {
                if (!out.contains(other)) out.add(other);
            } else if (level.getBlockEntity(np) instanceof UndergroundCableBlockEntity cable) {
                if (!out.contains(cable)) out.add(cable);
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

    // ---------------------------------------------------------------- persistence / sync (SmartBlockEntity)

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("Energy", energy);
        long[] arr = new long[connections.size()];
        for (int i = 0; i < connections.size(); i++) arr[i] = connections.get(i).asLong();
        tag.putLongArray("Connections", arr);
        // FlowDirs must reach the client on EVERY update path: SmartBlockEntity#getUpdateTag (used for chunk sync and
        // ClientboundBlockEntityDataPacket) serializes via saveAdditional -> write(..., clientPacket=false).
        // Without this the client kept an empty FlowDirs array and fell back to +1, so wires drawn by the transformer
        // (when its packed position is smaller than the remote endpoint's) animated outward from the transformer.
        tag.putByteArray("FlowDirs", connectionDirs);
        if (clientPacket) {
            CompoundTag s = new CompoundTag();
            s.putInt("In", avgInput);
            s.putInt("Out", avgOutput);
            s.putInt("Net", networkThroughput);
            s.putInt("Nodes", networkNodeCount);
            s.putBoolean("Energized", energized);
            s.putByteArray("FlowDirs", connectionDirs);
            tag.put("Sync", s);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        energy = Math.max(0, Math.min(CAPACITY, tag.getInt("Energy")));
        connections.clear();
        for (long l : tag.getLongArray("Connections")) connections.add(BlockPos.of(l));
        if (tag.contains("FlowDirs")) connectionDirs = tag.getByteArray("FlowDirs");
        if (tag.contains("Sync")) {
            CompoundTag s = tag.getCompound("Sync");
            avgInput = s.getInt("In");
            avgOutput = s.getInt("Out");
            networkThroughput = s.getInt("Net");
            networkNodeCount = Math.max(1, s.getInt("Nodes"));
            energized = s.getBoolean("Energized");
            connectionDirs = s.getByteArray("FlowDirs");
        }
    }

    // ---------------------------------------------------------------- goggles

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.pylon_transformer.header").withStyle(ChatFormatting.WHITE)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.line_count", connections.size(), getMaxLines()));
        int shown = 0;
        for (BlockPos remote : connections) {
            if (shown++ >= 4) break;
            double d = Math.sqrt(remote.distSqr(worldPosition));
            tooltip.add(Component.literal("      ").append(Component.translatable("createnewagepatch.goggles.pylon.line_entry",
                    remote.getX(), remote.getY(), remote.getZ(), String.format(Locale.ROOT, "%.1f", d)).withStyle(ChatFormatting.DARK_GRAY)));
        }
        int cnaWires = getConnectorPositions().size();
        if (cnaWires > 0) {
            tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon_transformer.cna_wires", cnaWires));
        }
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon.stored", PylonBaseBlockEntity.fmt(energy), PylonBaseBlockEntity.fmt(CAPACITY)));
        tooltip.add(PylonBaseBlockEntity.line("createnewagepatch.goggles.pylon_transformer.output", PylonBaseBlockEntity.fmt(avgOutput)));
        tooltip.add(PylonBaseBlockEntity.line(energized
                ? "createnewagepatch.goggles.pylon_transformer.status_active"
                : "createnewagepatch.goggles.pylon_transformer.status_idle")
                .withStyle(energized ? ChatFormatting.AQUA : ChatFormatting.GRAY));
        return true;
    }
}
