package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import com.mojang.authlib.GameProfile;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.resources.ResourceKey;

import java.time.Instant;
import java.util.List;

public class AutoReply extends Module {
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Boolean> whispers = flag("whispers", "Respond to incoming signed private messages.", true);
    private final Setting<Boolean> mentions = flag("mentions", "Privately answer public @mentions or the literal trigger.", false);
    private final Setting<String> trigger = group.add(new StringSetting.Builder()
        .name("trigger").description("Optional case-insensitive public phrase, up to 48 characters.")
        .defaultValue("").visible(mentions::get).build());
    private final Setting<Boolean> friends = flag("friends", "Allow Meteor friends.", true);
    private final Setting<List<String>> allowed = group.add(new StringListSetting.Builder()
        .name("allowlist").description("Additional exact player names, one per line.").build());
    private final Setting<String> friendReply = text("friend-reply", "Thanks for your message. I'll reply later.");
    private final Setting<String> otherReply = text("allowlist-reply", "I'll reply later.");
    private final Setting<Boolean> away = flag("away-only", "Reply only while the game window is unfocused.", false);
    private final Setting<List<String>> routes = group.add(new StringListSetting.Builder()
        .name("server-commands").description("One address and alias per line, e.g. play.example.org tell. Default msg.").build());
    private final Setting<Integer> global = number("global-cooldown", "Seconds between any two replies.", 10, 300);
    private final Setting<Integer> perSender = number("sender-cooldown", "Seconds between replies to one sender.", 120, 3600);
    private final Setting<Integer> limit = number("session-limit", "Maximum private replies per connection or activation.", 10, 100);

    private record Pending(GameProfile sender, ResourceKey<ChatType> channel, PlayerChatMessage message, long created) {}
    private final ReplyPolicy policy = new ReplyPolicy();
    private ClientPacketListener connection;
    private Pending pending;

    public AutoReply() {
        super(AddonTemplate.CATEGORY, "auto-reply", "Send limited private replies to signed messages from selected players.");
    }

    private Setting<Boolean> flag(String name, String description, boolean value) {
        return group.add(new BoolSetting.Builder().name(name).description(description).defaultValue(value).build());
    }

    private Setting<String> text(String name, String value) {
        return group.add(new StringSetting.Builder().name(name)
            .description("Plain private reply, up to 200 characters. Leave blank to skip.").defaultValue(value).build());
    }

    private Setting<Integer> number(String name, String description, int value, int max) {
        return group.add(new IntSetting.Builder().name(name).description(description)
            .defaultValue(value).range(1, max).sliderRange(1, Math.min(max, 300)).build());
    }

    private void reset() {
        pending = null;
        connection = null;
        policy.reset();
    }

    @Override public void onActivate() { reset(); }
    @Override public void onDeactivate() { reset(); }
    @EventHandler private void leave(GameLeftEvent event) { reset(); }

    private boolean ready() {
        var current = mc.getConnection();
        if (current != connection) {
            reset();
            connection = current;
        }
        return connection != null && connection.getConnection().isConnected() && mc.level != null
            && mc.player != null && mc.player.connection == connection && mc.player.chatAbilities().canSendCommands()
            && mc.player.chatAbilities().canSendMessages() && (!away.get() || !mc.isWindowActive());
    }

    public void receive(ChatType.Bound type, PlayerChatMessage message, GameProfile sender) {
        if (!ready() || pending != null) return;
        var channel = type.chatType().unwrapKey().orElse(null);
        if (!ReplyPolicy.matches(channel, message.signedContent(), mc.player.getGameProfile().name(),
            whispers.get(), mentions.get(), trigger.get())) return;
        var candidate = new Pending(sender, channel, message, System.nanoTime());
        if (reply(candidate) != null) pending = candidate;
    }

    private String reply(Pending request) {
        var sender = request.sender();
        var info = connection.getPlayerInfo(sender.id());
        if (info == null || !info.hasVerifiableChat()
            || !info.getProfile().name().equals(sender.name()) || mc.isBlocked(sender.id()) || mc.isFriendOnlyRestricted(sender.id())
            || !info.getChatSession().sessionId().equals(request.message().link().sessionId())
            || !ReplyPolicy.eligible(request.message(), sender.id(), mc.player.getUUID(), Instant.now())) return null;
        String response = ReplyPolicy.response(sender.name(), friends.get() && Friends.get().isFriend(info),
            allowed.get(), friendReply.get(), otherReply.get());
        if (response == null || response.isBlank()) return null;
        // The outgoing command addresses a name, so reject ambiguous player lists.
        for (var other : connection.getOnlinePlayers()) {
            if (other != info && other.getProfile().name().equalsIgnoreCase(sender.name())) return null;
        }
        return response;
    }

    // Leave vanilla's incoming message and acknowledgement processing intact.
    @EventHandler
    private void tick(TickEvent.Post event) {
        if (pending == null) return;
        boolean active = ready();
        var request = pending;
        pending = null;
        long now = System.nanoTime();
        if (!active || request == null || now - request.created() > 1_000_000_000L) return;
        String body = request.message().signedContent();
        if (!ReplyPolicy.matches(request.channel(), body, mc.player.getGameProfile().name(),
            whispers.get(), mentions.get(), trigger.get())) return;
        String text = reply(request);
        if (text == null) return;
        var server = connection.getServerData();
        String route = ReplyPolicy.route(server == null ? "local" : server.ip, routes.get());
        String command = ReplyPolicy.command(connection.getCommands(), route, request.sender().name(), text);
        if (command == null || !policy.reserve(request.sender().id(), body, now / 1_000_000L,
            global.get(), perSender.get(), limit.get())) return;
        connection.sendCommand(command);
    }
}
