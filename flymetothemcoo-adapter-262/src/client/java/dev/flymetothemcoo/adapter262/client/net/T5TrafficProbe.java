package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in live traffic probe for T5 ({@code -Dflymetothemcoo.devHooks=true
 * -Dflymetothemcoo.t5probe=true}). Counts actual client-side control sends plus HUD/telemetry
 * receives over sliding 200-tick windows. Strictly inert unless enabled.
 */
public final class T5TrafficProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/t5probe");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.t5probe");
    private static final int WINDOW_TICKS = 200;

    private static int windowTicks;
    private static int inputSent;
    private static int hudReceived;
    private static int telemetryReceived;
    private static long windowStartNanos;

    private T5TrafficProbe() {
    }

    /** @return true only when the dev gate and the probe property are both enabled. */
    public static boolean enabled() {
        return ENABLED;
    }

    public static void onInputSent() {
        if (ENABLED) {
            inputSent++;
        }
    }

    public static void onHudReceived() {
        if (ENABLED) {
            hudReceived++;
        }
    }

    public static void onTelemetryReceived() {
        if (ENABLED) {
            telemetryReceived++;
        }
    }

    public static void tick(Minecraft client) {
        if (!ENABLED || client.player == null) {
            return;
        }
        if (windowTicks == 0) {
            windowStartNanos = System.nanoTime();
        }
        windowTicks++;
        if (windowTicks < WINDOW_TICKS) {
            return;
        }
        double seconds = Math.max(1.0E-6, (System.nanoTime() - windowStartNanos) / 1.0E9);
        if (inputSent + hudReceived + telemetryReceived > 0) {
            LOGGER.info(String.format(Locale.ROOT,
                    "[t5probe] windowTicks=%d seconds=%.2f inputSent=%d inputHz=%.2f "
                            + "hudReceived=%d hudHz=%.2f telemetryReceived=%d telemetryHz=%.2f riding=%s",
                    windowTicks, seconds, inputSent, inputSent / seconds,
                    hudReceived, hudReceived / seconds, telemetryReceived, telemetryReceived / seconds,
                    client.player.getVehicle() != null));
        }
        windowTicks = 0;
        inputSent = 0;
        hudReceived = 0;
        telemetryReceived = 0;
    }
}
