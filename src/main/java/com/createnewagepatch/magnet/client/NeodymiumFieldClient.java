package com.createnewagepatch.magnet.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.magnet.NeodymiumFieldHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * v1.2.19 client side of the Neodymium Magnet field: tracks continuous exposure of the local player.
 * From the 4th second (80 ticks) of exposure: ringing in the ears (looping sound) and electromagnetic
 * static / ripple over the screen, both ramping in over the next 2 seconds (40 ticks).
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class NeodymiumFieldClient {
    public static final int EFFECT_START_TICKS = 80;
    private static final int RAMP_TICKS = 40;
    private static final int MAX_EXPOSURE = 200;
    private static final float MAX_SOUND_VOLUME = 0.45F;

    private static int exposureTicks = 0;
    private static long frameCounter = 0;
    private static NeodymiumTinnitusSoundInstance sound;

    private NeodymiumFieldClient() {}

    public static int getExposureTicks() {
        return exposureTicks;
    }

    /** 0 before 4 s of exposure, ramps linearly to 1 over the next 2 s. */
    public static float getIntensity() {
        if (exposureTicks < EFFECT_START_TICKS) {
            return 0.0F;
        }
        return Mth.clamp((exposureTicks - EFFECT_START_TICKS) / (float) RAMP_TICKS, 0.0F, 1.0F);
    }

    static float getSoundVolume() {
        return MAX_SOUND_VOLUME * getIntensity();
    }

    static void onSoundStopped(NeodymiumTinnitusSoundInstance instance) {
        if (sound == instance) {
            sound = null;
        }
    }

    private static void reset() {
        exposureTicks = 0;
        if (sound != null) {
            Minecraft.getInstance().getSoundManager().stop(sound);
            sound = null;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
            exposureTicks = 0;
        } else if (NeodymiumFieldHandler.isNearNeodymiumMagnet(mc.level, player.position())) {
            exposureTicks = Math.min(MAX_EXPOSURE, exposureTicks + 1);
        } else {
            exposureTicks = Math.max(0, exposureTicks - 4);
        }

        if (exposureTicks >= EFFECT_START_TICKS) {
            if (sound == null || sound.isStopped()) {
                sound = new NeodymiumTinnitusSoundInstance(player);
                mc.getSoundManager().play(sound);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        float intensity = getIntensity();
        if (intensity <= 0.0F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        frameCounter++;
        long time = mc.level != null ? mc.level.getGameTime() : frameCounter;

        // 1) animated horizontal scanline wave bands drifting downwards
        int bands = 3;
        for (int b = 0; b < bands; b++) {
            double phase = (time * 0.9 + b * (h / (double) bands)) % h;
            int y = (int) phase;
            int thickness = 2 + b;
            int alpha = (int) (intensity * (38 + 14 * Math.sin((time + b * 7) * 0.35)));
            alpha = Mth.clamp(alpha, 8, 70);
            int color = ((b % 2 == 0) ? 0x66E0FF : 0xC080FF) | (alpha << 24);
            g.fill(0, y, w, Math.min(h, y + thickness), color);
            // slight horizontal offset ghost line for a ripple feel
            int shift = (int) (Math.sin((time + b * 3) * 0.5) * 6);
            g.fill(Math.max(0, shift), Math.min(h - 1, y + thickness), Math.min(w, w + shift), Math.min(h, y + thickness + 1),
                    0xFFFFFF | ((alpha / 2) << 24));
        }
        // faint full-screen scanlines
        int lineAlpha = (int) (intensity * 14);
        for (int y = (int) (time % 3); y < h; y += 3) {
            g.fill(0, y, w, y + 1, 0x000000 | (lineAlpha << 24));
        }

        // 2) deterministic per-frame pseudo-random static grain
        int grains = (int) (intensity * (w * h) / 220);
        long seed = frameCounter * 0x9E3779B97F4A7C15L ^ (time * 0x632BE59BD9B4E019L);
        for (int i = 0; i < grains; i++) {
            seed ^= seed << 13;
            seed ^= seed >>> 7;
            seed ^= seed << 17;
            int gx = (int) Math.floorMod(seed, w);
            int gy = (int) Math.floorMod(seed >>> 20, h);
            int gw = 1 + (int) Math.floorMod(seed >>> 40, 3);
            int gh = 1 + (int) Math.floorMod(seed >>> 44, 2);
            int kind = (int) Math.floorMod(seed >>> 48, 4);
            int rgb = switch (kind) {
                case 0 -> 0xB8F4FF; // cyan
                case 1 -> 0xFFFFFF; // white
                case 2 -> 0x101018; // dark
                default -> 0xD0A0FF; // purple
            };
            int alpha = (int) (intensity * (40 + Math.floorMod(seed >>> 52, 70)));
            g.fill(gx, gy, Math.min(w, gx + gw), Math.min(h, gy + gh), rgb | (Mth.clamp(alpha, 0, 140) << 24));
        }

        // 3) pulsing purple-cyan magnetic vignette at the screen edges
        float pulse = 0.75F + 0.25F * (float) Math.sin(time * 0.25);
        int vig = (int) (intensity * pulse * 110);
        int depth = Math.max(12, Math.min(w, h) / 7);
        int edge = 0x5A2AA0 | (vig << 24);
        int clear = 0x20C0E0;
        g.fillGradient(0, 0, w, depth, edge, clear);
        g.fillGradient(0, h - depth, w, h, clear, edge);
        for (int i = 0; i < depth; i += 2) {
            int a = (int) (vig * (1.0F - i / (float) depth));
            g.fill(i, 0, i + 2, h, 0x5A2AA0 | (a << 24));
            g.fill(w - i - 2, 0, w - i, h, 0x5A2AA0 | (a << 24));
        }
    }
}
