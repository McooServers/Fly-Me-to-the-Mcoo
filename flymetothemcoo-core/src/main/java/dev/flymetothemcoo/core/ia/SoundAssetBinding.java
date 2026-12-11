package dev.flymetothemcoo.core.ia;

import dev.flymetothemcoo.core.pack.PackSecurity;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Logical audio key mapped to one pack-relative {@code sounds/.../*.ogg} asset.
 *
 * <p>The key is what packs and door definitions reference; the file path is never used as a global
 * registry id and the bytes are distributed content-addressed by SHA-256.</p>
 */
public record SoundAssetBinding(String key, String file) {
    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9_.-]+$");
    public static final int MAX_KEY_LENGTH = 64;

    public SoundAssetBinding {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("SOUND_INVALID: asset key must not be blank");
        }
        key = key.trim().toLowerCase(Locale.ROOT);
        if (key.length() > MAX_KEY_LENGTH || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("SOUND_INVALID: asset key must match ^[a-z0-9_.-]+$: "
                    + key);
        }
        file = PackSecurity.normalizePackAssetPath(file, "sounds/", ".ogg");
    }
}