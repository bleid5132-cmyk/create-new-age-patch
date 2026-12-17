package com.createnewagepatch;

/** Shared constants and helpers for the per-engine target heat (slider value). */
public final class StirlingHeat {
    public static final int MIN = 100;
    public static final int MAX = 6000;
    public static final int STEP = 50;
    public static final String NBT_KEY = "CnaPatchTargetHeat";
    /** Create: New Age block id of the Stirling Engine. */
    public static final String STIRLING_ENGINE_ID = "create_new_age:stirling_engine";

    private StirlingHeat() {}

    public static int clamp(int value) {
        return Math.max(MIN, Math.min(MAX, value));
    }

    /** Snaps to the slider step and clamps into 100..6000. */
    public static int snap(int value) {
        int snapped = Math.round(value / (float) STEP) * STEP;
        return clamp(snapped);
    }

    public static final double VANILLA_SU = 1024.0;
    public static final double MAX_SU = 150000.0;

    /**
     * Full-tier total stress capacity (SU): 1024 SU at 100 T, linear up to exactly 150000 SU at 6000 T.
     */
    public static double fullStressExact(int targetHeat) {
        int t = clamp(targetHeat);
        if (t <= MIN) return VANILLA_SU;
        if (t >= MAX) return MAX_SU;
        return Math.round(VANILLA_SU + ((t - 100) / 5900.0) * (MAX_SU - VANILLA_SU));
    }

    /** Output multiplier relative to the vanilla CNA engine (100 T): x1 at 100 T, about x146.5 at 6000 T. */
    public static float multiplier(int targetHeat) {
        return (float) (fullStressExact(targetHeat) / VANILLA_SU);
    }

    /** Stress capacity (SU) at full tier. */
    public static float fullStress(int targetHeat) {
        return (float) fullStressExact(targetHeat);
    }

    /** Stress capacity (SU) actually produced at the low tier (base capacity x half-tier RPM). */
    public static float lowStress(int targetHeat) {
        return stressPerRpm(targetHeat) * halfRpm(targetHeat);
    }

    /**
     * Full-tier generated speed: 32 RPM at 100 T, rising linearly to 256 RPM (Create's max speed) at 6000 T.
     */
    public static int fullRpm(int targetHeat) {
        int t = clamp(targetHeat);
        int rpm = Math.round(32.0F + (t - 100) * (224.0F / 5900.0F));
        return Math.max(32, Math.min(256, rpm));
    }

    /** Low-tier generated speed: half of the full-tier speed (16..128 RPM). */
    public static int halfRpm(int targetHeat) {
        return Math.max(16, fullRpm(targetHeat) / 2);
    }

    /**
     * Create multiplies the base capacity by the generated speed, so the base is chosen such that
     * base * fullRpm == fullStress (1024 SU at 100 T ... 150000 SU at 6000 T).
     */
    public static float stressPerRpm(int targetHeat) {
        return fullStress(targetHeat) / fullRpm(targetHeat);
    }
}
