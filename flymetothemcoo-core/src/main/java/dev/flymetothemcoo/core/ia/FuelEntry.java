package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.pack.PackSecurity;

/**
 * A single accepted fuel declaration. {@link #item()} stores either a full item id
 * ({@code minecraft:coal}) or a tag reference beginning with {@code #}
 * ({@code #minecraft:coals}) as frozen by {@code VEHICLE_PACK_SPEC.md} §4.7.4.
 */
public record FuelEntry(String item, int count, float fuelValue) {
    public static final String VANILLA_FURNACE_FUEL_PRESET = "vanilla_furnace_fuel";

    public FuelEntry {
        if (item == null || item.isBlank()) {
            throw new IllegalArgumentException("fuel item must not be blank");
        }
        item = item.trim();
        if (item.startsWith("#")) {
            PackSecurity.validateItemOrTagId(item, true);
        } else {
            PackSecurity.validateItemOrTagId(item, false);
        }
        count = Math.max(1, count);
        if (!Float.isFinite(fuelValue) || fuelValue < 0f) {
            throw new IllegalArgumentException("fuel_value must be finite and >= 0");
        }
    }

    public boolean isTag() {
        return item.startsWith("#");
    }

    public String bareId() {
        return isTag() ? item.substring(1) : item;
    }
}