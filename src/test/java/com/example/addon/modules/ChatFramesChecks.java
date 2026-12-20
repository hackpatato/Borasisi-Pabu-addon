package com.example.addon.modules;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;

import static com.example.addon.modules.ChatPolicy.Mode.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class ChatFramesChecks {
    public static void main(String[] args) throws Exception {
        vector();
        byte[] key = ChatFrames.random(32);
        check(Arrays.equals(key, ChatFrames.decode(ChatFrames.encode(key), 32)));
        for (String invalid : new String[]{"", "A".repeat(42), "A".repeat(42) + "B", "A".repeat(43) + "="}) {
            try {
                ChatFrames.decode(invalid, 32);
                throw new AssertionError();
            } catch (IllegalArgumentException expected) { }
        }
        var sender = new ChatFrames(key);
        var recipient = new ChatFrames(key);
        var wrong = new ChatFrames(ChatFrames.random(32));
        for (String message : new String[]{"Hello", "İstanbul, çığ ve şüphe", "🔑 日本語", "a".repeat(149)}) {
            String frame = sender.seal(message, 256);
            check(frame.startsWith("CM1:") && frame.length() == ChatFrames.length(message.getBytes(UTF_8).length));
            check(wrong.open(frame) == null);
            byte[] data = Base64.getUrlDecoder().decode(frame.substring(4));
            for (int at : new int[]{0, 20, 24, data.length - 1}) {
                data[at] ^= 1;
                check(recipient.open("CM1:" + ChatFrames.encode(data)) == null);
                data[at] ^= 1;
            }
            check(message.equals(recipient.open(frame)));
            check(recipient.open(frame) == null);
        }
        check(ChatFrames.capacity(256) == 149 && ChatFrames.length(149) == 256);
        check(recipient.open("CM2:" + "A".repeat(64)) == null);
        check(recipient.open("CM1:" + "?".repeat(60)) == null);
        check(recipient.open("CM1:" + "a".repeat(253)) == null);
        check(recipient.open("CM1:") == null);
        try {
            sender.seal("ü".repeat(75), 256);
            throw new AssertionError();
        } catch (IllegalArgumentException expected) { }
        try {
            sender.seal("a".repeat(149), 255);
            throw new AssertionError();
        } catch (IllegalArgumentException expected) { }
        String early = sender.seal("early", 256);
        check(ByteBuffer.wrap(Base64.getUrlDecoder().decode(early.substring(4))).getLong(16) == 7);
        String delayed = sender.seal("delayed", 256);
        for (int i = 0; i < 63; i++) check("next".equals(recipient.open(sender.seal("next", 256))));
        check(recipient.open(early) == null && "delayed".equals(recipient.open(delayed)));
        try (var executor = Executors.newFixedThreadPool(4)) {
            var pending = new ArrayList<Future<String>>();
            for (int i = 0; i < 80; i++) pending.add(executor.submit(() -> sender.seal("same", 256)));
            var headers = new HashSet<String>();
            for (var job : pending) check(headers.add(job.get().substring(4, 36)));
        }
        check(!sender.seal("new", 256).substring(4, 25).equals(new ChatFrames(key).seal("new", 256).substring(4, 25)));
        sender.close();
        try {
            sender.seal("blocked", 256);
            throw new AssertionError();
        } catch (GeneralSecurityException expected) { }
        var profiles = new KeyProfiles();
        check(profiles.add("A", key.clone()) && !profiles.add("B", key.clone()));
        check(profiles.add("B", ChatFrames.random(32)));
        String second = profiles.send("B", "test", 256);
        check("[B] test".equals(profiles.receive(second)));
        profiles.remove("B");
        try {
            profiles.send("B", "blocked", 256);
            throw new AssertionError();
        } catch (GeneralSecurityException expected) { }
        check(profiles.add("B", ChatFrames.random(32)) && profiles.receive(second) == null);
        check(profiles.add("C", ChatFrames.random(32)) && profiles.add("D", ChatFrames.random(32)));
        check(!profiles.add("E", ChatFrames.random(32)));
        profiles.clear();
        check(profiles.names().isEmpty());
        check("merhaba".equals(ChatPolicy.body("!crypt merhaba", Prefix, "!crypt ", ".", "#")));
        check(ChatPolicy.body("normal", Prefix, "!crypt ", ".", "#") == null);
        check("normal".equals(ChatPolicy.body("normal", Automatic, "!crypt ", ".", "#")));
        check(ChatPolicy.body("normal", DecryptOnly, "!crypt ", ".", "#") == null);
        for (String command : new String[]{" /say hello", ".help", "#stop"})
            check(ChatPolicy.body(command, Automatic, "!crypt ", ".", "#") == null);
        check(ChatPolicy.body("!crypt CMK1:secret", Prefix, "!crypt ", ".", "#").isEmpty());
        check(ChatPolicy.body("text", Prefix, "", ".", "#").isEmpty());
        byte[] salt = ChatFrames.random(16);
        char[] password = "örnek paroladır".toCharArray();
        byte[] derived = KeyProfiles.passwordKey(password, salt);
        check(Arrays.equals(password, new char[password.length]));
        check(Arrays.equals(derived, KeyProfiles.passwordKey("örnek paroladır".toCharArray(), salt)));
        check(!Arrays.equals(derived, KeyProfiles.passwordKey("örnek paroladır".toCharArray(), ChatFrames.random(16))));
        System.out.println("ChatFrames checks passed");
    }

    // RFC 8439 section 2.8.2
    private static void vector() throws Exception {
        var hex = HexFormat.of();
        byte[] key = hex.parseHex("808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f");
        byte[] expected = hex.parseHex("d31a8d34648e60db7b86afbc53ef7ec2a4aded51296e08fea9e2b5a736ee62d6"
            + "3dbea45e8ca9671282fafb69da92728b1a71de0a9e060b2905d6a5b67ecd3b36"
            + "92ddbd7f2d778b8c9803aee328091b58fab324e4fad675945585808b4831d7bc"
            + "3ff4def08e4b7a9de576d26586cec64b61161ae10b594f09e26a7e902ecbd0600691");
        byte[] message = ("Ladies and Gentlemen of the class of '99: If I could offer you only one tip for the future, "
            + "sunscreen would be it.").getBytes(UTF_8);
        check(Arrays.equals(expected, ChatFrames.crypt(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "ChaCha20"),
            hex.parseHex("070000004041424344454647"), hex.parseHex("50515253c0c1c2c3c4c5c6c7"), message)));
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
}
