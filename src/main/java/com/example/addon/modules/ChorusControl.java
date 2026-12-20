package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.FinishUsingItemEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.packets.PlaySoundPacketEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public class ChorusControl extends Module {
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Boolean> marker = group.add(new BoolSetting.Builder()
        .name("landing-marker").description("Mark your landing after a Chorus Fruit teleport.").defaultValue(true).build());
    private final Setting<SettingColor> color = group.add(new ColorSetting.Builder()
        .name("marker-color").description("Landing marker color.").defaultValue(new SettingColor(211, 131, 255))
        .visible(marker::get).build());
    private final Setting<Boolean> tracer = group.add(new BoolSetting.Builder()
        .name("tracer").description("Draw a line to the landing point.").defaultValue(false).build());
    private final Setting<SettingColor> tracerColor = group.add(new ColorSetting.Builder()
        .name("tracer-color").description("Line color.").defaultValue(new SettingColor(117, 244, 220))
        .visible(tracer::get).build());
    private final Setting<Integer> timeout = group.add(new IntSetting.Builder()
        .name("timeout").description("Ticks to match the teleport and its sound after eating.")
        .defaultValue(6).range(1, 20).sliderRange(1, 20).build());
    private final Setting<Integer> duration = group.add(new IntSetting.Builder()
        .name("duration").description("Ticks to display the landing.")
        .defaultValue(60).range(10, 200).sliderRange(10, 200).build());

    private final ChorusTracker tracker = new ChorusTracker();
    private LocalPlayer player;
    private ClientLevel level;

    public ChorusControl() {
        super(AddonTemplate.CATEGORY, "chorus-control", "Marks your Chorus Fruit landing after teleportation.");
    }

    private void clear() {
        tracker.reset();
        player = null;
        level = null;
    }

    @Override public void onActivate() { clear(); }
    @Override public void onDeactivate() { clear(); }
    @EventHandler private void onLeave(GameLeftEvent event) { clear(); }

    private boolean tracking() {
        if (player == null) return false;
        if (player == mc.player && level == mc.level && player.isAlive() && !player.isSpectator()) return true;
        clear();
        return false;
    }

    @EventHandler
    private void onFinish(FinishUsingItemEvent event) {
        if (mc.player == null || mc.level == null || !event.itemStack.is(Items.CHORUS_FRUIT)) return;
        player = mc.player;
        level = mc.level;
        tracker.consumed(player.position(), timeout.get());
    }

    @EventHandler
    private void onSent(PacketEvent.Sent event) {
        if (event.packet instanceof ServerboundAcceptTeleportationPacket ack && mc.isSameThread() && tracking()) {
            tracker.acknowledged(new Vec3(ack.x(), ack.y(), ack.z()));
        }
    }

    @EventHandler
    private void onSound(PlaySoundPacketEvent event) {
        if (!mc.isSameThread() || !tracking()) return;
        var packet = event.packet;
        if (packet.getSource() == SoundSource.PLAYERS && packet.getSound().value() == SoundEvents.CHORUS_FRUIT_TELEPORT) {
            tracker.heardChorus(packet.getX(), packet.getY(), packet.getZ(), duration.get());
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (tracking()) tracker.tick();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        Vec3 point = tracker.landing();
        if (point == null || !tracking()) return;
        double x = point.x, y = point.y + 0.035, z = point.z;
        if (tracer.get()) {
            var from = RenderUtils.center;
            event.renderer.line(from.x, from.y, from.z, x, y, z, tracerColor.get());
        }
        if (!marker.get()) return;
        var tint = color.get();
        // Four open corners and a suspended diamond pointing at the player's feet.
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                double a = x + dx * 0.45, b = z + dz * 0.45;
                event.renderer.line(a, y, b, x + dx * 0.16, y, b, tint);
                event.renderer.line(a, y, b, a, y, z + dz * 0.16, tint);
                event.renderer.line(x + dx * 0.14, y + 0.32, z, x, y + 0.32, z + dz * 0.14, tint);
            }
            for (int end = 0; end < 2; end++) {
                double h = end * 0.52;
                event.renderer.line(x + dx * 0.14, y + 0.32, z, x, y + h, z, tint);
                event.renderer.line(x, y + 0.32, z + dx * 0.14, x, y + h, z, tint);
            }
        }
    }
}
