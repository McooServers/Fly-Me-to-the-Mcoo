package dev.flymetothemcoo.adapter262.proxy;

import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;

/**
 * Side-safe callback hooks populated by the client entrypoint so common mixins never reference
 * client-only classes directly.
 */
public final class ProxyClientHooks {
    private static volatile BiPredicate<Entity, Entity> suppressSeatYawRotation = (proxy, passenger) -> false;
    private static volatile Predicate<Entity> managedProxy = entity -> false;

    private ProxyClientHooks() {
    }

    public static void setSuppressSeatYawRotation(BiPredicate<Entity, Entity> predicate) {
        suppressSeatYawRotation = predicate == null ? (proxy, passenger) -> false : predicate;
    }

    public static boolean isSeatYawSuppressed(Entity proxy, Entity passenger) {
        return suppressSeatYawRotation.test(proxy, passenger);
    }

    /** Client-provided managed-proxy test; always false on a dedicated server. */
    public static void setManagedProxyPredicate(Predicate<Entity> predicate) {
        managedProxy = predicate == null ? entity -> false : predicate;
    }

    public static boolean isManagedProxy(Entity entity) {
        return entity != null && managedProxy.test(entity);
    }
}
