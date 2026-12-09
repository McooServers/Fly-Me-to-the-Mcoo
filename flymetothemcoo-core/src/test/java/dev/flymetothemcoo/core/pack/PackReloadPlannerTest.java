package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.pack.PackReloadPlanner.EntryResult;
import dev.flymetothemcoo.core.pack.PackReloadPlanner.PlanResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PackReloadPlannerTest {
    private record DummyPack(String id, int rev) {
    }

    @Test
    void corruptPackPreservesPreviousSnapshotWhileSiblingUpdatesAndDeletedIsRemoved() {
        DummyPack a1 = new DummyPack("pack:alpha", 1);
        DummyPack b1 = new DummyPack("pack:beta", 1);
        DummyPack c1 = new DummyPack("pack:gamma", 1);
        Map<String, DummyPack> prev = Map.of(
                "alpha.zip", a1,
                "beta.zip", b1,
                "gamma.zip", c1);

        // Reload: alpha corrupt -> preserves a1; beta updated to b2; gamma deleted; badnew.zip first load fails -> skipped
        DummyPack b2 = new DummyPack("pack:beta", 2);
        PlanResult<DummyPack> result = PackReloadPlanner.merge(prev, DummyPack::id, List.of(
                EntryResult.failure("alpha.zip", "broken jsonc"),
                EntryResult.success("beta.zip", "pack:beta", b2),
                EntryResult.failure("badnew.zip", "missing license")));

        assertEquals(a1, result.nextByDefId().get("pack:alpha"));
        assertEquals(b2, result.nextByDefId().get("pack:beta"));
        assertEquals(2, result.nextByDefId().size());
        assertEquals(Set.of("pack:gamma"), result.removedDefIds());
        assertEquals(2, result.errors().size());
        assertTrue(result.errors().get(0).contains("alpha.zip"));
    }

    @Test
    void duplicateDefinitionIdIsRejectedWithoutReplacingOwner() {
        DummyPack original = new DummyPack("pack:alpha", 1);
        DummyPack intruder = new DummyPack("pack:alpha", 99);
        PlanResult<DummyPack> result = PackReloadPlanner.merge(Map.of(), DummyPack::id, List.of(
                EntryResult.success("alpha.zip", "pack:alpha", original),
                EntryResult.success("dup.zip", "pack:alpha", intruder)));

        assertEquals(1, result.nextByDefId().get("pack:alpha").rev());
        assertEquals(1, result.errors().size());
    }
}
