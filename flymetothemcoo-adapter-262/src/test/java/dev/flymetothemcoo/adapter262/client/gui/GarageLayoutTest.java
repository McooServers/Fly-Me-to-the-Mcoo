package dev.flymetothemcoo.adapter262.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Geometry contracts for the three layouts changed in Playtest Round 7. These use the same
 * constants the widgets place with, so a regression in the coordinates fails a unit test instead
 * of only showing up as overlapping pixels in a screenshot.
 */
class GarageLayoutTest {
    private static final float MODAL_INNER_RIGHT = 320f - 8f;

    @Test
    void twelveKeybindsFitInTheRightColumnAboveTheResetButton() {
        assertEquals(12, SettingsTabBuilder.keybindCount());
        assertTrue(SettingsTabBuilder.controlsLastBottom() < SettingsTabBuilder.modelHeadingTop(),
                "controls and model blocks must not overlap in the left column");
        for (int index = 0; index < SettingsTabBuilder.keybindCount(); index++) {
            assertTrue(SettingsTabBuilder.keybindCellBottom(index) < SettingsTabBuilder.resetButtonTop(),
                    "keybind cell " + index + " overlaps the reset button");
        }
        assertTrue(SettingsTabBuilder.resetButtonBottom() < SettingsTabBuilder.pageBottom(),
                "reset button must stay inside the 800x450 page");
    }

    @Test
    void tenUnlockMaterialSlotsStayOnOneRowAboveTheUnlockButton() {
        assertEquals(10, VehicleUnlockModal.MAX_SINGLE_ROW_MATERIALS);
        assertTrue(VehicleUnlockModal.materialSlotRightEdge(10) <= MODAL_INNER_RIGHT,
                "the 10th slot must stay inside the unlock modal");
        assertTrue(VehicleUnlockModal.materialSlotBottomEdge() < VehicleUnlockModal.UNLOCK_BUTTON_TOP,
                "material slots must not be covered by the unlock button");
    }

    @Test
    void tenMaintenanceMaterialAndFuelSlotsStayAboveTheirButtons() {
        assertEquals(10, VehicleMaintenanceModal.MAX_SINGLE_ROW_MATERIALS);
        float tenthSlotRight = VehicleMaintenanceModal.SLOT_LEFT
                + 9 * VehicleMaintenanceModal.SLOT_PITCH + VehicleMaintenanceModal.SLOT_SIZE;
        assertTrue(tenthSlotRight <= MODAL_INNER_RIGHT,
                "the 10th maintenance slot must stay inside the modal");
        assertTrue(VehicleMaintenanceModal.REPAIR_SLOT_TOP
                        + VehicleMaintenanceModal.SLOT_SIZE
                        < VehicleMaintenanceModal.REPAIR_BUTTON_TOP,
                "repair materials must not be covered by the repair button");
        assertTrue(VehicleMaintenanceModal.FUEL_SLOT_TOP
                        + VehicleMaintenanceModal.SLOT_SIZE
                        < VehicleMaintenanceModal.REFUEL_BUTTON_TOP,
                "fuel slots must not be covered by the refuel button");
        assertTrue(VehicleMaintenanceModal.REFUEL_BUTTON_TOP + 20f
                        <= VehicleMaintenanceModal.contentBottom(),
                "refuel button must stay inside the taller maintenance modal");
    }

    @Test
    void advancedCameraEntryAndFeedbackStayInsideTheLeftColumn() {
        assertTrue(SettingsTabBuilder.cameraButtonBottom() < SettingsTabBuilder.feedbackHeadingTop(),
                "the advanced camera button must not overlap the feedback group");
        assertTrue(SettingsTabBuilder.leftColumnLastBottom() < SettingsTabBuilder.dividerBottom(),
                "the left column must stay above the vertical divider bottom");
        assertTrue(SettingsTabBuilder.dividerBottom() < SettingsTabBuilder.pageBottom(),
                "the divider must stay inside the 800x450 page");
    }

    @Test
    void cameraModalControlsFitInsideItsContent() {
        assertTrue(CameraSettingsModal.toggleBottom(7) < CameraSettingsModal.separatorTop(),
                "the eighth toggle must stay above the separator");
        assertTrue(CameraSettingsModal.separatorTop() < CameraSettingsModal.keybindBottom(),
                "the separator must stay above the shortcut row");
        assertTrue(CameraSettingsModal.keybindBottom() < CameraSettingsModal.hintBottom(),
                "the shortcut box must not overlap the dynamic hints");
        assertTrue(CameraSettingsModal.hintBottom() < CameraSettingsModal.CONTENT_HEIGHT,
                "hints must stay inside the modal content");
        assertTrue(CameraSettingsModal.HEIGHT < 450f,
                "the modal must fit inside the 800x450 design canvas");
    }

    @Test
    void ordinaryStateRefreshesDoNotRebuildThePreviewPage() {
        assertTrue(!dev.flymetothemcoo.adapter262.gui.GarageViewLogic
                        .shouldRebuildWarehousePage(false, 0, true),
                "a fuel/health delta must update the warehouse in place");
        assertTrue(dev.flymetothemcoo.adapter262.gui.GarageViewLogic
                        .shouldRebuildWarehousePage(true, 0, true),
                "selecting a different vehicle may reset the preview");
        assertTrue(dev.flymetothemcoo.adapter262.gui.GarageViewLogic
                        .shouldRebuildWarehousePage(false, 1, true),
                "switching away from the warehouse tab rebuilds that tab on return");
        assertTrue(dev.flymetothemcoo.adapter262.gui.GarageViewLogic
                        .shouldRebuildWarehousePage(false, 0, false),
                "the first warehouse build must always create the page");
    }
}