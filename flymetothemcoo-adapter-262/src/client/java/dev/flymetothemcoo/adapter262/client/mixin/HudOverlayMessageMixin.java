package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.client.input.DismountOnboardHint;
import dev.flymetothemcoo.adapter262.client.input.VehicleInputSender;
import dev.flymetothemcoo.adapter262.client.input.VehicleKeyBindings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Replaces vanilla's "Press Shift to dismount" overlay with the rebindable FlyMe dismount key
 * while the local player rides a managed proxy.
 *
 * <p>MC 26.2 exposes the overlay on {@link Hud#setOverlayMessage(Component, boolean)}, called by
 * {@code ClientPacketListener#handleSetEntityPassengersPacket} right after boarding. Checking the
 * proxy custom name as a fallback covers the first frame, before {@code ProxyConfigPayload}
 * arrives and registers the entity in {@code ClientProxyStateRegistry}.</p>
 */
@Mixin(Hud.class)
public final class HudOverlayMessageMixin {
    @ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
    private Component flyme$replaceMountOnboardHint(Component message) {
        if (!DismountOnboardHint.isVanillaOnboardMessage(message)) {
            return message;
        }
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) {
            return message;
        }
        Entity vehicle = player.getRootVehicle();
        return DismountOnboardHint.replace(message, VehicleInputSender.isProxy(vehicle),
                VehicleKeyBindings.DISMOUNT_KEY.getTranslatedKeyMessage());
    }
}