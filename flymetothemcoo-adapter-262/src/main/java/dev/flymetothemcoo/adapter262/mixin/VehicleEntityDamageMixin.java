package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ground proxies are vanilla minecarts ({@code AbstractMinecart extends VehicleEntity}).
 *
 * <p>{@code VehicleEntity#hurtServer} destroys the cart after 40 accumulated damage and, more
 * importantly, a creative player's punch immediately {@code discard()}s it because
 * {@code Entity#isInvulnerableToBase} deliberately lets creative players through. Setting
 * {@code setInvulnerable(true)} on the proxy therefore does not stop a one-punch removal. Every
 * player/weapon/projectile/explosion hit on a managed proxy is cancelled here; the platform's own
 * {@code discard()} lifecycle and {@code /kill} ({@code generic_kill}) stay available.</p>
 */
@Mixin(VehicleEntity.class)
public abstract class VehicleEntityDamageMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void flyme$ignoreManagedProxyDamage(ServerLevel level, DamageSource source,
                                                float amount,
                                                CallbackInfoReturnable<Boolean> callback) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (ProxyTags.shouldIgnoreDamage(vehicle.entityTags(),
                source.is(DamageTypes.GENERIC_KILL))) {
            callback.setReturnValue(false);
        }
    }
}