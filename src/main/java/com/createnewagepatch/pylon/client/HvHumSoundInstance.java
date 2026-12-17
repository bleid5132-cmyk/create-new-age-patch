package com.createnewagepatch.pylon.client;

import com.createnewagepatch.pylon.IHvEndpoint;
import com.createnewagepatch.pylon.PylonRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

/**
 * Soft, pleasant looping electrical-panel hum anchored to an energized HV endpoint (pylon top or HV connector).
 * Fades in once when power starts flowing, then holds a steady constant volume for as long as power flows
 * (server-side hysteresis on the energized flag prevents flicker), and fades out only when flow ceases or the block is removed.
 */
public class HvHumSoundInstance extends AbstractTickableSoundInstance {
    /** Low, pleasant volume (quieter than a real electrical panel, never grating). */
    private static final float MAX_VOLUME = 0.14F;
    private static final float FADE_STEP = 0.008F;

    private final BlockPos pos;
    private final Level boundLevel;

    public HvHumSoundInstance(Level level, BlockPos pos) {
        super(PylonRegistry.HV_HUM.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.pos = pos.immutable();
        this.boundLevel = level;
        this.x = pos.getX() + 0.5;
        this.y = pos.getY() + 0.5;
        this.z = pos.getZ() + 0.5;
        this.looping = true;
        this.delay = 0;
        this.attenuation = Attenuation.LINEAR;
        this.volume = 0.01F;
        // Tiny deterministic pitch offset so adjacent towers blend naturally
        this.pitch = 0.98F + (Math.floorMod(pos.hashCode(), 5) * 0.01F);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || level != boundLevel || !level.isLoaded(pos)) {
            finish();
            return;
        }
        boolean active = level.getBlockEntity(pos) instanceof IHvEndpoint ep
                && !ep.getConnections().isEmpty()
                && ep.isEnergized();

        if (active && mc.player != null && mc.player.distanceToSqr(x, y, z) > 28.0 * 28.0) {
            active = false;
        }

        if (active) {
            // Steady, constant low volume while power flows: no periodic dips or fades.
            volume = Math.min(MAX_VOLUME, volume + FADE_STEP);
        } else {
            volume = Math.max(0.0F, volume - FADE_STEP);
            if (volume <= 0.002F) {
                finish();
            }
        }
    }

    private void finish() {
        volume = 0.0F;
        stop();
        HvHumSoundManager.remove(pos, this);
    }
}
