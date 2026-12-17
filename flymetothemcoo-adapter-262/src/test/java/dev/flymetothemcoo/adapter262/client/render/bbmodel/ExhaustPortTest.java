package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.api.EngineStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Cap and active-flag rules for the optional fixed exhaust outlets. */
class ExhaustPortTest {
    private static final float EPSILON = 1.0E-6f;

    @Test
    void exceedsSixteenPortsKeepsTheFirstSixteen() {
        List<ExhaustPort> ports = ExhaustPort.read(modelWithPorts(18));
        assertEquals(ExhaustPort.MAX_PORTS, ports.size(),
                "declaring more than 16 ports must cap deterministically, not drop all of them");
        for (int i = 0; i < ports.size(); i++) {
            assertEquals(String.format("port%02d", i), ports.get(i).id());
        }
    }

    @Test
    void exactlySixteenPortsStillReadsEverything() {
        List<ExhaustPort> ports = ExhaustPort.read(modelWithPorts(16));
        assertEquals(16, ports.size());
        assertEquals("port15", ports.get(15).id());
    }

    @Test
    void shipColorsSurviveSnapshotWithoutClaimingJetReheat() {
        var model = modelWithPorts(5);
        var ports = model.getAsJsonObject("meta").getAsJsonArray("fly_exhausts");
        for (int i=0;i<4;i++) ports.get(i).getAsJsonObject().addProperty("type","SPACESHIP");
        ports.get(0).getAsJsonObject().addProperty("color","#00aaFE");
        ports.get(1).getAsJsonObject().addProperty("color","fe4501");
        ports.get(2).getAsJsonObject().addProperty("color","invalid");
        var s = state();
        s.afterburner = true;
        s.enginePower = 1;
        var status = ExhaustPort.snapshot(s,ExhaustPort.read(model),1f);
        assertEquals(List.of(0x00aafe,0xfe4501,0x68dfff,0x68dfff,0xffffff),
                status.nozzles().stream().map(EngineStatus.Nozzle::colorRgb).toList());
        assertEquals(EngineStatus.Type.SPACESHIP,status.nozzles().getFirst().type());
        assertFalse(status.afterburnerActive());
    }

    @Test
    void afterburnerActiveMatchesPositiveIntensity() {
        ClientProxyState state = state();
        state.afterburner = true;
        ExhaustPort burning = new ExhaustPort("after", EngineStatus.Type.AFTERBURNING_JET,
                new EngineStatus.Vector(0, 0, 0), new EngineStatus.Vector(0, 0, 1),
                1f, 1f, 0.8f);

        // Below the pack threshold the plume is fully transparent: active must stay false.
        state.enginePower = 0.5f;
        EngineStatus low = ExhaustPort.snapshot(state, List.of(burning), 1f);
        assertEquals(0f, low.nozzles().get(0).afterburnerIntensity(), EPSILON);
        assertFalse(low.nozzles().get(0).afterburnerActive());
        assertFalse(low.afterburnerActive());

        state.enginePower = 0.9f;
        EngineStatus high = ExhaustPort.snapshot(state, List.of(burning), 1f);
        assertEquals(0.5f, high.nozzles().get(0).afterburnerIntensity(), EPSILON);
        assertTrue(high.nozzles().get(0).afterburnerActive());
        assertTrue(high.afterburnerActive());

        // A regular jet never lights a plume even with the boost input held.
        ExhaustPort jet = new ExhaustPort("jet", EngineStatus.Type.JET,
                new EngineStatus.Vector(0, 0, 0), new EngineStatus.Vector(0, 0, 1),
                1f, 1f, 0.2f);
        state.enginePower = 1f;
        EngineStatus plain = ExhaustPort.snapshot(state, List.of(jet), 1f);
        assertEquals(0f, plain.nozzles().get(0).afterburnerIntensity(), EPSILON);
        assertFalse(plain.nozzles().get(0).afterburnerActive());
        assertFalse(plain.afterburnerActive());
    }

    private static ClientProxyState state() {
        ClientProxyState state = new ClientProxyState();
        state.config = new ProxyConfigPayload(0, "pack:test", "model.bbmodel",
                1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 4f, 1f, 1f, 1f, 64f, 1f, 0f, 0f,
                false, 1f, 0f, true, "instance-test", false, false, List.of());
        state.posX = 10;
        state.posY = 64;
        state.posZ = 10;
        return state;
    }

    private static JsonObject modelWithPorts(int count) {
        JsonObject meta = new JsonObject();
        JsonArray exhausts = new JsonArray();
        for (int i = 0; i < count; i++) {
            JsonObject port = new JsonObject();
            port.addProperty("id", String.format("port%02d", i));
            port.addProperty("type", "JET");
            port.add("position", vector(0, 0, 0));
            port.add("direction", vector(0, 0, 1));
            port.add("radii", radii(1, 1));
            exhausts.add(port);
        }
        meta.add("fly_exhausts", exhausts);
        JsonObject model = new JsonObject();
        model.add("meta", meta);
        return model;
    }

    private static JsonArray vector(double x, double y, double z) {
        JsonArray array = new JsonArray();
        array.add(x);
        array.add(y);
        array.add(z);
        return array;
    }

    private static JsonArray radii(double x, double y) {
        JsonArray array = new JsonArray();
        array.add(x);
        array.add(y);
        return array;
    }
}
