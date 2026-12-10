package dev.flymetothemcoo.adapter262.client.render;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyModelRegistry.Binding;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in verification probe for T1 ({@code -Dflymetothemcoo.t1probe=true}). Strictly inert
 * unless the JVM property is enabled.
 */
public final class T1VerificationProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/t1probe");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.t1probe");
    private static final String OUT_DIR = System.getProperty("flymetothemcoo.t1probe.out", "");

    private static int settleTicks;
    private static boolean capturedTwo;
    private static int afterRemoveTicks;
    private static boolean capturedAfterRemove;

    private T1VerificationProbe() {
    }

    public static void tick(Minecraft client) {
        if (!ENABLED || client.player == null || client.level == null) {
            return;
        }
        Map<Integer, Binding> snapshot = ClientProxyStateRegistry.modelBindingsSnapshot();
        Set<String> distinctDefs = new HashSet<>();
        int presentEntities = 0;
        for (Map.Entry<Integer, Binding> entry : snapshot.entrySet()) {
            Entity entity = client.level.getEntity(entry.getKey());
            if (entity != null && !entity.isRemoved()) {
                presentEntities++;
                distinctDefs.add(entry.getValue().definitionId());
            }
        }

        if (!capturedTwo && presentEntities == 2 && distinctDefs.size() >= 2
                && client.player.getVehicle() == null && client.player.isSpectator()) {
            if (++settleTicks == 25) {
                capturedTwo = true;
                for (Map.Entry<Integer, Binding> entry : snapshot.entrySet()) {
                    Entity entity = client.level.getEntity(entry.getKey());
                    if (entity == null || entity.isRemoved()) {
                        continue;
                    }
                    Identifier modelId = ClientProxyStateRegistry.resolveModelId(entity).orElse(null);
                    BBModel model = modelId == null ? null : BBModelLoader.get(modelId);
                    LOGGER.info("[t1probe] BOUND entityId={} type={} def={} modelId={} objects={}",
                            entity.getId(),
                            entity.getType().toShortString(),
                            entry.getValue().definitionId(),
                            modelId,
                            model == null ? -1 : model.objects.size());
                }
                grab(client, "t1-two-air-models.png");
            }
        } else if (!capturedTwo) {
            settleTicks = 0;
        }

        if (capturedTwo && !capturedAfterRemove && snapshot.size() == 1 && presentEntities == 1) {
            if (++afterRemoveTicks == 15) {
                capturedAfterRemove = true;
                for (Map.Entry<Integer, Binding> entry : snapshot.entrySet()) {
                    Entity entity = client.level.getEntity(entry.getKey());
                    Identifier modelId = entity == null ? null
                            : ClientProxyStateRegistry.resolveModelId(entity).orElse(null);
                    LOGGER.info("[t1probe] AFTER_REMOVE remainingCount={} entityId={} def={} modelId={}",
                            snapshot.size(), entry.getKey(), entry.getValue().definitionId(), modelId);
                }
                grab(client, "t1-after-remove.png");
            }
        }
    }

    private static void grab(Minecraft client, String filename) {
        if (OUT_DIR == null || OUT_DIR.isBlank()) {
            return;
        }
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path out = Path.of(OUT_DIR, filename);
                Files.createDirectories(out.getParent());
                image.writeToFile(out);
                LOGGER.info("[t1probe] saved screenshot {}", out);
            } catch (Exception exception) {
                LOGGER.warn("[t1probe] screenshot failed {}", filename, exception);
            }
        });
    }
}
