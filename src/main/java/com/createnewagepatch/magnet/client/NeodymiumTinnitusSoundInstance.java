package com.createnewagepatch.magnet.client;

import com.createnewagepatch.pylon.PylonRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/**
 * Looping "ringing in the ears" sound of the Neodymium Magnet field (relative to the listener, no attenuation).
 * Volume follows {@link NeodymiumFieldClient#getSoundVolume()} and the sound stops itself once exposure drops.
 */
public class NeodymiumTinnitusSoundInstance extends AbstractTickableSoundInstance {
    private final LocalPlayer player;

    public NeodymiumTinnitusSoundInstance(LocalPlayer player) {
        super(PylonRegistry.NEODYMIUM_TINNITUS.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
        this.player = player;
        this.looping = true;
        this.delay = 0;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
        this.volume = 0.01F;
        this.pitch = 1.0F;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        float target = NeodymiumFieldClient.getSoundVolume();
        if (mc.player != player || mc.level == null || target <= 0.0F) {
            volume = 0.0F;
            stop();
            NeodymiumFieldClient.onSoundStopped(this);
            return;
        }
        x = player.getX();
        y = player.getY();
        z = player.getZ();
        // smooth approach towards the target volume
        volume += (target - volume) * 0.25F;
    }
}
