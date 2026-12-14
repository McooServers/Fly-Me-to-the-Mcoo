package dev.flymetothemcoo.adapter262.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefinitionAssetSummary;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiRequestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.StatsView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ToggleView;
import dev.flymetothemcoo.core.ResultCode;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

/**
 * R-08 wire hardening: every protocol string has an explicit decode bound that is at least the
 * legitimate business maximum; overlong peers are rejected before unbounded allocation.
 */
class ProtocolStringLimitsTest {
    private static final String CACHE_KEY = "0123456789abcdef";
    private static final String INSTANCE_ID = "01234567-89ab-cdef-0123-456789abcdef";

    @Test
    void guiRequestRoundTripsMaximumLengthFields() {
        String defId = "p:" + "x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS - 2);
        String itemId = "minecraft:" + "x".repeat(VehicleProtocol.MAX_ITEM_ID_CHARS - 10);
        GuiRequestPayload decoded = roundTrip(GuiRequestPayload.CODEC,
                new GuiRequestPayload("r".repeat(VehicleProtocol.MAX_REQUEST_ID_CHARS),
                        VehicleProtocol.ACTION_SUBMIT_MATERIALS, defId, INSTANCE_ID, itemId,
                        "TOGGLE", true));
        assertEquals(defId, decoded.defId());
        assertEquals(INSTANCE_ID, decoded.instanceId());
        assertEquals(itemId, decoded.itemId());
    }

    @Test
    void guiStateRoundTripsMaximumLengthStrings() {
        String defId = "p:" + "x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS - 2);
        String name = "n".repeat(VehicleProtocol.MAX_DISPLAY_NAME_CHARS);
        String nameKey = "k".repeat(VehicleProtocol.MAX_LANG_KEY_CHARS);
        String description = "d".repeat(VehicleProtocol.MAX_DESCRIPTION_CHARS);
        String message = "m".repeat(VehicleProtocol.MAX_MESSAGE_CHARS);
        DefView def = new DefView(defId, name, nameKey, "AIR", 1, true, true,
                List.of(), List.of(), List.of(), true, description, 0f, 0, 100f, 1, false, 100f);
        InstView instance = new InstView(INSTANCE_ID, defId, name, nameKey, 100f, 100f, 1f, 1f,
                "ACTIVE", new ToggleView(false, false, false, false),
                new StatsView(0, 0, 0L, 0, 0, 0), 0L);
        GuiStatePayload decoded = roundTrip(GuiStatePayload.CODEC,
                new GuiStatePayload("r".repeat(VehicleProtocol.MAX_REQUEST_ID_CHARS), 0,
                        ResultCode.OK, message, List.of(def), List.of(instance), List.of(defId)));
        assertEquals(defId, decoded.defs().get(0).id());
        assertEquals(name, decoded.defs().get(0).name());
        assertEquals(nameKey, decoded.defs().get(0).nameKey());
        assertEquals(description, decoded.defs().get(0).description());
        assertEquals(message, decoded.message());
        assertEquals(INSTANCE_ID, decoded.instances().get(0).instanceId());
    }

    @Test
    void guiRequestRejectsOverlongDefinitionIdAtDecode() {
        withBuffer(buffer -> {
            buffer.writeUtf("req", VehicleProtocol.MAX_REQUEST_ID_CHARS);
            buffer.writeVarInt(VehicleProtocol.ACTION_OPEN);
            buffer.writeUtf("x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS + 1));
            buffer.writeUtf("", VehicleProtocol.MAX_INSTANCE_ID_CHARS);
            buffer.writeUtf("", VehicleProtocol.MAX_ITEM_ID_CHARS);
            buffer.writeUtf("", 32);
            buffer.writeBoolean(false);
            assertThrows(RuntimeException.class, () -> GuiRequestPayload.CODEC.decode(buffer));
        });
    }

    @Test
    void guiRequestRejectsOverlongInstanceIdAtDecode() {
        withBuffer(buffer -> {
            buffer.writeUtf("req", VehicleProtocol.MAX_REQUEST_ID_CHARS);
            buffer.writeVarInt(VehicleProtocol.ACTION_OPEN);
            buffer.writeUtf("", VehicleProtocol.MAX_DEFINITION_ID_CHARS);
            buffer.writeUtf("x".repeat(VehicleProtocol.MAX_INSTANCE_ID_CHARS + 1));
            buffer.writeUtf("", VehicleProtocol.MAX_ITEM_ID_CHARS);
            buffer.writeUtf("", 32);
            buffer.writeBoolean(false);
            assertThrows(RuntimeException.class, () -> GuiRequestPayload.CODEC.decode(buffer));
        });
    }

    @Test
    void guiStateRejectsOverlongMessageAtDecode() {
        withBuffer(buffer -> {
            buffer.writeUtf("req", VehicleProtocol.MAX_REQUEST_ID_CHARS);
            buffer.writeVarInt(0);
            buffer.writeUtf(ResultCode.OK.name(), 32);
            buffer.writeUtf("flymetothemcoo.result.ok", VehicleProtocol.MAX_MESSAGE_KEY_CHARS);
            buffer.writeUtf("x".repeat(VehicleProtocol.MAX_MESSAGE_CHARS + 1));
            assertThrows(RuntimeException.class, () -> GuiStatePayload.CODEC.decode(buffer));
        });
    }

    @Test
    void manifestRejectsOverlongDefinitionIdAtDecode() {
        withBuffer(buffer -> {
            buffer.writeLong(1L);
            buffer.writeUtf(CACHE_KEY, 32);
            buffer.writeVarInt(1);
            buffer.writeUtf("x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS + 1));
            assertThrows(RuntimeException.class, () -> ManifestPayload.CODEC.decode(buffer));
        });
    }

    @Test
    void proxyConfigRejectsOverlongDefinitionIdAtDecode() {
        withBuffer(buffer -> {
            buffer.writeVarInt(1);
            buffer.writeUtf("x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS + 1));
            assertThrows(RuntimeException.class, () -> ProxyConfigPayload.CODEC.decode(buffer));
        });
    }

    @Test
    void proxyConfigRoundTripsMaximumLengthDefinitionAndSoundFields() {
        String defId = "p:" + "x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS - 2);
        String modelFile = "m".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS);
        String sound = "s".repeat(VehicleProtocol.MAX_ITEM_ID_CHARS);
        ProxyConfigPayload decoded = roundTrip(ProxyConfigPayload.CODEC,
                new ProxyConfigPayload(7, defId, modelFile, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f,
                        4f, 3f, 3f, 1f, 16f, 0.5f, 0f, 0f, false, 1f, 0.1f, true, INSTANCE_ID,
                        false, false, List.<TrailEmitterConfig>of(), sound, sound, 0.5f, 1f));
        assertEquals(defId, decoded.definitionId());
        assertEquals(modelFile, decoded.modelFile());
        assertEquals(sound, decoded.engineSound());
        assertEquals(sound, decoded.engineStartSound());
    }

    @Test
    void manifestDefinitionIdAtBusinessMaximumRoundTrips() {
        String defId = "p:" + "x".repeat(VehicleProtocol.MAX_DEFINITION_ID_CHARS - 2);
        ManifestPayload decoded = roundTrip(ManifestPayload.CODEC,
                new ManifestPayload(1L, CACHE_KEY,
                        List.of(new DefinitionAssetSummary(defId, "m.bbmodel", "0".repeat(64),
                                List.of(), List.of())), List.of()));
        assertEquals(defId, decoded.definitions().get(0).id());
    }

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T payload) {
        ByteBuf raw = Unpooled.buffer();
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(raw, RegistryAccess.EMPTY);
        try {
            codec.encode(buffer, payload);
            return codec.decode(buffer);
        } finally {
            raw.release();
        }
    }

    private static void withBuffer(BufferAction action) {
        ByteBuf raw = Unpooled.buffer();
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(raw, RegistryAccess.EMPTY);
        try {
            action.run(buffer);
        } finally {
            raw.release();
        }
    }

    @FunctionalInterface
    private interface BufferAction {
        void run(RegistryFriendlyByteBuf buffer);
    }
}
