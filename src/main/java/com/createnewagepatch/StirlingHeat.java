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

    /** Stress capacity (SU) at the low tier (half of the full tier). */
    public static float lowStress(int targetHeat) {
        return fullStress(targetHeat) / 2.0F;
    }

    /**
     * Full-tier generated speed: 32 RPM at 100 T, rising linearly to 256 RPM (Create's max speed) at 3000 T.
     */
    public static int fullRpm(int targetHeat) {
        int t = clamp(targetHeat);
        int rpm = Math.round(32.0F + (t - 100) * (224.0F / 2900.0F));
        return Math.max(32, Math.min(256, rpm));
    }

    /** Low-tier generated speed: half of the full-tier speed (16..128 RPM). */
    public static int halfRpm(int targetHeat) {
        return Math.max(16, fullRpm(targetHeat) / 2);
    }

    /**
     * Create multiplies the base capacity by the generated speed, so the base is chosen such that
     * base * fullRpm == fullStress (1024 * T/100).
     */
    public static float stressPerRpm(int targetHeat) {
        return fullStress(targetHeat) / fullRpm(targetHeat);
    }
}
