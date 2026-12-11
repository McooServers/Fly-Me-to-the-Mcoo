package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Discard-only receivers for known v2 S2C identifiers ({@code VEHICLE_PACK_SPEC.md} §6.1).
 *
 * <p>A v4 server never registers these identifiers. A v2 server may still push them to a v4
 * client; registering a body-skipping codec keeps the connection alive while guaranteeing that no
 * v2 logic runs. The first legacy payload logs {@code event=protocol.legacy_server} once and
 * disables vehicle sync/GUI for the session.</p>
 */
public final class LegacyV2Discard {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/protocol");
    private static final AtomicBoolean LOGGED = new AtomicBoolean();
    private static final String[] LEGACY_NAMES = {
        "manifest", "model_data", "hud", "gui_state",
        "proxy_config", "proxy_remove", "proxy_telemetry"
    };

    private LegacyV2Discard() {
    }

    public static void register() {
        for (String name : LEGACY_NAMES) {
            registerOne(name);
        }
    }

    private static void registerOne(String name) {
        Type<LegacyPayload> type = new Type<>(Identifier.fromNamespaceAndPath(
                FlyMeToTheMcoo.MOD_ID, name));
        StreamCodec<RegistryFriendlyByteBuf, LegacyPayload> codec = StreamCodec.of(
                (buffer, payload) -> {
                },
                buffer -> {
                    int readable = buffer.readableBytes();
                    if (readable > 0) {
                        buffer.skipBytes(readable);
                    }
                    return new LegacyPayload(type);
                });
        PayloadTypeRegistry.clientboundPlay().register(type, codec);
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> {
            ClientHandshake.markLegacyServer(name);
            if (LOGGED.compareAndSet(false, true)) {
                LOGGER.warn("event=protocol.legacy_server payload={} (discarded without executing v2 "
                        + "logic)", name);
            }
        });
    }

    private record LegacyPayload(Type<LegacyPayload> payloadType) implements CustomPacketPayload {
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return payloadType;
        }
    }
}