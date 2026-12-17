package com.fissioncore.multiblock;

/**
 * All balance constants and formulas of FissionCore.
 * 1 thermal tick = 20 game ticks = 1 second. Heat is measured in heat units (HU).
 * <p><b>Temperatures are in Create: New Age degrees T (˚T)</b>, the same unit and the same numbers the Engineer's
 * Goggles show on Create: New Age blocks. Rod temperatures are the live {@code ReactorRodBlockEntity.heat} values.</p>
 */
public final class ReactorPhysics {
    private ReactorPhysics() {}

    // --- timing ---
    public static final int THERMAL_TICK_INTERVAL = 20;

    // --- primary water coolant loop (PWR, v0.3.1) ---
    /** Coolant water tank of the reactor (mB of water). */
    public static final int COOLANT_CAPACITY = 16000;
    /** From this level on the pumps run at full flow (rod -> water heat transfer 100 %). */
    public static final int COOLANT_FULL_FLOW = 4000;
    /** Rod -> exchanger transfer factor with no circulating water (dry core / stopped pumps). */
    public static final double COOLANT_DRY_TRANSFER = 0.1;
    /** mB/s of primary water lost as steam through every open end of a steaming (>= 100 ˚T) circulating heat pipe. */
    /** mB/s per open steaming pipe end at 100 ˚T ... */
    public static final double COOLANT_VENT_LOSS = 250.0;
    /** ... rising to this at 1000 ˚T and above (rapid boil-off of an open vent). */
    public static final double COOLANT_VENT_LOSS_HOT = 350.0;
    /** mB/s of vented steam condensed back by each water radiator / waterlogged pipe / steam generator of the loop. */
    public static final double COOLANT_CONDENSER_RETURN = 4.0;
    /** Water that keeps one rod submerged (taken back when a bucket scoops it off a rod). */
    public static final int COOLANT_PER_ROD = 1000;
    /** A circulation stamp lasts this long; ports renew it every thermal tick. */
    public static final int LOOP_HOLD_TICKS = 30;

    // --- multiblock steam generator (3x3xH, v0.3.1) ---
    public static final int SG_MIN_HEIGHT = 3;
    public static final int SG_MAX_HEIGHT = 12;
    /** Secondary water per tube level (H - 2). */
    public static final int SG_WATER_PER_LEVEL = 8000;
    /** Bonus per interior heat pipe tube / water block of the central column. */
    public static final double SG_PIPE_BONUS = 0.25;
    public static final double SG_WATER_BONUS = 0.10;
    /** Secondary make-up water: mB/s per adjacent water source block, condensate per adjacent water radiator. */
    public static final int SG_SOURCE_MAKEUP = 25;
    public static final int SG_RADIATOR_CONDENSATE = 50;

    // --- temperatures of the heat network (˚T, Create: New Age scale: heat pipes idle at 0 ˚T) ---
    public static final double AMBIENT_TEMPERATURE = 0.0;
    public static final double NORMAL_MIN = 300.0;
    public static final double OVERHEAT = 650.0;
    public static final double CRITICAL = 900.0;
    public static final double MELTDOWN = 1200.0;
    /** Auto-SCRAM threshold (stops the reactor, control rods 100 %). */
    public static final double AUTO_SCRAM = OVERHEAT;
    /** Rod cladding runs hotter than the core: +0.5 ˚T per HU/s produced by that rod. */
    public static final double ROD_TEMP_PER_HU = 0.5;
    /** Seconds above {@link #MELTDOWN} before the core turns into corium (no explosion). */
    public static final int MELTDOWN_SECONDS = 20;

    // --- fuel: exclusively Create: New Age (nuclear_fuel via the Reactor Fuel Acceptor) ---
    /**
     * Heat of one working Create: New Age Reactor Rod inside the formed reactor at 0 % control rod insertion, HU/s
     * (CNA default: 30 heat/tick = 600 CNA heat/s, converted with {@link #CNA_HEAT_TO_HU}).
     */
    public static final double HEAT_PER_ROD_BLOCK = 200.0;
    /** Default Create: New Age "ReactorRodHeat" server config value (heat per tick per rod). */
    public static final double CNA_DEFAULT_ROD_HEAT_PER_TICK = 30.0;
    /** Conversion of Create: New Age rod heat into FissionCore heat units: 600 CNA heat/s -> 200 HU/s. */
    public static final double CNA_HEAT_TO_HU = HEAT_PER_ROD_BLOCK / (CNA_DEFAULT_ROD_HEAT_PER_TICK * 20.0);
    /** Negative temperature reactivity coefficient (per ˚T above NORMAL_MIN). */
    public static final double TEMPERATURE_COEFFICIENT = 0.0004;
    public static final double MIN_FEEDBACK = 0.4;
    public static final int CONTROL_ROD_STEP = 10;

    // --- thermal capacities (HU per ˚T) and conduction ---
    public static final double REACTOR_CAPACITY = 1000.0;
    /** Extra thermal mass of the formed multiblock per Fuel Rod block. */
    public static final double REACTOR_CAPACITY_PER_ROD_BLOCK = 100.0;
    public static final double PIPE_CAPACITY = 100.0;
    public static final double STEAM_GENERATOR_CAPACITY = 200.0;
    public static final double CONDUCTANCE = 40.0;
    /** Passive loss of the reactor shell to the air, HU/s per ˚T above ambient. */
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

    /** Fraction of the captured rod heat that reaches the core: (1 - insertion) * temperature feedback. */
    public static double powerFraction(double insertion, double t) {
        return (1.0 - insertion) * reactivityFeedback(t);
    }

    public static double reactorCapacity(int fuelRodBlocks) {
        return REACTOR_CAPACITY + REACTOR_CAPACITY_PER_ROD_BLOCK * Math.max(0, fuelRodBlocks);
    }

    /** Heat pipe running THROUGH water (waterlogged): 500 HU/s at 1000 ˚T. */
    public static final double PIPE_IMMERSED_COOLING = 500.0;
    /** Each vanilla water block touching a heat pipe on any of its 6 sides: +250 HU/s at 1000 ˚T. */
    public static final double PIPE_WATER_CONTACT_COOLING = 250.0;

    /**
     * Direct water cooling of one heat pipe block, HU per thermal tick:
     * (waterlogged ? 500 : 0) + 250 * adjacentWaterBlocks, scaled by T_pipe / 1000.
     * Trough (waterlogged + 2 side contacts) = 1000 HU/s @ 1000 ˚T; waterlogged + 4 contacts = 1500 HU/s @ 1000 ˚T.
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

    // =================================================================== Create: New Age reactor rods (˚T)
    /** {@code ReactorRodBlockEntity.maxHeat()}: a rod explodes above maxHeat x overheatingMultiplier (26000 ˚T). */
    public static final double CNA_ROD_MAX_HEAT = 26000.0;
    /** Above 16000 x overheatingMultiplier a CNA rod loses {@code ReactorRodHeatLoss} (25) ˚T per tick. */
    public static final double CNA_ROD_HEAT_LOSS_START = 16000.0;
    /** Our overheat warning: CNA's own overheating zone. */
    public static final double ROD_WARN = 16000.0;
    /** Auto-SCRAM: well below the CNA explosion (77 %). */
    public static final double ROD_AUTO_SCRAM = 20000.0;
    /** Critical: CNA goggles turn red at 90 % of maxHeat. */
    public static final double ROD_CRITICAL = 23400.0;
    /** Safety vent: excess rod heat above this is vented (never reaches the 26000 ˚T explosion). */
    public static final double ROD_VENT_CAP = 25000.0;
    /** Fraction of (rod - core) that flows from every rod into the core (heat exchanger) per game tick. */
    public static final double ROD_TO_CORE_TRANSFER = 0.0025;
    /** HU carried by 1 ˚T of rod heat (600 ˚T/s of one rod = 200 HU/s). */
    public static final double ROD_HU_PER_T = CNA_HEAT_TO_HU;
    /** Passive rod loss per tick while running (tiny: a reactor still needs cooling). */
    public static final double ROD_PASSIVE_RUNNING = 0.0;
    /** STOP / SCRAM / no redstone: fuel is withdrawn and the rods cool down smoothly (fraction per tick + minimum). */
    /** Slow passive cooldown of a rod that is not fissioning: 0.08 %/tick when dry ... */
    public static final double ROD_COOLDOWN_RATE = 0.0008;
    /** ... 0.15 %/tick while the stopped rod stands in water. */
    public static final double ROD_COOLDOWN_RATE_WET = 0.0015;
    public static final double ROD_COOLDOWN_MIN = 0.4;
    public static final double ROD_COOLDOWN_MIN_WET = 0.5;

    // --- steam pressure (v0.3.3) ---
    public static final double PRESSURE_MAX = 5000.0;
    public static final double PRESSURE_WARN = 4000.0;
    /** atm/s rise with no steam escape at full rod power. */
    public static final double PRESSURE_RISE_BASE = 60.0;
    /** Safe operating pressure of a relieved loop at full power (scales with rod power and heat). */
    public static final double PRESSURE_RELIEVED_FULL = 1500.0;
    /** atm/s bleed-down when the reactor is off or below 100 ˚T. */
    public static final double PRESSURE_BLEED = 150.0;
    /** Explosion power at 5000 atm: 5 creepers (creeper = 3.0). */
    public static final float PRESSURE_EXPLOSION_POWER = 15.0F;

    // =================================================================== FissionCore native reactor rods (v0.3.0)
    /** Max heat of a {@code fissioncore:reactor_rod}: the goggles print heat / 26000 ˚T. Held here for 20 s = corium. */
    public static final double ROD_MAX_HEAT = 26000.0;
    /** ˚T a fissioning rod gains per tick at 0 % control-rod insertion (same rate as a Create: New Age rod). */
    public static final double ROD_HEAT_PER_TICK = 30.0;
    /** Above {@link #ROD_WARN} a rod sheds this much ˚T per tick by itself. */
    public static final double ROD_SELF_LOSS = 10.0;
    /** Ticks a rod may sit at {@link #ROD_MAX_HEAT} before it melts into corium (20 s). */
    public static final int ROD_MELTDOWN_TICKS = 400;

    /** Native rods use a fixed scale (no external config): always 1. */
    public static double cnaOverheatMultiplier() {
        return 1.0;
    }

    /** True when CNA can blow up overheated components (multiplier > 0). */
    public static boolean cnaOverheatingEnabled() {
        try {
            return org.antarcticgardens.cna.config.CNAConfig.getServer().overheatingMultiplier.get() > 0;
        } catch (Throwable t) {
            return true;
        }
    }

    /** Create: New Age server config {@code ReactorRodHeat}: ˚T added per tick by a fuelled rod (default 30). */
    public static double cnaRodHeatPerTick() {
        try {
            return org.antarcticgardens.cna.config.CNAConfig.getServer().nuclearReactorRodHeat.get();
        } catch (Throwable t) {
            return CNA_DEFAULT_ROD_HEAT_PER_TICK;
        }
    }

    /** Reactor zone from the hottest rod (˚T), thresholds scaled by the CNA overheating multiplier. */
    public static Zone rodZone(double t, double m) {
        if (t >= ROD_MAX_HEAT * m) return Zone.MELTDOWN;
        if (t >= ROD_CRITICAL * m) return Zone.CRITICAL;
        if (t >= ROD_WARN * m) return Zone.OVERHEAT;
        if (t >= 1000.0) return Zone.NORMAL;
        return Zone.COLD;
    }

    /** "26000" — the exact integer ˚T value (Create: New Age goggles show the same number as 26.0K). */
    public static String fmtT(double v) {
        return String.format(java.util.Locale.ROOT, "%.0f", v);
    }

    public static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.0f", v);
    }
}
