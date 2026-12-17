package com.fissioncore.blockentity;

import com.fissioncore.block.KineticSteamTurbineBlock;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Create generator: steam from adjacent steam generators -> 64-128 RPM and up to 32 768 SU per 600 HU/s of steam.
 * Create stores capacity as SU per RPM, so the dynamic capacity is targetSU / |RPM|.
 */
public class KineticSteamTurbineBlockEntity extends GeneratingKineticBlockEntity implements IHaveGoggleInformation, IStatusProvider {
    private float steamPerSecond;
    private float targetRpm;
    private float targetSu;

    public KineticSteamTurbineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || !ThermalNetwork.isThermalTick(level)) return;
        thermalTick();
    }

    private void thermalTick() {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof KineticSteamTurbineBlock)) return;
        Direction shaft = state.getValue(KineticSteamTurbineBlock.FACING);
        double steam = 0.0;
        for (Direction d : Direction.values()) {
            if (d == shaft || steam >= ReactorPhysics.TURBINE_STEAM_PER_SECOND) continue;
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(worldPosition.relative(d));
            SteamGeneratorBlockEntity gen = be instanceof SteamGeneratorBlockEntity g ? g
                    : be instanceof SteamGeneratorCasingBlockEntity casing ? casing.getController() : null;
            if (gen != null) steam += gen.extractSteam(ReactorPhysics.TURBINE_STEAM_PER_SECOND - steam);
        }
        float newRpm = ReactorPhysics.turbineRpm(steam);
        float newSu = ReactorPhysics.turbineStressUnits(steam);
        boolean changed = newRpm != targetRpm || newSu != targetSu;
        steamPerSecond = (float) steam;
        targetRpm = newRpm;
        targetSu = newSu;
        if (changed) updateGeneratedRotation();
        sendData();
        setChanged();
    }

    @Override
    public float getGeneratedSpeed() {
        if (!(getBlockState().getBlock() instanceof KineticSteamTurbineBlock)) return 0;
        return targetRpm;
    }

    @Override
    public float calculateAddedStressCapacity() {
        float rpm = Math.abs(targetRpm);
        float capacity = rpm < 0.01F ? 0.0F : targetSu / rpm;
        this.lastCapacityProvided = capacity;
        return capacity;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("fissioncore.goggles.turbine")
                .withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal("    ").append(Component.translatable("fissioncore.goggles.steam",
                ReactorPhysics.fmt(steamPerSecond), ReactorPhysics.fmt(ReactorPhysics.TURBINE_STEAM_PER_SECOND))
                .withStyle(ChatFormatting.GRAY)));
        tooltip.add(Component.literal("    ").append(Component.translatable("fissioncore.goggles.rpm",
                ReactorPhysics.fmt(Math.abs(getSpeed())), ReactorPhysics.fmt(targetRpm)).withStyle(ChatFormatting.AQUA)));
        tooltip.add(Component.literal("    ").append(Component.translatable("fissioncore.goggles.su",
                ReactorPhysics.fmt(targetSu)).withStyle(ChatFormatting.GOLD)));
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    @Override
    public Component getStatusLine() {
        return Component.translatable("fissioncore.status.turbine", ReactorPhysics.fmt(steamPerSecond),
                ReactorPhysics.fmt(Math.abs(getSpeed())), ReactorPhysics.fmt(targetSu),
                isOverStressed() ? Component.translatable("fissioncore.status.overstressed")
                        : Component.literal("")).withStyle(ChatFormatting.AQUA);
    }

    @Override
    protected void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        compound.putFloat("Steam", steamPerSecond);
        compound.putFloat("TargetRpm", targetRpm);
        compound.putFloat("TargetSu", targetSu);
        super.write(compound, registries, clientPacket);
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        steamPerSecond = compound.getFloat("Steam");
        targetRpm = compound.getFloat("TargetRpm");
        targetSu = compound.getFloat("TargetSu");
        super.read(compound, registries, clientPacket);
    }
}
