package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shifts the vanilla crosshair to {@link MouseFlight#CROSSHAIR_HEIGHT} while MouseFlight is active,
 * matching ImmersiveAircraft 26.2 {@code GuiMixin} (GPL-3.0).
 */
@Mixin(Hud.class)
public final class HudMixin {
    @Inject(method = "extractCrosshair", at = @At("HEAD"))
    private void flyme$moveCrosshair(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (MouseFlight.isEnabled()) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(0.0f, graphics.guiHeight() * (MouseFlight.CROSSHAIR_HEIGHT - 0.5f));
        }
    }

    @Inject(method = "extractCrosshair", at = @At("RETURN"))
    private void flyme$restoreCrosshair(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (MouseFlight.isEnabled()) {
            graphics.pose().popMatrix();
        }
    }
}
