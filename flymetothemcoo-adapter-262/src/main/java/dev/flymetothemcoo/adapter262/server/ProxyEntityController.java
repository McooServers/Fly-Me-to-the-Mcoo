package dev.flymetothemcoo.adapter262.server;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyTags;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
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

/**
 * G2 proxy entity controller. Uses only vanilla entities and scoreboard tags; registers no registry content.
 */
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
                                .then(Commands.literal("air").executes(context -> spawnFor(context.getSource(), true)))
                                .then(Commands.literal("ground").executes(context -> spawnFor(context.getSource(), false))))));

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

    private static int spawnFor(CommandSourceStack source, boolean air) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Entity proxy = spawn(player, air);
        if (proxy == null) {
            source.sendFailure(Component.literal("Could not create proxy entity."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal("Spawned " + (air ? "air" : "ground") + " proxy."), true);
        return 1;
    }

    /**
     * Spawns a single-driver proxy for the given player and mounts the owner.
     */
    public static Entity spawn(ServerPlayer player, boolean air) {
        ServerLevel level = player.level();
        cleanupPlayerProxies(level, player);
        Entity proxy = air
                ? EntityTypes.HAPPY_GHAST.create(level, EntitySpawnReason.COMMAND)
                : EntityTypes.MINECART.create(level, EntitySpawnReason.COMMAND);
        if (proxy == null) {
            return null;
        }

        if (proxy instanceof HappyGhast ghast) {
            ghast.setBaby(true);
            ghast.setAge(-32768);
        }
        if (proxy instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
        }
        lockProxy(proxy);

        proxy.setNoGravity(true);
        proxy.setSilent(true);
        proxy.setInvulnerable(true);
        proxy.noPhysics = true;
        proxy.setGlowingTag(true);
        proxy.addTag(ProxyTags.PROXY);
        proxy.addTag(air ? ProxyTags.TYPE_AIR : ProxyTags.TYPE_GROUND);
        proxy.addTag(ProxyTags.ownerTag(player.getUUID()));
        // Scoreboard tags are server-side only for client rendering; custom name is synced.
        proxy.setCustomName(Component.literal(ProxyTags.PROXY));
        proxy.setCustomNameVisible(false);

        Vec3 position = player.position().add(player.getLookAngle().scale(2.0)).add(0.0, 1.0, 0.0);
        proxy.setPos(position.x, position.y, position.z);

        level.addFreshEntity(proxy);
        PROXIES.add(proxy);
        applyTeam(level, proxy, air);
        player.startRiding(proxy, true, true);
        return proxy;
    }

    private static void cleanupPlayerProxies(ServerLevel level, ServerPlayer player) {
        for (Entity existing : level.getAllEntities()) {
            if (ProxyTags.isProxy(existing.entityTags())
                    && ProxyTags.isOwner(existing.entityTags(), player.getUUID())) {
                existing.discard();
            }
        }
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

    private static void applyTeam(Level level, Entity proxy, boolean air) {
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