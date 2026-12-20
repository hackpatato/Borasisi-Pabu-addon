package com.example.addon.modules;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.example.addon.modules.ArmorState.Alert.*;

public class ArmorStateChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(pending -> pending.apply());

        var armor = new ItemStack(Items.IRON_HELMET);
        armor.set(DataComponents.MAX_DAMAGE, 100);
        check(ArmorState.readable(armor, true, false), "self");
        check(!ArmorState.readable(armor, true, true), "unknown remote damage");
        check(!ArmorState.readable(ItemStack.EMPTY, true, false), "empty");
        check(!ArmorState.readable(new ItemStack(Items.STONE), true, false), "non-damageable");
        var wings = new ItemStack(Items.ELYTRA);
        check(!ArmorState.readable(wings, false, false), "excluded Elytra");
        check(ArmorState.readable(wings, true, false), "included Elytra");

        var state = new ArmorState();
        armor.setDamageValue(79);
        check(ArmorState.readable(armor, true, true), "explicit remote damage");
        check(state.update(armor, 20, 10, 0, 100, 0) == None, "above low");
        armor.setDamageValue(80);
        check(state.update(armor, 20, 10, 1, 100, 0) == Low, "low boundary");
        check(state.update(armor, 20, 10, 2, 100, 0) == None, "no duplicate");
        armor.setDamageValue(90);
        check(state.update(armor, 20, 10, 3, 100, 0) == Critical, "immediate escalation");
        armor.setDamageValue(100);
        check(state.update(armor, 20, 10, 200, 100, 0) == None, "no repeats at zero");
        armor.setDamageValue(85);
        check(state.update(armor, 20, 10, 201, 100, 0) == None, "partial repair");
        armor.setDamageValue(0);
        check(state.update(armor, 20, 10, 202, 100, 0) == Recovered, "repair");
        check(state.update(armor, 20, 10, 203, 100, 0) == None, "single recovery");
        wings.setDamageValue(wings.getMaxDamage() - 1);
        check(state.update(wings, 20, 10, 204, 100, 0) == Critical, "damaged Elytra");
        check(state.update(armor, 20, 10, 205, 100, 0) == Recovered, "replacement");
        check(state.update(wings, 20, 10, 206, 100, 0) == None, "cooldown");
        check(state.update(armor, 20, 10, 207, 100, 0) == None, "no recovery for suppressed warning");
        check(state.update(wings, 20, 10, 208, 100, 0) == None, "cooldown after swap");
        check(state.update(wings, 20, 10, 304, 100, 0) == Critical, "deferred warning");
        check(state.update(wings, 20, 10, 403, 100, 50) == None, "repeat respects cooldown");
        check(state.update(wings, 20, 10, 404, 100, 50) == Critical, "repeat");
        check(new ArmorState().update(wings, 20, 10, 0, 100, 0) == Critical, "independent slot");
        armor.set(DataComponents.MAX_DAMAGE, 101);
        armor.setDamageValue(80);
        check(new ArmorState().update(armor, 20, 10, 0, 0, 0) == None, "no percentage rounding");
        System.out.println("ArmorState checks passed");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
