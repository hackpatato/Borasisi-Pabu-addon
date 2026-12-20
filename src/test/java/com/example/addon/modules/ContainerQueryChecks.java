package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;

public class ContainerQueryChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(pending -> pending.apply());
        var logs = TagKey.create(Registries.ITEM, Identifier.parse("minecraft:logs"));
        BuiltInRegistries.ITEM.prepareTagReload(new TagLoader.LoadResult<>(Registries.ITEM,
            Map.of(logs, List.of(new ItemStack(Items.OAK_LOG).typeHolder())))).apply();

        checkMenu(ChestMenu.threeRows(1, inventory()));
        checkMenu(ChestMenu.sixRows(2, inventory()));
        checkMenu(new ShulkerBoxMenu(3, inventory()));
        System.out.println("ContainerQuery checks passed");
    }

    private static Inventory inventory() {
        return new Inventory(null, new EntityEquipment());
    }

    private static void checkMenu(AbstractContainerMenu menu) {
        var slots = menu.slots;
        int size = slots.size();
        var named = new ItemStack(Items.OAK_LOG, 32);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("İpek Sandığı"));
        menu.getSlot(0).set(named);
        menu.getSlot(size - 37).set(named.copyWithCount(3));
        menu.getSlot(size - 36).set(named.copy());
        menu.getSlot(size - 1).set(named.copy());
        menu.getSlot(1).set(new ItemStack(Items.DIRT));
        menu.setCarried(new ItemStack(Items.EMERALD));
        var before = slots.stream().map(slot -> slot.getItem().copy()).toList();

        var byName = new ContainerQuery(" ipek ", size, false, false, false, false, false);
        check(byName.refresh(slots) == 2, "duplicate custom names");
        check(byName.result(slots.get(1)) == ContainerQuery.Result.Dim, "non-match");
        check(byName.result(slots.get(2)) == ContainerQuery.Result.Skip, "empty");
        check(byName.result(slots.getLast()) == ContainerQuery.Result.Skip, "protected hotbar scope");
        check(new ContainerQuery("ipek", size, true, false, true, true, true).refresh(slots) == 0, "case sensitivity");
        check(new ContainerQuery("İpek", size, true, true, false, false, false).refresh(slots) == 4, "inventory scope");
        check(new ContainerQuery("minecraft:oak_log", size, false, false, true, false, false).refresh(slots) == 2, "ID");
        check(new ContainerQuery("minecraft:oak_log", size, false, false, false, false, false).refresh(slots) == 0, "disabled IDs");
        check(new ContainerQuery("#minecraft:logs", size, false, false, false, true, false).refresh(slots) == 2, "tag");
        check(new ContainerQuery("@minecraft:custom_name", size, false, false, false, false, true).refresh(slots) == 2, "component");
        check(new ContainerQuery("", size, false, true, true, true, true).refresh(slots) == 0, "cleared query");
        for (int i = 0; i < size; i++) check(ItemStack.matches(before.get(i), slots.get(i).getItem()), "slot mutation");
        check(menu.getCarried().is(Items.EMERALD), "cursor mutation");
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
        check(byName.refresh(slots) == 1, "in-place rename");
        menu.getSlot(size - 37).set(ItemStack.EMPTY);
        check(byName.refresh(slots) == 0, "removed item");
        menu.getSlot(2).set(before.getFirst().copy());
        check(byName.refresh(slots) == 1, "new slot");
    }

    private static void check(boolean result, String description) {
        if (!result) throw new AssertionError(description);
    }
}
