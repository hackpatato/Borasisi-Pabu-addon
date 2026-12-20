package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public class TradePlanChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var lookup = VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(pending -> pending.apply());
        var enchantments = lookup.lookupOrThrow(Registries.ENCHANTMENT);
        var stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        stored.set(enchantments.getOrThrow(Enchantments.UNBREAKING), 3);
        var output = new ItemStack(Items.ENCHANTED_BOOK);
        output.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        var trade = new MerchantOffer(new ItemCost(Items.EMERALD, 15), Optional.of(new ItemCost(Items.BOOK)), output, 5, 1, 0f);
        var empty = ItemStack.EMPTY;
        var rule = TradePlan.Rule.parse("emerald*12 book*1 enchanted_book*1 unbreaking*3");
        check(!rule.matches(trade, empty), "price cap");
        trade.setSpecialPriceDiff(-3);
        check(rule.matches(trade, empty), "discount");
        check(!TradePlan.Rule.parse("emerald*12 book*1 enchanted_book*1 mending*1").matches(trade, empty), "wrong enchantment");
        check(!TradePlan.Rule.parse("emerald*12 book*1 enchanted_book*1 unbreaking*4").matches(trade, empty), "low level");
        check(!TradePlan.Rule.parse("emerald*12 - enchanted_book*1 unbreaking*3").matches(trade, empty), "unexpected second cost");
        check(!TradePlan.Rule.parse("emerald*12 book*1 enchanted_book*1").matches(trade, empty), "unspecified book");
        var exact = TradePlan.Rule.parse("emerald*12 book*1 =enchanted_book*1");
        check(exact.matches(trade, output) && !exact.matches(trade, new ItemStack(Items.ENCHANTED_BOOK)), "components");
        check(!TradePlan.allowed(trade, List.of(), false, Set.of(), empty), "empty whitelist");
        check(TradePlan.allowed(trade, List.of(rule), false, Set.of(), empty), "approved");
        check(!TradePlan.allowed(trade, List.of(), true, Set.of(Items.BOOK), empty), "protected payment");
        var money = new ItemStack(Items.EMERALD, 6);
        var book = new ItemStack(Items.BOOK);
        check(!TradePlan.affordable(trade, List.of(money, book)), "insufficient payment");
        check(!TradePlan.affordable(trade, List.of(money, money)), "missing book");
        check(TradePlan.affordable(trade, List.of(money, money, book)), "split payment");
        check(money.getCount() == 6 && book.getCount() == 1, "inventory unchanged");
        check(TradePlan.destination(List.of(book), output, empty, empty) == -1, "full inventory");
        check(TradePlan.destination(List.of(empty), output, money, empty) == -1, "return space");
        check(TradePlan.destination(List.of(empty, money), output, money, empty) == 0, "remaining payment fits");
        var menu = new MerchantMenu(1, new Inventory(null, new EntityEquipment()));
        menu.getOffers().add(trade);
        menu.getSlot(3).set(money.copy());
        menu.getSlot(4).set(book.copy());
        menu.getSlot(5).set(money.copy());
        menu.setSelectionHint(0);
        menu.tryMoveItems(0);
        var first = menu.getSlot(0).getItem().copy();
        var second = menu.getSlot(1).getItem().copy();
        check(ItemStack.matches(output, menu.getSlot(2).getItem()), "vanilla output");
        check(trade.take(first, second) && first.isEmpty() && second.isEmpty(), "discounted two-slot charge");
        trade.resetSpecialPriceDiff();
        check(!rule.matches(trade, empty), "discount lost");
        trade.setToOutOfStock();
        check(!TradePlan.allowed(trade, List.of(), true, Set.of(), empty), "exhausted");
        var single = new MerchantOffer(new ItemCost(Items.EMERALD), new ItemStack(Items.BREAD, 3), 5, 1, 0f);
        check(TradePlan.affordable(single, List.of(money)), "single payment");
        check(TradePlan.Rule.parse("emerald*1 - bread*3").matches(single, empty), "one cost");
        check(!TradePlan.Rule.parse("emerald*1 - bread*2").matches(single, empty), "wrong output count");
        System.out.println("TradePlan checks passed");
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
