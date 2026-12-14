package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import java.util.EnumMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.joml.Vector3f;

/**
 * Per-object keyframe sets ported from ImmersiveAircraft 26.2 (GPL-3.0). A frame lookup table keeps
 * the per-tick sample O(1) for the small keyframe counts used by vehicle models.
 */
public final class BBAnimator {
    private final Map<Channel, List<BBKeyframe>> frames = new EnumMap<>(Channel.class);
    private final Map<Channel, int[]> frameLookup = new EnumMap<>(Channel.class);
    /** Authored animator name; matches the outliner bone/mesh name when its UUID drifted. */
    public final String name;
    /**
     * BlockBench animator target type ({@code bone} or {@code mesh}); defaults to {@code bone}.
     * Name fallback is only legal for bone animators and bone render objects.
     */
    public final String type;

    public BBAnimator(JsonObject element, BBAnimation animation) {
        this.name = element.has("name")
                ? element.getAsJsonPrimitive("name").getAsString() : "";
        this.type = element.has("type")
                ? element.getAsJsonPrimitive("type").getAsString().toLowerCase(Locale.ROOT)
                : "bone";
        element.getAsJsonArray("keyframes").forEach(entry -> {
            BBKeyframe frame = new BBKeyframe(entry.getAsJsonObject());
            frames.computeIfAbsent(frame.channel, key -> new LinkedList<>()).add(frame);
        });

        for (Channel channel : Channel.values()) {
            List<BBKeyframe> keyframes = frames.computeIfAbsent(channel, key -> new LinkedList<>());
            int[] lookup = new int[animation.frameCount];
            frameLookup.put(channel, lookup);
            keyframes.sort((first, second) -> Float.compare(first.time, second.time));
            if (keyframes.isEmpty()) {
                continue;
            }

            int lastLookupIndex = 0;
            int frameIndex = 0;
            for (BBKeyframe keyframe : keyframes) {
                int lookupIndex = animation.toFrameIndex(keyframe.time);
                for (int index = lastLookupIndex; index < lookupIndex; index++) {
                    lookup[index] = frameIndex;
                }
                lastLookupIndex = lookupIndex;
                frameIndex++;
            }
        }
    }

    public Vector3f sample(BBAnimation animation, Channel channel, float time) {
        List<BBKeyframe> keyframes = frames.get(channel);
        if (keyframes.isEmpty()) {
            return channel == Channel.SCALE ? new Vector3f(1f, 1f, 1f) : new Vector3f();
        }
        if (keyframes.size() == 1) {
            return keyframes.get(0).evaluate();
        }

        float localTime;
        if (animation.length == 0f) {
            localTime = 0f;
        } else if (animation.isLoopOnce()) {
            float clamped = Math.max(0f, time);
            if (clamped >= animation.length) {
                // "once"/"hold" keeps the final authored pose instead of wrapping to frame 0.
                return keyframes.get(keyframes.size() - 1).evaluate();
            }
            localTime = clamped;
        } else {
            localTime = time % animation.length;
        }
        int frameIndex = animation.toFrameIndex(localTime);
        int index = frameLookup.get(channel)[frameIndex];
        BBKeyframe first = keyframes.get(index);
        BBKeyframe second = keyframes.get((index + 1) % keyframes.size());
        if (first.time == second.time) {
            return first.evaluate();
        }

        float delta = (localTime - first.time) / (second.time - first.time);
        Vector3f firstVector = first.evaluate().mul(1f - delta);
        Vector3f secondVector = second.evaluate().mul(delta);
        return firstVector.add(secondVector);
    }

    public enum Channel {
        POSITION,
        ROTATION,
        SCALE
    }
}