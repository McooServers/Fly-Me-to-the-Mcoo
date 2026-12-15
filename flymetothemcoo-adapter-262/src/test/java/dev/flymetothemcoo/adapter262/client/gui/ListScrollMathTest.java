package dev.flymetothemcoo.adapter262.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure scrolling math for the vehicle list modal (P6-8 batch 14). */
class ListScrollMathTest {
    private static final float EPSILON = 1.0E-3f;
    private static final float VIEWPORT = 296f;
    private static final float FIRST_ROW_Y = 6f;
    private static final float ROW_STRIDE = 132f;
    private static final float CARD_HEIGHT = 116f;
    private static final float BOTTOM_PAD = 6f;
    private static final float WHEEL_STEP = 40f;

    @Test
    void clampScrollKeepsTheOffsetInsideTheViewport() {
        assertEquals(0f, ListScrollMath.clampScroll(-50f, 96f), EPSILON);
        assertEquals(96f, ListScrollMath.clampScroll(500f, 96f), EPSILON);
        assertEquals(42f, ListScrollMath.clampScroll(42f, 96f), EPSILON);
        assertEquals(0f, ListScrollMath.clampScroll(Float.NaN, 96f), EPSILON);
        assertEquals(0f, ListScrollMath.clampScroll(20f, Float.NaN), EPSILON,
                "a non-finite max means no scrollable content");
        assertEquals(0f, ListScrollMath.clampScroll(20f, -10f), EPSILON);
    }

    @Test
    void wheelNotchesStepSmoothlyInsteadOfFlippingPages() {
        assertEquals(40f, ListScrollMath.wheelTarget(0f, -1, WHEEL_STEP, 96f), EPSILON);
        assertEquals(0f, ListScrollMath.wheelTarget(40f, 1, WHEEL_STEP, 96f), EPSILON);
        assertEquals(80f, ListScrollMath.wheelTarget(40f, -1, WHEEL_STEP, 96f), EPSILON);
        assertEquals(96f, ListScrollMath.wheelTarget(80f, -1, WHEEL_STEP, 96f), EPSILON,
                "wheel stepping must clamp at the bottom");
        assertEquals(0f, ListScrollMath.wheelTarget(0f, 1, WHEEL_STEP, 96f), EPSILON,
                "wheel up at the top must stay at zero");
        assertEquals(40f, ListScrollMath.wheelTarget(Float.NaN, -1, WHEEL_STEP, 96f), EPSILON,
                "a non-finite offset recovers to zero before applying the notch");
    }

    @Test
    void exponentialApproachConvergesWithoutOvershoot() {
        float value = 0f;
        for (int frame = 0; frame < 120; frame++) {
            float next = ListScrollMath.approach(value, 96f, 1f / 60f, 22f, 0.05f);
            assertTrue(next >= value, "approach must never move away from a higher target");
            assertTrue(next <= 96f + EPSILON, "approach must never overshoot the target");
            value = next;
        }
        assertEquals(96f, value, EPSILON);

        assertEquals(96f, ListScrollMath.approach(95.99f, 96f, 1f / 60f, 22f, 0.05f), EPSILON,
                "the final sub-epsilon distance snaps exactly onto the target");
        assertEquals(12f, ListScrollMath.approach(12f, 96f, 0f, 22f, 0.05f), EPSILON,
                "a zero frame delta leaves the offset untouched");
        assertEquals(0f, ListScrollMath.approach(12f, Float.NaN, 1f / 60f, 22f, 0.05f), EPSILON);
    }

    @Test
    void rowsTwoAndThreeMapToTheExpectedContentAndMaxScroll() {
        float twoRows = ListScrollMath.contentHeight(2, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                BOTTOM_PAD);
        assertEquals(260f, twoRows, EPSILON, "two card rows fit the 296px viewport");
        assertEquals(0f, ListScrollMath.maxScroll(2, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                BOTTOM_PAD, VIEWPORT), EPSILON);

        float threeRows = ListScrollMath.contentHeight(3, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                BOTTOM_PAD);
        assertEquals(392f, threeRows, EPSILON);
        assertEquals(96f, ListScrollMath.maxScroll(3, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                BOTTOM_PAD, VIEWPORT), EPSILON, "the third row must scroll in continuously");

        assertEquals(0f, ListScrollMath.contentHeight(0, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                BOTTOM_PAD), EPSILON);
        assertEquals(0f, ListScrollMath.maxScroll(0, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                BOTTOM_PAD, VIEWPORT), EPSILON);
    }

    @Test
    void thumbGeometryIsProportionalAndInvertible() {
        assertEquals(VIEWPORT, ListScrollMath.thumbHeight(VIEWPORT, VIEWPORT, 0f, 24f), EPSILON,
                "a non-scrollable list uses the full track height");
        float thumb = ListScrollMath.thumbHeight(VIEWPORT, VIEWPORT, 96f, 24f);
        assertEquals(VIEWPORT * VIEWPORT / (VIEWPORT + 96f), thumb, EPSILON);
        assertTrue(thumb >= 24f);
        assertEquals(24f, ListScrollMath.thumbHeight(VIEWPORT, VIEWPORT, 100000f, 24f), EPSILON,
                "the thumb never shrinks below the minimum hit size");

        float trackTop = 8f;
        float top = ListScrollMath.thumbTop(trackTop, VIEWPORT, thumb, 48f, 96f);
        assertEquals(trackTop + (VIEWPORT - thumb) * 0.5f, top, EPSILON);
        assertEquals(48f, ListScrollMath.scrollForThumbTop(top, trackTop, VIEWPORT, thumb, 96f),
                EPSILON, "dragging the thumb halfway maps back to half of the offset");
        assertEquals(96f, ListScrollMath.scrollForThumbTop(trackTop + VIEWPORT, trackTop,
                VIEWPORT, thumb, 96f), EPSILON, "dragging past the track clamps to the bottom");
        assertEquals(0f, ListScrollMath.scrollForThumbTop(trackTop - 50f, trackTop, VIEWPORT,
                thumb, 96f), EPSILON);
    }

    @Test
    void visibleRowWindowCoversPartialCardsAtBothEdges() {
        assertEquals(0, ListScrollMath.firstVisibleRow(0f, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT, 3));
        assertEquals(2, ListScrollMath.lastVisibleRow(0f, FIRST_ROW_Y, ROW_STRIDE, VIEWPORT, 3),
                "at rest the third row already shows a 26px sliver above the search row");

        assertEquals(0, ListScrollMath.firstVisibleRow(20f, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT, 3),
                "partial top row still counts as visible");
        assertEquals(2, ListScrollMath.lastVisibleRow(96f, FIRST_ROW_Y, ROW_STRIDE, VIEWPORT, 3),
                "at the bottom the third row is visible");
        assertEquals(0, ListScrollMath.firstVisibleRow(96f, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT, 3),
                "the first row keeps a visible bottom sliver at the bottom offset");

        assertEquals(2, ListScrollMath.firstVisibleRow(500f, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT,
                3), "an out-of-range offset clamps the window onto the last row");
        assertEquals(2, ListScrollMath.lastVisibleRow(500f, FIRST_ROW_Y, ROW_STRIDE, VIEWPORT, 3));
        assertEquals(-1, ListScrollMath.lastVisibleRow(0f, FIRST_ROW_Y, ROW_STRIDE, VIEWPORT, 0));
        assertFalse(ListScrollMath.firstVisibleRow(0f, FIRST_ROW_Y, ROW_STRIDE, CARD_HEIGHT, 0) > 0);
    }
}