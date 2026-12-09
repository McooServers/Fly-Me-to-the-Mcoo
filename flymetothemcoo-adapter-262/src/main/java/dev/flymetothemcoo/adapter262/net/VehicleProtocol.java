package dev.flymetothemcoo.adapter262.net;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class VehicleProtocol {
    public static final int ACTION_OPEN = 0;
    public static final int ACTION_RESEARCH = 1;
    public static final int ACTION_SUBMIT = 2;
    public static final int ACTION_CRAFT = 3;
    public static final int ACTION_REPAIR = 4;
    public static final int ACTION_SUMMON = 5;
    public static final int ACTION_STORE = 6;
    public static final int ACTION_DESTROY = 7;
    public static final int ACTION_REFUEL = 8;

    private static final int MAX_HELLO_HASHES = 512;

    private VehicleProtocol() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(GuiRequestPayload.TYPE, GuiRequestPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ClientHelloPayload.TYPE, ClientHelloPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GuiStatePayload.TYPE, GuiStatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ManifestPayload.TYPE, ManifestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().registerLarge(ModelDataPayload.TYPE, ModelDataPayload.CODEC,
                8 * 1024 * 1024);
    }

    public record ClientHelloPayload(String protocolVersion, List<String> knownHashes)
            implements CustomPacketPayload {
        public static final Type<ClientHelloPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "client_hello"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ClientHelloPayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeUtf(nullToEmpty(payload.protocolVersion), 32);
                    List<String> hashes = payload.knownHashes == null ? List.of() : payload.knownHashes;
                    int count = Math.min(MAX_HELLO_HASHES, hashes.size());
                    buffer.writeVarInt(count);
                    for (int i = 0; i < count; i++) {
                        buffer.writeUtf(nullToEmpty(hashes.get(i)), 64);
                    }
                },
                buffer -> {
                    String protocolVersion = buffer.readUtf(32);
                    int count = Math.min(MAX_HELLO_HASHES, Math.max(0, buffer.readVarInt()));
                    List<String> hashes = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        hashes.add(buffer.readUtf(64));
                    }
                    return new ClientHelloPayload(protocolVersion, hashes);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record GuiRequestPayload(int requestId, int action, String defId, String instanceId, String itemId)
            implements CustomPacketPayload {
        public static final Type<GuiRequestPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "gui_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, GuiRequestPayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeVarInt(payload.requestId);
                    buffer.writeVarInt(payload.action);
                    buffer.writeUtf(nullToEmpty(payload.defId));
                    buffer.writeUtf(nullToEmpty(payload.instanceId));
                    buffer.writeUtf(nullToEmpty(payload.itemId));
                },
                buffer -> new GuiRequestPayload(buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readUtf(), buffer.readUtf(), buffer.readUtf()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MatView(String itemId, int required, int submitted) {
    }

    public record DefView(String id, String name, String type, int researchLevels, boolean unlocked,
                          List<MatView> materials, boolean craftable) {
    }

    public record InstView(String instanceId, String defId, String name, float health, float maxHealth,
                           float fuel, float maxFuel, String state) {
    }

    public record GuiStatePayload(int requestId, int experienceLevel, String message,
                                  List<DefView> defs, List<InstView> instances)
            implements CustomPacketPayload {
        public static final Type<GuiStatePayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "gui_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, GuiStatePayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeVarInt(payload.requestId);
                    buffer.writeVarInt(payload.experienceLevel);
                    buffer.writeUtf(payload.message == null ? "" : payload.message);
                    buffer.writeVarInt(payload.defs.size());
                    for (DefView def : payload.defs) {
                        buffer.writeUtf(def.id());
                        buffer.writeUtf(def.name());
                        buffer.writeUtf(def.type());
                        buffer.writeVarInt(def.researchLevels());
                        buffer.writeBoolean(def.unlocked());
                        buffer.writeBoolean(def.craftable());
                        buffer.writeVarInt(def.materials().size());
                        for (MatView mat : def.materials()) {
                            buffer.writeUtf(mat.itemId());
                            buffer.writeVarInt(mat.required());
                            buffer.writeVarInt(mat.submitted());
                        }
                    }
                    buffer.writeVarInt(payload.instances.size());
                    for (InstView inst : payload.instances) {
                        buffer.writeUtf(inst.instanceId());
                        buffer.writeUtf(inst.defId());
                        buffer.writeUtf(inst.name());
                        buffer.writeFloat(inst.health());
                        buffer.writeFloat(inst.maxHealth());
                        buffer.writeFloat(inst.fuel());
                        buffer.writeFloat(inst.maxFuel());
                        buffer.writeUtf(inst.state());
                    }
                },
                buffer -> {
                    int requestId = buffer.readVarInt();
                    int experienceLevel = buffer.readVarInt();
                    String message = buffer.readUtf();
                    int defCount = buffer.readVarInt();
                    List<DefView> defs = new ArrayList<>(defCount);
                    for (int i = 0; i < defCount; i++) {
                        String id = buffer.readUtf();
                        String name = buffer.readUtf();
                        String type = buffer.readUtf();
                        int researchLevels = buffer.readVarInt();
                        boolean unlocked = buffer.readBoolean();
                        boolean craftable = buffer.readBoolean();
                        int matCount = buffer.readVarInt();
                        List<MatView> materials = new ArrayList<>(matCount);
                        for (int j = 0; j < matCount; j++) {
                            materials.add(new MatView(buffer.readUtf(), buffer.readVarInt(),
                                    buffer.readVarInt()));
                        }
                        defs.add(new DefView(id, name, type, researchLevels, unlocked, materials, craftable));
                    }
                    int instCount = buffer.readVarInt();
                    List<InstView> instances = new ArrayList<>(instCount);
                    for (int i = 0; i < instCount; i++) {
                        instances.add(new InstView(buffer.readUtf(), buffer.readUtf(), buffer.readUtf(),
                                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                                buffer.readFloat(), buffer.readUtf()));
                    }
                    return new GuiStatePayload(requestId, experienceLevel, message, defs, instances);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ManifestAssetEntry(String definitionId, String kind, String fileName, String sha256, int sizeBytes) {
    }

    public record ManifestPayload(long definitionVersion, List<String> activeDefinitionIds,
                                  List<ManifestAssetEntry> assets)
            implements CustomPacketPayload {
        public static final Type<ManifestPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "manifest"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ManifestPayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeLong(payload.definitionVersion);
                    buffer.writeVarInt(payload.activeDefinitionIds.size());
                    for (String defId : payload.activeDefinitionIds) {
                        buffer.writeUtf(nullToEmpty(defId));
                    }
                    buffer.writeVarInt(payload.assets.size());
                    for (ManifestAssetEntry entry : payload.assets) {
                        buffer.writeUtf(nullToEmpty(entry.definitionId()));
                        buffer.writeUtf(nullToEmpty(entry.kind()), 16);
                        buffer.writeUtf(nullToEmpty(entry.fileName()), 128);
                        buffer.writeUtf(nullToEmpty(entry.sha256()), 64);
                        buffer.writeVarInt(entry.sizeBytes());
                    }
                },
                buffer -> {
                    long version = buffer.readLong();
                    int defCount = Math.max(0, buffer.readVarInt());
                    List<String> activeDefs = new ArrayList<>(defCount);
                    for (int i = 0; i < defCount; i++) {
                        activeDefs.add(buffer.readUtf());
                    }
                    int assetCount = Math.max(0, buffer.readVarInt());
                    List<ManifestAssetEntry> assets = new ArrayList<>(assetCount);
                    for (int i = 0; i < assetCount; i++) {
                        assets.add(new ManifestAssetEntry(
                                buffer.readUtf(), buffer.readUtf(16), buffer.readUtf(128),
                                buffer.readUtf(64), buffer.readVarInt()));
                    }
                    return new ManifestPayload(version, activeDefs, assets);
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ModelDataPayload(String definitionId, String kind, String fileName, String sha256, byte[] data)
            implements CustomPacketPayload {
        public static final Type<ModelDataPayload> TYPE = new Type<>(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "model_data"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ModelDataPayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeUtf(nullToEmpty(payload.definitionId));
                    buffer.writeUtf(nullToEmpty(payload.kind), 16);
                    buffer.writeUtf(nullToEmpty(payload.fileName), 128);
                    buffer.writeUtf(nullToEmpty(payload.sha256), 64);
                    buffer.writeByteArray(payload.data);
                },
                buffer -> new ModelDataPayload(buffer.readUtf(), buffer.readUtf(16),
                        buffer.readUtf(128), buffer.readUtf(64), buffer.readByteArray()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
