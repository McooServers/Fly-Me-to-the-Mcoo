package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
 * Silent discard receivers for the frozen v3 S2C channel ids.
 *
 * <p>Unprefixed v2 channels are already covered by {@link LegacyV2Discard}. These receivers exist
 * so a v4 client can never throw while decoding an in-flight v3 payload (for example during a
 * rolling server restart). Each channel logs the retirement exactly once and then drops every
 * packet without touching client state.</p>
 */
public final class ClientLegacyPayloads {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/compat");
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private static final String[] S2C_CHANNELS = {
        "server_hello_ack", "gui_state", "manifest", "asset_data", "hud",
        "proxy_config", "proxy_remove", "proxy_telemetry"
    };

    private ClientLegacyPayloads() {
    }

    public static void register() {
        for (String channel : S2C_CHANNELS) {
            registerLegacy(VehicleProtocol.LEGACY_V3_PREFIX + channel);
        }
    }

    private static void registerLegacy(String path) {
        Identifier id = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, path);
        Type<LegacyPayload> type = new Type<>(id);
        StreamCodec<RegistryFriendlyByteBuf, LegacyPayload> codec = StreamCodec.of(
                (buffer, payload) -> {
                },
                buffer -> {
                    byte[] rest = new byte[buffer.readableBytes()];
                    buffer.readBytes(rest);
                    return new LegacyPayload(type, path);
                });
        if ("asset_data".equals(path.substring(path.indexOf('/') + 1))) {
            PayloadTypeRegistry.clientboundPlay().registerLarge(type, codec,
                    VehicleProtocol.MAX_ASSET_DATA_BYTES);
        } else {
            PayloadTypeRegistry.clientboundPlay().register(type, codec);
        }
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> {
            if (LOGGED.add(payload.channel())) {
                LOGGER.info("[compat] discarding retired payload channel={} (one-time log)",
                        payload.channel());
            }
        });
    }

    private static final class LegacyPayload implements CustomPacketPayload {
        private final Type<LegacyPayload> payloadType;
        private final String channel;

        private LegacyPayload(Type<LegacyPayload> payloadType, String channel) {
            this.payloadType = payloadType;
            this.channel = channel;
        }

        private String channel() {
            return channel;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return payloadType;
        }
    }
}