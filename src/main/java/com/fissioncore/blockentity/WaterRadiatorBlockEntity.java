package com.fissioncore.blockentity;

import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Removes Q = 500 * (T_pipe / 1000) HU per thermal tick, shared between all adjacent heat pipes
 * (one radiator = one 500 HU @ 1000 ˚T unit, matching the design balance table).
 */
public class WaterRadiatorBlockEntity extends BlockEntity implements IStatusProvider {
    private double lastHeatRemoved;
    private int lastPipes;
    private long primaryUntil;

    /** Stamped by the primary loop sweep: circulating water of a running reactor passes through this radiator. */
    public void setPrimaryFlow(long until) {
        primaryUntil = until;
    }

    public boolean hasPrimaryFlow() {
        return level != null && level.getGameTime() < primaryUntil;
    }

    public WaterRadiatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WATER_RADIATOR.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        List<HeatPipeBlockEntity> pipes = new ArrayList<>(6);
        for (Direction d : Direction.values()) {
            BlockPos p = worldPosition.relative(d);
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof HeatPipeBlockEntity pipe) pipes.add(pipe);
        }
        double removed = 0.0;
        double hottest = ReactorPhysics.AMBIENT_TEMPERATURE;
        for (HeatPipeBlockEntity pipe : pipes) {
            hottest = Math.max(hottest, pipe.getTemperature());
            removed += pipe.removeHeat(ReactorPhysics.waterCooling(pipe.getTemperature()) / pipes.size());
        }
        lastHeatRemoved = removed;
        lastPipes = pipes.size();
        if (removed > 100.0 && hasPrimaryFlow() && level instanceof ServerLevel server) { // no steam without circulation
            int count = (int) Math.min(6, 1 + removed / 120.0);
            server.sendParticles(hottest > ReactorPhysics.OVERHEAT ? ParticleTypes.CLOUD : ParticleTypes.POOF,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 1.05, worldPosition.getZ() + 0.5,
                    count, 0.25, 0.05, 0.25, 0.01);
        }
    }

    public double getLastHeatRemoved() {
        return lastHeatRemoved;
    }

    @Override
    public Component getStatusLine() {
        return Component.translatable("fissioncore.status.water_radiator", ReactorPhysics.fmt(lastHeatRemoved), lastPipes)
                .withStyle(ChatFormatting.AQUA);
    }
}
