package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.PilotTelemetryPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightLimitsPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyFlightParamsPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyTelemetryPayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.UUID;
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

    @Test
    void statusEnvelopePreservesBothFramesAndLimitsHaveTheirOwnChannel() {
        UUID id = UUID.randomUUID();
        var hud = new HudPayload(12.5f, 5, 100, 75, 100, true, true, true, false, false, 0.8f, 80);
        var pose = new ProxyTelemetryPayload(42, 123, 1, 80, 3, 90, -5, 12, 0.25f, 0.8f,
                0, 0, 0, 0, 0, 0, false, true, true, false, false, 48);
        var frame = new PilotTelemetryPayload(id, pose, hud);
        assertEquals("flymetothemcoo:v4/pilot_telemetry", frame.type().id().toString());
        assertEquals(frame, roundTrip(PilotTelemetryPayload.CODEC, frame));
        var limits = new ProxyFlightLimitsPayload(42, id, Float.NaN, 55, 333.25, 75, 30, 8, 0);
        assertEquals("flymetothemcoo:v4/proxy_flight_limits", limits.type().id().toString());
        assertEquals(limits, roundTrip(ProxyFlightLimitsPayload.CODEC, limits));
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
