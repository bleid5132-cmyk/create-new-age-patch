package com.fissioncore.block;

import net.minecraft.world.level.block.Block;

/**
 * Machined graphite moderator block placed inside the reactor cavity. Each moderator block horizontally adjacent
 * to a Create: New Age Reactor Rod raises that rod's heat output by {@code ReactorPhysics.MODERATOR_BONUS_PER_SIDE}.
 */
public class GraphiteModeratorBlock extends Block {
    public GraphiteModeratorBlock(Properties properties) {
        super(properties);
    }
}
