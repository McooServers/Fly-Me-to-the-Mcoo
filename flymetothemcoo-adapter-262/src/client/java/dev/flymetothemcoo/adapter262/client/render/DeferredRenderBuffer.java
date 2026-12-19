package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Deferred geometry buffer adapted from ImmersiveAircraft 26.2 (GPL-3.0).
 * Collects vertices per RenderType, then submits them through SubmitNodeCollector.
 *
 * <p>Hot-path contract: vertices are recorded into flat primitive arrays (8 floats + 3 ints per
 * vertex), never into per-vertex objects. {@link #submit(SubmitNodeCollector)} seals the current
 * recording into a lightweight {@link Batch} and immediately switches the recorder to a fresh
 * pooled chunk, so several vehicles submitted in the same frame can never overwrite each other
 * while their callbacks are still pending. The callback returns its chunk to a bounded,
 * thread-local pool after replay.</p>
 *
 * <p>MC 26.2's {@code SubmitNodeCollection#submitCustomGeometry} copies {@code poseStack.last()}
 * synchronously when the node is submitted, so one shared identity pose stack is safe here; no
 * per-submit {@code new PoseStack()} is ever needed.</p>
 */
public final class DeferredRenderBuffer {
    /** Per-vertex layout: x, y, z, u, v, normalX, normalY, normalZ. */
    static final int FLOATS_PER_VERTEX = 8;
    /** Per-vertex layout: packed rgba, overlay, light. */
    static final int INTS_PER_VERTEX = 3;
    private static final int INITIAL_VERTICES = 64;
    /** Upper bound on idle chunks retained by one render thread. */
    static final int MAX_POOLED_CHUNKS = 16;
    /** Chunks above this vertex capacity are dropped instead of retained forever. */
    static final int MAX_POOLED_VERTICES = 4096;
    private static final int MAX_POOLED_FLOATS = MAX_POOLED_VERTICES * FLOATS_PER_VERTEX;
    private static final int MAX_POOLED_INTS = MAX_POOLED_VERTICES * INTS_PER_VERTEX;
    /** Verified: SubmitNodeCollection copies PoseStack.last() at submit time. */
    private static final PoseStack IDENTITY_POSE = new PoseStack();
    private static final ThreadLocal<ChunkPool> CHUNK_POOL =
            ThreadLocal.withInitial(ChunkPool::new);

    private final Map<RenderType, RecordingVertexConsumer> buffers = new LinkedHashMap<>();

    public VertexConsumer getBuffer(RenderType renderType) {
        return buffers.computeIfAbsent(renderType, ignored -> new RecordingVertexConsumer());
    }

    /**
     * Drops any recording left over by an aborted previous submission and returns its chunk to
     * the pool. Call once before rendering a vehicle into this reusable buffer.
     */
    public void begin() {
        for (RecordingVertexConsumer buffer : buffers.values()) {
            buffer.reset();
        }
    }

    public void submit(SubmitNodeCollector collector) {
        for (Map.Entry<RenderType, RecordingVertexConsumer> entry : buffers.entrySet()) {
            RecordingVertexConsumer buffer = entry.getValue();
            if (buffer.vertexCount == 0) {
                continue;
            }
            Batch batch = buffer.seal();
            try {
                collector.submitCustomGeometry(IDENTITY_POSE, entry.getKey(), batch::render);
            } catch (RuntimeException | Error failure) {
                // The collector rejected the node before storing the callback: return the sealed
                // chunk immediately instead of waiting for an orphaned batch that will never run.
                batch.recycle();
                throw failure;
            }
        }
    }

    /** Test/diagnostic hook: idle chunks currently retained by the calling thread. */
    static int pooledChunkCount() {
        return CHUNK_POOL.get().size();
    }

    /** Test/diagnostic hook: clears the calling thread's chunk pool. */
    static void clearChunkPoolForTest() {
        CHUNK_POOL.get().clear();
    }

    /** Test/diagnostic hook: total chunks allocated by the calling thread since the last reset. */
    static long chunkAllocationCountForTest() {
        return CHUNK_POOL.get().allocations;
    }

    /** Test/diagnostic hook: resets pool contents and allocation accounting. */
    static void resetChunkPoolStatsForTest() {
        ChunkPool pool = CHUNK_POOL.get();
        pool.clear();
        pool.allocations = 0L;
    }

    /** One sealed vertex run. Owns its chunk until the deferred callback replays it. */
    private static final class Batch {
        private Chunk chunk;
        private final int vertexCount;
        private boolean recycled;

        private Batch(Chunk chunk, int vertexCount) {
            this.chunk = chunk;
            this.vertexCount = vertexCount;
        }

        private void render(PoseStack.Pose pose, VertexConsumer output) {
            if (recycled) {
                return;
            }
            try {
                float[] floats = chunk.floats;
                int[] ints = chunk.ints;
                for (int vertex = 0; vertex < vertexCount; vertex++) {
                    int floatBase = vertex * FLOATS_PER_VERTEX;
                    int intBase = vertex * INTS_PER_VERTEX;
                    int color = ints[intBase];
                    output.addVertex(floats[floatBase], floats[floatBase + 1],
                                    floats[floatBase + 2])
                            .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF,
                                    color & 0xFF, (color >>> 24) & 0xFF)
                            .setUv(floats[floatBase + 3], floats[floatBase + 4])
                            .setOverlay(ints[intBase + 1])
                            .setLight(ints[intBase + 2])
                            .setNormal(floats[floatBase + 5], floats[floatBase + 6],
                                    floats[floatBase + 7]);
                }
            } finally {
                recycle();
            }
        }

        private void recycle() {
            if (recycled) {
                return;
            }
            recycled = true;
            CHUNK_POOL.get().release(chunk);
            chunk = null;
        }
    }

    private static final class RecordingVertexConsumer implements VertexConsumer {
        private Chunk chunk;
        private int vertexCount;

        private RecordingVertexConsumer() {
            // Chunks are acquired lazily on the first vertex so an unused RenderType never pins one.
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (chunk == null) {
                chunk = CHUNK_POOL.get().acquire();
            }
            ensureCapacity(vertexCount + 1);
            int base = vertexCount * FLOATS_PER_VERTEX;
            chunk.floats[base] = x;
            chunk.floats[base + 1] = y;
            chunk.floats[base + 2] = z;
            chunk.floats[base + 3] = 0f;
            chunk.floats[base + 4] = 0f;
            chunk.floats[base + 5] = 0f;
            chunk.floats[base + 6] = 1.0f;
            chunk.floats[base + 7] = 0f;
            int intBase = vertexCount * INTS_PER_VERTEX;
            chunk.ints[intBase] = 0xFFFFFFFF;
            chunk.ints[intBase + 1] = 0;
            chunk.ints[intBase + 2] = 0;
            vertexCount++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            if (vertexCount > 0) {
                int base = (vertexCount - 1) * INTS_PER_VERTEX;
                chunk.ints[base] = (alpha & 0xFF) << 24 | (red & 0xFF) << 16
                        | (green & 0xFF) << 8 | (blue & 0xFF);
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
            if (vertexCount > 0) {
                int base = (vertexCount - 1) * FLOATS_PER_VERTEX;
                chunk.floats[base + 3] = u;
                chunk.floats[base + 4] = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (vertexCount > 0) {
                chunk.ints[(vertexCount - 1) * INTS_PER_VERTEX + 1] = u | (v << 16);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (vertexCount > 0) {
                chunk.ints[(vertexCount - 1) * INTS_PER_VERTEX + 2] = u | (v << 16);
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (vertexCount > 0) {
                int base = (vertexCount - 1) * FLOATS_PER_VERTEX;
                chunk.floats[base + 5] = x;
                chunk.floats[base + 6] = y;
                chunk.floats[base + 7] = z;
            }
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        private void ensureCapacity(int vertices) {
            if (vertices * FLOATS_PER_VERTEX <= chunk.floats.length) {
                return;
            }
            int floatLength = chunk.floats.length;
            while (floatLength < vertices * FLOATS_PER_VERTEX) {
                floatLength <<= 1;
            }
            chunk.floats = Arrays.copyOf(chunk.floats, floatLength);
            chunk.ints = Arrays.copyOf(chunk.ints,
                    (floatLength / FLOATS_PER_VERTEX) * INTS_PER_VERTEX);
        }

        private Batch seal() {
            Batch batch = new Batch(chunk, vertexCount);
            chunk = null;
            vertexCount = 0;
            return batch;
        }

        private void reset() {
            if (chunk != null) {
                CHUNK_POOL.get().release(chunk);
            }
            chunk = null;
            vertexCount = 0;
        }
    }

    private static final class Chunk {
        private float[] floats = new float[INITIAL_VERTICES * FLOATS_PER_VERTEX];
        private int[] ints = new int[INITIAL_VERTICES * INTS_PER_VERTEX];
    }

    /** Thread-confined, bounded chunk cache: idle memory stays small even after a busy frame. */
    private static final class ChunkPool {
        private final ArrayDeque<Chunk> chunks = new ArrayDeque<>();
        private long allocations;

        private Chunk acquire() {
            Chunk chunk = chunks.pollFirst();
            if (chunk == null) {
                chunk = new Chunk();
                allocations++;
            }
            return chunk;
        }

        private void release(Chunk chunk) {
            if (chunk == null || chunks.size() >= MAX_POOLED_CHUNKS
                    || chunk.floats.length > MAX_POOLED_FLOATS
                    || chunk.ints.length > MAX_POOLED_INTS) {
                return;
            }
            chunks.addLast(chunk);
        }

        private int size() {
            return chunks.size();
        }

        private void clear() {
            chunks.clear();
        }
    }
}
