package dev.flymetothemcoo.core.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Regression coverage for the side-step dismount locator: the pilot must leave beside the hull and
 * must never be lifted onto a tall helicopter's roof/rotor.
 */
class ProxyDismountLocatorTest {
    private static final double HULL_Y = 80.0;
    private static final double WIDTH = 1.75;
    private static final double LATERAL = Math.max(1.2, WIDTH * 0.5 + 0.55);

    @Test
    void flatGroundDismountsLeftSideAtHullBottom() {
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                10.0, HULL_Y, -4.0, 0.0f, WIDTH,
                (x, feetY, z) -> true,
                (x, z, minY, maxY) -> HULL_Y);
        assertEquals(10.0 - LATERAL, point.x(), 1.0E-9, "left door side must be preferred");
        assertEquals(-4.0, point.z(), 1.0E-9);
        assertEquals(HULL_Y, point.y(), 1.0E-9);
    }

    @Test
    void blockedLeftSideFallsThroughToTheRightSide() {
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                0.0, HULL_Y, 0.0, 0.0f, WIDTH,
                (x, feetY, z) -> x >= 0.0,
                (x, z, minY, maxY) -> HULL_Y);
        assertEquals(LATERAL, point.x(), 1.0E-9);
        assertEquals(HULL_Y, point.y(), 1.0E-9);
    }

    @Test
    void airborneExitUsesHullBottomNeverTheRoof() {
        double hullHeight = 4.0;
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                0.0, HULL_Y, 0.0, 0.0f, WIDTH,
                (x, feetY, z) -> true,
                (x, z, minY, maxY) -> Double.NaN);
        assertEquals(HULL_Y, point.y(), 1.0E-9, "airborne exit must stay at the hull bottom");
        assertTrue(point.y() < HULL_Y + hullHeight,
                "must never pick the roof/rotor height");
    }

    @Test
    void dismountNeverReturnsMoreThanHalfABlockAboveHullBottom() {
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                0.0, HULL_Y, 0.0, 30.0f, WIDTH,
                (x, feetY, z) -> true,
                (x, z, minY, maxY) -> maxY + 10.0);
        assertTrue(point.y() <= HULL_Y + ProxyDismountLocator.MAX_UPWARD_OFFSET + 1.0E-9,
                "support far above the vehicle must be ignored, got " + point.y());
        assertEquals(HULL_Y, point.y(), 1.0E-9);
    }

    @Test
    void lowStepIsAcceptedAndKeepsFeetInsideTheVerticalWindow() {
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                0.0, HULL_Y, 0.0, 90.0f, WIDTH,
                (x, feetY, z) -> true,
                (x, z, minY, maxY) -> HULL_Y - 0.5);
        assertEquals(HULL_Y - 0.5, point.y(), 1.0E-9);
        assertEquals(LATERAL, Math.hypot(point.x(), point.z()), 1.0E-9);
    }

    @Test
    void fullyWalledVehicleFallsBackToTheHullCentre() {
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                1.0, HULL_Y, 2.0, 0.0f, WIDTH,
                (x, feetY, z) -> false,
                (x, z, minY, maxY) -> HULL_Y);
        assertEquals(1.0, point.x(), 1.0E-9);
        assertEquals(HULL_Y, point.y(), 1.0E-9);
        assertEquals(2.0, point.z(), 1.0E-9);
    }

    @Test
    void narrowVehicleKeepsTheMinimumSideDistance() {
        ProxyDismountLocator.Position point = ProxyDismountLocator.find(
                0.0, HULL_Y, 0.0, 0.0f, 0.5,
                (x, feetY, z) -> true,
                (x, z, minY, maxY) -> HULL_Y);
        assertEquals(ProxyDismountLocator.MIN_LATERAL_DISTANCE, Math.abs(point.x()), 1.0E-9);
    }
}