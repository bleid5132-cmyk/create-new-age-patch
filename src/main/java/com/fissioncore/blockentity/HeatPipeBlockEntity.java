package com.fissioncore.blockentity;

import com.fissioncore.block.HeatLevel;
import com.fissioncore.block.HeatPipeBlock;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class HeatPipeBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider {
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private double throughputAccumulator;
    private double lastThroughput;

    public HeatPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HEAT_PIPE.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        lastThroughput = throughputAccumulator;
        throughputAccumulator = 0;
        ThermalNetwork.diffuse(level, worldPosition, this);
        BlockState state = getBlockState();
        HeatLevel heatLevel = HeatLevel.fromTemperature(temperature);
        if (state.getValue(HeatPipeBlock.HEAT_LEVEL) != heatLevel) {
            level.setBlock(worldPosition, state.setValue(HeatPipeBlock.HEAT_LEVEL, heatLevel), 3);
        }
        setChanged();
    }

    @Override
    public double getTemperature() {
        return temperature;
    }

    @Override
    public void setTemperature(double temperature) {
        this.temperature = Math.max(ReactorPhysics.AMBIENT_TEMPERATURE, temperature);
    }

    @Override
    public double getThermalCapacity() {
        return ReactorPhysics.PIPE_CAPACITY;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return getBlockState().getValue(HeatPipeBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    @Override
    public void onHeatTransferred(double heat) {
        if (heat > 0) throughputAccumulator += heat;
    }

    @Override
    public Component getStatusLine() {
        return Component.translatable("fissioncore.status.heat_pipe", ReactorPhysics.fmt(temperature),
                ReactorPhysics.fmt(lastThroughput),
                Component.translatable("fissioncore.heat_level." + HeatLevel.fromTemperature(temperature).getSerializedName()))
                .withStyle(temperature > ReactorPhysics.OVERHEAT ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
    }
}
