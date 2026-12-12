package dev.flymetothemcoo.adapter262.server;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyRemovePayload;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.CommandInput;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleInstanceStats;
import dev.flymetothemcoo.core.VehicleInstanceToggles;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Formal OP level 2 vehicle administration commands registered under {@code /flymetothemcoo}.
 *
 * <p>Mutating commands always write a structured audit line
 * {@code event=admin.<cmd> actor=<source> target=<player> ...}. Dev-only commands remain in
 * {@link ProxyEntityController} behind {@link dev.flymetothemcoo.adapter262.DevHooks}.</p>
 */
public final class AdminVehicleCommands {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/admin");

    private AdminVehicleCommands() {
    }

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("list")
                .executes(context -> listDefinitions(context.getSource()))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(AdminVehicleCommands::listPlayer)));

        root.then(Commands.literal("give")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("defId", StringArgumentType.greedyString())
                                .suggests((context, builder) -> {
                                    for (String id : DefinitionManager.current().all().keySet()) {
                                        builder.suggest(id);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(AdminVehicleCommands::give))));

        root.then(Commands.literal("unlockall").executes(AdminVehicleCommands::unlockAll));
        root.then(Commands.literal("restore").executes(AdminVehicleCommands::restoreCurrent));

        root.then(Commands.literal("remove")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("instanceId", StringArgumentType.greedyString())
                                .executes(AdminVehicleCommands::remove))));

        root.then(Commands.literal("summon")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("instanceId", StringArgumentType.greedyString())
                                .executes(AdminVehicleCommands::summon))));

        root.then(Commands.literal("store")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(AdminVehicleCommands::storeActive)
                        .then(Commands.argument("instanceId", StringArgumentType.greedyString())
                                .executes(AdminVehicleCommands::storeInstance))));
    }

    private static int listDefinitions(CommandSourceStack source) {
        StringBuilder output = new StringBuilder();
        int count = 0;
        for (VehicleDefinition definition : DefinitionManager.current().all().values()) {
            count++;
            output.append(definition.id()).append(" [").append(definition.type().name())
                    .append("] ").append(definition.displayName())
                    .append(" research=").append(definition.researchLevels())
                    .append(" craft=").append(definition.craftMaterials().size())
                    .append(" repair=").append(definition.repairMaterials().size())
                    .append(" maxOwned=").append(definition.maxOwned())
                    .append('\n');
        }
        if (count == 0) {
            output.append("(no vehicle definitions loaded)");
        }
        String message = "Loaded definitions: " + count + "\n" + output.toString().stripTrailing();
        source.sendSuccess(() -> Component.literal(message), false);
        return count;
    }

    private static int listPlayer(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        VehicleStore store = store(context.getSource());
        if (store == null) {
            context.getSource().sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        PlayerProfile profile = store.profileIfPresent(target.getUUID());
        StringBuilder output = new StringBuilder();
        output.append("player=").append(target.getScoreboardName())
                .append(" unlocked=").append(profile == null ? 0 : profile.unlocked().size())
                .append(" favorites=").append(profile == null ? 0 : profile.favorites().size())
                .append('\n');
        if (profile != null) {
            output.append("unlockedIds=").append(profile.unlocked()).append('\n');
            output.append("favoriteIds=").append(profile.favorites()).append('\n');
        }
        List<VehicleInstance> instances = store.ownedBy(target.getUUID());
        output.append("instances=").append(instances.size()).append('\n');
        for (VehicleInstance instance : instances) {
            VehicleInstanceToggles toggles = instance.toggles();
            VehicleInstanceStats stats = instance.stats();
            output.append("  instance=").append(instance.instanceId())
                    .append(" def=").append(instance.definitionId())
                    .append(" state=").append(instance.state().name())
                    .append(" health=").append(format(instance.health()))
                    .append(" fuel=").append(format(instance.fuel()))
                    .append(" toggles=[afterburner=").append(toggles.afterburner())
                    .append(",flightSimulator=").append(toggles.flightSimulator())
                    .append(",lowFuelAlert=").append(toggles.lowFuelAlert())
                    .append(",lowHealthAlert=").append(toggles.lowHealthAlert())
                    .append("] stats=[distance=").append(format(stats.distanceTraveled()))
                    .append(",fuelUsed=").append(format(stats.fuelConsumed()))
                    .append(",repairItems=").append(stats.repairMaterialsUsed())
                    .append(",refuel=").append(stats.refuelCount())
                    .append(",summon=").append(stats.summonCount())
                    .append(",repair=").append(stats.repairCount())
                    .append("]\n");
        }
        String message = output.toString().stripTrailing();
        context.getSource().sendSuccess(() -> Component.literal(message), false);
        return instances.size() + 1;
    }

    private static int give(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        String defId = CommandInput.resolveDefinitionId(
                StringArgumentType.getString(context, "defId"), FlyMeToTheMcoo.MOD_ID);
        VehicleDefinition definition = DefinitionManager.current().get(defId).orElse(null);
        if (definition == null) {
            source.sendFailure(Component.literal("Unknown vehicle definition: " + defId));
            return 0;
        }
        VehicleStore store = store(source);
        if (store == null) {
            source.sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        int owned = store.ownedCount(target.getUUID(), defId);
        if (owned >= definition.maxOwned()) {
            source.sendFailure(Component.literal("Player already owns " + owned + "/"
                    + definition.maxOwned() + " instances of " + defId));
            return 0;
        }
        PlayerProfile profile = store.profile(target.getUUID());
        profile.unlock(defId);
        VehicleInstance instance = grantStoredInstance(store, target, definition);
        LOGGER.info("event=admin.give actor={} target={} def={} instance={}",
                source.getTextName(), target.getScoreboardName(), defId, instance.instanceId());
        source.sendSuccess(() -> Component.literal("Gave " + definition.displayName()
                + " (" + instance.instanceId() + ") to " + target.getScoreboardName()), true);
        return 1;
    }

    private static VehicleInstance grantStoredInstance(VehicleStore store, ServerPlayer target,
                                                       VehicleDefinition definition) {
        ServerLevel level = target.level();
        float fuel = definition.fuelEnabled() ? definition.fuelCapacity() : 0f;
        VehicleInstance instance = VehicleInstance.create(definition.id(), target.getUUID(),
                definition.maxHealth(), fuel, level.dimension().identifier().toString(),
                target.getX(), target.getY(), target.getZ());
        instance.setState(InstanceState.STORED);
        store.put(instance);
        return instance;
    }

    private static int unlockAll(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        VehicleStore store = store(source);
        if (store == null) {
            source.sendFailure(Component.literal("载具存档不可用。"));
            return 0;
        }
        var definitions = DefinitionManager.current().all().values();
        if (definitions.isEmpty()) {
            source.sendFailure(Component.literal("服务器未加载载具包。"));
            return 0;
        }
        PlayerProfile profile = store.profile(player.getUUID());
        Set<String> owned = new HashSet<>();
        for (VehicleInstance instance : store.ownedBy(player.getUUID())) {
            owned.add(instance.definitionId());
        }
        int unlocked = 0;
        int granted = 0;
        for (VehicleDefinition definition : definitions) {
            if (!profile.isUnlocked(definition.id())) {
                profile.unlock(definition.id());
                unlocked++;
            }
            if (owned.add(definition.id()) && definition.maxOwned() > 0) {
                grantStoredInstance(store, player, definition);
                granted++;
            }
        }
        if (unlocked > 0 || granted > 0) {
            store.setDirty();
            LOGGER.info("event=admin.unlockall actor={} unlocked={} granted={}",
                    source.getTextName(), unlocked, granted);
        }
        String message = "全部载具已解锁。新增解锁 " + unlocked + " 种，发放 " + granted + " 台，可在机库选择。";
        refreshGarage(player);
        source.sendSuccess(() -> Component.literal(message), false);
        return definitions.size();
    }

    private static int restoreCurrent(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        VehicleStore store = store(source);
        if (store == null) {
            source.sendFailure(Component.literal("载具存档不可用。"));
            return 0;
        }
        VehicleRuntime runtime = VehicleRuntimeRegistry.current(player);
        VehicleInstance instance = runtime != null ? runtime.instance()
                : store.activeForOwner(player.getUUID()).orElse(null);
        if (instance == null || !instance.owner().equals(player.getUUID())
                || (instance.state() != InstanceState.ACTIVE && instance.state() != InstanceState.ACTIVE_DISABLED)) {
            source.sendFailure(Component.literal("请先驾驶或召唤自己的载具。"));
            return 0;
        }
        VehicleDefinition definition = DefinitionManager.current().get(instance.definitionId()).orElse(null);
        if (definition == null) {
            source.sendFailure(Component.literal("当前载具的载具包不可用。"));
            return 0;
        }
        if (runtime == null) {
            runtime = VehicleRuntimeRegistry.find(findProxy(source.getServer(), instance.instanceId()));
        }
        float fuel = definition.fuelEnabled() ? definition.fuelCapacity() : 0f;
        float health = definition.maxHealth();
        if (runtime != null) {
            runtime.setFuel(fuel);
            runtime.setHealth(health);
        } else {
            instance.setFuel(fuel);
            instance.setHealth(health);
        }
        store.put(instance);
        refreshGarage(player);
        LOGGER.info("event=admin.restore actor={} instance={} def={} fuel={} health={}",
                source.getTextName(), instance.instanceId(), definition.id(), instance.fuel(), instance.health());
        source.sendSuccess(() -> Component.literal(definition.displayName() + " 的燃料与耐久已补满。"), false);
        return 1;
    }

    private static void refreshGarage(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, GuiStatePayload.TYPE)) {
            ServerPlayNetworking.send(player, VehicleService.buildStateForPlayer(player, ""));
        }
    }

    private static int remove(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        UUID instanceId = parseUuid(CommandInput.unwrapQuotes(
                StringArgumentType.getString(context, "instanceId")));
        if (instanceId == null) {
            source.sendFailure(Component.literal("Invalid instance UUID."));
            return 0;
        }
        VehicleStore store = store(source);
        if (store == null) {
            source.sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        VehicleInstance instance = store.instance(instanceId).orElse(null);
        if (instance == null) {
            source.sendFailure(Component.literal("Unknown instance: " + instanceId));
            return 0;
        }
        if (!instance.owner().equals(target.getUUID())) {
            source.sendFailure(Component.literal("Instance does not belong to "
                    + target.getScoreboardName()));
            return 0;
        }
        Entity proxy = findProxy(source.getServer(), instanceId);
        if (proxy != null) {
            if (target.getVehicle() == proxy) {
                target.stopRiding();
            }
            proxy.ejectPassengers();
            VehicleRuntimeRegistry.despawn(proxy, ProxyRemovePayload.REASON_DESPAWN);
        }
        store.remove(instanceId);
        store.setDirty();
        LOGGER.info("event=admin.remove actor={} target={} instance={} def={} proxy={}",
                source.getTextName(), target.getScoreboardName(), instanceId,
                instance.definitionId(), proxy != null);
        source.sendSuccess(() -> Component.literal("Removed instance " + instanceId
                + " (" + instance.definitionId() + ") from " + target.getScoreboardName()), true);
        return 1;
    }

    private static int summon(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        UUID instanceId = parseUuid(CommandInput.unwrapQuotes(
                StringArgumentType.getString(context, "instanceId")));
        if (instanceId == null) {
            source.sendFailure(Component.literal("Invalid instance UUID."));
            return 0;
        }
        VehicleStore store = store(source);
        if (store == null) {
            source.sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        VehicleInstance instance = store.instance(instanceId).orElse(null);
        if (instance == null || !instance.owner().equals(target.getUUID())) {
            source.sendFailure(Component.literal("Instance not owned by "
                    + target.getScoreboardName()));
            return 0;
        }
        if (instance.state() != InstanceState.STORED) {
            source.sendFailure(Component.literal("Instance is already active."));
            return 0;
        }
        VehicleDefinition definition = DefinitionManager.current()
                .get(instance.definitionId()).orElse(null);
        if (definition == null) {
            source.sendFailure(Component.literal("Unknown definition: "
                    + instance.definitionId()));
            return 0;
        }
        Entity proxy = ProxyEntityController.spawnForInstance(target, instance, definition);
        if (proxy == null) {
            source.sendFailure(Component.literal("Could not summon proxy entity."));
            return 0;
        }
        instance.stats().incrementSummonCount();
        instance.touch(System.currentTimeMillis());
        store.put(instance);
        store.setDirty();
        LOGGER.info("event=admin.summon actor={} target={} instance={} def={} proxy={}",
                source.getTextName(), target.getScoreboardName(), instanceId,
                instance.definitionId(), proxy.getId());
        source.sendSuccess(() -> Component.literal("Summoned " + instance.definitionId()
                + " for " + target.getScoreboardName()), true);
        return 1;
    }

    private static int storeActive(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        VehicleStore store = store(context.getSource());
        if (store == null) {
            context.getSource().sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        Optional<VehicleInstance> active = store.activeForOwner(target.getUUID());
        if (active.isEmpty()) {
            context.getSource().sendFailure(Component.literal("No active vehicle for "
                    + target.getScoreboardName()));
            return 0;
        }
        return storeInstance(context, target, active.get());
    }

    private static int storeInstance(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        UUID instanceId = parseUuid(CommandInput.unwrapQuotes(
                StringArgumentType.getString(context, "instanceId")));
        if (instanceId == null) {
            context.getSource().sendFailure(Component.literal("Invalid instance UUID."));
            return 0;
        }
        VehicleStore store = store(context.getSource());
        if (store == null) {
            context.getSource().sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        VehicleInstance instance = store.instance(instanceId).orElse(null);
        if (instance == null || !instance.owner().equals(target.getUUID())) {
            context.getSource().sendFailure(Component.literal("Instance not owned by "
                    + target.getScoreboardName()));
            return 0;
        }
        return storeInstance(context, target, instance);
    }

    private static int storeInstance(CommandContext<CommandSourceStack> context,
                                     ServerPlayer target, VehicleInstance instance) {
        CommandSourceStack source = context.getSource();
        if (instance.state() != InstanceState.ACTIVE
                && instance.state() != InstanceState.ACTIVE_DISABLED) {
            source.sendFailure(Component.literal("Instance is not active: " + instance.instanceId()));
            return 0;
        }
        Entity proxy = findProxy(source.getServer(), instance.instanceId());
        if (proxy != null) {
            if (target.getVehicle() == proxy) {
                target.stopRiding();
            }
            proxy.ejectPassengers();
        }
        ServerLevel level = proxyLevel(source.getServer(), instance, target.level());
        VehicleRuntimeRegistry.storeVehicle(level, instance);
        VehicleStore store = store(source);
        if (store != null) {
            store.setDirty();
        }
        LOGGER.info("event=admin.store actor={} target={} instance={} def={}",
                source.getTextName(), target.getScoreboardName(), instance.instanceId(),
                instance.definitionId());
        source.sendSuccess(() -> Component.literal("Stored " + instance.definitionId()
                + " (" + instance.instanceId() + ") for " + target.getScoreboardName()), true);
        return 1;
    }

    private static VehicleStore store(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        return server == null ? null : VehicleStoreManager.get(server);
    }

    private static Entity findProxy(MinecraftServer server, UUID instanceId) {
        if (server == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity proxy = VehicleRuntimeRegistry.findProxyByInstance(level, instanceId);
            if (proxy != null) {
                return proxy;
            }
        }
        return null;
    }

    private static ServerLevel proxyLevel(MinecraftServer server, VehicleInstance instance,
                                          ServerLevel fallback) {
        if (server != null && instance.dimension() != null && !instance.dimension().isBlank()) {
            for (ServerLevel level : server.getAllLevels()) {
                if (instance.dimension().equals(level.dimension().identifier().toString())) {
                    return level;
                }
            }
        }
        return fallback;
    }

    private static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}