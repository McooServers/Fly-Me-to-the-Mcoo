package dev.flymetothemcoo.adapter262.client.render.bbmodel;

/**
 * Lightweight, immutable per-frame snapshot handed to {@link ModelPartRenderHandler}. Built from
 * {@code ProxyRenderState} (server telemetry + client interpolation) so movable parts never need a
 * Minecraft entity or IA {@code VehicleEntity} reference.
 */
public record ModelPartContext(
        float time,
        float engineRotation,
        float enginePower,
        int tickCount,
        float yaw,
        float pitch,
        float roll,
        float pressingX,
        float pressingY,
        float pressingZ,
        float velocityX,
        float velocityY,
        float velocityZ,
        boolean onGround) {

    public ModelPartContext {
        time = finite(time);
        engineRotation = finite(engineRotation);
        enginePower = Math.max(0f, finite(enginePower));
        yaw = finite(yaw);
        pitch = finite(pitch);
        roll = finite(roll);
        pressingX = finite(pressingX);
        pressingY = finite(pressingY);
        pressingZ = finite(pressingZ);
        velocityX = finite(velocityX);
        velocityY = finite(velocityY);
        velocityZ = finite(velocityZ);
    }

    /** Preview/GUI context: no telemetry, engine idle. */
    public static ModelPartContext preview(float time) {
        return new ModelPartContext(time, 0f, 0f, 0, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f, 0f, true);
    }

    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0f;
    }
}