package com.createnewagepatch.mixin;

import com.createnewagepatch.menu.client.MenuButtonRenderer;
import com.createnewagepatch.menu.client.PatchClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyles the standard text buttons on the main menu (TitleScreen) with the custom pixel-art timber/brass
 * button matching the custom All of Create background. Position, size and click behaviour are never changed.
 * Small icon buttons (width or height &lt;= 30, e.g. language, accessibility, Create, Deep Create Config) are left untouched.
 */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonTitleMixin {
    @Shadow
    protected float alpha;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void createnewagepatch$customTitleButton(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!(Minecraft.getInstance().screen instanceof TitleScreen)) return;
        if (!PatchClientConfig.customButtonsEnabled()) return;
        AbstractButton self = (AbstractButton) (Object) this;
        if (self.getWidth() <= MenuButtonRenderer.MIN_TEXT_BUTTON_SIZE || self.getHeight() <= 12) return;
        if (MenuButtonRenderer.render(self, graphics, this.alpha)) {
            ci.cancel();
        }
    }
}
