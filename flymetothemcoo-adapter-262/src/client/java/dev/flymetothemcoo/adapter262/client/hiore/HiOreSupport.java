package dev.flymetothemcoo.adapter262.client.hiore;

import dev.flymetothemcoo.adapter262.client.net.ClientGuiState;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * HiOre availability gate for the optional client GUI.
 *
 * <p>This class deliberately has no {@code dev.hiore.*} imports: it is safe to load on a client
 * without HiOre. Screen construction is delegated to {@link HiOreScreens}, which is only
 * class-loaded after {@link #isAvailable()} succeeds.</p>
 */
public final class HiOreSupport {
    /** Fabric mod id of the optional GUI dependency. */
    public static final String HIORE_MOD_ID = "hiore";
    /** Minimum HiOre release understood by the current GUI contract. */
    public static final String MINIMUM_VERSION = "26.52.60+26.2";

    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/hiore");
    private static final String MISSING_MESSAGE =
            "Fly Me to the Mcoo: the Garage and 3D preview GUI require the HiOre client mod "
                    + "(>= " + MINIMUM_VERSION + "). Install HiOre in your mods folder and restart. "
                    + "Driving, HUD and world vehicle rendering still work without it.";
    private static boolean missingNoticeShown;

    private HiOreSupport() {
    }

    /** @return true when HiOre is present on this client. */
    public static boolean isAvailable() {
        return FabricLoader.getInstance().isModLoaded(HIORE_MOD_ID);
    }

    /**
     * Shows the missing-HiOre chat notice.
     *
     * @param client current client
     * @param force when false the notice is shown at most once per session
     */
    public static void notifyMissing(Minecraft client, boolean force) {
        if (missingNoticeShown && !force) {
            return;
        }
        missingNoticeShown = true;
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal(MISSING_MESSAGE));
        }
        LOGGER.warn("HiOre {} is not installed; the Garage/3D preview GUI is unavailable.",
                MINIMUM_VERSION);
    }

    /**
     * Handles the client {@code /flymetothemcoo garage} command.
     *
     * @return 1 when the request was sent, 0 when HiOre is missing
     */
    public static int openGarageFromCommand(Minecraft client) {
        if (!isAvailable()) {
            notifyMissing(client, true);
            return 0;
        }
        ClientGuiState.requestOpen(client);
        return 1;
    }

    /**
     * Opens (or refreshes) the Garage screen. The caller must have already checked availability
     * where it matters; this method re-checks before touching HiOre-backed classes.
     */
    public static void openGarage(Minecraft client, GuiStatePayload state, int tab) {
        if (!isAvailable()) {
            return;
        }
        HiOreScreens.openGarage(client, state, tab);
    }

    /** Applies a fresh authoritative snapshot to the already-open Garage without rebuilding it. */
    public static void updateGarage(Minecraft client, GuiStatePayload state) {
        if (!isAvailable() || state == null) {
            return;
        }
        HiOreScreens.updateGarage(client, state);
    }

    /** Registers the cross-mod switcher entry when HiOre is present. */
    public static boolean registerModSwitcher() {
        if (!isAvailable()) {
            return false;
        }
        HiOreScreens.registerModSwitcher();
        return true;
    }

    /** Registers HiOre-only verification probes; a client without HiOre never loads them. */
    public static void registerVerificationProbes() {
        if (!isAvailable()) {
            return;
        }
        HiOreScreens.registerVerificationProbes();
    }

    /** @return true when the current screen is the HiOre-backed Garage screen. */
    public static boolean isGarageScreen(Screen screen) {
        return isAvailable() && HiOreScreens.isGarageScreen(screen);
    }

    /**
     * Handles the client {@code /flymetothemcoo preview} command.
     *
     * @return 1 when the preview was opened, 0 otherwise
     */
    public static int openPreview(Minecraft client, Identifier modelId, String title) {
        if (client.player == null || client.level == null) {
            return 0;
        }
        if (!isAvailable()) {
            notifyMissing(client, false);
            return 0;
        }
        HiOreScreens.openPreview(client, modelId, title);
        return 1;
    }

    /** @return true when the local demo Garage was opened. */
    public static boolean openDemoGarage(Minecraft client) {
        if (!isAvailable()) {
            notifyMissing(client, false);
            return false;
        }
        HiOreScreens.openDemoGarage(client);
        return true;
    }
}