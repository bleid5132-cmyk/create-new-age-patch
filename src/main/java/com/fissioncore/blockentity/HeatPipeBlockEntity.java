package com.fissioncore.blockentity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.LiquidBlock;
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
    private double lastWaterCooling;
    private int lastWaterContacts;
    private boolean lastImmersed;

    public HeatPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HEAT_PIPE.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        lastThroughput = throughputAccumulator;
        throughputAccumulator = 0;
        ThermalNetwork.diffuse(level, worldPosition, this);
        BlockState state = getBlockState();
        coolInWater(state);
        HeatLevel heatLevel = HeatLevel.fromTemperature(temperature);
        if (state.getValue(HeatPipeBlock.HEAT_LEVEL) != heatLevel) {
            level.setBlock(worldPosition, state.setValue(HeatPipeBlock.HEAT_LEVEL, heatLevel), 3);
        }
        setChanged();
    }

    /** Waterlogged pipe + every adjacent vanilla water block (FluidTags.WATER, all 6 sides) remove heat directly. */
    private void coolInWater(BlockState state) {
        boolean immersed = state.hasProperty(HeatPipeBlock.WATERLOGGED) && state.getValue(HeatPipeBlock.WATERLOGGED);
        int contacts = 0;
        for (Direction d : Direction.values()) {
            BlockPos p = worldPosition.relative(d);
            if (!level.isLoaded(p)) continue;
            BlockState n = level.getBlockState(p);
            if (n.getBlock() instanceof LiquidBlock && n.getFluidState().is(FluidTags.WATER)) contacts++;
        }
        lastImmersed = immersed;
        lastWaterContacts = contacts;
        lastWaterCooling = removeHeat(ReactorPhysics.pipeWaterCooling(temperature, immersed, contacts));
        if (lastWaterCooling > 50.0 && temperature > ReactorPhysics.BOILING_POINT && level instanceof ServerLevel server) {
            int count = (int) Math.min(4, 1 + lastWaterCooling / 300.0);
            double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 0.5, z = worldPosition.getZ() + 0.5;
            server.sendParticles(ParticleTypes.CLOUD, x, y + 0.6, z, count, 0.3, 0.1, 0.3, 0.005);
            if (immersed) server.sendParticles(ParticleTypes.BUBBLE, x, y, z, count * 2, 0.3, 0.3, 0.3, 0.05);
        }
    }

    public double getLastWaterCooling() {
        return lastWaterCooling;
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
                .withStyle(temperature > ReactorPhysics.OVERHEAT ? ChatFormatting.GOLD : ChatFormatting.YELLOW)
                .append(lastImmersed || lastWaterContacts > 0 ? Component.literal(" ").append(Component.translatable(
                        "fissioncore.status.heat_pipe_water", ReactorPhysics.fmt(lastWaterCooling),
                        Component.translatable(lastImmersed ? "gui.yes" : "gui.no"), lastWaterContacts)
                        .withStyle(ChatFormatting.AQUA)) : Component.empty());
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
