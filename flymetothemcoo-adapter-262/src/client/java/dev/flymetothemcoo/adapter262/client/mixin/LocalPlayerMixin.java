package dev.flymetothemcoo.adapter262.client.mixin;

import com.mojang.authlib.GameProfile;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ported from ImmersiveAircraft 26.2 {@code ClientPlayerEntityMixin} (GPL-3.0). Keeps
 * first/third-person yaw synced with smoothed vehicle yaw when MouseFlight is off, and prevents
 * crouching animation while riding a managed proxy.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin extends AbstractClientPlayer {
    public LocalPlayerMixin(ClientLevel world, GameProfile profile) {
        super(world, profile);
    }

    @Inject(method = "getViewYRot", at = @At("HEAD"), cancellable = true)
    private void flyme$mouseFlightYaw(float tickDelta, CallbackInfoReturnable<Float> cir) {
        Entity rootVehicle = getRootVehicle();
        if (ClientProxyStateRegistry.isManagedProxy(rootVehicle) && MouseFlight.isPiloting(rootVehicle)) {
            float yaw = getYRot();
            if (!MouseFlight.isEnabledFor(rootVehicle)) {
                ClientProxyState state = ClientProxyStateRegistry.get(rootVehicle);
                if (!flyme$suppressVehicleYaw()) {
                    if (state != null && state.hasTelemetry) {
                        // Use the same smoothed clock as the renderer; never mix in the 6.67 Hz
                        // byte-quantized vanilla entity yaw, which caused audible/visible jitter.
                        // wrapDegrees keeps the partial-tick delta on the shortest arc across +-180.
                        yaw += Mth.wrapDegrees(state.yaw(tickDelta) - state.yaw);
                    } else {
                        yaw += rootVehicle.getViewYRot(tickDelta) - rootVehicle.getYRot();
                    }
                }
            }
            cir.setReturnValue(yaw);
        }
    }

    /**
     * With the split-axis free camera enabled, turning Yaw follow off must really detach the
     * vehicle's delta yaw from the player view. Free look also always keeps the player's own yaw.
     */
    private static boolean flyme$suppressVehicleYaw() {
        ClientSettings settings = ClientSettings.get();
        if (!settings.threeAxisFreeCamera() || !settings.firstPersonAttitudeFollow()) {
            return false;
        }
        if (MouseFlight.FREE_LOOK_KEY.isDown() || settings.followYaw()) {
            return false;
        }
        return Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    @Inject(method = "isCrouching()Z", at = @At("HEAD"), cancellable = true)
    private void flyme$disableVehicleCrouch(CallbackInfoReturnable<Boolean> cir) {
        if (ClientProxyStateRegistry.isManagedProxy(getRootVehicle())) {
            cir.setReturnValue(false);
        }
    }
}
