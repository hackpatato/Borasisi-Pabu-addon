package com.example.addon.modules;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.MessageArgument;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.resources.ResourceKey;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

final class ReplyPolicy {
    private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9_]{1,16}");
    private static final String PREFIX = "[AutoReply] ";
    private final Map<UUID, Long> last = new HashMap<>();
    private final Set<Seen> seen = new HashSet<>();
    private long lastGlobal;

    private record Seen(UUID sender, int bodyHash) {}

    static boolean eligible(PlayerChatMessage message, UUID sender, UUID local, Instant now) {
        return !sender.equals(local) && !message.isSystem() && message.hasSignatureFrom(sender)
            && message.filterMask().isEmpty() && message.unsignedContent() == null
            && !message.hasExpiredClient(now) && !message.timeStamp().isAfter(now.plusSeconds(30));
    }

    private static boolean reserved(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        return upper.contains("CM1:") || upper.contains("[CM1]") || upper.contains("CMK1:")
            || upper.contains("CMS1:") || upper.contains("!CRYPT") || upper.contains("[AUTOREPLY]")
            || upper.contains("[AUTO-REPLY]") || upper.contains("[AUTO REPLY]") || upper.contains("[AFK]")
            || upper.startsWith("AUTO REPLY:") || upper.startsWith("AUTOREPLY:") || upper.startsWith("AUTO-REPLY:");
    }

    static boolean matches(ResourceKey<ChatType> channel, String body, String localName,
                           boolean whispers, boolean mentions, String trigger) {
        if (body.length() > 256 || body.isBlank() || reserved(body.strip())) return false;
        if (channel == ChatType.MSG_COMMAND_INCOMING) return whispers;
        if (channel != ChatType.CHAT || !mentions) return false;
        String text = body.toLowerCase(Locale.ROOT);
        String token = "@" + localName.toLowerCase(Locale.ROOT);
        for (int i = text.indexOf(token); i >= 0; i = text.indexOf(token, i + 1)) {
            int end = i + token.length();
            if ((i == 0 || !word(text.charAt(i - 1))) && (end == text.length() || !word(text.charAt(end)))) return true;
        }
        return trigger.length() <= 48 && !trigger.isBlank() && text.contains(trigger.strip().toLowerCase(Locale.ROOT));
    }

    private static boolean word(char c) {
        return c == '_' || Character.isLetterOrDigit(c);
    }

    static String response(String name, boolean trustedFriend, List<String> allowed, String friendText, String otherText) {
        if (trustedFriend) return friendText;
        for (String entry : allowed) {
            if (entry.strip().equalsIgnoreCase(name)) return otherText;
        }
        return null;
    }

    static String route(String server, List<String> overrides) {
        String route = "msg";
        boolean matched = false;
        for (String rule : overrides) {
            String[] pair = rule.strip().split("\\s+", 2);
            if (!pair[0].equalsIgnoreCase(server)) continue;
            if (matched || pair.length != 2) return null;
            matched = true;
            route = pair[1];
        }
        return route;
    }

    // Vanilla tell and w redirect to msg. A similarly named plugin command may be unrelated.
    static String command(CommandDispatcher<?> dispatcher, String route, String name, String reply) {
        if (route == null || !(route.equals("msg") || route.equals("tell") || route.equals("w"))
            || !NAME.matcher(name).matches() || reply.length() > 200 || reply.isBlank() || reserved(reply.strip())
            || reply.codePoints().anyMatch(c -> Character.isISOControl(c) || c == '§' || c == '@')) return null;
        var msg = dispatcher.getRoot().getChild("msg");
        var node = dispatcher.getRoot().getChild(route);
        if (msg == null || node == null || (node != msg && (node.getRedirect() != msg || !node.getChildren().isEmpty()))
            || msg.getRedirect() != null || msg.getChildren().size() != 1
            || !(msg.getChild("targets") instanceof ArgumentCommandNode<?, ?> targets)
            || !(targets.getType() instanceof EntityArgument) || targets.getChildren().size() != 1
            || !(targets.getChild("message") instanceof ArgumentCommandNode<?, ?> body)
            || !(body.getType() instanceof MessageArgument) || body.getCommand() == null) return null;
        return route + " " + name + " " + PREFIX + reply.strip();
    }

    boolean reserve(UUID sender, String body, long now, int globalSeconds, int senderSeconds, int limit) {
        if (seen.size() >= limit || !seen.isEmpty() && now - lastGlobal < globalSeconds * 1000L) return false;
        Long previous = last.get(sender);
        if (previous != null && now - previous < senderSeconds * 1000L) return false;
        // A hash collision only suppresses a response. Avoid retaining incoming chat in the session cache.
        if (!seen.add(new Seen(sender, body.strip().toLowerCase(Locale.ROOT).hashCode()))) return false;
        lastGlobal = now;
        last.put(sender, now);
        return true;
    }

    void reset() {
        seen.clear();
        last.clear();
    }
}
