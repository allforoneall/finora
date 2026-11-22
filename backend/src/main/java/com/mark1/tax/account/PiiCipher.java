package com.mark1.tax.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM with the server master key. Output is base64(iv || ciphertext+tag).
 */
@Component
public class PiiCipher {

    private static final Logger log = LoggerFactory.getLogger(PiiCipher.class);
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String MAC_ALGORITHM = "HmacSHA256";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKey key;
    private final SecretKey macKey;

    public PiiCipher(@Value("${mark1.pii.key:}") String base64Key) {
        byte[] bytes;
        if (base64Key == null || base64Key.isBlank()) {
            bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            log.warn("MARK1_PII_KEY is not set. Using a random key, so encrypted KYC data cannot be read after a restart.");
        } else {
            bytes = Base64.getDecoder().decode(base64Key.trim());
            if (bytes.length != 32) {
                throw new IllegalStateException("MARK1_PII_KEY must be 32 bytes, base64 encoded.");
            }
        }
        this.key = new SecretKeySpec(bytes, "AES");
        this.macKey = new SecretKeySpec(hmac(new SecretKeySpec(bytes, MAC_ALGORITHM), "mark1-mac-key"), MAC_ALGORITHM);
    }

    /** Keyed hash for values that must be compared but never read back, such as one-time codes. */
    public byte[] mac(String value) {
        return hmac(macKey, value);
    }

    private static byte[] hmac(SecretKey key, String value) {
        try {
            Mac mac = Mac.getInstance(MAC_ALGORITHM);
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not compute HMAC.", exception);
        }
    }

    public String encrypt(String plain) {
        return plain == null ? null : seal(key, plain.getBytes(StandardCharsets.UTF_8), null);
    }

    public String decrypt(String stored) {
        return stored == null ? null : new String(open(key, stored, null), StandardCharsets.UTF_8);
    }

    public String wrap(byte[] dataKey) {
        return seal(key, dataKey, null);
    }

    public byte[] unwrap(String wrapped) {
        return open(key, wrapped, null);
    }

    public static String seal(SecretKey key, byte[] plain, byte[] associatedData) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            if (associatedData != null) {
                cipher.updateAAD(associatedData);
            }
            byte[] sealed = cipher.doFinal(plain);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + sealed.length).put(iv).put(sealed).array());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not encrypt data.", exception);
        }
    }

    public static byte[] open(SecretKey key, String stored, byte[] associatedData) {
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            if (associatedData != null) {
                cipher.updateAAD(associatedData);
            }
            return cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Stored data could not be decrypted. Check MARK1_PII_KEY.", exception);
        }
    }
}
