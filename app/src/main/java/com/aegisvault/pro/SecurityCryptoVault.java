package com.aegisvault.pro;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import android.util.Base64;

public class SecurityCryptoVault {
    private static final String PREF_NAME = "AegisEnterpriseVault";
    private static final String KEY_HASH = "PIN_SHA256_HASH";
    private static final String KEY_SALT = "PIN_SALT";
    private static final String KEY_LOCK_POWER = "LOCK_POWER_MENU";

    public static boolean hasPinSet(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return p.contains(KEY_HASH) && p.contains(KEY_SALT);
    }

    public static void saveNewPin(Context ctx, String rawPin) {
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP);
        String hash = hashWithSalt(rawPin, salt);
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_SALT, salt)
                .putString(KEY_HASH, hash)
                .apply();
    }

    public static boolean verifyPin(Context ctx, String inputPin) {
        SharedPreferences p = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String salt = p.getString(KEY_SALT, "");
        String storedHash = p.getString(KEY_HASH, "");
        if (salt.isEmpty() || storedHash.isEmpty()) return false;
        String computed = hashWithSalt(inputPin, salt);
        return MessageDigest.isEqual(storedHash.getBytes(StandardCharsets.UTF_8), computed.getBytes(StandardCharsets.UTF_8));
    }

    public static void setPowerLockEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOCK_POWER, enabled).apply();
    }

    public static boolean isPowerLockEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_LOCK_POWER, true);
    }

    private static String hashWithSalt(String pin, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            byte[] digest = md.digest(pin.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
