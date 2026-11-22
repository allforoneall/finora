package com.mark1.tax.account;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    /** BCrypt ignores everything after 72 bytes, and Spring Security rejects longer input. */
    private static final int MAX_BYTES = 72;

    private static final Set<String> COMMON = Set.of(
            "password1", "password12", "password123", "password1234", "passw0rd", "p@ssw0rd", "p@ssword1",
            "qwerty123", "qwerty1234", "abc12345", "abcd1234", "abcdef123", "1q2w3e4r", "1qaz2wsx", "iloveyou1",
            "welcome1", "welcome123", "admin123", "admin1234", "letmein1", "india123", "india@123", "test1234",
            "12345678a", "a12345678", "football1", "monkey123", "sunshine1", "princess1", "dragon123", "finora123");

    private PasswordPolicy() {
    }

    public static void check(String password, String username, String email) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new WeakPasswordException("Password must be at least " + MIN_LENGTH + " characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new WeakPasswordException("Password is too long. Use at most 72 characters.");
        }
        if (password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            throw new WeakPasswordException("Password must contain at least one letter and one number.");
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower)) {
            throw new WeakPasswordException("This password is too common. Choose a different one.");
        }
        if (username != null && username.length() >= 3 && lower.contains(username.toLowerCase(Locale.ROOT))) {
            throw new WeakPasswordException("Password must not contain your username.");
        }
        if (email != null && email.contains("@")) {
            String local = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT);
            if (local.length() >= 3 && lower.contains(local)) {
                throw new WeakPasswordException("Password must not contain your email address.");
            }
        }
    }

    public static class WeakPasswordException extends RuntimeException {
        public WeakPasswordException(String message) {
            super(message);
        }
    }
}
