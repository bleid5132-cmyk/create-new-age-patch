package com.fissioncore.multiblock;

import net.minecraft.core.Direction;

/** A block entity that stores heat and exchanges it with adjacent heat nodes. Temperatures in ˚T, heat in HU. */
public interface IHeatNode {
    double getTemperature();

    void setTemperature(double temperature);

    /** Heat units needed to raise this node by 1 ˚T. */
    double getThermalCapacity();

    boolean canConnectHeat(Direction side);

    /** False while this node must not exchange heat at all (e.g. a heat port without circulating coolant). */
    default boolean acceptsHeatFlow() {
        return true;
    }

    default void addHeat(double heat) {
        if (heat <= 0) return;
        setTemperature(getTemperature() + heat / getThermalCapacity());
    }

    /** Removes up to {@code heat} HU but never cools the node below ambient. Returns the heat actually removed. */
    default double removeHeat(double heat) {
        if (heat <= 0) return 0;
        double available = Math.max(0.0, (getTemperature() - ReactorPhysics.AMBIENT_TEMPERATURE) * getThermalCapacity());
        double removed = Math.min(heat, available);
        setTemperature(getTemperature() - removed / getThermalCapacity());
        return removed;
    }

    /** Called by {@link ThermalNetwork} whenever heat crosses into (positive) or out of (negative) this node. */
    default void onHeatTransferred(double heat) {}
}
