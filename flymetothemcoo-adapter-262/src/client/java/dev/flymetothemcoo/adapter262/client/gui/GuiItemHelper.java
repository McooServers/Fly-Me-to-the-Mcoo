package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.adapter262.gui.GarageViewLogic;
import dev.hiore.adapter262.Fabric26ItemHandle;
import dev.hiore.components.platform.IGameObjectRenderer.IItemHandle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** Resolves pack material ids / {@code #tag} references into real Minecraft item stacks. */
final class GuiItemHelper {
    private GuiItemHelper() {
    }

    /** @return the icon stack for an exact item id or the first valid member of a tag. */
    static ItemStack stackFor(String itemOrTag) {
        String iconId = GarageViewLogic.iconItemId(itemOrTag);
        if (iconId == null || iconId.isBlank()) {
            return ItemStack.EMPTY;
        }
        if (GarageViewLogic.isVanillaFurnaceFuel(itemOrTag)) {
            // The preset expands to the whole vanilla furnace table on the server; a coal icon plus
            // the readable preset name keeps third-party packs from showing an empty fuel slot.
            ItemStack stack = new ItemStack(Items.COAL);
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.translatable(GarageViewLogic.VANILLA_FUEL_NAME_KEY));
            return stack;
        }
        if (iconId.startsWith("#")) {
            Identifier tagId = Identifier.tryParse(iconId.substring(1));
            if (tagId == null) {
                return ItemStack.EMPTY;
            }
            TagKey<Item> tag = TagKey.create(Registries.ITEM, tagId);
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack candidate = new ItemStack(item);
                if (!candidate.isEmpty() && candidate.is(holder -> holder.is(tag))) {
                    return candidate;
                }
            }
            return ItemStack.EMPTY;
        }
        Identifier id = Identifier.tryParse(iconId);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.getValue(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    static IItemHandle handleFor(String itemOrTag, int count) {
        ItemStack stack = stackFor(itemOrTag);
        if (stack.isEmpty()) {
            return new Fabric26ItemHandle(ItemStack.EMPTY);
        }
        ItemStack copy = stack.copy();
        copy.setCount(Math.max(1, count));
        return new Fabric26ItemHandle(copy);
    }

    static String displayName(String itemOrTag) {
        if (GarageViewLogic.isVanillaFurnaceFuel(itemOrTag)) {
            return GarageTexts.tr(GarageViewLogic.VANILLA_FUEL_NAME_KEY, "任意熔炉燃料");
        }
        ItemStack stack = stackFor(itemOrTag);
        return stack.isEmpty() ? bareId(itemOrTag) : stack.getHoverName().getString();
    }

    /** Counts matching items in the player's main inventory + offhand (server snapshot parity). */
    static int playerCount(String itemOrTag) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || itemOrTag == null || itemOrTag.isBlank()) {
            return 0;
        }
        if (itemOrTag.startsWith("#")) {
            Identifier tagId = Identifier.tryParse(itemOrTag.substring(1));
            if (tagId == null) {
                return 0;
            }
            TagKey<Item> tag = TagKey.create(Registries.ITEM, tagId);
            int total = 0;
            for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
                if (!stack.isEmpty() && stack.is(holder -> holder.is(tag))) {
                    total += stack.getCount();
                }
            }
            return total;
        }
        Identifier id = Identifier.tryParse(itemOrTag);
        if (id == null) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && id.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static String bareId(String itemOrTag) {
        String bare = itemOrTag == null ? "" : itemOrTag;
        if (bare.startsWith("#")) {
            bare = bare.substring(1);
        }
        int colon = bare.indexOf(':');
        return colon >= 0 ? bare.substring(colon + 1) : bare;
    }

    /**
     * Resolves the definition's distributed model file. Models are only ever served by the current
     * server; when the manifest has not delivered one yet the caller renders a placeholder.
     */
    @Nullable
    static Identifier modelId(String definitionId) {
        if (definitionId == null || definitionId.isBlank()) {
            return null;
        }
        String file = ClientModelCache.modelFileOf(definitionId);
        return file == null ? null : ClientModelCache.resolveIdentifier(file);
    }
}