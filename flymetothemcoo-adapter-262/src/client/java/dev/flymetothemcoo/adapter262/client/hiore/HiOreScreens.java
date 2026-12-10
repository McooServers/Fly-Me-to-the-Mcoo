package dev.flymetothemcoo.adapter262.client.hiore;

import dev.flymetothemcoo.adapter262.client.gui.Phase4BVerificationProbe;
import dev.flymetothemcoo.adapter262.client.gui.VehicleGarageScreen;
import dev.flymetothemcoo.adapter262.client.gui.VehiclePreviewScreen;
import dev.flymetothemcoo.adapter262.client.net.ClientGuiState;
import dev.flymetothemcoo.adapter262.client.net.ClientHandshake;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.hiore.adapter262.HiOreScreenRegistry;
import dev.hiore.components.LiteralText;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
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

    static void updateGarage(Minecraft client, GuiStatePayload state) {
        if (client.gui.screen() instanceof VehicleGarageScreen garage) {
            garage.updateState(state);
        }
    }

    static boolean isGarageScreen(Screen screen) {
        return screen instanceof VehicleGarageScreen;
    }

    static void registerModSwitcher() {
        HiOreScreenRegistry.register(new HiOreScreenRegistry.Entry(
                "flymetothemcoo:garage",
                new LiteralText("Fly Me to the Mcoo"),
                null,
                "flymetothemcoo:textures/gui/icons/tab_warehouse.png",
                100,
                () -> HiOreSupport.isAvailable()
                        && Minecraft.getInstance().player != null
                        && (ClientHandshake.isOperational()
                        || HiOreSupport.isGarageScreen(Minecraft.getInstance().gui.screen())),
                () -> ClientGuiState.requestOpen(Minecraft.getInstance())));
    }

    static void registerVerificationProbes() {
        ClientTickEvents.END_CLIENT_TICK.register(Phase4BVerificationProbe::tick);
    }

    static void openPreview(Minecraft client, Identifier modelId, String title) {
        client.gui.setScreen(new VehiclePreviewScreen(modelId, title));
    }

    static void openDemoGarage(Minecraft client) {
        client.gui.setScreen(VehicleGarageScreen.demo());
    }
}