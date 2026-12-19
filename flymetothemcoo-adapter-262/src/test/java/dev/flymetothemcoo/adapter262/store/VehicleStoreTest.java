package dev.flymetothemcoo.adapter262.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleInstanceStats;
import dev.flymetothemcoo.core.VehicleInstanceToggles;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class VehicleStoreTest {
    @Test
    void roundTripsAcrossRestart() {
        UUID owner = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        VehicleInstance instance = VehicleInstance.create("flymetothemcoo:bamboo_hopper", owner,
                100f, 50f, "minecraft:overworld", 1.5, 64.0, -3.5);
        instance.setState(InstanceState.ACTIVE);
        instance.setFuel(42f);
        instance.setHealth(77f);
        instance.setRotation(90f, 15f);
        store.put(instance);
        UUID instanceId = instance.instanceId();

        PlayerProfile profile = store.profile(owner);
        profile.unlock("flymetothemcoo:bamboo_hopper");
        profile.addSubmitted("flymetothemcoo:bamboo_hopper", "minecraft:bamboo", 10);

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();

        assertEquals(1, loaded.instances().size());
        VehicleInstance restored = loaded.instance(instanceId).orElseThrow();
        assertEquals("flymetothemcoo:bamboo_hopper", restored.definitionId());
        assertEquals(owner, restored.owner());
        assertEquals(InstanceState.ACTIVE, restored.state());
        assertEquals(42f, restored.fuel(), 0.001f);
        assertEquals(77f, restored.health(), 0.001f);
        assertEquals(1.5, restored.x(), 0.001);
        assertEquals(64.0, restored.y(), 0.001);
        assertEquals(-3.5, restored.z(), 0.001);
        assertEquals(90f, restored.yaw(), 0.001f);
        assertEquals(15f, restored.pitch(), 0.001f);

        PlayerProfile restoredProfile = loaded.profileIfPresent(owner);
        assertNotNull(restoredProfile);
        assertTrue(restoredProfile.isUnlocked("flymetothemcoo:bamboo_hopper"));
        assertEquals(10, restoredProfile.submittedCount("flymetothemcoo:bamboo_hopper", "minecraft:bamboo"));
    }

    @Test
    void favoriteDefinitionsSurviveRoundTrip() {
        UUID owner = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        PlayerProfile profile = store.profile(owner);
        profile.setFavorite("example:sky_hopper", true);
        profile.setFavorite("example:ground_buggy", true);

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();

        PlayerProfile restored = loaded.profileIfPresent(owner);
        assertNotNull(restored);
        assertTrue(restored.isFavorite("example:sky_hopper"));
        assertTrue(restored.isFavorite("example:ground_buggy"));
        assertEquals(2, restored.favorites().size());
    }

    @Test
    void roundTripsTogglesStatsAndLastUsedAt() {
        UUID owner = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        VehicleInstanceToggles toggles = new VehicleInstanceToggles(true, true, false, true);
        VehicleInstanceStats stats = new VehicleInstanceStats(12.5, 3.25, 7L, 2, 3, 4);
        VehicleInstance instance = new VehicleInstance(instanceId, "example:flyer", owner,
                88f, 42f, "minecraft:overworld", 1.0, 128.0, -2.0, 90f, 12f,
                InstanceState.ACTIVE, toggles, stats, 123456789L);
        store.put(instance);
        PlayerProfile profile = store.profile(owner);
        profile.setFavorite("example:flyer", true);

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();
        VehicleInstance restored = loaded.instance(instanceId).orElseThrow();

        assertTrue(restored.toggles().afterburner());
        assertTrue(restored.toggles().flightSimulator());
        assertFalse(restored.toggles().lowFuelAlert());
        assertTrue(restored.toggles().lowHealthAlert());
        assertEquals(12.5, restored.stats().distanceTraveled(), 1.0E-9);
        assertEquals(3.25, restored.stats().fuelConsumed(), 1.0E-9);
        assertEquals(7L, restored.stats().repairMaterialsUsed());
        assertEquals(2, restored.stats().refuelCount());
        assertEquals(3, restored.stats().summonCount());
        assertEquals(4, restored.stats().repairCount());
        assertEquals(123456789L, restored.lastUsedAt());
        assertTrue(loaded.profileIfPresent(owner).isFavorite("example:flyer"));
    }

    @Test
    void persistsActuatorFlagsAndLegacySavesDefaultSafely() {
        UUID owner = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        VehicleStore store = new VehicleStore();
        int flags = dev.flymetothemcoo.core.actuator.ActuatorFlags.setDoorOpen(0, 0, true);
        flags = dev.flymetothemcoo.core.actuator.ActuatorFlags.setDoorOpen(flags, 3, true);
        flags = dev.flymetothemcoo.core.actuator.ActuatorFlags.setLightsOn(flags, true);
        flags = dev.flymetothemcoo.core.actuator.ActuatorFlags.setGearDeployed(flags, true);
        VehicleInstance instance = new VehicleInstance(instanceId, "example:heli", owner,
                100f, 50f, "minecraft:overworld", 0.0, 64.0, 0.0, 0f, 0f,
                InstanceState.ACTIVE, new VehicleInstanceToggles(), new VehicleInstanceStats(),
                0L, flags);
        store.put(instance);

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, store).getOrThrow();
        VehicleStore loaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();
        VehicleInstance restored = loaded.instance(instanceId).orElseThrow();
        assertEquals(flags, restored.actuatorFlags());
        assertTrue(restored.isDoorOpen(0));
        assertTrue(restored.isDoorOpen(3));
        assertTrue(restored.lightsOn());
        assertTrue(restored.gearDeployed());
    }

    @Test
    void v2SaveWithoutNewFieldsDefaultsSafelyAndDropsDestroyed() {
        UUID owner = UUID.randomUUID();
        UUID activeId = UUID.randomUUID();
        UUID destroyedId = UUID.randomUUID();
        CompoundTag root = new CompoundTag();
        root.putInt("schema_version", 2);
        ListTag instances = new ListTag();
        instances.add(instances.size(), legacyInstance(activeId, owner, "example:legacy", "ACTIVE"));
        instances.add(instances.size(), legacyInstance(destroyedId, owner, "example:legacy", "DESTROYED"));
        root.put("instances", instances);
        root.put("profiles", new ListTag());

        VehicleStore loaded = new VehicleStore(root);
        assertEquals(1, loaded.instances().size());
        assertTrue(loaded.instance(activeId).isPresent());
        assertTrue(loaded.instance(destroyedId).isEmpty());
        VehicleInstance active = loaded.instance(activeId).orElseThrow();
        assertFalse(active.toggles().afterburner());
        assertFalse(active.toggles().flightSimulator());
        assertFalse(active.toggles().lowFuelAlert());
        assertEquals(0, active.actuatorFlags());
        assertFalse(active.toggles().lowHealthAlert());
        assertEquals(0.0, active.stats().distanceTraveled(), 1.0E-9);
        assertEquals(0L, active.stats().repairMaterialsUsed());
        assertEquals(0L, active.lastUsedAt());
        assertTrue(loaded.isDirty());
    }

    @Test
    void emptyNewStoreDoesNotMarkMigrationDirty() {
        VehicleStore loaded = new VehicleStore(new CompoundTag());
        assertTrue(loaded.instances().isEmpty());
        assertTrue(loaded.profiles().isEmpty());
        assertFalse(loaded.isDirty());
    }

    @Test
    void legacySaveWithoutSchemaVersionMigratesAndMarksDirty() {
        UUID owner = UUID.randomUUID();
        UUID activeId = UUID.randomUUID();
        UUID destroyedId = UUID.randomUUID();
        CompoundTag root = new CompoundTag();
        ListTag instances = new ListTag();
        instances.add(instances.size(), legacyInstance(activeId, owner, "example:legacy", "ACTIVE"));
        instances.add(instances.size(), legacyInstance(destroyedId, owner, "example:legacy", "DESTROYED"));
        root.put("instances", instances);
        root.put("profiles", new ListTag());

        VehicleStore loaded = new VehicleStore(root);
        assertEquals(1, loaded.instances().size());
        assertTrue(loaded.instance(activeId).isPresent());
        assertTrue(loaded.instance(destroyedId).isEmpty());
        assertTrue(loaded.isDirty());
        assertEquals(0, loaded.instance(activeId).orElseThrow().actuatorFlags());
    }

    @Test
    void futureSchemaVersionIsReadableButNeverAutosaved() {
        UUID owner = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        CompoundTag root = new CompoundTag();
        root.putInt("schema_version", 99);
        ListTag instances = new ListTag();
        instances.add(instances.size(), legacyInstance(instanceId, owner, "example:future", "ACTIVE"));
        root.put("instances", instances);
        root.put("profiles", new ListTag());

        VehicleStore loaded = new VehicleStore(root);
        assertEquals(1, loaded.instances().size());
        assertFalse(loaded.isDirty());

        loaded.put(VehicleInstance.create("example:future", owner, 100f, 0f,
                "minecraft:overworld", 0.0, 64.0, 0.0));
        loaded.setDirty(true);
        assertFalse(loaded.isDirty());
    }

    @Test
    void corruptEntriesAreSkippedWithoutDroppingValidOnes() {
        UUID owner = UUID.randomUUID();
        UUID validInstanceId = UUID.randomUUID();
        CompoundTag root = new CompoundTag();
        root.putInt("schema_version", 3);
        ListTag instances = new ListTag();
        instances.add(instances.size(), legacyInstance(validInstanceId, owner,
                "example:valid", "ACTIVE"));
        CompoundTag badInstance = legacyInstance(UUID.randomUUID(), owner, "example:bad", "ACTIVE");
        badInstance.putString("id", "not-a-uuid");
        instances.add(instances.size(), badInstance);
        root.put("instances", instances);

        ListTag profiles = new ListTag();
        CompoundTag validProfile = new CompoundTag();
        validProfile.putString("player", owner.toString());
        profiles.add(profiles.size(), validProfile);
        CompoundTag badProfile = new CompoundTag();
        badProfile.putString("player", "not-a-uuid");
        profiles.add(profiles.size(), badProfile);
        root.put("profiles", profiles);

        VehicleStore loaded = new VehicleStore(root);
        assertEquals(1, loaded.instances().size());
        assertTrue(loaded.instance(validInstanceId).isPresent());
        assertEquals(1, loaded.profiles().size());
        assertNotNull(loaded.profileIfPresent(owner));
    }

    @Test
    void craftAndSubmittedCraftAreBothLoadedAndRoundTripped() {
        UUID owner = UUID.randomUUID();
        CompoundTag root = new CompoundTag();
        root.putInt("schema_version", 3);
        root.put("instances", new ListTag());
        ListTag profiles = new ListTag();
        CompoundTag profileTag = new CompoundTag();
        profileTag.putString("player", owner.toString());
        ListTag crafts = new ListTag();
        CompoundTag craft = new CompoundTag();
        craft.putString("def", "example:material_vehicle");
        ListTag items = new ListTag();
        CompoundTag item = new CompoundTag();
        item.putString("item", "minecraft:iron_ingot");
        item.putInt("count", 7);
        items.add(items.size(), item);
        craft.put("items", items);
        crafts.add(crafts.size(), craft);
        profileTag.put("craft", crafts);
        ListTag submittedCraft = new ListTag();
        submittedCraft.add(submittedCraft.size(), StringTag.valueOf("example:legacy_vehicle"));
        profileTag.put("submittedCraft", submittedCraft);
        profiles.add(profiles.size(), profileTag);
        root.put("profiles", profiles);

        VehicleStore loaded = new VehicleStore(root);
        PlayerProfile profile = loaded.profileIfPresent(owner);
        assertNotNull(profile);
        assertEquals(7, profile.submittedCount("example:material_vehicle",
                "minecraft:iron_ingot"));
        assertTrue(profile.hasDefinitionLevelSubmission("example:legacy_vehicle"));
        assertTrue(profile.isSubmitted("example:legacy_vehicle"));

        Tag savedTag = VehicleStore.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();
        CompoundTag savedRoot = (CompoundTag) savedTag;
        ListTag savedProfiles = savedRoot.getListOrEmpty("profiles");
        ListTag savedSubmitted = savedProfiles.getCompoundOrEmpty(0)
                .getListOrEmpty("submittedCraft");
        assertEquals(1, savedSubmitted.size());
        assertEquals("example:legacy_vehicle", savedSubmitted.getStringOr(0, ""));

        VehicleStore reloaded = VehicleStore.CODEC.parse(NbtOps.INSTANCE, savedTag).getOrThrow();
        PlayerProfile restored = reloaded.profileIfPresent(owner);
        assertNotNull(restored);
        assertTrue(restored.hasDefinitionLevelSubmission("example:legacy_vehicle"));
        assertEquals(7, restored.submittedCount("example:material_vehicle",
                "minecraft:iron_ingot"));
    }

    @Test
    void corruptRootBlocksAutosaveAndLoadsEmpty() {
        CompoundTag root = new CompoundTag();
        root.putInt("instances", 1);
        VehicleStore loaded = new VehicleStore(root);
        assertTrue(loaded.instances().isEmpty());
        assertTrue(loaded.profiles().isEmpty());
        assertFalse(loaded.isDirty());
        loaded.setDirty();
        assertFalse(loaded.isDirty());
    }

    private static CompoundTag legacyInstance(UUID id, UUID owner, String definitionId,
                                              String state) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id.toString());
        tag.putString("def", definitionId);
        tag.putString("owner", owner.toString());
        tag.putFloat("health", 50f);
        tag.putFloat("fuel", 25f);
        tag.putString("dim", "minecraft:overworld");
        tag.putDouble("x", 1.0);
        tag.putDouble("y", 64.0);
        tag.putDouble("z", 2.0);
        tag.putFloat("yaw", 0f);
        tag.putFloat("pitch", 0f);
        tag.putString("state", state);
        return tag;
    }
}