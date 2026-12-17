package com.createnewagepatch.heat;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;

/**
 * Whole-network thermal bus of High-Speed Heat Pipes.
 *
 * Create: New Age moves heat only by local averaging: every heat block (pipe, vent, Stirling engine...) calls
 * HeatBlockEntity.transferAround once per 20 ticks, setting itself and its connected neighbours to their mean.
 * Heat therefore diffuses roughly one block per second and the flow through a long pipe run shrinks with its length.
 *
 * Here, once per tick, the first fast pipe of a connected run that ticks (all others are skipped for that tick,
 * so the work is O(N) and never runs twice):
 *  1. finds the whole connected fast-pipe run (BFS, up to {@link #MAX_PIPES}) and every adjacent CNA heat block
 *     (same connection rule as CNA's HeatPipeBlock: instanceof HeatBlockEntity && canConnect(direction));
 *  2. exchanges heat with every adjacent block toward the pairwise equilibrium between that block and the whole
 *     run (pulls from hotter sources like reactor vents / rods / heaters, pushes into cooler sinks like the
 *     Stirling engine) - strictly conserved: what one side gains the other loses, nothing drops below 0 and a sink
 *     is never pushed past 95 % of its own overheat limit;
 *  3. sets every pipe of the run to the exact conserved average heat.
 */
public final class FastHeatNetwork {
    private FastHeatNetwork() {}

    public static final int MAX_PIPES = 128;
    /** Fraction of the gap to the pairwise equilibrium closed per tick (CNA: 100 % once per 20 ticks per hop). */
    private static final float RATE = 0.5F;

    private static final class Processed {
        long time = Long.MIN_VALUE;
        final LongOpenHashSet done = new LongOpenHashSet();
    }

    private static final Map<Level, Processed> PROCESSED = new WeakHashMap<>();

    static void tick(FastHeatPipeBlockEntity origin) {
        Level level = origin.getLevel();
        if (level == null || level.isClientSide) return;
        long time = level.getGameTime();
        Processed processed = PROCESSED.computeIfAbsent(level, l -> new Processed());
        if (processed.time != time) {
            processed.time = time;
            processed.done.clear();
        }
        if (processed.done.contains(origin.getBlockPos().asLong())) return;

        // 1. BFS over the connected fast-pipe run + collect adjacent CNA heat blocks (deduplicated by position).
        List<FastHeatPipeBlockEntity> pipes = new ArrayList<>();
        Map<Long, HeatBlockEntity> endpoints = new LinkedHashMap<>();
        LongOpenHashSet visited = new LongOpenHashSet();
        ArrayDeque<FastHeatPipeBlockEntity> queue = new ArrayDeque<>();
        visited.add(origin.getBlockPos().asLong());
        queue.add(origin);
        while (!queue.isEmpty()) {
            FastHeatPipeBlockEntity pipe = queue.poll();
            pipes.add(pipe);
            processed.done.add(pipe.getBlockPos().asLong());
            for (Direction dir : Direction.values()) {
                BlockPos other = pipe.getBlockPos().relative(dir);
                long key = other.asLong();
                if (visited.contains(key) || !level.isLoaded(other)) continue;
                BlockEntity be = level.getBlockEntity(other);
                if (be instanceof FastHeatPipeBlockEntity next) {
                    if (processed.done.contains(key) || pipes.size() + queue.size() >= MAX_PIPES) {
                        // an already-processed or overflow run: exchange with it like any other CNA heat block
                        endpoints.putIfAbsent(key, next);
                        continue;
                    }
                    visited.add(key);
                    queue.add(next);
                } else if (be instanceof HeatBlockEntity heat && !be.isRemoved() && heat.canConnect(dir)) {
                    endpoints.putIfAbsent(key, heat);
                }
            }
        }

        int n = pipes.size();
        double total = 0.0;
        for (FastHeatPipeBlockEntity pipe : pipes) total += pipe.heat;

        // 2. exchange with every adjacent heat block, strictly conserved.
        double pulled = 0.0;
        double pushed = 0.0;
        float overheatMul = overheatMultiplier();
        for (HeatBlockEntity e : endpoints.values()) {
            double avg = total / n;
            double eh = e.getHeat();
            double eq = (avg * n + eh) / (n + 1);
            double delta = (eh - eq) * RATE;
            if (delta > 0.0) {
                delta = Math.min(delta, Math.max(0.0, eh));
                if (delta <= 1.0E-4) continue;
                e.addHeat((float) -delta);
                total += delta;
                pulled += delta;
            } else if (delta < 0.0) {
                double give = -delta;
                if (overheatMul > 0.0F) {
                    double cap = e.maxHeat() * overheatMul * 0.95 - eh;
                    give = Math.min(give, Math.max(0.0, cap));
                }
                give = Math.min(give, total);
                if (give <= 1.0E-4) continue;
                e.addHeat((float) give);
                total -= give;
                pushed += give;
            }
        }

        // 3. every pipe of the run gets the exact conserved average.
        float avg = (float) Math.max(0.0, total / n);
        float inPs = (float) pulled * 20.0F;
        float outPs = (float) pushed * 20.0F;
        boolean save = time % 20L == 0L;
        for (FastHeatPipeBlockEntity pipe : pipes) {
            pipe.heat = avg;
            pipe.networkSize = n;
            pipe.endpoints = endpoints.size();
            pipe.inPerSecond += (inPs - pipe.inPerSecond) * 0.1F;
            pipe.outPerSecond += (outPs - pipe.outPerSecond) * 0.1F;
            if (save) pipe.setChanged();
            pipe.syncIfNeeded(time);
        }
    }

    private static float overheatMultiplier() {
        try {
            return CNAConfig.getServer().overheatingMultiplier.get().floatValue();
        } catch (Throwable t) {
            return 1.0F;
        }
    }
}
