package com.createnewagepatch.cable;

import org.antarcticgardens.cna.content.electricity.wire.WireType;

/**
 * The four standard Create: New Age wall cable tiers, matching {@link WireType} transfer rates
 * and visual accent palettes.
 */
public enum WallCableTier {
    COPPER("copper_cable", WireType.COPPER, 1024, 0xD07A48, 0xE59866),
    IRON("iron_cable", WireType.OVERCHARGED_IRON, 2048, 0x6ED4EC, 0xB8D0D8),
    GOLD("golden_cable", WireType.OVERCHARGED_GOLD, 4096, 0xF5CC45, 0xFFE885),
    DIAMOND("diamond_cable", WireType.OVERCHARGED_DIAMOND, 8192, 0x4CECE0, 0x9CFBF3);

    private final String id;
    private final WireType wireType;
    private final int baseConductivity;
    private final int primaryColor;
    private final int highlightColor;

    WallCableTier(String id, WireType wireType, int baseConductivity, int primaryColor, int highlightColor) {
        this.id = id;
        this.wireType = wireType;
        this.baseConductivity = baseConductivity;
        this.primaryColor = primaryColor;
        this.highlightColor = highlightColor;
    }

    public String getId() {
        return id;
    }

    public WireType getWireType() {
        return wireType;
    }

    /** Current per-tick FE transfer rate, honoring Create: New Age's conductivity multiplier if available. */
    public int getMaxTransfer() {
        try {
            long c = wireType.getConductivity();
            if (c > 0 && c <= Integer.MAX_VALUE) {
                return (int) c;
            }
        } catch (Throwable ignored) {
            // Fall back to base conductivity if config is not loaded yet.
        }
        return baseConductivity;
    }

    public int getBaseConductivity() {
        return baseConductivity;
    }

    public int getBufferCapacity() {
        return Math.max(baseConductivity * 4, getMaxTransfer() * 4);
    }

    public int getPrimaryColor() {
        return primaryColor;
    }

    public int getHighlightColor() {
        return highlightColor;
    }
}
