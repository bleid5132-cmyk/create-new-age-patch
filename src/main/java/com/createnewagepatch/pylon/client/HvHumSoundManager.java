package com.createnewagepatch.pylon.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Ensures at most one {@link HvHumSoundInstance} plays per energized power-line endpoint within earshot. */
public final class HvHumSoundManager {
    private static final double START_RANGE_SQR = 28.0 * 28.0;
    private static final Map<BlockPos, HvHumSoundInstance> ACTIVE = new HashMap<>();

    private HvHumSoundManager() {}

    public static void ensurePlaying(Level level, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level != level) return;
        double dx = mc.player.getX() - (pos.getX() + 0.5);
        double dy = mc.player.getY() - (pos.getY() + 0.5);
        double dz = mc.player.getZ() - (pos.getZ() + 0.5);
        if (dx * dx + dy * dy + dz * dz > START_RANGE_SQR) return;

        HvHumSoundInstance existing = ACTIVE.get(pos);
        if (existing != null && !existing.isStopped() && mc.getSoundManager().isActive(existing)) return;

        HvHumSoundInstance inst = new HvHumSoundInstance(level, pos);
        ACTIVE.put(pos.immutable(), inst);
        mc.getSoundManager().play(inst);
    }

    static void remove(BlockPos pos, HvHumSoundInstance inst) {
        ACTIVE.remove(pos, inst);
    }
}
