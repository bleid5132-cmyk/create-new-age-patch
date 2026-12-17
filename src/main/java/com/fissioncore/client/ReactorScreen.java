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
    private static final int BAR_TOP = 30, BAR_BOTTOM = 125; // inner, exclusive bottom
    private static final int CRT_X = 45, CRT_Y = 21;

    private static final int LIST_X = 181, LIST_Y = 33, LIST_LINES = 8, LIST_LINE_H = 8;
    private static final int LIST_LEFT = 178, LIST_RIGHT = 252, LIST_TOP = 18, LIST_BOTTOM = 100;
    private int rodScroll;
    private FcButton startStop;
    private FcButton stopBtn;
    private FcButton autoScram;

    public ReactorScreen(ReactorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 256;
        imageHeight = 240;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos, y = topPos;
        startStop = addRenderableWidget(new FcButton(x + 42, y + 101, 31, 16, Component.translatable("fissioncore.gui.start"),
                b -> send(ReactorBlockEntity.ACTION_START, 0), 0xFF2E7D32));
        stopBtn = addRenderableWidget(new FcButton(x + 74, y + 101, 31, 16, Component.translatable("fissioncore.gui.stop"),
                b -> send(ReactorBlockEntity.ACTION_STOP, 0), 0xFF9C6A00));
        addRenderableWidget(new FcButton(x + 106, y + 101, 31, 16, Component.translatable("fissioncore.gui.scram"),
                b -> send(ReactorBlockEntity.ACTION_SCRAM, 0), 0xFFB3261E));
        autoScram = addRenderableWidget(new FcButton(x + 138, y + 101, 32, 16, Component.empty(),
                b -> send(ReactorBlockEntity.ACTION_AUTO_SCRAM, 0), 0xFF5A4A1E));
        addRenderableWidget(new FcButton(x + 230, y + 20, 10, 10, Component.literal("▲"), b -> scrollRods(-1), 0xFF2F353E));
        addRenderableWidget(new FcButton(x + 241, y + 20, 10, 10, Component.literal("▼"), b -> scrollRods(1), 0xFF2F353E));
        autoScram.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("fissioncore.gui.auto_tooltip")));
        int[] steps = {-10, -5, 5, 10};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            addRenderableWidget(new FcButton(x + 42 + i * 32, y + 121, 30, 16,
                    Component.literal((step > 0 ? "+" : "") + step + "%"),
                    b -> send(ReactorBlockEntity.ACTION_RODS, step), 0xFF2F353E));
        }
        updateButtons();
    }

    private void scrollRods(int delta) {
        int max = Math.max(0, menu.rodEntries() - LIST_LINES);
        rodScroll = Math.max(0, Math.min(max, rodScroll + delta));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double rx = mouseX - leftPos, ry = mouseY - topPos;
        if (rx >= LIST_LEFT && rx <= LIST_RIGHT && ry >= LIST_TOP && ry <= LIST_BOTTOM && scrollY != 0) {
            scrollRods(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new ReactorControlPayload(menu.pos, action, value));
    }

    private void updateButtons() {
        if (startStop == null) return;
        boolean running = menu.running();
        startStop.active = menu.formed() && !(running && menu.mode() == 1);
        stopBtn.active = running || menu.mode() == 2;
        autoScram.setMessage(Component.translatable(menu.autoScram() ? "fissioncore.gui.auto_on" : "fissioncore.gui.auto_off"));
        autoScram.color = menu.autoScram() ? 0xFF5A4A1E : 0xFF6E1010;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
        scrollRods(0); // clamp when the rod count changes
    }

    /** Same thresholds as Create: New Age goggles (˚T): green / yellow (65 %) / amber (warn) / red (critical). */
    private int tempColor(int t) {
        if (t >= menu.criticalT()) return 0xFFFF3B30;
        if (t >= menu.warnThreshold()) return 0xFFFFB000;
        if (t >= menu.explosionT() * 0.65) return 0xFFFFE04A;
        return 0xFF39FF14;
    }

    /** Gauges span 0 .. the rod maximum (26000 ˚T, the corium point). */
    private int gaugeY(int t) {
        double f = Math.max(0.0, Math.min(1.0, t / (double) menu.explosionT()));
        return BAR_BOTTOM - (int) Math.round(f * (BAR_BOTTOM - BAR_TOP));
    }

    private boolean blinkOn() {
        return (System.currentTimeMillis() / 250) % 2 == 0;
    }

    private boolean warning(int t) {
        return t >= menu.warnThreshold() && menu.warnThreshold() > 0;
    }

    private void drawGauge(GuiGraphics g, int x0, int t) {
        int x = leftPos + x0, top = topPos;
        int fillTop = gaugeY(t);
        int c = tempColor(t);
        if (warning(t)) { // overheat alert: pulse the whole gauge red/yellow
            c = blinkOn() ? 0xFFFF2A1A : 0xFFFFD21A;
            g.fill(x - 2, top + BAR_TOP - 2, x + 11, top + BAR_BOTTOM + 1, blinkOn() ? 0x80FF2A1A : 0x40FFD21A);
        }
        if (fillTop < BAR_BOTTOM) {
            g.fill(x, top + fillTop, x + 9, top + BAR_BOTTOM, c);
            g.fill(x, top + fillTop, x + 2, top + BAR_BOTTOM, (c & 0x00FFFFFF) | 0x60000000); // glass shading
            g.fill(x, top + fillTop, x + 9, top + fillTop + 1, 0xFFFFFFFF);
        }
        int vent = menu.ventCapT();
        for (int mark : new int[]{menu.warnThreshold(), menu.autoScramT(), menu.criticalT(), vent}) {
            int my = top + gaugeY(mark);
            g.fill(x - 1, my, x + 10, my + 1, mark >= vent ? 0xFFFF3B30 : 0xFFD4A24C);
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
        drawCoolant(g);
        drawPressure(g);
        int manual = Math.max(0, Math.min(100, menu.controlRods()));
        int mx = bx + bw * manual / 100;
        g.fill(Math.min(mx, bx + bw - 1), by, Math.min(mx, bx + bw - 1) + 1, by + 10, 0xFFF0CA75);
    }

    /** Primary coolant water gauge (between the CRT and the rod list, under the hazard badge). */
    private static final int COOL_X = 155, COOL_Y = 76, COOL_W = 13, COOL_H = 15;

    private void drawCoolant(GuiGraphics g) {
        int x = leftPos + COOL_X, y = topPos + COOL_Y;
        boolean dry = menu.coolant() <= 0;
        g.fill(x - 1, y - 1, x + COOL_W + 1, y + COOL_H + 1, dry && menu.running() && blinkOn() ? 0xFFFF3B30 : 0xFF14171B);
        g.fill(x, y, x + COOL_W, y + COOL_H, 0xFF0B1A2A);
        double f = Math.max(0.0, Math.min(1.0, menu.coolant() / (double) ReactorPhysics.COOLANT_CAPACITY));
        int fill = (int) Math.round(f * COOL_H);
        if (fill > 0) {
            g.fill(x, y + COOL_H - fill, x + COOL_W, y + COOL_H, 0xFF2F6FD6);
            g.fill(x, y + COOL_H - fill, x + 2, y + COOL_H, 0xFF5B95F0);
            g.fill(x, y + COOL_H - fill, x + COOL_W, y + COOL_H - fill + 1, 0xFFA9CCFF);
            if (menu.circulating()) { // moving bubbles: the pumps are on
                long t = System.currentTimeMillis() / 90;
                for (int k = 0; k < 3; k++) {
                    int by = y + COOL_H - 1 - (int) ((t + k * 5) % Math.max(1, fill));
                    int bx = x + 3 + k * 3;
                    g.fill(bx, by, bx + 1, by + 1, 0xFFE8F2FF);
                }
            }
        }
    }

    /** Steam pressure gauge (0..5000 atm) where the old fuel slot was: vertical bar, blinks red from 4000 atm. */
    private static final int PR_X = 156, PR_Y = 19, PR_W = 9, PR_H = 32, PR_BOTTOM = PR_Y + PR_H;

    private int pressureColor(int p) {
        if (p >= 4000) return blinkOn() ? 0xFFFF2A1A : 0xFFFFD21A;
        if (p >= 2500) return 0xFFFFB000;
        return 0xFF4FD1C5;
    }

    private void drawPressure(GuiGraphics g) {
        int x = leftPos + PR_X, top = topPos + PR_Y, bottom = topPos + PR_BOTTOM;
        int p = Math.max(0, Math.min(5000, menu.pressure()));
        if (p >= 4000) g.fill(x - 2, top - 2, x + PR_W + 2, bottom + 2, blinkOn() ? 0x90FF2A1A : 0x50FFD21A);
        g.fill(x - 1, top - 1, x + PR_W + 1, bottom + 1, 0xFF14171B);
        g.fill(x, top, x + PR_W, bottom, 0xFF0E1A1A);
        int fill = (int) Math.round(p / 5000.0 * PR_H);
        if (fill > 0) {
            int c = pressureColor(p);
            g.fill(x, bottom - fill, x + PR_W, bottom, c);
            g.fill(x, bottom - fill, x + 2, bottom, (c & 0x00FFFFFF) | 0x60000000);
        }
        int warn = bottom - (int) Math.round(4000 / 5000.0 * PR_H);
        g.fill(x - 1, warn, x + PR_W + 1, warn + 1, 0xFFFF3B30);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFF2B3038, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF3A414A, false);
        g.drawString(font, "C", 13, 20, 0xFF2B3038, false);
        g.drawString(font, "R", 29, 20, 0xFF2B3038, false);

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
            state = Component.translatable(menu.mode() == 1 ? "fissioncore.state.manual" : "fissioncore.state.auto");
            stateColor = green;
        } else if (menu.redstone()) {
            state = Component.translatable("fissioncore.gui.state.stopped_rs");
            stateColor = 0xFFFFB000;
        } else {
            state = Component.translatable("fissioncore.state.stopped");
            stateColor = 0xFFFFB000;
        }
        g.drawString(font, state, CRT_X, y, stateColor, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.core", menu.coreTemp()), CRT_X, y, 0xFF7FE3FF, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.rod", menu.rodTemp()), CRT_X, y, tempColor(menu.rodTemp()), false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.power", menu.heat(), menu.heatOut()), CRT_X, y, 0xFFB8F5A0, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.rods", menu.activeRods(), menu.rods()), CRT_X, y, 0xFFB8F5A0, false);
        y += 9;
        g.drawString(font, Component.translatable("fissioncore.gui.fuel_left", menu.fuelMinutes()), CRT_X, y, 0xFFB8F5A0, false);

        g.drawCenteredString(font, Component.translatable("fissioncore.gui.control_rods", menu.controlRods()), 94, 88, 0xFFFFFFFF);

        // overheat warning label (title row, right side)
        if (menu.coriumCount() > 0) { // corium banner
            Component c = Component.translatable("fissioncore.gui.corium_banner", menu.coriumCount());
            int cw = font.width(c), cx = 176 - cw;
            g.fill(cx - 3, 3, cx + cw + 2, 14, blinkOn() ? 0xFF8B0000 : 0xFFFF5A1F);
            g.drawString(font, c, cx, 5, 0xFFFFFFFF, false);
        }
        if (warning(menu.rodTemp())) {
            Component w = Component.translatable("fissioncore.gui.warning");
            int wx = 180, ww = font.width(w);
            g.fill(wx - 2, 4, wx + ww + 2, 14, blinkOn() ? 0xFFD32F2F : 0xFFF0C646);
            g.drawString(font, w, wx, 5, blinkOn() ? 0xFFFFFFFF : 0xFF2B3038, false);
        }

        // per-rod panel: header + one line per rod, bottom tier first
        g.drawString(font, menu.coriumCount() > 0
                ? Component.translatable("fissioncore.gui.rod_count_corium", menu.rods(), menu.coriumCount())
                : Component.translatable("fissioncore.gui.rod_count", menu.rods()), 181, 21, menu.coriumCount() > 0 ? 0xFFFF6A3A : 0xFFD4A24C, false);
        int n = menu.rodEntries();
        if (n == 0) {
            small(g, Component.translatable("fissioncore.gui.no_rods"), LIST_X, LIST_Y, 0xFFFF3B30);
        }
        for (int line = 0; line < LIST_LINES && rodScroll + line < n; line++) {
            int i = rodScroll + line;
            int t = menu.rodTempAt(i);
            int tier = menu.tierStateAt(i);
            if (tier == ReactorBlockEntity.TIER_CORIUM) {
                small(g, Component.translatable("fissioncore.gui.rod_line_corium", i + 1, menu.rodLevelAt(i)), LIST_X,
                        LIST_Y + line * LIST_LINE_H, blinkOn() ? 0xFFFF3B30 : 0xFFFF8A1F);
            } else if (tier == ReactorBlockEntity.TIER_ROD) {
                small(g, Component.translatable("fissioncore.gui.rod_line", i + 1, menu.rodLevelAt(i), t), LIST_X,
                        LIST_Y + line * LIST_LINE_H, warning(t) && blinkOn() ? 0xFFFFD21A : tempColor(t));
            } else {
                small(g, Component.translatable("fissioncore.gui.rod_line_empty", i + 1, menu.rodLevelAt(i)), LIST_X,
                        LIST_Y + line * LIST_LINE_H, 0xFF8A9099);
            }
        }
        if (n > LIST_LINES) {
            int trackH = LIST_BOTTOM - LIST_Y - 2;
            int thumbH = Math.max(6, trackH * LIST_LINES / n);
            int thumbY = LIST_Y + (trackH - thumbH) * rodScroll / Math.max(1, n - LIST_LINES);
            g.fill(249, thumbY, 251, thumbY + thumbH, 0xFFD4A24C);
        }
        // extra telemetry (5 lines, 7 px apart)
        small(g, Component.translatable("fissioncore.gui.acceptor", menu.acceptorItems(), menu.acceptorMinutes()), LIST_X, 104, 0xFFB8F5A0);
        small(g, Component.translatable("fissioncore.gui.port_flow", menu.portOut()), LIST_X, 111,
                menu.portOut() + 1 >= menu.heat() ? 0xFF39FF14 : 0xFFFFB000);
        small(g, Component.translatable("fissioncore.gui.balance", menu.heat() - menu.heatOut()), LIST_X, 118,
                menu.heat() - menu.heatOut() > 0 ? 0xFFFFB000 : 0xFF39FF14);
        small(g, Component.translatable("fissioncore.gui.peak", menu.peakTemp()), LIST_X, 125, tempColor(menu.peakTemp()));
        int cpct = menu.coolant() * 100 / ReactorPhysics.COOLANT_CAPACITY;
        small(g, Component.translatable("fissioncore.gui.coolant", menu.coolant(), cpct), LIST_X, 132,
                menu.coolant() <= 0 ? (blinkOn() ? 0xFFFF3B30 : 0xFFFF8A1F) : menu.coolant() < ReactorPhysics.COOLANT_FULL_FLOW ? 0xFFFFB000 : 0xFF7FB8FF);
        Component pv = Component.translatable("fissioncore.gui.pressure_short", menu.pressure());
        small(g, pv, PR_X + PR_W / 2 - (int) (font.width(pv) * 0.375F), PR_BOTTOM + 2, pressureColor(menu.pressure()));
        // coolant gauge captions: H2O above, circulation ON / OFF below
        small(g, Component.translatable("fissioncore.gui.coolant_label"), COOL_X, COOL_Y - 7, 0xFF2B3038);
        Component circ = Component.translatable(menu.circulating() ? "fissioncore.gui.circ_on" : "fissioncore.gui.circ_off");
        small(g, circ, COOL_X + COOL_W / 2 - (int) (font.width(circ) * 0.375F), COOL_Y + COOL_H + 2,
                menu.circulating() ? 0xFF1F7A2E : 0xFF7A2E1F);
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
        int rx = mouseX - leftPos, ry = mouseY - topPos;
        if (ry >= BAR_TOP && ry < BAR_BOTTOM) {
            if (rx >= 10 && rx <= 20) g.renderTooltip(font, Component.translatable("fissioncore.gui.core_tooltip", menu.coreTemp(), menu.exchangerTemp()), mouseX, mouseY);
            else if (rx >= 26 && rx <= 36) g.renderTooltip(font, Component.translatable("fissioncore.gui.rod", menu.rodTemp()), mouseX, mouseY);
        }
        if (rx >= PR_X - 2 && rx <= PR_X + PR_W + 2 && ry >= PR_Y - 2 && ry <= PR_BOTTOM + 9) {
            java.util.List<Component> lines = new java.util.ArrayList<>();
            lines.add(Component.translatable("fissioncore.gui.pressure_tooltip", menu.pressure()));
            if (menu.pressure() >= 4000) lines.add(Component.translatable("fissioncore.gui.pressure_danger"));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (rx >= COOL_X - 1 && rx <= COOL_X + COOL_W + 1 && ry >= COOL_Y - 8 && ry <= COOL_Y + COOL_H + 8) {
            java.util.List<Component> lines = new java.util.ArrayList<>();
            lines.add(Component.translatable("fissioncore.gui.coolant_tooltip", menu.coolant(), ReactorPhysics.COOLANT_CAPACITY,
                    menu.coolant() * 100 / ReactorPhysics.COOLANT_CAPACITY));
            lines.add(Component.translatable(menu.circulating() ? "fissioncore.goggles.circulation_on" : "fissioncore.goggles.circulation_off"));
            lines.add(Component.translatable("fissioncore.gui.coolant_loss", menu.coolantLoss()));
            if (menu.coolant() <= 0) lines.add(Component.translatable("fissioncore.gui.coolant_empty"));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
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
