package dev.flymetothemcoo.adapter262.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}