package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dev-only Phase 4A live verification driver. It sends real {@code GuiRequestPayload} packets in
 * sequence and orchestrates inventory/XP/teleport setup through player commands (the test player
 * is OP level 4 on the dedicated server). Never active unless
 * {@code -Dflymetothemcoo.devHooks=true -Dflymetothemcoo.autotest.phase4a=true}.
 */
public final class Phase4AAutopilot {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/phase4a");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.autotest.phase4a");
    private static final String TAG_DEF = "p4tag:tag_plane";
    private static final String VANILLA_DEF = "flymetothemcoo:bamboo_hopper";
    private static final String VANILLA_SHORT = "bamboo_hopper";
    private static final int WAIT = 40;

    private static int stage;
    private static int wait;
    private static boolean done;

    private Phase4AAutopilot() {
    }

    public static void tick(Minecraft client) {
        if (!ENABLED || done || client.player == null || client.player.connection == null) {
            return;
        }
        wait++;
        switch (stage) {
            case 0 -> {
                if (wait > 80) {
                    ClientGuiState.send(VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[phase4a] OPEN initial");
                    next();
                }
            }
            case 1 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_RESEARCH, TAG_DEF, "", "");
                    LOGGER.info("[phase4a] RESEARCH without XP (expect INSUFFICIENT_XP)");
                    next();
                }
            }
            case 2 -> {
                if (wait > WAIT) {
                    command(client, "experience add @s 5 levels");
                    command(client, "give @s minecraft:bamboo 8");
                    ClientGuiState.send(VehicleProtocol.ACTION_RESEARCH, TAG_DEF, "", "");
                    LOGGER.info("[phase4a] RESEARCH with 5 levels (expect OK)");
                    next();
                }
            }
            case 3 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUBMIT_MATERIALS, TAG_DEF, "", "");
                    LOGGER.info("[phase4a] SUBMIT with bamboo only (expect MATERIALS_MISSING), "
                            + "bamboo={}", count(client.player, "minecraft:bamboo"));
                    next();
                }
            }
            case 4 -> {
                if (wait > WAIT) {
                    LOGGER.info("[phase4a] after failed submit bamboo={} (must stay 8)",
                            count(client.player, "minecraft:bamboo"));
                    command(client, "give @s minecraft:oak_planks 8");
                    ClientGuiState.send(VehicleProtocol.ACTION_SUBMIT_MATERIALS, TAG_DEF, "", "");
                    LOGGER.info("[phase4a] SUBMIT bamboo+planks (expect OK)");
                    next();
                }
            }
            case 5 -> {
                if (wait > WAIT) {
                    LOGGER.info("[phase4a] after atomic submit bamboo={} planks={}",
                            count(client.player, "minecraft:bamboo"),
                            count(client.player, "minecraft:oak_planks"));
                    ClientGuiState.send(VehicleProtocol.ACTION_CRAFT, TAG_DEF, "", "");
                    LOGGER.info("[phase4a] CRAFT (expect OK, STORED)");
                    next();
                }
            }
            case 6 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[phase4a] OPEN refresh after craft");
                    next();
                }
            }
            case 7 -> {
                if (wait > WAIT) {
                    command(client, "give @s minecraft:charcoal 2");
                    command(client, "tp @s ~ ~4 ~");
                    LOGGER.info("[phase4a] teleport up for AIRBORNE summon check");
                    next();
                }
            }
            case 8 -> {
                if (wait > 3) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUMMON, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] SUMMON in air onGround={} (expect AIRBORNE)",
                            client.player.onGround());
                    next();
                }
            }
            case 9 -> {
                if (wait > 60 && client.player.onGround()) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUMMON, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] SUMMON on ground (expect OK)");
                    next();
                } else if (wait > 240) {
                    LOGGER.error("[phase4a] player never landed, aborting");
                    done = true;
                }
            }
            case 10 -> {
                // The dev proxy commands are injected over RCON by test2_inject.py after the
                // ground-summon marker, because 26.2 does not expose mod command nodes to
                // connected clients (tracked as a separate command-tree issue).
                if (wait > 240) {
                    ClientGuiState.send(VehicleProtocol.ACTION_REFUEL, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] REFUEL with #minecraft:coals charcoal (expect OK)");
                    next();
                }
            }
            case 11 -> {
                if (wait > WAIT) {
                    command(client, "give @s minecraft:spruce_planks 4");
                    ClientGuiState.send(VehicleProtocol.ACTION_REPAIR, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] REPAIR with #minecraft:planks (expect OK)");
                    next();
                }
            }
            case 12 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_STORE, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] STORE tag plane (expect OK)");
                    next();
                }
            }
            case 13 -> {
                // The vanilla instance is granted by test2_inject.py over RCON; this client
                // only opens the refresh so it can resolve the new instance id.
                if (wait > 100) {
                    ClientGuiState.send(VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[phase4a] OPEN refresh after RCON admin give");
                    next();
                }
            }
            case 14 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUMMON, VANILLA_DEF,
                            instanceId(client, VANILLA_DEF), "");
                    LOGGER.info("[phase4a] SUMMON vanilla (tag plane stored)");
                    next();
                }
            }
            case 15 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_STORE, VANILLA_DEF,
                            instanceId(client, VANILLA_DEF), "");
                    LOGGER.info("[phase4a] STORE vanilla (dismount before grounded tag summon)");
                    next();
                }
            }
            case 16 -> {
                if (wait > 60 && client.player.onGround()) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUMMON, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] SUMMON tag plane while grounded (expect OK)");
                    next();
                } else if (wait > 240) {
                    LOGGER.error("[phase4a] player never landed after store, aborting");
                    done = true;
                }
            }
            case 17 -> {
                if (wait > WAIT) {
                    ClientGuiState.send(VehicleProtocol.ACTION_STORE, TAG_DEF,
                            instanceId(client, TAG_DEF), "");
                    LOGGER.info("[phase4a] STORE tag plane (expect OK)");
                    next();
                }
            }
            case 18 -> {
                if (wait > WAIT) {
                    for (int i = 0; i < 10; i++) {
                        ClientGuiState.sendRaw("burst-" + i, VehicleProtocol.ACTION_OPEN,
                                "", "", "");
                    }
                    LOGGER.info("[phase4a] RATE burst 10x OPEN (expect 8 OK + 2 RATE_LIMITED)");
                    next();
                }
            }
            case 19 -> {
                if (wait > WAIT) {
                    ClientGuiState.sendRaw("phase4a-replay", VehicleProtocol.ACTION_OPEN, "", "", "");
                    ClientGuiState.sendRaw("phase4a-replay", VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[phase4a] REPLAY same requestId (expect OK then REPLAY_REJECTED)");
                    next();
                }
            }
            case 20 -> {
                if (wait > 20) {
                    ClientGuiState.sendRaw("phase4a-invalid-neg", -1, "", "", "");
                    ClientGuiState.sendRaw("phase4a-invalid-ten", 10, "", "", "");
                    LOGGER.info("[phase4a] INVALID actions -1 and 10 (expect INVALID_REQUEST)");
                    done = true;
                    LOGGER.info("[phase4a] COMPLETE");
                }
            }
            default -> {
            }
        }
    }

    private static void next() {
        stage++;
        wait = 0;
    }

    private static void command(Minecraft client, String command) {
        LocalPlayer player = client.player;
        if (player != null) {
            player.connection.sendCommand(command);
            LOGGER.info("[phase4a] command /{}", command);
        }
    }

    private static String instanceId(Minecraft client, String definitionId) {
        GuiStatePayload state = ClientGuiState.latest();
        if (state != null) {
            for (InstView instance : state.instances()) {
                if (definitionId.equals(instance.defId())
                        && !"ACTIVE".equals(instance.state())
                        && !"ACTIVE_DISABLED".equals(instance.state())) {
                    return instance.instanceId();
                }
            }
            for (InstView instance : state.instances()) {
                if (definitionId.equals(instance.defId())) {
                    return instance.instanceId();
                }
            }
        }
        return "";
    }

    private static int count(LocalPlayer player, String itemId) {
        Identifier target = Identifier.tryParse(itemId);
        if (target == null) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && target.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                total += stack.getCount();
            }
        }
        return total;
    }
}