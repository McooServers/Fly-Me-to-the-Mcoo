package dev.flymetothemcoo.adapter262.client.state;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Replaces the Happy Ghast harness mount/dismount cues with the vanilla horse saddle sound.
 *
 * <p>The original {@code HARNESS_GOGGLES_DOWN}/{@code HARNESS_GOGGLES_UP} packets are suppressed
 * at the server-side HappyGhast source (see {@code HappyGhastSoundMixin}); this controller plays
 * the vanilla saddle cue once per actual mount/dismount transition.</p>
 */
final class VehicleMountSoundController {
    private static final float MOUNT_PITCH = 1.0f;
    private static final float DISMOUNT_PITCH = 0.85f;
    private static final float VOLUME = 0.7f;

    private static int lastVehicleId = -1;
    private static boolean lastVehicleManaged;

    private VehicleMountSoundController() {
    }

    static void tick(Minecraft client) {
        if (client.player == null || client.level == null) {
            reset();
            return;
        }
        Entity vehicle = client.player.getVehicle();
        int vehicleId = vehicle == null ? -1 : vehicle.getId();
        boolean managed = vehicle != null && ClientProxyStateRegistry.isManagedProxy(vehicle);
        if (vehicleId == lastVehicleId) {
            // Handle the first-summon race where SetPassengers arrives a tick before ProxyConfig.
            if (managed && !lastVehicleManaged) {
                lastVehicleManaged = true;
                play(client, vehicle.position(), MOUNT_PITCH);
            }
            return;
        }
        if (lastVehicleManaged) {
            play(client, client.player.position(), DISMOUNT_PITCH);
        }
        if (managed) {
            play(client, vehicle.position(), MOUNT_PITCH);
        }
        lastVehicleId = vehicleId;
        lastVehicleManaged = managed;
    }

    static void reset() {
        lastVehicleId = -1;
        lastVehicleManaged = false;
    }

    private static void play(Minecraft client, Vec3 position, float pitch) {
        client.level.playLocalSound(position.x, position.y, position.z,
                SoundEvents.HORSE_SADDLE.value(), SoundSource.NEUTRAL, VOLUME, pitch, false);
    }
}