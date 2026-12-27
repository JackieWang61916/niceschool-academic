package com.nsapi.niceschoolapi.common.util;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Versioned encoding sized for the two existing VARCHAR(40) columns. */
public final class PasswordStorage {
    private static final int ITERATIONS = 600_000;
    private static final String PREFIX = "pb1$" + ITERATIONS + "$";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private PasswordStorage() {}
    public record Stored(String digest, String salt) {}

    public static Stored hash(char[] password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return new Stored(ENCODER.encodeToString(derive(password, salt)), PREFIX + ENCODER.encodeToString(salt));
    }

    public static boolean legacy(String digest, String salt) {
        return digest != null && digest.matches("[0-9a-fA-F]{40}")
                && salt != null && salt.matches("[0-9a-fA-F]{16}");
    }

    public static boolean matches(char[] password, String digest, String salt) {
        if (password == null || digest == null || salt == null) return false;
        if (salt.startsWith(PREFIX)) {
            try {
                byte[] decoded = Base64.getUrlDecoder().decode(salt.substring(PREFIX.length()));
                byte[] expected = Base64.getUrlDecoder().decode(digest);
                return decoded.length == 16 && expected.length == 24
                        && MessageDigest.isEqual(expected, derive(password, decoded));
            } catch (IllegalArgumentException invalidEncoding) {
                return false;
            }
        }
        if (!legacy(digest, salt)) return false;
        byte[] input = new String(password).getBytes(StandardCharsets.UTF_8);
        try {
            byte[] expected = HexFormat.of().parseHex(digest);
            return MessageDigest.isEqual(expected,
                    Encodes.sha1(input, "SHA-1", HexFormat.of().parseHex(salt), 1024));
        } finally {
            Arrays.fill(input, (byte) 0);
        }
    }

    private static byte[] derive(char[] password, byte[] salt) {
        PBEKeySpec key = new PBEKeySpec(password, salt, ITERATIONS, 192);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
        } catch (GeneralSecurityException unavailable) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 unavailable", unavailable);
        } finally {
            key.clearPassword();
        }
    }
}
