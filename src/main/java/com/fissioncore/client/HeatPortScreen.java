package com.fissioncore.client;

import com.fissioncore.menu.HeatPortMenu;
import com.fissioncore.network.HeatPortValvePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Heat port GUI in the light Create: New Age industrial style (drawn, no texture): port temperature in ˚T, heat
 * throughput, the 6 output sides, link to the reactor controller and an OPEN / CLOSED valve.
 */
public class HeatPortScreen extends AbstractContainerScreen<HeatPortMenu> {
    private static final int STEEL = 0xFFC9D0D8, STEEL_HI = 0xFFE6EBF0, STEEL_DARK = 0xFF7D8793, SEAM = 0xFF4A525C;
    private static final int BRASS = 0xFFD9A94A, BRASS_HI = 0xFFF0CA75, BRASS_DARK = 0xFF9A7128;
    private static final int CRT = 0xFF14201A, CRT_GREEN = 0xFF39FF14, CRT_DIM = 0xFF2A5A22;
    private ReactorScreen.FcButton valve;

    public HeatPortScreen(HeatPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 206;
        imageHeight = 132;
    }

    @Override
    protected void init() {
        super.init();
        valve = addRenderableWidget(new ReactorScreen.FcButton(leftPos + 128, topPos + 104, 68, 18, Component.empty(),
                b -> PacketDistributor.sendToServer(new HeatPortValvePayload(menu.pos)), 0xFF2E7D32));
        updateValve();
    }

    private void updateValve() {
        if (valve == null) return;
        boolean open = menu.valveOpen();
        valve.setMessage(Component.translatable(open ? "fissioncore.gui.heat_port.valve_open" : "fissioncore.gui.heat_port.valve_closed"));
        valve.color = open ? 0xFF2E7D32 : 0xFFB3261E;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateValve();
    }

    private static void bevel(GuiGraphics g, int x0, int y0, int x1, int y1, int fill, int hi, int dark) {
        g.fill(x0, y0, x1, y1, dark);
        g.fill(x0, y0, x1 - 1, y1 - 1, hi);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, w = imageWidth, h = imageHeight;
        g.fill(x, y, x + w, y + h, SEAM);
        bevel(g, x + 1, y + 1, x + w - 1, y + h - 1, STEEL, STEEL_HI, STEEL_DARK);
        // brass header band + corner rivets
        bevel(g, x + 4, y + 4, x + w - 4, y + 16, BRASS, BRASS_HI, BRASS_DARK);
        for (int[] r : new int[][]{{6, 20}, {w - 8, 20}, {6, h - 8}, {w - 8, h - 8}}) {
            g.fill(x + r[0], y + r[1], x + r[0] + 3, y + r[1] + 3, BRASS_DARK);
            g.fill(x + r[0], y + r[1], x + r[0] + 2, y + r[1] + 2, BRASS_HI);
        }
        // CRT readout
        g.fill(x + 10, y + 21, x + 122, y + 98, SEAM);
        g.fill(x + 11, y + 22, x + 121, y + 97, CRT);
        for (int sy = y + 23; sy < y + 97; sy += 2) g.fill(x + 11, sy, x + 121, sy + 1, 0x1839FF14); // scanlines
        // side diagram: port cube with the 6 outputs
        int cx = x + 160, cy = y + 56;
        g.fill(cx - 31, cy - 33, cx + 32, cy + 38, SEAM);
        g.fill(cx - 30, cy - 32, cx + 31, cy + 37, 0xFFB7C0CA);
        int mask = menu.mask();
        drawSide(g, cx, cy - 22, mask, Direction.UP);
        drawSide(g, cx, cy + 22, mask, Direction.DOWN);
        drawSide(g, cx - 22, cy, mask, Direction.WEST);
        drawSide(g, cx + 22, cy, mask, Direction.EAST);
        drawSide(g, cx - 14, cy + 14, mask, Direction.SOUTH);
        drawSide(g, cx + 14, cy - 14, mask, Direction.NORTH);
        bevel(g, cx - 7, cy - 7, cx + 8, cy + 8, menu.valveOpen() ? 0xFFE08A3A : 0xFF6B7280, BRASS_HI, BRASS_DARK);
    }

    private void drawSide(GuiGraphics g, int x, int y, int mask, Direction d) {
        boolean on = (mask & (1 << d.get3DDataValue())) != 0;
        int c = on ? (menu.valveOpen() ? 0xFFFF9A3A : 0xFFB0B8C0) : 0xFF59616B;
        g.fill(x - 5, y - 5, x + 6, y + 6, SEAM);
        g.fill(x - 4, y - 4, x + 5, y + 5, c);
        if (on) g.fill(x - 2, y - 2, x + 3, y + 3, 0xFF2B3038);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, 0xFF2B3038, false);
        int y = 25, x = 14;
        boolean linked = menu.linked() && menu.controller != null;
        g.drawString(font, Component.translatable("fissioncore.gui.heat_port.temp", menu.temperature()), x, y, CRT_GREEN, false);
        y += 11;
        g.drawString(font, Component.translatable("fissioncore.gui.heat_port.flow", menu.flow()), x, y,
                menu.flow() > 0 ? 0xFFFFB000 : CRT_DIM, false);
        y += 11;
        int outs = Integer.bitCount(menu.mask());
        g.drawString(font, Component.translatable("fissioncore.gui.heat_port.outputs", outs), x, y, outs > 0 ? CRT_GREEN : 0xFFFF3B30, false);
        y += 11;
        StringBuilder sides = new StringBuilder();
        for (Direction d : Direction.values()) {
            if ((menu.mask() & (1 << d.get3DDataValue())) != 0) {
                if (sides.length() > 0) sides.append(' ');
                sides.append(Component.translatable("fissioncore.direction." + d.getName()).getString());
            }
        }
        small(g, sides.length() > 0 ? Component.literal(sides.toString()) : Component.translatable("fissioncore.gui.heat_port.no_outputs"),
                x, y, sides.length() > 0 ? 0xFFB8F5A0 : CRT_DIM);
        y += 11;
        if (linked) {
            g.drawString(font, Component.translatable("fissioncore.gui.heat_port.linked"), x, y, CRT_GREEN, false);
            y += 10;
            small(g, Component.translatable("fissioncore.gui.heat_port.coords", menu.controller.getX(), menu.controller.getY(),
                    menu.controller.getZ()), x, y, 0xFFB8F5A0);
        } else {
            g.drawString(font, Component.translatable("fissioncore.gui.heat_port.unlinked"), x, y, 0xFFFF3B30, false);
        }
        g.drawString(font, Component.translatable("fissioncore.gui.heat_port.valve"), 12, 109, 0xFF2B3038, false);
    }

    private void small(GuiGraphics g, Component text, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75F, 0.75F, 1.0F);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
