package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.api.ShipProgram;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ShipProgramAnimationTest {
    @Test void smoothAcrossStagesAndEarlyPackets() {
        var track = new ShipProgramAnimation();
        track.accept(ShipProgram.decode(1,36),10);
        track.accept(ShipProgram.decode(2,44),12);
        assertEquals(.38,track.sample(12.5),.0001);
        track.accept(ShipProgram.decode(2,52),13);
        assertEquals(.4,track.sample(13),.0001);
        assertEquals(.46,track.sample(14),.0001);
        assertEquals(.52,track.sample(16),.0001);
        track.accept(ShipProgram.IDLE,17);
        assertEquals(0,track.sample(17));
        track.accept(ShipProgram.decode(3,10),18);
        assertEquals(.05,track.sample(19),.0001);
    }
}
