package com.aegisvault.pro;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ApkThreatAnalyzer {

    public static class ThreatReport {
        public final String fileName;
        public final String sha256;
        public final long fileSizeBytes;
        public final int riskScore;
        public final String riskLevel;
        public final boolean fromCache;
        public final List<String> findings;
        public final List<String> permissionsFound;
        public final List<String> signaturesFound;

        public ThreatReport(String fileName, String sha256, long fileSizeBytes, int riskScore,
                            String riskLevel, boolean fromCache, List<String> findings,
                            List<String> permissionsFound, List<String> signaturesFound) {
            this.fileName = fileName;
            this.sha256 = sha256;
            this.fileSizeBytes = fileSizeBytes;
            this.riskScore = riskScore;
            this.riskLevel = riskLevel;
            this.fromCache = fromCache;
            this.findings = findings;
            this.permissionsFound = permissionsFound;
            this.signaturesFound = signaturesFound;
        }

        public String formatSummary() {
            StringBuilder sb = new StringBuilder();
            sb.append("APK Threat Analysis (Offline Static)\n");
            sb.append("File: ").append(fileName).append(" (").append(fileSizeBytes).append(" bytes)\n");
            sb.append("SHA-256: ").append(sha256).append(fromCache ? " [Cached]\n" : "\n");
            String badge = "HIGH RISK".equals(riskLevel) ? "❌ HIGH RISK" : ("SUSPICIOUS".equals(riskLevel) ? "⚠️ SUSPICIOUS" : "✅ SAFE (LOW RISK)");
            sb.append("Verdict: ").append(badge).append(" (Score: ").append(riskScore).append("/100)\n");
            sb.append("\nReasons:\n");
            if (findings.isEmpty()) {
                sb.append("• No high-risk or suspicious static indicators detected.\n");
            } else {
                for (String f : findings) sb.append("• ").append(f).append("\n");
            }
            return sb.toString().trim();
        }
    }

    private static final Map<String, Integer> HIGH_RISK_WEIGHTS = new HashMap<>();
    private static final List<String> SUSPICIOUS_APIS = Arrays.asList(
            "Landroid/accessibilityservice/AccessibilityService;",
            "Landroid/view/WindowManager$LayoutParams;->TYPE_APPLICATION_OVERLAY",
            "Landroid/view/WindowManager$LayoutParams;->TYPE_SYSTEM_ALERT",
            "Ldalvik/system/DexClassLoader;",
            "Ldalvik/system/PathClassLoader;",
            "Ljava/lang/Runtime;->exec",
            "Ljava/lang/ProcessBuilder;",
            "Landroid/telephony/SmsManager;"
    );

    static {
        HIGH_RISK_WEIGHTS.put("BIND_ACCESSIBILITY_SERVICE", 30);
        HIGH_RISK_WEIGHTS.put("SYSTEM_ALERT_WINDOW", 22);
        HIGH_RISK_WEIGHTS.put("REQUEST_INSTALL_PACKAGES", 25);
        HIGH_RISK_WEIGHTS.put("READ_SMS", 20);
        HIGH_RISK_WEIGHTS.put("SEND_SMS", 25);
        HIGH_RISK_WEIGHTS.put("RECEIVE_SMS", 20);
        HIGH_RISK_WEIGHTS.put("BIND_DEVICE_ADMIN", 25);
        HIGH_RISK_WEIGHTS.put("QUERY_ALL_PACKAGES", 12);
        HIGH_RISK_WEIGHTS.put("RECEIVE_BOOT_COMPLETED", 10);
        HIGH_RISK_WEIGHTS.put("RECORD_AUDIO", 15);
        HIGH_RISK_WEIGHTS.put("READ_CONTACTS", 12);
        HIGH_RISK_WEIGHTS.put("WRITE_SETTINGS", 15);
    }

    private final Context appContext;
    public ApkThreatAnalyzer(Context context) { this.appContext = context.getApplicationContext(); }

    public ThreatReport analyzeApkUri(Uri apkUri) throws Exception {
        File tempApk = copyUriToTempFile(apkUri);
        try {
            return analyzeApkFile(tempApk, resolveDisplayName(apkUri, tempApk.getName()));
        } finally {
            if (tempApk.exists()) //noinspection ResultOfMethodCallIgnored
                tempApk.delete();
        }
    }

    public ThreatReport analyzeApkFile(File apkFile, String displayName) throws Exception {
        if (apkFile == null || !apkFile.exists()) throw new IllegalArgumentException("APK file not found");
        String sha256 = computeSha256(apkFile);
        long size = apkFile.length();
        String cached = SecurityCryptoVault.getInstance(appContext).getCachedApkReport(sha256);
        if (cached != null && !cached.isEmpty()) return parseCachedReport(displayName, sha256, size, cached);

        int score = 0;
        boolean hasOversizedManifest = false;
        long manifestUncompressedSize = 0;
        int largeAssetsCount = 0;
        long dexSize = -1;
        boolean hasDynLoader = false;
        List<String> findings = new ArrayList<>();
        List<String> perms = new ArrayList<>();
        List<String> sigs = new ArrayList<>();

        inspectArchive(apkFile, perms, sigs, findings);
        inspectPackageInfo(apkFile, perms, sigs);

        for (Map.Entry<String, Integer> e : HIGH_RISK_WEIGHTS.entrySet()) {
            for (String p : perms) {
                if (p.contains(e.getKey())) {
                    score += e.getValue();
                    findings.add("Sensitive capability '" + e.getKey() + "' detected (+" + e.getValue() + ")");
                    break;
                }
            }
        }
        if (score > 100) score = 100;
        if (perms.contains("HIDDEN_PAYLOAD")) score += 45;
            if (hasOversizedManifest) {
                int mScore = manifestUncompressedSize > 32L * 1024 * 1024 ? 20 : 12;
                score += mScore;
                findings.add("Oversized Manifest (" + (manifestUncompressedSize / (1024 * 1024)) + " MB) - possible padding/anti-analysis (+" + mScore + ")");
            }
            if (largeAssetsCount > 0) {
                score += 20;
                findings.add("Suspicious Assets: " + largeAssetsCount + " large extensionless file(s) in assets/ (+20)");
            }
            if (dexSize > 0 && dexSize < 256L * 1024) {
                for (String f : findings) {
                    if (f.contains("DexClassLoader") || f.contains("PathClassLoader")) {
                        hasDynLoader = true;
                        break;
                    }
                }
                if (hasDynLoader) {
                    score += 20;
                    findings.add("Small Loader DEX (" + (dexSize / 1024) + " KB) with Dynamic Class Loading (+20)");
                }
            }
            boolean hasInstall = false, hasBoot = false;
            for (String pm : perms) {
                if (pm.contains("REQUEST_INSTALL_PACKAGES")) hasInstall = true;
                if (pm.contains("RECEIVE_BOOT_COMPLETED")) hasBoot = true;
            }
            if (hasInstall && hasBoot) {
                if (hasOversizedManifest || largeAssetsCount > 0 || hasDynLoader || perms.contains("HIDDEN_PAYLOAD")) {
                    score = Math.max(score, 80);
                    findings.add("Confirmed Dropper Pattern: Install+Boot combined with structural anomaly");
                } else {
                    findings.add("Note: Install+Boot permissions present (common in App Stores like F-Droid)");
                }
            }
            if (score > 100) score = 100;
            String level = score >= 65 ? "HIGH RISK" : (score >= 30 ? "SUSPICIOUS" : "LOW RISK");
        ThreatReport report = new ThreatReport(displayName, sha256, size, score, level, false, findings, perms, sigs);
        SecurityCryptoVault.getInstance(appContext).cacheApkReport(sha256, serializeReport(report));
        return report;
    }

    private void inspectArchive(File apkFile, List<String> perms, List<String> sigs, List<String> findings) throws Exception {
        boolean hasManifest = false, hasDex = false, hasV2V3 = false;
        List<String> certs = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new java.io.FileInputStream(apkFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String lower = entry.getName().toLowerCase(Locale.ROOT);
                if ("androidmanifest.xml".equals(lower)) {
                    hasManifest = true;
                    scanBytes(readStreamBytes(zis), perms, findings, true);
                } else if ((lower.startsWith("assets/") || lower.startsWith("res/")) && (lower.endsWith(".apk") || lower.endsWith(".dex") || lower.endsWith(".jar"))) {
                    findings.add("Hidden embedded payload in " + lower);
                    perms.add("HIDDEN_PAYLOAD");
                } else if (lower.endsWith(".dex")) {
                    hasDex = true;
                    scanBytes(readStreamBytes(zis), perms, findings, false);
                } else if (lower.startsWith("meta-inf/") && (lower.endsWith(".rsa") || lower.endsWith(".dsa") || lower.endsWith(".ec"))) {
                    certs.add(entry.getName());
                } else if (lower.contains("apk signing block")) {
                    hasV2V3 = true;
                }
                zis.closeEntry();
            }
        }
        if (!hasManifest) findings.add("Missing AndroidManifest.xml");
        if (!hasDex) findings.add("No DEX bytecode found");
        if (!certs.isEmpty()) sigs.add("v1 certs: " + String.join(", ", certs));
        if (hasV2V3) sigs.add("v2/v3 signing block indicator");
        if (certs.isEmpty() && !hasV2V3) findings.add("No explicit signing certificate found");
    }

    private void inspectPackageInfo(File apkFile, List<String> perms, List<String> sigs) {
        PackageManager pm = appContext.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), PackageManager.GET_PERMISSIONS | PackageManager.GET_SIGNATURES);
        if (info == null) return;
        if (info.packageName != null) sigs.add("Package: " + info.packageName + " (v" + info.versionName + ")");
        if (info.requestedPermissions != null) {
            for (String p : info.requestedPermissions) if (!perms.contains(p)) perms.add(p);
        }
        if (info.signatures != null) {
            for (Signature s : info.signatures) sigs.add("Signer SHA-256: " + sha256Bytes(s.toByteArray()));
        }
    }

    private void scanBytes(byte[] data, List<String> perms, List<String> findings, boolean manifestMode) {
        String ascii = new String(data, StandardCharsets.ISO_8859_1);
        String utf16 = "";
        try {
            if (data.length <= 2 * 1024 * 1024) {
                utf16 = new String(data, StandardCharsets.UTF_16LE);
            }
        } catch (Throwable ignored) {}
        if (manifestMode) {
            for (String k : HIGH_RISK_WEIGHTS.keySet()) if ((ascii.contains(k) || utf16.contains(k)) && !perms.contains(k)) perms.add(k);
            if ((ascii.contains("AccessibilityService") || utf16.contains("AccessibilityService")) && !perms.contains("BIND_ACCESSIBILITY_SERVICE")) {
                perms.add("BIND_ACCESSIBILITY_SERVICE");
                findings.add("Hidden AccessibilityService reference detected");
            }
            if (ascii.contains("usesCleartextTraffic") && ascii.contains("true")) findings.add("Cleartext HTTP allowed");
        } else {
            for (String api : SUSPICIOUS_APIS) {
                if (ascii.contains(api) || utf16.contains(api)) {
                    String tag = "API:" + api;
                    if (!perms.contains(tag)) perms.add(tag);
                    findings.add("Suspicious API: " + api);
                }
            }
        }
    }

    private File copyUriToTempFile(Uri uri) throws Exception {
        File outFile = File.createTempFile("aegis_scan_", ".apk", appContext.getCacheDir());
        try (InputStream in = appContext.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(outFile)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) out.write(buf, 0, len);
        }
        return outFile;
    }

    private String resolveDisplayName(Uri uri, String fallback) {
        if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) return new File(uri.getPath()).getName();
        String last = uri.getLastPathSegment();
        return (last != null && !last.isEmpty()) ? last : fallback;
    }

    private byte[] readStreamBytes(InputStream in) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int len;
        while ((len = in.read(buf)) != -1) baos.write(buf, 0, len);
        return baos.toByteArray();
    }

    private String computeSha256(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) md.update(buf, 0, len);
        }
        return bytesToHex(md.digest());
    }

    private String sha256Bytes(byte[] b) {
        try { return bytesToHex(MessageDigest.getInstance("SHA-256").digest(b)); }
        catch (Throwable e) { return "unknown"; }
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.ROOT, "%02x", b));
        return sb.toString();
    }

    private String serializeReport(ThreatReport r) {
        return r.riskScore + "|" + r.riskLevel + "#" + String.join(";;", r.findings);
    }

    private ThreatReport parseCachedReport(String fileName, String sha256, long size, String raw) {
        int score = 0;
        String level = "LOW RISK";
        List<String> finds = new ArrayList<>();
        try {
            String[] p = raw.split("#", 2);
            String[] h = p[0].split("\\|", 2);
            score = Integer.parseInt(h[0]);
            level = h[1];
            if (p.length > 1 && !p[1].isEmpty()) finds.addAll(Arrays.asList(p[1].split(";;")));
        } catch (Exception ignored) {}
        return new ThreatReport(fileName, sha256, size, score, level, true, finds, new ArrayList<>(), new ArrayList<>());
    }
}
