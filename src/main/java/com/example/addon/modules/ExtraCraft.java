package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.meteor.KeyInputEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.util.List;

public class ExtraCraft extends Module {
    public enum Mode { Preview, Once, Amount, Repeat }
    private enum Phase { Placement, Result, Remainder }

    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Keybind> key = group.add(new KeybindSetting.Builder()
        .name("start-key").description("Keyboard shortcut to start or stop inside a crafting screen.")
        .defaultValue(Keybind.none()).build());
    private final Setting<String> output = group.add(new StringSetting.Builder()
        .name("output").description("Item ID of a unique unlocked crafting result.").defaultValue("minecraft:crafting_table").build());
    private final Setting<String> material = group.add(new StringSetting.Builder()
        .name("ingredient").description("Optional ingredient ID to distinguish recipes. Does not restrict tag choices.")
        .defaultValue("").build());
    private final Setting<Mode> mode = group.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("Preview or craft a limited number of batches.").defaultValue(Mode.Preview).build());
    private final Setting<Integer> amount = number("amount", "Batches in Amount mode.", 4, 64);
    private final Setting<Integer> cap = number("session-cap", "Maximum batches per key press.", 16, 64);
    private final Setting<Integer> interval = number("interval", "Minimum ticks between actions.", 3, 20);
    private final Setting<Integer> timeout = number("timeout", "Ticks to wait for each server update.", 60, 200);
    private final Setting<Boolean> inventory = group.add(new BoolSetting.Builder()
        .name("inventory").description("Allow the 2x2 inventory grid.").defaultValue(true).build());
    private final Setting<Boolean> table = group.add(new BoolSetting.Builder()
        .name("table").description("Allow crafting tables.").defaultValue(true).build());

    private LocalPlayer player;
    private Screen screen;
    private AbstractCraftingMenu menu;
    private CraftPlan plan;
    private Phase phase;
    private List<ItemStack> expected, expectedGrid;
    private int limit, completed, delay, remaining;
    private Packet<?> own;
    private volatile boolean interrupted;

    public ExtraCraft() {
        super(AddonTemplate.CATEGORY, "extra-craft", "Preview or repeat one unlocked recipe on an open crafting screen.");
    }

    private Setting<Integer> number(String name, String description, int value, int max) {
        return group.add(new IntSetting.Builder().name(name).description(description).defaultValue(value)
            .range(1, max).sliderRange(1, max).build());
    }

    @Override public void onDeactivate() { clear(); }
    @EventHandler private void leave(GameLeftEvent event) { clear(); }

    private void clear() {
        screen = null;
        menu = null;
        player = null;
        plan = null;
        expected = expectedGrid = null;
        completed = 0;
        interrupted = false;
    }

    private void stop(String reason) {
        info("Confirmed " + completed + " batches. " + reason);
        clear();
    }

    private boolean busy() {
        return InventoryActions.busy() || Modules.get().isActive(AutoSorter.class)
            || Modules.get().isActive(AutoTrader.class);
    }

    private List<RecipeDisplayEntry> recipes() {
        return player.getRecipeBook().getCollections().stream().flatMap(c -> c.getRecipes().stream()).toList();
    }

    private List<ItemStack> items() { return player.getInventory().getNonEquipmentItems(); }
    private List<ItemStack> grid() { return menu.getInputGridSlots().stream().map(Slot::getItem).toList(); }
    private ItemStack result() { return menu.getResultSlot().getItem(); }

    @EventHandler
    private void key(KeyInputEvent event) {
        if (event.action != KeyAction.Press || !key.get().isSet() || !key.get().matches(event.input)) return;
        if (menu != null) {
            event.setCancelled(true);
            stop("Cancelled. Check the grid.");
            return;
        }
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.player.isSpectator()) return;
        var current = mc.gui.screen();
        if (current instanceof InventoryScreen inv && inventory.get()) menu = inv.getMenu();
        else if (current instanceof CraftingScreen craft && table.get()) menu = craft.getMenu();
        else return;
        event.setCancelled(true);
        player = mc.player;
        screen = current;
        interrupted = false;
        if (menu != player.containerMenu || !menu.getCarried().isEmpty() || !result().isEmpty()
            || menu.getInputGridSlots().stream().anyMatch(Slot::hasItem)) {
            stop("Start with an empty grid and cursor.");
            return;
        }
        plan = CraftPlan.select(recipes(), SlotDisplayContext.fromLevel(mc.level), menu.getGridWidth(), output.get(), material.get());
        if (plan == null) {
            stop("No unique supported recipe. Check the output, ingredient, grid size and recipe book.");
            return;
        }
        int max = plan.maximum(items(), cap.get());
        info("Per batch: " + plan.result() + ". Needs: " + plan.materials(SlotDisplayContext.fromLevel(mc.level)) + ". Estimated batches within cap: " + max);
        if (mode.get() == Mode.Preview) {
            clear();
            return;
        }
        limit = switch (mode.get()) {
            case Once -> 1;
            case Amount -> Math.min(amount.get(), cap.get());
            default -> cap.get();
        };
        if (busy()) stop("Disable competing inventory modules.");
        else if (max == 0) stop("Check ingredients, custom components and available space.");
        else place();
    }

    private void place() {
        expected = CraftPlan.copy(items());
        send(new ServerboundPlaceRecipePacket(menu.containerId, plan.entry().id(), false), Phase.Placement);
    }

    private void send(Packet<?> packet, Phase next) {
        phase = next;
        remaining = Math.max(timeout.get(), interval.get());
        delay = interval.get();
        own = packet;
        try {
            player.connection.send(packet);
        } finally {
            own = null;
        }
    }

    @EventHandler
    private void sent(PacketEvent.Sent event) {
        if (menu != null && event.packet != own && (event.packet instanceof ServerboundContainerClickPacket
            || event.packet instanceof ServerboundPlaceRecipePacket || event.packet instanceof ServerboundContainerClosePacket
            || event.packet instanceof ServerboundSetCreativeModeSlotPacket)) interrupted = true;
    }

    @EventHandler
    private void tick(TickEvent.Post event) {
        if (menu == null) return;
        if (mc.player != player || mc.level != player.level() || !player.isAlive() || player.isSpectator()
            || mc.gui.screen() != screen || player.containerMenu != menu || interrupted || busy()
            || !menu.getCarried().isEmpty()) {
            stop("Screen or inventory control changed.");
            return;
        }
        if (--remaining < 0) {
            stop("Sync timeout. Inspect the grid before restarting.");
            return;
        }
        if (--delay > 0) return;
        if (phase == Phase.Placement) {
            collect();
            return;
        }
        if (!result().isEmpty() || !CraftPlan.matches(expected, items()) || !CraftPlan.matches(expectedGrid, grid())) return;
        if (phase == Phase.Result) completed++;
        for (int i = 0; i < expectedGrid.size(); i++) {
            var rest = expectedGrid.get(i);
            if (rest.isEmpty()) continue;
            if (!CraftPlan.insert(expected, rest, false)) {
                stop("No space for remainder.");
                return;
            }
            expectedGrid.set(i, ItemStack.EMPTY);
            send(InventoryActions.quickMove(player.connection, menu, menu.getInputGridSlots().get(i).index), Phase.Remainder);
            return;
        }
        if (completed >= limit) stop("Limit reached.");
        else if (plan.maximum(items(), 1) == 0 || !recipes().contains(plan.entry())) stop("Recipe, materials or space unavailable.");
        else place();
    }

    private void collect() {
        var inputs = grid();
        if (!plan.placed(expected, items(), inputs, result())) return;
        expected = CraftPlan.copy(items());
        expectedGrid = CraftPlan.copy(inputs.stream().map(CraftPlan::remainder).toList());
        if (!CraftPlan.insert(expected, plan.result(), true)) {
            stop("No space for output.");
            return;
        }
        var reserved = CraftPlan.copy(expected);
        for (var rest : expectedGrid) {
            if (!rest.isEmpty() && !CraftPlan.insert(reserved, rest, false)) {
                stop("No space for remainders.");
                return;
            }
        }
        // A single ingredient per occupied slot bounds vanilla quick-move to one batch.
        send(InventoryActions.quickMove(player.connection, menu, menu.getResultSlot().index), Phase.Result);
    }
}
