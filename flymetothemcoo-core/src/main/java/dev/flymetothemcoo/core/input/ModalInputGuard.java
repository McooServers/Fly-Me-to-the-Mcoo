package dev.flymetothemcoo.core.input;

/**
 * Short post-close window that refuses to open another stacked modal.
 *
 * <p>A single physical click is a DOWN followed by an UP in the same client-tick budget. If the
 * top modal closes on DOWN, the UP can still reach a lower card/button. {@link PressGate} fixes
 * the widget-level cause; this guard adds a two-tick defence so any remaining event-order
 * difference in the overlay stack cannot immediately re-open a modal either.</p>
 */
public final class ModalInputGuard {
    private int closedUntilTick = Integer.MIN_VALUE;

    public void onModalClosed(int currentTick, int guardTicks) {
        closedUntilTick = currentTick + Math.max(0, guardTicks);
    }

    public boolean blocksOpen(int currentTick) {
        return currentTick < closedUntilTick;
    }
}