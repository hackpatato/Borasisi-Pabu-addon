package com.example.addon.modules;

public final class ChatPolicy {
    public enum Mode { Prefix, Automatic, DecryptOnly }

    // null means vanilla owns the message. Empty means block the send.
    static String body(String text, Mode mode, String trigger, String meteor, String baritone) {
        String trimmed = text.stripLeading();
        if (mode == Mode.DecryptOnly || trimmed.startsWith("/")
            || !meteor.isEmpty() && trimmed.startsWith(meteor)
            || !baritone.isEmpty() && trimmed.startsWith(baritone)) return null;
        if (trimmed.contains("CMK1:")) return "";
        if (mode == Mode.Automatic) return text;
        if (trigger.isBlank() || !trigger.equals(trigger.stripLeading())) return "";
        if (trimmed.equals(trigger.strip())) return "";
        if (!trimmed.startsWith(trigger)) return null;
        return trimmed.substring(trigger.length());
    }
}
