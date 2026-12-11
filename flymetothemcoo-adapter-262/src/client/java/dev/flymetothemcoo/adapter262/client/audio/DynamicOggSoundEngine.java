package dev.flymetothemcoo.adapter262.client.audio;

import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns every live dynamic OGG instance and guarantees disconnect/reload cleanup.
 *
 * <p>All playback goes through {@code Minecraft.getSoundManager()} so vanilla handles channel
 * allocation, listener updates, the master volume slider and pause behaviour. No OpenAL thread is
 * created here and nothing is registered in a synced registry.</p>
 */
public final class DynamicOggSoundEngine {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/dynamic_audio");
    private static final Set<DynamicOggSoundInstance> ACTIVE =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private DynamicOggSoundEngine() {
    }

    public static DynamicOggSoundInstance playLoop(String sha256, double x, double y, double z,
                                                   float volume, float pitch,
                                                   int attenuationDistance) {
        return play(sha256, true, x, y, z, volume, pitch, attenuationDistance);
    }

    public static DynamicOggSoundInstance playOnce(String sha256, double x, double y, double z,
                                                   float volume, float pitch,
                                                   int attenuationDistance) {
        return play(sha256, false, x, y, z, volume, pitch, attenuationDistance);
    }

    private static DynamicOggSoundInstance play(String sha256, boolean loop, double x, double y,
                                                double z, float volume, float pitch,
                                                int attenuationDistance) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getSoundManager() == null) {
            return null;
        }
        byte[] bytes = ClientModelCache.soundBlob(sha256);
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        Identifier identifier = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "dynamic/" + (sha256 == null ? "unknown" : sha256.substring(0, 16)) + "/"
                        + SEQUENCE.incrementAndGet());
        DynamicOggSoundInstance instance = new DynamicOggSoundInstance(identifier, bytes, loop,
                x, y, z, volume, pitch, attenuationDistance);
        ACTIVE.add(instance);
        try {
            client.getSoundManager().play(instance);
            return instance;
        } catch (Throwable failure) {
            instance.stopInstance();
            ACTIVE.remove(instance);
            LOGGER.warn("event=audio.dynamic_play_failed sha256={} loop={} msg={}",
                    sha256, loop, failure.toString());
            return null;
        }
    }

    public static void tick(Minecraft client) {
        if (client == null || client.getSoundManager() == null) {
            stopAll(client);
            return;
        }
        Iterator<DynamicOggSoundInstance> iterator = ACTIVE.iterator();
        while (iterator.hasNext()) {
            DynamicOggSoundInstance instance = iterator.next();
            instance.tick();
            // One-shots auto-release once the streaming channel drains; keep them only briefly so
            // stopAll can still cancel them during a disconnect.
            if (!instance.isLoopingInstance() && instance.ageTicks() > 4
                    && !client.getSoundManager().isActive(instance)) {
                instance.stopInstance();
                iterator.remove();
            }
        }
    }

    public static void stop(DynamicOggSoundInstance instance) {
        if (instance == null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getSoundManager() != null) {
            client.getSoundManager().stop(instance);
        }
        instance.stopInstance();
        ACTIVE.remove(instance);
    }

    public static void stopAll(Minecraft client) {
        if (client != null && client.getSoundManager() != null) {
            for (DynamicOggSoundInstance instance : ACTIVE) {
                client.getSoundManager().stop(instance);
                instance.stopInstance();
            }
        } else {
            for (DynamicOggSoundInstance instance : ACTIVE) {
                instance.stopInstance();
            }
        }
        ACTIVE.clear();
    }

    public static int activeCount() {
        return ACTIVE.size();
    }
}