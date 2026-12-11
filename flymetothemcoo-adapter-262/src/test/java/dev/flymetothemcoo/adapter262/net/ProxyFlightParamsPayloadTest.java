package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightParamsPayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

/** Wire-contract tests for the read-only flight-parameters payload. */
class ProxyFlightParamsPayloadTest {
    @Test
    void identifierIsVersionedAndIndependentOfProxyConfig() {
        assertEquals("flymetothemcoo:v4/proxy_flight_params",
                ProxyFlightParamsPayload.TYPE.id().toString());
    }

    @Test
    void roundTripPreservesFiniteParameters() {
        ProxyFlightParamsPayload payload = new ProxyFlightParamsPayload(42, "HELICOPTER",
                0.025f, 3.5f, 4.0f, 0.18f, 0.075f, 30.0f, 2.0f);
        ProxyFlightParamsPayload decoded = roundTrip(ProxyFlightParamsPayload.CODEC, payload);
        assertEquals(payload, decoded);
        assertEquals("HELICOPTER", decoded.flightProfile());
        assertEquals(42, decoded.entityId());
        assertEquals(0.025f, decoded.engineSpeed(), 0.0001f);
        assertEquals(3.5f, decoded.yawSpeed(), 0.0001f);
        assertEquals(4.0f, decoded.pitchSpeed(), 0.0001f);
        assertEquals(0.18f, decoded.lift(), 0.0001f);
        assertEquals(0.075f, decoded.glideFactor(), 0.0001f);
        assertEquals(30.0f, decoded.rollFactor(), 0.0001f);
        assertEquals(2.0f, decoded.mass(), 0.0001f);
    }

    @Test
    void constructorNormalizesNonFiniteValuesAndOversizedProfiles() {
        ProxyFlightParamsPayload payload = new ProxyFlightParamsPayload(7,
                "X".repeat(ProxyFlightParamsPayload.MAX_PROFILE_LENGTH + 10),
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN);
        assertEquals(ProxyFlightParamsPayload.MAX_PROFILE_LENGTH, payload.flightProfile().length());
        assertEquals(0f, payload.engineSpeed());
        assertEquals(0f, payload.yawSpeed());
        assertEquals(0f, payload.pitchSpeed());
        assertEquals(0f, payload.lift());
        assertEquals(0f, payload.glideFactor());
        assertEquals(0f, payload.rollFactor());
        assertEquals(0f, payload.mass());

        ProxyFlightParamsPayload decoded = roundTrip(ProxyFlightParamsPayload.CODEC, payload);
        assertEquals(payload, decoded);

        ProxyFlightParamsPayload empty = new ProxyFlightParamsPayload(8, null,
                1f, 2f, 3f, 4f, 5f, 6f, 7f);
        assertEquals("", empty.flightProfile());
        assertFalse(empty.equals(null));
    }

    @Test
    void profileIsTrimmedAndKeptCaseSensitive() {
        ProxyFlightParamsPayload payload = new ProxyFlightParamsPayload(9, "  AIRSHIP  ",
                1f, 1f, 1f, 1f, 1f, 1f, 1f);
        assertEquals("AIRSHIP", payload.flightProfile());
    }

    private static <T extends ProxyFlightParamsPayload> T roundTrip(
            StreamCodec<RegistryFriendlyByteBuf, T> codec, T payload) {
        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(raw, RegistryAccess.EMPTY);
            codec.encode(buffer, payload);
            return codec.decode(buffer);
        } finally {
            raw.release();
        }
    }
}
