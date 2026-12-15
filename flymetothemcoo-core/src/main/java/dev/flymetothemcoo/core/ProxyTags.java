package dev.flymetothemcoo.core;

import java.util.Set;
import java.util.UUID;

/**
 * Stable scoreboard tags used to identify proxy entities without registering custom registry content.
 */
public final class ProxyTags {
    public static final String PROXY = FlyMeToTheMcoo.MOD_ID + ":proxy";
    public static final String TYPE_AIR = FlyMeToTheMcoo.MOD_ID + ":type:air";
    public static final String TYPE_GROUND = FlyMeToTheMcoo.MOD_ID + ":type:ground";
    public static final String OWNER_PREFIX = FlyMeToTheMcoo.MOD_ID + ":owner:";
    public static final String INSTANCE_PREFIX = FlyMeToTheMcoo.MOD_ID + ":instance:";

    private ProxyTags() {
    }

    public static String ownerTag(UUID owner) {
        return OWNER_PREFIX + owner;
    }

    public static String instanceTag(UUID instance) {
        return INSTANCE_PREFIX + instance;
    }

    public static boolean isProxy(Set<String> tags) {
        return tags.contains(PROXY);
    }

    /**
     * True when proxy damage must be ignored. Vanilla {@code VehicleEntity#hurtServer} lets a
     * creative player's punch {@code discard()} a minecart and destroys it after 40 accumulated
     * damage, and {@code Entity#isInvulnerableToBase} deliberately exempts creative players, so
     * the proxy's invulnerable flag is not enough. Only the platform's own {@code discard()} /
     * {@code /kill} path may remove a managed proxy; {@code generic_kill} is therefore exempt.
     */
    public static boolean shouldIgnoreDamage(Set<String> tags, boolean genericKill) {
        return !genericKill && isProxy(tags);
    }

    public static boolean isOwner(Set<String> tags, UUID player) {
        return tags.contains(ownerTag(player));
    }

    public static boolean isAir(Set<String> tags) {
        return tags.contains(TYPE_AIR);
    }

    public static UUID ownerOf(Set<String> tags) {
        for (String tag : tags) {
            if (tag.startsWith(OWNER_PREFIX)) {
                try {
                    return UUID.fromString(tag.substring(OWNER_PREFIX.length()));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    public static UUID instanceOf(Set<String> tags) {
        for (String tag : tags) {
            if (tag.startsWith(INSTANCE_PREFIX)) {
                try {
                    return UUID.fromString(tag.substring(INSTANCE_PREFIX.length()));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}