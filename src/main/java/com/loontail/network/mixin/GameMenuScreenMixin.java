package com.loontail.network.mixin;

import com.loontail.network.fabric.client.ui.menu.MenuNetworkController;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the embedded Loontail Network panel into the pause menu, just after the
 * vanilla background and before the (repositioned) buttons render on top.
 */
@Mixin(GameMenuScreen.class)
public class GameMenuScreenMixin {

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void loontail$renderNetworkPanel(DrawContext ctx, int mouseX, int mouseY, float delta,
                                             CallbackInfo ci) {
        MenuNetworkController.renderPanel((Screen) (Object) this, ctx, mouseX, mouseY, delta);
    }
}
