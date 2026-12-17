package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.*;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.ExhaustPort;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.api.EngineStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShipPlumeRendererTest {
    @Test void vanillaBeam() { draw(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,1); }
    @Test void withOverlayAndNormal() { draw(DefaultVertexFormat.ENTITY,1); }

    @Test void glowingApertureOnlyAtIdleAndProportionalThrust() {
        assertEquals(0f,draw(DefaultVertexFormat.ENTITY,0));
        assertEquals(2.5f,draw(DefaultVertexFormat.ENTITY,.5f),.001f);
        assertEquals(5f,draw(DefaultVertexFormat.ENTITY,1),.001f);
    }

    @Test void nonFiniteInputsProduceFiniteVertices() {
        for (float bad : new float[] {Float.NaN, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY}) {
            assertEquals(0f, draw(DefaultVertexFormat.ENTITY, bad, bad, bad, true), 0.001f);
        }
    }

    @Test void plumeFailureAndDegeneratePortsAreIsolated() {
        var state = new ProxyModelRenderer.ProxyRenderState<net.minecraft.world.entity.Entity>();
        state.proxyState = new ClientProxyState();
        state.enginePower = Float.NaN;
        state.proxyState.targetPressingZ = Float.NaN;
        var valid = new ExhaustPort("p", EngineStatus.Type.SPACESHIP,
                new EngineStatus.Vector(0, 0, 0), new EngineStatus.Vector(0, 0, 1),
                1f, 1f, 0f, 0x68dfff);
        var degenerate = new ExhaustPort("zero", EngineStatus.Type.SPACESHIP,
                new EngineStatus.Vector(0, 0, 0), new EngineStatus.Vector(0, 0, 0),
                1f, 1f, 0f, 0x68dfff);
        // A null collector forces submitCustomGeometry to throw; submit must swallow the
        // RuntimeException instead of letting it bubble into the entity renderer.
        assertDoesNotThrow(() -> ShipPlumeRenderer.submit(new PoseStack(), null,
                List.of(valid), state, false));
        // A zero-length axis is skipped before the quaternion is built.
        assertDoesNotThrow(() -> ShipPlumeRenderer.submit(new PoseStack(), null,
                List.of(degenerate), state, false));
    }

    private float draw(VertexFormat format, float throttle) {
        return draw(format, 1f, .37f, throttle, true);
    }

    private float draw(VertexFormat format, float power, float phase, float throttle,
                       boolean boost) {
        try (var bytes = new ByteBufferBuilder(16384)) {
            var buffer = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
            ShipPlumeRenderer.draw(new PoseStack().last(), buffer, 0x68dfff, power, phase,
                    throttle, boost);
            try (var mesh = buffer.buildOrThrow()) {
                int vertexCount = mesh.drawState().vertexCount();
                assertTrue(vertexCount > 0);
                assertEquals(0, vertexCount % 4);
                var vertices = mesh.vertexBuffer().order(java.nio.ByteOrder.nativeOrder());
                int stride = format.getVertexSize();
                float length = 0;
                for (int i = 0; i < vertexCount; i++) {
                    int base = i * stride;
                    assertTrue(Float.isFinite(vertices.getFloat(base)));
                    assertTrue(Float.isFinite(vertices.getFloat(base + 4)));
                    assertTrue(Float.isFinite(vertices.getFloat(base + 8)));
                    length = Math.max(length, vertices.getFloat(base + 8));
                }
                return length;
            }
        }
    }
}
