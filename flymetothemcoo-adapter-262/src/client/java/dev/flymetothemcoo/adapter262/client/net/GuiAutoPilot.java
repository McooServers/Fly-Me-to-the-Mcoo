package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.gui.VehicleGarageScreen;
import dev.flymetothemcoo.adapter262.client.hud.VehicleHudState;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GuiAutoPilot {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/autotest");
    private static final boolean CRAFT = DevHooks.flag("flymetothemcoo.autotest.craft");
    private static final boolean SUBMIT_ONLY = DevHooks.flag("flymetothemcoo.autotest.submit");
    private static final boolean REPAIR = DevHooks.flag("flymetothemcoo.autotest.repair");
    private static final boolean WIDGET = DevHooks.flag("flymetothemcoo.autotest.widgetclick");
    private static final boolean SUMMON = DevHooks.flag("flymetothemcoo.autotest.summon");
    private static final int HUD_CYCLE = DevHooks.intValue("flymetothemcoo.hud.cycle", 0);
    private static final VehicleHudState.Corner[] ORDER = {
            VehicleHudState.Corner.TOP_LEFT, VehicleHudState.Corner.TOP_RIGHT,
            VehicleHudState.Corner.BOTTOM_LEFT, VehicleHudState.Corner.BOTTOM_RIGHT};
    private static final String DEF = "flymetothemcoo:bamboo_hopper";

    private static int wait;
    private static int stage;
    private static int hudTick;
    private static int hudIndex;

    private GuiAutoPilot() {
    }

    public static void tick(Minecraft client) {
        if (client.player == null) {
            return;
        }
        if (CRAFT || SUBMIT_ONLY) {
            craftTick(client);
        } else if (REPAIR) {
            repairTick(client);
        } else if (WIDGET) {
            widgetTick(client);
        } else if (SUMMON) {
            summonTick(client);
        }
        if (HUD_CYCLE > 0 && client.player.getVehicle() != null) {
            hudTick++;
            if (hudTick % HUD_CYCLE == 0) {
                hudIndex = (hudIndex + 1) % ORDER.length;
                VehicleHudState.setCorner(ORDER[hudIndex]);
                LOGGER.info("[autotest] HUD corner -> {}", ORDER[hudIndex]);
            }
        }
    }

    private static void craftTick(Minecraft client) {
        wait++;
        switch (stage) {
            case 0 -> {
                if (client.player.experienceLevel >= 3 && wait > 40) {
                    ClientGuiState.send(VehicleProtocol.ACTION_RESEARCH, DEF, "", "");
                    LOGGER.info("[autotest] RESEARCH {} (level {})", DEF, client.player.experienceLevel);
                    stage = 1;
                    wait = 0;
                }
            }
            case 1 -> {
                if (wait > 40) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUBMIT, DEF, "", "minecraft:bamboo");
                    LOGGER.info("[autotest] SUBMIT minecraft:bamboo");
                    stage = SUBMIT_ONLY ? 99 : 2;
                    wait = 0;
                }
            }
            case 2 -> {
                if (wait > 40) {
                    ClientGuiState.send(VehicleProtocol.ACTION_SUBMIT, DEF, "", "minecraft:string");
                    LOGGER.info("[autotest] SUBMIT minecraft:string");
                    stage = 3;
                    wait = 0;
                }
            }
            case 3 -> {
                if (wait > 40) {
                    ClientGuiState.send(VehicleProtocol.ACTION_CRAFT, DEF, "", "");
                    LOGGER.info("[autotest] CRAFT {}", DEF);
                    stage = 4;
                    wait = 0;
                }
            }
            case 4 -> {
                if (wait > 40) {
                    GuiStatePayload state = ClientGuiState.latest();
                    if (state != null) {
                        client.gui.setScreen(new VehicleGarageScreen(state, 0));
                        LOGGER.info("[autotest] opened garage, instances={}", state.instances().size());
                    }
                    stage = 5;
                    wait = 0;
                }
            }
            default -> {
            }
        }
    }

    private static void widgetTick(Minecraft client) {
        wait++;
        switch (stage) {
            case 0 -> {
                if (wait > 40) {
                    ClientGuiState.setTab(1);
                    ClientGuiState.send(VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[autotest] OPEN(research) for widget-click test");
                    stage = 1;
                    wait = 0;
                }
            }
            case 1 -> {
                GuiStatePayload state = ClientGuiState.latest();
                if (state != null && wait > 10) {
                    client.gui.setScreen(new VehicleGarageScreen(state, 1));
                    LOGGER.info("[autotest] opened research garage for widget-click");
                    stage = 2;
                    wait = 0;
                }
            }
            case 2 -> {
                if (wait > 25) {
                    VehicleGarageScreen screen = VehicleGarageScreen.last();
                    String result = screen != null ? screen.clickButton(2) : "no-screen";
                    LOGGER.info("[autotest] widget activate button#2 (submit) -> {}", result);
                    stage = 3;
                    wait = 0;
                }
            }
            default -> {
            }
        }
    }

    private static void repairTick(Minecraft client) {
        wait++;
        switch (stage) {
            case 0 -> {
                if (wait > 40) {
                    ClientGuiState.send(VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[autotest] OPEN to fetch GuiState before repair");
                    stage = 1;
                    wait = 0;
                }
            }
            case 1 -> {
                GuiStatePayload state = ClientGuiState.latest();
                if (state != null) {
                    for (InstView inst : state.instances()) {
                        if (inst.health() < inst.maxHealth()) {
                            ClientGuiState.send(VehicleProtocol.ACTION_REPAIR, inst.defId(),
                                    inst.instanceId(), "");
                            LOGGER.info("[autotest] REPAIR {} health={}/{}", inst.defId(),
                                    inst.health(), inst.maxHealth());
                            stage = 2;
                            wait = 0;
                            break;
                        }
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void summonTick(Minecraft client) {
        wait++;
        switch (stage) {
            case 0 -> {
                if (wait > 40) {
                    ClientGuiState.send(VehicleProtocol.ACTION_OPEN, "", "", "");
                    LOGGER.info("[autotest] OPEN to fetch GuiState before summon");
                    stage = 1;
                    wait = 0;
                }
            }
            case 1 -> {
                GuiStatePayload state = ClientGuiState.latest();
                if (wait > 30 && state != null && !state.instances().isEmpty()) {
                    InstView inst = state.instances().get(0);
                    ClientGuiState.send(VehicleProtocol.ACTION_SUMMON, inst.defId(), inst.instanceId(), "");
                    LOGGER.info("[autotest] SUMMON {} ({})", inst.defId(), inst.instanceId());
                    stage = 2;
                    wait = 0;
                }
            }
            default -> {
            }
        }
    }
}