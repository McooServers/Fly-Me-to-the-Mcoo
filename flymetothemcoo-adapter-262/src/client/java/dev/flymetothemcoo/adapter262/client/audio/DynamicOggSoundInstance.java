package dev.flymetothemcoo.adapter262.client.audio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.LoopingAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.util.valueproviders.ConstantFloat;

/**
 * Client-only in-memory OGG sound instance.
 *
 * <p>It overrides the Fabric {@link FabricSoundInstance#getAudioStream} hook, so the vanilla
 * OpenAL engine performs all 3D spatialisation, category volume, pause/resume and distance
 * attenuation while the bytes never touch {@code BuiltInRegistries.SOUND_EVENT} or
 * {@code sounds.json}. The sound is marked streaming so the Fabric redirect (which only covers
 * {@code SoundBufferLibrary.getStream}) is used instead of the static buffer path.</p>
 */
public final class DynamicOggSoundInstance extends AbstractSoundInstance
        implements TickableSoundInstance {
    private final byte[] ogg;
    private final Sound customSound;
    private final WeighedSoundEvents resolved;
    private boolean stopped;
    private int ageTicks;

    public DynamicOggSoundInstance(Identifier identifier, byte[] ogg, boolean looping,
                                   double x, double y, double z, float volume, float pitch,
                                   int attenuationDistance) {
        super(identifier, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.ogg = ogg;
        this.looping = looping;
        this.x = x;
        this.y = y;
        this.z = z;
        this.volume = sanitizeVolume(volume);
        this.pitch = sanitizePitch(pitch);
        this.attenuation = Attenuation.LINEAR;
        this.relative = false;
        this.customSound = new Sound(identifier, ConstantFloat.of(1f), ConstantFloat.of(1f), 1,
                Sound.Type.FILE, true, false,
                Math.max(1, attenuationDistance));
        this.sound = this.customSound;
        this.resolved = new WeighedSoundEvents(identifier, null);
        this.resolved.addSound(this.customSound);
    }

    @Override
    public Sound getSound() {
        return customSound;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager soundManager) {
        this.sound = customSound;
        return resolved;
    }

    @Override
    public boolean isLooping() {
        return looping;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id,
                                                         boolean repeatInstantly) {
        return CompletableFuture.supplyAsync(() -> openStream(looping || repeatInstantly),
                Util.nonCriticalIoPool());
    }

    private AudioStream openStream(boolean loop) {
        InputStream input = new ByteArrayInputStream(ogg);
        try {
            if (loop) {
                return new LoopingAudioStream(JOrbisAudioStream::new, input);
            }
            return new JOrbisAudioStream(input);
        } catch (IOException exception) {
            throw new CompletionException(exception);
        }
    }

    public void updatePosition(double x, double y, double z, float volume, float pitch) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.volume = sanitizeVolume(volume);
        this.pitch = sanitizePitch(pitch);
    }

    public void setVolume(float volume) {
        this.volume = sanitizeVolume(volume);
    }

    public void setPitch(float pitch) {
        this.pitch = sanitizePitch(pitch);
    }

    public void stopInstance() {
        this.stopped = true;
    }

    @Override
    public boolean isStopped() {
        return stopped;
    }

    @Override
    public void tick() {
        ageTicks++;
    }

    public boolean isLoopingInstance() {
        return looping;
    }

    public int ageTicks() {
        return ageTicks;
    }

    private static float sanitizeVolume(float value) {
        return Float.isFinite(value) ? Math.max(0f, Math.min(4f, value)) : 0f;
    }

    private static float sanitizePitch(float value) {
        return Float.isFinite(value) ? Math.max(0.01f, Math.min(8f, value)) : 1f;
    }
}