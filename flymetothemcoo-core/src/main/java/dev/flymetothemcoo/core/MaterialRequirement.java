package dev.flymetothemcoo.core;

import dev.flymetothemcoo.core.pack.PackSecurity;

/**
 * A craft or repair material requirement. {@link #item()} stores a full item id
 * ({@code minecraft:bamboo}) or a tag reference beginning with {@code #}
 * ({@code #minecraft:planks}) as frozen by {@code VEHICLE_PACK_SPEC.md} §4.7.2.
 */
public record MaterialRequirement(String item, int count) {
    public MaterialRequirement {
        if (item == null || item.isBlank()) {
            throw new IllegalArgumentException("material item id must not be blank");
        }
        item = item.trim();
        PackSecurity.validateItemOrTagId(item, item.startsWith("#"));
        if (count <= 0) {
            throw new IllegalArgumentException("material count must be positive");
        }
    }

    public boolean isTag() {
        return item.startsWith("#");
    }

    public String bareId() {
        return isTag() ? item.substring(1) : item;
    }

    public static MaterialRequirement ofTag(String tag, int count) {
        String normalized = tag != null && tag.startsWith("#") ? tag : "#" + tag;
        return new MaterialRequirement(normalized, count);
    }
}