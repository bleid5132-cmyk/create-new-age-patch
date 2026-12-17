package com.createnewagepatch;

/** Shared constants and helpers for the per-engine target heat (slider value). */
public final class StirlingHeat {
    public static final int MIN = 100;
    public static final int MAX = 3000;
    public static final int STEP = 50;
    public static final String NBT_KEY = "CnaPatchTargetHeat";
    /** Create: New Age block id of the Stirling Engine. */
    public static final String STIRLING_ENGINE_ID = "create_new_age:stirling_engine";

    private StirlingHeat() {}

    public static int clamp(int value) {
        return Math.max(MIN, Math.min(MAX, value));
    }

    /** Snaps to the slider step and clamps into 100..3000. */
    public static int snap(int value) {
        int snapped = Math.round(value / (float) STEP) * STEP;
        return clamp(snapped);
    }

    /** Output multiplier relative to the vanilla CNA engine (100 T). */
    public static float multiplier(int targetHeat) {
        return clamp(targetHeat) / 100.0F;
    }

    /** Stress capacity (SU) at full tier: vanilla 32 SU/RPM * 32 RPM = 1024 SU at 100 T, scaled linearly. */
    public static float fullStress(int targetHeat) {
        return 32.0F * 32.0F * multiplier(targetHeat);
    }

    /** Stress capacity (SU) at the low tier (16 RPM). */
    public static float lowStress(int targetHeat) {
        return 32.0F * 16.0F * multiplier(targetHeat);
    }
}
