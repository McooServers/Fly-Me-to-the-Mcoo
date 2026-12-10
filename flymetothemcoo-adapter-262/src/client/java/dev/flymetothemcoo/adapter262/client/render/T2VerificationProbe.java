package dev.flymetothemcoo.adapter262.client.render;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in screenshot & state verification probe for T2 ({@code -Dflymetothemcoo.t2probe=true}).
 * Strictly inert unless enabled. Captures screenshots when {@code <outDir>/capture.req} appears.
 */
public final class T2VerificationProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/t2probe");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.t2probe");
    private static final String OUT_DIR = System.getProperty("flymetothemcoo.t2probe.out", "");

    private T2VerificationProbe() {
    }

    public static void tick(Minecraft client) {
        if (!ENABLED || OUT_DIR == null || OUT_DIR.isBlank()
                || client.player == null || client.level == null) {
            return;
        }
        Path req = Path.of(OUT_DIR, "capture.req");
        if (!Files.isRegularFile(req)) {
            return;
        }
        try {
            String filename = Files.readString(req).trim();
            Files.deleteIfExists(req);
            if (filename.isBlank() || filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
                return;
            }
            LOGGER.info("[t2probe] state bindings={} cachedModels={} cachedTextures={} riding={}",
                    ClientProxyStateRegistry.boundModelCount(),
                    ClientModelCache.modelCount(),
                    ClientModelCache.textureCount(),
                    client.player.getVehicle() != null);
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
                try (image) {
                    Path out = Path.of(OUT_DIR, filename);
                    Files.createDirectories(out.getParent());
                    image.writeToFile(out);
                    LOGGER.info("[t2probe] saved screenshot {}", out);
                } catch (Exception exception) {
                    LOGGER.warn("[t2probe] screenshot failed {}", filename, exception);
                }
            });
        } catch (Exception exception) {
            LOGGER.warn("[t2probe] capture request failed", exception);
        }
    }
}
