package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.display.*;

import java.util.*;

public class CraftPlanChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(p -> p.apply());

        var oak = Ingredient.of(Items.OAK_PLANKS);
        var bamboo = Ingredient.of(Items.BAMBOO);
        var station = new SlotDisplay.ItemSlotDisplay(Items.CRAFTING_TABLE);
        var sticks = new SlotDisplay.ItemStackSlotDisplay(new ItemStackTemplate(Items.STICK, 4));
        var display = new ShapedCraftingRecipeDisplay(1, 2, List.of(oak.display(), oak.display()), sticks, station);
        var recipe = entry(1, display, List.of(oak, oak));
        var alt = entry(2, new ShapedCraftingRecipeDisplay(1, 2, List.of(bamboo.display(), bamboo.display()),
            new SlotDisplay.ItemSlotDisplay(Items.STICK), station), List.of(bamboo, bamboo));
        var recipes = List.of(recipe, alt);
        check(CraftPlan.select(recipes, ContextMap.EMPTY, 2, "stick", "") == null, "ambiguous recipe");
        check(CraftPlan.select(recipes, ContextMap.EMPTY, 2, "torch", "") == null, "unavailable recipe");
        var plan = CraftPlan.select(recipes, ContextMap.EMPTY, 2, "minecraft:stick", "oak_planks");
        check(plan != null && plan.result().getCount() == 4 && plan.materials(ContextMap.EMPTY).contains("oak_planks"), "variant");
        var wide = entry(3, new ShapedCraftingRecipeDisplay(3, 1, Collections.nCopies(3, oak.display()),
            new SlotDisplay.ItemSlotDisplay(Items.OAK_SLAB), station), Collections.nCopies(3, oak));
        check(CraftPlan.select(List.of(wide), ContextMap.EMPTY, 2, "oak_slab", "") == null, "too wide");
        check(CraftPlan.select(List.of(wide), ContextMap.EMPTY, 3, "oak_slab", "") != null, "table");

        var inventory = new ArrayList<>(Collections.nCopies(36, ItemStack.EMPTY));
        inventory.set(0, new ItemStack(Items.OAK_PLANKS, 7));
        check(plan.maximum(inventory, 1) == 1 && plan.maximum(inventory, 64) == 3, "once and bulk");
        check(inventory.getFirst().getCount() == 7 && inventory.get(8).isEmpty(), "preview unchanged");
        var placed = CraftPlan.copy(inventory);
        placed.getFirst().shrink(2);
        var grid = List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS), ItemStack.EMPTY, ItemStack.EMPTY);
        check(!plan.placed(inventory, inventory, grid, plan.result()), "partial sync");
        check(plan.placed(inventory, placed, grid, plan.result()), "server placement");
        var renamed = plan.result().copy();
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("changed"));
        check(!plan.placed(inventory, placed, grid, renamed), "different components");
        check(!plan.placed(inventory, placed, List.of(new ItemStack(Items.OAK_PLANKS, 2)), plan.result()), "stacked grid");
        inventory.getFirst().set(DataComponents.CUSTOM_NAME, Component.literal("protected"));
        check(plan.maximum(inventory, 64) == 0, "custom materials");
        Collections.fill(inventory, new ItemStack(Items.STONE, 64));
        inventory.set(0, new ItemStack(Items.OAK_PLANKS, 7));
        check(plan.maximum(inventory, 64) == 0, "full inventory");
        inventory.set(8, new ItemStack(Items.STICK, 60));
        check(plan.maximum(inventory, 64) == 1, "merge capacity");
        inventory.set(8, new ItemStack(Items.STICK, 61));
        check(plan.maximum(inventory, 64) == 0, "partial output forbidden");

        var milk = Ingredient.of(Items.MILK_BUCKET);
        var bucketRecipe = entry(4, new ShapelessCraftingRecipeDisplay(List.of(milk.display()),
            new SlotDisplay.ItemSlotDisplay(Items.CAKE), station), List.of(milk));
        var bucketPlan = CraftPlan.select(List.of(bucketRecipe), ContextMap.EMPTY, 3, "cake", "");
        inventory.set(0, new ItemStack(Items.MILK_BUCKET));
        check(CraftPlan.remainder(inventory.getFirst()).is(Items.BUCKET), "bucket remainder");
        check(bucketPlan.maximum(inventory, 1) == 0, "reserve bucket space");
        inventory.set(9, ItemStack.EMPTY);
        check(bucketPlan.maximum(inventory, 1) == 1, "room for output and bucket");
        System.out.println("CraftPlan checks passed");
    }

    private static RecipeDisplayEntry entry(int id, RecipeDisplay display, List<Ingredient> needs) {
        return new RecipeDisplayEntry(new RecipeDisplayId(id), display, OptionalInt.empty(),
            RecipeBookCategories.CRAFTING_MISC, Optional.of(needs));
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
