package dev.flymetothemcoo.adapter262.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.StatsView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ToggleView;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Regression tests for search/filter, enablement and red/green material rules. */
class GuiLogicTest {
    private static DefView def(String id, String name, String type, boolean unlocked,
                               boolean submitted, boolean craftable, MatView material) {
        return new DefView(id, name, type, 4, unlocked, submitted,
                List.of(material), List.of(material),
                List.of(new FuelView("minecraft:coal", 1, 2, 80f)), craftable,
                "desc", 10f, 128, 100f, 1, true);
    }

    private static InstView instance(String id, String defId, String state, float health,
                                     float fuel) {
        return new InstView(id, defId, "Alpha", health, 100f, fuel, 100f, state,
                new ToggleView(true, false, true, false),
                new StatsView(12.0, 3.0, 2L, 1, 1, 1), 1L);
    }

    @Test
    void searchAndTypeFilterCombine() {
        List<DefView> defs = List.of(
                def("p:alpha", "Alpha Air", "AIR", true, false, false,
                        new MatView("minecraft:bamboo", 4, 4, 0)),
                def("p:beta", "Beta Ground", "GROUND", true, true, true,
                        new MatView("minecraft:bamboo", 4, 4, 0)));
        assertEquals(2, GarageViewLogic.filterDefs(defs, "", GarageViewLogic.FILTER_ALL).size());
        assertEquals(1, GarageViewLogic.filterDefs(defs, "alpha", GarageViewLogic.FILTER_ALL).size());
        assertEquals(1, GarageViewLogic.filterDefs(defs, "", GarageViewLogic.FILTER_AIR).size());
        assertEquals(1, GarageViewLogic.filterDefs(defs, "", GarageViewLogic.FILTER_GROUND).size());
        assertTrue(GarageViewLogic.filterDefs(defs, "beta", GarageViewLogic.FILTER_AIR).isEmpty());
        assertEquals("p:alpha",
                GarageViewLogic.filterDefs(defs, "ALPHA", GarageViewLogic.FILTER_AIR).get(0).id());
    }

    @Test
    void searchMatchesLocalizedDisplayNameAndRawKey() {
        DefView localized = new DefView("p:local", "Custom Name", "vehicle.local.name", "AIR", 1,
                true, true, List.of(), List.of(), List.of(), false, "", 0f, 0, 100f, 1, false);
        List<DefView> defs = List.of(localized);
        assertEquals(1, GarageViewLogic.filterDefs(defs, "天跃者", GarageViewLogic.FILTER_ALL,
                def -> "天跃者").size());
        assertEquals(1, GarageViewLogic.filterDefs(defs, "vehicle.local.name",
                GarageViewLogic.FILTER_ALL, def -> "天跃者").size());
        assertEquals(1, GarageViewLogic.filterDefs(defs, "custom name",
                GarageViewLogic.FILTER_ALL, def -> "天跃者").size());
        assertTrue(GarageViewLogic.filterDefs(defs, "不存在", GarageViewLogic.FILTER_ALL,
                def -> "天跃者").isEmpty());
    }

    @Test
    void unlockSubmitAndCraftRulesMatchServerPrechecks() {
        MatView full = new MatView("minecraft:bamboo", 4, 4, 0);
        MatView shortfall = new MatView("minecraft:bamboo", 4, 2, 0);
        DefView locked = def("p:locked", "Locked", "AIR", false, false, false, full);
        DefView unlocked = def("p:open", "Open", "AIR", true, false, false, full);
        DefView submitted = def("p:ready", "Ready", "AIR", true, true, true, full);
        DefView missing = def("p:missing", "Missing", "AIR", true, false, false, shortfall);

        assertTrue(GarageViewLogic.canUnlock(locked, 4));
        assertFalse(GarageViewLogic.canUnlock(locked, 3));
        assertFalse(GarageViewLogic.canUnlock(unlocked, 99));

        assertTrue(GarageViewLogic.canSubmit(unlocked));
        assertFalse(GarageViewLogic.canSubmit(locked));
        assertFalse(GarageViewLogic.canSubmit(submitted));
        assertFalse(GarageViewLogic.canSubmit(missing));

        assertTrue(GarageViewLogic.canCraft(submitted));
        assertFalse(GarageViewLogic.canCraft(unlocked));
    }

    @Test
    void repairAndRefuelEnableOnlyWhenActionWouldSucceed() {
        MatView available = new MatView("minecraft:iron_ingot", 2, 2, 0);
        MatView lacking = new MatView("minecraft:iron_ingot", 2, 0, 0);
        DefView def = def("p:alpha", "Alpha", "AIR", true, true, true, available);
        DefView lackingDef = def("p:alpha", "Alpha", "AIR", true, true, true, lacking);
        InstView damaged = instance("i:1", "p:alpha", "ACTIVE", 40f, 20f);
        InstView healthy = instance("i:2", "p:alpha", "ACTIVE", 100f, 100f);

        assertTrue(GarageViewLogic.canRepair(damaged, def));
        assertFalse(GarageViewLogic.canRepair(damaged, lackingDef));
        assertFalse(GarageViewLogic.canRepair(healthy, def));
        assertTrue(GarageViewLogic.canRefuel(damaged, def));
        assertFalse(GarageViewLogic.canRefuel(healthy, def));
    }

    @Test
    void summonAndStoreFollowInstanceState() {
        InstView stored = instance("i:1", "p:alpha", "STORED", 100f, 100f);
        InstView active = instance("i:2", "p:alpha", "ACTIVE", 100f, 100f);
        InstView disabled = instance("i:3", "p:alpha", "ACTIVE_DISABLED", 100f, 100f);
        assertTrue(GarageViewLogic.canSummon(stored));
        assertFalse(GarageViewLogic.canSummon(active));
        assertFalse(GarageViewLogic.canStore(stored));
        assertTrue(GarageViewLogic.canStore(active));
        assertTrue(GarageViewLogic.canStore(disabled));
    }

    @Test
    void selectionPrioritisesCurrentThenRememberedThenActiveThenLastUsed() {
        List<DefView> defs = List.of(
                def("p:alpha", "Alpha", "AIR", true, true, true,
                        new MatView("minecraft:bamboo", 4, 4, 0)),
                def("p:beta", "Beta", "GROUND", true, true, true,
                        new MatView("minecraft:bamboo", 4, 4, 0)));
        InstView alphaStored = instance("a1", "p:alpha", "STORED", 100f, 100f);
        InstView alphaUsed = new InstView("a2", "p:alpha", "Alpha", 100f, 100f, 100f, 100f,
                "STORED", new ToggleView(false, false, false, false),
                new StatsView(0.0, 0.0, 0L, 0, 0, 0), 50L);
        InstView betaActive = new InstView("b1", "p:beta", "Beta", 100f, 100f, 100f, 100f,
                "ACTIVE", new ToggleView(false, false, false, false),
                new StatsView(0.0, 0.0, 0L, 0, 0, 0), 5L);
        List<InstView> instances = List.of(alphaStored, alphaUsed, betaActive);

        assertEquals(new GarageViewLogic.Selection("p:alpha", "a1"),
                GarageViewLogic.resolveSelection(defs, instances, "p:alpha", "a1", "p:beta", "b1"));
        assertEquals(new GarageViewLogic.Selection("p:beta", "b1"),
                GarageViewLogic.resolveSelection(defs, instances, "", "", "p:beta", "b1"));
        assertEquals(new GarageViewLogic.Selection("p:beta", "b1"),
                GarageViewLogic.resolveSelection(defs, instances, "", "", "", ""));
        assertEquals(new GarageViewLogic.Selection("p:alpha", "a1"),
                GarageViewLogic.resolveSelection(defs, instances, "", "", "p:alpha", ""));
        // Unknown remembered ids fall through to the active instance.
        assertEquals(new GarageViewLogic.Selection("p:beta", "b1"),
                GarageViewLogic.resolveSelection(defs, instances, "p:gone", "", "p:gone", ""));

        List<InstView> storedOnly = List.of(alphaStored, alphaUsed);
        assertEquals(new GarageViewLogic.Selection("p:alpha", "a2"),
                GarageViewLogic.resolveSelection(defs, storedOnly, "", "", "", ""));
        assertEquals(new GarageViewLogic.Selection("p:alpha", "a1"),
                GarageViewLogic.resolveSelection(defs, List.of(alphaStored), "", "", "", ""));
        assertEquals(new GarageViewLogic.Selection("p:alpha", ""),
                GarageViewLogic.resolveSelection(defs, List.of(), "", "", "", ""));

        InstView phantom = new InstView("g1", "p:ghost", "Ghost", 100f, 100f, 100f, 100f,
                "ACTIVE", new ToggleView(false, false, false, false),
                new StatsView(0.0, 0.0, 0L, 0, 0, 0), 999L);
        assertEquals(new GarageViewLogic.Selection("p:alpha", ""),
                GarageViewLogic.resolveSelection(defs, List.of(phantom), "", "", "", ""));
    }

    @Test
    void vanillaFurnaceFuelPresetResolvesToCoalIconAndReadableNameKey() {
        assertTrue(GarageViewLogic.isVanillaFurnaceFuel("vanilla_furnace_fuel"));
        assertTrue(GarageViewLogic.isVanillaFurnaceFuel("  Vanilla_Furnace_Fuel  "));
        assertFalse(GarageViewLogic.isVanillaFurnaceFuel(null));
        assertFalse(GarageViewLogic.isVanillaFurnaceFuel("minecraft:coal"));

        // The preset must never surface as the unregistered minecraft:vanilla_furnace_fuel id.
        assertEquals("minecraft:coal",
                GarageViewLogic.iconItemId("vanilla_furnace_fuel"));
        assertEquals("minecraft:coal", GarageViewLogic.VANILLA_FUEL_ICON_ID);
        assertEquals("flymetothemcoo.gui.fuel.any_furnace_fuel",
                GarageViewLogic.VANILLA_FUEL_NAME_KEY);

        // Exact ids and tags are passed through untouched.
        assertEquals("minecraft:blaze_rod", GarageViewLogic.iconItemId("minecraft:blaze_rod"));
        assertEquals("#minecraft:coals", GarageViewLogic.iconItemId("#minecraft:coals"));
        assertNull(GarageViewLogic.iconItemId(null));
    }

    @Test
    void materialSlotsAreGreenOnlyWhenSatisfied() {
        assertEquals(GarageViewLogic.COUNT_OK_ARGB,
                GarageViewLogic.slotCountColor(new MatView("minecraft:bamboo", 4, 4, 0)));
        assertEquals(GarageViewLogic.COUNT_MISSING_ARGB,
                GarageViewLogic.slotCountColor(new MatView("minecraft:bamboo", 4, 1, 2)));
        assertEquals(GarageViewLogic.COUNT_OK_ARGB,
                GarageViewLogic.slotCountColor(new FuelView("minecraft:coal", 1, 1, 80f)));
        assertEquals(GarageViewLogic.COUNT_MISSING_ARGB,
                GarageViewLogic.slotCountColor(new FuelView("minecraft:coal", 1, 0, 80f)));
    }

    @Test
    void hiOreSupportHasNoDevHioreImports() throws IOException {
        Path source = locate("src/client/java/dev/flymetothemcoo/adapter262/client/hiore/"
                + "HiOreSupport.java");
        String text = Files.readString(source, StandardCharsets.UTF_8);
        assertFalse(text.lines().map(String::strip)
                        .anyMatch(line -> line.startsWith("import dev.hiore.")),
                "HiOreSupport must never import dev.hiore.* so it loads without HiOre");
    }

    private static Path locate(String relative) {
        Path direct = Path.of(relative);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path nested = Path.of("flymetothemcoo-adapter-262").resolve(relative);
        assertTrue(Files.isRegularFile(nested), "source not found: " + relative);
        return nested;
    }
}