package com.fissioncore.blockentity;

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
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Thermal proxy of the formed reactor: it has no heat of its own. While linked to a formed controller, its
 * temperature and capacity ARE the controller's, so heat pipes touching the port exchange heat with the reactor core
 * through the normal {@link ThermalNetwork} diffusion.
 */
public class ReactorHeatPortBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider {
    private BlockPos controllerPos;

    public ReactorHeatPortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR_HEAT_PORT.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        if (getController() != null) ThermalNetwork.diffuse(level, worldPosition, this);
    }

    /** Called by the controller every time it validates a formed structure that contains this port. */
    public void link(BlockPos controller) {
        if (!controller.equals(controllerPos)) {
            controllerPos = controller.immutable();
            setChanged();
        }
    }

    /** The linked controller, only if it is loaded, formed and still lists this port in its structure. */
    public ReactorBlockEntity getController() {
        if (level == null || controllerPos == null || !level.isLoaded(controllerPos)) return null;
        if (level.getBlockEntity(controllerPos) instanceof ReactorBlockEntity reactor
                && reactor.isFormed() && reactor.hasHeatPort(worldPosition)) {
            return reactor;
        }
        return null;
    }

    @Override
    public double getTemperature() {
        ReactorBlockEntity r = getController();
        return r != null ? r.getTemperature() : ReactorPhysics.AMBIENT_TEMPERATURE;
    }

    @Override
    public void setTemperature(double temperature) {
        ReactorBlockEntity r = getController();
        if (r != null) r.setTemperature(temperature);
    }

    @Override
    public double getThermalCapacity() {
        ReactorBlockEntity r = getController();
        return r != null ? r.getThermalCapacity() : 1.0;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return getController() != null;
    }

    @Override
    public void onHeatTransferred(double heat) {
        ReactorBlockEntity r = getController();
        if (r != null) r.onPortHeatTransferred(heat);
    }

    @Override
    public Component getStatusLine() {
        ReactorBlockEntity r = getController();
        if (r == null) return Component.translatable("fissioncore.status.heat_port_unlinked").withStyle(ChatFormatting.RED);
        return Component.translatable("fissioncore.status.heat_port", ReactorPhysics.fmt(r.getTemperature()),
                controllerPos.getX(), controllerPos.getY(), controllerPos.getZ()).withStyle(ChatFormatting.GOLD);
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
}
