package com.example.addon.modules;

import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.misc.InventoryTweaks;
import meteordevelopment.meteorclient.systems.modules.player.AutoReplenish;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;

final class InventoryActions {
    static boolean busy() {
        return Modules.get().isActive(InventoryTweaks.class) || Modules.get().isActive(AutoReplenish.class);
    }

    // Leave the menu unchanged so the next step can wait for vanilla server deltas.
    static ServerboundContainerClickPacket pickup(ClientPacketListener connection, AbstractContainerMenu menu, int slot, boolean right) {
        return click(connection, menu, slot, right, ContainerInput.PICKUP);
    }

    static ServerboundContainerClickPacket quickMove(ClientPacketListener connection, AbstractContainerMenu menu, int slot) {
        return click(connection, menu, slot, false, ContainerInput.QUICK_MOVE);
    }

    private static ServerboundContainerClickPacket click(ClientPacketListener connection, AbstractContainerMenu menu, int slot, boolean right, ContainerInput input) {
        var carried = HashedStack.create(menu.getCarried(), connection.decoratedHashOpsGenenerator());
        return new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), (short) slot,
            (byte) (right ? 1 : 0), input, Int2ObjectMaps.emptyMap(), carried);
    }
}
