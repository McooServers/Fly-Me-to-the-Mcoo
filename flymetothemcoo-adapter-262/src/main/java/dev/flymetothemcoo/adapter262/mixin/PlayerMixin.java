package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.proxy.ProxyClientHooks;
import dev.flymetothemcoo.core.ProxyTags;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks vanilla Shift-dismount only for clients that can actually receive the dedicated-key
 * prompt. A player on a pure vanilla client must always keep the vanilla Shift behaviour.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void flyme$guardManagedProxyDismount(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        Entity rootVehicle = self.getRootVehicle();
        if (rootVehicle == null || rootVehicle == self) {
            return;
        }
        if (self.level().isClientSide()) {
            if (ProxyClientHooks.isManagedProxy(rootVehicle)) {
                cir.setReturnValue(false);
            }
            return;
        }
        if (!ProxyTags.isProxy(rootVehicle.entityTags())) {
            return;
        }
        if (self instanceof ServerPlayer serverPlayer
                && (ServerPlayNetworking.canSend(serverPlayer,
                        VehicleNetworking.ProxyTelemetryPayload.TYPE)
                || ServerPlayNetworking.canSend(serverPlayer,
                        VehicleNetworking.ProxyConfigPayload.TYPE))) {
            cir.setReturnValue(false);
        }
    }

    /** A rider always sits upright inside the proxy; Shift must not morph the model to crouching. */
    @ModifyArg(method = "updatePlayerPose", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;setPose(Lnet/minecraft/world/entity/Pose;)V"))
    private Pose flyme$keepRiderStanding(Pose pose) {
        Player self = (Player) (Object) this;
        Entity rootVehicle = self.getRootVehicle();
        if (rootVehicle == null || rootVehicle == self) {
            return pose;
        }
        boolean managed = self.level().isClientSide()
                ? ProxyClientHooks.isManagedProxy(rootVehicle)
                : ProxyTags.isProxy(rootVehicle.entityTags());
        if (managed && (pose == Pose.STANDING || pose == Pose.CROUCHING)) {
            return Pose.STANDING;
        }
        return pose;
    }
}