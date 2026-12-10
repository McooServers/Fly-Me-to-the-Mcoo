package dev.flymetothemcoo.adapter262.mixin;

import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.proxy.EntityProxyAccess;
import dev.flymetothemcoo.adapter262.proxy.ProxyClientHooks;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityDimensionsMixin implements EntityProxyAccess {
    @Shadow
    protected abstract void setRot(float yaw, float pitch);

    @Unique
    private EntityDimensions flyme$customDimensions;

    @Unique
    private boolean flyme$hasCustomSeat;

    @Unique
    private float flyme$seatX;

    @Unique
    private float flyme$seatY;

    @Unique
    private float flyme$seatZ;

    @Unique
    private boolean flyme$hasAttitude;

    @Unique
    private float flyme$flightYaw;

    @Unique
    private float flyme$flightPrevYaw;

    @Unique
    private float flyme$flightPitch;

    @Unique
    private float flyme$flightRoll;

    @Override
    public void flyme$setCustomDimensions(float width, float height, float eyeHeight) {
        this.flyme$customDimensions = EntityDimensions.fixed(width, height).withEyeHeight(eyeHeight);
    }

    @Override
    public boolean flyme$hasCustomDimensions() {
        return this.flyme$customDimensions != null;
    }

    @Override
    public EntityDimensions flyme$getCustomDimensions() {
        return this.flyme$customDimensions;
    }

    @Override
    public void flyme$setSeatOffset(float x, float y, float z) {
        this.flyme$seatX = x;
        this.flyme$seatY = y;
        this.flyme$seatZ = z;
        this.flyme$hasCustomSeat = true;
    }

    @Override
    public boolean flyme$hasCustomSeat() {
        return this.flyme$hasCustomSeat;
    }

    @Override
    public float flyme$seatX() {
        return this.flyme$seatX;
    }

    @Override
    public float flyme$seatY() {
        return this.flyme$seatY;
    }

    @Override
    public float flyme$seatZ() {
        return this.flyme$seatZ;
    }

    @Override
    public void flyme$setFlightAttitude(float yaw, float pitch, float roll) {
        this.flyme$flightPrevYaw = this.flyme$hasAttitude ? this.flyme$flightYaw : yaw;
        this.flyme$flightYaw = yaw;
        this.flyme$flightPitch = pitch;
        this.flyme$flightRoll = roll;
        this.flyme$hasAttitude = true;
    }

    @Override
    public float flyme$flightYaw() {
        return this.flyme$flightYaw;
    }

    @Override
    public float flyme$flightPitch() {
        return this.flyme$flightPitch;
    }

    @Override
    public float flyme$flightRoll() {
        return this.flyme$flightRoll;
    }

    @Override
    public void flyme$setRot(float yaw, float pitch) {
        setRot(yaw, pitch);
    }

    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void flyme$overrideEntityDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (this.flyme$customDimensions != null) {
            cir.setReturnValue(this.flyme$customDimensions);
        }
    }

    @Inject(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At("HEAD"), cancellable = true)
    private void flyme$positionProxyRider(Entity passenger, Entity.MoveFunction positionUpdater, CallbackInfo ci) {
        if (!this.flyme$hasCustomSeat) {
            return;
        }
        Entity self = (Entity) (Object) this;
        float yaw = this.flyme$hasAttitude ? this.flyme$flightYaw : self.getYRot();
        float pitch = this.flyme$hasAttitude ? this.flyme$flightPitch : self.getXRot();
        float roll = this.flyme$hasAttitude ? this.flyme$flightRoll : 0.0f;

        Matrix4f transform = new Matrix4f();
        transform.translate((float) self.getX(), (float) self.getY(), (float) self.getZ());
        transform.rotate(Axis.YP.rotationDegrees(-yaw));
        transform.rotate(Axis.XP.rotationDegrees(pitch));
        transform.rotate(Axis.ZP.rotationDegrees(roll));

        Vec3 attachment = passenger.getVehicleAttachmentPoint(self);
        float rx = this.flyme$seatX - (float) attachment.x;
        float ry = this.flyme$seatY - (float) attachment.y;
        float rz = this.flyme$seatZ - (float) attachment.z;

        Vector4f worldPos = transform.transform(new Vector4f(rx, ry, rz, 1.0f));
        passenger.setPos(worldPos.x, worldPos.y, worldPos.z);

        if (!ProxyClientHooks.isSeatYawSuppressed(self, passenger)) {
            float deltaYaw = this.flyme$hasAttitude
                    ? Mth.wrapDegrees(this.flyme$flightYaw - this.flyme$flightPrevYaw)
                    : Mth.wrapDegrees(self.getYRot() - self.yRotO);
            passenger.setYRot(passenger.getYRot() + deltaYaw);
            passenger.setYHeadRot(passenger.getYHeadRot() + deltaYaw);
        }
        flyme$copyEntityData(self, passenger, yaw);

        positionUpdater.accept(passenger, worldPos.x, worldPos.y, worldPos.z);
        ci.cancel();
    }

    /**
     * IA {@code VehicleEntity#copyEntityData}: the rider's body follows the smoothed vehicle yaw,
     * while the relative head yaw is clamped so the player model stays seated inside the hull.
     */
    private static void flyme$copyEntityData(Entity self, Entity passenger, float vehicleYaw) {
        float relativeYaw = Mth.wrapDegrees(passenger.getYRot() - vehicleYaw);
        passenger.setYBodyRot(vehicleYaw);
        if (ProxyClientHooks.isSeatYawSuppressed(self, passenger)) {
            float headYaw = Mth.clamp(relativeYaw, -85.0f, 85.0f);
            passenger.setYHeadRot(vehicleYaw + headYaw);
            return;
        }
        float clamped = Mth.clamp(relativeYaw, -105.0f, 105.0f);
        passenger.yRotO += clamped - relativeYaw;
        passenger.setYRot(passenger.getYRot() + clamped - relativeYaw);
        passenger.setYHeadRot(passenger.getYRot());
    }
}
