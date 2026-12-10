package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dev-only probe for Wave 4B. Gated by
 * {@code -Dflymetothemcoo.devHooks=true -Dflymetothemcoo.phase4b.capture=true}; opens a rich local
 * demo garage from the title screen, captures the nine required screens and stops the client.
 */
public final class Phase4BVerificationProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/phase4b");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.phase4b.capture");
    private static final String[] NAMES = {
            "01_warehouse.png", "02_all_vehicles.png", "03_unlock_l2.png", "04_favorites.png",
            "05_maintenance.png", "06_stats.png", "07_settings.png", "08_about.png",
            "09_mod_switcher.png"};
    private static final int WAIT = 16;
    /** Frames to hold the current UI after scheduling a screenshot before changing it again. */
    private static final int SETTLE = 10;

    private static int stage;
    private static int wait;
    private static boolean started;
    private static Path outDir;

    private Phase4BVerificationProbe() {
    }

    public static void tick(Minecraft client) {
        if (!ENABLED) {
            return;
        }
        if (!started) {
            // Item components are only bound after the integrated server's data pack loads;
            // constructing ItemStacks on the title screen throws "Components not bound yet".
            if (client.player == null || client.level == null) {
                return;
            }
            outDir = resolveOutDir();
            client.gui.setScreen(VehicleGarageScreen.demo());
            started = true;
            wait = 40;
            LOGGER.info("[phase4b] demo garage opened, outDir={}", outDir);
            return;
        }
        VehicleGarageScreen screen = current(client);
        if (screen == null) {
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        switch (stage) {
            case 0 -> {
                capture(client, 0);
                advance(1, SETTLE);
            }
            case 1 -> {
                screen.openAllVehiclesForCapture();
                advance(2, WAIT);
            }
            case 2 -> {
                capture(client, 1);
                advance(3, SETTLE);
            }
            case 3 -> {
                screen.openUnlockForCapture(2);
                advance(4, WAIT);
            }
            case 4 -> {
                capture(client, 2);
                advance(5, SETTLE);
            }
            case 5 -> {
                screen.closeTopModalForCapture();
                advance(6, SETTLE);
            }
            case 6 -> {
                screen.closeTopModalForCapture();
                screen.openFavoritesForCapture();
                advance(7, WAIT);
            }
            case 7 -> {
                capture(client, 3);
                advance(8, SETTLE);
            }
            case 8 -> {
                screen.closeTopModalForCapture();
                screen.openMaintenanceForCapture();
                advance(9, WAIT);
            }
            case 9 -> {
                capture(client, 4);
                advance(10, SETTLE);
            }
            case 10 -> {
                screen.closeTopModalForCapture();
                screen.openStatsForCapture();
                advance(11, WAIT);
            }
            case 11 -> {
                capture(client, 5);
                advance(12, SETTLE);
            }
            case 12 -> {
                screen.closeTopModalForCapture();
                screen.selectTabForCapture(1);
                advance(13, WAIT);
            }
            case 13 -> {
                capture(client, 6);
                advance(14, SETTLE);
            }
            case 14 -> {
                screen.selectTabForCapture(2);
                advance(15, WAIT);
            }
            case 15 -> {
                capture(client, 7);
                advance(16, SETTLE);
            }
            case 16 -> {
                screen.selectTabForCapture(0);
                screen.openModSwitcherForCapture();
                advance(17, WAIT);
            }
            case 17 -> {
                capture(client, 8);
                advance(18, SETTLE);
            }
            case 18 -> {
                LOGGER.info("[phase4b] capture complete");
                client.stop();
            }
            default -> {
            }
        }
    }

    private static void advance(int nextStage, int ticks) {
        stage = nextStage;
        wait = ticks;
    }

    private static VehicleGarageScreen current(Minecraft client) {
        if (client.gui.screen() instanceof VehicleGarageScreen garage) {
            return garage;
        }
        return VehicleGarageScreen.last();
    }

    private static void capture(Minecraft client, int index) {
        if (outDir == null) {
            return;
        }
        String filename = NAMES[index];
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path out = outDir.resolve(filename);
                Files.createDirectories(out.getParent());
                image.writeToFile(out);
                LOGGER.info("[phase4b] saved screenshot {} ({} bytes)", out,
                        Files.size(out));
            } catch (Exception exception) {
                LOGGER.warn("[phase4b] screenshot {} failed", filename, exception);
            }
        });
    }

    private static Path resolveOutDir() {
        String raw = System.getProperty("flymetothemcoo.phase4b.out");
        if (raw != null && !raw.isBlank()) {
            return Path.of(raw).toAbsolutePath();
        }
        Path gameDir = FabricLoader.getInstance().getGameDir();
        Path repoRoot = gameDir;
        if (gameDir.getFileName() != null
                && "run".equals(gameDir.getFileName().toString())
                && gameDir.getParent() != null && gameDir.getParent().getParent() != null) {
            repoRoot = gameDir.getParent().getParent();
        }
        return repoRoot.resolve("docs").resolve("evidence")
                .resolve("phase4b-screenshots").toAbsolutePath();
    }
}