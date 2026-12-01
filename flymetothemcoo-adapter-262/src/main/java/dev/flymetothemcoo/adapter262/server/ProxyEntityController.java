package dev.flymetothemcoo.adapter262.server;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.flymetothemcoo.adapter262.definition.DefinitionManager;
import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.adapter262.store.VehicleStoreManager;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.ProxyTags;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleProfile;
import dev.flymetothemcoo.core.VehicleState;
import dev.flymetothemcoo.core.VehicleType;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import net.minecraft.world.scores.TeamColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ProxyEntityController {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/proxy");
    private static final String AIR_TEAM = FlyMeToTheMcoo.MOD_ID + "_air";
    private static final String GROUND_TEAM = FlyMeToTheMcoo.MOD_ID + "_ground";
    private static final Set<Entity> PROXIES = new HashSet<>();

    private ProxyEntityController() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
                dispatcher.register(Commands.literal(FlyMeToTheMcoo.MOD_ID)
                        .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
                        .then(Commands.literal("proxy")
                                .then(Commands.literal("air").executes(context -> spawnDebug(context.getSource(), true)))
                                .then(Commands.literal("ground").executes(context -> spawnDebug(context.getSource(), false))))
                        .then(Commands.literal("fuel")
                                .then(Commands.literal("add")
                                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0.1f, 10000f))
                                                .executes(context -> addFuel(context.getSource(),
                                                        FloatArgumentType.getFloat(context, "amount")))))
                                .then(Commands.literal("set")
                                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0f, 10000f))
                                                .executes(context -> setFuel(context.getSource(),
                                                        FloatArgumentType.getFloat(context, "amount"))))))
                        .then(Commands.literal("drive")
                                .then(Commands.argument("throttle", FloatArgumentType.floatArg(-1f, 1f))
                                        .then(Commands.argument("steer", FloatArgumentType.floatArg(-1f, 1f))
                                                .then(Commands.argument("pitch", FloatArgumentType.floatArg(-1f, 1f))
                                                        .then(Commands.argument("ticks",
                                                                        IntegerArgumentType.integer(1, 600))
                                                                .executes(context -> debugDrive(
                                                                        context.getSource(),
                                                                        FloatArgumentType.getFloat(context, "throttle"),
                                                                        FloatArgumentType.getFloat(context, "steer"),
                                                                        FloatArgumentType.getFloat(context, "pitch"),
                                                                        IntegerArgumentType.getInteger(context,
                                                                                "ticks"))))))))
                        .then(Commands.literal("state").executes(context ->
                                reportState(context.getSource())))
                        .then(Commands.literal("damage")
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(0.1f, 10000f))
                                        .executes(context -> damage(context.getSource(),
                                                FloatArgumentType.getFloat(context, "amount")))))
                        .then(Commands.literal("reload").executes(context ->
                                reloadDefinitions(context.getSource())))));

        UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide() || !ProxyTags.isProxy(entity.entityTags())) {
                return InteractionResult.PASS;
            }

            if (!ProxyTags.isOwner(entity.entityTags(), player.getUUID())) {
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.sendSystemMessage(Component.literal("This vehicle belongs to another player."), true);
                }
                return InteractionResult.FAIL;
            }

            if (player.getVehicle() == entity) {
                return InteractionResult.SUCCESS_SERVER;
            }

            return player.startRiding(entity, true, true)
                    ? InteractionResult.SUCCESS_SERVER
                    : InteractionResult.FAIL;
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !ProxyTags.isProxy(entity.entityTags()));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            PROXIES.removeIf(Entity::isRemoved);
            PROXIES.forEach(ProxyEntityController::lockProxy);
        });

        LOGGER.info("G2 proxy controller registered (owner-only, glowing teams, no registry entries).");
    }

    public static Entity spawnVehicle(ServerPlayer player, VehicleDefinition definition) {
        VehicleInstance instance = VehicleInstance.create(definition.id(), player.getUUID(),
                definition.maxHealth(), definition.physics().fuelCapacity(), "", 0.0, 0.0, 0.0);
        instance.setState(InstanceState.STORED);
        return spawnForInstance(player, instance, definition);
    }

    public static Entity spawnForInstance(ServerPlayer player, VehicleInstance instance,
                                          VehicleDefinition definition) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        if (server == null) {
            return null;
        }
        VehicleStore store = VehicleStoreManager.get(server);
        if (store == null) {
            return null;
        }
        storeVehicle(level, store, player.getUUID());

        Vec3 position = player.position().add(player.getLookAngle().scale(2.0)).add(0.0, 1.0, 0.0);
        instance.setDimension(level.dimension().identifier().toString());
        instance.setPosition(position.x, position.y, position.z);
        instance.setState(InstanceState.ACTIVE);

        Entity proxy = createProxy(level, definition);
        if (proxy == null) {
            return null;
        }
        proxy.setPos(position.x, position.y, position.z);
        proxy.addTag(ProxyTags.instanceTag(instance.instanceId()));
        proxy.addTag(ProxyTags.ownerTag(player.getUUID()));
        store.put(instance);
        level.addFreshEntity(proxy);
        PROXIES.add(proxy);
        VehicleRuntimeRegistry.attach(proxy, instance, definition);
        applyTeam(level, proxy, definition);
        player.startRiding(proxy, true, true);
        return proxy;
    }

    private static void storeVehicle(ServerLevel level, VehicleStore store, UUID owner) {
        Optional<VehicleInstance> active = store.activeForOwner(owner);
        active.ifPresent(instance -> {
            Entity existing = VehicleRuntimeRegistry.findProxyByInstance(level, instance.instanceId());
            if (existing != null) {
                VehicleRuntimeRegistry.despawn(existing);
            }
            instance.setState(InstanceState.STORED);
            store.put(instance);
            LOGGER.info("Auto-stored previous active vehicle {} for owner {}", instance.instanceId(), owner);
        });
    }

    private static Entity createProxy(ServerLevel level, VehicleDefinition definition) {
        Entity proxy = definition.type() == VehicleType.AIR
                ? EntityTypes.HAPPY_GHAST.create(level, EntitySpawnReason.COMMAND)
                : EntityTypes.MINECART.create(level, EntitySpawnReason.COMMAND);
        if (proxy == null) {
            return null;
        }
        if (proxy instanceof HappyGhast ghast && definition.proxyBaby()) {
            ghast.setBaby(true);
            ghast.setAge(-32768);
        }
        if (proxy instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
        }
        lockProxy(proxy);
        proxy.setGlowingTag(true);
        proxy.addTag(ProxyTags.PROXY);
        proxy.addTag(definition.type() == VehicleType.AIR ? ProxyTags.TYPE_AIR : ProxyTags.TYPE_GROUND);

        proxy.setCustomName(Component.literal(ProxyTags.PROXY));
        proxy.setCustomNameVisible(false);
        return proxy;
    }

    private static int spawnDebug(CommandSourceStack source, boolean air) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        VehicleDefinition definition = debugDefinition(air);
        if (definition == null) {
            source.sendFailure(Component.literal("No suitable vehicle definition available."));
            return 0;
        }
        Entity proxy = spawnVehicle(player, definition);
        if (proxy == null) {
            source.sendFailure(Component.literal("Could not create proxy entity."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Summoned " + definition.id() + "."), true);
        return 1;
    }

    private static VehicleDefinition debugDefinition(boolean air) {
        VehicleType type = air ? VehicleType.AIR : VehicleType.GROUND;
        for (VehicleDefinition definition : DefinitionManager.current().all().values()) {
            if (definition.type() == type) {
                return definition;
            }
        }
        VehicleProfile profile = VehicleProfile.defaultAir();
        if (air) {
            return new VehicleDefinition("flymetothemcoo:debug_air", VehicleType.AIR, "Debug Air",
                    "bamboo_hopper.bbmodel", "bamboo_hopper.png", profile, true, 0, List.of(), List.of(),
                    100f, 1f, 1, 10, "minecraft:happy_ghast", true, "red");
        }
        return new VehicleDefinition("flymetothemcoo:debug_ground", VehicleType.GROUND, "Debug Ground",
                "biplane.bbmodel", "biplane.png", profile, false, 0, List.of(), List.of(),
                100f, 1f, 1, 10, "minecraft:minecart", false, "yellow");
    }

    private static int addFuel(CommandSourceStack source, float amount) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        VehicleRuntime runtime = VehicleRuntimeRegistry.current(player);
        if (runtime == null) {
            source.sendFailure(Component.literal("You are not riding a vehicle."));
            return 0;
        }
        runtime.addFuel(amount);
        VehicleState state = runtime.snapshot();
        source.sendSuccess(() -> Component.literal("Fuel: " + Math.round(state.fuel()) + "/"
                + Math.round(state.maxFuel())), true);
        return 1;
    }

    private static int setFuel(CommandSourceStack source, float amount) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        VehicleRuntime runtime = VehicleRuntimeRegistry.current(player);
        if (runtime == null) {
            source.sendFailure(Component.literal("You are not riding a vehicle."));
            return 0;
        }
        runtime.setFuel(amount);
        VehicleState state = runtime.snapshot();
        source.sendSuccess(() -> Component.literal("Fuel: " + Math.round(state.fuel()) + "/"
                + Math.round(state.maxFuel())), true);
        return 1;
    }

    private static int debugDrive(CommandSourceStack source, float throttle, float steer, float pitch,
                                  int ticks) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        VehicleRuntime runtime = VehicleRuntimeRegistry.current(player);
        if (runtime == null) {
            source.sendFailure(Component.literal("You are not riding a vehicle."));
            return 0;
        }
        runtime.debugInput(new VehicleInput(0, throttle, steer, pitch, false), ticks);
        source.sendSuccess(() -> Component.literal("Drive input applied for " + ticks + " ticks."), true);
        return 1;
    }

    private static int reportState(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        VehicleRuntime runtime = VehicleRuntimeRegistry.current(player);
        if (runtime == null) {
            source.sendFailure(Component.literal("You are not riding a vehicle."));
            return 0;
        }
        VehicleState state = runtime.snapshot();
        source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,
                "speed=%.2f fuel=%.1f/%.1f health=%.1f/%.1f powered=%s pos=%.1f,%.1f,%.1f",
                state.speed(), state.fuel(), state.maxFuel(), state.health(), state.maxHealth(),
                state.powered(), state.x(), state.y(), state.z())), false);
        return 1;
    }

    private static int damage(CommandSourceStack source, float amount) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        VehicleStore store = server == null ? null : VehicleStoreManager.get(server);
        if (store == null) {
            source.sendFailure(Component.literal("No vehicle store."));
            return 0;
        }
        var owned = store.ownedBy(player.getUUID());
        if (owned.isEmpty()) {
            source.sendFailure(Component.literal("No vehicle owned."));
            return 0;
        }
        VehicleInstance instance = owned.get(0);
        float next = Math.max(0f, instance.health() - amount);
        instance.setHealth(next);
        store.put(instance);
        Entity proxy = VehicleRuntimeRegistry.findProxyByInstance(level, instance.instanceId());
        if (proxy != null) {
            VehicleRuntime runtime = VehicleRuntimeRegistry.find(proxy);
            if (runtime != null) {
                runtime.setHealth(next);
            }
        }
        var state = VehicleService.process(player,
                new dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiRequestPayload(0,
                        dev.flymetothemcoo.adapter262.net.VehicleProtocol.ACTION_OPEN, "", "", ""));
        if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player,
                dev.flymetothemcoo.adapter262.net.VehicleProtocol.GuiStatePayload.TYPE)) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, state);
        }
        source.sendSuccess(() -> Component.literal("Damaged " + instance.definitionId()
                + " to " + Math.round(next)), true);
        return 1;
    }

    private static int reloadDefinitions(CommandSourceStack source) {
        var registry = DefinitionManager.reload(
                net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir(), LOGGER);
        MinecraftServer server = source.getServer();
        var manifest = VehicleService.buildManifest();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player,
                    dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload.TYPE)) {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, manifest);
            }
        }
        source.sendSuccess(() -> Component.literal("Reloaded " + registry.size()
                + " vehicle definitions."), true);
        return 1;
    }

    private static void lockProxy(Entity entity) {
        if (entity instanceof HappyGhast ghast) {
            ghast.setBaby(true);
            ghast.setAge(-32768);
        }
        if (entity instanceof Mob mob) {
            mob.setNoAi(true);
        }
        entity.setNoGravity(true);
        entity.setSilent(true);
        entity.setInvulnerable(true);
        entity.noPhysics = true;
    }

    private static void applyTeam(Level level, Entity proxy, VehicleDefinition definition) {
        boolean air = definition.type() == VehicleType.AIR;
        Scoreboard scoreboard = level.getScoreboard();
        String teamName = air ? AIR_TEAM : GROUND_TEAM;
        PlayerTeam team = scoreboard.getPlayerTeam(teamName);
        if (team == null) {
            team = scoreboard.addPlayerTeam(teamName);
            team.setColor(Optional.of(air ? TeamColor.RED : TeamColor.YELLOW));
            team.setNameTagVisibility(Team.Visibility.NEVER);
            team.setDeathMessageVisibility(Team.Visibility.NEVER);
            team.setCollisionRule(Team.CollisionRule.NEVER);
            team.setAllowFriendlyFire(false);
        }
        scoreboard.addPlayerToTeam(proxy.getScoreboardName(), team);
    }
}