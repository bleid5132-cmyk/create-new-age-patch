package com.fissioncore.client;

import com.fissioncore.FissionCore;
import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.menu.ReactorMenu;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.network.ReactorControlPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Reactor controller GUI: temperature gauges, CRT telemetry, control rod bar, START/STOP, SCRAM, AUTO-SCRAM, rods ±. */
public class ReactorScreen extends AbstractContainerScreen<ReactorMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FissionCore.MODID, "textures/gui/reactor_controller.png");
    private static final int GAUGE_MAX = 1400;
    private static final int BAR_TOP = 30, BAR_BOTTOM = 125; // inner, exclusive bottom
    private static final int CRT_X = 45, CRT_Y = 21;

    private FcButton startStop;
    private FcButton autoScram;

    public ReactorScreen(ReactorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 240;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos, y = topPos;
        startStop = addRenderableWidget(new FcButton(x + 42, y + 101, 40, 16, Component.empty(),
                b -> send(ReactorBlockEntity.ACTION_START_STOP, 0), 0xFF2E7D32));
        addRenderableWidget(new FcButton(x + 84, y + 101, 36, 16, Component.translatable("fissioncore.gui.scram"),
                b -> send(ReactorBlockEntity.ACTION_SCRAM, 0), 0xFFB3261E));
        autoScram = addRenderableWidget(new FcButton(x + 122, y + 101, 48, 16, Component.empty(),
                b -> send(ReactorBlockEntity.ACTION_AUTO_SCRAM, 0), 0xFF5A4A1E));
        int[] steps = {-10, -5, 5, 10};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            addRenderableWidget(new FcButton(x + 42 + i * 32, y + 121, 30, 16,
                    Component.literal((step > 0 ? "+" : "") + step + "%"),
                    b -> send(ReactorBlockEntity.ACTION_RODS, step), 0xFF2F353E));
        }
        updateButtons();
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new ReactorControlPayload(menu.pos, action, value));
    }

    private void updateButtons() {
        if (startStop == null) return;
        boolean running = menu.running();
        startStop.setMessage(Component.translatable(running ? "fissioncore.gui.stop" : "fissioncore.gui.start"));
        startStop.color = running ? 0xFF9C6A00 : 0xFF2E7D32;
        startStop.active = running || menu.formed();
        autoScram.setMessage(Component.translatable(menu.autoScram() ? "fissioncore.gui.auto_on" : "fissioncore.gui.auto_off"));
        autoScram.color = menu.autoScram() ? 0xFF5A4A1E : 0xFF6E1010;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    private static int tempColor(int t) {
        if (t >= ReactorPhysics.CRITICAL) return 0xFFFF3B30;
        if (t >= ReactorPhysics.AUTO_SCRAM) return 0xFFFFB000;
        return 0xFF39FF14;
    }

    private int gaugeY(int t) {
        double f = Math.max(0.0, Math.min(1.0, t / (double) GAUGE_MAX));
        return BAR_BOTTOM - (int) Math.round(f * (BAR_BOTTOM - BAR_TOP));
    }

    private void drawGauge(GuiGraphics g, int x0, int t) {
        int x = leftPos + x0, top = topPos;
        int fillTop = gaugeY(t);
        int c = tempColor(t);
        if (fillTop < BAR_BOTTOM) {
            g.fill(x, top + fillTop, x + 9, top + BAR_BOTTOM, c);
            g.fill(x, top + fillTop, x + 2, top + BAR_BOTTOM, (c & 0x00FFFFFF) | 0x60000000); // glass shading
            g.fill(x, top + fillTop, x + 9, top + fillTop + 1, 0xFFFFFFFF);
        }
        for (int mark : new int[]{(int) ReactorPhysics.AUTO_SCRAM, (int) ReactorPhysics.CRITICAL, (int) ReactorPhysics.MELTDOWN}) {
            int my = top + gaugeY(mark);
            g.fill(x - 1, my, x + 10, my + 1, mark >= ReactorPhysics.MELTDOWN ? 0xFFFF3B30 : 0xFFD4A24C);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        drawGauge(g, 11, menu.coreTemp());
        drawGauge(g, 27, menu.rodTemp());
        // control rod insertion bar
        int bx = leftPos + 43, by = topPos + 87, bw = 103;
        int ins = Math.max(0, Math.min(100, menu.effectiveInsertion()));
        g.fill(bx, by, bx + bw * ins / 100, by + 10, 0xFF3D6E8C);
        int manual = Math.max(0, Math.min(100, menu.controlRods()));
        int mx = bx + bw * manual / 100;
        g.fill(Math.min(mx, bx + bw - 1), by, Math.min(mx, bx + bw - 1) + 1, by + 10, 0xFFF0CA75);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFF0CA75, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFB8C0C8, false);
        g.drawString(font, "C", 13, 20, 0xFFD4A24C, false);
        g.drawString(font, "R", 29, 20, 0xFFD4A24C, false);
        g.drawCenteredString(font, Component.translatable("fissioncore.gui.fuel"), 161, 40, 0xFFD4A24C);

        int y = CRT_Y;
        int green = 0xFF39FF14;
        if (menu.formed()) {
            g.drawString(font, Component.translatable("fissioncore.gui.valid", menu.height()), CRT_X, y, green, false);
        } else {
            g.drawString(font, Component.translatable("fissioncore.gui.invalid"), CRT_X, y, 0xFFFF3B30, false);
        }
        y += 9;
        Component state;
        int stateColor;
        if (menu.meltdownTimer() > 0) {
            state = Component.translatable("fissioncore.gui.state.meltdown", ReactorPhysics.MELTDOWN_SECONDS - menu.meltdownTimer());
            stateColor = 0xFFFF3B30;
        } else if (menu.scram()) {
            state = Component.translatable("fissioncore.state.scram");
            stateColor = 0xFFFF3B30;
        } else if (menu.running()) {
            state = Component.translatable("fissioncore.state.running");
            stateColor = green;
        } else {
            state = Component.translatable("fissioncore.state.stopped");
            stateColor = 0xFFFFB000;
        }
        g.drawString(font, state, CRT_X, y, stateColor, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.core", menu.coreTemp()), CRT_X, y, tempColor(menu.coreTemp()), false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.rod", menu.rodTemp()), CRT_X, y, tempColor(menu.rodTemp()), false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.power", menu.heat(), menu.heatOut()), CRT_X, y, 0xFFB8F5A0, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.rods", menu.activeRods(), menu.rods()), CRT_X, y, 0xFFB8F5A0, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.fuel_left", menu.fuelMinutes()), CRT_X, y, 0xFFB8F5A0, false);

        g.drawCenteredString(font, Component.translatable("fissioncore.gui.control_rods", menu.controlRods()), 94, 88, 0xFFFFFFFF);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        int rx = mouseX - leftPos, ry = mouseY - topPos;
        if (ry >= BAR_TOP && ry < BAR_BOTTOM) {
            if (rx >= 10 && rx <= 20) g.renderTooltip(font, Component.translatable("fissioncore.gui.core", menu.coreTemp()), mouseX, mouseY);
            else if (rx >= 26 && rx <= 36) g.renderTooltip(font, Component.translatable("fissioncore.gui.rod", menu.rodTemp()), mouseX, mouseY);
        }
    }

    /** Flat dark-steel button with a 1 px seam border and a coloured face. */
    static class FcButton extends Button {
        int color;

        FcButton(int x, int y, int w, int h, Component message, OnPress onPress, int color) {
            super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
            this.color = color;
        }

        private static int shade(int c, int d) {
            int r = Math.max(0, Math.min(255, ((c >> 16) & 0xFF) + d));
            int gr = Math.max(0, Math.min(255, ((c >> 8) & 0xFF) + d));
            int b = Math.max(0, Math.min(255, (c & 0xFF) + d));
            return 0xFF000000 | (r << 16) | (gr << 8) | b;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int face = !active ? 0xFF3A3F45 : isHoveredOrFocused() ? shade(color, 30) : color;
            g.fill(x, y, x + w, y + h, 0xFF14171B);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, shade(face, 45));
            g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, shade(face, -40));
            g.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFFD4A24C);
            g.drawCenteredString(Minecraft.getInstance().font, getMessage(), x + w / 2, y + (h - 8) / 2,
                    active ? 0xFFFFFFFF : 0xFF8A9099);
        }
    }
}
