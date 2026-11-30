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

    private ProxyTags() {
    }

    public static String ownerTag(UUID owner) {
        return OWNER_PREFIX + owner;
    }

    public static boolean isProxy(Set<String> tags) {
        return tags.contains(PROXY);
    }

    public static boolean isOwner(Set<String> tags, UUID player) {
        return tags.contains(ownerTag(player));
    }

    public static boolean isAir(Set<String> tags) {
        return tags.contains(TYPE_AIR);
    }
}