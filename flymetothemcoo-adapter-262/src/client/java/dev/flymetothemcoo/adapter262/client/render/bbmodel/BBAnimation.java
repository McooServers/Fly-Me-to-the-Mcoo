package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import org.joml.Vector3f;

/**
 * BlockBench animation graph ported from ImmersiveAircraft 26.2 (GPL-3.0). Each animation owns one
 * animator per object UUID; expressions are evaluated through mXparser.
 */
public final class BBAnimation {
    public final String uuid;
    public final String name;
    public final String loop;
    public final float length;
    public final int snapping;
    public final Map<String, BBAnimator> animators = new HashMap<>();
    public final int frameCount;

    public BBAnimation(JsonObject element) {
        this.uuid = element.getAsJsonPrimitive("uuid").getAsString();
        this.name = element.getAsJsonPrimitive("name").getAsString();
        this.loop = element.getAsJsonPrimitive("loop").getAsString();
        this.length = element.getAsJsonPrimitive("length").getAsFloat();
        this.snapping = element.getAsJsonPrimitive("snapping").getAsInt();

        this.frameCount = Math.max(1, (int) (length * snapping + 0.5f));

        if (element.has("animators")) {
            element.getAsJsonObject("animators").entrySet().forEach(entry -> {
                if (entry.getValue().getAsJsonObject().has("keyframes")) {
                    BBAnimator animator = new BBAnimator(entry.getValue().getAsJsonObject(), this);
                    this.animators.put(entry.getKey(), animator);
                }
            });
        }
    }

    public boolean hasAnimator(String objectUuid) {
        return animators.containsKey(objectUuid);
    }

    public Vector3f sample(String objectUuid, BBAnimator.Channel channel, float time) {
        return animators.get(objectUuid).sample(this, channel, time);
    }

    public int toFrameIndex(float value) {
        int frameIndex = (int) (value * snapping + 0.5f);
        return Math.floorMod(frameIndex, frameCount);
    }
}