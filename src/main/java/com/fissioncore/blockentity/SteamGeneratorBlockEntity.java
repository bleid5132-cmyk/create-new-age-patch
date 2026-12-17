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
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Heat node + water tank: boils water with heat above 100 °C, buffers steam for adjacent turbines. */
public class SteamGeneratorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider {
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private double steam;
    private double waterDebt;
    private double lastSteamProduced;

    private final FluidTank tank = new FluidTank(ReactorPhysics.WATER_TANK_CAPACITY, fs -> fs.is(FluidTags.WATER)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    public SteamGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STEAM_GENERATOR.get(), pos, state);
    }

    public IFluidHandler getFluidHandler() {
        return tank;
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        ThermalNetwork.diffuse(level, worldPosition, this);
        boil();
        setChanged();
    }

    private void boil() {
        lastSteamProduced = 0;
        if (temperature <= ReactorPhysics.BOILING_POINT) return;
        double available = (temperature - ReactorPhysics.BOILING_POINT) * getThermalCapacity();
        double byWater = (tank.getFluidAmount() - waterDebt) / ReactorPhysics.WATER_PER_STEAM / ReactorPhysics.STEAM_PER_HEAT;
        double bySpace = (ReactorPhysics.STEAM_BUFFER_CAPACITY - steam) / ReactorPhysics.STEAM_PER_HEAT;
        double heat = Math.min(Math.min(available, ReactorPhysics.STEAM_GENERATOR_MAX_HEAT), Math.min(byWater, bySpace));
        if (heat <= 0) return;
        setTemperature(temperature - heat / getThermalCapacity());
        double produced = heat * ReactorPhysics.STEAM_PER_HEAT;
        steam += produced;
        lastSteamProduced = produced;
        waterDebt += produced * ReactorPhysics.WATER_PER_STEAM;
        int drain = (int) waterDebt;
        if (drain > 0) {
            tank.drain(drain, IFluidHandler.FluidAction.EXECUTE);
            waterDebt -= drain;
        }
    }

    /** Called by turbines once per thermal tick. */
    public double extractSteam(double max) {
        double taken = Math.max(0, Math.min(max, steam));
        steam -= taken;
        if (taken > 0) setChanged();
        return taken;
    }

    public double getSteam() {
        return steam;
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
        return ReactorPhysics.STEAM_GENERATOR_CAPACITY;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return true;
    }

    @Override
    public Component getStatusLine() {
        return Component.translatable("fissioncore.status.steam_generator", ReactorPhysics.fmt(temperature),
                tank.getFluidAmount(), tank.getCapacity(), ReactorPhysics.fmt(steam), ReactorPhysics.fmt(lastSteamProduced))
                .withStyle(ChatFormatting.GOLD);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Temperature", temperature);
        tag.putDouble("Steam", steam);
        tag.putDouble("WaterDebt", waterDebt);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
        steam = tag.getDouble("Steam");
        waterDebt = tag.getDouble("WaterDebt");
        tank.readFromNBT(registries, tag.getCompound("Tank"));
    }
}
