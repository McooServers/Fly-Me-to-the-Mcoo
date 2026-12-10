package dev.flymetothemcoo.adapter262.gui;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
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

    private GarageViewLogic() {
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
}