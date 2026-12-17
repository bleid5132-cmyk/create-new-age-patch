package com.createnewagepatch.pylon;

import net.minecraft.core.BlockPos;

/** Any FE buffer node participating in power-line network energy balancing (pylon bases and connectors). */
public interface IHvEnergyNode {
    BlockPos getNodePos();

    int getBufferedEnergy();

    int getBufferCapacity();

    int getAvgOutput();

    /** Accepts FE delivered through the power-line network without triggering external-side input memory. */
    int acceptFromNetwork(int amount);

    /**
     * True iff real FE moved into, out of, or through this node on the current server tick
     * (allowing a 1-tick tolerance strictly for arbitrary block-entity tick ordering within the same tick).
     */
    boolean flowedThisTick(long currentGameTime);

    /** True iff this node received FE from an external non-power-line source on the current tick. */
    default boolean isSupplyingThisTick(long currentGameTime) {
        return false;
    }

    /** True iff this node delivered FE to an external non-power-line consumer on the current tick. */
    default boolean isConsumingThisTick(long currentGameTime) {
        return false;
    }
}
