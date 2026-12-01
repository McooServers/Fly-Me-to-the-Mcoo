package dev.flymetothemcoo.adapter262;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Fabric payload types for the G4 control/HUD channel. The client only sends input samples; every
 * state value comes back from the server.
 */
public final class VehicleNetworking {
    private VehicleNetworking() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(ControlPayload.TYPE, ControlPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HudPayload.TYPE, HudPayload.CODEC);
    }

    public record ControlPayload(int seq, float throttle, float steer, float pitch, boolean brake)
            implements CustomPacketPayload {
        public static final Type<ControlPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "control"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeVarInt(payload.seq);
                            buffer.writeFloat(payload.throttle);
                            buffer.writeFloat(payload.steer);
                            buffer.writeFloat(payload.pitch);
                            buffer.writeBoolean(payload.brake);
                        },
                        buffer -> new ControlPayload(buffer.readVarInt(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record HudPayload(float speed, float fuel, float maxFuel, float health, float maxHealth,
                             boolean powered) implements CustomPacketPayload {
        public static final Type<HudPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "hud"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> {
                            buffer.writeFloat(payload.speed);
                            buffer.writeFloat(payload.fuel);
                            buffer.writeFloat(payload.maxFuel);
                            buffer.writeFloat(payload.health);
                            buffer.writeFloat(payload.maxHealth);
                            buffer.writeBoolean(payload.powered);
                        },
                        buffer -> new HudPayload(buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}