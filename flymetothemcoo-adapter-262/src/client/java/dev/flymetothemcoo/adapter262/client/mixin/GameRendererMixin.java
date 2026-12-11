package dev.flymetothemcoo.adapter262.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.flymetothemcoo.adapter262.client.camera.CameraAttitudeMath;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.camera.VehicleCameraTransform;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Ported from ImmersiveAircraft 26.2 {@code GameRendererMixin} (GPL-3.0). Applies the first-person
 * cockpit camera offset while riding a managed proxy; the real roll/pitch now lives in
 * {@link net.minecraft.client.Camera} when attitude sync is enabled.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Camera mainCamera;

    @Unique
    private DeltaTracker flyme$deltaTracker;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void flyme$captureDeltaTracker(DeltaTracker deltaTracker, CallbackInfo ci) {
        this.flyme$deltaTracker = deltaTracker;
    }

    @ModifyArgs(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;bobHurt(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void flyme$applyVehicleCameraTransform(Args args) {
        PoseStack poseStack = args.get(1);
        Entity entity = mainCamera.entity();
        if (entity != null && !mainCamera.isDetached()) {
            Entity rootVehicle = entity.getRootVehicle();
            if (ClientProxyStateRegistry.isManagedProxy(rootVehicle) && flyme$deltaTracker != null) {
                float partialTicks = mainCamera.getCameraEntityPartialTicks(flyme$deltaTracker);
                ClientProxyState proxyState = ClientProxyStateRegistry.get(rootVehicle);
                boolean attitudeSynced = proxyState != null && proxyState.hasTelemetry
                        && CameraAttitudeMath.shouldSync(
                                false,
                                entity instanceof Player player && player.isLocalPlayer(),
                                true,
                                ClientSettings.get().cameraAttitudeSync(),
                                MouseFlight.isEnabledFor(rootVehicle));
                VehicleCameraTransform.apply(poseStack, partialTicks, entity, rootVehicle,
                        mainCamera.xRot(), mainCamera.yRot(), attitudeSynced);
            }
        }
    }
}
