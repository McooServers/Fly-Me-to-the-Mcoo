package dev.flymetothemcoo.core.input;

/**
 * Minimal press tracking for hand-drawn clickable widgets.
 *
 * <p>HiOre removes a top modal as soon as its close (X) button receives MOUSE_DOWN. The matching
 * MOUSE_UP is then dispatched to the lower modal, where a card that only tested {@code contains}
 * would activate and re-open the dialog that was just closed. A card may only activate on the UP
 * that follows a DOWN started on the same card.</p>
 */
public final class PressGate {
    private boolean pressed;

    /** Records a DOWN; returns true only when it landed inside the clickable area. */
    public boolean pointerDown(boolean inside) {
        pressed = inside;
        return inside;
    }

    /**
     * Consumes an UP. Returns true only when a DOWN previously landed inside and this UP is also
     * inside; the press state is cleared either way.
     */
    public boolean pointerUp(boolean inside) {
        boolean wasPressed = pressed;
        pressed = false;
        return wasPressed && inside;
    }

    public boolean isPressed() {
        return pressed;
    }
}