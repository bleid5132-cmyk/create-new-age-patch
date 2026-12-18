package com.createnewagepatch.mixin;

import com.createnewagepatch.menu.client.MainMenuRenderer;
import com.createnewagepatch.menu.client.PatchClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * On the main menu, replaces the resource-pack logo (minecraft.png + edition.png, which Paxi packs may override)
 * with the mod's own ALL OF CREATE / CUSTOM EDITION logo drawn from the mod jar.
 */
@Mixin(LogoRenderer.class)
public abstract class LogoRendererMixin {
    @Inject(method = "renderLogo(Lnet/minecraft/client/gui/GuiGraphics;IFI)V", at = @At("HEAD"), cancellable = true)
    private void createnewagepatch$customLogo(GuiGraphics graphics, int screenWidth, float alpha, int heightOffset, CallbackInfo ci) {
        if (!PatchClientConfig.customBackgroundEnabled()) return;
        if (!(Minecraft.getInstance().screen instanceof TitleScreen)) return;
        if (MainMenuRenderer.drawLogo(graphics, screenWidth)) {
            ci.cancel();
        }
    }
}
