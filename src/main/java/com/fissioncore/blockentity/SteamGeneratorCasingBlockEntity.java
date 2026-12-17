package com.fissioncore.blockentity;

import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;

/**
 * Port of a formed multiblock steam generator: while linked to its controller this casing IS the vessel for heat pipes
 * (primary side temperature / capacity of the controller), for Create pipes (secondary water) and for turbines (steam).
 */
public class SteamGeneratorCasingBlockEntity extends BlockEntity implements IHeatNode, IHaveGoggleInformation {
    private BlockPos controllerPos;

    public SteamGeneratorCasingBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STEAM_GENERATOR_CASING.get(), pos, state);
    }

    public void link(BlockPos controller) {
        if (!controller.equals(controllerPos)) {
            controllerPos = controller.immutable();
            setChanged();
            if (level != null && !level.isClientSide) {
                BlockState s = getBlockState();
                level.sendBlockUpdated(worldPosition, s, s, 2);
            }
        }
    }

    /** The linked controller if it is loaded, formed and still lists this casing. */
    public SteamGeneratorBlockEntity getController() {
        if (level == null || controllerPos == null || !level.isLoaded(controllerPos)) return null;
        if (level.getBlockEntity(controllerPos) instanceof SteamGeneratorBlockEntity gen && gen.ownsCasing(worldPosition)) return gen;
        return null;
    }

    /** Secondary water of the vessel (null-safe: an unlinked casing accepts nothing). */
    public IFluidHandler getFluidHandler() {
        SteamGeneratorBlockEntity gen = getController();
        return gen != null ? gen.getFluidHandler() : null;
    }

    @Override
    public double getTemperature() {
        SteamGeneratorBlockEntity gen = getController();
        return gen != null ? gen.getTemperature() : ReactorPhysics.AMBIENT_TEMPERATURE;
    }

    @Override
    public void setTemperature(double temperature) {
        SteamGeneratorBlockEntity gen = getController();
        if (gen != null) gen.setTemperature(temperature);
    }

    @Override
    public double getThermalCapacity() {
        SteamGeneratorBlockEntity gen = getController();
        return gen != null ? gen.getThermalCapacity() : 1.0;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return getController() != null;
    }

    @Override
    public void onHeatTransferred(double heat) {
        SteamGeneratorBlockEntity gen = getController();
        if (gen != null) gen.onHeatTransferred(heat);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        if (level == null || controllerPos == null || !(level.getBlockEntity(controllerPos) instanceof SteamGeneratorBlockEntity gen)) {
            tooltip.add(Component.literal("    ").append(Component.translatable("fissioncore.steam_generator.casing_unlinked")));
            return true;
        }
        return gen.addToGoggleTooltip(tooltip, isPlayerSneaking);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (controllerPos != null) tag.put("Controller", NbtUtils.writeBlockPos(controllerPos));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controllerPos = NbtUtils.readBlockPos(tag, "Controller").orElse(null);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (controllerPos != null) tag.put("Controller", NbtUtils.writeBlockPos(controllerPos));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
