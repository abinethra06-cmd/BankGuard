package com.bankguard.security;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * PBKDF2 with a random salt for each value. The stored text is "pbkdf2$iterations$salt$hash".
 * The many iterations make guessing slow. The salt gives two equal passwords different hashes.
 */
public final class PasswordHasher {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final int iterations;

    public PasswordHasher() { this(600_000); }

    /** Tests use fewer iterations to run fast. */
    public PasswordHasher(int iterations) { this.iterations = iterations; }

    public String hash(char[] secret) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        Base64.Encoder b = Base64.getEncoder();
        return "pbkdf2$" + iterations + "$" + b.encodeToString(salt) + "$" + b.encodeToString(derive(secret, salt, iterations));
    }

    public boolean verify(char[] secret, String stored) {
        String[] p = stored == null ? new String[0] : stored.split("\\$");
        if (secret == null || secret.length == 0 || p.length != 4) return false;
        byte[] expected = Base64.getDecoder().decode(p[3]);
        // isEqual always takes the same time, so an attacker learns nothing from the duration.
        return MessageDigest.isEqual(expected, derive(secret, Base64.getDecoder().decode(p[2]), Integer.parseInt(p[1])));
    }

    private static byte[] derive(char[] secret, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(secret, salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("This Java version does not support " + ALGORITHM, e);
        } finally {
            spec.clearPassword();
        }
    }
}
