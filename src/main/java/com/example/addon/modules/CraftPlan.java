package com.example.addon.modules;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.*;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

record CraftPlan(RecipeDisplayEntry entry, ItemStack result, List<Ingredient> needs) {
    static CraftPlan select(List<RecipeDisplayEntry> entries, ContextMap context, int size, String output, String material) {
        Identifier id = Identifier.tryParse(output.trim());
        Identifier variant = Identifier.tryParse(material.trim());
        if (id == null || !material.isBlank() && variant == null) return null;
        ItemStack sample = material.isBlank() ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(variant)
            .map(ItemStack::new).orElse(ItemStack.EMPTY);
        if (!material.isBlank() && sample.isEmpty()) return null;
        CraftPlan match = null;
        for (var entry : entries) {
            var display = entry.display();
            if (display instanceof ShapedCraftingRecipeDisplay shaped) {
                if (shaped.width() > size || shaped.height() > size) continue;
            } else if (!(display instanceof ShapelessCraftingRecipeDisplay loose)
                || loose.ingredients().size() > size * size) continue;
            var needs = entry.craftingRequirements().orElse(List.of());
            if (needs.isEmpty() || needs.size() > size * size) continue;
            var outputs = entry.resultItems(context);
            if (outputs.size() != 1) continue;
            var result = outputs.getFirst();
            if (result.isEmpty() || result.getCount() > result.getMaxStackSize()
                || !BuiltInRegistries.ITEM.getKey(result.getItem()).equals(id)) continue;
            if (!sample.isEmpty() && needs.stream().noneMatch(i -> i.test(sample))) continue;
            if (match != null && !match.entry.id().equals(entry.id())) return null;
            match = new CraftPlan(entry, result.copy(), needs);
        }
        return match;
    }

    String materials(ContextMap context) {
        return needs.stream().map(i -> {
            var ids = i.display().resolveForStacks(context).stream().limit(4)
                .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).toList();
            return ids.size() > 3 ? String.join("/", ids.subList(0, 3)) + "/..." : String.join("/", ids);
        }).collect(Collectors.joining(", "));
    }

    // Lists use player inventory order (hotbar first). Simulate only on copies.
    static List<ItemStack> copy(List<ItemStack> stacks) {
        return stacks.stream().map(ItemStack::copy).collect(Collectors.toCollection(ArrayList::new));
    }

    static boolean matches(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        }
        return true;
    }

    int maximum(List<ItemStack> inventory, int cap) {
        var simulation = copy(inventory);
        int count = 0;
        while (count < cap) {
            var inputs = consume(simulation);
            if (inputs == null || !insert(simulation, result, true)) break;
            for (var input : inputs) {
                var rest = remainder(input);
                if (!rest.isEmpty() && !insert(simulation, rest, false)) return count;
            }
            count++;
        }
        return count;
    }

    private List<ItemStack> consume(List<ItemStack> inventory) {
        var contents = new StackedItemContents();
        inventory.forEach(contents::accountSimpleStack);
        var chosen = new ArrayList<Holder<Item>>();
        if (!contents.canCraft(needs, chosen::add)) return null;
        var inputs = new ArrayList<ItemStack>();
        for (var item : chosen) {
            var stack = inventory.stream().filter(s -> !s.isEmpty() && s.is(item) && Inventory.isUsableForCrafting(s))
                .findFirst().orElse(null);
            if (stack == null || !stack.getComponentsPatch().isEmpty()) return null;
            inputs.add(stack.split(1));
        }
        return inputs;
    }

    // Check the actual server choice for ingredients with alternatives.
    boolean placed(List<ItemStack> before, List<ItemStack> inventory, List<ItemStack> grid, ItemStack output) {
        if (!ItemStack.matches(result, output)) return false;
        var remaining = copy(before);
        var contents = new StackedItemContents();
        int used = 0;
        for (var stack : grid) {
            if (stack.isEmpty()) continue;
            if (stack.getCount() != 1 || !stack.getComponentsPatch().isEmpty()) return false;
            var source = remaining.stream().filter(s -> ItemStack.isSameItemSameComponents(s, stack))
                .findFirst().orElse(null);
            if (source == null) return false;
            source.shrink(1);
            contents.accountSimpleStack(stack);
            used++;
        }
        return used == needs.size() && contents.canCraft(needs, null) && matches(remaining, inventory);
    }

    static ItemStack remainder(ItemStack input) {
        if (input.isEmpty()) return ItemStack.EMPTY;
        var template = input.getItem().getCraftingRemainder();
        return template == null ? ItemStack.EMPTY : template.create();
    }

    // Vanilla quick-moves results backwards and grid items forwards through the menu.
    static boolean insert(List<ItemStack> inventory, ItemStack stack, boolean reverse) {
        int left = stack.getCount();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < 36; i++) {
                int index = ((reverse ? 35 - i : i) + 9) % 36;
                var slot = inventory.get(index);
                if (pass == 1 && slot.isEmpty()) {
                    inventory.set(index, stack.copyWithCount(left));
                    return true;
                }
                if (pass == 0 && ItemStack.isSameItemSameComponents(slot, stack)) {
                    int add = Math.min(left, Math.max(0, slot.getMaxStackSize() - slot.getCount()));
                    slot.grow(add);
                    left -= add;
                    if (left == 0) return true;
                }
            }
        }
        return false;
    }
}
