package com.createnewagepatch.client;

import com.createnewagepatch.IStirlingHeatControl;
import com.createnewagepatch.StirlingHeat;
import com.createnewagepatch.network.SetStirlingHeatPayload;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client-side slider screen for the Stirling Engine target heat (100..6000 T, step 50).
 * Create / CNA style: steel panel, brass header. Sends {@link SetStirlingHeatPayload} on release / buttons / Done.
 */
public class StirlingSliderScreen extends Screen {
    private static final int W = 236, H = 184;
    private static final int STEEL = 0xFFC9D0D8, STEEL_HI = 0xFFE6EBF0, STEEL_DARK = 0xFF7D8793, SEAM = 0xFF4A525C;
    private static final int BRASS = 0xFFD9A94A, BRASS_HI = 0xFFF0CA75, BRASS_DARK = 0xFF9A7128;
    private static final int CRT = 0xFF14201A, CRT_GREEN = 0xFF39FF14;
    private static final int[] PRESETS = {100, 1000, 2000, 3000, 6000};

    private final BlockPos pos;
    private int value;
    private int sentValue;
    private int left, top;
    private HeatSlider slider;

    public StirlingSliderScreen(BlockPos pos, int current) {
        super(Component.translatable("createnewagepatch.gui.stirling.title"));
        this.pos = pos;
        this.value = StirlingHeat.snap(current);
        this.sentValue = this.value;
    }

    private static double toSlider(int v) {
        return (v - StirlingHeat.MIN) / (double) (StirlingHeat.MAX - StirlingHeat.MIN);
    }

    private static int fromSlider(double d) {
        return StirlingHeat.snap(StirlingHeat.MIN + (int) Math.round(d * (StirlingHeat.MAX - StirlingHeat.MIN)));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        slider = addRenderableWidget(new HeatSlider(left + 34, top + 74, W - 68, 18, value));
        addRenderableWidget(Button.builder(Component.literal("-100"), b -> setValue(value - 100, true))
                .bounds(left + 8, top + 74, 24, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+100"), b -> setValue(value + 100, true))
                .bounds(left + W - 32, top + 74, 24, 18).build());
        int pw = 40, gap = 4;
        int total = PRESETS.length * pw + (PRESETS.length - 1) * gap;
        int px = left + (W - total) / 2;
        for (int p : PRESETS) {
            addRenderableWidget(Button.builder(Component.literal(String.valueOf(p)), b -> setValue(p, true))
                    .bounds(px, top + 100, pw, 18).build());
            px += pw + gap;
        }
        addRenderableWidget(Button.builder(Component.translatable("createnewagepatch.gui.stirling.done"), b -> onClose())
                .bounds(left + (W - 80) / 2, top + H - 26, 80, 18).build());
    }

    private void setValue(int v, boolean send) {
        value = StirlingHeat.snap(v);
        if (slider != null) slider.syncFromValue();
        if (send) sendToServer();
    }

    private void sendToServer() {
        if (value == sentValue) return;
        if (minecraft != null && minecraft.player != null && minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new SetStirlingHeatPayload(pos, value));
            sentValue = value;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft == null || minecraft.level == null) return;
        if (minecraft.player != null && minecraft.player.distanceToSqr(pos.getCenter()) > 64.0) {
            onClose();
            return;
        }
        BlockEntity be = minecraft.level.getBlockEntity(pos);
        if (be == null) onClose();
    }

    @Override
    public void onClose() {
        sendToServer();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void bevel(GuiGraphics g, int x0, int y0, int x1, int y1, int fill, int hi, int dark) {
        g.fill(x0, y0, x1, y1, dark);
        g.fill(x0, y0, x1 - 1, y1 - 1, hi);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left, top, left + W, top + H, SEAM);
        bevel(g, left + 1, top + 1, left + W - 1, top + H - 1, STEEL, STEEL_HI, STEEL_DARK);
        bevel(g, left + 4, top + 4, left + W - 4, top + 18, BRASS, BRASS_HI, BRASS_DARK);
        for (int[] r : new int[][]{{6, 21}, {W - 9, 21}, {6, H - 8}, {W - 9, H - 8}}) {
            g.fill(left + r[0], top + r[1], left + r[0] + 3, top + r[1] + 3, BRASS_DARK);
            g.fill(left + r[0], top + r[1], left + r[0] + 2, top + r[1] + 2, BRASS_HI);
        }
        // CRT readout
        g.fill(left + 10, top + 23, left + W - 10, top + 69, SEAM);
        g.fill(left + 11, top + 24, left + W - 11, top + 68, CRT);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, left + W / 2, top + 7, 0xFF3B2A0A);

        String heat = value + " T";
        g.drawString(font, Component.translatable("createnewagepatch.gui.stirling.consumption"), left + 16, top + 28, 0xFF9FD89F, false);
        g.drawString(font, heat, left + W - 16 - font.width(heat), top + 28, CRT_GREEN, false);

        String mult = String.format(Locale.ROOT, "x%.1f", StirlingHeat.multiplier(value));
        String out = Component.translatable("createnewagepatch.gui.stirling.output",
                Math.round(StirlingHeat.fullStress(value)), Math.round(StirlingHeat.lowStress(value))).getString();
        g.drawString(font, out, left + 16, top + 42, 0xFF9FD89F, false);
        g.drawString(font, mult, left + W - 16 - font.width(mult), top + 42, CRT_GREEN, false);

        String rpm = StirlingHeat.fullRpm(value) + " RPM";
        String rpmLabel = Component.translatable("createnewagepatch.gui.stirling.speed", StirlingHeat.halfRpm(value)).getString();
        g.drawString(font, rpmLabel, left + 16, top + 56, 0xFF9FD89F, false);
        g.drawString(font, rpm, left + W - 16 - font.width(rpm), top + 56, CRT_GREEN, false);

        String range = Component.translatable("createnewagepatch.gui.stirling.range").getString();
        g.drawCenteredString(font, range, left + W / 2, top + 136, 0xFF3E4650);

        // live engine temperature (client-synced CNA heat), if available
        if (minecraft != null && minecraft.level != null) {
            BlockEntity be = minecraft.level.getBlockEntity(pos);
            if (be instanceof org.antarcticgardens.cna.content.heat.HeatBlockEntity h) {
                String t = Component.translatable("createnewagepatch.gui.stirling.current_heat",
                        String.format(Locale.ROOT, "%.1f", h.getHeat())).getString();
                g.drawCenteredString(font, t, left + W / 2, top + 136, 0xFF3E4650);
            }
        }
    }

    private class HeatSlider extends AbstractSliderButton {
        HeatSlider(int x, int y, int w, int h, int initial) {
            super(x, y, w, h, Component.empty(), toSlider(initial));
            updateMessage();
        }

        void syncFromValue() {
            this.value = toSlider(StirlingSliderScreen.this.value);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("createnewagepatch.gui.stirling.slider", StirlingSliderScreen.this.value));
        }

        @Override
        protected void applyValue() {
            StirlingSliderScreen.this.value = fromSlider(Mth.clamp(this.value, 0.0, 1.0));
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            syncFromValue(); // snap the handle onto the 50 T step
            sendToServer();
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            boolean r = super.keyPressed(keyCode, scanCode, modifiers);
            if (r) {
                syncFromValue();
                sendToServer();
            }
            return r;
        }
    }
}
