package dev.flymetothemcoo.core.actuator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class DoorRaycastTest {
    private static final float EPSILON = 1.0E-4f;

    private static DoorConfig door(float reach, DoorHitbox closed, DoorHitbox open) {
        return new DoorConfig("main", "door_l", 10, reach, closed, open, false, true, "", "");
    }

    private static DoorHitbox box(float centerX, float centerY, float centerZ) {
        return new DoorHitbox(centerX, centerY, centerZ, 1f, 1f, 0.5f);
    }

    @Test
    void worldToLocalRoundTripsThroughRendererRotationOrder() {
        // yaw 90: local +Z maps to world -X under Ry(-yaw); the inverse must recover +Z.
        float[] local = DoorRaycast.worldPointToLocal(new float[] {-1f, 0f, 0f}, 0, 0, 0,
                90f, 0f, 0f, 1f);
        assertVector(0f, 0f, 1f, local);

        // pitch 90: local +Z maps to world -Y; the inverse must recover +Z.
        local = DoorRaycast.worldPointToLocal(new float[] {0f, -1f, 0f}, 0, 0, 0,
                0f, 90f, 0f, 1f);
        assertVector(0f, 0f, 1f, local);

        // roll 90: local +X maps to world +Y; the inverse must recover +X.
        local = DoorRaycast.worldPointToLocal(new float[] {0f, 1f, 0f}, 0, 0, 0,
                0f, 0f, 90f, 1f);
        assertVector(1f, 0f, 0f, local);
    }

    @Test
    void picksTheNearestDoorUnderAnAlignedRay() {
        List<DoorConfig> doors = List.of(
                door(3f, box(0f, 0f, 2f), box(2f, 0f, 2f)),
                door(4f, box(3f, 0f, 2f), box(5f, 0f, 2f)));
        DoorRaycast.Hit hit = DoorRaycast.pickDoor(doors, new float[] {0f, 0.4f},
                new float[] {0f, 0f, 0f}, new float[] {0f, 0f, 1f},
                0, 0, 0, 0f, 0f, 0f, 1f);
        assertNotNull(hit);
        assertEquals(0, hit.doorIndex());
        assertEquals(1.5f, hit.distance(), EPSILON);
    }

    @Test
    void respectsYawPitchRollAndReach() {
        List<DoorConfig> doors = List.of(door(3f, box(0f, 0f, 2f), box(2f, 0f, 2f)));

        assertNotNull(DoorRaycast.pickDoor(doors, new float[] {0f},
                new float[] {0f, 0f, 0f}, new float[] {-1f, 0f, 0f},
                0, 0, 0, 90f, 0f, 0f, 1f), "yaw rotates local +Z onto world -X");
        assertNotNull(DoorRaycast.pickDoor(doors, new float[] {0f},
                new float[] {0f, 0f, 0f}, new float[] {0f, -1f, 0f},
                0, 0, 0, 0f, 90f, 0f, 1f), "pitch rotates local +Z onto world -Y");
        assertNull(DoorRaycast.pickDoor(doors, new float[] {0f},
                new float[] {0f, 0f, 0f}, new float[] {0f, 1f, 0f},
                0, 0, 0, 0f, 0f, 0f, 1f), "looking away must miss");
        assertNull(DoorRaycast.pickDoor(List.of(door(1f, box(0f, 0f, 2f), box(2f, 0f, 2f))),
                new float[] {0f}, new float[] {0f, 0f, 0f}, new float[] {0f, 0f, 1f},
                0, 0, 0, 0f, 0f, 0f, 1f), "hits beyond reach must be rejected");
    }

    @Test
    void rollRotatesSideMountedDoors() {
        List<DoorConfig> doors = List.of(door(4f, box(2f, 0f, 0f), box(2f, 0f, 0f)));
        DoorRaycast.Hit hit = DoorRaycast.pickDoor(doors, new float[] {0f},
                new float[] {0f, 0f, 0f}, new float[] {0f, 1f, 0f},
                0, 0, 0, 0f, 0f, 45f, 1f);
        assertNotNull(hit, "roll 45 maps local +X roughly onto world (x=0.707, y=0.707)");
    }

    @Test
    void interpolatesClosedAndOpenHitboxes() {
        float[] start = DoorRaycast.interpolatedAabb(box(0f, 0f, 2f), box(0f, 0f, 4f), 0f);
        assertEquals(1.5f, start[2], EPSILON);
        assertEquals(2.5f, start[5], EPSILON);

        float[] half = DoorRaycast.interpolatedAabb(box(0f, 0f, 2f), box(0f, 0f, 4f), 0.5f);
        assertEquals(2.5f, half[2], EPSILON);
        assertEquals(3.5f, half[5], EPSILON);

        float[] fullyOpen = DoorRaycast.interpolatedAabb(box(0f, 0f, 2f), box(0f, 0f, 4f), 1f);
        assertEquals(3.5f, fullyOpen[2], EPSILON);
        assertEquals(4.5f, fullyOpen[5], EPSILON);
    }

    @Test
    void modelScaleIsRemovedFromTheLocalRayAndRestoredInWorldDistance() {
        List<DoorConfig> doors = List.of(door(6f, box(0f, 0f, 2f), box(2f, 0f, 2f)));
        DoorRaycast.Hit hit = DoorRaycast.pickDoor(doors, new float[] {0f},
                new float[] {0f, 0f, 0f}, new float[] {0f, 0f, 1f},
                0, 0, 0, 0f, 0f, 0f, 2f);
        assertNotNull(hit);
        assertEquals(3.0f, hit.distance(), EPSILON, "world distance scales with the model");
    }

    private static void assertVector(float x, float y, float z, float[] actual) {
        assertEquals(x, actual[0], EPSILON);
        assertEquals(y, actual[1], EPSILON);
        assertEquals(z, actual[2], EPSILON);
    }
}