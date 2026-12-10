package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.client.hiore.HiOreSupport;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiRequestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ClientGuiState {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/gui");
    private static volatile GuiStatePayload latest;
    private static volatile boolean pendingOpen;
    private static volatile int tab;
    private static volatile String search = "";
    private static int counter;

    private ClientGuiState() {
    }

    public static void register() {
        ClientModelCache.init();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(() -> ClientModelCache.onJoin(client)));
        ClientTickEvents.END_CLIENT_TICK.register(ClientModelCache::tick);
        ClientPlayNetworking.registerGlobalReceiver(GuiStatePayload.TYPE,
                (payload, context) -> context.client().execute(() -> onState(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(ManifestPayload.TYPE,
                (payload, context) -> context.client().execute(() -> ClientModelCache.accept(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(ModelDataPayload.TYPE,
                (payload, context) -> context.client().execute(() -> ClientModelCache.acceptModel(context.client(), payload)));
    }

    public static boolean requestOpen(Minecraft client) {
        if (!HiOreSupport.isAvailable()) {
            HiOreSupport.notifyMissing(client, false);
            return false;
        }
        pendingOpen = true;
        send(VehicleProtocol.ACTION_OPEN, "", "", "");
        return true;
    }

    public static void send(int action, String defId, String instanceId, String itemId) {
        if (!ClientPlayNetworking.canSend(GuiRequestPayload.TYPE)) {
            return;
        }
        ClientPlayNetworking.send(new GuiRequestPayload(counter++, action,
                defId == null ? "" : defId, instanceId == null ? "" : instanceId,
                itemId == null ? "" : itemId));
    }

    private static void onState(Minecraft client, GuiStatePayload payload) {
        latest = payload;
        if (payload.message() != null && !payload.message().isEmpty()) {
            LOGGER.info("[gui] {}", payload.message());
        }
        boolean garageOpen = HiOreSupport.isGarageScreen(client.gui.screen());
        if (pendingOpen || garageOpen) {
            pendingOpen = false;
            HiOreSupport.openGarage(client, latest, tab);
        }
    }

    public static GuiStatePayload latest() {
        return latest;
    }

    public static int tab() {
        return tab;
    }

    public static void setTab(int next) {
        tab = next;
    }

    public static String search() {
        return search;
    }

    public static void setSearch(String next) {
        search = next == null ? "" : next;
    }
}