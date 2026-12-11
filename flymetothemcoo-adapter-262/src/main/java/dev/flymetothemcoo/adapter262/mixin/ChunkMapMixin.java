package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.proxy.ProxyRenderDistance;
import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Widens only FlyMe proxy entity tracking to 12 chunks (192 blocks). Vanilla mobs, minecarts and
 * players keep their registered {@code clientTrackingRange}; no entity type is re-registered.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @ModifyVariable(method = "addEntity", at = @At(value = "STORE", ordinal = 0))
    private int flyme$extendProxyTrackingRange(int range, Entity entity) {
        if (entity == null) {
            return range;
        }
        return ProxyRenderDistance.trackingRange(ProxyTags.isProxy(entity.entityTags()), range);
    }
}