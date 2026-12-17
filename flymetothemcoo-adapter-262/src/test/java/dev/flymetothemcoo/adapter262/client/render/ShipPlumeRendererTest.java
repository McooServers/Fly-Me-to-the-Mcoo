package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShipPlumeRendererTest {
    @Test void vanillaBeam() { draw(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP); }
    @Test void withOverlayAndNormal() { draw(DefaultVertexFormat.ENTITY); }

    private void draw(VertexFormat format) {
        try (var bytes = new ByteBufferBuilder(16384)) {
            var buffer = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
            ShipPlumeRenderer.draw(new PoseStack().last(), buffer, 0x68dfff, 1, .37f, 215);
            try (var mesh = buffer.buildOrThrow()) {
                assertTrue(mesh.drawState().vertexCount() > 0);
                assertEquals(0, mesh.drawState().vertexCount() % 4);
            }
        }
    }
}
