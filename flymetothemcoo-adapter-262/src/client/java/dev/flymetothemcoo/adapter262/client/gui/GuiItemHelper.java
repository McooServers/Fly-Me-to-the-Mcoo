package dev.flymetothemcoo.adapter262.client.gui;

import dev.flymetothemcoo.adapter262.client.net.ClientModelCache;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.hiore.adapter262.Fabric26ItemHandle;
import dev.hiore.components.platform.IGameObjectRenderer.IItemHandle;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Resolves pack material ids / {@code #tag} references into real Minecraft item stacks. */
final class GuiItemHelper {
    private GuiItemHelper() {
    }

    /** @return the icon stack for an exact item id or the first valid member of a tag. */
    static ItemStack stackFor(String itemOrTag) {
        if (itemOrTag == null || itemOrTag.isBlank()) {
            return ItemStack.EMPTY;
        }
        if (itemOrTag.startsWith("#")) {
            Identifier tagId = Identifier.tryParse(itemOrTag.substring(1));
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
        Identifier id = Identifier.tryParse(itemOrTag);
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

    /** Resolves the definition's distributed model file, falling back to the built-in path. */
    @Nullable
    static Identifier modelId(String definitionId) {
        if (definitionId == null || definitionId.isBlank()) {
            return null;
        }
        // The local demo has no dedicated third model asset; reuse the shipped biplane so the
        // locked demo card renders a real vehicle without duplicating third-party model bytes.
        if ("flymetothemcoo:glow_glider".equals(definitionId)) {
            return Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                    "objects/biplane.bbmodel");
        }
        String file = ClientModelCache.modelFileOf(definitionId);
        if (file != null) {
            Identifier resolved = ClientModelCache.resolveIdentifier(file);
            if (resolved != null) {
                return resolved;
            }
        }
        String bare = definitionId;
        int colon = bare.indexOf(':');
        if (colon >= 0) {
            bare = bare.substring(colon + 1);
        }
        return Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "objects/" + bare.toLowerCase(Locale.ROOT) + ".bbmodel");
    }
}