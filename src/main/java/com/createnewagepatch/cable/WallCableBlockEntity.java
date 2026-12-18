package com.createnewagepatch.cable;

import com.createnewagepatch.pylon.PylonBaseBlockEntity;
import com.createnewagepatch.pylon.PylonRegistry;
import com.createnewagepatch.pylon.PylonTransformerBlockEntity;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.antarcticgardens.cna.content.electricity.connector.AbstractElectricalConnector;

/**
 * BlockEntity for {@link WallCableBlock}.
 * Handles continuous FE transfer capped at the cable tier's conductivity and stores the optional
 * decorative camouflage {@link BlockState} (no inventory/container).
 */
public class WallCableBlockEntity extends BlockEntity {
    public static final ModelProperty<BlockState> FACADE_STATE = new ModelProperty<>();

    private static final int DIRECTION_MEMORY_TICKS = 10;

    @Nullable
    private BlockState facadeState;
    private int energy;
    private final long[] lastInputTick = new long[6];
    private final long[] lastOutputTick = new long[6];
    private final IEnergyStorage[] handlers = new IEnergyStorage[7];

    public WallCableBlockEntity(BlockPos pos, BlockState state) {
        super(PylonRegistry.WALL_CABLE_BE.get(), pos, state);
        Arrays.fill(lastInputTick, Long.MIN_VALUE / 4);
        Arrays.fill(lastOutputTick, Long.MIN_VALUE / 4);
    }

    public WallCableTier getTier() {
        if (getBlockState().getBlock() instanceof WallCableBlock cable) {
            return cable.getTier();
        }
        return WallCableTier.COPPER;
    }

    @Nullable
    public BlockState getFacadeState() {
        return facadeState;
    }

    public void setFacadeState(@Nullable BlockState facade) {
        this.facadeState = facade;
        setChanged();
        if (level != null) {
            if (level.isClientSide) {
                requestModelDataUpdate();
            }
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    public ModelData getModelData() {
        if (facadeState != null) {
            return ModelData.builder().with(FACADE_STATE, facadeState).build();
        }
        return ModelData.EMPTY;
    }

    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        int idx = side == null ? 6 : side.get3DDataValue();
        if (handlers[idx] == null) {
            handlers[idx] = new SideHandler(side);
        }
        return handlers[idx];
    }

    public int getEnergy() {
        return energy;
    }

    public void serverTick() {
        if (level == null || level.isClientSide) return;

        final WallCableTier tier = getTier();
        final int maxRate = tier.getMaxTransfer();
        final int capacity = tier.getBufferCapacity();
        final long now = level.getGameTime();
        boolean changed = false;

        // 1. Pull FE from adjacent sources (Pylon Transformer, Pylon Base, Create: New Age Connectors)
        if (energy < capacity) {
            for (Direction dir : Direction.values()) {
                if (energy >= capacity) break;
                int dIdx = dir.get3DDataValue();
                if (now - lastOutputTick[dIdx] < DIRECTION_MEMORY_TICKS) continue;

                BlockPos neighborPos = worldPosition.relative(dir);
                BlockEntity neighborBe = level.getBlockEntity(neighborPos);
                if (neighborBe instanceof WallCableBlockEntity) continue;
                if (!isDirectEnergyPartner(neighborBe)) continue;

                IEnergyStorage neighborCap = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, dir.getOpposite());
                if (neighborCap == null || !neighborCap.canExtract()) continue;

                int room = Math.min(maxRate, capacity - energy);
                int pulled = neighborCap.extractEnergy(room, false);
                if (pulled > 0) {
                    energy += pulled;
                    lastInputTick[dIdx] = now;
                    changed = true;
                }
            }
        }

        // 2. Push / balance FE to adjacent wall cables and connected endpoints
        if (energy > 0) {
            for (Direction dir : Direction.values()) {
                if (energy <= 0) break;
                int dIdx = dir.get3DDataValue();
                if (now - lastInputTick[dIdx] < DIRECTION_MEMORY_TICKS) continue;

                BlockPos neighborPos = worldPosition.relative(dir);
                BlockEntity neighborBe = level.getBlockEntity(neighborPos);

                if (neighborBe instanceof WallCableBlockEntity otherCable) {
                    // Equalize smoothly along cable chains without ping-pong
                    int diff = this.energy - otherCable.energy;
                    if (diff > 1) {
                        int send = Math.min(maxRate, diff / 2);
                        int accepted = otherCable.acceptFromCable(send, dir.getOpposite(), now);
                        if (accepted > 0) {
                            this.energy -= accepted;
                            lastOutputTick[dIdx] = now;
                            changed = true;
                        }
                    }
                    continue;
                }

                if (!isDirectEnergyPartner(neighborBe)) continue;

                IEnergyStorage neighborCap = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, dir.getOpposite());
                if (neighborCap == null || !neighborCap.canReceive()) continue;

                int send = Math.min(maxRate, energy);
                int accepted = neighborCap.receiveEnergy(send, false);
                if (accepted > 0) {
                    energy -= accepted;
                    lastOutputTick[dIdx] = now;
                    changed = true;
                }
            }
        }

        if (changed) {
            setChanged();
        }
    }

    private static boolean isDirectEnergyPartner(@Nullable BlockEntity be) {
        return be instanceof AbstractElectricalConnector
                || be instanceof PylonBaseBlockEntity
                || be instanceof PylonTransformerBlockEntity;
    }

    private int acceptFromCable(int amount, Direction fromSide, long now) {
        int capacity = getTier().getBufferCapacity();
        int maxRate = getTier().getMaxTransfer();
        int accepted = Math.min(Math.min(amount, maxRate), capacity - energy);
        if (accepted > 0) {
            energy += accepted;
            lastInputTick[fromSide.get3DDataValue()] = now;
            setChanged();
        }
        return accepted;
    }

    // ---------------------------------------------------------------- Persistence & Sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy);
        if (facadeState != null) {
            tag.put("Facade", NbtUtils.writeBlockState(facadeState));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = Math.max(0, tag.getInt("Energy"));
        if (tag.contains("Facade", CompoundTag.TAG_COMPOUND)) {
            BlockState loaded = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("Facade"));
            facadeState = loaded.isAir() ? null : loaded;
        } else {
            facadeState = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (facadeState != null) {
            tag.put("Facade", NbtUtils.writeBlockState(facadeState));
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("Facade", CompoundTag.TAG_COMPOUND)) {
            BlockState loaded = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("Facade"));
            facadeState = loaded.isAir() ? null : loaded;
        } else {
            facadeState = null;
        }
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
        }
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            handleUpdateTag(tag, registries);
        }
    }

    // ---------------------------------------------------------------- IEnergyStorage

    private final class SideHandler implements IEnergyStorage {
        @Nullable
        private final Direction side;

        private SideHandler(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            if (toReceive <= 0) return 0;
            int capacity = getTier().getBufferCapacity();
            int maxRate = getTier().getMaxTransfer();
            int accepted = Math.min(Math.min(toReceive, maxRate), capacity - energy);
            if (accepted > 0 && !simulate) {
                energy += accepted;
                if (side != null && level != null) {
                    lastInputTick[side.get3DDataValue()] = level.getGameTime();
                }
                setChanged();
            }
            return accepted;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            if (toExtract <= 0) return 0;
            int maxRate = getTier().getMaxTransfer();
            int extracted = Math.min(Math.min(toExtract, maxRate), energy);
            if (extracted > 0 && !simulate) {
                energy -= extracted;
                if (side != null && level != null) {
                    lastOutputTick[side.get3DDataValue()] = level.getGameTime();
                }
                setChanged();
            }
            return extracted;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return getTier().getBufferCapacity();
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
}
