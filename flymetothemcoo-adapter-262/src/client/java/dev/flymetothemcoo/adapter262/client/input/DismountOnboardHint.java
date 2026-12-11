package dev.flymetothemcoo.adapter262.client.input;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Pure decision/building helper for the vanilla mount-onboarding overlay message.
 *
 * <p>Vanilla {@code ClientPacketListener#handleSetEntityPassengersPacket} always announces
 * {@code mount.onboard} with {@code options.keyShift}, which is wrong for managed proxies: they
 * block vanilla Shift-dismount and use the rebindable {@code key.flymetothemcoo.dismount}
 * mapping instead. The Mixin calls this helper with a managed-proxy flag so the actual key name
 * is resolved on the client thread while the decision logic itself stays unit-testable.</p>
 */
public final class DismountOnboardHint {
    /** Vanilla's overlay key emitted on every successful boarding. */
    public static final String VANILLA_KEY = "mount.onboard";
    /** Replacement shown while riding a managed (or proxy-tagged) vehicle. */
    public static final String REPLACEMENT_KEY = "flymetothemcoo.hint.dismount_onboard";

    private DismountOnboardHint() {
    }

    /** True only for vanilla's exact {@code mount.onboard} translatable component. */
    public static boolean isVanillaOnboardMessage(Component message) {
        return message != null
                && message.getContents() instanceof TranslatableContents contents
                && VANILLA_KEY.equals(contents.getKey());
    }

    /**
     * Returns {@code message} unchanged unless it is vanilla's onboard hint while the ridden
     * vehicle is a managed proxy; in that case a translated hint naming {@code dismountKey} is
     * returned. Vanilla horses, boats, minecarts and every other overlay message pass through.
     */
    public static Component replace(Component message, boolean managedProxy, Component dismountKey) {
        if (!managedProxy || !isVanillaOnboardMessage(message)) {
            return message;
        }
        return Component.translatable(REPLACEMENT_KEY, dismountKey);
    }
}