package com.mark1.tax.privacy;

import com.mark1.tax.account.PiiCipher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * Envelope encryption: every user has a random data key, stored wrapped by the master key.
 * Ciphertext is bound to the user id, so one user's data cannot be decrypted as another's.
 */
@Service
public class UserKeyService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDataKeyRepository keys;
    private final PiiCipher master;

    public UserKeyService(UserDataKeyRepository keys, PiiCipher master) {
        this.keys = keys;
        this.master = master;
    }

    @Transactional
    public String encrypt(Long userId, byte[] plain) {
        return PiiCipher.seal(keyFor(userId, true), plain, binding(userId));
    }

    @Transactional(readOnly = true)
    public byte[] decrypt(Long userId, String stored) {
        return PiiCipher.open(keyFor(userId, false), stored, binding(userId));
    }

    private SecretKey keyFor(Long userId, boolean create) {
        UserDataKey key = keys.findById(userId).orElse(null);
        if (key == null) {
            if (!create) {
                throw new IllegalStateException("No data key for user " + userId + ".");
            }
            byte[] raw = new byte[32];
            RANDOM.nextBytes(raw);
            key = keys.save(new UserDataKey(userId, master.wrap(raw)));
        }
        return new SecretKeySpec(master.unwrap(key.getWrappedKey()), "AES");
    }

    private static byte[] binding(Long userId) {
        return ("mark1-user:" + userId).getBytes(StandardCharsets.UTF_8);
    }
}
