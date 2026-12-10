package dev.flymetothemcoo.core.economy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.MaterialRequirement;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MaterialReservationTest {
    @Test
    void exactItemRequirementsAreDeductedAtomicallyAcrossStacks() {
        List<MaterialRequirement> requirements = List.of(
                new MaterialRequirement("minecraft:bamboo", 3));
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(4, "minecraft:bamboo", 2, Set.of()),
                new MaterialReservation.Slot(9, "minecraft:bamboo", 2, Set.of()));
        MaterialReservation.Plan plan = MaterialReservation.plan(requirements, slots);

        assertTrue(plan.allSatisfied());
        assertEquals(3, plan.totalDeducted());
        assertEquals(3, plan.requirements().get(0).available());
        int[] deduct = plan.deductPerSlot();
        assertEquals(2, deduct.length);
        assertTrue(deduct[0] + deduct[1] == 3);
        assertArrayEquals(new int[]{3}, plan.deductPerRequirement());
    }

    @Test
    void tagRequirementsMatchDeclaredTags() {
        MaterialRequirement planks = MaterialRequirement.ofTag("#minecraft:planks", 4);
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(0, "minecraft:oak_planks", 1,
                        Set.of("#minecraft:planks")),
                new MaterialReservation.Slot(1, "minecraft:spruce_planks", 3,
                        Set.of("#minecraft:planks")),
                new MaterialReservation.Slot(2, "minecraft:stone", 64, Set.of()));
        MaterialReservation.Plan plan = MaterialReservation.plan(List.of(planks), slots);

        assertTrue(plan.allSatisfied());
        assertEquals(4, plan.requirements().get(0).available());
        assertEquals(0, plan.deductPerSlot()[2]);
        assertEquals(4, plan.totalDeducted());
    }

    @Test
    void overlappingExactAndTagRequirementsNeverDoubleCountOneStack() {
        List<MaterialRequirement> requirements = List.of(
                new MaterialRequirement("minecraft:oak_planks", 1),
                MaterialRequirement.ofTag("#minecraft:planks", 1));
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(0, "minecraft:oak_planks", 1,
                        Set.of("#minecraft:planks")));
        MaterialReservation.Plan plan = MaterialReservation.plan(requirements, slots);

        assertFalse(plan.allSatisfied());
        assertEquals(1, plan.totalDeducted());
        assertEquals(1, plan.requirements().get(0).available()
                + plan.requirements().get(1).available());
        assertEquals(1, plan.deductPerSlot()[0]);
    }

    @Test
    void maximumFlowFindsAssignmentThatGreedyOrderingWouldMiss() {
        List<MaterialRequirement> requirements = List.of(
                MaterialRequirement.ofTag("#test:a", 1),
                MaterialRequirement.ofTag("#test:b", 1));
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(0, "test:flexible", 1,
                        Set.of("#test:a", "#test:b")),
                new MaterialReservation.Slot(1, "test:only_a", 1, Set.of("#test:a")));
        MaterialReservation.Plan plan = MaterialReservation.plan(requirements, slots);

        assertTrue(plan.allSatisfied());
        assertEquals(1, plan.requirements().get(0).available());
        assertEquals(1, plan.requirements().get(1).available());
        assertEquals(1, plan.deductPerSlot()[0]);
        assertEquals(1, plan.deductPerSlot()[1]);
    }

    @Test
    void duplicateRequirementsShareTheSameFiniteInventory() {
        List<MaterialRequirement> requirements = List.of(
                new MaterialRequirement("minecraft:bamboo", 2),
                new MaterialRequirement("minecraft:bamboo", 2));
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(0, "minecraft:bamboo", 3, Set.of()));
        MaterialReservation.Plan plan = MaterialReservation.plan(requirements, slots);

        assertFalse(plan.allSatisfied());
        assertEquals(3, plan.totalDeducted());
        assertEquals(3, plan.requirements().get(0).available()
                + plan.requirements().get(1).available());
    }

    @Test
    void emptyRequirementsAreSatisfiedWithoutDeduction() {
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(0, "minecraft:bamboo", 8, Set.of()));
        MaterialReservation.Plan plan = MaterialReservation.plan(List.of(), slots);

        assertTrue(plan.allSatisfied());
        assertEquals(0, plan.totalDeducted());
        assertEquals(1, plan.deductPerSlot().length);
        assertArrayEquals(new int[]{0}, plan.deductPerSlot());
        assertArrayEquals(new int[0], plan.deductPerRequirement());
    }

    @Test
    void planArraysAreDefensivelyCopied() {
        List<MaterialRequirement> requirements = List.of(
                new MaterialRequirement("minecraft:bamboo", 2));
        List<MaterialReservation.Slot> slots = List.of(
                new MaterialReservation.Slot(0, "minecraft:bamboo", 2, Set.of()));
        MaterialReservation.Plan plan = MaterialReservation.plan(requirements, slots);
        int[] deduct = plan.deductPerSlot();
        deduct[0] = 99;
        assertEquals(2, plan.deductPerSlot()[0]);
    }
}