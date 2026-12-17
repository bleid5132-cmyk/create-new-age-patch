package com.fissioncore.block;

import com.fissioncore.multiblock.ReactorPhysics;
import net.minecraft.util.StringRepresentable;

public enum HeatLevel implements StringRepresentable {
    COLD("cold"), WARM("warm"), HOT("hot");

    private final String name;

    HeatLevel(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    /** &lt;250 ˚T cold, 250-650 ˚T warm, &gt;650 ˚T hot. */
    public static HeatLevel fromTemperature(double t) {
        if (t > ReactorPhysics.OVERHEAT) return HOT;
        if (t >= 250.0) return WARM;
        return COLD;
    }
}
