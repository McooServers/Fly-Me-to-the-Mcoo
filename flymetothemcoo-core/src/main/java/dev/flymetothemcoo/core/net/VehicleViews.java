package dev.flymetothemcoo.core.net;

import java.util.List;

/**
 * Immutable GUI view models shared by the adapter protocol codec, the server snapshots and the
 * pure-Java garage rules.
 *
 * <p>They contain no Minecraft, Fabric or HiOre types so both sides can be unit-tested on the core
 * test source set; the adapter keeps only the {@code CustomPacketPayload} wrappers and codecs.</p>
 */
public final class VehicleViews {
    private VehicleViews() {
    }

    /**
     * Authoritative material preview. {@code itemOrTag} is either an exact item id or a
     * {@code #tag} reference; {@code available} is the maximum-flow allocation so overlapping
     * tag/exact requirements never double-count one stack. {@code submitted} is the persisted
     * craft credit for this slot.
     */
    public record MatView(String itemOrTag, int required, int available, int submitted) {
        public MatView {
            itemOrTag = itemOrTag == null ? "" : itemOrTag;
            required = Math.max(0, required);
            available = Math.max(0, available);
            submitted = Math.max(0, submitted);
        }

        /** Legacy accessor used by the PoC screen. */
        public String itemId() {
            return itemOrTag;
        }

        public boolean satisfied() {
            return submitted + available >= required;
        }
    }

    /** One accepted fuel entry preview. */
    public record FuelView(String itemOrTag, int required, int available, float fuelValue) {
        public FuelView {
            itemOrTag = itemOrTag == null ? "" : itemOrTag;
            required = Math.max(0, required);
            available = Math.max(0, available);
            fuelValue = Math.max(0f, fuelValue);
        }

        public boolean satisfied() {
            return available >= required;
        }
    }

    public record DefView(String id, String name, String nameKey, String type, int researchLevels,
                          boolean unlocked, boolean submitted, List<MatView> craftMaterials,
                          List<MatView> repairMaterials, List<FuelView> fuels, boolean craftable,
                          String description, float maxSpeed, int maxAltitude, float maxHealth,
                          int maxOwned, boolean hasAfterburner, float fuelCapacity) {
        public DefView {
            name = name == null ? "" : name;
            nameKey = nameKey == null ? "" : nameKey;
            craftMaterials = craftMaterials == null ? List.of() : List.copyOf(craftMaterials);
            repairMaterials = repairMaterials == null ? List.of() : List.copyOf(repairMaterials);
            fuels = fuels == null ? List.of() : List.copyOf(fuels);
            description = description == null ? "" : description;
            maxSpeed = Float.isFinite(maxSpeed) ? Math.max(0f, maxSpeed) : 0f;
            maxAltitude = Math.max(-64, Math.min(2048, maxAltitude));
            maxHealth = Float.isFinite(maxHealth) && maxHealth > 0f ? maxHealth : 100f;
            maxOwned = maxOwned <= 0 ? 1 : maxOwned;
            fuelCapacity = Float.isFinite(fuelCapacity) && fuelCapacity > 0f ? fuelCapacity : 100f;
        }

        /** Compatibility constructor for callers that do not carry a fuel capacity. */
        public DefView(String id, String name, String nameKey, String type, int researchLevels,
                       boolean unlocked, boolean submitted, List<MatView> craftMaterials,
                       List<MatView> repairMaterials, List<FuelView> fuels, boolean craftable,
                       String description, float maxSpeed, int maxAltitude, float maxHealth,
                       int maxOwned, boolean hasAfterburner) {
            this(id, name, nameKey, type, researchLevels, unlocked, submitted, craftMaterials,
                    repairMaterials, fuels, craftable, description, maxSpeed, maxAltitude,
                    maxHealth, maxOwned, hasAfterburner, 100f);
        }

        /** Compatibility constructor for callers that do not carry a localization key. */
        public DefView(String id, String name, String type, int researchLevels, boolean unlocked,
                       boolean submitted, List<MatView> craftMaterials,
                       List<MatView> repairMaterials, List<FuelView> fuels, boolean craftable,
                       String description, float maxSpeed, int maxAltitude, float maxHealth,
                       int maxOwned, boolean hasAfterburner) {
            this(id, name, "", type, researchLevels, unlocked, submitted, craftMaterials,
                    repairMaterials, fuels, craftable, description, maxSpeed, maxAltitude,
                    maxHealth, maxOwned, hasAfterburner);
        }

        /** Compatibility constructor for callers that do not carry display/performance fields. */
        public DefView(String id, String name, String type, int researchLevels, boolean unlocked,
                       boolean submitted, List<MatView> craftMaterials,
                       List<MatView> repairMaterials, List<FuelView> fuels, boolean craftable) {
            this(id, name, "", type, researchLevels, unlocked, submitted, craftMaterials,
                    repairMaterials, fuels, craftable, "", 0f, 0, 100f, 1, false);
        }

        /** Legacy accessor: craft materials. */
        public List<MatView> materials() {
            return craftMaterials;
        }

        /** True when every craft slot is covered by inventory or persisted credit. */
        public boolean materialsAvailable() {
            for (MatView material : craftMaterials) {
                if (!material.satisfied()) {
                    return false;
                }
            }
            return true;
        }
    }

    public record ToggleView(boolean afterburner, boolean flightSimulator, boolean lowFuelAlert,
                             boolean lowHealthAlert) {
    }

    public record StatsView(double distanceTraveled, double fuelConsumed, long repairMaterialsUsed,
                            int refuelCount, int summonCount, int repairCount) {
    }

    public record InstView(String instanceId, String defId, String name, String nameKey, float health,
                           float maxHealth, float fuel, float maxFuel, String state,
                           ToggleView toggles, StatsView stats, long lastUsedAt) {
        public InstView {
            name = name == null ? "" : name;
            nameKey = nameKey == null ? "" : nameKey;
        }

        /** Compatibility constructor for callers that do not carry a localization key. */
        public InstView(String instanceId, String defId, String name, float health, float maxHealth,
                        float fuel, float maxFuel, String state, ToggleView toggles,
                        StatsView stats, long lastUsedAt) {
            this(instanceId, defId, name, "", health, maxHealth, fuel, maxFuel, state, toggles,
                    stats, lastUsedAt);
        }
    }
}
