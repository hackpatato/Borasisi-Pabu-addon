package com.example.addon.modules;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

final class SortPlan {
    record Rule(String destination, int priority, int keep, int target, Identifier id, boolean tag, boolean exact) {
        static Rule parse(String line) {
            String[] parts = line.strip().split("\\s+");
            if (parts.length != 5 || !parts[0].matches("[a-zA-Z0-9_-]+")) throw new IllegalArgumentException();
            int keep = Integer.parseInt(parts[2]);
            int target = Integer.parseInt(parts[3]);
            if (keep < 0 || target < 0) throw new IllegalArgumentException();
            String selector = parts[4];
            boolean exact = selector.startsWith("=");
            if (exact) selector = selector.substring(1);
            boolean tag = selector.startsWith("#");
            Identifier id = Identifier.tryParse(tag ? selector.substring(1) : selector);
            if (id == null || id.getPath().isEmpty()) throw new IllegalArgumentException();
            return new Rule(parts[0], Integer.parseInt(parts[1]), keep, target, id, tag, exact);
        }

        boolean matches(ItemStack stack, ItemStack sample) {
            if (exact && !ItemStack.isSameItemSameComponents(stack, sample)) return false;
            return tag ? stack.typeHolder().is(TagKey.create(Registries.ITEM, id)) : stack.typeHolder().is(id);
        }
    }

    record Move(int from, int to, int amount) {}

    // Slots are in ChestMenu order. The caller excludes the protected hotbar.
    static List<Move> plan(List<ItemStack> slots, int chestSize, String destination, boolean pull,
                           List<Rule> rules, ItemStack sample, Set<Item> protectedItems) {
        var work = new ArrayList<ItemStack>();
        for (ItemStack stack : slots) work.add(stack.copy());
        var ordered = rules.stream().sorted(Comparator.comparingInt(Rule::priority).reversed()).toList();
        var moves = new ArrayList<Move>();
        int start = pull ? 0 : chestSize;
        int end = pull ? chestSize : work.size();
        for (int i = start; i < end; i++) {
            ItemStack source = work.get(i);
            if (source.isEmpty() || protectedItems.contains(source.getItem())) continue;
            Rule rule = winner(ordered, source, sample);
            if (rule == null || !rule.destination.equals(destination)) continue;
            // A manual close returns the entire cursor stack to the player.
            // Do not pick up a stack that could overflow during that step.
            if (pull && !fits(work, chestSize, source)) continue;
            int held = 0;
            for (int j = chestSize; j < work.size(); j++) {
                ItemStack item = work.get(j);
                if (item.isEmpty() || protectedItems.contains(item.getItem())) continue;
                if (winner(ordered, item, sample) == rule) held += item.getCount();
            }
            int remaining = Math.min(source.getCount(), pull ? rule.target - held : held - rule.keep);
            // Fill compatible stacks before allocating empty slots.
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (int j = pull ? chestSize : 0; j < (pull ? work.size() : chestSize) && remaining > 0; j++) {
                    ItemStack target = work.get(j);
                    if (target.isEmpty() != (pass == 1)) continue;
                    if (!target.isEmpty() && !ItemStack.isSameItemSameComponents(source, target)) continue;
                    int amount = Math.min(remaining, source.getMaxStackSize() - target.getCount());
                    if (amount <= 0) continue;
                    moves.add(new Move(i, j, amount));
                    work.set(j, source.copyWithCount(target.getCount() + amount));
                    source.shrink(amount);
                    remaining -= amount;
                }
            }
        }
        return moves;
    }

    private static boolean fits(List<ItemStack> work, int start, ItemStack source) {
        int needed = source.getCount();
        for (int i = start; i < work.size(); i++) {
            ItemStack slot = work.get(i);
            if (slot.isEmpty()) needed -= source.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(slot, source)) needed -= source.getMaxStackSize() - slot.getCount();
            if (needed <= 0) return true;
        }
        return false;
    }

    private static Rule winner(List<Rule> rules, ItemStack item, ItemStack sample) {
        for (Rule rule : rules) if (rule.matches(item, sample)) return rule;
        return null;
    }
}
