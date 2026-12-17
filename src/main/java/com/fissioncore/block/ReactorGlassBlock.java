package com.fissioncore.block;

import net.minecraft.world.level.block.TransparentBlock;

/**
 * Reinforced armored viewing window. Allowed only on the non-edge faces of the side walls so the glowing
 * vertical fuel rod columns inside stay visible. Rendered translucent (see the block model's render_type).
 */
public class ReactorGlassBlock extends TransparentBlock {
    public ReactorGlassBlock(Properties properties) {
        super(properties);
    }
}
