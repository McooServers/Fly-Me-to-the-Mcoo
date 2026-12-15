package dev.flymetothemcoo.adapter262.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression for the 26.2 minecart-only render offset (P6-5 batch 11, issue 1).
 *
 * <p>Vanilla fills {@code passengerOffset} from the new minecart lerp path and
 * {@code EntityRenderDispatcher} adds it to the already-authoritative proxy pose, which sank all
 * three ground models by ~0.10-0.18 blocks. The proxy must drop it.</p>
 */
class ProxyRenderOffsetTest {
    @Test
    void minecartPassengerOffsetIsClearedForManagedProxies() {
        EntityRenderState state = new EntityRenderState();
        state.passengerOffset = new Vec3(0.0, -0.15, 0.0);

        ProxyModelRenderer.clearPassengerRenderOffset(state);

        assertNull(state.passengerOffset,
                "proxy models must not inherit the vanilla minecart passenger offset");
    }

    @Test
    void clearingANullStateIsSafe() {
        ProxyModelRenderer.clearPassengerRenderOffset(null);
    }

    /**
     * P6-6 batch 12 issue 4: the authored grip trim must stay a light 0.02 sink while the lowest
     * body/splitter point keeps real clearance. Values are the world-space model minima measured
     * from the packed models (tools/prepare_ground_bbmodel.py geometry scan) and the synced
     * {@code model.scale} / {@code model.origin_offset.y}:
     *
     * <pre>
     *   Mustang street : tyre 0.0000, lowest body 0.2241, scale 1.06 -> body 0.2175
     *   Mustang track  : tyre 0.0000, splitter 0.0843,   scale 1.06 -> splitter 0.0694
     *   Jurassic Jeep  : tyre 0.0000, lowest body 0.1562, scale 1.95 -> body 0.2846
     * </pre>
     */
    @Test
    void groundModelsKeepTheAuthoredGripTrimAndRealSplitterClearance() {
        float trim = -0.02f;
        assertTyreAndClearance("Mustang street", 0.0f, 0.2241f, 1.06f, trim);
        assertTyreAndClearance("Mustang track", 0.0f, 0.0843f, 1.06f, trim);
        assertTyreAndClearance("Jurassic Jeep", 0.0f, 0.1562f, 1.95f, trim);
    }

    private static void assertTyreAndClearance(String name, float tyreMinY, float lowestBodyMinY,
                                               float scale, float trim) {
        float tyre = ProxyModelRenderer.renderedModelBottomY(tyreMinY, trim, scale);
        assertEquals(-0.02f, tyre, 1.0E-4f,
                name + " tyre bottom must be the 0.02 grip trim (-20 mm), got " + tyre);
        float lowest = ProxyModelRenderer.renderedModelBottomY(lowestBodyMinY, trim, scale);
        assertTrue(lowest > 0.05f,
                name + " lowest body/splitter point must keep > 0.05 blocks (50 mm) of ground "
                        + "clearance, got " + lowest + " (" + Math.round(lowest * 1000f) + " mm)");
    }
}