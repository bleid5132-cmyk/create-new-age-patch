package com.fissioncore.multiblock;

import com.fissioncore.block.HeatPipeBlock;
import com.fissioncore.blockentity.HeatPipeBlockEntity;
import com.fissioncore.blockentity.SteamGeneratorBlockEntity;
import com.fissioncore.blockentity.WaterRadiatorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Primary water loop (PWR style) behind one reactor heat port. Every thermal tick an open port of a RUNNING reactor
 * with coolant walks its heat pipe network and stamps every pipe, steam generator and water radiator it reaches as
 * "circulating" for {@link ReactorPhysics#LOOP_HOLD_TICKS}. A stopped reactor, a closed valve or an empty coolant tank
 * sweeps the network once more with {@code until = 0}, which clears the flag at once: no flow, no steam.
 */
public final class CoolantLoop {
    public static final int MAX_PIPES = 2048;

    /** What one sweep found: pipes, steaming open pipe ends (lose water), condensers (radiators / waterlogged pipes). */
    public record Scan(int pipes, int ventingEnds, int condensers, int generators, int openEnds, int consumers, double maxPipeTemp) {
        public static final Scan EMPTY = new Scan(0, 0, 0, 0, 0, 0, 0);
    }

    private CoolantLoop() {}

    public static Scan sweep(Level level, BlockPos port, long until) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        seen.add(port);
        for (Direction d : Direction.values()) {
            BlockPos n = port.relative(d);
            if (!level.isLoaded(n)) continue;
            if (level.getBlockEntity(n) instanceof HeatPipeBlockEntity
                    && HeatPipeBlock.isConnected(level.getBlockState(n), d.getOpposite()) && seen.add(n)) {
                queue.add(n);
            }
        }
        int pipes = 0, venting = 0, condensers = 0, generators = 0, openEnds = 0, consumers = 0;
        double maxPipeTemp = ReactorPhysics.AMBIENT_TEMPERATURE;
        while (!queue.isEmpty() && pipes < MAX_PIPES) {
            BlockPos p = queue.poll();
            if (!(level.getBlockEntity(p) instanceof HeatPipeBlockEntity pipe)) continue;
            BlockState state = pipe.getBlockState();
            pipes++;
            maxPipeTemp = Math.max(maxPipeTemp, pipe.getTemperature());
            openEnds += HeatPipeBlock.openEnds(state).size();
            pipe.setCirculation(until);
            if (until > 0) {
                if (pipe.getTemperature() >= ReactorPhysics.BOILING_POINT) venting += HeatPipeBlock.openEnds(state).size();
                if (state.hasProperty(HeatPipeBlock.WATERLOGGED) && state.getValue(HeatPipeBlock.WATERLOGGED)) condensers++;
            }
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (seen.contains(n) || !level.isLoaded(n)) continue;
                BlockEntity be = level.getBlockEntity(n);
                if (be instanceof HeatPipeBlockEntity) {
                    if (HeatPipeBlock.isConnected(state, d) && HeatPipeBlock.isConnected(be.getBlockState(), d.getOpposite())) {
                        seen.add(n);
                        queue.add(n);
                    }
                } else if (be instanceof SteamGeneratorBlockEntity sg) {
                    if (seen.add(n)) {
                        sg.setPrimaryFlow(until);
                        generators++;
                        if (sg.isFormed()) consumers++;
                    }
                } else if (be instanceof com.fissioncore.blockentity.SteamGeneratorCasingBlockEntity casing) {
                    seen.add(n);
                    SteamGeneratorBlockEntity sg = casing.getController();
                    if (sg != null && seen.add(sg.getBlockPos())) {
                        sg.setPrimaryFlow(until);
                        generators++;
                        if (sg.isFormed()) consumers++;
                    }
                } else if (be instanceof WaterRadiatorBlockEntity radiator) {
                    seen.add(n);
                    radiator.setPrimaryFlow(until);
                    condensers++;
                    consumers++;
                }
            }
        }
        return new Scan(pipes, venting, condensers, generators, openEnds, consumers, maxPipeTemp);
    }
}
