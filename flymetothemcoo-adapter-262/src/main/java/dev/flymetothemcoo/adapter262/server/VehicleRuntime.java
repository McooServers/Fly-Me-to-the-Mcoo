package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.FlyMeToTheMcooMod;
import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleMotion;
import dev.flymetothemcoo.core.VehicleState;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VehicleRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/physics");
    private static final float TICK_SECONDS = 0.05f;
    private static final int HUD_INTERVAL = 2;
    private static final int INPUT_TIMEOUT_TICKS = 4;
    private static final AtomicBoolean ROTATION_FAILURE_LOGGED = new AtomicBoolean();
    private static final Method SET_ROT = resolveSetRot();

    private final Entity proxy;
    private final VehicleInstance instance;
    private final VehicleDefinition definition;
    private final UUID owner;
    private final VehicleMotion motion;
    private VehicleInput lastInput = VehicleInput.idle(0);
    private int lastSeq;
    private int ticksSinceInput = INPUT_TIMEOUT_TICKS + 1;
    private int hudTicker;
    private VehicleInput debugInput;
    private int debugTicks;
    private boolean dirty;

    VehicleRuntime(Entity proxy, VehicleInstance instance, VehicleDefinition definition) {
        this.proxy = proxy;
        this.instance = instance;
        this.definition = definition;
        this.owner = instance.owner();
        this.motion = new VehicleMotion(definition.physics(),
                instance.x(), instance.y(), instance.z(),
                instance.yaw(), instance.pitch(), 0f, 0.0, 0.0, 0.0,
                instance.fuel(), instance.health());
    }

    public UUID owner() {
        return owner;
    }

    public Entity proxy() {
        return proxy;
    }

    public VehicleInstance instance() {
        return instance;
    }

    public VehicleDefinition definition() {
        return definition;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        dirty = false;
    }

    void applyInput(VehicleInput input) {
        VehicleInput clamped = input.clamped();
        if (clamped.seq() <= lastSeq) {
            return;
        }
        lastSeq = clamped.seq();
        lastInput = clamped;
        ticksSinceInput = 0;
    }

    void debugInput(VehicleInput input, int ticks) {
        debugInput = input.clamped();
        debugTicks = Math.max(1, ticks);
    }

    void addFuel(float amount) {
        motion.addFuel(amount);
        syncInstance();
        dirty = true;
    }

    void setFuel(float amount) {
        motion.setFuel(amount);
        syncInstance();
        dirty = true;
    }

    void setHealth(float amount) {
        motion.setHealth(amount);
        syncInstance();
        dirty = true;
    }

    VehicleState snapshot() {
        return motion.snapshot();
    }

    boolean isRemoved() {
        return proxy.isRemoved();
    }

    boolean tick() {
        if (proxy.isRemoved()) {
            return false;
        }
        if (!(proxy.level() instanceof ServerLevel level)) {
            return true;
        }

        ServerPlayer pilot = proxy.getFirstPassenger() instanceof ServerPlayer player
                && owner.equals(player.getUUID()) ? player : null;

        VehicleInput input;
        if (debugTicks > 0 && debugInput != null) {
            input = debugInput;
            debugTicks--;
        } else if (pilot != null && ticksSinceInput <= INPUT_TIMEOUT_TICKS) {
            input = lastInput;
        } else {
            input = VehicleInput.idle(lastSeq);
        }

        ticksSinceInput++;
        motion.step(input, TICK_SECONDS);
        clampToTerrain(level);
        applyToEntity();
        syncInstance();
        dirty = true;
        tickHud(pilot);
        return true;
    }

    private void syncInstance() {
        instance.setPosition(motion.x(), motion.y(), motion.z());
        instance.setRotation(motion.yaw(), motion.pitch());
        instance.setFuel(motion.fuel());
        instance.setHealth(motion.health());
    }

    private void clampToTerrain(ServerLevel level) {
        int blockX = Mth.floor(motion.x());
        int blockZ = Mth.floor(motion.z());
        if (!level.hasChunk(blockX >> 4, blockZ >> 4)) {
            return;
        }
        int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
        motion.clampToGround(height + 0.5);
    }

    private void applyToEntity() {
        proxy.setPos(motion.x(), motion.y(), motion.z());
        if (SET_ROT != null) {
            try {
                SET_ROT.invoke(proxy, motion.yaw(), motion.pitch());
            } catch (ReflectiveOperationException exception) {
                if (ROTATION_FAILURE_LOGGED.compareAndSet(false, true)) {
                    LOGGER.warn("Could not set proxy rotation via setRot", exception);
                }
            }
        } else {
            proxy.setYHeadRot(motion.yaw());
        }
        proxy.setDeltaMovement(motion.velocityX(), motion.velocityY(), motion.velocityZ());
    }

    private void tickHud(ServerPlayer pilot) {
        if (++hudTicker % HUD_INTERVAL != 0 || pilot == null) {
            return;
        }
        if (!ServerPlayNetworking.canSend(pilot, VehicleNetworking.HudPayload.TYPE)) {
            return;
        }
        VehicleState state = motion.snapshot();
        ServerPlayNetworking.send(pilot, new VehicleNetworking.HudPayload(
                (float) state.speed(), state.fuel(), state.maxFuel(), state.health(),
                state.maxHealth(), state.powered()));
    }

    private static Method resolveSetRot() {
        try {
            Method method = Entity.class.getDeclaredMethod("setRot", float.class, float.class);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException exception) {
            return null;
        }
    }
}