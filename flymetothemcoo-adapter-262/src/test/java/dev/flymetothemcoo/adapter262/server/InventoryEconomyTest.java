package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.ResultCode;
import dev.flymetothemcoo.core.economy.MaterialReservation;
import dev.flymetothemcoo.core.ia.FuelEntry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InventoryEconomyTest {
    @Test
    void tagAndExactRequirementsShareTheSameFiniteInventory() {
        List<MaterialRequirement> requirements = List.of(
                new MaterialRequirement("minecraft:oak_planks", 2),
                MaterialRequirement.ofTag("#minecraft:planks", 2));
        List<InventoryEconomy.InventorySlot> slots = List.of(
                new InventoryEconomy.InventorySlot(0, "minecraft:oak_planks", 2,
                        Set.of("#minecraft:planks")));
        MaterialReservation.Plan plan = InventoryEconomy.plan(requirements, slots);

        assertFalse(plan.allSatisfied());
        assertEquals(2, plan.totalDeducted());
        assertEquals(2, plan.requirements().get(0).available()
                + plan.requirements().get(1).available());
        assertEquals(2, plan.deductPerSlot()[0]);
    }

    @Test
    void allOrNothingPlanIsCompleteWhenEveryRequirementIsCovered() {
        List<MaterialRequirement> requirements = List.of(
                new MaterialRequirement("minecraft:bamboo", 3),
                MaterialRequirement.ofTag("#minecraft:planks", 4));
        List<InventoryEconomy.InventorySlot> slots = List.of(
                new InventoryEconomy.InventorySlot(0, "minecraft:bamboo", 3, Set.of()),
                new InventoryEconomy.InventorySlot(0, "minecraft:oak_planks", 2,
                        Set.of("#minecraft:planks")),
                new InventoryEconomy.InventorySlot(0, "minecraft:spruce_planks", 2,
                        Set.of("#minecraft:planks")));
        MaterialReservation.Plan plan = InventoryEconomy.plan(requirements, slots);

        assertTrue(plan.allSatisfied());
        assertEquals(7, plan.totalDeducted());
        assertEquals(4, plan.deductPerSlot()[1] + plan.deductPerSlot()[2]);
        assertTrue(plan.requirements().get(0).available() >= 3);
        assertTrue(plan.requirements().get(1).available() >= 4);
    }

    @Test
    void repairAndRefuelPrechecksReturnStructuredCodes() {
        assertEquals(ResultCode.HEALTH_FULL, InventoryEconomy.repairPrecheck(100f, 100f));
        assertEquals(ResultCode.OK, InventoryEconomy.repairPrecheck(99f, 100f));
        assertEquals(ResultCode.FUEL_FULL, InventoryEconomy.refuelPrecheck(true, 100f, 100f));
        assertEquals(ResultCode.OK, InventoryEconomy.refuelPrecheck(true, 99f, 100f));
        assertEquals(ResultCode.FUEL_NOT_ACCEPTED,
                InventoryEconomy.refuelPrecheck(false, 0f, 100f));
    }

    @Test
    void oneFuelItemAddsExactlyOneFuelByDefault() {
        assertEquals(1.0f, InventoryEconomy.VANILLA_FURNACE_FUEL_GAIN, 0f);
        assertEquals(1.0f, InventoryEconomy.fuelGain(
                new FuelEntry("minecraft:coal", 1, 0f)), 0f);
        assertEquals(1.0f, InventoryEconomy.fuelGain(
                new FuelEntry("minecraft:coal", 1, 1.0f)), 0f);
        assertEquals(80.0f, InventoryEconomy.fuelGain(
                new FuelEntry("minecraft:coal", 1, 80f)), 0f);
        assertEquals(1.0f, InventoryEconomy.fuelGain(null), 0f);
    }
}