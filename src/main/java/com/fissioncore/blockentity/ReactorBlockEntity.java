package com.fissioncore.blockentity;

import com.fissioncore.block.ReactorBlock;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import com.fissioncore.registry.ModBlocks;
import com.fissioncore.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Reactor core simulation. Every thermal tick (1 s): fission heat -> core temperature -> diffusion into heat pipes,
 * auto-SCRAM at 650 °C, accelerated burnup above 900 °C, corium after 30 s above 1200 °C (no explosion).
 */
public class ReactorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider {
    private final List<Integer> fuelRods = new ArrayList<>(); // remaining fuel (seconds at full power) per rod
    private boolean graphite;
    private int controlRodInsertion = 100; // %, starts fully inserted (safe)
    private boolean scram;
    private boolean autoScram = true;
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private int meltdownTimer;
    private double burnAccumulator;
    private int redstone;
    private double lastHeatGenerated;
    private double heatOutAccumulator;
    private double lastHeatOut;
    private int lastComparator;
    private boolean melted;

    public ReactorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        thermalTick();
    }

    private void thermalTick() {
        redstone = level.getBestNeighborSignal(worldPosition);
        double insertion = getEffectiveInsertion();
        int active = getActiveRods();
        double heat = ReactorPhysics.heatOutput(active, insertion, graphite, temperature);
        lastHeatGenerated = heat;
        addHeat(heat);

        // burnup
        if (active > 0 && heat > 0) {
            double fraction = ReactorPhysics.powerFraction(insertion, graphite, temperature);
            if (temperature >= ReactorPhysics.CRITICAL) fraction *= ReactorPhysics.CRITICAL_BURNUP_MULTIPLIER;
            burnAccumulator += fraction;
            int burn = (int) burnAccumulator;
            if (burn > 0) {
                burnAccumulator -= burn;
                for (int i = 0; i < fuelRods.size(); i++) fuelRods.set(i, Math.max(0, fuelRods.get(i) - burn));
            }
        }

        removeHeat(ReactorPhysics.REACTOR_PASSIVE_LOSS * (temperature - ReactorPhysics.AMBIENT_TEMPERATURE));
        ThermalNetwork.diffuse(level, worldPosition, this);
        lastHeatOut = heatOutAccumulator;
        heatOutAccumulator = 0;

        // safety
        if (autoScram && !scram && temperature >= ReactorPhysics.OVERHEAT) {
            scram = true;
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, 0.5F);
        }
        if (temperature >= ReactorPhysics.MELTDOWN) {
            meltdownTimer++;
            if (meltdownTimer >= ReactorPhysics.MELTDOWN_SECONDS) {
                meltdown();
                return;
            }
        } else if (meltdownTimer > 0) {
            meltdownTimer--;
        }

        BlockState state = getBlockState();
        boolean shouldBeActive = heat > 1.0;
        if (state.getValue(ReactorBlock.ACTIVE) != shouldBeActive) {
            level.setBlock(worldPosition, state.setValue(ReactorBlock.ACTIVE, shouldBeActive), 3);
        }
        int comparator = getComparatorLevel();
        if (comparator != lastComparator) {
            lastComparator = comparator;
            level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        }
        setChanged();
    }

    private void meltdown() {
        melted = true;
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 2.0F, 0.6F);
        level.setBlock(worldPosition, ModBlocks.CORIUM.get().defaultBlockState(), 3);
    }

    // ---------------------------------------------------------------- interaction

    public boolean insertFuelRod(int remainingFuel) {
        if (fuelRods.size() >= ReactorPhysics.MAX_FUEL_RODS) return false;
        fuelRods.add(Math.max(0, remainingFuel));
        setChanged();
        return true;
    }

    /** Ejects the most burnt rod (spent rods first); falls back to the graphite moderator. */
    public ItemStack ejectOne() {
        if (!fuelRods.isEmpty()) {
            int idx = 0;
            for (int i = 1; i < fuelRods.size(); i++) if (fuelRods.get(i) < fuelRods.get(idx)) idx = i;
            int fuel = fuelRods.remove(idx);
            setChanged();
            return fuelStack(fuel);
        }
        if (graphite) {
            graphite = false;
            setChanged();
            return new ItemStack(ModItems.GRAPHITE_MODERATOR.get());
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack fuelStack(int fuel) {
        if (fuel <= 0) return new ItemStack(ModItems.DEPLETED_FUEL_ROD.get());
        ItemStack stack = new ItemStack(ModItems.URANIUM_FUEL_ROD.get());
        stack.setDamageValue(ReactorPhysics.FUEL_ROD_LIFETIME - Math.min(fuel, ReactorPhysics.FUEL_ROD_LIFETIME));
        return stack;
    }

    public List<ItemStack> dropContents() {
        List<ItemStack> drops = new ArrayList<>();
        for (int fuel : fuelRods) drops.add(fuelStack(fuel));
        if (graphite) drops.add(new ItemStack(ModItems.GRAPHITE_MODERATOR.get()));
        fuelRods.clear();
        graphite = false;
        return drops;
    }

    public boolean installGraphite() {
        if (graphite) return false;
        graphite = true;
        setChanged();
        return true;
    }

    public void adjustControlRods(int delta) {
        controlRodInsertion = Math.max(0, Math.min(100, controlRodInsertion + delta));
        setChanged();
    }

    public void toggleScram(Player player) {
        if (!scram) {
            scram = true;
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_tripped").withStyle(ChatFormatting.RED), true);
        } else if (temperature < ReactorPhysics.OVERHEAT) {
            scram = false;
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_reset").withStyle(ChatFormatting.GREEN), true);
        } else {
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_too_hot",
                    ReactorPhysics.fmt(ReactorPhysics.OVERHEAT)).withStyle(ChatFormatting.GOLD), true);
        }
        setChanged();
    }

    public void toggleAutoScram(Player player) {
        autoScram = !autoScram;
        player.displayClientMessage(Component.translatable(autoScram ? "fissioncore.message.auto_scram_on"
                : "fissioncore.message.auto_scram_off").withStyle(autoScram ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        setChanged();
    }

    // ---------------------------------------------------------------- getters

    public int getActiveRods() {
        int n = 0;
        for (int f : fuelRods) if (f > 0) n++;
        return n;
    }

    public int getFuelRodCount() {
        return fuelRods.size();
    }

    public double getEffectiveInsertion() {
        return ReactorPhysics.controlInsertion(controlRodInsertion, redstone, scram);
    }

    public int getControlRodInsertion() {
        return controlRodInsertion;
    }

    public boolean isScram() {
        return scram;
    }

    public boolean isMelted() {
        return melted;
    }

    public int getComparatorLevel() {
        return ReactorPhysics.comparatorLevel(temperature);
    }

    @Override
    public Component getStatusLine() {
        ReactorPhysics.Zone zone = ReactorPhysics.zone(temperature);
        ChatFormatting color = switch (zone) {
            case COLD -> ChatFormatting.AQUA;
            case NORMAL -> ChatFormatting.GREEN;
            case OVERHEAT -> ChatFormatting.GOLD;
            case CRITICAL -> ChatFormatting.RED;
            case MELTDOWN -> ChatFormatting.DARK_RED;
        };
        MutableComponent line = Component.translatable("fissioncore.status.reactor",
                ReactorPhysics.fmt(temperature), getActiveRods(), fuelRods.size(),
                ReactorPhysics.fmt(getEffectiveInsertion() * 100), ReactorPhysics.fmt(lastHeatGenerated),
                ReactorPhysics.fmt(lastHeatOut)).withStyle(color);
        line.append(" ").append(Component.translatable(zone.key()).withStyle(color, ChatFormatting.BOLD));
        if (graphite) line.append(" ").append(Component.translatable("fissioncore.status.graphite").withStyle(ChatFormatting.DARK_GRAY));
        if (scram) line.append(" ").append(Component.translatable("fissioncore.status.scram").withStyle(ChatFormatting.RED));
        if (!autoScram) line.append(" ").append(Component.translatable("fissioncore.status.auto_scram_off").withStyle(ChatFormatting.DARK_RED));
        if (meltdownTimer > 0) line.append(" ").append(Component.translatable("fissioncore.status.meltdown_timer",
                ReactorPhysics.MELTDOWN_SECONDS - meltdownTimer).withStyle(ChatFormatting.DARK_RED));
        return line;
    }

    // ---------------------------------------------------------------- IHeatNode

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
        return ReactorPhysics.REACTOR_CAPACITY;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return true;
    }

    @Override
    public void onHeatTransferred(double heat) {
        if (heat < 0) heatOutAccumulator -= heat;
    }

    // ---------------------------------------------------------------- NBT

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("FuelRods", fuelRods.stream().mapToInt(Integer::intValue).toArray());
        tag.putBoolean("Graphite", graphite);
        tag.putInt("ControlRods", controlRodInsertion);
        tag.putBoolean("Scram", scram);
        tag.putBoolean("AutoScram", autoScram);
        tag.putDouble("Temperature", temperature);
        tag.putInt("MeltdownTimer", meltdownTimer);
        tag.putDouble("Burn", burnAccumulator);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuelRods.clear();
        for (int f : tag.getIntArray("FuelRods")) fuelRods.add(f);
        graphite = tag.getBoolean("Graphite");
        controlRodInsertion = tag.contains("ControlRods") ? tag.getInt("ControlRods") : 100;
        scram = tag.getBoolean("Scram");
        autoScram = !tag.contains("AutoScram") || tag.getBoolean("AutoScram");
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
        meltdownTimer = tag.getInt("MeltdownTimer");
        burnAccumulator = tag.getDouble("Burn");
    }
}
