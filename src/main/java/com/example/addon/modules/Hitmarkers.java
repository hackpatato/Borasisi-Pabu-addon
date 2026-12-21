package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

public class Hitmarkers extends Module {
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Integer> duration = group.add(new IntSetting.Builder()
        .name("duration").description("Marker lifetime in milliseconds.").defaultValue(220)
        .range(50, 1000).sliderRange(50, 1000).build());
    private final Setting<Double> scale = group.add(new DoubleSetting.Builder()
        .name("scale").description("Size relative to the crosshair.").defaultValue(1)
        .range(0.5, 3).sliderRange(0.5, 3).build());
    private final Setting<SettingColor> color = group.add(new ColorSetting.Builder()
        .name("color").description("Marker color and opacity.").defaultValue(new SettingColor(113, 255, 215)).build());
    private final Setting<Boolean> fade = group.add(new BoolSetting.Builder()
        .name("fade").description("Fade out the marker.").defaultValue(true).build());
    private final Setting<Boolean> sound = group.add(new BoolSetting.Builder()
        .name("sound").description("Play a short local note.").defaultValue(false).build());
    private final Setting<Boolean> players = group.add(new BoolSetting.Builder()
        .name("players").description("Show hits on players.").defaultValue(true).build());
    private final Setting<Boolean> mobs = group.add(new BoolSetting.Builder()
        .name("mobs").description("Show hits on other living targets.").defaultValue(true).build());
    private final Setting<Boolean> projectiles = group.add(new BoolSetting.Builder()
        .name("projectiles").description("Include confirmed arrow and trident hits.").defaultValue(true).build());

    private final HitTracker tracker = new HitTracker();
    private LocalPlayer player;
    private ClientLevel level;
    private long nextSound;

    public Hitmarkers() {
        super(AddonTemplate.CATEGORY, "hitmarkers", "Shows confirmed hits around your crosshair.");
    }

    private void clear() {
        tracker.reset();
        player = null;
        level = null;
        nextSound = 0;
    }

    @Override public void onActivate() { clear(); }
    @Override public void onDeactivate() { clear(); }
    @EventHandler private void onLeave(GameLeftEvent event) { clear(); }
    @EventHandler private void onTick(TickEvent.Post event) { ready(); }

    private boolean ready() {
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            clear();
            return false;
        }
        if (mc.player != player || mc.level != level) {
            clear();
            player = mc.player;
            level = mc.level;
        }
        return true;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }

    @EventHandler
    private void onSent(PacketEvent.Sent event) {
        if (event.packet instanceof ServerboundAttackPacket attack && mc.isSameThread() && ready()) {
            tracker.attack(attack.entityId(), now());
        }
    }

    public void damage(ClientboundDamageEventPacket packet) {
        if (!ready() || packet.sourceCauseId() != player.getId()) return;
        if (!(level.getEntity(packet.entityId()) instanceof LivingEntity target)) return;
        if (!(target instanceof Player ? players.get() : mobs.get())) return;
        boolean owned = projectiles.get() && level.getEntity(packet.sourceDirectId()) instanceof Projectile shot
            && shot.getOwner() == player;
        long time = now();
        if (!tracker.confirm(packet, player.getId(), owned, time, duration.get())) return;
        if (sound.get() && time >= nextSound) {
            player.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.55f, 1.65f);
            nextSound = time + 75;
        }
    }

    @EventHandler
    private void onRender(Render2DEvent event) {
        if (!ready() || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        double opacity = tracker.opacity(now(), fade.get());
        int alpha = (int) Math.round(color.get().a * opacity);
        if (alpha == 0) return;
        int argb = (alpha << 24) | (color.get().getPacked() & 0xffffff);
        int x = event.screenWidth / 2, y = event.screenHeight / 2;
        double size = scale.get();
        // Two stepped chevrons leave the center and attack indicator unobstructed.
        for (int side = -1; side <= 1; side += 2) {
            for (int i = -2; i <= 2; i++) {
                int left = x + side * (9 + Math.abs(i)) - (side < 0 ? 2 : 0);
                int top = y + 2 * i - 1;
                event.graphics.fill(x + (int) Math.round((left - x) * size), y + (int) Math.round((top - y) * size),
                    x + (int) Math.round((left - x + 2) * size), y + (int) Math.round((top - y + 2) * size), argb);
            }
        }
    }
}
