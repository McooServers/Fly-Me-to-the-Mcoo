package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.adapter262.net.VehicleProtocol.FuelView;
import dev.flymetothemcoo.core.MaterialRequirement;
import dev.flymetothemcoo.core.ResultCode;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.economy.MaterialReservation;
import dev.flymetothemcoo.core.ia.FuelEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server-only inventory snapshotting and atomic material/fuel operations.
 *
 * <p>Supports both exact item ids and {@code #tag} requirements using 26.2 vanilla tags; no custom
 * registry entries are involved. All planning is delegated to the dependency-free
 * {@link MaterialReservation} maximum-flow planner so overlapping requirements can never count the
 * same stack twice.</p>
 */
public final class InventoryEconomy {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            dev.flymetothemcoo.core.FlyMeToTheMcoo.MOD_ID + "/economy");

    private InventoryEconomy() {
    }

    /** A real inventory slot plus the requirement tags it satisfies. */
    public record InventorySlot(int index, String itemId, int count, Set<String> matchingTags) {
        public InventorySlot {
            if (index < 0) {
                throw new IllegalArgumentException("slot index must be >= 0");
            }
            if (itemId == null || itemId.isBlank()) {
                throw new IllegalArgumentException("slot itemId must not be blank");
            }
            if (count < 0) {
                throw new IllegalArgumentException("slot count must be >= 0");
            }
            matchingTags = matchingTags == null ? Set.of()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(matchingTags));
        }

        public boolean matches(MaterialRequirement requirement) {
            return requirement.isTag()
                    ? matchingTags.contains(requirement.item())
                    : itemId.equals(requirement.item());
        }
    }

    /** A computed plan plus the exact slot snapshot it was computed against. */
    public record Reservation(MaterialReservation.Plan plan, List<InventorySlot> slots) {
        public Reservation {
            slots = slots == null ? List.of() : List.copyOf(slots);
        }
    }

    /** Selected fuel entry and its atomic deduction plan. */
    public record FuelSelection(ResultCode result, float gain, List<InventorySlot> slots,
                                int[] deductPerSlot, String itemId, int quantity) {
        public FuelSelection {
            slots = slots == null ? List.of() : List.copyOf(slots);
            deductPerSlot = deductPerSlot == null ? new int[0] : deductPerSlot.clone();
        }

        @Override
        public int[] deductPerSlot() {
            return deductPerSlot.clone();
        }

        public static FuelSelection failure(ResultCode result) {
            return new FuelSelection(result, 0f, List.of(), new int[0], "", 0);
        }
    }

    /** Snapshots the player's main inventory plus offhand, tagging each stack for requirements. */
    public static List<InventorySlot> snapshot(ServerPlayer player,
                                               List<MaterialRequirement> requirements) {
        Map<String, TagKey<Item>> tagKeys = new LinkedHashMap<>();
        for (MaterialRequirement requirement : requirements) {
            if (!requirement.isTag() || tagKeys.containsKey(requirement.item())) {
                continue;
            }
            Identifier tagId = Identifier.tryParse(requirement.bareId());
            if (tagId != null) {
                tagKeys.put(requirement.item(), TagKey.create(Registries.ITEM, tagId));
            }
        }

        List<ItemStack> items = player.getInventory().getNonEquipmentItems();
        List<InventorySlot> slots = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            if (stack.isEmpty() || stack.getCount() <= 0) {
                continue;
            }
            Identifier itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (itemKey == null) {
                continue;
            }
            Set<String> matching = new LinkedHashSet<>();
            for (Map.Entry<String, TagKey<Item>> entry : tagKeys.entrySet()) {
                TagKey<Item> tagKey = entry.getValue();
                if (stack.is(holder -> holder.is(tagKey))) {
                    matching.add(entry.getKey());
                }
            }
            slots.add(new InventorySlot(index, itemKey.toString(), stack.getCount(), matching));
        }
        return List.copyOf(slots);
    }

    /** Plans against the current inventory. */
    public static Reservation reserve(ServerPlayer player, List<MaterialRequirement> requirements) {
        List<MaterialRequirement> normalized = requirements == null ? List.of() : requirements;
        List<InventorySlot> slots = snapshot(player, normalized);
        return new Reservation(plan(normalized, slots), slots);
    }

    /**
     * Pure planning entry point, also used by adapter unit tests.
     */
    public static MaterialReservation.Plan plan(List<MaterialRequirement> requirements,
                                                List<InventorySlot> slots) {
        List<MaterialReservation.Slot> coreSlots = new ArrayList<>();
        for (InventorySlot slot : slots) {
            coreSlots.add(new MaterialReservation.Slot(slot.index(), slot.itemId(), slot.count(),
                    slot.matchingTags()));
        }
        return MaterialReservation.plan(requirements, coreSlots);
    }

    /**
     * Applies a deduction plan atomically. The first pass re-validates every affected stack so a
     * changed inventory can never cause a partial deduction.
     *
     * @return true when every stack matched and the deduction was applied
     */
    public static boolean applyDeduction(ServerPlayer player, List<InventorySlot> slots,
                                         int[] deductPerSlot) {
        if (deductPerSlot == null || deductPerSlot.length != slots.size()) {
            return false;
        }
        for (int i = 0; i < slots.size(); i++) {
            int take = deductPerSlot[i];
            if (take <= 0) {
                continue;
            }
            InventorySlot snapshot = slots.get(i);
            ItemStack stack = player.getInventory().getItem(snapshot.index());
            Identifier key = stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (stack.isEmpty() || key == null || !key.toString().equals(snapshot.itemId())
                    || stack.getCount() < take) {
                LOGGER.warn("event=economy.deduct_changed player={} slot={} expected={} take={}",
                        player.getScoreboardName(), snapshot.index(), snapshot.itemId(), take);
                return false;
            }
        }
        for (int i = 0; i < slots.size(); i++) {
            int take = deductPerSlot[i];
            if (take <= 0) {
                continue;
            }
            int slotIndex = slots.get(i).index();
            ItemStack stack = player.getInventory().getItem(slotIndex);
            stack.shrink(take);
            if (stack.isEmpty()) {
                player.getInventory().setItem(slotIndex, ItemStack.EMPTY);
            }
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return true;
    }

    /** Precheck for repair actions. */
    public static ResultCode repairPrecheck(float health, float maxHealth) {
        return health >= maxHealth ? ResultCode.HEALTH_FULL : ResultCode.OK;
    }

    /** Precheck for refuel actions. */
    public static ResultCode refuelPrecheck(boolean fuelEnabled, float fuel, float maxFuel) {
        if (!fuelEnabled) {
            return ResultCode.FUEL_NOT_ACCEPTED;
        }
        return fuel >= maxFuel ? ResultCode.FUEL_FULL : ResultCode.OK;
    }

    /** Builds authoritative fuel slot previews in pack-declared order. */
    public static List<FuelView> fuelPreviews(ServerPlayer player, VehicleDefinition definition) {
        if (definition == null || !definition.fuelEnabled()) {
            return List.of();
        }
        List<String> accepted = acceptedOrder(definition);
        List<MaterialRequirement> requirements = new ArrayList<>();
        for (String rule : accepted) {
            if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(rule)) {
                continue;
            }
            FuelEntry entry = entryFor(rule, definition.fuelItems());
            requirements.add(new MaterialRequirement(entry.item(), entry.count()));
        }
        List<InventorySlot> slots = snapshot(player, requirements);
        List<FuelView> views = new ArrayList<>();
        for (String rule : accepted) {
            if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(rule)) {
                views.add(new FuelView(FuelEntry.VANILLA_FURNACE_FUEL_PRESET, 1,
                        countVanillaFuel(player, slots), 0f));
                continue;
            }
            FuelEntry entry = entryFor(rule, definition.fuelItems());
            MaterialRequirement requirement = new MaterialRequirement(entry.item(), entry.count());
            int available = countMatching(slots, requirement);
            float value = entry.fuelValue() > 0f ? entry.fuelValue()
                    : inferBurnValue(player, slots, requirement);
            views.add(new FuelView(entry.item(), entry.count(), available, value));
        }
        return List.copyOf(views);
    }

    /**
     * Selects the first satisfiable fuel entry in pack order and returns its atomic deduction
     * plan. Vanilla furnace fuel entries derive their value from {@code burnDuration / 20}.
     */
    public static FuelSelection findFuel(ServerPlayer player, VehicleDefinition definition) {
        if (definition == null || !definition.fuelEnabled()) {
            return FuelSelection.failure(ResultCode.FUEL_NOT_ACCEPTED);
        }
        List<String> accepted = acceptedOrder(definition);
        List<MaterialRequirement> requirements = new ArrayList<>();
        for (String rule : accepted) {
            if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(rule)) {
                continue;
            }
            FuelEntry entry = entryFor(rule, definition.fuelItems());
            requirements.add(new MaterialRequirement(entry.item(), entry.count()));
        }
        List<InventorySlot> slots = snapshot(player, requirements);
        boolean sawShortage = false;
        for (String rule : accepted) {
            if (FuelEntry.VANILLA_FURNACE_FUEL_PRESET.equalsIgnoreCase(rule)) {
                FuelSelection vanilla = vanillaFuelSelection(player, slots);
                if (vanilla != null) {
                    return vanilla;
                }
                continue;
            }
            FuelEntry entry = entryFor(rule, definition.fuelItems());
            MaterialRequirement requirement = new MaterialRequirement(entry.item(), entry.count());
            MaterialReservation.Plan plan = MaterialReservation.plan(List.of(requirement),
                    toCoreSlots(slots));
            int available = plan.requirements().get(0).available();
            if (available < entry.count()) {
                if (available > 0) {
                    sawShortage = true;
                }
                continue;
            }
            float gain = entry.fuelValue() > 0f ? entry.fuelValue()
                    : inferBurnValue(player, slots, requirement);
            if (gain <= 0f) {
                continue;
            }
            return new FuelSelection(ResultCode.OK, gain, slots, plan.deductPerSlot(),
                    entry.item(), entry.count());
        }
        return FuelSelection.failure(sawShortage ? ResultCode.MATERIALS_MISSING
                : ResultCode.FUEL_NOT_ACCEPTED);
    }

    private static FuelSelection vanillaFuelSelection(ServerPlayer player,
                                                      List<InventorySlot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            InventorySlot slot = slots.get(i);
            Item item = item(slot.itemId());
            if (item == null) {
                continue;
            }
            ItemStack sample = new ItemStack(item);
            int burnTicks = player.level().fuelValues().burnDuration(sample);
            if (burnTicks <= 0 || slot.count() < 1) {
                continue;
            }
            int[] deduct = new int[slots.size()];
            deduct[i] = 1;
            return new FuelSelection(ResultCode.OK, burnTicks / 20f, slots, deduct,
                    slot.itemId(), 1);
        }
        return null;
    }

    private static int countVanillaFuel(ServerPlayer player, List<InventorySlot> slots) {
        int total = 0;
        for (InventorySlot slot : slots) {
            Item item = item(slot.itemId());
            if (item != null && player.level().fuelValues().isFuel(new ItemStack(item))) {
                total += slot.count();
            }
        }
        return total;
    }

    private static float inferBurnValue(ServerPlayer player, List<InventorySlot> slots,
                                        MaterialRequirement requirement) {
        for (InventorySlot slot : slots) {
            if (!slot.matches(requirement)) {
                continue;
            }
            Item item = item(slot.itemId());
            if (item == null) {
                continue;
            }
            ItemStack sample = new ItemStack(item);
            int burnTicks = player.level().fuelValues().burnDuration(sample);
            if (burnTicks > 0) {
                return burnTicks / 20f;
            }
        }
        return 0f;
    }

    private static int countMatching(List<InventorySlot> slots, MaterialRequirement requirement) {
        int total = 0;
        for (InventorySlot slot : slots) {
            if (slot.matches(requirement)) {
                total += slot.count();
            }
        }
        return total;
    }

    private static List<String> acceptedOrder(VehicleDefinition definition) {
        if (!definition.acceptedFuels().isEmpty()) {
            return definition.acceptedFuels();
        }
        List<String> fallback = new ArrayList<>();
        for (FuelEntry entry : definition.fuelItems()) {
            fallback.add(entry.item());
        }
        return fallback;
    }

    private static FuelEntry entryFor(String rule, List<FuelEntry> entries) {
        for (FuelEntry entry : entries) {
            if (entry.item().equalsIgnoreCase(rule)) {
                return entry;
            }
        }
        return new FuelEntry(rule, 1, 0f);
    }

    private static Item item(String itemId) {
        Identifier identifier = Identifier.tryParse(itemId);
        if (identifier == null) {
            return null;
        }
        Optional<Item> found = BuiltInRegistries.ITEM.getOptional(identifier);
        return found.orElse(null);
    }

    private static List<MaterialReservation.Slot> toCoreSlots(List<InventorySlot> slots) {
        List<MaterialReservation.Slot> core = new ArrayList<>(slots.size());
        for (InventorySlot slot : slots) {
            core.add(new MaterialReservation.Slot(slot.index(), slot.itemId(), slot.count(),
                    slot.matchingTags()));
        }
        return core;
    }
}