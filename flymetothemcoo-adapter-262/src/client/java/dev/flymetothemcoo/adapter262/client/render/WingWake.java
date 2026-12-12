package dev.flymetothemcoo.adapter262.client.render;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import java.util.List;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Client-side adaptation of Immersive Aircraft 26.2 {@code Trail}'s ring buffer (GPL-3.0). */
public final class WingWake {
    public static final double VIEW_DISTANCE = 96.0;
    static final double MAX_LENGTH = 72.0;
    private static final double SNAP_DISTANCE = 8.0;
    private static final float RADIANS = (float) (Math.PI / 180.0);

    final Ribbon[] ribbons;
    private final Quaternionf attitude = new Quaternionf();
    private final Vector3f offset = new Vector3f();
    private final Vector3f span = new Vector3f();
    private final Vector3f up = new Vector3f();
    private final Vector3f direction = new Vector3f();
    int tick;
    private double lastX = Double.NaN;
    private double lastY;
    private double lastZ;
    private AABB bounds;
    private boolean boundsComputed;

    public WingWake(List<TrailEmitterConfig> emitters) {
        this(emitters, false);
    }

    public WingWake(List<TrailEmitterConfig> emitters, boolean spaceship) {
        ribbons = new Ribbon[emitters.size()];
        for (int i = 0; i < ribbons.length; i++) {
            ribbons[i] = new Ribbon(emitters.get(i), spaceship);
        }
    }

    public void tick(ClientProxyState state) {
        tick++;
        boundsComputed = false;
        double x = state.posX;
        double y = state.posY;
        double z = state.posZ;
        if (distanceSquared(lastX, lastY, lastZ, x, y, z) > SNAP_DISTANCE * SNAP_DISTANCE) {
            for (Ribbon ribbon : ribbons) {
                ribbon.clear();
            }
        }
        lastX = x;
        lastY = y;
        lastZ = z;

        direction.set(state.vx, state.vy, state.vz);
        float speed = direction.length() * 20f;
        boolean airborne = state.hasLiveTelemetry() && !state.onGround && Float.isFinite(speed) && speed >= 0.5f;
        if (airborne) {
            rotate(attitude, state.yaw, state.pitch, state.roll);
            attitude.transform(span.set(1f, 0f, 0f));
            attitude.transform(up.set(0f, 1f, 0f));
            direction.normalize();
            // Project the span onto the airflow section. A sideslip or a bank can turn the
            // wake without rotating the part already left behind.
            float along = span.dot(direction);
            if (Math.abs(along) < 0.98f) {
                span.fma(-along, direction).normalize();
                direction.cross(span, up);
            }
        }
        for (Ribbon ribbon : ribbons) {
            if (airborne && ribbon.inRange && speed >= ribbon.emitter.minSpeed()) {
                boolean starting = !ribbon.emitting;
                int sinceSample = starting ? 0 : tick - ribbon.newest().tick;
                if (starting || sinceSample >= ribbon.emitter.interval()) {
                    if (starting || sinceSample > ribbon.emitter.lifetime()) {
                        ribbon.run++;
                    }
                    TrailEmitterConfig emitter = ribbon.emitter;
                    attitude.transform(offset.set(emitter.x(), emitter.y(), emitter.z()));
                    ribbon.add(tick, x + offset.x, y + offset.y, z + offset.z, span, up, speed);
                }
                ribbon.emitting = true;
            } else {
                ribbon.emitting = false;
            }
        }
    }

    public boolean hasTrail() {
        for (Ribbon ribbon : ribbons) {
            if (ribbon.count > 0 && (ribbon.emitting || ribbon.count >= 2)
                    && tick - ribbon.newest().tick <= ribbon.emitter.lifetime() + 1) {
                return true;
            }
        }
        return false;
    }

    /** Keep the wake visible when a turn moves the aircraft itself outside the frustum. */
    public boolean isVisible(Frustum frustum, double cameraX, double cameraY, double cameraZ) {
        if (distanceSquared(lastX, lastY, lastZ, cameraX, cameraY, cameraZ) >= VIEW_DISTANCE * VIEW_DISTANCE) {
            return false;
        }
        if (!boundsComputed) {
            updateBounds();
        }
        return bounds != null && frustum.isVisible(bounds);
    }

    private void updateBounds() {
        boundsComputed = true;
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (Ribbon ribbon : ribbons) {
            for (int i = 0; i < ribbon.count; i++) {
                Sample point = ribbon.previous(i);
                if (tick - point.tick > ribbon.emitter.lifetime() + 1) {
                    break;
                }
                if (distanceSquared(lastX, lastY, lastZ, point.x, point.y, point.z) <= MAX_LENGTH * MAX_LENGTH) {
                    minX = Math.min(minX, point.x);
                    minY = Math.min(minY, point.y);
                    minZ = Math.min(minZ, point.z);
                    maxX = Math.max(maxX, point.x);
                    maxY = Math.max(maxY, point.y);
                    maxZ = Math.max(maxZ, point.z);
                }
            }
        }
        bounds = minX <= maxX ? new AABB(minX - 4.0, minY - 4.0, minZ - 4.0,
                maxX + 4.0, maxY + 4.0, maxZ + 4.0) : null;
    }

    static void rotate(Quaternionf rotation, float yaw, float pitch, float roll) {
        rotation.rotationYXZ(-yaw * RADIANS, pitch * RADIANS, roll * RADIANS);
    }

    static double distanceSquared(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        return dx * dx + dy * dy + dz * dz;
    }

    static final class Ribbon {
        final TrailEmitterConfig emitter;
        final boolean centerlineVortex;
        final float handedness;
        final float radius;
        final boolean inRange;
        private final Sample[] buffer;
        private int next;
        int count;
        int run;
        boolean emitting;

        Ribbon(TrailEmitterConfig emitter, boolean spaceship) {
            this.emitter = emitter;
            centerlineVortex = spaceship && emitter.x() == 0f;
            handedness = centerlineVortex ? 1f : Math.signum(emitter.x());
            radius = centerlineVortex ? 0.45f : Math.clamp(Math.abs(emitter.x()) * 0.112f, 0.16f, 0.80f);
            inRange = distanceSquared(emitter.x(), emitter.y(), emitter.z(), 0, 0, 0) < MAX_LENGTH * MAX_LENGTH;
            // Two spare points bracket expiry and leave room for a new run between regular samples.
            buffer = new Sample[emitter.lifetime() / emitter.interval() + 2];
            for (int i = 0; i < buffer.length; i++) {
                buffer[i] = new Sample();
            }
        }

        Sample newest() {
            return previous(0);
        }

        Sample previous(int ageIndex) {
            return buffer[(next - 1 - ageIndex + buffer.length) % buffer.length];
        }

        void add(int tick, double x, double y, double z, Vector3f span, Vector3f up, float speed) {
            Sample sample = buffer[next];
            sample.tick = tick;
            sample.run = run;
            sample.x = x;
            sample.y = y;
            sample.z = z;
            sample.sx = span.x;
            sample.sy = span.y;
            sample.sz = span.z;
            sample.ux = up.x;
            sample.uy = up.y;
            sample.uz = up.z;
            sample.speed = speed;
            next = (next + 1) % buffer.length;
            count = Math.min(count + 1, buffer.length);
        }

        void clear() {
            count = 0;
            emitting = false;
        }
    }

    static final class Sample {
        double x, y, z;
        float sx, sy, sz;
        float ux, uy, uz;
        float speed;
        int tick;
        int run;
    }
}
