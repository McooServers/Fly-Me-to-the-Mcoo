package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * BlockBench animation graph ported from ImmersiveAircraft 26.2 (GPL-3.0). Each animation owns one
 * animator per object UUID; expressions are evaluated through mXparser.
 */
public final class BBAnimation {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/bbmodel");

    public final String uuid;
    public final String name;
    public final String loop;
    public final float length;
    public final int snapping;
    public final Map<String, BBAnimator> animators = new HashMap<>();
    /**
     * Fallback index keyed by the authored animator {@code name}. BlockBench keeps animator
     * entries alive when an outliner object is re-created, so the stored UUID can differ from the
     * bone UUID while the name still identifies the target. UUID hits always win.
     */
    public final Map<String, BBAnimator> animatorsByName = new HashMap<>();
    public final int frameCount;

    public BBAnimation(JsonObject element) {
        this.uuid = element.getAsJsonPrimitive("uuid").getAsString();
        this.name = element.getAsJsonPrimitive("name").getAsString();
        this.loop = element.has("loop") && element.get("loop").isJsonPrimitive()
                ? element.get("loop").getAsString() : "";
        this.length = element.getAsJsonPrimitive("length").getAsFloat();
        this.snapping = element.getAsJsonPrimitive("snapping").getAsInt();

        this.frameCount = Math.max(1, (int) (length * snapping + 0.5f));

        if (element.has("anim_time_update") && element.get("anim_time_update").isJsonPrimitive()) {
            String value = element.get("anim_time_update").getAsString();
            if (!value.isBlank()) {
                LOGGER.warn("event=model.anim_time_update_unsupported animation={} value={} action=ignore",
                        this.name, value);
            }
        }

        if (element.has("animators")) {
            element.getAsJsonObject("animators").entrySet().forEach(entry -> {
                if (entry.getValue().getAsJsonObject().has("keyframes")) {
                    BBAnimator animator = new BBAnimator(entry.getValue().getAsJsonObject(), this);
                    this.animators.put(entry.getKey(), animator);
                    if (!animator.name.isEmpty()) {
                        // First authored entry wins; duplicate names in the CA models carry
                        // identical keyframes, and UUID lookups still reach the exact one.
                        this.animatorsByName.putIfAbsent(animator.name, animator);
                    }
                }
            });
        }
    }

    /** True when the authored loop mode holds the final frame instead of wrapping. */
    public boolean isLoopOnce() {
        return "once".equalsIgnoreCase(loop) || "hold".equalsIgnoreCase(loop);
    }

    public boolean hasAnimator(String objectUuid) {
        return animators.containsKey(objectUuid);
    }

    /**
     * Resolves the animator for a render object. The authored UUID is always authoritative.
     *
     * <p>Name fallback is legal only for bone render objects. BlockBench can retain a legacy
     * {@code type="bone"} animator whose name matches a child mesh after the bone was renamed
     * (Comanche: bone {@code DoorR}, mesh {@code door_r}). Replaying it on the mesh would rotate
     * the door a second time around the mesh's {@code origin=0} and throw it toward the nose, so
     * {@code BBModelRenderer} passes {@code false} for every mesh/cube. Exact-UUID bindings remain
     * available for genuine historical mesh exports.</p>
     */
    public BBAnimator findAnimator(String objectUuid, String objectName, boolean allowNameFallback) {
        BBAnimator animator = animators.get(objectUuid);
        if (animator == null && allowNameFallback && objectName != null && !objectName.isEmpty()) {
            animator = animatorsByName.get(objectName);
        }
        return animator;
    }

    /** Legacy two-argument form; only use where the caller is known to be a bone. */
    public BBAnimator findAnimator(String objectUuid, String objectName) {
        return findAnimator(objectUuid, objectName, true);
    }

    public Vector3f sample(String objectUuid, BBAnimator.Channel channel, float time) {
        return animators.get(objectUuid).sample(this, channel, time);
    }

    public int toFrameIndex(float value) {
        int frameIndex = (int) (value * snapping + 0.5f);
        return Math.floorMod(frameIndex, frameCount);
    }

    /** Human-readable loop mode used by tests and diagnostics. */
    public String loopMode() {
        return loop == null ? "" : loop.toLowerCase(Locale.ROOT);
    }
}
