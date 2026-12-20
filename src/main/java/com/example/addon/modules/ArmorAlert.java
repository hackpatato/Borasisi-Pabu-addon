package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.entity.fakeplayer.FakePlayerEntity;
import meteordevelopment.meteorclient.utils.render.MeteorToast;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public class ArmorAlert extends Module {
    public enum Output { LocalChat, Toast, Both }

    private final SettingGroup general = settings.getDefaultGroup();
    private final SettingGroup gear = settings.createGroup("Equipment");
    private final SettingGroup players = settings.createGroup("Players");
    private final Setting<Integer> low = number("low", "Low durability percentage.", 20, 2, 100);
    private final Setting<Integer> critical = number("critical", "Critical percentage. Must be below low.", 10, 1, 99);
    private final Setting<Integer> cooldown = number("cooldown", "Seconds between warnings of the same severity per slot.", 5, 0, 300);
    private final Setting<Integer> repeat = number("repeat", "Reminder interval in seconds. Zero disables reminders.", 0, 0, 3600);
    private final Setting<Output> output = general.add(new EnumSetting.Builder<Output>()
        .name("output").description("Local notifications only.").defaultValue(Output.LocalChat).build());
    private final Setting<Boolean> sound = flag(general, "sound", "Play a chime for warnings.", false);
    private final Setting<Boolean> recovery = flag(general, "recovery", "Report a repair or replacement above the low threshold.", false);
    private final Setting<Boolean> helmet = flag(gear, "helmet", "Monitor head equipment.", true);
    private final Setting<Boolean> chest = flag(gear, "chestplate", "Monitor chest equipment.", true);
    private final Setting<Boolean> elytra = flag(gear, "include-elytra", "Include Elytra in the chest slot.", true);
    private final Setting<Boolean> legs = flag(gear, "leggings", "Monitor leg equipment.", true);
    private final Setting<Boolean> boots = flag(gear, "boots", "Monitor foot equipment.", true);
    private final Setting<Boolean> self = flag(players, "self", "Monitor your equipment.", true);
    private final Setting<Boolean> friends = flag(players, "friends", "Monitor visible friends with synchronized damage data.", false);
    private final Setting<Boolean> others = flag(players, "others", "Monitor visible non-friends with synchronized damage data.", false);

    private final Map<Player, EnumMap<EquipmentSlot, ArmorState>> tracked = new HashMap<>();
    private ClientLevel level;
    private Player local;
    private long tick;
    private boolean invalid;

    public ArmorAlert() {
        super(AddonTemplate.CATEGORY, "armor-alert", "Warns when equipped gear reaches low or critical durability.");
    }

    private Setting<Integer> number(String key, String description, int value, int min, int max) {
        return general.add(new IntSetting.Builder().name(key).description(description).defaultValue(value)
            .range(min, max).sliderRange(min, Math.min(max, 100)).build());
    }

    private Setting<Boolean> flag(SettingGroup group, String key, String description, boolean value) {
        return group.add(new BoolSetting.Builder().name(key).description(description).defaultValue(value).build());
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null || mc.player == null || !mc.player.isAlive()) {
            reset();
            return;
        }
        if (level != mc.level || local != mc.player) {
            reset();
            level = mc.level;
            local = mc.player;
        }
        if (critical.get() >= low.get()) {
            if (!invalid) warning("Set critical below low to resume armor monitoring.");
            invalid = true;
            tracked.clear();
            return;
        }
        invalid = false;
        tick++;
        if (self.get()) inspect(local);
        else tracked.remove(local);

        if (tick % 10 != 0) return;
        tracked.keySet().removeIf(player -> player != local && (player.isRemoved() || !player.isAlive()
            || !watch(player)));
        if (!friends.get() && !others.get()) return;
        for (var player : level.players()) {
            if (player == local || player instanceof FakePlayerEntity || !player.isAlive() || player.isSpectator()
                || player.isInvisibleTo(local) || !watch(player) || !local.hasLineOfSight(player)) continue;
            inspect(player);
        }
    }

    private boolean watch(Player player) {
        return Friends.get().isFriend(player) ? friends.get() : others.get();
    }

    private void inspect(Player player) {
        var slots = tracked.computeIfAbsent(player, ignored -> new EnumMap<>(EquipmentSlot.class));
        check(player, slots, EquipmentSlot.HEAD, helmet.get());
        check(player, slots, EquipmentSlot.CHEST, chest.get());
        check(player, slots, EquipmentSlot.LEGS, legs.get());
        check(player, slots, EquipmentSlot.FEET, boots.get());
    }

    private void check(Player player, EnumMap<EquipmentSlot, ArmorState> slots, EquipmentSlot slot, boolean enabled) {
        ItemStack stack = player.getItemBySlot(slot);
        if (!enabled || !ArmorState.readable(stack, elytra.get(), player != local)) {
            slots.remove(slot);
            return;
        }
        var state = slots.computeIfAbsent(slot, ignored -> new ArmorState());
        var alert = state.update(stack, low.get(), critical.get(), tick, cooldown.get() * 20, repeat.get() * 20);
        if (alert == ArmorState.Alert.None || alert == ArmorState.Alert.Recovered && !recovery.get()) return;

        String owner = player == local ? "You" : player.getName().getString();
        String detail = stack.getItem() == Items.ELYTRA ? "Elytra" : slot.getName();
        if (player == local) detail += " " + (stack.getMaxDamage() - stack.getDamageValue()) + "/" + stack.getMaxDamage();
        if (output.get() != Output.Toast) {
            if (alert == ArmorState.Alert.Recovered) info("%s | %s | %s", owner, detail, alert);
            else warning("%s | %s | %s", owner, detail, alert);
        }
        boolean chime = sound.get() && alert != ArmorState.Alert.Recovered;
        if (output.get() != Output.LocalChat) {
            var audio = SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f, chime ? 1 : 0);
            mc.gui.toastManager().addToast(new MeteorToast.Builder(alert + " • " + owner).text(detail).icon(stack.getItem()).sound(audio).build());
        } else if (chime) {
            mc.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1, 1.2f);
        }
    }

    private void reset() {
        tracked.clear();
        level = null;
        local = null;
        tick = 0;
        invalid = false;
    }

    @Override public void onDeactivate() { reset(); }
    @EventHandler private void onLeave(GameLeftEvent event) { reset(); }
}
