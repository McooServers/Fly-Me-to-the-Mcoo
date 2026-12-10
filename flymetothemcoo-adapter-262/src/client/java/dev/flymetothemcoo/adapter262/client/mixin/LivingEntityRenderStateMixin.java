package dev.flymetothemcoo.adapter262.client.mixin;

import dev.flymetothemcoo.adapter262.client.render.PassengerLivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public class LivingEntityRenderStateMixin implements PassengerLivingEntityRenderState {
    @Unique
    private boolean flyme$hasVehicleAttitude;

    @Unique
    private float flyme$vehicleYaw;

    @Unique
    private float flyme$vehiclePitch;

    @Unique
    private float flyme$vehicleRoll;

    @Override
    public void flyme$setVehicleAttitude(float yaw, float pitch, float roll) {
        this.flyme$vehicleYaw = yaw;
        this.flyme$vehiclePitch = pitch;
        this.flyme$vehicleRoll = roll;
        this.flyme$hasVehicleAttitude = true;
    }

    @Override
    public void flyme$clearVehicleAttitude() {
        this.flyme$hasVehicleAttitude = false;
    }

    @Override
    public boolean flyme$hasVehicleAttitude() {
        return flyme$hasVehicleAttitude;
    }

    @Override
    public float flyme$vehicleYaw() {
        return flyme$vehicleYaw;
    }

    @Override
    public float flyme$vehiclePitch() {
        return flyme$vehiclePitch;
    }

    @Override
    public float flyme$vehicleRoll() {
        return flyme$vehicleRoll;
    }
}