package com.fissioncore.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Discrete thermal diffusion between adjacent {@link IHeatNode}s.
 * Every thermal tick (20 game ticks = 1 s) each pair exchanges dQ = k * (T_A - T_B),
 * clamped so that the pair never overshoots its common equilibrium temperature.
 * Each pair is processed exactly once: only by the node with the smaller BlockPos.
 */
public final class ThermalNetwork {
    private ThermalNetwork() {}

    public static boolean isThermalTick(Level level) {
        return level.getGameTime() % ReactorPhysics.THERMAL_TICK_INTERVAL == 0;
    }

    public static IHeatNode getNode(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof IHeatNode node ? node : null;
    }

    /** Transfers heat from a to b (negative result = b to a). */
    public static double exchange(IHeatNode a, IHeatNode b, double conductance) {
        double dT = a.getTemperature() - b.getTemperature();
        if (Math.abs(dT) < 1.0E-4) return 0.0;
        double ca = a.getThermalCapacity();
        double cb = b.getThermalCapacity();
        double q = conductance * dT;
        double equilibriumLimit = dT * ca * cb / (ca + cb);
        if (Math.abs(q) > Math.abs(equilibriumLimit)) q = equilibriumLimit;
        a.setTemperature(a.getTemperature() - q / ca);
        b.setTemperature(b.getTemperature() + q / cb);
        a.onHeatTransferred(-q);
        b.onHeatTransferred(q);
        return q;
    }

    /** Diffuses heat between {@code self} and every connected neighbour this node "owns". Returns net heat sent out. */
    public static double diffuse(Level level, BlockPos pos, IHeatNode self) {
        double out = 0.0;
        for (Direction dir : Direction.values()) {
            if (!self.canConnectHeat(dir)) continue;
            BlockPos other = pos.relative(dir);
            if (pos.compareTo(other) >= 0) continue; // the other node handles this link
            IHeatNode node = getNode(level, other);
            if (node == null || !node.canConnectHeat(dir.getOpposite())) continue;
            if (!self.acceptsHeatFlow() || !node.acceptsHeatFlow()) continue;
            out += exchange(self, node, ReactorPhysics.CONDUCTANCE);
        }
        return out;
    }
}
