package dev.flymetothemcoo.adapter262.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.flymetothemcoo.adapter262.client.input.VehicleKeyBindings;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
abstract class PilotKeyDispatchMixin {
    @Shadow
    private static void forAllKeyMappings(InputConstants.Key key, Consumer<KeyMapping> action) {
        throw new AssertionError();
    }

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void flymetothemcoo$pilotClick(InputConstants.Key key, CallbackInfo callback) {
        var pilotKeys = VehicleKeyBindings.priorityKeys(key);
        if (!pilotKeys.isEmpty()) {
            forAllKeyMappings(key, mapping -> {
                if (pilotKeys.contains(mapping)) {
                    KeyMappingClickCountAccessor clicks = (KeyMappingClickCountAccessor) mapping;
                    clicks.flymetothemcoo$clickCount(clicks.flymetothemcoo$clickCount() + 1);
                }
            });
            callback.cancel();
        }
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void flymetothemcoo$pilotPress(InputConstants.Key key, boolean down, CallbackInfo callback) {
        if (!down) {
            return;
        }
        var pilotKeys = VehicleKeyBindings.priorityKeys(key);
        if (!pilotKeys.isEmpty()) {
            forAllKeyMappings(key, mapping -> mapping.setDown(pilotKeys.contains(mapping)));
            callback.cancel();
        }
    }
}
