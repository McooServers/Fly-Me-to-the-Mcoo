package dev.flymetothemcoo.adapter262.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.junit.jupiter.api.Test;

/**
 * N-10: flat-array deferred renderer regression suite.
 *
 * <p>Verifies the new primitive-array recorder is bit-for-bit identical to the old Vertex-object
 * implementation, that deferred callbacks from different vehicles never share mutable arrays, and
 * that the chunk pool stays bounded while genuinely recycling allocations.</p>
 */
class DeferredRenderBufferTest {
    private static final RenderType SOLID = RenderTypes.LINES;
    private static final RenderType TRANSLUCENT = RenderTypes.LINES_TRANSLUCENT;

    @Test
    void everyVertexAttributeMatchesTheLegacyObjectImplementationBitForBit() {
        DeferredRenderBuffer optimized = new DeferredRenderBuffer();
        LegacyBuffer legacy = new LegacyBuffer();
        recordAttributeMatrix(optimized.getBuffer(SOLID));
        recordAttributeMatrix(legacy.getBuffer(SOLID));

        CapturedConsumer optimizedOutput = replay(
                submitAndCapture(optimized, SOLID), SOLID);
        CapturedConsumer legacyOutput = replayLegacy(legacy);
        assertBitEqual(legacyOutput.vertices, optimizedOutput.vertices);
        assertEquals(7, optimizedOutput.vertices.size());
    }

    @Test
    void deferredCallbacksFromAReusedBufferStayCompletelyIndependent() {
        DeferredRenderBuffer buffer = new DeferredRenderBuffer();

        buffer.begin();
        recordCar(buffer.getBuffer(SOLID), 0f, 64);
        DeferredRenderBufferTest.RecordingCollector first = submitAndCapture(buffer, SOLID);

        // The second vehicle is recorded before the first callback ever executes. This is the
        // exact MC 26.2 interleaving that corrupted a shared ArrayList in the old design.
        buffer.begin();
        recordCar(buffer.getBuffer(SOLID), 1000f, 64);
        DeferredRenderBufferTest.RecordingCollector second = submitAndCapture(buffer, SOLID);

        CapturedConsumer secondOutput = replay(second, SOLID);
        CapturedConsumer firstOutput = replay(first, SOLID);
        assertCar(firstOutput.vertices, 0f, 64);
        assertCar(secondOutput.vertices, 1000f, 64);
    }

    @Test
    void separateBuffersKeepIndependentChunksWhenCallbacksRunOutOfOrder() {
        DeferredRenderBuffer firstBuffer = new DeferredRenderBuffer();
        DeferredRenderBuffer secondBuffer = new DeferredRenderBuffer();
        firstBuffer.begin();
        secondBuffer.begin();
        recordCar(firstBuffer.getBuffer(SOLID), -500f, 32);
        recordCar(secondBuffer.getBuffer(SOLID), 500f, 32);
        RecordingCollector first = submitAndCapture(firstBuffer, SOLID);
        RecordingCollector second = submitAndCapture(secondBuffer, SOLID);

        CapturedConsumer secondOutput = replay(second, SOLID);
        CapturedConsumer firstOutput = replay(first, SOLID);
        assertCar(firstOutput.vertices, -500f, 32);
        assertCar(secondOutput.vertices, 500f, 32);
    }

    @Test
    void deferredReplayReturnsChunksAndWarmRunsReuseThemWithoutNewAllocations() {
        DeferredRenderBuffer.resetChunkPoolStatsForTest();
        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        runFrame(buffer, 8);
        long afterWarmup = DeferredRenderBuffer.chunkAllocationCountForTest();

        for (int frame = 0; frame < 12; frame++) {
            runFrame(buffer, 8);
        }
        assertEquals(afterWarmup, DeferredRenderBuffer.chunkAllocationCountForTest(),
                "steady-state submissions must recycle pooled chunks instead of allocating");
        assertTrue(DeferredRenderBuffer.pooledChunkCount() <= DeferredRenderBuffer.MAX_POOLED_CHUNKS);
    }

    @Test
    void oversizedChunksAreDroppedInsteadOfRetainedForever() {
        DeferredRenderBuffer.resetChunkPoolStatsForTest();
        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        buffer.begin();
        VertexConsumer consumer = buffer.getBuffer(SOLID);
        for (int i = 0; i <= DeferredRenderBuffer.MAX_POOLED_VERTICES; i++) {
            consumer.addVertex(i, 0f, 0f);
        }
        RecordingCollector collector = submitAndCapture(buffer, SOLID);
        replay(collector, SOLID);
        assertEquals(0, DeferredRenderBuffer.pooledChunkCount(),
                "chunks above the retention cap must be discarded");
    }

    @Test
    void multipleRenderTypesStaySeparateAndEmptyBuffersSubmitNothing() {
        DeferredRenderBuffer buffer = new DeferredRenderBuffer();
        buffer.begin();
        buffer.getBuffer(SOLID).addVertex(1f, 2f, 3f).setColor(1, 2, 3, 4);
        buffer.getBuffer(TRANSLUCENT).addVertex(9f, 8f, 7f).setColor(5, 6, 7, 8);
        RecordingCollector collector = new RecordingCollector();
        buffer.submit(collector.collector);
        assertEquals(2, collector.callbacks.size());
        assertEquals(1, replay(collector, SOLID).vertices.size());
        assertEquals(1, replay(collector, TRANSLUCENT).vertices.size());

        DeferredRenderBuffer empty = new DeferredRenderBuffer();
        empty.getBuffer(SOLID);
        RecordingCollector emptyCollector = new RecordingCollector();
        empty.submit(emptyCollector.collector);
        assertTrue(emptyCollector.callbacks.isEmpty());
    }

    @Test
    void benchmarkRecordsHonestFrameTimingsWithoutHardTimingAssertions() {
        // Correctness-only: prints reproducible numbers for docs/evidence; never fails on a slow
        // or busy machine (the N-14 lesson). Allocation accounting uses HotSpot's thread bean.
        DeferredRenderBuffer.resetChunkPoolStatsForTest();
        DeferredRenderBuffer warmup = new DeferredRenderBuffer();
        DeferredCollector warmCollector = new DeferredCollector();
        benchmarkFrame(warmup, warmCollector, 100, 2_000);

        for (int vehicles : new int[] {50, 100}) {
            DeferredRenderBuffer buffer = new DeferredRenderBuffer();
            DeferredCollector collector = new DeferredCollector();
            benchmarkFrame(buffer, collector, vehicles, 2_000);
            printBenchmark("flat-pool", vehicles, 20, () -> {
                benchmarkFrame(buffer, collector, vehicles, 2_000);
            });
            printBenchmark("legacy-object", vehicles, 10, () -> {
                benchmarkLegacyFrame(collector, vehicles, 2_000);
            });
        }
    }

    private static void printBenchmark(String mode, int vehicles, int frames, Runnable frame) {
        long allocatedBefore = allocatedBytes();
        long start = System.nanoTime();
        for (int i = 0; i < frames; i++) {
            frame.run();
        }
        long elapsed = System.nanoTime() - start;
        long allocated = allocatedBytes() - allocatedBefore;
        System.out.printf(java.util.Locale.ROOT,
                "[N10-bench] mode=%s vehicles=%d vertices/vehicle=2000 frames=%d "
                        + "avgFrameMs=%.3f allocatedBytes/frame=%d vertices/frame=%,d%n",
                mode, vehicles, frames, elapsed / 1_000_000.0 / frames,
                allocated < 0 ? -1 : allocated / frames, vehicles * 2_000L);
    }

    private static void benchmarkFrame(DeferredRenderBuffer buffer, DeferredCollector collector,
                                       int vehicles, int verticesPerVehicle) {
        collector.reset();
        for (int vehicle = 0; vehicle < vehicles; vehicle++) {
            buffer.begin();
            recordCar(buffer.getBuffer(SOLID), vehicle * 16f, verticesPerVehicle);
            buffer.submit(collector.collector);
        }
        collector.replayAll(SOLID);
    }

    private static void benchmarkLegacyFrame(DeferredCollector collector, int vehicles,
                                             int verticesPerVehicle) {
        collector.reset();
        for (int vehicle = 0; vehicle < vehicles; vehicle++) {
            LegacyBuffer legacy = new LegacyBuffer();
            recordCar(legacy.getBuffer(SOLID), vehicle * 16f, verticesPerVehicle);
            legacy.submit(collector.collector);
        }
        collector.replayAll(SOLID);
    }

    private static void recordAttributeMatrix(VertexConsumer consumer) {
        consumer.addVertex(1.25f, -2.5f, 3.75f)
                .setColor(10, 20, 30, 40)
                .setUv(0.25f, 0.5f)
                .setUv1(0x1234, 0x5678)
                .setUv2(0x9ABC, 0xDEF0)
                .setNormal(0.1f, 0.2f, 0.3f);
        consumer.addVertex(-1f, 2f, -3f)
                .setColor(0x11223344)
                .setUv(-0.5f, 1.5f);
        consumer.addVertex(0f, 0f, 0f);
        consumer.addVertex(4f, 5f, 6f)
                .setUv1(7, 9)
                .setUv2(11, 13)
                .setNormal(-1f, -2f, -3f);
        consumer.addVertex(7f, 8f, 9f)
                .setColor(255, 128, 64, 32)
                .setUv(1f, -1f)
                .setOverlay(0x00AA00BB)
                .setLight(0x00CC00DD)
                .setNormal(0f, 0f, 1f);
        consumer.addVertex(-7f, -8f, -9f)
                .setColor(0, 0, 0, 0)
                .setUv(0f, 0f)
                .setNormal(0f, -1f, 0f);
        consumer.addVertex(3.5f, 4.5f, 5.5f);
    }

    private static void recordCar(VertexConsumer consumer, float baseX, int vertices) {
        for (int i = 0; i < vertices; i++) {
            consumer.addVertex(baseX + i * 0.25f, i * 0.5f, -i * 0.125f)
                    .setColor(i & 0xFF, (i * 3) & 0xFF, (i * 7) & 0xFF, 255 - (i & 0xFF))
                    .setUv(i * 0.001f, 1f - i * 0.001f)
                    .setOverlay(i * 11)
                    .setLight(0xF00000 | (i & 0xFFFF))
                    .setNormal(0f, 1f, 0f);
        }
    }

    private static void assertCar(List<CapturedVertex> vertices, float baseX, int count) {
        assertEquals(count, vertices.size());
        for (int i = 0; i < count; i++) {
            CapturedVertex vertex = vertices.get(i);
            assertEquals(baseX + i * 0.25f, vertex.x, 0f);
            assertEquals(i * 0.5f, vertex.y, 0f);
            assertEquals(-i * 0.125f, vertex.z, 0f);
            assertEquals(i * 11, vertex.overlay);
        }
    }

    private static void runFrame(DeferredRenderBuffer buffer, int vertices) {
        buffer.begin();
        recordCar(buffer.getBuffer(SOLID), 0f, vertices);
        replay(submitAndCapture(buffer, SOLID), SOLID);
    }

    private static RecordingCollector submitAndCapture(DeferredRenderBuffer buffer,
                                                       RenderType expectedType) {
        RecordingCollector collector = new RecordingCollector();
        buffer.submit(collector.collector);
        assertTrue(collector.callbacks.containsKey(expectedType),
                "expected one deferred callback for " + expectedType);
        return collector;
    }

    private static CapturedConsumer replay(RecordingCollector collector, RenderType type) {
        CapturedConsumer output = new CapturedConsumer();
        collector.callbacks.get(type).render(new PoseStack().last(), output);
        return output;
    }

    private static CapturedConsumer replayLegacy(LegacyBuffer legacy) {
        CapturedConsumer output = new CapturedConsumer();
        for (LegacyBuffer.LegacyRecordingConsumer buffer : legacy.buffers.values()) {
            for (LegacyVertex vertex : buffer.vertices) {
                vertex.write(output);
            }
        }
        return output;
    }

    private static void assertBitEqual(List<CapturedVertex> expected, List<CapturedVertex> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            CapturedVertex a = expected.get(i);
            CapturedVertex b = actual.get(i);
            assertEquals(Float.floatToRawIntBits(a.x), Float.floatToRawIntBits(b.x), "x#" + i);
            assertEquals(Float.floatToRawIntBits(a.y), Float.floatToRawIntBits(b.y), "y#" + i);
            assertEquals(Float.floatToRawIntBits(a.z), Float.floatToRawIntBits(b.z), "z#" + i);
            assertEquals(Float.floatToRawIntBits(a.u), Float.floatToRawIntBits(b.u), "u#" + i);
            assertEquals(Float.floatToRawIntBits(a.v), Float.floatToRawIntBits(b.v), "v#" + i);
            assertEquals(Float.floatToRawIntBits(a.nx), Float.floatToRawIntBits(b.nx), "nx#" + i);
            assertEquals(Float.floatToRawIntBits(a.ny), Float.floatToRawIntBits(b.ny), "ny#" + i);
            assertEquals(Float.floatToRawIntBits(a.nz), Float.floatToRawIntBits(b.nz), "nz#" + i);
            assertEquals(a.red, b.red, "red#" + i);
            assertEquals(a.green, b.green, "green#" + i);
            assertEquals(a.blue, b.blue, "blue#" + i);
            assertEquals(a.alpha, b.alpha, "alpha#" + i);
            assertEquals(a.overlay, b.overlay, "overlay#" + i);
            assertEquals(a.light, b.light, "light#" + i);
        }
    }

    private static long allocatedBytes() {
        try {
            Object bean = java.lang.management.ManagementFactory.getThreadMXBean();
            var method = Class.forName("com.sun.management.ThreadMXBean")
                    .getMethod("getThreadAllocatedBytes", long.class);
            return (long) method.invoke(bean, Thread.currentThread().threadId());
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return -1L;
        }
    }

    /** Test double that captures the exact public VertexConsumer calls of a replay. */
    private static final class CapturedConsumer implements VertexConsumer {
        private final List<CapturedVertex> vertices = new ArrayList<>();

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            CapturedVertex vertex = new CapturedVertex();
            vertex.x = x;
            vertex.y = y;
            vertex.z = z;
            vertices.add(vertex);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            CapturedVertex vertex = last();
            vertex.red = red;
            vertex.green = green;
            vertex.blue = blue;
            vertex.alpha = alpha;
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            return setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF,
                    (color >>> 24) & 0xFF);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            CapturedVertex vertex = last();
            vertex.u = u;
            vertex.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            last().overlay = u | (v << 16);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            last().light = u | (v << 16);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            CapturedVertex vertex = last();
            vertex.nx = x;
            vertex.ny = y;
            vertex.nz = z;
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        private CapturedVertex last() {
            return vertices.get(vertices.size() - 1);
        }
    }

    /** Mutable snapshot; fields intentionally mirror the old private Vertex class defaults. */
    private static final class CapturedVertex {
        private float x;
        private float y;
        private float z;
        private int red = 255;
        private int green = 255;
        private int blue = 255;
        private int alpha = 255;
        private float u;
        private float v;
        private int overlay;
        private int light;
        private float nx;
        private float ny = 1.0f;
        private float nz;
    }

    /** Frozen copy of the pre-N-10 implementation, used as the bit-exact reference oracle. */
    private static final class LegacyBuffer {
        private final Map<RenderType, LegacyRecordingConsumer> buffers = new LinkedHashMap<>();

        private VertexConsumer getBuffer(RenderType type) {
            return buffers.computeIfAbsent(type, ignored -> new LegacyRecordingConsumer());
        }

        private void submit(SubmitNodeCollector collector) {
            buffers.forEach((renderType, buffer) -> {
                if (buffer.vertices.isEmpty()) {
                    return;
                }
                List<LegacyVertex> vertices = List.copyOf(buffer.vertices);
                collector.submitCustomGeometry(new PoseStack(), renderType, (pose, output) ->
                        vertices.forEach(vertex -> vertex.write(output)));
            });
        }

        private final class LegacyRecordingConsumer implements VertexConsumer {
            private final List<LegacyVertex> vertices = new ArrayList<>();

            @Override
            public VertexConsumer addVertex(float x, float y, float z) {
                vertices.add(new LegacyVertex(x, y, z));
                return this;
            }

            @Override
            public VertexConsumer setColor(int red, int green, int blue, int alpha) {
                if (!vertices.isEmpty()) {
                    LegacyVertex vertex = vertices.get(vertices.size() - 1);
                    vertex.red = red;
                    vertex.green = green;
                    vertex.blue = blue;
                    vertex.alpha = alpha;
                }
                return this;
            }

            @Override
            public VertexConsumer setColor(int color) {
                return setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF,
                        (color >>> 24) & 0xFF);
            }

            @Override
            public VertexConsumer setUv(float u, float v) {
                if (!vertices.isEmpty()) {
                    LegacyVertex vertex = vertices.get(vertices.size() - 1);
                    vertex.u = u;
                    vertex.v = v;
                }
                return this;
            }

            @Override
            public VertexConsumer setUv1(int u, int v) {
                if (!vertices.isEmpty()) {
                    vertices.get(vertices.size() - 1).overlay = u | (v << 16);
                }
                return this;
            }

            @Override
            public VertexConsumer setUv2(int u, int v) {
                if (!vertices.isEmpty()) {
                    vertices.get(vertices.size() - 1).light = u | (v << 16);
                }
                return this;
            }

            @Override
            public VertexConsumer setNormal(float x, float y, float z) {
                if (!vertices.isEmpty()) {
                    LegacyVertex vertex = vertices.get(vertices.size() - 1);
                    vertex.nx = x;
                    vertex.ny = y;
                    vertex.nz = z;
                }
                return this;
            }

            @Override
            public VertexConsumer setLineWidth(float width) {
                return this;
            }
        }
    }

    private static final class LegacyVertex {
        private final float x;
        private final float y;
        private final float z;
        private int red = 255;
        private int green = 255;
        private int blue = 255;
        private int alpha = 255;
        private float u;
        private float v;
        private int overlay;
        private int light;
        private float nx;
        private float ny = 1.0f;
        private float nz;

        private LegacyVertex(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private void write(VertexConsumer output) {
            output.addVertex(x, y, z)
                    .setColor(red, green, blue, alpha)
                    .setUv(u, v)
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(nx, ny, nz);
        }
    }

    private static final class RecordingCollector {
        private final Map<RenderType, SubmitNodeCollector.CustomGeometryRenderer> callbacks =
                new LinkedHashMap<>();
        private final SubmitNodeCollector collector;

        private RecordingCollector() {
            collector = (SubmitNodeCollector) Proxy.newProxyInstance(
                    SubmitNodeCollector.class.getClassLoader(),
                    new Class<?>[] {SubmitNodeCollector.class},
                    (proxy, method, args) -> {
                        if ("submitCustomGeometry".equals(method.getName())) {
                            callbacks.put((RenderType) args[1],
                                    (SubmitNodeCollector.CustomGeometryRenderer) args[2]);
                            return null;
                        }
                        if ("toString".equals(method.getName())) {
                            return "RecordingCollector";
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("equals".equals(method.getName())) {
                            return proxy == args[0];
                        }
                        return null;
                    });
        }
    }

    /** Allocation-light collector for the microbenchmark: defers many callbacks in one frame. */
    private static final class DeferredCollector {
        private final SubmitNodeCollector.CustomGeometryRenderer[] callbacks =
                new SubmitNodeCollector.CustomGeometryRenderer[256];
        private final SubmitNodeCollector collector;
        private final SinkConsumer sink = new SinkConsumer();
        private int callbackCount;

        private DeferredCollector() {
            collector = (SubmitNodeCollector) Proxy.newProxyInstance(
                    SubmitNodeCollector.class.getClassLoader(),
                    new Class<?>[] {SubmitNodeCollector.class},
                    (proxy, method, args) -> {
                        if ("submitCustomGeometry".equals(method.getName())) {
                            callbacks[callbackCount++] =
                                    (SubmitNodeCollector.CustomGeometryRenderer) args[2];
                            return null;
                        }
                        if ("toString".equals(method.getName())) {
                            return "DeferredCollector";
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("equals".equals(method.getName())) {
                            return proxy == args[0];
                        }
                        return null;
                    });
        }

        private void reset() {
            callbackCount = 0;
        }

        private void replayAll(RenderType ignored) {
            PoseStack.Pose pose = new PoseStack().last();
            for (int i = 0; i < callbackCount; i++) {
                callbacks[i].render(pose, sink);
            }
        }
    }

    /** Zero-allocation replay sink used only by the benchmark. */
    private static final class SinkConsumer implements VertexConsumer {
        private long vertexCount;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vertexCount++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
