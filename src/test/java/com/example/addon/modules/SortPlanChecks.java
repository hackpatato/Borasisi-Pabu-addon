package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Set;

public class SortPlanChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(pending -> pending.apply());
        var stone = new ItemStack(Items.STONE, 32);
        var dirt = new ItemStack(Items.DIRT, 64);
        var named = stone.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Special"));
        var empty = ItemStack.EMPTY;
        var rules = List.of(SortPlan.Rule.parse("other 1 0 64 stone"), SortPlan.Rule.parse("a 2 8 12 stone"));
        var slots = List.of(empty, new ItemStack(Items.STONE, 60), stone, dirt);
        check(SortPlan.plan(slots, 2, "a", false, rules, empty, Set.of()),
            new SortPlan.Move(2, 1, 4), new SortPlan.Move(2, 0, 20));
        if (stone.getCount() != 32 || slots.get(1).getCount() != 60) throw new AssertionError("Preview mutated slots");
        check(SortPlan.plan(slots, 2, "other", false, rules, empty, Set.of()));
        check(SortPlan.plan(slots, 2, "a", false, rules, empty, Set.of(Items.STONE)));
        check(SortPlan.plan(List.of(dirt, stone), 1, "a", false, rules, empty, Set.of()));
        check(SortPlan.plan(List.of(stone, new ItemStack(Items.STONE, 5), empty), 1, "a", true, rules, empty, Set.of()),
            new SortPlan.Move(0, 1, 7));
        check(SortPlan.plan(List.of(stone, stone), 1, "a", true, rules, empty, Set.of()));
        check(SortPlan.plan(List.of(empty, stone, named), 1, "a", false,
            List.of(SortPlan.Rule.parse("a 1 0 0 =stone")), named, Set.of()), new SortPlan.Move(2, 0, 32));
        check(SortPlan.plan(List.of(stone, new ItemStack(Items.STONE, 60)), 1, "a", true,
            List.of(SortPlan.Rule.parse("a 1 0 62 stone")), empty, Set.of()));
        check(SortPlan.plan(List.of(stone, stone, empty), 2, "a", true, rules, empty, Set.of()),
            new SortPlan.Move(0, 2, 12));
        check(SortPlan.plan(List.of(empty, stone, stone), 1, "a", false, rules, empty, Set.of()),
            new SortPlan.Move(1, 0, 32), new SortPlan.Move(2, 0, 24));
        System.out.println("SortPlan checks passed");
    }

    private static void check(List<SortPlan.Move> actual, SortPlan.Move... expected) {
        if (!actual.equals(List.of(expected))) throw new AssertionError(actual);
    }
}
