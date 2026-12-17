package com.createnewagepatch.pylon;

import net.minecraft.core.BlockPos;

/** Any FE buffer node participating in HV network energy balancing (pylon bases and HV connectors). */
public interface IHvEnergyNode {
    BlockPos getNodePos();

    int getBufferedEnergy();

    int getBufferCapacity();

    int getAvgOutput();

    /** Accepts FE delivered through the HV network without triggering external-side input memory. */
    int acceptFromNetwork(int amount);
}
