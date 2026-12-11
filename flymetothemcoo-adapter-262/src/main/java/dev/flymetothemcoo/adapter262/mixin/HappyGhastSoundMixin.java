package dev.flymetothemcoo.adapter262.mixin;

import dev.flymetothemcoo.adapter262.proxy.ProxyClientHooks;
import dev.flymetothemcoo.core.ProxyTags;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Silences vanilla Happy Ghast harness mount/dismount cues on managed proxies.
 *
 * <p>Vanilla {@code HappyGhast#addPassenger}/{@code removePassenger} call
 * {@code HARNESS_GOGGLES_DOWN}/{@code HARNESS_GOGGLES_UP} through {@code Level.playSound}. The
 * vehicle runtime plays the vanilla horse saddle cue instead on the modded client.</p>
 */
@Mixin(HappyGhast.class)
public abstract class HappyGhastSoundMixin {

    @Redirect(method = "addPassenger", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/"
                    + "Entity;DDDLnet/minecraft/sounds/SoundEvent;"
                    + "Lnet/minecraft/sounds/SoundSource;FF)V"))
    private void flyme$silenceProxyMountSound(Level level, Entity source, double x, double y,
                                              double z, SoundEvent sound,
                                              SoundSource category, float volume, float pitch) {
        if (!flyme$isManagedProxy()) {
            level.playSound(source, x, y, z, sound, category, volume, pitch);
        }
    }

    @Redirect(method = "removePassenger", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/"
                    + "Entity;DDDLnet/minecraft/sounds/SoundEvent;"
                    + "Lnet/minecraft/sounds/SoundSource;FF)V"))
    private void flyme$silenceProxyDismountSound(Level level, Entity source, double x, double y,
                                                 double z, SoundEvent sound,
                                                 SoundSource category, float volume,
                                                 float pitch) {
        if (!flyme$isManagedProxy()) {
            level.playSound(source, x, y, z, sound, category, volume, pitch);
        }
    }

    private boolean flyme$isManagedProxy() {
        Entity self = (Entity) (Object) this;
        return ProxyTags.isProxy(self.entityTags())
                || ProxyClientHooks.isManagedProxy(self)
                // Scoreboard tags are server-only; the custom name is synced to clients and is
                // set by ProxyEntityController, so it covers the first mount packet race.
                || (self.hasCustomName() && self.getCustomName() != null
                && ProxyTags.PROXY.equals(self.getCustomName().getString()));
    }
}