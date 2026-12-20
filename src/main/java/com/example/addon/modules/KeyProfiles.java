package com.example.addon.modules;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

final class KeyProfiles {
    private final Map<String, ChatFrames> unlocked = new LinkedHashMap<>();

    static byte[] passwordKey(char[] password, byte[] salt) {
        try {
            if (salt.length != 16 || password.length < 12 || password.length > 256) throw new IllegalArgumentException();
            var params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13).withSalt(salt)
                .withMemoryAsKB(65536).withIterations(3).withParallelism(4).build();
            var generator = new Argon2BytesGenerator();
            generator.init(params);
            byte[] key = new byte[32];
            generator.generateBytes(password, key);
            return key;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    boolean available(String name) {
        return name.matches("[A-Za-z0-9_-]{1,24}") && unlocked.size() < 4 && !unlocked.containsKey(name);
    }

    boolean add(String name, byte[] key) {
        try {
            if (!available(name) || unlocked.values().stream().anyMatch(profile -> profile.matches(key))) return false;
            unlocked.put(name, new ChatFrames(key));
            return true;
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    String names() { return String.join(", ", unlocked.keySet()); }

    void remove(String name) {
        ChatFrames profile = unlocked.remove(name);
        if (profile != null) profile.close();
    }

    void clear() {
        unlocked.values().forEach(ChatFrames::close);
        unlocked.clear();
    }

    String send(String name, String body, int limit) throws GeneralSecurityException {
        var profile = unlocked.get(name);
        if (profile == null) throw new GeneralSecurityException();
        return profile.seal(body, limit);
    }

    String receive(String frame) throws GeneralSecurityException {
        for (var entry : unlocked.entrySet()) {
            String body = entry.getValue().open(frame);
            if (body != null) return "[" + entry.getKey() + "] " + body;
        }
        return null;
    }
}
