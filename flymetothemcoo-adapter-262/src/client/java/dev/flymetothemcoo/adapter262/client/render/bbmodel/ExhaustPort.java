package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.api.EngineStatus;
import dev.flymetothemcoo.api.EngineStatus.Vector;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Fixed outlets in model space. Never inherit animated flame length or LOD mesh scaling. */
public record ExhaustPort(String id, EngineStatus.Type type, Vector position, Vector axis,
                          float rx, float ry, float threshold) {
    private static Vector readVector(JsonObject o, String key) {
        var a = o.getAsJsonArray(key);
        if (a.size() != 3) throw new IllegalArgumentException(key);
        var v = new Vector(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
        if (!(Math.abs(v.x()) <= 256 && Math.abs(v.y()) <= 256 && Math.abs(v.z()) <= 256)) {
            throw new IllegalArgumentException(key);
        }
        return v;
    }

    static List<ExhaustPort> read(JsonObject model) {
        if (!model.has("meta") || !model.get("meta").isJsonObject()) return List.of();
        var raw = model.getAsJsonObject("meta").get("fly_exhausts");
        if (raw == null || !raw.isJsonArray() || raw.getAsJsonArray().size() > 16) return List.of();
        var ports = new ArrayList<ExhaustPort>();
        var ids = new HashSet<String>();
        for (var element : raw.getAsJsonArray()) {
            try {
                var o = element.getAsJsonObject();
                String id = o.get("id").getAsString();
                var type = o.has("type") ? EngineStatus.Type.valueOf(o.get("type").getAsString())
                        : EngineStatus.Type.JET;
                var pos = readVector(o, "position");
                var axis = readVector(o, "direction");
                var radii = o.getAsJsonArray("radii");
                float x = radii.get(0).getAsFloat(), y = radii.get(1).getAsFloat();
                float t = o.has("threshold") ? o.get("threshold").getAsFloat() : .55f;
                if (radii.size() != 2 || !(x > 0 && x <= 16 && y > 0 && y <= 16 && t >= 0 && t < 1)
                        || local(axis).lengthSquared() < 1e-8f || id.isBlank() || id.length() > 64 || !ids.add(id)) continue;
                ports.add(new ExhaustPort(id, type, pos, axis, x, y, t));
            } catch (RuntimeException ignored) {
                // Malformed optional outlets must not invalidate the entire model.
            }
        }
        return List.copyOf(ports);
    }

    public float intensity(ClientProxyState state) {
        return type == EngineStatus.Type.AFTERBURNING_JET && state.afterburner
                ? Math.clamp((state.enginePower - threshold) / (1 - threshold), 0f, 1f) : 0f;
    }

    private static Vector3f local(Vector p) { return new Vector3f((float)p.x(), (float)p.y(), (float)p.z()); }
    private static Vector vector(Vector3f p) { return new Vector(p.x, p.y, p.z); }

    public static EngineStatus snapshot(ClientProxyState s, List<ExhaustPort> ports, float tick) {
        var pose = new Quaternionf().rotationYXZ((float)Math.toRadians(-s.yaw(tick)),
                (float)Math.toRadians(s.pitch(tick)), (float)Math.toRadians(s.roll(tick)));
        var render = s.modelRender;
        var offset = pose.transform(new Vector3f(render.originX(), render.originY(), render.originZ()));
        pose.rotateY((float)Math.toRadians(render.yawOffset()));
        float scale = s.config.modelScale();
        double x = s.posX(tick) + offset.x, y = s.posY(tick) + offset.y + s.visualSuspensionOffset(tick);
        double z = s.posZ(tick) + offset.z;
        var result = new ArrayList<EngineStatus.Nozzle>(ports.size());
        for (var p : ports) {
            var center = pose.transform(local(p.position).mul(scale));
            var direction = local(p.axis).normalize();
            var up = Math.abs(direction.y) > .999f ? new Vector3f(0,0,1) : new Vector3f(0,1,0);
            var right = new Vector3f(direction).cross(up).normalize();
            up.set(right).cross(direction).normalize();
            result.add(new EngineStatus.Nozzle(p.id, p.type, p.position,
                    new Vector(x + center.x, y + center.y, z + center.z), vector(pose.transform(direction)),
                    vector(pose.transform(right)), vector(pose.transform(up)), p.rx * scale, p.ry * scale,
                    s.afterburner && p.type == EngineStatus.Type.AFTERBURNING_JET, p.intensity(s)));
        }
        return new EngineStatus(s.config.instanceId(), s.config.definitionId(), s.enginePower,
                s.engineTarget, s.afterburner, result);
    }
}
