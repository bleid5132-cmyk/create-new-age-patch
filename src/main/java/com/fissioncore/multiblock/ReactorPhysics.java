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
    /**
     * Base heat of one working Create: New Age Reactor Rod inside the formed multiblock, HU/s
     * (CNA default: 30 heat/tick = 600 CNA heat/s, converted with {@link #CNA_HEAT_TO_HU}).
     * A full 3-tier column = 600 HU/s, like the old single-block reactor.
     */
    public static final double HEAT_PER_ROD_BLOCK = 200.0;
    /** Default Create: New Age "ReactorRodHeat" server config value (heat per tick per rod). */
    public static final double CNA_DEFAULT_ROD_HEAT_PER_TICK = 30.0;
    /** Conversion of Create: New Age rod heat into FissionCore heat units: 600 CNA heat/s -> 200 HU/s. */
    public static final double CNA_HEAT_TO_HU = HEAT_PER_ROD_BLOCK / (CNA_DEFAULT_ROD_HEAT_PER_TICK * 20.0);
    /** Create: New Age fuel units (= rod ticks) per create_new_age:nuclear_fuel item (tag create_new_age:nuclear/energy_28800). */
    public static final int CNA_FUEL_PER_ITEM = 28800;
    /** One durability point of a FissionCore fuel rod item = 1 s of rod operation = 20 Create: New Age fuel ticks. */
    public static final int CNA_FUEL_PER_ROD_POINT = 20;
    /** Heat of a full 3-block vertical fuel column (documentation / tooltips). */
    public static final double HEAT_PER_ROD = HEAT_PER_ROD_BLOCK * 3;
    /** +10 % heat per Graphite Moderator block horizontally adjacent to a Fuel Rod block (max 4 sides = +40 %). */
    public static final double MODERATOR_BONUS_PER_SIDE = 0.10;
    /** Largest possible interior of a 5x7x5 reactor = 3x5x3 = 45 reactor rods (= controller fuel slots). */
    public static final int MAX_FUEL_RODS = 45;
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
    /** Extra thermal mass of the formed multiblock per Fuel Rod block. */
    public static final double REACTOR_CAPACITY_PER_ROD_BLOCK = 100.0;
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

    /** Heat multiplier of one fuel rod block with {@code adjacentModerators} (0..4) horizontal graphite neighbours. */
    public static double rodFactor(int adjacentModerators) {
        return 1.0 + MODERATOR_BONUS_PER_SIDE * Math.max(0, Math.min(4, adjacentModerators));
    }

    /**
     * Multiblock heat output, HU/s: 200 * sum(rod factors of the fuelled rods) * (1 - insertion)
     * * (graphite insert in the controller ? 1.25 : 1) * temperature feedback.
     */
    public static double heatOutput(double moderatedRodSum, double insertion, boolean graphite, double t) {
        return moderatedRodSum * HEAT_PER_ROD_BLOCK * powerFraction(insertion, graphite, t);
    }

    public static double reactorCapacity(int fuelRodBlocks) {
        return REACTOR_CAPACITY + REACTOR_CAPACITY_PER_ROD_BLOCK * Math.max(0, fuelRodBlocks);
    }

    /** Heat pipe running THROUGH water (waterlogged): 500 HU/s at 1000 °C. */
    public static final double PIPE_IMMERSED_COOLING = 500.0;
    /** Each vanilla water block touching a heat pipe on any of its 6 sides: +250 HU/s at 1000 °C. */
    public static final double PIPE_WATER_CONTACT_COOLING = 250.0;

    /**
     * Direct water cooling of one heat pipe block, HU per thermal tick:
     * (waterlogged ? 500 : 0) + 250 * adjacentWaterBlocks, scaled by T_pipe / 1000.
     * Trough (waterlogged + 2 side contacts) = 1000 HU/s @ 1000 °C; waterlogged + 4 contacts = 1500 HU/s @ 1000 °C.
     */
    public static double pipeWaterCooling(double pipeTemperature, boolean waterlogged, int adjacentWater) {
        if (pipeTemperature <= AMBIENT_TEMPERATURE) return 0.0;
        double base = (waterlogged ? PIPE_IMMERSED_COOLING : 0.0) + PIPE_WATER_CONTACT_COOLING * Math.max(0, Math.min(6, adjacentWater));
        return base * (pipeTemperature / WATER_REFERENCE_TEMPERATURE);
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
