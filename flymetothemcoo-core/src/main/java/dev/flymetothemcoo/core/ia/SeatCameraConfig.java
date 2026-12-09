package dev.flymetothemcoo.core.ia;

/**
 * Pilot seat and first/third-person camera configuration derived from IA 26.2
 * {@code PassengerPositionDescriptor} and {@code VehicleEntity#getZoom()} (D17).
 */
public record SeatCameraConfig(
        float seatX,
        float seatY,
        float seatZ,
        float cameraOffsetX,
        float cameraOffsetY,
        float cameraOffsetZ,
        float thirdPersonDistance) {

    public static SeatCameraConfig bambooHopperDefault() {
        return new SeatCameraConfig(0.0f, 0.625f, 0.9375f, 0.0f, 0.25f, 0.35f, 6.0f);
    }

    public static SeatCameraConfig biplaneDefault() {
        return new SeatCameraConfig(0.0f, 0.375f, -0.6f, 0.0f, 0.2f, 0.1f, 3.0f);
    }

    public static SeatCameraConfig groundDefault() {
        return new SeatCameraConfig(0.0f, 0.3f, 0.0f, 0.0f, 0.15f, 0.0f, 2.5f);
    }
}
