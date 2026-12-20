package com.example.addon.modules;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.List;
import java.util.Set;

final class TradePlan {
    record Entry(Identifier id, int count) {
        static Entry parse(String text) {
            int split = text.lastIndexOf('*');
            if (split < 1) throw new IllegalArgumentException();
            Identifier id = Identifier.tryParse(text.substring(0, split));
            int count = Integer.parseInt(text.substring(split + 1));
            if (id == null || id.getPath().isEmpty() || count < 1) throw new IllegalArgumentException();
            return new Entry(id, count);
        }

        boolean permits(ItemStack cost) {
            return !cost.isEmpty() && cost.typeHolder().is(id) && cost.getCount() <= count;
        }
    }

    record Rule(Entry first, Entry second, Entry result, Entry enchantment, boolean exact) {
        static Rule parse(String text) {
            String[] parts = text.strip().split("\\s+");
            if (parts.length < 3 || parts.length > 4) throw new IllegalArgumentException();
            boolean exact = parts[2].startsWith("=");
            return new Rule(Entry.parse(parts[0]), parts[1].equals("-") ? null : Entry.parse(parts[1]),
                Entry.parse(exact ? parts[2].substring(1) : parts[2]),
                parts.length == 4 ? Entry.parse(parts[3]) : null, exact);
        }

        boolean matches(MerchantOffer offer, ItemStack sample) {
            ItemStack output = offer.getResult();
            if (!first.permits(offer.getCostA()) || !result.permits(output) || output.getCount() != result.count) return false;
            if (second == null ? !offer.getCostB().isEmpty() : !second.permits(offer.getCostB())) return false;
            if (exact && !ItemStack.isSameItemSameComponents(output, sample)) return false;
            if (enchantment == null) return exact || output.getItem() != Items.ENCHANTED_BOOK;
            var enchants = EnchantmentHelper.getEnchantmentsForCrafting(output);
            return enchants.keySet().stream().anyMatch(key -> key.is(enchantment.id) && enchants.getLevel(key) >= enchantment.count);
        }
    }

    static boolean allowed(MerchantOffer offer, List<Rule> rules, boolean all, Set<Item> protectedItems, ItemStack sample) {
        ItemStack a = offer.getCostA(), b = offer.getCostB();
        if (offer.isOutOfStock() || a.isEmpty() || offer.getResult().isEmpty() || protectedItems.contains(a.getItem())
            || !b.isEmpty() && protectedItems.contains(b.getItem())) return false;
        return all || rules.stream().anyMatch(rule -> rule.matches(offer, sample));
    }

    // Vanilla fills each payment with compatible stacks in menu order.
    private static ItemStack payment(ItemCost cost, List<ItemStack> inventory) {
        ItemStack payment = ItemStack.EMPTY;
        for (ItemStack stack : inventory) {
            if (stack.isEmpty() || !cost.test(stack)) continue;
            if (!payment.isEmpty() && !ItemStack.isSameItemSameComponents(payment, stack)) continue;
            int amount = Math.min(stack.getCount(), stack.getMaxStackSize() - payment.getCount());
            payment = stack.copyWithCount(payment.getCount() + amount);
            stack.shrink(amount);
            if (payment.getCount() == payment.getMaxStackSize()) break;
        }
        return payment;
    }

    static boolean affordable(MerchantOffer offer, List<ItemStack> inventory) {
        var copy = inventory.stream().map(ItemStack::copy).toList();
        ItemStack a = payment(offer.getItemCostA(), copy);
        ItemStack b = offer.getItemCostB().map(cost -> payment(cost, copy)).orElse(ItemStack.EMPTY);
        return offer.satisfiedBy(a, b);
    }

    // Reserve capacity for unused payments returned when the screen closes.
    static int destination(List<ItemStack> inventory, ItemStack output, ItemStack a, ItemStack b) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < inventory.size(); i++) {
                ItemStack stack = inventory.get(i);
                if (stack.isEmpty() != (pass == 1)) continue;
                if (!stack.isEmpty() && !ItemStack.isSameItemSameComponents(stack, output)) continue;
                if (stack.getCount() + output.getCount() > output.getMaxStackSize()) continue;
                var copy = new java.util.ArrayList<>(inventory.stream().map(ItemStack::copy).toList());
                copy.set(i, output.copyWithCount(stack.getCount() + output.getCount()));
                if (fits(copy, a) && fits(copy, b)) return i;
            }
        }
        return -1;
    }

    private static boolean fits(List<ItemStack> inventory, ItemStack returned) {
        if (returned.isEmpty()) return true;
        int count = returned.getCount();
        for (ItemStack stack : inventory) {
            if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, returned)) continue;
            int add = Math.min(count, stack.getMaxStackSize() - stack.getCount());
            stack.grow(add);
            count -= add;
            if (count == 0) return true;
        }
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.get(i).isEmpty()) {
                inventory.set(i, returned.copyWithCount(count));
                return true;
            }
        }
        return false;
    }
}
