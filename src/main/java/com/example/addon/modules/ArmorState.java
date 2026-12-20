package com.example.addon.modules;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ArmorState {
    enum Alert { None, Low, Critical, Recovered }

    private Item item;
    private Alert severity = Alert.None;
    private long lastLow = -1;
    private long lastCritical = -1;
    private boolean pending;
    private boolean warned;

    static boolean readable(ItemStack stack, boolean includeElytra, boolean remote) {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) return false;
        if (!includeElytra && stack.getItem() == Items.ELYTRA) return false;
        if (!remote) return true;

        // Do not treat the item's default damage (zero) as a remote observation.
        Integer damage = stack.getComponentsPatch().get(DataComponentMap.EMPTY, DataComponents.DAMAGE);
        return damage != null && damage >= 0 && damage <= stack.getMaxDamage();
    }

    Alert update(ItemStack stack, int low, int critical, long tick, int cooldown, int repeat) {
        int maximum = stack.getMaxDamage();
        long remaining = (long) (maximum - stack.getDamageValue()) * 100;
        Alert next = remaining <= (long) maximum * critical ? Alert.Critical
            : remaining <= (long) maximum * low ? Alert.Low : Alert.None;
        boolean replacement = item != stack.getItem();
        item = stack.getItem();
        Alert previous = severity;
        severity = next;
        if (next == Alert.None) {
            pending = false;
            boolean recovered = warned;
            warned = false;
            return recovered ? Alert.Recovered : Alert.None;
        }

        // Repairing from critical to low is not a new low warning.
        if (replacement || previous != next) {
            pending = replacement || previous == Alert.None || next == Alert.Critical;
        }
        long last = next == Alert.Critical ? lastCritical : lastLow;
        if (last >= 0 && tick - last < cooldown) return Alert.None;
        if (!pending && (repeat == 0 || tick - Math.max(lastLow, lastCritical) < repeat)) return Alert.None;
        warned = true;
        pending = false;
        if (next == Alert.Critical) lastCritical = tick;
        else lastLow = tick;
        return next;
    }
}
