package com.createnewagepatch.menu.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Draws the flat custom main menu background (aspect-preserving center crop) and the custom logo. */
public final class MainMenuRenderer {
    private static final int BG_W = 1920;
    private static final int BG_H = 1080;
    private static final int LOGO_W = 642;
    private static final int LOGO_H = 180;

    private static final ResourceLocation[] BACKGROUNDS = {
            tex("menu_bg_1"), tex("menu_bg_2"), tex("menu_bg_3")
    };
    private static final ResourceLocation LOGO = tex("all_of_create_logo");

    private MainMenuRenderer() {}

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "textures/gui/title/" + name + ".png");
    }

    private static void nearest(ResourceLocation rl) {
        Minecraft.getInstance().getTextureManager().getTexture(rl).setFilter(false, false);
    }

    public static void drawBackground(GuiGraphics g, int width, int height) {
        if (width <= 0 || height <= 0) return;
        ResourceLocation bg = BACKGROUNDS[PatchClientConfig.backgroundVariant() - 1];
        nearest(bg);

        // Center-crop so the 16:9 image covers the screen without stretching.
        float screenAspect = (float) width / (float) height;
        float texAspect = (float) BG_W / (float) BG_H;
        float u = 0f, v = 0f, uw = BG_W, vh = BG_H;
        if (screenAspect > texAspect) {
            vh = BG_W / screenAspect;
            v = (BG_H - vh) / 2f;
        } else if (screenAspect < texAspect) {
            uw = BG_H * screenAspect;
            u = (BG_W - uw) / 2f;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1f, 1f, 1f, 1f);
        g.blit(bg, 0, 0, width, height, u, v, Math.round(uw), Math.round(vh), BG_W, BG_H);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
    }

    /** @return true if the custom logo was drawn. */
    public static boolean drawLogo(GuiGraphics g, int screenWidth) {
        int screenHeight = g.guiHeight();
        // Base y = 14; default offset +12 puts the logo at y = 26 (lowered into the night sky above the bridge).
        int y = Math.max(0, 14 + PatchClientConfig.logoOffsetY());
        // Keep the logo bottom above the first menu button (Singleplayer starts at screenHeight / 4 + 32).
        int maxBottom = screenHeight / 4 + 28;
        int logoW = Math.min(280, (int) (screenWidth * 0.58f));
        int logoH = Math.round(logoW * (float) LOGO_H / LOGO_W);
        if (y + logoH > maxBottom) {
            logoH = Math.max(8, maxBottom - y);
            logoW = Math.round(logoH * (float) LOGO_W / LOGO_H);
        }
        if (logoW <= 0 || logoH <= 0) return false;
        int x = (screenWidth - logoW) / 2;
        nearest(LOGO);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1f, 1f, 1f, 1f);
        g.blit(LOGO, x, y, logoW, logoH, 0f, 0f, LOGO_W, LOGO_H, LOGO_W, LOGO_H);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        return true;
    }
}
