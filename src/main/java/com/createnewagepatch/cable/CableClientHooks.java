package com.createnewagepatch.cable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Side-safe hook filled in by the client (see WallCableClient) so common block code can trigger client-only visuals. */
public final class CableClientHooks {
    @FunctionalInterface
    public interface HighlightHook {
        void highlight(Level level, BlockPos pos, Player player);
    }

    public static HighlightHook hiddenCableHighlight = (level, pos, player) -> {};

    private CableClientHooks() {}
}
