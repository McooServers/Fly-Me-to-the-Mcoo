package dev.flymetothemcoo.core.input;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ModalInputGuardTest {
    @Test
    void lowerCardDoesNotActivateOnTheMouseUpOfAClosingTopModal() {
        PressGate card = new PressGate();
        // The top modal consumed MOUSE_DOWN at the X button, so the lower card never saw a DOWN.
        assertFalse(card.pointerUp(true), "an UP without a card DOWN must not activate the card");
        // A normal click on the card does activate exactly once.
        assertTrue(card.pointerDown(true));
        assertTrue(card.pointerUp(true));
        assertFalse(card.pointerUp(true), "the same press must not activate twice");
    }

    @Test
    void modalCloseGuardCoversTheCurrentAndFollowingClickCycle() {
        ModalInputGuard guard = new ModalInputGuard();
        assertFalse(guard.blocksOpen(99));
        guard.onModalClosed(100, 2);
        assertTrue(guard.blocksOpen(100), "the closing click's UP must not re-open a modal");
        assertTrue(guard.blocksOpen(101));
        assertFalse(guard.blocksOpen(102), "a deliberate later click must work again");
        guard.onModalClosed(200, 0);
        assertFalse(guard.blocksOpen(200));
    }
}