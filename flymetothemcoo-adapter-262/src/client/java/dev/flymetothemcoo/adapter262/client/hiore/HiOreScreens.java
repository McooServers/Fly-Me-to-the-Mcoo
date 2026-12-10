package dev.flymetothemcoo.adapter262.client.hiore;

import dev.flymetothemcoo.adapter262.client.gui.VehicleGarageScreen;
import dev.flymetothemcoo.adapter262.client.gui.VehiclePreviewScreen;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/**
 * The only client class allowed to construct HiOre-backed screens.
 *
 * <p>It must only be loaded after {@link HiOreSupport#isAvailable()} returns true. Keeping the
 * HiOre-touching construction graph here prevents a client without HiOre from ever resolving
 * {@code dev.hiore.*} classes.</p>
 */
final class HiOreScreens {
    private HiOreScreens() {
    }

    static void openGarage(Minecraft client, GuiStatePayload state, int tab) {
        client.gui.setScreen(new VehicleGarageScreen(state, tab));
    }

    static boolean isGarageScreen(Screen screen) {
        return screen instanceof VehicleGarageScreen;
    }

    static void openPreview(Minecraft client, Identifier modelId, String title) {
        client.gui.setScreen(new VehiclePreviewScreen(modelId, title));
    }

    static void openDemoGarage(Minecraft client) {
        client.gui.setScreen(VehicleGarageScreen.demo());
    }
}