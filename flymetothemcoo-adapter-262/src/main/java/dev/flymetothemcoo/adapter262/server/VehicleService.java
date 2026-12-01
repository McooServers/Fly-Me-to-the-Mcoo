package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.DefView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiRequestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.InstView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestEntry;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.MatView;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInstance;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VehicleService {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/service");

    private VehicleService() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(GuiRequestPayload.TYPE,
                (payload, context) -> context.server().execute(() ->
                        handle(context.player(), payload)));
        LOGGER.info("Vehicle service registered (GUI request handler, server-authoritative actions).");
    }

    private static void handle(ServerPlayer player, GuiRequestPayload request) {
        GuiStatePayload state = process(player, request);
        if (ServerPlayNetworking.canSend(player, GuiStatePayload.TYPE)) {
            ServerPlayNetworking.send(player, state);
        }
        if (request.action() == VehicleProtocol.ACTION_OPEN) {
            if (ServerPlayNetworking.canSend(player, ManifestPayload.TYPE)) {
                ServerPlayNetworking.send(player, buildManifest());
            }
            sendModelData(player);
        }
    }

    private static void sendModelData(ServerPlayer player) {
        for (VehicleDefinition definition : DefinitionManager.current().all().values()) {
            String file = definition.modelFile();
            if (file == null || file.isBlank()) {
                continue;
            }
            try (InputStream in = VehicleService.class.getResourceAsStream(
                    "/assets/flymetothemcoo/objects/" + file)) {
                if (in == null) {
                    continue;
                }
                byte[] data = in.readAllBytes();
                if (ServerPlayNetworking.canSend(player, ModelDataPayload.TYPE)) {
                    ServerPlayNetworking.send(player, new ModelDataPayload(definition.id(), file, data));
                }
            } catch (Exception exception) {
                LOGGER.warn("Failed to send model {}: {}", file, exception.toString());
            }
        }
    }

    public static GuiStatePayload process(ServerPlayer player, GuiRequestPayload request) {
        String message = "";
        try {
            message = dispatch(player, request);
        } catch (RuntimeException exception) {
            LOGGER.error("GUI action {} failed", request.action(), exception);
            message = "Error: " + exception.getMessage();
        }
        return buildState(player, request.requestId(), message);
    }

    private static String dispatch(ServerPlayer player, GuiRequestPayload request) {
        return switch (request.action()) {
            case VehicleProtocol.ACTION_OPEN -> "";
            case VehicleProtocol.ACTION_RESEARCH -> research(player, request.defId());
            case VehicleProtocol.ACTION_SUBMIT -> submit(player, request.defId(), request.itemId());
            case VehicleProtocol.ACTION_CRAFT -> craft(player, request.defId());
            case VehicleProtocol.ACTION_REPAIR -> repair(player, request.instanceId());
            case VehicleProtocol.ACTION_SUMMON -> summon(player, request.instanceId());
            case VehicleProtocol.ACTION_STORE -> store(player, request.instanceId());
            case VehicleProtocol.ACTION_DESTROY -> destroy(player, request.instanceId());
            case VehicleProtocol.ACTION_REFUEL -> refuel(player, request.instanceId(), request.itemId());
            default -> "Unknown action";
        };
    }

    private static String research(ServerPlayer player, String defId) {
        VehicleDefinition definition = definition(defId);
        VehicleStore store = store(player);
        if (definition == null || store == null) {
            return "Unknown vehicle";
        }
        PlayerProfile profile = store.profile(player.getUUID());
        if (profile.isUnlocked(defId)) {
            return "Already unlocked";
        }
        if (player.experienceLevel < definition.researchLevels()) {
            return "Requires " + definition.researchLevels() + " levels";
        }
        player.giveExperienceLevels(-definition.researchLevels());
        profile.unlock(defId);
        store.setDirty();
        return "Unlocked " + definition.displayName();
    }

    private static String submit(ServerPlayer player, String defId, String itemId) {
        VehicleDefinition definition = definition(defId);
        VehicleStore store = store(player);
        if (definition == null || store == null) {
            return "Unknown vehicle";
        }
        PlayerProfile profile = store.profile(player.getUUID());
        if (!profile.isUnlocked(defId)) {
            return "Vehicle locked";
        }
        MaterialRequirement requirement = findRequirement(definition.craftMaterials(), itemId);
        if (requirement == null) {
            return "Unknown material";
        }
        int need = requirement.count() - profile.submittedCount(defId, itemId);
        if (need <= 0) {
            return "Already complete";
        }
        Item item = item(itemId);
        if (item == null) {
            return "Unknown item";
        }
        int give = Math.min(need, countItem(player, item));
        if (give <= 0) {
            return "No " + itemId + " in inventory";
        }
        removeItem(player, item, give);
        profile.addSubmitted(defId, itemId, give);
        store.setDirty();
        return "Submitted " + give + " x " + itemId;
    }

    private static String craft(ServerPlayer player, String defId) {
        VehicleDefinition definition = definition(defId);
        VehicleStore store = store(player);
        if (definition == null || store == null) {
            return "Unknown vehicle";
        }
        PlayerProfile profile = store.profile(player.getUUID());
        if (!profile.isUnlocked(defId)) {
            return "Vehicle locked";
        }
        for (MaterialRequirement requirement : definition.craftMaterials()) {
            if (profile.submittedCount(defId, requirement.item()) < requirement.count()) {
                return "Materials incomplete";
            }
        }
        if (store.ownedBy(player.getUUID()).size() >= definition.maxOwned()) {
            return "Reached max owned";
        }
        ServerLevel level = player.level();
        Vec3 position = player.position();
        VehicleInstance instance = VehicleInstance.create(defId, player.getUUID(),
                definition.maxHealth(), definition.physics().fuelCapacity(),
                level.dimension().identifier().toString(), position.x, position.y, position.z);
        instance.setState(InstanceState.STORED);
        store.put(instance);
        profile.clearCraftSlot(defId);
        store.setDirty();
        return "Crafted " + definition.displayName();
    }

    private static String repair(ServerPlayer player, String instanceId) {
        VehicleStore store = store(player);
        VehicleInstance instance = instance(store, instanceId);
        if (instance == null || !instance.owner().equals(player.getUUID())) {
            return "No such vehicle";
        }
        VehicleDefinition definition = definition(instance.definitionId());
        if (definition == null) {
            return "Unknown definition";
        }
        for (MaterialRequirement requirement : definition.repairMaterials()) {
            Item item = item(requirement.item());
            if (item == null || countItem(player, item) < requirement.count()) {
                return "Need " + requirement.count() + " x " + requirement.item();
            }
        }
        for (MaterialRequirement requirement : definition.repairMaterials()) {
            removeItem(player, item(requirement.item()), requirement.count());
        }
        instance.setHealth(definition.maxHealth());
        float repairedFrom = instance.health();
        Entity proxy = VehicleRuntimeRegistry.findProxyByInstance(player.level(), instance.instanceId());
        if (proxy != null) {
            VehicleRuntime runtime = VehicleRuntimeRegistry.find(proxy);
            if (runtime != null) {
                runtime.setHealth(definition.maxHealth());
            }
        }
        store.put(instance);
        store.setDirty();
        return "Repaired " + definition.displayName() + " (health -> "
                + Math.round(definition.maxHealth()) + "/" + Math.round(definition.maxHealth()) + ")";
    }

    private static String summon(ServerPlayer player, String instanceId) {
        VehicleStore store = store(player);
        VehicleInstance instance = instance(store, instanceId);
        if (instance == null || !instance.owner().equals(player.getUUID())) {
            return "No such vehicle";
        }
        if (instance.state() == InstanceState.ACTIVE) {
            return "Already active";
        }
        if (!player.onGround()) {
            return "Land before summoning";
        }
        VehicleDefinition definition = definition(instance.definitionId());
        if (definition == null) {
            return "Unknown definition";
        }
        Entity proxy = ProxyEntityController.spawnForInstance(player, instance, definition);
        return proxy != null ? "Summoned " + definition.displayName() : "Cannot summon here";
    }

    private static String store(ServerPlayer player, String instanceId) {
        VehicleStore store = store(player);
        VehicleInstance instance = instance(store, instanceId);
        if (instance == null || !instance.owner().equals(player.getUUID())) {
            return "No such vehicle";
        }
        if (instance.state() != InstanceState.ACTIVE) {
            return "Not active";
        }
        VehicleRuntimeRegistry.storeVehicle(player.level(), instance);
        store.setDirty();
        return "Stored " + instance.definitionId();
    }

    private static String destroy(ServerPlayer player, String instanceId) {
        VehicleStore store = store(player);
        VehicleInstance instance = instance(store, instanceId);
        if (instance == null || !instance.owner().equals(player.getUUID())) {
            return "No such vehicle";
        }
        if (instance.state() == InstanceState.ACTIVE) {
            VehicleRuntimeRegistry.storeVehicle(player.level(), instance);
        }
        store.remove(instance.instanceId());
        store.setDirty();
        return "Destroyed";
    }

    private static String refuel(ServerPlayer player, String instanceId, String itemId) {
        VehicleStore store = store(player);
        VehicleInstance instance = instance(store, instanceId);
        if (instance == null || !instance.owner().equals(player.getUUID())) {
            return "No such vehicle";
        }
        if (instance.state() != InstanceState.ACTIVE) {
            return "Must be active to refuel";
        }
        Item item = item(itemId);
        if (item == null) {
            return "Unknown item";
        }
        ServerLevel level = player.level();
        ItemStack sample = new ItemStack(item);
        if (!level.fuelValues().isFuel(sample)) {
            return "Not a valid fuel";
        }
        if (countItem(player, item) < 1) {
            return "No " + itemId + " in inventory";
        }
        Entity proxy = VehicleRuntimeRegistry.findProxyByInstance(level, instance.instanceId());
        VehicleRuntime runtime = proxy == null ? null : VehicleRuntimeRegistry.find(proxy);
        if (runtime == null) {
            return "Vehicle not spawned";
        }
        float gain = Math.max(1f, level.fuelValues().burnDuration(sample) / 20f);
        removeItem(player, item, 1);
        runtime.addFuel(gain);
        store.put(instance);
        store.setDirty();
        return "Refueled +" + Math.round(gain);
    }

    private static GuiStatePayload buildState(ServerPlayer player, int requestId, String message) {
        VehicleStore store = store(player);
        List<DefView> defs = new ArrayList<>();
        List<InstView> instances = new ArrayList<>();
        int experienceLevel = player.experienceLevel;
        if (store != null) {
            PlayerProfile profile = store.profile(player.getUUID());
            int owned = store.ownedBy(player.getUUID()).size();
            for (VehicleDefinition definition : DefinitionManager.current().all().values()) {
                boolean unlocked = profile.isUnlocked(definition.id());
                List<MatView> materials = new ArrayList<>();
                boolean allSubmitted = true;
                for (MaterialRequirement requirement : definition.craftMaterials()) {
                    int submitted = profile.submittedCount(definition.id(), requirement.item());
                    materials.add(new MatView(requirement.item(), requirement.count(), submitted));
                    if (submitted < requirement.count()) {
                        allSubmitted = false;
                    }
                }
                boolean craftable = unlocked && allSubmitted && owned < definition.maxOwned();
                defs.add(new DefView(definition.id(), definition.displayName(),
                        definition.type().name(), definition.researchLevels(), unlocked, materials, craftable));
            }
            for (VehicleInstance instance : store.ownedBy(player.getUUID())) {
                VehicleDefinition definition = DefinitionManager.current()
                        .get(instance.definitionId()).orElse(null);
                String name = definition == null ? instance.definitionId() : definition.displayName();
                float maxHealth = definition == null ? 100f : definition.maxHealth();
                float maxFuel = definition == null ? 100f : definition.physics().fuelCapacity();
                instances.add(new InstView(instance.instanceId().toString(), instance.definitionId(), name,
                        instance.health(), maxHealth, instance.fuel(), maxFuel, instance.state().name()));
            }
        }
        return new GuiStatePayload(requestId, experienceLevel, message, defs, instances);
    }

    public static ManifestPayload buildManifest() {
        List<ManifestEntry> entries = new ArrayList<>();
        for (VehicleDefinition definition : DefinitionManager.current().all().values()) {
            entries.add(new ManifestEntry(definition.id(), sha256OfModel(definition.modelFile())));
        }
        return new ManifestPayload(DefinitionManager.current().version(), entries);
    }

    private static String sha256OfModel(String file) {
        if (file == null || file.isBlank()) {
            return "";
        }
        try (InputStream in = VehicleService.class.getResourceAsStream(
                "/assets/flymetothemcoo/objects/" + file)) {
            if (in == null) {
                return "";
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            StringBuilder builder = new StringBuilder();
            for (byte value : digest.digest()) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (Exception exception) {
            return "";
        }
    }

    private static VehicleStore store(ServerPlayer player) {
        net.minecraft.server.MinecraftServer server = player.level().getServer();
        return server == null ? null : VehicleStoreManager.get(server);
    }

    private static VehicleDefinition definition(String defId) {
        return defId == null ? null : DefinitionManager.current().get(defId).orElse(null);
    }

    private static VehicleInstance instance(VehicleStore store, String instanceId) {
        if (store == null || instanceId == null) {
            return null;
        }
        try {
            return store.instance(UUID.fromString(instanceId)).orElse(null);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static MaterialRequirement findRequirement(List<MaterialRequirement> requirements, String itemId) {
        for (MaterialRequirement requirement : requirements) {
            if (requirement.item().equals(itemId)) {
                return requirement;
            }
        }
        return null;
    }

    private static Item item(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return null;
        }
        Identifier identifier = Identifier.tryParse(itemId);
        return identifier == null ? null : BuiltInRegistries.ITEM.getOptional(identifier).orElse(null);
    }

    private static int countItem(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() == item) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void removeItem(ServerPlayer player, Item item, int count) {
        Inventory inventory = player.getInventory();
        int remaining = count;
        for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() == item) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
                if (stack.isEmpty()) {
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
            }
        }
    }
}