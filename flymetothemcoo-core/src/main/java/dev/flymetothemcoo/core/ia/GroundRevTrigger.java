package dev.flymetothemcoo.core.ia;

/**
 * Pure edge gate for the optional {@code Space} ground rev blip (P6-5 batch 11, issue 6).
 *
 * <p>{@code W} and {@code Space} are the same physical forward throttle; the blip is a purely
 * client-side one-shot that must never add thrust. It fires once on the rising edge while the
 * owner is seated in a GROUND vehicle whose pack declared a rev OGG, the asset hash is already
 * downloaded, and the per-pack cooldown has elapsed. An empty rev key (Jurassic Jeep) disables it
 * completely, and holding the key does not retrigger.</p>
 */
public final class GroundRevTrigger {
    private GroundRevTrigger() {
    }

    public static boolean shouldFire(boolean groundVehicle, boolean driverInSeat,
                                     boolean revConfigured, boolean assetReady,
                                     boolean keyDown, boolean keyWasDown, int cooldownTicks) {
        return groundVehicle && driverInSeat && revConfigured && assetReady
                && keyDown && !keyWasDown && cooldownTicks <= 0;
    }
}