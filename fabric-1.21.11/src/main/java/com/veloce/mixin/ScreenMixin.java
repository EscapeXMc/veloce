package com.veloce.mixin;

import com.veloce.DebugHudOverlay;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders the Veloce debug HUD over open screens (menus, chat, config).
 * The overlay deduplicates per frame, so it is drawn at most once.
 */
@Mixin(Screen.class)
public class ScreenMixin {

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("TAIL"))
    private void veloce$renderDebugHud(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        DebugHudOverlay.render(context);
    }
}
