package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.adapter262.client.audio.DynamicOggSoundEngine;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener;
import net.minecraft.client.Minecraft;

/**
 * Stops every dynamic stream before a client resource reload replaces texture/sound resources.
 * Sessions are recreated on the next tick with the refreshed cache, so no channel or buffer leaks
 * across `F3+T`.
 */
public final class ClientAudioReloadListener extends SimpleReloadListener<Void> {
    @Override
    protected Void prepare(SharedState state) {
        return null;
    }

    @Override
    protected void apply(Void prepared, SharedState state) {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            VehicleEngineSoundController.stopAll(client);
            DynamicOggSoundEngine.stopAll(client);
        }
    }
}