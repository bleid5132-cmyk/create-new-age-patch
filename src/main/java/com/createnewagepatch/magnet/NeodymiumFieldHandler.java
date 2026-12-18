package com.createnewagepatch.magnet;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.pylon.PylonRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * v1.2.19: magnetic field of the Neodymium Magnet affects players within 4.0 blocks (survival / adventure only).
 * While inside the field the player gets Slowness II and Nausea (refreshed periodically, no particles).
 * The scan runs once every {@link #CHECK_INTERVAL} ticks per player over a small [-4, +4] box, so the TPS cost is negligible.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID)
public final class NeodymiumFieldHandler {
    public static final double RADIUS = 4.0;
    private static final double RADIUS_SQR = RADIUS * RADIUS;
    private static final int CHECK_INTERVAL = 10;

    private NeodymiumFieldHandler() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Level level = player.level();
        if (level.isClientSide()) {
            return;
        }
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        if (Math.floorMod(player.tickCount + player.getId(), CHECK_INTERVAL) != 0) {
            return;
        }
        if (isNearNeodymiumMagnet(level, player.position())) {
            // ambient = true, visible (particles) = false, showIcon = true
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, true, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, true, false, true));
        }
    }

    /** True if any neodymium magnet block centre is within 4.0 blocks of {@code pos}. */
    public static boolean isNearNeodymiumMagnet(Level level, Vec3 pos) {
        BlockPos center = BlockPos.containing(pos);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    if (cursor.distToCenterSqr(pos.x, pos.y, pos.z) <= RADIUS_SQR
                            && level.getBlockState(cursor).is(PylonRegistry.NEODYMIUM_MAGNET.get())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
