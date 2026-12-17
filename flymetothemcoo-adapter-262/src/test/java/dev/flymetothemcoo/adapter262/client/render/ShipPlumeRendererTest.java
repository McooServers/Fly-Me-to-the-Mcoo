package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.*;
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

    private float draw(VertexFormat format, float throttle) {
        try (var bytes = new ByteBufferBuilder(16384)) {
            var buffer = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
            ShipPlumeRenderer.draw(new PoseStack().last(), buffer, 0x68dfff, 1, .37f, throttle, true);
            try (var mesh = buffer.buildOrThrow()) {
                assertTrue(mesh.drawState().vertexCount() > 0);
                assertEquals(0, mesh.drawState().vertexCount() % 4);
                var vertices = mesh.vertexBuffer().order(java.nio.ByteOrder.nativeOrder());
                float length = 0;
                for (int i=0;i<mesh.drawState().vertexCount();i++) {
                    length = Math.max(length,vertices.getFloat(i*format.getVertexSize()+8));
                }
                return length;
            }
        }
    }
}
