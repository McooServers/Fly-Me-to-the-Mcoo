package dev.flymetothemcoo.adapter262.client.gui;

/**
 * Pure scrolling math shared by {@link VehicleListModal} and the unit tests (P6-8 batch 14).
 *
 * <p>The vehicle list is layout-positioned, not transformed: every card's live frame is derived
 * from one continuous float {@code scrollY}, so the PIP model previews always submit from the
 * same coordinates the cards draw at. These helpers keep clamping, wheel stepping, thumb geometry
 * and visible-row windows free of Minecraft/HiOre dependencies.</p>
 */
final class ListScrollMath {
    private static final float EPSILON = 1.0E-4f;

    private ListScrollMath() {
    }

    /** Clamps a scroll offset into {@code [0, maxScroll]}; non-finite input becomes zero. */
    static float clampScroll(float value, float maxScroll) {
        float max = Float.isFinite(maxScroll) ? Math.max(0f, maxScroll) : 0f;
        float finite = Float.isFinite(value) ? value : 0f;
        return Math.max(0f, Math.min(max, finite));
    }

    /**
     * Applies one wheel notch. Positive {@code wheelDelta} is a scroll-up (HiOre mirrors vanilla
     * {@code mouseScrolled}), so it decreases the offset.
     */
    static float wheelTarget(float current, int wheelDelta, float step, float maxScroll) {
        float safeStep = Float.isFinite(step) && step > 0f ? step : 40f;
        float safeCurrent = Float.isFinite(current) ? current : 0f;
        return clampScroll(safeCurrent - wheelDelta * safeStep, maxScroll);
    }

    /**
     * Exponential approach used by the per-frame smoothing loop. It never overshoots and snaps
     * exactly onto {@code target} once the remaining distance is below {@code snapEpsilon}, so
     * the animated offset cannot jitter forever around the target.
     */
    static float approach(float current, float target, float deltaSeconds, float rate,
                          float snapEpsilon) {
        if (!Float.isFinite(current)) {
            return Float.isFinite(target) ? target : 0f;
        }
        if (!Float.isFinite(target)) {
            return 0f;
        }
        if (!Float.isFinite(deltaSeconds) || deltaSeconds <= 0f) {
            return current;
        }
        float safeRate = Float.isFinite(rate) && rate > 0f ? rate : 1f;
        float alpha = 1f - (float) Math.exp(-safeRate * deltaSeconds);
        float next = current + (target - current) * alpha;
        float epsilon = Float.isFinite(snapEpsilon) ? Math.max(0f, snapEpsilon) : EPSILON;
        return Math.abs(target - next) <= epsilon ? target : next;
    }

    /** Total height of the card stack inside the list viewport. */
    static float contentHeight(int rows, float firstRowY, float rowStride, float cardHeight,
                               float bottomPad) {
        if (rows <= 0) {
            return 0f;
        }
        return firstRowY + (rows - 1) * rowStride + cardHeight + Math.max(0f, bottomPad);
    }

    /** Maximum continuous scroll offset; zero when the stack fits the viewport. */
    static float maxScroll(int rows, float firstRowY, float rowStride, float cardHeight,
                           float bottomPad, float viewportHeight) {
        float content = contentHeight(rows, firstRowY, rowStride, cardHeight, bottomPad);
        return Math.max(0f, content - Math.max(0f, viewportHeight));
    }

    /** Proportional thumb height with a usable minimum; a non-scrollable list yields full height. */
    static float thumbHeight(float trackHeight, float viewportHeight, float maxScroll,
                             float minThumb) {
        float track = Math.max(0f, Float.isFinite(trackHeight) ? trackHeight : 0f);
        if (track <= 0f) {
            return 0f;
        }
        float viewport = Math.max(1f, viewportHeight);
        float overflow = Math.max(0f, Float.isFinite(maxScroll) ? maxScroll : 0f);
        float ratio = viewport / (viewport + overflow);
        float minimum = Math.max(1f, Math.min(track, minThumb));
        return Math.max(minimum, Math.min(track, track * ratio));
    }

    /** Thumb top for a continuous scroll offset. */
    static float thumbTop(float trackTop, float trackHeight, float thumbHeight, float scroll,
                          float maxScroll) {
        float travel = Math.max(0f, trackHeight - thumbHeight);
        float ratio = maxScroll > 0f ? clamp01(scroll / maxScroll) : 0f;
        return trackTop + travel * ratio;
    }

    /** Inverse of {@link #thumbTop}: converts a dragged thumb top back into a scroll offset. */
    static float scrollForThumbTop(float thumbTop, float trackTop, float trackHeight,
                                   float thumbHeight, float maxScroll) {
        float travel = Math.max(1.0E-4f, trackHeight - thumbHeight);
        float ratio = clamp01((thumbTop - trackTop) / travel);
        return ratio * Math.max(0f, maxScroll);
    }

    /** First row whose card rectangle can intersect the viewport. */
    static int firstVisibleRow(float scroll, float firstRowY, float rowStride, float cardHeight,
                               int rows) {
        if (rows <= 0) {
            return 0;
        }
        int row = (int) Math.floor((scroll - firstRowY - cardHeight) / rowStride) + 1;
        return Math.max(0, Math.min(rows - 1, row));
    }

    /** Last row whose card rectangle can intersect the viewport; {@code -1} when none can. */
    static int lastVisibleRow(float scroll, float firstRowY, float rowStride, float viewportHeight,
                              int rows) {
        if (rows <= 0) {
            return -1;
        }
        int row = (int) Math.ceil((scroll + viewportHeight - firstRowY) / rowStride) - 1;
        return row < 0 ? -1 : Math.min(rows - 1, row);
    }

    static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }
}