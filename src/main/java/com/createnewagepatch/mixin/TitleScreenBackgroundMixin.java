package com.createnewagepatch.mixin;

import com.createnewagepatch.menu.client.MainMenuRenderer;
import com.createnewagepatch.menu.client.PatchClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the vanilla rotating panorama on the main menu with the flat custom background. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenBackgroundMixin {
    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void createnewagepatch$customPanorama(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        if (!PatchClientConfig.customBackgroundEnabled()) return;
        Screen self = (Screen) (Object) this;
        MainMenuRenderer.drawBackground(graphics, self.width, self.height);
        ci.cancel();
    }
}
