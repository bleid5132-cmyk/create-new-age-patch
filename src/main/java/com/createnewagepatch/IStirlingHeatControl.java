package com.createnewagepatch;

/** Duck interface added to Create: New Age's StirlingEngineBlockEntity by mixin. */
public interface IStirlingHeatControl {
    /** Configured full-tier heat consumption in T (100..6000, default 100). */
    int cnap$getTargetHeat();

    /** Sets the target heat (clamped to 100..6000), marks dirty, refreshes stress capacity and syncs to clients. */
    void cnap$setTargetHeat(int value);
}
