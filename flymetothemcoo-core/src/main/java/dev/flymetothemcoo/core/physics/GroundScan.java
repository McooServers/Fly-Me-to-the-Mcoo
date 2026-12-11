package dev.flymetothemcoo.core.physics;

/**
 * Pure downward support-surface scan shared by {@code VehicleRuntime}.
 *
 * <p>The Minecraft {@code MOTION_BLOCKING_NO_LEAVES} heightmap returns the highest blocking block
 * in the whole column. A roof, bridge, cave ceiling or tree above the vehicle would therefore be
 * mistaken for the ground and teleport the vehicle onto it. This helper keeps the O(1) heightmap
 * answer while the vehicle is above every block in its column, and only walks downward when
 * something is overhead.</p>
 */
public final class GroundScan {

    /** Blocks whose top exceeds the feet by more than this are overhead/walls, not support. */
    public static final double OVERHEAD_MARGIN = 0.25;

    /** Returns the highest collision top of the block at {@code blockY}, or NaN when none. */
    @FunctionalInterface
    public interface SurfaceProbe {
        double solidTopAt(int blockY);
    }

    private GroundScan() {
    }

    /**
     * Finds the supporting surface below {@code feetY} without ever picking an overhead roof.
     *
     * @param feetY       vehicle feet Y (authoritative solver output)
     * @param minY        level minimum build height
     * @param columnTopY  {@code level.getHeight(MOTION_BLOCKING_NO_LEAVES, x, z)} value
     * @param probe       collision-top lookup invoked only for the downward scan
     * @return the support top, or {@code minY} when the column is empty below the vehicle
     */
    public static double findSupportTop(double feetY, int minY, int columnTopY,
                                        SurfaceProbe probe) {
        if (!Double.isFinite(feetY)) {
            return minY;
        }
        // Open sky (99%+ of flight time): the heightmap already is the exact top, O(1).
        if (feetY >= columnTopY) {
            return columnTopY;
        }
        int startY = (int) Math.floor(feetY + 0.1);
        for (int y = startY; y >= minY; y--) {
            double top = probe.solidTopAt(y);
            if (Double.isFinite(top) && top <= feetY + OVERHEAD_MARGIN) {
                return top;
            }
        }
        return minY;
    }
}