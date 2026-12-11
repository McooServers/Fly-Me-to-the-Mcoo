package dev.flymetothemcoo.adapter262.proxy;

import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.world.entity.Entity;

/**
 * Pure decision helper for the MC 26.2 kinetic-weapon (spear) forced-dismount path.
 *
 * <p>Verified against the 26.2 bytecode: {@code KineticWeapon.damageEntities} calls
 * {@code LivingEntity.stabAttack(slot, target, damage, hurt, knockback, dismount)}; inside
 * {@code stabAttack} the final boolean triggers {@code target.isPassenger()} followed by
 * {@code target.stopRiding()}. That direct {@code stopRiding} bypasses {@code
 * Player.wantsToStopRiding}, so the existing Shift-dismount guard never sees it.</p>
 */
public final class SpearDismountGuard {
    private SpearDismountGuard() {
    }

    /** True when {@code root} is a FlyMe proxy and not the rider itself. */
    public static boolean isManagedProxyRoot(Entity root, Entity rider) {
        return root != null && root != rider && ProxyTags.isProxy(root.entityTags());
    }

    /**
     * A server player riding a FlyMe proxy must never be knocked out of the seat by the spear's
     * dismount condition. Player-initiated R / Shift dismount, server store, death and logout use
     * other paths and remain unaffected.
     */
    public static boolean allowSpearDismount(boolean riderIsServerPlayer, boolean managedProxyRoot) {
        return !(riderIsServerPlayer && managedProxyRoot);
    }
}