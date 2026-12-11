package dev.flymetothemcoo.core.ia;

/**
 * Shared rider-seat transform used by the vehicle proxy on both sides.
 *
 * <p>The server positions the rider every tick ({@code Entity.positionRider}), while the client
 * also restores the previous-tick seat position for partial-tick interpolation. Both paths must
 * use identical math, otherwise the camera and the aircraft interpolate with different offsets
 * and produce 20 Hz double-vision. Keeping the rotation here (pure Java, no Minecraft imports)
 * also lets the lockstep invariant be unit tested.</p>
 */
public final class SeatTransform {
    private SeatTransform() {
    }

    /** Immutable world-space seat position. */
    public record SeatPosition(double x, double y, double z) {
    }

    /**
     * Applies the vehicle's yaw/pitch/roll to the local seat offset and translates it to world
     * space. The rotation order mirrors {@code Matrix4f.translate -> rotate(YP -yaw) ->
     * rotate(XP pitch) -> rotate(ZP roll)} used by {@code EntityDimensionsMixin}.
     *
     * @param vehicleX       vehicle x
     * @param vehicleY       vehicle y
     * @param vehicleZ       vehicle z
     * @param yaw            vehicle yaw in degrees (positive rotates the local +X toward +Z)
     * @param pitch          vehicle pitch in degrees
     * @param roll           vehicle roll in degrees
     * @param seatX          local seat x offset from the pack
     * @param seatY          local seat y offset from the pack
     * @param seatZ          local seat z offset from the pack
     * @param attachmentX    passenger attachment offset x ({@code getVehicleAttachmentPoint})
     * @param attachmentY    passenger attachment offset y
     * @param attachmentZ    passenger attachment offset z
     */
    public static SeatPosition compute(double vehicleX, double vehicleY, double vehicleZ,
                                       float yaw, float pitch, float roll,
                                       float seatX, float seatY, float seatZ,
                                       double attachmentX, double attachmentY,
                                       double attachmentZ) {
        double rx = seatX - attachmentX;
        double ry = seatY - attachmentY;
        double rz = seatZ - attachmentZ;

        double rollRadians = Math.toRadians(roll);
        double cosRoll = Math.cos(rollRadians);
        double sinRoll = Math.sin(rollRadians);
        double x1 = rx * cosRoll - ry * sinRoll;
        double y1 = rx * sinRoll + ry * cosRoll;
        double z1 = rz;

        double pitchRadians = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRadians);
        double sinPitch = Math.sin(pitchRadians);
        double y2 = y1 * cosPitch - z1 * sinPitch;
        double z2 = y1 * sinPitch + z1 * cosPitch;

        // Axis.YP.rotationDegrees(-yaw): x' = cos(yaw) * x - sin(yaw) * z.
        double yawRadians = Math.toRadians(yaw);
        double cosYaw = Math.cos(yawRadians);
        double sinYaw = Math.sin(yawRadians);
        double x3 = x1 * cosYaw - z2 * sinYaw;
        double z3 = x1 * sinYaw + z2 * cosYaw;

        return new SeatPosition(vehicleX + x3, vehicleY + y2, vehicleZ + z3);
    }
}