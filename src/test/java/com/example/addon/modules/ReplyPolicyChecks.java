package com.example.addon.modules;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.commands.MsgCommand;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ReplyPolicyChecks {
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var sender = UUID.randomUUID();
        var local = UUID.randomUUID();
        var now = Instant.now();
        // Synthetic post-validation metadata only. Signature verification belongs to vanilla.
        var message = new PlayerChatMessage(SignedMessageLink.root(sender, UUID.randomUUID()),
            new MessageSignature(new byte[MessageSignature.BYTES]), new SignedMessageBody("hello", now, 1, LastSeenMessages.EMPTY),
            null, FilterMask.PASS_THROUGH);
        check(ReplyPolicy.eligible(message, sender, local, now), "sender metadata");
        check(!ReplyPolicy.eligible(message, sender, sender, now), "self");
        check(!ReplyPolicy.eligible(message, UUID.randomUUID(), local, now), "wrong profile");
        check(!ReplyPolicy.eligible(message.removeSignature(), sender, local, now), "unsigned");
        check(!ReplyPolicy.eligible(message.filter(FilterMask.FULLY_FILTERED), sender, local, now), "filtered");
        check(!ReplyPolicy.eligible(message.withUnsignedContent(Component.literal("spoof")), sender, local, now), "modified");
        check(!ReplyPolicy.eligible(message, sender, local, now.plusSeconds(3600)), "stale");
        check(!ReplyPolicy.eligible(PlayerChatMessage.system("Alex whispers to you: hello"), sender, local, now), "system");

        var allowed = List.of("Alex");
        check("friend".equals(ReplyPolicy.response("Alex", true, allowed, "friend", "other")), "friend priority");
        check("other".equals(ReplyPolicy.response("alex", false, allowed, "friend", "other")), "exact allowlist");
        check(ReplyPolicy.response("Alex2", false, allowed, "friend", "other") == null, "unknown sender");
        check(whisper("hello"), "private message");
        for (String ignored : List.of("CM1:abc", " CMK1:key", "CMS1:salt", "[CM1] Alex hi", "!crypt hello",
            "[AFK] later", "Auto-reply: unavailable", "x".repeat(257))) check(!whisper(ignored), "ignored body");
        check(!ReplyPolicy.matches(ChatType.MSG_COMMAND_OUTGOING, "hi", "Bob", true, true, "hi"), "outgoing");
        check(!ReplyPolicy.matches(ChatType.SAY_COMMAND, "@Bob", "Bob", true, true, ""), "server command");
        check(!ReplyPolicy.matches(ChatType.CHAT, "Alex whispers to you: hi @Bob", "Bob", true, false, ""), "public default");
        check(mention("Hello @bOB!"), "mention");
        check(!mention("@Bobby") && !mention("mail@Bob") && !mention("Bob"), "mention boundaries");
        check(mention("need [help]") && !mention("need h"), "literal trigger");
        check(!mention("@Bob CM1:abc"), "public encrypted frame");

        var commands = new CommandDispatcher<CommandSourceStack>();
        check(ReplyPolicy.command(commands, "msg", "Alex", "hi") == null, "missing command");
        MsgCommand.register(commands);
        for (String route : List.of("msg", "tell", "w")) {
            String command = ReplyPolicy.command(commands, route, "Alex", "Merhaba");
            check((route + " Alex [AutoReply] Merhaba").equals(command), "private delivery");
            check(!whisper(command.substring(command.indexOf('['))), "automated peer");
        }
        for (String text : List.of("", "hi\nsay hello", "CMK1:secret", "@a", "x".repeat(201))) {
            check(ReplyPolicy.command(commands, "msg", "Alex", text) == null, "unsafe reply");
        }
        check(ReplyPolicy.command(commands, "say", "Alex", "hi") == null, "public command");
        check(ReplyPolicy.command(commands, "msg", "@a", "hi") == null, "selector");
        var plugin = new CommandDispatcher<CommandSourceStack>();
        plugin.register(LiteralArgumentBuilder.<CommandSourceStack>literal("msg").executes(ctx -> 1));
        check(ReplyPolicy.command(plugin, "msg", "Alex", "hi") == null, "unexpected command shape");
        var routes = List.of("example.org tell", "other.org w");
        check("tell".equals(ReplyPolicy.route("EXAMPLE.ORG", routes)), "server override");
        check("msg".equals(ReplyPolicy.route("unknown", routes)), "default");
        check(ReplyPolicy.route("host", List.of("host w", "host msg")) == null, "ambiguous override");

        var policy = new ReplyPolicy();
        var other = UUID.randomUUID();
        check(policy.reserve(sender, "hello", 0, 5, 30, 3), "first");
        check(!policy.reserve(other, "hello", 1000, 5, 30, 3), "global cooldown");
        check(policy.reserve(other, "hello", 5000, 5, 30, 3), "another sender");
        check(!policy.reserve(sender, "new", 10000, 5, 30, 3), "sender cooldown");
        check(!policy.reserve(sender, " HELLO ", 30000, 5, 30, 3), "duplicate");
        check(policy.reserve(sender, "new", 30000, 5, 30, 3), "cooldown elapsed");
        check(!policy.reserve(other, "new", 70000, 5, 30, 3), "session cap");
        policy.reset();
        check(policy.reserve(sender, "hello", 71000, 5, 30, 3), "session reset");
        System.out.println("ReplyPolicy checks passed");
    }

    private static boolean whisper(String text) {
        return ReplyPolicy.matches(ChatType.MSG_COMMAND_INCOMING, text, "Bob", true, false, "");
    }

    private static boolean mention(String text) {
        return ReplyPolicy.matches(ChatType.CHAT, text, "Bob", true, true, "[help]");
    }

    private static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }
}
