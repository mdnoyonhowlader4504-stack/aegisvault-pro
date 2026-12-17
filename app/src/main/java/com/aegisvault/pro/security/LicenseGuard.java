package com.aegisvault.pro.security;
import android.content.Context;
import android.provider.Settings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class LicenseGuard {
    public static String getDeviceFingerprint(Context context) {
        try {
            String id = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(((id != null ? id : "x") + "|AEGIS_PRO").getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { return "ERR_HASH"; }
    }
    public static boolean isServerTokenValid(String token) {
        return token != null && token.startsWith("AVP_VERIFIED_") && token.length() > 32;
    }
}
