package dev.flymetothemcoo.core;

/**
 * Mutable per-instance lifetime statistics persisted in {@code vehicles.dat} schema v3
 * ({@code VEHICLE_PACK_SPEC.md} §7.2.1). Only the server mutates these values.
 */
public final class VehicleInstanceStats {
    private double distanceTraveled;
    private double fuelConsumed;
    private long repairMaterialsUsed;
    private int refuelCount;
    private int summonCount;
    private int repairCount;

    public VehicleInstanceStats() {
    }

    public VehicleInstanceStats(double distanceTraveled, double fuelConsumed, long repairMaterialsUsed,
                                int refuelCount, int summonCount, int repairCount) {
        this.distanceTraveled = finiteNonNegative(distanceTraveled);
        this.fuelConsumed = finiteNonNegative(fuelConsumed);
        this.repairMaterialsUsed = Math.max(0L, repairMaterialsUsed);
        this.refuelCount = Math.max(0, refuelCount);
        this.summonCount = Math.max(0, summonCount);
        this.repairCount = Math.max(0, repairCount);
    }

    public double distanceTraveled() {
        return distanceTraveled;
    }

    public double fuelConsumed() {
        return fuelConsumed;
    }

    public long repairMaterialsUsed() {
        return repairMaterialsUsed;
    }

    public int refuelCount() {
        return refuelCount;
    }

    public int summonCount() {
        return summonCount;
    }

    public int repairCount() {
        return repairCount;
    }

    public void addDistance(double blocks) {
        if (Double.isFinite(blocks) && blocks > 0.0) {
            distanceTraveled += blocks;
        }
    }

    public void addFuelConsumed(double amount) {
        if (Double.isFinite(amount) && amount > 0.0) {
            fuelConsumed += amount;
        }
    }

    public void addRepairMaterialsUsed(long amount) {
        if (amount > 0L) {
            repairMaterialsUsed += amount;
        }
    }

    public void incrementRefuelCount() {
        refuelCount = increment(refuelCount);
    }

    public void incrementSummonCount() {
        summonCount = increment(summonCount);
    }

    public void incrementRepairCount() {
        repairCount = increment(repairCount);
    }

    public VehicleInstanceStats copy() {
        return new VehicleInstanceStats(distanceTraveled, fuelConsumed, repairMaterialsUsed,
                refuelCount, summonCount, repairCount);
    }

    private static double finiteNonNegative(double value) {
        return Double.isFinite(value) ? Math.max(0.0, value) : 0.0;
    }

    private static int increment(int value) {
        return value == Integer.MAX_VALUE ? value : value + 1;
    }
}