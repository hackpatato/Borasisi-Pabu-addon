package com.example.addon.modules;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.SecretKey;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

final class ChatFrames implements AutoCloseable {
    static final String PREFIX = "CM1:";
    private static final int HEADER = 24, TAG = 16;
    private static final byte[] INFO = "Borasisi-Pabu/CryptMessage/CM1".getBytes(UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long EXPIRY = Duration.ofMinutes(30).toNanos();

    private final byte[] key;
    private final byte[] session = random(16);
    private final LinkedHashMap<UUID, Window> seen = new LinkedHashMap<>();
    private long sequence;
    private boolean closed;

    ChatFrames(byte[] secret) {
        if (secret.length != 32) throw new IllegalArgumentException();
        key = secret.clone();
    }

    static byte[] random(int count) {
        byte[] bytes = new byte[count];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static byte[] decode(String encoded, int count) {
        if (encoded.length() != (count * 4 + 2) / 3) throw new IllegalArgumentException();
        byte[] bytes = Base64.getUrlDecoder().decode(encoded);
        if (bytes.length != count || !encode(bytes).equals(encoded)) {
            Arrays.fill(bytes, (byte) 0);
            throw new IllegalArgumentException();
        }
        return bytes;
    }

    boolean matches(byte[] other) {
        return java.security.MessageDigest.isEqual(key, other);
    }

    static int length(int bytes) {
        return PREFIX.length() + ((HEADER + TAG + bytes) * 4 + 2) / 3;
    }

    static int capacity(int limit) {
        return (limit - PREFIX.length()) * 3 / 4 - HEADER - TAG;
    }

    private SecretKey derive(byte[] id) throws GeneralSecurityException {
        var spec = HKDFParameterSpec.ofExtract().addIKM(key).addSalt(id).thenExpand(INFO, 32);
        return KDF.getInstance("HKDF-SHA256").deriveKey("ChaCha20", spec);
    }

    static byte[] crypt(int mode, SecretKey secret, byte[] nonce, byte[] aad, byte[] data)
        throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("ChaCha20-Poly1305");
        cipher.init(mode, secret, new IvParameterSpec(nonce));
        cipher.updateAAD(aad);
        return cipher.doFinal(data);
    }

    private byte[] process(int mode, byte[] header, byte[] data) throws GeneralSecurityException {
        byte[] nonce = ByteBuffer.allocate(12).putInt(0).put(header, 16, 8).array();
        byte[] aad = ByteBuffer.allocate(4 + HEADER).put(PREFIX.getBytes(UTF_8)).put(header).array();
        return crypt(mode, derive(Arrays.copyOf(header, 16)), nonce, aad, data);
    }

    synchronized String seal(String message, int limit) throws GeneralSecurityException {
        if (closed || sequence == Long.MAX_VALUE) throw new GeneralSecurityException();
        byte[] header = ByteBuffer.allocate(HEADER).put(session).putLong(++sequence).array();
        if (message.isEmpty() || message.length() > 149 || !UTF_8.newEncoder().canEncode(message))
            throw new IllegalArgumentException();
        byte[] plain = message.getBytes(UTF_8);
        try {
            if (length(plain.length) > Math.min(limit, 256)) throw new IllegalArgumentException();
            byte[] ciphertext = process(Cipher.ENCRYPT_MODE, header, plain);
            return PREFIX + encode(ByteBuffer.allocate(HEADER + ciphertext.length).put(header).put(ciphertext).array());
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    synchronized String open(String frame) throws GeneralSecurityException {
        if (closed || !frame.startsWith(PREFIX) || frame.length() > 256 || frame.length() < length(1)) return null;
        byte[] bytes;
        try {
            String body = frame.substring(PREFIX.length());
            bytes = decode(body, body.length() * 3 / 4);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        var input = ByteBuffer.wrap(bytes);
        var id = new UUID(input.getLong(), input.getLong());
        long seq = input.getLong();
        if (seq <= 0) return null;
        try {
            byte[] clear = process(Cipher.DECRYPT_MODE, Arrays.copyOf(bytes, HEADER), Arrays.copyOfRange(bytes, HEADER, bytes.length));
            try {
                String text = UTF_8.newDecoder().decode(ByteBuffer.wrap(clear)).toString();
                if (text.isBlank() || text.codePoints().anyMatch(Character::isISOControl)) return null;
                return accept(id, seq, System.nanoTime()) ? text : null;
            } finally {
                Arrays.fill(clear, (byte) 0);
            }
        } catch (AEADBadTagException | CharacterCodingException invalid) {
            return null;
        }
    }

    private boolean accept(UUID id, long seq, long now) {
        seen.values().removeIf(window -> now - window.time >= EXPIRY);
        Window window = seen.get(id);
        if (window == null) window = new Window();
        if (!window.accept(seq)) return false;
        window.time = now;
        seen.putLast(id, window);
        if (seen.size() > 128) seen.pollFirstEntry();
        return true;
    }

    private static final class Window {
        long time, highest, bits;

        boolean accept(long seq) {
            if (seq > highest) {
                long shift = seq - highest;
                bits = shift >= 64 ? 1 : (bits << shift) | 1;
                highest = seq;
                return true;
            }
            long offset = highest - seq;
            if (offset >= 64 || (bits & (1L << offset)) != 0) return false;
            bits |= 1L << offset;
            return true;
        }
    }

    @Override public synchronized void close() {
        Arrays.fill(key, (byte) 0);
        seen.clear();
        closed = true;
    }
}
