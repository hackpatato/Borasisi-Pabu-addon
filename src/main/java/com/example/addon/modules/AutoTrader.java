package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.EntityHitResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AutoTrader extends Module {
    public enum Mode { Whitelist, All }
    private enum Phase { Offers, Payment, Result, Deposit, Done }

    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Mode> mode = group.add(new EnumSetting.Builder<Mode>()
        .name("mode").description("All permits any affordable offer except protected payments.").defaultValue(Mode.Whitelist).build());
    private final Setting<List<String>> rules = group.add(new StringListSetting.Builder()
        .name("rules").description("Input*max second*max-or-minus output*count [enchantment*level]. Prefix output with = for offhand match.").build());
    private final Setting<List<Item>> protect = group.add(new ItemListSetting.Builder()
        .name("protected-resources").description("Never spend these items, even in All mode.").build());
    private final Setting<Integer> limit = number("trade-limit", "Maximum purchases per merchant screen.", 1, 1, 64);
    private final Setting<Integer> target = number("target-output", "Stop before exceeding this many output items. Zero disables.", 0, 0, 4096);
    private final Setting<Integer> interval = number("interval", "Minimum ticks between interactions.", 4, 1, 100);
    private final Setting<Integer> timeout = number("timeout", "Maximum ticks waiting for each server update.", 60, 10, 400);
    private final Setting<Boolean> autoOpen = flag("auto-open", "Once per activation, interact with the trader under the crosshair.", false);
    private final Setting<Double> range = group.add(new DoubleSetting.Builder()
        .name("range").description("Maximum auto-open distance within normal reach.").range(1, 6).defaultValue(3.0).build());
    private final Setting<Boolean> autoClose = flag("auto-close", "Close after confirmed purchases when the limit is reached.", false);
    private final Setting<Boolean> summary = flag("summary", "Report confirmed trades and stop reason locally.", true);

    private ClientLevel world;
    private MerchantMenu menu;
    private Phase phase;
    private boolean openOnce;
    private volatile boolean interrupted;
    private Packet<?> own;
    private List<TradePlan.Rule> approved;
    private Set<Item> protectedItems;
    private MerchantOffer selected;
    private int index, maxTrades, trades, received, wait, delay, destination;
    private ItemStack priceA, priceB, result, afterA, afterB, deposited;

    public AutoTrader() {
        super(AddonTemplate.CATEGORY, "auto-trader", "Repeat one approved offer per merchant screen.");
    }

    private Setting<Integer> number(String name, String description, int value, int min, int max) {
        return group.add(new IntSetting.Builder().name(name).description(description)
            .range(min, max).sliderRange(min, Math.min(100, max)).defaultValue(value).build());
    }

    private Setting<Boolean> flag(String name, String description, boolean value) {
        return group.add(new BoolSetting.Builder().name(name).description(description).defaultValue(value).build());
    }

    @Override public void onActivate() { clear(); openOnce = autoOpen.get(); }
    @Override public void onDeactivate() { clear(); openOnce = false; }
    @EventHandler private void left(GameLeftEvent event) { onDeactivate(); }

    private void clear() {
        menu = null;
        world = null;
        selected = null;
        approved = null;
        protectedItems = null;
        priceA = priceB = result = afterA = afterB = deposited = null;
        phase = Phase.Offers;
        trades = received = delay = 0;
        interrupted = false;
    }

    private void open() {
        openOnce = false;
        if (InventoryActions.busy() || mc.gameMode == null || mc.player.isSecondaryUseActive()
            || mc.player.containerMenu != mc.player.inventoryMenu || mode.get() == Mode.Whitelist && rules.get().isEmpty()
            || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof AbstractVillager trader)
            || !(trader instanceof Villager || trader instanceof WanderingTrader) || !trader.isAlive()
            || trader.isBaby() || trader.isSleeping() || trader.isTrading() || !mc.player.isWithinEntityInteractionRange(trader, 0)
            || mc.player.getEyePosition().distanceTo(hit.getLocation()) > range.get()) return;
        mc.gameMode.interact(mc.player, trader, hit, InteractionHand.MAIN_HAND);
    }

    @EventHandler
    private void sent(PacketEvent.Sent event) {
        if (event.packet != own && (event.packet instanceof ServerboundSelectTradePacket
            || event.packet instanceof ServerboundContainerClickPacket || event.packet instanceof ServerboundContainerClosePacket))
            interrupted = true;
    }

    @EventHandler
    private void tick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            clear();
            return;
        }
        if (!(mc.gui.screen() instanceof MerchantScreen screen) || screen.getMenu() != mc.player.containerMenu) {
            if (menu != null && menu == mc.player.containerMenu) {
                phase = Phase.Done;
                return;
            }
            if (menu != null) clear();
            interrupted = false;
            if (openOnce && mc.gui.screen() == null) open();
            return;
        }
        openOnce = false;
        if (menu != screen.getMenu()) {
            boolean manual = interrupted;
            clear();
            menu = screen.getMenu();
            world = mc.level;
            wait = timeout.get();
            if (manual || menu.slots.size() != 39) {
                finish("Manual interaction or unsupported menu.");
                return;
            }
        }
        if (phase == Phase.Done) return;
        if (world != mc.level || interrupted || InventoryActions.busy()) {
            finish("Inventory control changed.");
            return;
        }
        if (delay > 0 && --delay > 0) return;
        if (--wait < 0) {
            finish("Sync timed out. Check the cursor and payment slots.");
            return;
        }
        switch (phase) {
            case Offers -> choose();
            case Payment -> purchase();
            case Result -> deposit();
            case Deposit -> confirm();
        }
    }

    private ItemStack slot(int id) { return menu.getSlot(id).getItem(); }

    private List<ItemStack> inventory() {
        return menu.slots.subList(3, 39).stream().map(slot -> slot.getItem()).toList();
    }

    private boolean permitted(MerchantOffer offer) {
        return TradePlan.allowed(offer, approved, mode.get() == Mode.All, protectedItems, mc.player.getOffhandItem())
            && (target.get() == 0 || received + offer.getResult().getCount() <= target.get());
    }

    private void choose() {
        if (menu.getOffers().isEmpty()) return;
        if (!menu.getCarried().isEmpty() || !slot(0).isEmpty() || !slot(1).isEmpty() || !slot(2).isEmpty()) {
            finish("Clear the cursor and payment slots before opening.");
            return;
        }
        try {
            approved = mode.get() == Mode.All ? List.of() : rules.get().stream()
                .filter(s -> !s.isBlank()).map(TradePlan.Rule::parse).toList();
        } catch (IllegalArgumentException e) {
            finish("Invalid trade rule.");
            return;
        }
        protectedItems = new HashSet<>(protect.get());
        List<ItemStack> inventory = inventory();
        for (index = 0; index < menu.getOffers().size(); index++) {
            MerchantOffer offer = menu.getOffers().get(index);
            if (!permitted(offer) || !TradePlan.affordable(offer, inventory)) continue;
            if (TradePlan.destination(inventory, offer.getResult(), ItemStack.EMPTY, ItemStack.EMPTY) < 0) continue;
            selected = offer;
            maxTrades = Math.min(limit.get(), offer.getMaxUses() - offer.getUses());
            priceA = offer.getCostA().copy();
            priceB = offer.getCostB().copy();
            result = offer.getResult().copy();
            menu.setSelectionHint(index);
            send(new ServerboundSelectTradePacket(index), Phase.Payment);
            return;
        }
        finish("No affordable approved offer with inventory space.");
    }

    private boolean unchanged() {
        return index < menu.getOffers().size() && menu.getOffers().get(index) == selected
            && ItemStack.matches(priceA, selected.getCostA()) && ItemStack.matches(priceB, selected.getCostB())
            && ItemStack.matches(result, selected.getResult()) && permitted(selected);
    }

    private void purchase() {
        if (!unchanged() || !menu.getCarried().isEmpty()) {
            finish("Offer or cursor changed.");
            return;
        }
        if (!selected.satisfiedBy(slot(0), slot(1)) || !ItemStack.matches(result, slot(2))) return;
        afterA = slot(0).copy();
        afterB = slot(1).copy();
        if (!selected.take(afterA, afterB) || TradePlan.destination(inventory(), result, afterA, afterB) < 0) {
            finish("Insufficient room for output and remaining payments.");
            return;
        }
        // One normal pickup. Quick-move could buy more than the requested limit.
        send(InventoryActions.pickup(mc.player.connection, menu, 2, false), Phase.Result);
    }

    private void deposit() {
        if (!ItemStack.matches(menu.getCarried(), result) || !ItemStack.matches(slot(0), afterA)
            || !ItemStack.matches(slot(1), afterB)) return;
        int available = TradePlan.destination(inventory(), result, afterA, afterB);
        if (available < 0) {
            finish("No room. Place the cursor item manually.");
            return;
        }
        destination = available + 3;
        deposited = result.copyWithCount(slot(destination).getCount() + result.getCount());
        send(InventoryActions.pickup(mc.player.connection, menu, destination, false), Phase.Deposit);
    }

    private void confirm() {
        if (!menu.getCarried().isEmpty() || !ItemStack.matches(slot(destination), deposited)) return;
        trades++;
        received += result.getCount();
        if (trades >= maxTrades || target.get() > 0 && received + result.getCount() > target.get()) {
            finish("Limit reached.");
            if (autoClose.get()) mc.player.closeContainer();
        } else if (!unchanged() || !ItemStack.matches(slot(0), afterA) || !ItemStack.matches(slot(1), afterB)) {
            finish("Offer or payments changed.");
        } else if (selected.satisfiedBy(slot(0), slot(1))) {
            phase = Phase.Payment;
            wait = timeout.get();
        } else {
            // Reselect only the pinned offer, once, when another stack can fund it.
            var available = new ArrayList<>(inventory());
            available.add(afterA);
            available.add(afterB);
            if (!TradePlan.affordable(selected, available)
                || TradePlan.destination(inventory(), result, afterA, afterB) < 0) {
                finish("Insufficient resources or space.");
                return;
            }
            send(new ServerboundSelectTradePacket(index), Phase.Payment);
        }
    }

    private void send(Packet<?> packet, Phase next) {
        phase = next;
        wait = timeout.get();
        delay = interval.get();
        own = packet;
        try {
            mc.player.connection.send(packet);
        } finally {
            own = null;
        }
    }

    private void finish(String reason) {
        phase = Phase.Done;
        if (summary.get()) info("Confirmed " + trades + " trades, " + received + " items. " + reason);
    }
}
