package dev.flymetothemcoo.adapter262.client.render;

/**
 * Extra per-frame vehicle attitude carried on {@code LivingEntityRenderState}. Ported from IA
 * 26.2 {@code PassengerLivingEntityRenderState} (GPL-3.0).
 */
public interface PassengerLivingEntityRenderState {
    void flyme$setVehicleAttitude(float yaw, float pitch, float roll);

    void flyme$clearVehicleAttitude();

    boolean flyme$hasVehicleAttitude();

    float flyme$vehicleYaw();

    float flyme$vehiclePitch();

    float flyme$vehicleRoll();
}