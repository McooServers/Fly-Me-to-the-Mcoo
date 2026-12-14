package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.ia.FuelEntry;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;

import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optBool;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optFloat;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optInt;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.optString;
import static dev.flymetothemcoo.adapter262.definition.DefinitionJsonSupport.requireObject;

/** Reads {@code research}, craft/repair materials and the fuel system (including migration). */
final class EconomySectionReader {
    private EconomySectionReader() {
    }

    static int readResearch(JsonObject root, boolean strictPack) {
        if (!root.has("research") || !root.get("research").isJsonObject()) {
            if (strictPack) {
                throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: research");
            }
            return 0;
        }
        JsonObject research = root.getAsJsonObject("research");
        if (strictPack && (!research.has("levels") || research.get("levels").isJsonNull())) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack field: research.levels");
        }
        return Math.max(0, optInt(research, "levels", 0));
    }

    static List<MaterialRequirement> readMaterials(JsonObject root, String section, boolean v3,
                                                   boolean strictPack, String sourceLabel,
                                                   Logger logger) {
        if (!root.has(section) || !root.get(section).isJsonObject()) {
            if (strictPack) {
                throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: " + section);
            }
            return List.of();
        }
        JsonObject obj = root.getAsJsonObject(section);
        if (v3) {
            rejectSchedulingFields(obj, section, sourceLabel);
        } else {
            warnSchedulingFields(obj, section, sourceLabel, logger);
        }
        if (obj.has("instant") && v3) {
            logger.warn("event=vehicle.deprecated_field source={} field={}.instant", sourceLabel, section);
        }
        if (!obj.has("materials") || !obj.get("materials").isJsonArray()) {
            if (strictPack) {
                throw new IllegalArgumentException("MANIFEST_INVALID: " + section + ".materials must be an array");
            }
            return List.of();
        }
        JsonArray materials = obj.getAsJsonArray("materials");
        int maxMaterials = "craft".equals(section)
                ? PackSecurity.MAX_CRAFT_MATERIALS : PackSecurity.MAX_REPAIR_MATERIALS;
        if (materials.size() > maxMaterials) {
            throw new IllegalArgumentException("MATERIALS_TOO_MANY: " + section + ".materials has "
                    + materials.size() + " entries, maximum is " + maxMaterials);
        }
        List<MaterialRequirement> result = new ArrayList<>();
        for (JsonElement element : materials) {
            JsonObject material = requireObject(element, section + ".materials[]");
            String item = optString(material, "item", "");
            String tag = optString(material, "tag", "");
            if (!item.isEmpty() && !tag.isEmpty()) {
                throw new IllegalArgumentException("MATERIAL_INVALID: exactly one of item/tag is allowed");
            }
            if (item.isEmpty() && tag.isEmpty()) {
                throw new IllegalArgumentException("MATERIAL_INVALID: one of item/tag is required");
            }
            int count = optInt(material, "count", 1);
            if (count < 1) {
                throw new IllegalArgumentException("MATERIAL_INVALID: count must be >= 1");
            }
            if (!item.isEmpty()) {
                PackSecurity.validateItemOrTagId(item, false);
                result.add(new MaterialRequirement(item, count));
            } else {
                String normalizedTag = tag.startsWith("#") ? tag : "#" + tag;
                PackSecurity.validateItemOrTagId(normalizedTag, true);
                result.add(new MaterialRequirement(normalizedTag, count));
            }
        }
        if (strictPack && result.isEmpty()) {
            throw new IllegalArgumentException("MANIFEST_INVALID: " + section + ".materials must not be empty");
        }
        return result;
    }

    record RepairReadResult(List<MaterialRequirement> materials, float healthPerBatch) {
    }

    static RepairReadResult readRepair(JsonObject root, int schema, boolean strictPack,
                                       String sourceLabel, Logger logger) {
        List<MaterialRequirement> materials = readMaterials(root, "repair", schema >= 3,
                strictPack, sourceLabel, logger);
        float healthPerBatch = 0f;
        if (root.has("repair") && root.get("repair").isJsonObject()) {
            JsonObject repair = root.getAsJsonObject("repair");
            healthPerBatch = optFloat(repair, "health_per_batch", 0f);
            if (schema >= 3 && strictPack && healthPerBatch <= 0f) {
                throw new IllegalArgumentException("REPAIR_INVALID: health_per_batch is required");
            }
            if (healthPerBatch <= 0f) {
                logger.warn("event=vehicle.deprecated_field source={} field=repair.health_per_batch", sourceLabel);
            }
        } else if (strictPack) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: repair");
        }
        return new RepairReadResult(materials, healthPerBatch);
    }

    record FuelReadResult(boolean enabled, float capacity, float consumption,
                          float blocksPerFuel, List<FuelEntry> entries,
                          List<String> acceptedFuels) {
    }

    static FuelReadResult readFuel(JsonObject root, boolean v3, boolean strictPack,
                                   String sourceLabel, Logger logger) {
        boolean enabled = true;
        float capacity = 100f;
        boolean hasConsumption = false;
        float consumption = 1.5f;
        boolean hasBlocksPerFuel = false;
        float blocksPerFuel = 0f;
        List<FuelEntry> entries = new ArrayList<>();
        List<String> accepted = new ArrayList<>();
        boolean hasSection = root.has("fuel_system") && root.get("fuel_system").isJsonObject();
        if (hasSection) {
            JsonObject fuel = root.getAsJsonObject("fuel_system");
            enabled = optBool(fuel, "enabled", true);
            capacity = optFloat(fuel, "capacity", 100f);
            hasConsumption = fuel.has("consumption") && !fuel.get("consumption").isJsonNull();
            consumption = optFloat(fuel, "consumption", 1.5f);
            hasBlocksPerFuel = fuel.has("blocks_per_fuel")
                    && !fuel.get("blocks_per_fuel").isJsonNull();
            if (hasBlocksPerFuel) {
                blocksPerFuel = optFloat(fuel, "blocks_per_fuel", 0f);
                if (!Float.isFinite(blocksPerFuel) || blocksPerFuel <= 0f) {
                    throw new IllegalArgumentException("FUEL_INVALID: blocks_per_fuel must be > 0");
                }
            }
            if (enabled && v3) {
                if (!fuel.has("capacity") || !fuel.has("accepted")
                        || (!hasBlocksPerFuel && !hasConsumption)) {
                    throw new IllegalArgumentException("FUEL_SYSTEM_INCOMPLETE");
                }
            }
            if (fuel.has("accepted") && !fuel.get("accepted").isJsonNull()) {
                JsonElement acceptedElement = fuel.get("accepted");
                if (acceptedElement.isJsonPrimitive()) {
                    String value = acceptedElement.getAsString().trim();
                    if (!value.isEmpty()) {
                        if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(value)) {
                            accepted.add(FuelEntry.VANILLA_FURNACE_FUEL_PRESET);
                        } else {
                            PackSecurity.validateItemOrTagId(value, value.startsWith("#"));
                            entries.add(new FuelEntry(value, 1, 1.0f));
                            accepted.add(value);
                        }
                    }
                } else if (acceptedElement.isJsonArray()) {
                    for (JsonElement element : acceptedElement.getAsJsonArray()) {
                        readFuelEntry(element, v3, entries, accepted);
                    }
                }
            }
            if (enabled && strictPack && accepted.isEmpty()) {
                throw new IllegalArgumentException("FUEL_SYSTEM_INCOMPLETE: accepted must not be empty");
            }
        } else if (strictPack) {
            throw new IllegalArgumentException("MANIFEST_INVALID: missing required pack section: fuel_system");
        }
        if (!Float.isFinite(capacity) || capacity <= 0f) {
            capacity = 100f;
        }
        if (!Float.isFinite(consumption) || consumption < 0f) {
            consumption = 1.5f;
        }
        if (!hasBlocksPerFuel && !hasConsumption) {
            // Modern packs that omit both legacy consumption and blocks_per_fuel get the default
            // 40 blocks per fuel unit; legacy packs declaring consumption keep time-based burn.
            blocksPerFuel = 40.0f;
        }
        if (accepted.isEmpty()) {
            if (v3) {
                accepted.add(FuelEntry.VANILLA_FURNACE_FUEL_PRESET);
            } else {
                logger.warn("event=vehicle.deprecated_field source={} field=fuel_system.accepted "
                        + "(legacy default coal/charcoal)", sourceLabel);
                entries.add(new FuelEntry("minecraft:coal", 1, 80.0f));
                entries.add(new FuelEntry("minecraft:charcoal", 1, 80.0f));
                accepted.add("minecraft:coal");
                accepted.add("minecraft:charcoal");
            }
        }
        return new FuelReadResult(enabled, capacity, consumption, blocksPerFuel, entries, accepted);
    }

    private static void readFuelEntry(JsonElement element, boolean v3, List<FuelEntry> entries,
                                      List<String> accepted) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString().trim();
            if (value.isEmpty()) {
                return;
            }
            if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(value)) {
                accepted.add(FuelEntry.VANILLA_FURNACE_FUEL_PRESET);
                return;
            }
            PackSecurity.validateItemOrTagId(value, value.startsWith("#"));
            entries.add(new FuelEntry(value, 1, 1.0f));
            accepted.add(value);
            return;
        }
        JsonObject object = requireObject(element, "fuel_system.accepted[]");
        String item = optString(object, "item", "");
        String tag = optString(object, "tag", "");
        if (!item.isEmpty() && !tag.isEmpty()) {
            throw new IllegalArgumentException("FUEL_INVALID: exactly one of item/tag is allowed");
        }
        if (item.isEmpty() && tag.isEmpty()) {
            throw new IllegalArgumentException("FUEL_INVALID: one of item/tag is required");
        }
        int count = optInt(object, "count", 1);
        if (count < 1) {
            throw new IllegalArgumentException("FUEL_INVALID: count must be >= 1");
        }
        float fuelValue = optFloat(object, "fuel_value", 1.0f);
        if (!Float.isFinite(fuelValue) || fuelValue <= 0f) {
            throw new IllegalArgumentException("FUEL_INVALID: fuel_value must be > 0");
        }
        String value = !item.isEmpty() ? item : (tag.startsWith("#") ? tag : "#" + tag);
        PackSecurity.validateItemOrTagId(value, value.startsWith("#"));
        entries.add(new FuelEntry(value, count, fuelValue));
        accepted.add(value);
    }

    private static void rejectSchedulingFields(JsonObject section, String name, String sourceLabel) {
        if (section.has("time_seconds") || section.has("queue_size")) {
            throw new IllegalArgumentException("DEPRECATED_SCHEDULING_FIELD: " + name);
        }
    }

    private static void warnSchedulingFields(JsonObject section, String name, String sourceLabel,
                                             Logger logger) {
        for (String field : new String[] {"time_seconds", "queue_size", "instant"}) {
            if (section.has(field)) {
                logger.warn("event=vehicle.deprecated_field source={} field={}.{}", sourceLabel, name, field);
            }
        }
    }
}