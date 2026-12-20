package com.example.addon.modules;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.pathing.BaritoneUtils;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.misc.BetterChat;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;

import java.security.GeneralSecurityException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static com.example.addon.AddonTemplate.CATEGORY;
import static java.nio.charset.StandardCharsets.UTF_8;

public class CryptMessage extends Module {
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<ChatPolicy.Mode> mode = group.add(new EnumSetting.Builder<ChatPolicy.Mode>()
        .name("mode").description("Encrypt typed public chat, selected messages or receive only.")
        .defaultValue(ChatPolicy.Mode.Prefix).build());
    private final Setting<String> trigger = group.add(new StringSetting.Builder()
        .name("trigger").description("Literal local prefix, including any trailing space.").defaultValue("!crypt ").build());
    private final Setting<String> profile = group.add(new StringSetting.Builder()
        .name("profile").description("Name to send with or manage. All unlocked profiles receive.").defaultValue("main").build());
    private final Setting<Integer> limit = group.add(new IntSetting.Builder()
        .name("server-limit").description("Maximum encoded chat characters.").range(60, 256).sliderRange(60, 256).defaultValue(256).build());
    private final Setting<Boolean> indicator = group.add(new BoolSetting.Builder()
        .name("length-indicator").description("Show encoded length above the chat box.").defaultValue(true).build());

    private final Setting<Boolean> collapse = group.add(new BoolSetting.Builder()
        .name("collapse-ciphertext").description("Shorten authenticated frames in chat. Unknown frames stay visible.")
        .defaultValue(false).build());

    private final KeyProfiles keys = new KeyProfiles();
    private record Line(Component text, long expires) {}
    private final Deque<Line> lines = new ArrayDeque<>();
    private long generation;
    private boolean deriving;
    private String copied;
    private long clearAt;

    public CryptMessage() {
        super(CATEGORY, "crypt-message", "Exchange CM1 messages with shared session keys. Use a separate secure channel for keys.");
    }

    public static CryptMessage active() {
        var module = Modules.get().get(CryptMessage.class);
        return module != null && module.isActive() ? module : null;
    }

    public String body(String text) {
        return ChatPolicy.body(text, mode.get(), trigger.get(), Config.get().prefix.get(),
            BaritoneUtils.IS_AVAILABLE ? BaritoneUtils.getPrefix() : "");
    }

    // Called only after the original chat submission has been cancelled.
    public void submit(String body) {
        if (body.isBlank() || mc.player == null) {
            error("Blocked empty message, key material or invalid trigger.");
            return;
        }
        if (Modules.get().isActive(BetterChat.class)) {
            error("Disable Better Chat before sending encrypted messages.");
            return;
        }
        int allowed = ChatFrames.capacity(limit.get());
        if (body.length() > allowed || body.getBytes(UTF_8).length > allowed) {
            error("Message blocked. Maximum %d UTF-8 bytes.", allowed);
            return;
        }
        try {
            String frame = keys.send(profile.get(), body, limit.get());
            if (frame.startsWith(Config.get().prefix.get())
                || BaritoneUtils.IS_AVAILABLE && frame.startsWith(BaritoneUtils.getPrefix())) {
                error("CM1 conflicts with a command prefix.");
                return;
            }
            mc.player.connection.sendChat(frame);
        } catch (GeneralSecurityException | RuntimeException failure) {
            error("CM1 send blocked. Check the selected profile and key.");
        }
    }

    public void showLength(GuiGraphicsExtractor graphics, String text) {
        if (!indicator.get()) return;
        String body = body(text);
        if (body == null) return;
        int size = body.length() > 256 ? 257 : ChatFrames.length(body.getBytes(UTF_8).length);
        String label = "CM1 " + (body.length() > 256 ? ">256" : Integer.toString(size)) + "/" + limit.get();
        graphics.text(mc.font, label, 4, graphics.guiHeight() - 28, size > limit.get() ? 0xffff6666 : 0xff88ffcc);
    }

    public Component receive(String sender, String frame, ChatType.Bound type, Component original) {
        if (!frame.startsWith(ChatFrames.PREFIX) || frame.length() > 256) return original;
        try {
            String decoded = keys.receive(frame);
            if (decoded == null) return original;
            if (lines.size() == 4) lines.removeFirst();
            lines.addLast(new Line(Component.literal("[CM1] " + sender + " " + decoded), System.nanoTime() + 15_000_000_000L));
            return collapse.get() ? type.decorate(Component.literal("[CM1]")) : original;
        } catch (GeneralSecurityException | RuntimeException failure) {
            // Keep the original chat line. Never log the payload or exception.
            return original;
        }
    }

    @EventHandler
    private void render(Render2DEvent event) {
        int y = 10;
        for (var line : lines) {
            for (var part : mc.font.split(line.text, Math.max(80, Math.min(480, event.screenWidth - 20)))) {
                event.graphics.fill(6, y - 1, 14 + mc.font.width(part), y + mc.font.lineHeight + 1, 0xc0101820);
                event.graphics.text(mc.font, part, 10, y, 0xffadffdb);
                y += mc.font.lineHeight + 2;
            }
            y += 3;
        }
    }

    public static class Mask implements WTextBox.Renderer {
        @Override public void render(GuiRenderer renderer, double x, double y, String text, Color color) {
            renderer.text("*".repeat(Math.min(text.length(), 256)), x, y, color, false);
        }
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var panel = theme.verticalList();
        var status = panel.add(theme.label("Unlocked: " + keys.names())).widget();
        Consumer<String> update = msg -> status.set(msg + " | Unlocked: " + keys.names());
        panel.add(theme.label("Masked key or password (12–256 characters)"));
        var secret = panel.add(theme.textBox("", (s, c) -> s.length() < 256, Mask.class)).expandX().widget();
        var raw = panel.add(theme.horizontalList()).widget();
        raw.add(theme.button("Create + copy key")).widget().action = () -> {
            secret.set("");
            if (!ready(update)) return;
            byte[] key = ChatFrames.random(32);
            String transfer = "CMK1:" + ChatFrames.encode(key);
            if (keys.add(profile.get(), key)) {
                copy(transfer);
                update.accept("Secret copied for 30s");
            }
        };
        raw.add(theme.button("Import key")).widget().action = () -> {
            String input = secret.get();
            secret.set("");
            if (!ready(update)) return;
            try {
                if (!input.startsWith("CMK1:")) throw new IllegalArgumentException();
                boolean added = keys.add(profile.get(), ChatFrames.decode(input.substring(5), 32));
                update.accept(added ? "Imported" : "Duplicate key");
                if (added && input.equals(mc.keyboardHandler.getClipboard())) mc.keyboardHandler.setClipboard("");
            } catch (IllegalArgumentException invalid) {
                update.accept("Invalid CMK1 key");
            }
        };
        panel.add(theme.label("Password profiles only: public salt"));
        var salt = panel.add(theme.textBox("", "CMS1:...")).expandX().widget();
        var password = panel.add(theme.horizontalList()).widget();
        password.add(theme.button("New salt + copy")).widget().action = () -> {
            salt.set("CMS1:" + ChatFrames.encode(ChatFrames.random(16)));
            mc.keyboardHandler.setClipboard(salt.get());
        };
        password.add(theme.button("Unlock password")).widget().action = () -> {
            char[] chars = secret.get().toCharArray();
            secret.set("");
            if (!ready(update) || chars.length < 12 || chars.length > 256 || !salt.get().startsWith("CMS1:")) {
                Arrays.fill(chars, '\0');
                update.accept("Check profile, password and salt");
                return;
            }
            try {
                unlock(chars, ChatFrames.decode(salt.get().substring(5), 16), update);
            } catch (IllegalArgumentException invalid) {
                Arrays.fill(chars, '\0');
                update.accept("Invalid salt");
            }
        };
        var locks = panel.add(theme.horizontalList()).widget();
        locks.add(theme.button("Lock + remove")).widget().action = () -> {
            secret.set("");
            generation++;
            keys.remove(profile.get());
            lines.clear();
            clearClipboard();
            update.accept("Removed");
        };
        locks.add(theme.button("Lock all")).widget().action = () -> {
            secret.set("");
            reset();
            update.accept("Locked");
        };
        return panel;
    }

    private boolean ready(Consumer<String> update) {
        if (isActive() && mc.player != null && !deriving && keys.available(profile.get())) return true;
        update.accept("Enable module and choose a free profile (max 4)");
        return false;
    }

    private void unlock(char[] password, byte[] salt, Consumer<String> update) {
        String name = profile.get();
        long request = generation;
        deriving = true;
        update.accept("Unlocking");
        CompletableFuture.supplyAsync(() -> KeyProfiles.passwordKey(password, salt)).whenComplete((key, error) ->
            mc.execute(() -> {
                deriving = false;
                if (request != generation || !isActive()) {
                    if (key != null) Arrays.fill(key, (byte) 0);
                    return;
                }
                update.accept(error == null && keys.add(name, key) ? "Unlocked" : "Unlock failed or duplicate");
            }));
    }

    private void copy(String value) {
        copied = value;
        clearAt = System.nanoTime() + 30_000_000_000L;
        mc.keyboardHandler.setClipboard(value);
    }

    private void clearClipboard() {
        String previous = copied;
        copied = null;
        if (previous != null && previous.equals(mc.keyboardHandler.getClipboard())) mc.keyboardHandler.setClipboard("");
    }

    @EventHandler
    private void tick(TickEvent.Post event) {
        long now = System.nanoTime();
        if (copied != null && now - clearAt >= 0) clearClipboard();
        while (!lines.isEmpty() && now - lines.getFirst().expires >= 0) lines.removeFirst();
    }

    private void reset() {
        generation++;
        keys.clear();
        lines.clear();
        clearClipboard();
    }

    @Override public void onDeactivate() { reset(); }
}
