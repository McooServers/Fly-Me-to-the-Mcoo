package dev.flymetothemcoo.adapter262.client.net;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.HelloReason;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ServerHelloAckPayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ClientHandshakeTest {
    private static final String VERSION = FlyMeToTheMcoo.PROTOCOL_VERSION;
    private static final ServerHelloAckPayload AXES = new ServerHelloAckPayload(VERSION, true,
            HelloReason.OK, "", VehicleProtocol.FEATURE_CONTROL_AXES);

    @AfterEach
    void disconnect() {
        ClientHandshake.reset();
    }

    @Test
    void oldServersCanDriveWithoutAxesAndReconnectRequiresAnotherAck() {
        ClientHandshake.begin();
        assertTrue((ClientHandshake.capabilities() & VehicleProtocol.CAPABILITY_CONTROL_AXES) != 0);
        assertFalse(ClientHandshake.controlAxesNegotiated());
        ClientHandshake.accept(new ServerHelloAckPayload(VERSION, true, HelloReason.OK, "",
                VehicleProtocol.FEATURE_ACTUATORS));
        assertTrue(ClientHandshake.isOperational());
        assertFalse(ClientHandshake.controlAxesNegotiated());
        ClientHandshake.accept(AXES);
        assertTrue(ClientHandshake.controlAxesNegotiated());
        ClientHandshake.reset();
        ClientHandshake.accept(AXES);
        assertFalse(ClientHandshake.isOperational());
        assertFalse(ClientHandshake.controlAxesNegotiated());
    }

    @Test
    void incompatibleOrRejectedAckNeverUnlocksAxes() {
        ClientHandshake.begin();
        ClientHandshake.accept(new ServerHelloAckPayload("3", true, HelloReason.OK, "",
                VehicleProtocol.FEATURE_CONTROL_AXES));
        assertFalse(ClientHandshake.controlAxesNegotiated());
        ClientHandshake.begin();
        ClientHandshake.accept(new ServerHelloAckPayload(VERSION, false, HelloReason.SERVER_DISABLED,
                "", VehicleProtocol.FEATURE_CONTROL_AXES));
        assertFalse(ClientHandshake.controlAxesNegotiated());
    }
}
