package dev.flymetothemcoo.adapter262.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Exact payload byte accounting shared by JUnit bandwidth tests and dev-gated live logs.
 * Raw wire bytes = payload-type Identifier + codec body as written by
 * {@code CustomPacketPayload.codec(...)}; zlib bytes apply the vanilla compression framing
 * (VarInt uncompressed length + zlib stream, threshold 256) used by {@code CompressionEncoder}.
 */
public final class PayloadWireMetrics {
    public static final int VANILLA_COMPRESSION_THRESHOLD = 256;

    private PayloadWireMetrics() {
    }

    public record Sizes(int payloadBytes, int typeIdBytes, int rawWireBytes, int zlibWireBytes) {
        public String format(String label) {
            return label + " payload=" + payloadBytes + " typeId=" + typeIdBytes
                    + " raw=" + rawWireBytes + " zlib256=" + zlibWireBytes;
        }
    }

    public static <T extends CustomPacketPayload> Sizes measure(StreamCodec<RegistryFriendlyByteBuf, T> codec,
                                                               T payload) {
        ByteBuf payloadBuffer = Unpooled.buffer();
        byte[] body;
        try {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(payloadBuffer, RegistryAccess.EMPTY);
            codec.encode(buffer, payload);
            body = new byte[buffer.readableBytes()];
            buffer.readBytes(body);
        } finally {
            payloadBuffer.release();
        }
        byte[] typeId = identifierBytes(payload.type().id());
        byte[] raw = new byte[typeId.length + body.length];
        System.arraycopy(typeId, 0, raw, 0, typeId.length);
        System.arraycopy(body, 0, raw, typeId.length, body.length);
        return new Sizes(body.length, typeId.length, raw.length, zlibWireSize(raw));
    }

    public static byte[] identifierBytes(Identifier identifier) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            new FriendlyByteBuf(buffer).writeIdentifier(identifier);
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return bytes;
        } finally {
            buffer.release();
        }
    }

    public static int zlibWireSize(byte[] uncompressed) {
        if (uncompressed.length < VANILLA_COMPRESSION_THRESHOLD) {
            return varIntSize(0) + uncompressed.length;
        }
        Deflater deflater = new Deflater();
        try {
            deflater.setInput(uncompressed);
            deflater.finish();
            ByteArrayOutputStream compressed = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            while (!deflater.finished()) {
                int written = deflater.deflate(chunk);
                compressed.write(chunk, 0, written);
            }
            return varIntSize(uncompressed.length) + compressed.size();
        } finally {
            deflater.end();
        }
    }

    public static int varIntSize(int value) {
        int size = 1;
        while ((value & 0xFFFFFF80) != 0) {
            size++;
            value >>>= 7;
        }
        return size;
    }
}
