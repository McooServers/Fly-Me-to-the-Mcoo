package dev.flymetothemcoo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class VehicleInstanceTest {
    @Test
    void createDefaultsAndMutate() {
        UUID owner = UUID.randomUUID();
        VehicleInstance instance = VehicleInstance.create("flymetothemcoo:bamboo_hopper", owner,
                100f, 50f, "minecraft:overworld", 1.0, 2.0, 3.0);

        assertEquals(InstanceState.STORED, instance.state());
        assertEquals(100f, instance.health());
        assertEquals(50f, instance.fuel());
        assertEquals(owner, instance.owner());

        instance.setPosition(4.0, 5.0, 6.0);
        assertEquals(4.0, instance.x());
        assertEquals(6.0, instance.z());

        instance.setFuel(10f);
        assertEquals(10f, instance.fuel());

        instance.setState(InstanceState.ACTIVE);
        assertEquals(InstanceState.ACTIVE, instance.state());
    }
}