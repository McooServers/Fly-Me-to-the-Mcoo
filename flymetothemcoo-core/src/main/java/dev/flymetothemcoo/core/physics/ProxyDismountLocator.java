package dev.flymetothemcoo.core.physics;

/**
 * Pure side-step dismount search shared by the server proxy controller and unit tests.
 *
 * <p>Vanilla {@code HappyGhast}/{@code Minecart} dismount at the top of their bounding box, which
 * teleports a pilot onto the rotor/roof of a tall vehicle and then drops them. This locator only
 * considers points beside the hull. The feet are never placed above {@code centerY + 0.5}, so it
 * is impossible to pop onto the vehicle top; airborne exits simply step out at the hull bottom.</p>
 */
public final class ProxyDismountLocator {
    /** Vanilla player width used when no entity-specific dimensions are supplied. */
    public static final double PLAYER_WIDTH = 0.6;
    /** Vanilla player height used when no entity-specific dimensions are supplied. */
    public static final double PLAYER_HEIGHT = 1.8;
    /** Minimum side distance keeps even narrow vehicles clear of the pilot's own hitbox. */
    public static final double MIN_LATERAL_DISTANCE = 1.2;
    /** Extra gap between the vehicle side and the player hitbox. */
    public static final double LATERAL_CLEARANCE = 0.55;
    /** Hard downward search window from the hull bottom. */
    public static final double MAX_DOWNWARD_DROP = 2.0;
    /** Hard upward search window from the hull bottom; must never reach the rotor/roof. */
    public static final double MAX_UPWARD_OFFSET = 0.5;
    private static final double DEGREES_TO_RADIANS = Math.PI / 180.0;
    private static final double EPSILON = 1.0E-9;

    @FunctionalInterface
    public interface ClearanceProbe {
        /** @return true when the player box at the given feet coordinate does not intersect blocks */
        boolean isPlayerBoxFree(double x, double feetY, double z);
    }

    @FunctionalInterface
    public interface SupportProbe {
        /**
         * Finds the highest block-collision top inside {@code [minY, maxY]} at the column.
         *
         * @return the support top, or {@link Double#NaN} when there is no support in range
         */
        double supportTop(double x, double z, double minY, double maxY);
    }

    /** Immutable dismount target in world coordinates. */
    public record Position(double x, double y, double z) {
    }

    private ProxyDismountLocator() {
    }

    /**
     * Searches the left/right door sides first, then the two front and two rear diagonals.
     *
     * @param centerX       vehicle hull bottom centre X
     * @param centerY       vehicle hull bottom Y (proxy entity Y)
     * @param centerZ       vehicle hull bottom centre Z
     * @param yawDegrees    vehicle yaw; the right vector matches the physics solver convention
     * @param vehicleWidth  unified proxy hitbox width
     * @param clearance     player-box block clearance probe
     * @param support       downward stand-surface probe
     * @return the first safe side point, or the hull bottom centre when every side is blocked
     */
    public static Position find(double centerX, double centerY, double centerZ, float yawDegrees,
                                double vehicleWidth, ClearanceProbe clearance,
                                SupportProbe support) {
        if (clearance == null || support == null
                || !Double.isFinite(centerX) || !Double.isFinite(centerY)
                || !Double.isFinite(centerZ)) {
            return new Position(centerX, centerY, centerZ);
        }
        double lateral = Math.max(MIN_LATERAL_DISTANCE, vehicleWidth * 0.5 + LATERAL_CLEARANCE);
        double yawRadians = yawDegrees * DEGREES_TO_RADIANS;
        double rightX = Math.cos(yawRadians);
        double rightZ = Math.sin(yawRadians);
        double forwardX = -Math.sin(yawRadians);
        double forwardZ = Math.cos(yawRadians);
        double diagonal = lateral * 0.95;
        double[] offsets = {
                -rightX * lateral, -rightZ * lateral,
                rightX * lateral, rightZ * lateral,
                forwardX * diagonal - rightX * diagonal,
                forwardZ * diagonal - rightZ * diagonal,
                forwardX * diagonal + rightX * diagonal,
                forwardZ * diagonal + rightZ * diagonal,
                -forwardX * diagonal - rightX * diagonal,
                -forwardZ * diagonal - rightZ * diagonal,
                -forwardX * diagonal + rightX * diagonal,
                -forwardZ * diagonal + rightZ * diagonal
        };
        double minY = centerY - MAX_DOWNWARD_DROP;
        double maxY = centerY + MAX_UPWARD_OFFSET;
        for (int i = 0; i < offsets.length; i += 2) {
            double x = centerX + offsets[i];
            double z = centerZ + offsets[i + 1];
            double supportTop = support.supportTop(x, z, minY, maxY);
            if (supportTop >= minY - EPSILON && supportTop <= maxY + EPSILON
                    && clearance.isPlayerBoxFree(x, supportTop, z)) {
                return new Position(x, supportTop, z);
            }
            // Airborne, no nearby ground, or a lightly obstructed side: step out at the hull
            // bottom so the player slides down from the side instead of being lifted on top.
            if (clearance.isPlayerBoxFree(x, centerY, z)) {
                return new Position(x, centerY, z);
            }
        }
        return new Position(centerX, centerY, centerZ);
    }
}