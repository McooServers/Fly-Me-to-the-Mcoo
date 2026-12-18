package dev.flymetothemcoo.core.physics;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RotorDriveTest {
    @Test void discEfficiencyAndLoad() {
        var r = new RotorDrive(1);
        r.tick(true,.75f,0,0,10,false);
        assertEquals(1,r.liftRatio(),.001);
        r.tick(true,.75f,12,0,10,false);
        assertEquals(1.15,r.liftRatio(),.001);
        r.tick(true,.75f,0,0,0,true);
        assertEquals(1.08,r.liftRatio(),.001);
        for(int i=0;i<100;i++) r.tick(true,1,0,0,10,false);
        assertEquals(.955,r.rpm(),.001);
        assertEquals(0,r.reaction(),.001);
    }

    @Test void vortexRecoveryAndWindmilling() {
        var r = new RotorDrive(1);
        for(int i=0;i<60;i++) r.tick(true,.75f,0,-8,100,false);
        assertEquals(.7,r.liftRatio(),.001);
        for(int i=0;i<60;i++) r.tick(true,.75f,5,-8,100,false);
        assertEquals(1,r.liftRatio(),.001);
        var loaded = new RotorDrive(1);
        for(int i=0;i<60;i++) {
            r.tick(false,0,0,-9,100,false);
            loaded.tick(false,1,0,-9,100,false);
        }
        assertTrue(r.autorotation() && !r.governor() && r.rpm()>.9 && loaded.rpm()<.1);
    }
}
