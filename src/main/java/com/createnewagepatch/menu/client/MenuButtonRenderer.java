package com.createnewagepatch.menu.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Pixel-art 9-slice rendering of main menu text buttons (dark timber/iron body, riveted brass frame). */
public final class MenuButtonRenderer {
    /** Buttons with width &lt;= this are treated as icon buttons and keep their original look. */
    public static final int MIN_TEXT_BUTTON_SIZE = 30;

    private static final int TEX_W = 200;
    private static final int TEX_H = 20;
    private static final int BORDER = 5;

    private static final ResourceLocation NORMAL = tex("menu_button");
    private static final ResourceLocation HOVER = tex("menu_button_hover");
    private static final ResourceLocation DISABLED = tex("menu_button_disabled");

    private static final int TEXT_NORMAL = 0xFFF2D6;
    private static final int TEXT_HOVER = 0xFFD966;
    private static final int TEXT_DISABLED = 0x8A8A8A;

    private MenuButtonRenderer() {}

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "textures/gui/title/" + name + ".png");
    }

    /** @return true if the custom button was drawn (caller should cancel vanilla rendering). */
    public static boolean render(AbstractButton button, GuiGraphics g, float alpha) {
        int x = button.getX();
        int y = button.getY();
        int w = button.getWidth();
        int h = button.getHeight();
        if (w <= 0 || h <= 0) return false;

        boolean active = button.active;
        boolean hover = active && button.isHoveredOrFocused();
        ResourceLocation tex = !active ? DISABLED : (hover ? HOVER : NORMAL);

        Minecraft.getInstance().getTextureManager().getTexture(tex).setFilter(false, false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        g.setColor(1f, 1f, 1f, alpha);
        blitNineSlice(g, tex, x, y, w, h);
        g.setColor(1f, 1f, 1f, 1f);

        int rgb = !active ? TEXT_DISABLED : (hover ? TEXT_HOVER : TEXT_NORMAL);
        int color = rgb | Mth.ceil(Mth.clamp(alpha, 0f, 1f) * 255f) << 24;
        button.renderString(g, Minecraft.getInstance().font, color);
        return true;
    }

    /** Draws a texture as a 9-slice: fixed corners, stretched edges and centre (nearest-neighbour). */
    private static void blitNineSlice(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h) {
        int bw = Math.min(BORDER, w / 2);
        int bh = Math.min(BORDER, h / 2);
        int[] sx = {0, BORDER, TEX_W - BORDER, TEX_W};
        int[] sy = {0, BORDER, TEX_H - BORDER, TEX_H};
        int[] dx = {x, x + bw, x + w - bw, x + w};
        int[] dy = {y, y + bh, y + h - bh, y + h};
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int dw = dx[i + 1] - dx[i];
                int dh = dy[j + 1] - dy[j];
                if (dw <= 0 || dh <= 0) continue;
                g.blit(tex, dx[i], dy[j], dw, dh, (float) sx[i], (float) sy[j], sx[i + 1] - sx[i], sy[j + 1] - sy[j], TEX_W, TEX_H);
            }
        }
    }
}
