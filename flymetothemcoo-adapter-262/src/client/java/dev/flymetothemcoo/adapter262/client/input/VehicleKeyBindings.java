package dev.flymetothemcoo.adapter262.client.input;

import dev.flymetothemcoo.adapter262.client.net.ClientGuiState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Single registry for every FlyMe client key binding, sharing the
 * {@code key.category.flymetothemcoo.controls} category so options stay grouped.
 */
public final class VehicleKeyBindings {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "controls"));

    public static final KeyMapping OPEN_GARAGE_KEY = register("open_garage", GLFW.GLFW_KEY_V);
    public static final KeyMapping THROTTLE_UP_KEY = register("throttle_up", GLFW.GLFW_KEY_SPACE);
    public static final KeyMapping THROTTLE_DOWN_KEY = register("throttle_down",
            GLFW.GLFW_KEY_LEFT_SHIFT);
    public static final KeyMapping DISMOUNT_KEY = register("dismount", GLFW.GLFW_KEY_R);
    public static final KeyMapping MOUSE_CONTROL_KEY = register("mouse_control", GLFW.GLFW_KEY_M);
    public static final KeyMapping FREE_LOOK_KEY = register("free_look", GLFW.GLFW_KEY_LEFT_ALT);

    private VehicleKeyBindings() {
    }

    /** Class-load hook: forces registration during client initialization. */
    public static void init() {
    }

    public static void tick(Minecraft client) {
        boolean accepts = client.gui.screen() == null && client.isWindowActive();
        while (OPEN_GARAGE_KEY.consumeClick()) {
            if (!accepts || client.player == null) {
                continue;
            }
            ClientGuiState.requestOpen(client);
        }
    }

    private static KeyMapping register(String name, int defaultKey) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.flymetothemcoo." + name,
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                defaultKey,
                CATEGORY));
    }
}