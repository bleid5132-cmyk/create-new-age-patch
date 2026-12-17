package com.fissioncore.block;

import net.minecraft.util.StringRepresentable;

/** One side of a heat pipe: nothing, another heat pipe (seamless tube) or a heat device (tube + flanged rim). */
public enum PipeConnection implements StringRepresentable {
    NONE("none"),
    PIPE("pipe"),
    FLANGE("flange");

    private final String name;

    PipeConnection(String name) {
        this.name = name;
    }

    public boolean connected() {
        return this != NONE;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
