package com.loontail.network.mixin;

import com.loontail.network.fabric.client.ui.menu.MenuNetworkController;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the Loontail Network friends panel on the left of the vanilla title
 * screen (after the panorama, before the buttons). The vanilla logo, splash and
 * menu buttons keep their normal positions; only the Realms button is removed
 * ({@link MenuNetworkController}).
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void loontail$renderNetworkPanel(DrawContext ctx, int mouseX, int mouseY, float delta,
                                             CallbackInfo ci) {
        MenuNetworkController.renderPanel((Screen) (Object) this, ctx, mouseX, mouseY, delta);
    }
}
