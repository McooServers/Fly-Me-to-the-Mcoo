package dev.flymetothemcoo.adapter262.net;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** Strict bounded string helpers shared by v4 protocol codecs. */
public final class ProtocolStrings {
    private ProtocolStrings() {
    }

    /**
     * Reads a string with a hard character cap.
     *
     * <p>{@link RegistryFriendlyByteBuf#readUtf(int)} bounds the wire allocation at
     * {@code maxChars * 3} bytes but accepts strings whose character count merely fits that byte
     * budget. The post-read check closes that gap so a peer can never inject more characters than
     * the field contract allows.</p>
     *
     * @throws IllegalArgumentException when the decoded string exceeds {@code maxChars}
     */
    public static String readBounded(RegistryFriendlyByteBuf buffer, int maxChars) {
        String value = buffer.readUtf(maxChars);
        if (value.length() > maxChars) {
            throw new IllegalArgumentException(
                    "STRING_TOO_LONG: expected <= " + maxChars + " characters, got "
                            + value.length());
        }
        return value;
    }
}
