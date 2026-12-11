package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.server.ProxyDismountBridge;
import dev.flymetothemcoo.adapter262.server.VehicleRuntime;
import dev.flymetothemcoo.adapter262.server.VehicleRuntimeRegistry;
import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Replaces vanilla's "top of the bounding box" dismount point for FlyMe proxy vehicles only.
 *
 * <p>26.2 {@code LivingEntity.dismountVehicle} calls
 * {@code Entity.getDismountLocationForPassenger}. {@code HappyGhast} and {@code AbstractMinecart}
 * override that method with {@code (x, boundingBox.maxY, z)}, which drops a pilot from the rotor
 * height of tall aircraft. The redirect is intentionally scoped to managed proxies, so vanilla
 * happy ghasts, minecarts and every other vehicle keep their original behaviour.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDismountMixin {
    @Redirect(method = "dismountVehicle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getDismountLocationForPassenger"
                    + "(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 flyme$dismountBesideManagedProxy(Entity vehicle, LivingEntity passenger) {
        if (!vehicle.level().isClientSide() && ProxyTags.isProxy(vehicle.entityTags())) {
            VehicleRuntime runtime = VehicleRuntimeRegistry.find(vehicle);
            if (runtime != null) {
                Vec3 beside = ProxyDismountBridge.find(vehicle, runtime.definition());
                if (beside != null) {
                    return beside;
                }
            }
        }
        return vehicle.getDismountLocationForPassenger(passenger);
    }
}