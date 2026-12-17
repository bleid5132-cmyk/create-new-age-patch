package com.fissioncore.blockentity;

import com.fissioncore.block.FissionReactorRodBlock;
import com.fissioncore.multiblock.ReactorFuel;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * State of one FissionCore reactor rod. {@link #heat} (˚T, 0..26000) is THE single source of truth: the controller
 * reads {@link #getHeat()} for its GUI / CRT and the Create goggles on this block print the very same value.
 * The rod itself never fissions on its own: the reactor controller drives it every tick ({@link #drive}). A rod that
 * is not driven (no controller, broken shell) only cools down smoothly.
 */
public class FissionReactorRodBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    private double heat;          // ˚T
    private int fuel;             // fuel ticks left
    private int meltdownTicks;    // ticks spent at ROD_MAX_HEAT
    private boolean coolantManaged; // waterlogged by the controller's coolant tank (not by hand)
    private int powerPercent;     // fission power the controller runs this rod at (0 = not fissioning)
    private long lastDriven = Long.MIN_VALUE / 2;
    private int syncTimer;
    private long lastSyncedHeat = -1;
    private int lastSyncedFuel = -1, lastSyncedPower = -1, lastSyncedMeltdown = -1;

    public FissionReactorRodBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR_ROD.get(), pos, state);
    }

    // ---------------------------------------------------------------- state

    /** Live rod temperature in ˚T, exactly what the goggles and the controller show. */
    public double getHeat() {
        return heat;
    }

    public void setHeat(double value) {
        double v = Math.max(ReactorPhysics.AMBIENT_TEMPERATURE, Math.min(ReactorPhysics.ROD_MAX_HEAT, value));
        if (v != heat) {
            heat = v;
            setChanged();
        }
    }

    public int getFuel() {
        return fuel;
    }

    /** Burns fuel ticks; returns how many were actually burnt. */
    public int burnFuel(int ticks) {
        int b = Math.min(fuel, Math.max(0, ticks));
        if (b > 0) {
            fuel -= b;
            setChanged();
        }
        return b;
    }

    /** Loads fuel ticks up to the rod cap; returns how many were accepted. */
    public int addFuel(int ticks) {
        int a = (int) Math.max(0, Math.min((long) ticks, (long) ReactorFuel.ROD_FUEL_CAP - fuel));
        if (a > 0) {
            fuel += a;
            setChanged();
        }
        return a;
    }

    /** Slow passive cooldown (˚T per tick): 0.08 %/tick (min 0.4) dry, 0.15 %/tick (min 0.5) in water. */
    public double passiveCooldown(double h) {
        boolean wet = getBlockState().hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                && getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
        return wet ? Math.max(ReactorPhysics.ROD_COOLDOWN_MIN_WET, h * ReactorPhysics.ROD_COOLDOWN_RATE_WET)
                : Math.max(ReactorPhysics.ROD_COOLDOWN_MIN, h * ReactorPhysics.ROD_COOLDOWN_RATE);
    }

    public boolean isCoolantManaged() {
        return coolantManaged;
    }

    public void setCoolantManaged(boolean managed) {
        if (managed != coolantManaged) {
            coolantManaged = managed;
            setChanged();
        }
    }

    public int getMeltdownTicks() {
        return meltdownTicks;
    }

    public void setMeltdownTicks(int ticks) {
        meltdownTicks = Math.max(0, ticks);
    }

    public int getPowerPercent() {
        return powerPercent;
    }

    /** Called by the controller every tick: remembers the power and lights the rod (POWER 0..4). */
    public void drive(long gameTime, int percent) {
        lastDriven = gameTime;
        setPower(percent);
    }

    private void setPower(int percent) {
        powerPercent = Math.max(0, Math.min(100, percent));
        int level4 = powerPercent <= 0 ? 0 : Math.min(4, 1 + Math.round(powerPercent * 3 / 100.0F));
        BlockState s = getBlockState();
        if (level != null && s.getBlock() instanceof FissionReactorRodBlock && s.getValue(FissionReactorRodBlock.POWER) != level4) {
            level.setBlock(worldPosition, s.setValue(FissionReactorRodBlock.POWER, level4), 3);
        }
    }

    // ---------------------------------------------------------------- ticking

    public void serverTick() {
        if (level == null || level.isClientSide) return;
        if (level.getGameTime() - lastDriven > 5) { // no controller drives this rod: smooth passive cooldown only
            if (heat > ReactorPhysics.AMBIENT_TEMPERATURE) {
                setHeat(heat - passiveCooldown(heat));
            }
            meltdownTicks = 0;
            if (powerPercent != 0 || getBlockState().getValue(FissionReactorRodBlock.POWER) != 0) setPower(0);
        }
        // goggles read the client copy: push the exact value whenever it changes (every 2 ticks at most)
        if (++syncTimer >= 2) {
            syncTimer = 0;
            long h = Math.round(heat);
            if (h != lastSyncedHeat || fuel != lastSyncedFuel || powerPercent != lastSyncedPower || meltdownTicks / 20 != lastSyncedMeltdown) {
                lastSyncedHeat = h;
                lastSyncedFuel = fuel;
                lastSyncedPower = powerPercent;
                lastSyncedMeltdown = meltdownTicks / 20;
                BlockState s = getBlockState();
                level.sendBlockUpdated(worldPosition, s, s, 2);
            }
        }
    }

    /** Rod broken: whole fuel items come back, the partly burnt rest is lost. */
    public void dropFuel() {
        if (level == null || level.isClientSide) return;
        while (fuel >= ReactorFuel.NUCLEAR_FUEL_VALUE) {
            fuel -= ReactorFuel.NUCLEAR_FUEL_VALUE;
            ItemStack st = ReactorFuel.nuclearFuelStack();
            if (!st.isEmpty()) Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, st);
        }
        fuel = 0;
    }

    // ---------------------------------------------------------------- Create goggles

    public static ChatFormatting color(double t) {
        if (t >= ReactorPhysics.ROD_CRITICAL) return ChatFormatting.RED;
        if (t >= ReactorPhysics.ROD_WARN) return ChatFormatting.GOLD;
        if (t >= 0.65 * ReactorPhysics.ROD_MAX_HEAT) return ChatFormatting.YELLOW;
        return ChatFormatting.GREEN;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String pad = "    ";
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod.title").withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod.temp",
                ReactorPhysics.fmtT(heat), ReactorPhysics.fmtT(ReactorPhysics.ROD_MAX_HEAT))).withStyle(color(heat)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod.fuel",
                fuel, fuel / 20 / 60)).withStyle(fuel > 0 ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal(pad).append(powerPercent > 0
                ? Component.translatable("fissioncore.goggles.rod.power", powerPercent).withStyle(ChatFormatting.BLUE)
                : Component.translatable("fissioncore.goggles.rod.idle").withStyle(ChatFormatting.GRAY)));
        if (meltdownTicks > 0) {
            tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod.meltdown",
                    Math.max(0, (ReactorPhysics.ROD_MELTDOWN_TICKS - meltdownTicks) / 20))).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
        return true;
    }

    // ---------------------------------------------------------------- NBT + sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Heat", heat);
        tag.putInt("Fuel", fuel);
        tag.putInt("MeltdownTicks", meltdownTicks);
        tag.putInt("Power", powerPercent);
        tag.putBoolean("CoolantManaged", coolantManaged);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heat = tag.getDouble("Heat");
        fuel = tag.getInt("Fuel");
        meltdownTicks = tag.getInt("MeltdownTicks");
        powerPercent = tag.getInt("Power");
        coolantManaged = tag.getBoolean("CoolantManaged");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
