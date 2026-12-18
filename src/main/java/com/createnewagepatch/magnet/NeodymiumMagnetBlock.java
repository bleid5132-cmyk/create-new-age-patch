package com.createnewagepatch.magnet;

import org.antarcticgardens.cna.content.electricity.generation.magnet.ImplementedMagnetBlock;

/**
 * Neodymium Magnet block (magnetic force 72 = 3x Netherite Magnet's 24) for Create: New Age generator coils.
 * Extends Create: New Age's ImplementedMagnetBlock so GeneratorCoilBlockEntity, MagnetPlacementHelper
 * and native magnetic-force tooltips work seamlessly.
 */
public class NeodymiumMagnetBlock extends ImplementedMagnetBlock {
    public static final int MAGNETIC_STRENGTH = 72;

    public NeodymiumMagnetBlock(Properties properties) {
        super(properties, MAGNETIC_STRENGTH);
    }
}
