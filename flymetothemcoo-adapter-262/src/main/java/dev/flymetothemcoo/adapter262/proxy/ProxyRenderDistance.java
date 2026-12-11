package dev.flymetothemcoo.adapter262.proxy;

/**
 * The single source of truth for the 12-chunk proxy visibility contract.
 *
 * <p>Vanilla tracks and renders small entities at only a few chunks. FlyMe proxies use a small
 * happy-ghast hitbox, so the default {@code Entity.shouldRenderAtSqrDistance} culls the model at
 * roughly 7 chunks even though the pilot is still flying it. Both the server {@code ChunkMap}
 * tracking range and the client render-distance test are widened to exactly 12 chunks = 192
 * blocks for FlyMe proxies only; every vanilla entity keeps its original range.</p>
 */
public final class ProxyRenderDistance {
    public static final int CHUNKS = 12;
    public static final int BLOCKS = CHUNKS * 16;
    public static final double BLOCKS_SQUARED = (double) BLOCKS * BLOCKS;

    private ProxyRenderDistance() {
    }

    /** Server tracking range in blocks; non-proxies return the vanilla range unchanged. */
    public static int trackingRange(boolean proxy, int vanillaRangeBlocks) {
        return proxy ? Math.max(vanillaRangeBlocks, BLOCKS) : vanillaRangeBlocks;
    }

    /** Client render cull: proxies stay visible up to 192 blocks (inclusive). */
    public static boolean shouldRenderProxy(double distanceSquared) {
        return distanceSquared <= BLOCKS_SQUARED;
    }
}