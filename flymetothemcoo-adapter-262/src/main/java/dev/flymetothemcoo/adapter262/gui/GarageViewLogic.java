package dev.flymetothemcoo.adapter262.gui;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.flymetothemcoo.core.ia.FuelEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Pure-Java garage view logic shared by the client GUI and regression tests.
 *
 * <p>No Minecraft, Fabric or HiOre types are referenced so the rules can be unit-tested on the
 * server-side test source set. Every enablement rule here mirrors the server-side prechecks in
 * {@code VehicleService}/{@code InventoryEconomy}; the server remains the final authority.</p>
 */
public final class GarageViewLogic {
    public static final int FILTER_ALL = 0;
    public static final int FILTER_AIR = 1;
    public static final int FILTER_GROUND = 2;
    public static final int COUNT_OK_ARGB = 0xFF55FF55;
    public static final int COUNT_MISSING_ARGB = 0xFFFF2929;
    /** Representative vanilla icon for the {@code vanilla_furnace_fuel} preset. */
    public static final String VANILLA_FUEL_ICON_ID = "minecraft:coal";
    /** Translation key for the readable name of the {@code vanilla_furnace_fuel} preset. */
    public static final String VANILLA_FUEL_NAME_KEY = "flymetothemcoo.gui.fuel.any_furnace_fuel";

    /** One resolved garage selection; empty strings mean "show the first available entry". */
    public record Selection(String defId, String instanceId) {
        public Selection {
            defId = defId == null ? "" : defId;
            instanceId = instanceId == null ? "" : instanceId;
        }
    }

    private GarageViewLogic() {
    }

    /**
     * Resolves the garage selection in strict priority order:
     * <ol>
     *   <li>the caller's current definition (keeping its instance when still valid);</li>
     *   <li>the remembered definition/instance from the previous session;</li>
     *   <li>the first {@code ACTIVE}/{@code ACTIVE_DISABLED} instance;</li>
     *   <li>the instance with the highest {@code lastUsedAt};</li>
     *   <li>the first instance, otherwise the first definition.</li>
     * </ol>
     * Instances whose definition is no longer loaded are skipped so the preview never points at a
     * phantom definition.
     */
    public static Selection resolveSelection(List<DefView> defs, List<InstView> instances,
                                             String preferredDefId, String preferredInstanceId,
                                             String rememberedDefId, String rememberedInstanceId) {
        List<InstView> safeInstances = instances == null ? List.of() : instances;
        Selection preferred = selectForDefinition(defs, safeInstances, preferredDefId,
                preferredInstanceId);
        if (preferred != null) {
            return preferred;
        }
        Selection remembered = selectForDefinition(defs, safeInstances, rememberedDefId,
                rememberedInstanceId);
        if (remembered != null) {
            return remembered;
        }
        InstView active = firstKnown(safeInstances, defs, true);
        if (active != null) {
            return selectionOf(active);
        }
        InstView latest = null;
        for (InstView instance : safeInstances) {
            if (!isKnownDefinition(defs, instance.defId())) {
                continue;
            }
            if (latest == null || instance.lastUsedAt() > latest.lastUsedAt()) {
                latest = instance;
            }
        }
        if (latest != null) {
            return selectionOf(latest);
        }
        InstView first = firstKnown(safeInstances, defs, false);
        if (first != null) {
            return selectionOf(first);
        }
        return defs == null || defs.isEmpty()
                ? new Selection("", "")
                : new Selection(defs.get(0).id(), "");
    }

    private static Selection selectForDefinition(List<DefView> defs, List<InstView> instances,
                                                 String defId, String instanceId) {
        if (defId == null || defId.isBlank() || findDef(defs, defId) == null) {
            return null;
        }
        InstView instance = findInstance(instances, instanceId);
        if (instance != null && defId.equals(instance.defId())) {
            return selectionOf(instance);
        }
        InstView first = firstInstance(instances, defId);
        return new Selection(defId, first == null ? "" : first.instanceId());
    }

    private static InstView firstKnown(List<InstView> instances, List<DefView> defs,
                                       boolean activeOnly) {
        for (InstView instance : instances) {
            if (!isKnownDefinition(defs, instance.defId())) {
                continue;
            }
            if (!activeOnly || isActive(instance)) {
                return instance;
            }
        }
        return null;
    }

    private static boolean isActive(InstView instance) {
        return "ACTIVE".equals(instance.state()) || "ACTIVE_DISABLED".equals(instance.state());
    }

    private static boolean isKnownDefinition(List<DefView> defs, String defId) {
        return findDef(defs, defId) != null;
    }

    private static Selection selectionOf(InstView instance) {
        return new Selection(instance.defId(), instance.instanceId());
    }

    /** Case-insensitive name/id search plus AIR/GROUND type filtering. */
    public static List<DefView> filterDefs(List<DefView> defs, String query, int typeFilter) {
        return filterDefs(defs, query, typeFilter, DefView::name);
    }

    /**
     * Case-insensitive match on the raw name, the client-localized display name and the id, plus
     * AIR/GROUND type filtering. The resolver keeps this class MC/HiOre-free for unit tests.
     */
    public static List<DefView> filterDefs(List<DefView> defs, String query, int typeFilter,
                                           Function<DefView, String> localizedName) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<DefView> result = new ArrayList<>();
        for (DefView def : defs == null ? List.<DefView>of() : defs) {
            if (!typeMatches(def.type(), typeFilter)) {
                continue;
            }
            String name = def.name() == null ? "" : def.name().toLowerCase(Locale.ROOT);
            String key = def.nameKey() == null ? "" : def.nameKey().toLowerCase(Locale.ROOT);
            String id = def.id() == null ? "" : def.id().toLowerCase(Locale.ROOT);
            String localized = localizedName == null ? name
                    : String.valueOf(localizedName.apply(def)).toLowerCase(Locale.ROOT);
            if (needle.isEmpty() || name.contains(needle) || key.contains(needle)
                    || localized.contains(needle) || id.contains(needle)) {
                result.add(def);
            }
        }
        return result;
    }

    /** Case-insensitive instance name/id search, optionally restricted to a definition id. */
    public static List<InstView> filterInstances(List<InstView> instances, String query,
                                                 String definitionId) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<InstView> result = new ArrayList<>();
        for (InstView instance : instances == null ? List.<InstView>of() : instances) {
            if (definitionId != null && !definitionId.isBlank()
                    && !definitionId.equals(instance.defId())) {
                continue;
            }
            String name = instance.name() == null ? "" : instance.name().toLowerCase(Locale.ROOT);
            if (needle.isEmpty() || name.contains(needle)) {
                result.add(instance);
            }
        }
        return result;
    }

    public static boolean typeMatches(String type, int typeFilter) {
        if (typeFilter == FILTER_AIR) {
            return "AIR".equalsIgnoreCase(type);
        }
        if (typeFilter == FILTER_GROUND) {
            return "GROUND".equalsIgnoreCase(type);
        }
        return true;
    }

    /** The slot count is green only when the current snapshot satisfies the whole requirement. */
    public static int slotCountColor(MatView material) {
        return material != null && material.satisfied() ? COUNT_OK_ARGB : COUNT_MISSING_ARGB;
    }

    public static int slotCountColor(FuelView fuel) {
        return fuel != null && fuel.satisfied() ? COUNT_OK_ARGB : COUNT_MISSING_ARGB;
    }

    /**
     * True for the {@code vanilla_furnace_fuel} preset that the server expands to the whole
     * vanilla furnace fuel table. Third-party packs may still use it, so the client must not treat
     * it as a registry item id.
     */
    public static boolean isVanillaFurnaceFuel(String itemOrTag) {
        return itemOrTag != null
                && FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(itemOrTag.trim());
    }

    /**
     * Icon item id for a pack material/fuel reference. The vanilla furnace fuel preset resolves to
     * a representative vanilla fuel (coal) instead of the unregistered
     * {@code minecraft:vanilla_furnace_fuel}, which would render an empty slot.
     */
    public static String iconItemId(String itemOrTag) {
        return isVanillaFurnaceFuel(itemOrTag) ? VANILLA_FUEL_ICON_ID : itemOrTag;
    }

    public static boolean canUnlock(DefView def, int experienceLevel) {
        return def != null && !def.unlocked() && experienceLevel >= def.researchLevels();
    }

    public static boolean canSubmit(DefView def) {
        return def != null && def.unlocked() && !def.submitted() && def.materialsAvailable();
    }

    public static boolean canCraft(DefView def) {
        return def != null && def.craftable();
    }

    public static boolean canRepair(InstView instance, DefView def) {
        if (instance == null || def == null || instance.health() >= instance.maxHealth()) {
            return false;
        }
        for (MatView material : def.repairMaterials()) {
            if (!material.satisfied()) {
                return false;
            }
        }
        return true;
    }

    public static boolean canRefuel(InstView instance, DefView def) {
        if (instance == null || def == null || instance.fuel() >= instance.maxFuel()) {
            return false;
        }
        // The server accepts the first satisfiable fuel entry in pack order, so a single green
        // slot is enough (vanilla_furnace_fuel derives its gain from the inventory snapshot).
        for (FuelView fuel : def.fuels()) {
            if (fuel.satisfied()) {
                return true;
            }
        }
        return false;
    }

    public static boolean canSummon(InstView instance) {
        return instance != null && "STORED".equals(instance.state());
    }

    public static boolean canStore(InstView instance) {
        return instance != null && ("ACTIVE".equals(instance.state())
                || "ACTIVE_DISABLED".equals(instance.state()));
    }

    public static boolean isFavorite(List<String> favorites, String definitionId) {
        return definitionId != null && favorites != null && favorites.contains(definitionId);
    }

    public static DefView findDef(List<DefView> defs, String id) {
        if (id == null) {
            return null;
        }
        for (DefView def : defs == null ? List.<DefView>of() : defs) {
            if (id.equals(def.id())) {
                return def;
            }
        }
        return null;
    }

    public static InstView findInstance(List<InstView> instances, String instanceId) {
        if (instanceId == null) {
            return null;
        }
        for (InstView instance : instances == null ? List.<InstView>of() : instances) {
            if (instanceId.equals(instance.instanceId())) {
                return instance;
            }
        }
        return null;
    }

    public static InstView firstInstance(List<InstView> instances, String definitionId) {
        for (InstView instance : instances == null ? List.<InstView>of() : instances) {
            if (definitionId == null || definitionId.equals(instance.defId())) {
                return instance;
            }
        }
        return null;
    }

    public static float ratio(float value, float max) {
        return max <= 0f ? 0f : Math.max(0f, Math.min(1f, value / max));
    }

    /**
     * Warehouse refreshes must not rebuild the page for ordinary fuel/health/stat updates.
     * Rebuilding recreates {@code OreModelPreview}, resetting its auto-rotation phase and manual
     * drag. Only a tab change, a selection change, or the first build requires a new page.
     */
    public static boolean shouldRebuildWarehousePage(boolean selectionChanged, int tab,
                                                     boolean hasIncrementalPage) {
        return tab != 0 || selectionChanged || !hasIncrementalPage;
    }
}