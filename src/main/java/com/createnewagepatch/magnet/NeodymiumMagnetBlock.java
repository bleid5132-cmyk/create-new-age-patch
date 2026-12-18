package com.createnewagepatch.magnet;

import org.antarcticgardens.cna.content.electricity.generation.magnet.ImplementedMagnetBlock;

/**
 * Neodymium Magnet block (magnetic force 14) — upgraded replacement for Fluxuated Magnetite (8)
 * on Create: New Age generator coils, sitting below Netherite Magnet (24).
 * Extends Create: New Age's ImplementedMagnetBlock so GeneratorCoilBlockEntity, MagnetPlacementHelper
 * and native magnetic-force tooltips work seamlessly.
 */
public class NeodymiumMagnetBlock extends ImplementedMagnetBlock {
    public static final int MAGNETIC_STRENGTH = 14;

    public NeodymiumMagnetBlock(Properties properties) {
        super(properties, MAGNETIC_STRENGTH);
    }
}
