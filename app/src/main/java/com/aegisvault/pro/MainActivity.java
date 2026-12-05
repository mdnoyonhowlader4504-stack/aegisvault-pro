package com.aegisvault.pro;

import android.accounts.AccountManager;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {
    private ScrollView viewDashboard, viewAntiTheft, viewScanner, viewSettings;
    private TextView tvSecurityScore, tvEngineStatus, tvStatPocket, tvStatCharger, tvUrlResult;
    private TextView tvCloudUserName, tvCloudUserEmail, tvLoginLogoutRow;
    private SwitchCompat swPocketGuard, swChargerGuard, swPowerLockGuard;
    private boolean isUpdatingSwitch = false;
    private int failedAttempts = 0;
    private long lockoutEndTime = 0;

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) processScreenshotForLinks(uri);
            });

    private final ActivityResultLauncher<Intent> googleAccountLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String email = result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                    if (email != null && !email.isEmpty()) {
                        String namePart = email.contains("@") ? email.substring(0, email.indexOf("@")) : email;
                        String formattedName = namePart.substring(0, 1).toUpperCase() + namePart.substring(1);
                        SecurityCryptoVault.loginCloudUser(this, formattedName, email);
                        updateCloudProfileUI();
                        Toast.makeText(this, "Synced with Google: " + email, Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applySavedTheme();
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Intent serviceIntent = new Intent(this, SecurityGuardService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
        else startService(serviceIntent);

        setupEnterpriseVaultGate();

        viewDashboard = findViewById(R.id.viewDashboard);
        viewAntiTheft = findViewById(R.id.viewAntiTheft);
        viewScanner = findViewById(R.id.viewScanner);
        viewSettings = findViewById(R.id.viewSettings);

        tvSecurityScore = findViewById(R.id.tvSecurityScore);
        tvEngineStatus = findViewById(R.id.tvEngineStatus);
        tvStatPocket = findViewById(R.id.tvStatPocket);
        tvStatCharger = findViewById(R.id.tvStatCharger);
        tvUrlResult = findViewById(R.id.tvUrlResult);

        tvCloudUserName = findViewById(R.id.tvCloudUserName);
        tvCloudUserEmail = findViewById(R.id.tvCloudUserEmail);
        tvLoginLogoutRow = findViewById(R.id.tvLoginLogoutRow);

        swPocketGuard = findViewById(R.id.swPocketGuard);
        swChargerGuard = findViewById(R.id.swChargerGuard);
        swPowerLockGuard = findViewById(R.id.swPowerLockGuard);

        ImageButton btnTopSettings = findViewById(R.id.btnTopSettings);
        btnTopSettings.setOnClickListener(v -> {
            updateCloudProfileUI();
            viewSettings.setVisibility(View.VISIBLE);
        });

        findViewById(R.id.btnCloseSettings).setOnClickListener(v -> viewSettings.setVisibility(View.GONE));

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            viewDashboard.setVisibility(View.GONE);
            viewAntiTheft.setVisibility(View.GONE);
            viewScanner.setVisibility(View.GONE);
            viewSettings.setVisibility(View.GONE);

            int id = item.getItemId();
            if (id == R.id.nav_dashboard) viewDashboard.setVisibility(View.VISIBLE);
            else if (id == R.id.nav_antitheft) viewAntiTheft.setVisibility(View.VISIBLE);
            else if (id == R.id.nav_scanner) viewScanner.setVisibility(View.VISIBLE);
            refreshStatusUI();
            return true;
        });

        setupPinterestStyleSettings();
        setupSecurityGuards();
        refreshStatusUI();
    }

    private void applySavedTheme() {
        int mode = SecurityCryptoVault.getThemeMode(this);
        if (mode == 1) AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        else if (mode == 2) AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        else AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    private void setupPinterestStyleSettings() {
        updateCloudProfileUI();

        findViewById(R.id.btnContinueGoogle).setOnClickListener(v -> {
            try {
                Intent intent = AccountManager.newChooseAccountIntent(null, null, new String[]{"com.google"}, null, null, null, null);
                googleAccountLauncher.launch(intent);
            } catch (Exception e) {
                showCreateAccountDialog();
            }
        });

        findViewById(R.id.btnOpenCreateAccount).setOnClickListener(v -> showCreateAccountDialog());

        findViewById(R.id.rowAccountMgmt).setOnClickListener(v -> {
            if (SecurityCryptoVault.isCloudLoggedIn(this)) {
                new AlertDialog.Builder(this)
                        .setTitle("Account Management")
                        .setMessage("Profile Name: " + SecurityCryptoVault.getCloudName(this)
                                + "\nConnected Gmail: " + SecurityCryptoVault.getCloudEmail(this)
                                + "\nCloud Status: Active & Encrypted")
                        .setPositiveButton("OK", null)
                        .setNeutralButton("EDIT PROFILE", (d, w) -> showCreateAccountDialog())
                        .show();
            } else {
                showCreateAccountDialog();
            }
        });

        findViewById(R.id.rowAppearance).setOnClickListener(v -> {
            String[] options = {"System Default (Auto Day/Night)", "Day Mode (Clean White)", "Night Mode (Pure Dark)"};
            int current = SecurityCryptoVault.getThemeMode(this);
            new AlertDialog.Builder(this)
                    .setTitle("Appearance & Theme")
                    .setSingleChoiceItems(options, current, (dialog, which) -> {
                        SecurityCryptoVault.setThemeMode(this, which);
                        dialog.dismiss();
                        if (which == 1) AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                        else if (which == 2) AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                        else AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                    })
                    .setNegativeButton("CANCEL", null)
                    .show();
        });

        findViewById(R.id.rowSecurity).setOnClickListener(v -> showChangePinDialog());

        findViewById(R.id.rowHelpCenter).setOnClickListener(v -> {
            Intent mailIntent = new Intent(Intent.ACTION_SENDTO);
            mailIntent.setData(Uri.parse("mailto:hossainhowlader4504@gmail.com"));
            mailIntent.putExtra(Intent.EXTRA_SUBJECT, "AegisVault Pro v2.1.0 - Help & Support");
            mailIntent.putExtra(Intent.EXTRA_TEXT, "Hello MD Hossain Howlader,\n\nI need support regarding:\n");
            try {
                startActivity(Intent.createChooser(mailIntent, "Contact Help Desk"));
            } catch (Exception e) {
                Toast.makeText(this, "Support Email: hossainhowlader4504@gmail.com", Toast.LENGTH_LONG).show();
            }
        });

        findViewById(R.id.rowPrivacyPolicy).setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Privacy Policy")
                    .setMessage("1. Local SHA-256 Vault: Your Master PIN is encrypted locally using SHA-256 + Random Salt and is never transmitted externally.\n\n"
                            + "2. Smart Power-Off Guard: Accessibility and Biometric APIs are used strictly on-device when the genuine system Power Menu appears.\n\n"
                            + "3. AI Link & Screenshot Audit: Screenshots are scanned on-device via ML Kit OCR; only target URL headers are verified for scam/gambling protection.\n\n"
                            + "4. Cloud Profile Sync: Optional Gmail linking stores your app preferences securely.\n\n"
                            + "Developer Support: hossainhowlader4504@gmail.com")
                    .setPositiveButton("CLOSE", null)
                    .show();
        });

        findViewById(R.id.rowAbout).setOnClickListener(v -> showDeveloperAboutDialog());

        findViewById(R.id.rowLoginLogout).setOnClickListener(v -> {
            if (SecurityCryptoVault.isCloudLoggedIn(this)) {
                SecurityCryptoVault.logoutCloudUser(this);
                updateCloudProfileUI();
                Toast.makeText(this, "Logged out. Running in Guest Mode.", Toast.LENGTH_SHORT).show();
            } else {
                showCreateAccountDialog();
            }
        });
    }

    private void showCreateAccountDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etFirst = new EditText(this);
        etFirst.setHint("First Name");
        EditText etLast = new EditText(this);
        etLast.setHint("Last Name");
        EditText etMail = new EditText(this);
        etMail.setHint("Gmail Address (example@gmail.com)");
        etMail.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);

        box.addView(etFirst);
        box.addView(etLast);
        box.addView(etMail);

        new AlertDialog.Builder(this)
                .setTitle("Create Cloud Account")
                .setView(box)
                .setPositiveButton("SAVE & SYNC", (d, w) -> {
                    String f = etFirst.getText().toString().trim();
                    String l = etLast.getText().toString().trim();
                    String m = etMail.getText().toString().trim();
                    if (f.isEmpty() || !m.contains("@")) {
                        Toast.makeText(this, "Enter valid First Name & Gmail!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SecurityCryptoVault.loginCloudUser(this, (f + " " + l).trim(), m);
                    updateCloudProfileUI();
                    Toast.makeText(this, "Account Synced with Cloud!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void showChangePinDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etOld = new EditText(this);
        etOld.setHint("Current (Old) PIN");
        etOld.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        EditText etNew = new EditText(this);
        etNew.setHint("New PIN (4-6 Digits)");
        etNew.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        EditText etConf = new EditText(this);
        etConf.setHint("Confirm New PIN");
        etConf.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        box.addView(etOld);
        box.addView(etNew);
        box.addView(etConf);

        new AlertDialog.Builder(this)
                .setTitle("Change SHA-256 Master PIN")
                .setView(box)
                .setPositiveButton("UPDATE PIN", (d, w) -> {
                    String o = etOld.getText().toString().trim();
                    String n = etNew.getText().toString().trim();
                    String c = etConf.getText().toString().trim();
                    if (!SecurityCryptoVault.verifyPin(this, o)) {
                        Toast.makeText(this, "Current PIN is incorrect!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (n.length() < 4 || !n.equals(c)) {
                        Toast.makeText(this, "New PIN must be 4-6 digits & match!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SecurityCryptoVault.saveNewPin(this, n);
                    Toast.makeText(this, "Master PIN Encrypted & Updated!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void showDeveloperAboutDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(48, 36, 48, 24);

        ImageView photo = new ImageView(this);
        photo.setImageResource(R.drawable.dev_hossain);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(260, 260);
        photo.setLayoutParams(lp);

        TextView appTitle = new TextView(this);
        appTitle.setText("\nAegisVault Pro v2.1.0");
        appTitle.setTextSize(18f);
        appTitle.setTypeface(null, Typeface.BOLD);
        appTitle.setGravity(Gravity.CENTER);

        TextView madeIn = new TextView(this);
        madeIn.setText("Made in Bangladesh");
        madeIn.setTextColor(Color.parseColor("#10B981"));
        madeIn.setTextSize(15f);
        madeIn.setTypeface(null, Typeface.BOLD);
        madeIn.setGravity(Gravity.CENTER);

        TextView dev = new TextView(this);
        dev.setText("Manufactured by MD Hossain Howlader\nhossainhowlader4504@gmail.com");
        dev.setTextSize(13f);
        dev.setGravity(Gravity.CENTER);

        box.addView(photo);
        box.addView(appTitle);
        box.addView(madeIn);
        box.addView(dev);

        new AlertDialog.Builder(this)
                .setTitle("About AegisVault Pro")
                .setView(box)
                .setPositiveButton("CLOSE", null)
                .show();
    }

    private void updateCloudProfileUI() {
        boolean loggedIn = SecurityCryptoVault.isCloudLoggedIn(this);
        tvCloudUserName.setText(loggedIn ? SecurityCryptoVault.getCloudName(this) : "Guest User");
        tvCloudUserEmail.setText(loggedIn ? SecurityCryptoVault.getCloudEmail(this) + " • Cloud Synced ✓" : "Local Vault Mode (Not Synced)");
        tvLoginLogoutRow.setText(loggedIn ? "Log out" : "Log in / Sync account");
    }
    private String runDeepApkAndSideloadScan() {
        PackageManager pm = getPackageManager();
        List<PackageInfo> pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
        int userApps = 0, sideloadedRiskCount = 0;
        StringBuilder sideloadReport = new StringBuilder();

        for (PackageInfo pkg : pkgs) {
            if ((pkg.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                userApps++;
                String installer = null;
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        installer = pm.getInstallSourceInfo(pkg.packageName).getInstallingPackageName();
                    } else {
                        installer = pm.getInstallerPackageName(pkg.packageName);
                    }
                } catch (Exception ignored) {}

                boolean isFromPlayStore = "com.android.vending".equals(installer);
                int dangerScore = 0;
                List<String> flags = new ArrayList<>();
                if (pkg.requestedPermissions != null) {
                    for (String perm : pkg.requestedPermissions) {
                        if (perm.contains("READ_SMS") || perm.contains("RECEIVE_SMS")) { dangerScore += 2; flags.add("SMS"); }
                        if (perm.contains("SYSTEM_ALERT_WINDOW")) { dangerScore += 2; flags.add("Overlay"); }
                        if (perm.contains("REQUEST_INSTALL_PACKAGES")) { dangerScore += 2; flags.add("Auto-Install"); }
                        if (perm.contains("CAMERA")) { dangerScore += 1; flags.add("Cam"); }
                        if (perm.contains("RECORD_AUDIO")) { dangerScore += 1; flags.add("Mic"); }
                    }
                }
                if (!isFromPlayStore && dangerScore >= 2) {
                    sideloadedRiskCount++;
                    String appName = pkg.applicationInfo.loadLabel(pm).toString();
                    sideloadReport.append("🚨 ").append(appName).append(" [Third-Party APK] -> ").append(flags).append("\n");
                }
            }
        }

        List<File> apkFiles = new ArrayList<>();
        findApkFiles(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), apkFiles, 0);
        StringBuilder storageReport = new StringBuilder();
        for (File f : apkFiles) {
            storageReport.append("📦 Raw APK: ").append(f.getName()).append(" (").append(f.length() / (1024 * 1024)).append(" MB)\n");
        }

        return "📊 Audited " + userApps + " Installed Apps & " + apkFiles.size() + " Raw APK Files\n\n"
                + "--- THIRD-PARTY / SIDELOADED RISKS (" + sideloadedRiskCount + ") ---\n"
                + (sideloadedRiskCount > 0 ? sideloadReport.toString() : "✅ No high-risk third-party apps found.\n")
                + "\n--- DOWNLOADS FOLDER APK FILES ---\n"
                + (apkFiles.size() > 0 ? storageReport.toString() : "✅ No unverified .apk installers in Downloads.");
    }

    private void findApkFiles(File dir, List<File> out, int depth) {
        if (dir == null || !dir.exists() || depth > 2) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) findApkFiles(f, out, depth + 1);
            else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) out.add(f);
        }
    }

    private void refreshStatusUI() {
        isUpdatingSwitch = true;
        swPocketGuard.setChecked(SecurityGuardService.isPocketActive);
        swChargerGuard.setChecked(SecurityGuardService.isChargerActive);
        isUpdatingSwitch = false;

        tvStatPocket.setText(SecurityGuardService.isPocketActive ? "ON ●" : "OFF");
        tvStatPocket.setTextColor(SecurityGuardService.isPocketActive ? 0xFF10B981 : 0xFF0284C7);
        tvStatCharger.setText(SecurityGuardService.isChargerActive ? "ON ●" : "OFF");
        tvStatCharger.setTextColor(SecurityGuardService.isChargerActive ? 0xFF10B981 : 0xFF0284C7);
    }
}
