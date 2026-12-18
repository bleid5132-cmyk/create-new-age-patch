package com.createnewagepatch.menu.client;

import com.createnewagepatch.CreateNewAgePatch;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Moves the Deep Create Config (Create Deep Seas) button on the main menu to the bottom-left corner.
 * Identifies the button by class/package name only (no compile dependency). Never moves any other widget.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class DeepCreateButtonRelocator {
    private static final int MARGIN = 6;
    private static final int GAP = 4;

    private DeepCreateButtonRelocator() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInitPost(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof TitleScreen screen) relocate(screen, event.getListenersList());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(ScreenEvent.Render.Pre event) {
        // Re-apply every frame so the position is correct even if another mod adds its button after our init handler.
        if (event.getScreen() instanceof TitleScreen screen) relocate(screen, screen.children());
    }

    private static boolean isDeepButton(AbstractWidget w) {
        String n = w.getClass().getName().toLowerCase(Locale.ROOT);
        if (n.contains("createnewagepatch")) return false;
        if (n.contains("deepseas") || n.contains("deepcreate") || n.contains("deep_create") || n.contains("create_submarine")) {
            return w.getWidth() <= 28 && w.getHeight() <= 28;
        }
        return false;
    }

    private static boolean isCreateButton(AbstractWidget w) {
        String n = w.getClass().getName().toLowerCase(Locale.ROOT);
        return n.contains("create") && n.contains("opencreatemenubutton");
    }

    private static void relocate(TitleScreen screen, List<? extends GuiEventListener> listeners) {
        if (!PatchClientConfig.moveDeepButton()) return;
        List<AbstractWidget> widgets = new ArrayList<>();
        AbstractWidget deep = null;
        for (GuiEventListener l : listeners) {
            if (l instanceof AbstractWidget w) {
                widgets.add(w);
                if (deep == null && isDeepButton(w)) deep = w;
            }
        }
        if (deep == null) return;

        int sw = screen.width;
        int sh = screen.height;
        int x;
        int y;
        AbstractWidget create = null;
        for (AbstractWidget w : widgets) {
            if (w != deep && isCreateButton(w) && w.getX() < 120 && w.getY() > sh - 64) {
                create = w;
                break;
            }
        }
        if (create != null) {
            x = create.getX() + create.getWidth() + GAP;
            y = create.getY();
        } else {
            x = MARGIN;
            y = sh - deep.getHeight() - MARGIN;
        }

        // Nudge right past any other widget that occupies the target spot.
        for (int guard = 0; guard < 16; guard++) {
            AbstractWidget hit = null;
            for (AbstractWidget w : widgets) {
                if (w == deep || !w.visible) continue;
                if (overlaps(x, y, deep.getWidth(), deep.getHeight(), w)) { hit = w; break; }
            }
            if (hit == null) break;
            x = hit.getX() + hit.getWidth() + GAP;
        }
        if (x + deep.getWidth() > sw) x = Math.max(0, sw - deep.getWidth() - MARGIN);

        if (deep.getX() != x) deep.setX(x);
        if (deep.getY() != y) deep.setY(y);
    }

    private static boolean overlaps(int x, int y, int w, int h, AbstractWidget o) {
        return x < o.getX() + o.getWidth() && x + w > o.getX() && y < o.getY() + o.getHeight() && y + h > o.getY();
    }
}
