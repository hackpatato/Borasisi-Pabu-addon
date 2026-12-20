package com.example.addon.modules;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

final class ContainerQuery {
    enum Result { Skip, Match, Dim }

    private final String needle;
    private final boolean sensitive, inventory, ids, tags, components;
    private final ItemStack[] snapshots;
    private final Result[] results;

    ContainerQuery(String text, int size, boolean sensitive, boolean inventory, boolean ids, boolean tags, boolean components) {
        this.sensitive = sensitive;
        this.inventory = inventory;
        this.ids = ids;
        this.tags = tags;
        this.components = components;
        needle = normalize(text.strip());
        snapshots = new ItemStack[size];
        results = new Result[size];
    }

    private String normalize(String value) {
        return sensitive ? value : value.toLowerCase(Locale.ROOT).replace("i\u0307", "i");
    }

    private boolean contains(String value) {
        return normalize(value).contains(needle);
    }

    private boolean matches(ItemStack stack) {
        if (contains(stack.getHoverName().getString())) return true;
        if (ids && contains(stack.typeHolder().getRegisteredName())) return true;
        if (tags && stack.typeHolder().tags().anyMatch(tag -> contains("#" + tag.location()))) return true;
        if (components) {
            for (var type : stack.getComponents().keySet()) {
                var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
                if (id != null && contains("@" + id)) return true;
            }
        }
        return false;
    }

    // Menu slot indices remain stable for this screen. A count change alone
    // cannot change a name, registry ID, tag or component type.
    int refresh(List<Slot> slots) {
        int count = 0;
        for (Slot slot : slots) {
            int i = slot.index;
            ItemStack stack = slot.getItem();
            if (needle.isEmpty() || !slot.isActive() || stack.isEmpty() || !inventory && slot.container instanceof Inventory) {
                snapshots[i] = null;
                results[i] = Result.Skip;
                continue;
            }
            if (snapshots[i] == null || !ItemStack.isSameItemSameComponents(snapshots[i], stack)) {
                snapshots[i] = stack.copy();
                results[i] = matches(stack) ? Result.Match : Result.Dim;
            }
            if (results[i] == Result.Match) count++;
        }
        return count;
    }

    Result result(Slot slot) {
        return results[slot.index];
    }
}
