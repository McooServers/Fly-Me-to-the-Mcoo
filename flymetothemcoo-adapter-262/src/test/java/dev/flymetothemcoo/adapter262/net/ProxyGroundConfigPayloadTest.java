package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyGroundConfigPayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

/** Wire contract for the optional API 1.3 ground envelope channel. */
class ProxyGroundConfigPayloadTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void identifierIsVersionedAndIndependentOfProxyConfig() {
        assertEquals("flymetothemcoo:v4/proxy_ground_config",
                ProxyGroundConfigPayload.TYPE.id().toString());
    }

    @Test
    void roundTripPreservesEveryField() {
        ProxyGroundConfigPayload payload = new ProxyGroundConfigPayload(42, "OFFROAD",
                28.0f, 8.0f, 0.5f, 0.45f, 2.6f, 1.5f, 6.0f, true, 1.5f, 0.38f, true);
        ProxyGroundConfigPayload decoded = roundTrip(ProxyGroundConfigPayload.CODEC, payload);
        assertEquals(payload, decoded);
        assertEquals(42, decoded.entityId());
        assertEquals("OFFROAD", decoded.groundProfile());
        assertEquals(28.0f, decoded.maxForwardSpeed(), EPSILON);
        assertEquals(8.0f, decoded.maxReverseSpeed(), EPSILON);
        assertEquals(0.5f, decoded.stepHeight(), EPSILON);
        assertEquals(0.45f, decoded.wheelRadius(), EPSILON);
        assertEquals(2.6f, decoded.wheelbase(), EPSILON);
        assertEquals(1.5f, decoded.trackWidth(), EPSILON);
        assertEquals(6.0f, decoded.collisionSafeSpeed(), EPSILON);
        assertTrue(decoded.launchControlEnabled());
        assertEquals(1.5f, decoded.launchChargeSeconds(), EPSILON);
        assertEquals(0.38f, decoded.launchSpeedRatio(), EPSILON);
        assertTrue(decoded.revSoundSupported());
    }

    @Test
    void constructorNormalizesProfilesAndNonFiniteValues() {
        ProxyGroundConfigPayload payload = new ProxyGroundConfigPayload(1, "  race ",
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN,
                Float.NaN, Float.NaN, Float.NaN, false, Float.NaN, Float.NaN, false);
        assertEquals("RACE", payload.groundProfile());
        assertEquals(0f, payload.maxForwardSpeed());
        assertEquals(0f, payload.maxReverseSpeed());
        assertEquals(0f, payload.stepHeight());
        assertEquals(0f, payload.wheelRadius());
        assertEquals(0f, payload.wheelbase());
        assertEquals(0f, payload.trackWidth());
        assertEquals(0f, payload.collisionSafeSpeed());
        assertEquals(0f, payload.launchChargeSeconds());
        assertEquals(0f, payload.launchSpeedRatio());

        ProxyGroundConfigPayload unknown = new ProxyGroundConfigPayload(2, "HOVERCAR",
                1f, 1f, 0f, 1f, 1f, 1f, 1f, false, 1f, 0f, false);
        assertEquals("", unknown.groundProfile(), "unknown profiles must degrade to the empty string");
        ProxyGroundConfigPayload nulls = new ProxyGroundConfigPayload(3, null,
                1f, 1f, 0f, 1f, 1f, 1f, 1f, false, 1f, 0f, false);
        assertEquals("", nulls.groundProfile());
        assertFalse(nulls.revSoundSupported());

        ProxyGroundConfigPayload decoded = roundTrip(ProxyGroundConfigPayload.CODEC, payload);
        assertEquals(payload, decoded);
    }

    private static <T> T roundTrip(
            StreamCodec<RegistryFriendlyByteBuf, T> codec, T payload) {
        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(raw, RegistryAccess.EMPTY);
            codec.encode(buffer, payload);
            T result = codec.decode(buffer);
            assertEquals(0, buffer.readableBytes());
            return result;
        } finally {
            raw.release();
        }
    }
}
