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
        float thirdPersonDistance,
        float eyeHeight,
        float thirdPersonYOffset,
        float thirdPersonPitchOffset,
        boolean mouseFlightEnabled,
        float mouseFlightSensitivity,
        float mouseFlightDeadzone) {

    public SeatCameraConfig {
        thirdPersonDistance = clamp(thirdPersonDistance, 1.0f, 16.0f, 6.0f);
        eyeHeight = Float.isFinite(eyeHeight) && eyeHeight > 0f ? eyeHeight : 0f;
        thirdPersonYOffset = clamp(thirdPersonYOffset, -4.0f, 4.0f, 0.0f);
        thirdPersonPitchOffset = clamp(thirdPersonPitchOffset, -30.0f, 30.0f, 0.0f);
        mouseFlightSensitivity = clamp(mouseFlightSensitivity, 0.1f, 10.0f, 1.0f);
        mouseFlightDeadzone = clamp(mouseFlightDeadzone, 0.0f, 0.5f, 0.05f);
    }

    /**
     * Backwards-compatible constructor for PoC callers (no camera extras).
     */
    public SeatCameraConfig(float seatX, float seatY, float seatZ,
                            float cameraOffsetX, float cameraOffsetY, float cameraOffsetZ,
                            float thirdPersonDistance) {
        this(seatX, seatY, seatZ, cameraOffsetX, cameraOffsetY, cameraOffsetZ, thirdPersonDistance,
                0f, 0f, 0f, false, 1.0f, 0.05f);
    }

    public static SeatCameraConfig airDefault() {
        return new SeatCameraConfig(0.0f, 0.625f, 0.9375f, 0.0f, 0.25f, 0.35f, 6.0f,
                0f, 0f, 0f, false, 1.0f, 0.05f);
    }

    public static SeatCameraConfig bambooHopperDefault() {
        return airDefault();
    }

    public static SeatCameraConfig biplaneDefault() {
        return new SeatCameraConfig(0.0f, 0.375f, -0.6f, 0.0f, 0.2f, 0.1f, 3.0f,
                0f, 0f, 0f, false, 1.0f, 0.05f);
    }

    public static SeatCameraConfig groundDefault() {
        return new SeatCameraConfig(0.0f, 0.3f, 0.0f, 0.0f, 0.15f, 0.0f, 2.5f,
                0f, 0f, 0f, false, 1.0f, 0.05f);
    }

    private static float clamp(float value, float minimum, float maximum, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }
}