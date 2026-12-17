package com.fissioncore.multiblock;

/**
 * All balance constants and formulas of FissionCore.
 * 1 thermal tick = 20 game ticks = 1 second. Heat is measured in heat units (HU).
 */
public final class ReactorPhysics {
    private ReactorPhysics() {}

    // --- timing ---
    public static final int THERMAL_TICK_INTERVAL = 20;

    // --- temperatures (°C) ---
    public static final double AMBIENT_TEMPERATURE = 20.0;
    public static final double NORMAL_MIN = 300.0;
    public static final double OVERHEAT = 650.0;
    public static final double CRITICAL = 900.0;
    public static final double MELTDOWN = 1200.0;
    /** Seconds above {@link #MELTDOWN} before the core turns into corium (no explosion). */
    public static final int MELTDOWN_SECONDS = 30;

    // --- fuel ---
    public static final double HEAT_PER_ROD = 600.0;
    public static final int MAX_FUEL_RODS = 9;
    /** Fuel rod durability = seconds of full-power operation. */
    public static final int FUEL_ROD_LIFETIME = 3600;
    public static final double GRAPHITE_BONUS = 1.25;
    /** Negative temperature reactivity coefficient (per °C above NORMAL_MIN). */
    public static final double TEMPERATURE_COEFFICIENT = 0.0004;
    public static final double MIN_FEEDBACK = 0.4;
    /** Burnup multiplier in the critical zone (fuel cladding degrades). */
    public static final double CRITICAL_BURNUP_MULTIPLIER = 2.0;
    public static final int CONTROL_ROD_STEP = 10;

    // --- thermal capacities (HU per °C) and conduction ---
    public static final double REACTOR_CAPACITY = 1000.0;
    public static final double PIPE_CAPACITY = 100.0;
    public static final double STEAM_GENERATOR_CAPACITY = 200.0;
    public static final double CONDUCTANCE = 40.0;
    /** Passive loss of the reactor shell to the air, HU/s per °C above ambient. */
    public static final double REACTOR_PASSIVE_LOSS = 0.1;

    // --- water radiator ---
    public static final double WATER_BASE_COOLING = 500.0;
    public static final double WATER_REFERENCE_TEMPERATURE = 1000.0;

    // --- steam ---
    public static final double BOILING_POINT = 100.0;
    public static final double STEAM_GENERATOR_MAX_HEAT = 1200.0;
    public static final double STEAM_PER_HEAT = 1.0;
    public static final double WATER_PER_STEAM = 0.1;
    public static final int WATER_TANK_CAPACITY = 8000;
    public static final double STEAM_BUFFER_CAPACITY = 6000.0;

    // --- turbine (Create kinetics) ---
    public static final double TURBINE_STEAM_PER_SECOND = 600.0;
    public static final float TURBINE_MIN_RPM = 64.0F;
    public static final float TURBINE_MAX_RPM = 128.0F;
    public static final float TURBINE_MAX_SU = 32768.0F;
    public static final double TURBINE_NOMINAL_CAPACITY_PER_RPM = TURBINE_MAX_SU / TURBINE_MAX_RPM;
    public static final double TURBINE_MIN_STEAM_FRACTION = 0.05;

    public enum Zone {
        COLD, NORMAL, OVERHEAT, CRITICAL, MELTDOWN;

        public String key() {
            return "fissioncore.zone." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static Zone zone(double t) {
        if (t >= MELTDOWN) return Zone.MELTDOWN;
        if (t >= CRITICAL) return Zone.CRITICAL;
        if (t >= OVERHEAT) return Zone.OVERHEAT;
        if (t >= NORMAL_MIN) return Zone.NORMAL;
        return Zone.COLD;
    }

    /** Effective control rod insertion 0..1: SCRAM = fully inserted, otherwise max(manual, redstone). */
    public static double controlInsertion(int manualPercent, int redstone, boolean scram) {
        if (scram) return 1.0;
        double manual = Math.max(0, Math.min(100, manualPercent)) / 100.0;
        double rs = Math.max(0, Math.min(15, redstone)) / 15.0;
        return Math.max(manual, rs);
    }

    /** Negative temperature feedback (Doppler broadening analogue). */
    public static double reactivityFeedback(double t) {
        if (t <= NORMAL_MIN) return 1.0;
        return Math.max(MIN_FEEDBACK, 1.0 - TEMPERATURE_COEFFICIENT * (t - NORMAL_MIN));
    }

    /** Relative power 0..~1.25 for burnup and heat. */
    public static double powerFraction(double insertion, boolean graphite, double t) {
        return (1.0 - insertion) * (graphite ? GRAPHITE_BONUS : 1.0) * reactivityFeedback(t);
    }

    public static double heatOutput(int activeRods, double insertion, boolean graphite, double t) {
        return activeRods * HEAT_PER_ROD * powerFraction(insertion, graphite, t);
    }

    /** Q_water = 500 * (T_pipe / 1000) HU per thermal tick. */
    public static double waterCooling(double pipeTemperature) {
        if (pipeTemperature <= AMBIENT_TEMPERATURE) return 0.0;
        return WATER_BASE_COOLING * (pipeTemperature / WATER_REFERENCE_TEMPERATURE);
    }

    public static int comparatorLevel(double t) {
        double f = (t - AMBIENT_TEMPERATURE) / (MELTDOWN - AMBIENT_TEMPERATURE);
        return (int) Math.max(0, Math.min(15, Math.round(f * 15)));
    }

    public static double steamFraction(double steamPerSecond) {
        return Math.max(0.0, Math.min(1.0, steamPerSecond / TURBINE_STEAM_PER_SECOND));
    }

    /** 64-128 RPM in steps of 8 RPM (keeps Create network updates rare); 0 without steam. */
    public static float turbineRpm(double steamPerSecond) {
        double f = steamFraction(steamPerSecond);
        if (f < TURBINE_MIN_STEAM_FRACTION) return 0.0F;
        float rpm = (float) (TURBINE_MIN_RPM + (TURBINE_MAX_RPM - TURBINE_MIN_RPM) * f);
        return Math.round(rpm / 8.0F) * 8.0F;
    }

    /** ~32 768 SU per 600 HU/s of steam, rounded to 1024 SU. */
    public static float turbineStressUnits(double steamPerSecond) {
        double f = steamFraction(steamPerSecond);
        if (f < TURBINE_MIN_STEAM_FRACTION) return 0.0F;
        return Math.round(TURBINE_MAX_SU * f / 1024.0F) * 1024.0F;
    }

    public static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.0f", v);
    }
}
