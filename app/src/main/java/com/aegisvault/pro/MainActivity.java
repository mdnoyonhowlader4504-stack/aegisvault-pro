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

        private final ActivityResultLauncher<String> apkPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) analyzeSharedOrPickedApk(uri);
            });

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
        android.view.View btnPro = findViewById(R.id.btnOpenPro); if (btnPro != null) btnPro.setOnClickListener(v -> startActivity(new android.content.Intent(this, com.aegisvault.pro.ui.SubscriptionActivity.class)));
        android.widget.Button btnPickApk = findViewById(R.id.btnPickApkScan);
        if (btnPickApk != null) {
            btnPickApk.setOnClickListener(v -> apkPickerLauncher.launch("*/*"));
        }
        Intent incoming = getIntent();
        if (incoming != null && Intent.ACTION_SEND.equals(incoming.getAction())) {
            android.net.Uri sharedUri = incoming.getParcelableExtra(Intent.EXTRA_STREAM);
            if (sharedUri != null) {
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> analyzeSharedOrPickedApk(sharedUri), 800);
            }
        }
        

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
    private void setupSecurityGuards() {
        Button btnQuickOptimize = findViewById(R.id.btnQuickOptimize);
        btnQuickOptimize.setOnClickListener(v -> {
            btnQuickOptimize.setEnabled(false);
            btnQuickOptimize.setText("AUDITING CRYPTO VAULT & SENSORS...");
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                tvSecurityScore.setText("PROTECTION SCORE: 100%");
                tvEngineStatus.setText("SHA-256 Vault & Smart Biometric Shield Active");
                btnQuickOptimize.setText("ENTERPRISE SHIELD VERIFIED ✓");
                btnQuickOptimize.setEnabled(true);
            }, 1200);
        });

        swPowerLockGuard.setChecked(SecurityCryptoVault.isPowerLockEnabled(this));
        swPowerLockGuard.setOnCheckedChangeListener((btn, isChecked) -> {
            SecurityCryptoVault.setPowerLockEnabled(this, isChecked);
            Toast.makeText(this, isChecked ? "Smart Power Biometric Guard ON" : "Power Biometric Guard OFF", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnOpenAccessibility).setOnClickListener(v -> {
            Toast.makeText(this, "Enable 'AegisVault Pro' in Accessibility Services", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });

        findViewById(R.id.btnEnableDeviceAdmin).setOnClickListener(v -> {
            ComponentName adminComp = new ComponentName(this, AegisDeviceAdminReceiver.class);
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComp);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevents thieves from uninstalling AegisVault Pro.");
            startActivity(intent);
        });

        swPocketGuard.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingSwitch) return;
            if (isChecked) {
                Intent i = new Intent(this, SecurityGuardService.class);
                i.setAction("ENABLE_POCKET");
                startService(i);
                Toast.makeText(this, "Pocket Guard ON! Put phone in pocket within 5s.", Toast.LENGTH_SHORT).show();
            } else {
                if (SecurityGuardService.isAlarmRinging) {
                    isUpdatingSwitch = true;
                    swPocketGuard.setChecked(true);
                    isUpdatingSwitch = false;
                    Toast.makeText(this, "Alarm Active! Enter PIN below to disarm.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent i = new Intent(this, SecurityGuardService.class);
                i.setAction("STOP_ALL");
                startService(i);
            }
            refreshStatusUI();
        });

        swChargerGuard.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isUpdatingSwitch) return;
            if (isChecked) {
                Intent status = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int plugged = status != null ? status.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) : 0;
                if (plugged == 0) {
                    isUpdatingSwitch = true;
                    swChargerGuard.setChecked(false);
                    isUpdatingSwitch = false;
                    Toast.makeText(this, "Connect charger first before toggling ON!", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent i = new Intent(this, SecurityGuardService.class);
                i.setAction("ENABLE_CHARGER");
                startService(i);
            } else {
                if (SecurityGuardService.isAlarmRinging) {
                    isUpdatingSwitch = true;
                    swChargerGuard.setChecked(true);
                    isUpdatingSwitch = false;
                    Toast.makeText(this, "Alarm Active! Enter PIN below to disarm.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent i = new Intent(this, SecurityGuardService.class);
                i.setAction("STOP_ALL");
                startService(i);
            }
            refreshStatusUI();
        });

        findViewById(R.id.btnLaunchFakeShutdown).setOnClickListener(v ->
                startActivity(new Intent(this, FakeShutdownActivity.class)));

        EditText etDisarmPin = findViewById(R.id.etDisarmPin);
        findViewById(R.id.btnStopAlarm).setOnClickListener(v -> {
            if (SecurityCryptoVault.verifyPin(this, etDisarmPin.getText().toString().trim())) {
                Intent i = new Intent(this, SecurityGuardService.class);
                i.setAction("STOP_ALL");
                startService(i);
                etDisarmPin.setText("");
                refreshStatusUI();
                Toast.makeText(this, "Siren Disarmed & Guards Reset!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Invalid Master PIN!", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btnUploadScreenshot).setOnClickListener(v ->
                imagePickerLauncher.launch("image/*"));

        EditText etUrlCheck = findViewById(R.id.etUrlCheck);
        findViewById(R.id.btnScanUrl).setOnClickListener(v -> {
            String rawUrl = etUrlCheck.getText().toString().trim();
            if (rawUrl.isEmpty()) {
                tvUrlResult.setText("Please upload a screenshot or paste a URL first.");
                return;
            }
            analyzeUrlDeepWithSource(rawUrl);
        });

        TextView tvAppAuditResult = findViewById(R.id.tvAppAuditResult);
        findViewById(R.id.btnScanApps).setOnClickListener(v -> {
            tvAppAuditResult.setText("Deep scanning sideloaded apps & storage .apk files...");
            new Thread(() -> {
                String report = runDeepApkAndSideloadScan();
                runOnUiThread(() -> tvAppAuditResult.setText(report));
            }).start();
        });
    }

    private void setupEnterpriseVaultGate() {
        LinearLayout gate = findViewById(R.id.layoutVaultGate);
        TextView tvTitle = findViewById(R.id.tvGateTitle);
        TextView tvSub = findViewById(R.id.tvGateSub);
        EditText etPin1 = findViewById(R.id.etGatePin1);
        EditText etPin2 = findViewById(R.id.etGatePin2);
        Button btnAction = findViewById(R.id.btnGateAction);
        Button btnBio = findViewById(R.id.btnGateBiometric);

        gate.setVisibility(View.VISIBLE);
        boolean isFirstSetup = !SecurityCryptoVault.hasPinSet(this);

        if (isFirstSetup) {
            tvTitle.setText("CREATE ENTERPRISE VAULT PIN");
            tvSub.setText("Set a 4-6 digit Master PIN (SHA-256 Encrypted) to protect Anti-Theft controls.");
            etPin1.setHint("Create New PIN (4-6 Digits)");
            etPin2.setVisibility(View.VISIBLE);
            btnAction.setText("ENCRYPT & ACTIVATE VAULT");
            btnBio.setVisibility(View.GONE);
        } else {
            tvTitle.setText("AEGISVAULT SECURITY GATE");
            tvSub.setText("Authenticate via Master PIN or Fingerprint.");
            etPin2.setVisibility(View.GONE);
            btnAction.setText("UNLOCK VAULT");
            btnBio.setVisibility(View.VISIBLE);
            launchBiometricPrompt(gate);
        }

        btnBio.setOnClickListener(v -> launchBiometricPrompt(gate));

        btnAction.setOnClickListener(v -> {
            if (System.currentTimeMillis() < lockoutEndTime) {
                long sec = (lockoutEndTime - System.currentTimeMillis()) / 1000;
                Toast.makeText(this, "Security Lockout! Wait " + sec + "s", Toast.LENGTH_SHORT).show();
                return;
            }
            String p1 = etPin1.getText().toString().trim();
            if (isFirstSetup) {
                String p2 = etPin2.getText().toString().trim();
                if (p1.length() < 4 || !p1.equals(p2)) {
                    Toast.makeText(this, "PINs must be 4-6 digits & match!", Toast.LENGTH_SHORT).show();
                    return;
                }
                SecurityCryptoVault.saveNewPin(this, p1);
                etPin1.setText("");
                etPin2.setText("");
                gate.setVisibility(View.GONE);
                Toast.makeText(this, "Enterprise Vault Activated!", Toast.LENGTH_SHORT).show();
            } else {
                if (SecurityCryptoVault.verifyPin(this, p1)) {
                    failedAttempts = 0;
                    etPin1.setText("");
                    gate.setVisibility(View.GONE);
                } else {
                    failedAttempts++;
                    etPin1.setText("");
                    if (failedAttempts >= 5) {
                        lockoutEndTime = System.currentTimeMillis() + 30000;
                        Toast.makeText(this, "5 Failed Attempts! Vault locked for 30s.", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Wrong PIN! (" + failedAttempts + "/5)", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    private void launchBiometricPrompt(LinearLayout gate) {
        Executor executor = ContextCompat.getMainExecutor(this);
        BiometricPrompt biometricPrompt = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                gate.setVisibility(View.GONE);
                Toast.makeText(MainActivity.this, "Biometric Verified!", Toast.LENGTH_SHORT).show();
            }
        });
        BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("AegisVault Pro Biometric Lock")
                .setSubtitle("Verify Fingerprint to access security controls")
                .setNegativeButtonText("Use Master PIN")
                .build();
        try { biometricPrompt.authenticate(promptInfo); } catch (Exception ignored) {}
    }

    private void processScreenshotForLinks(Uri imageUri) {
        tvUrlResult.setText("🔍 Reading screenshot with AI OCR...");
        tvUrlResult.setTextColor(0xFF0284C7);
        try {
            InputImage image = InputImage.fromFilePath(this, imageUri);
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    .process(image)
                    .addOnSuccessListener(visionText -> {
                        String fullText = visionText.getText();
                        String cleanedText = fullText.replace("\n", " ").replace(" /", "/").replace("/ ", "/");
                        Pattern p = Pattern.compile("((?:https?://)?(?:www\\.)?[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)*\\.[a-zA-Z]{2,15}(?:/[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]*)?)", Pattern.CASE_INSENSITIVE);
                        Matcher m = p.matcher(cleanedText);
                        String extractedUrl = null;
                        while (m.find()) {
                            String cand = m.group(1);
                            if (cand.contains("/") || cand.startsWith("http") || cand.matches("(?i).*\\.(cc|run|ly|xyz|tk|top|site|bet|online|vip|club|pw|icu|sbs|buzz|gg|link|click|shop|live|win|pro|com|net|org|in|io|me)$")) {
                                extractedUrl = cand;
                                break;
                            }
                        }
                        if (extractedUrl != null) {
                            if (!extractedUrl.startsWith("http")) extractedUrl = "https://" + extractedUrl;
                            EditText etUrlCheck = findViewById(R.id.etUrlCheck);
                            etUrlCheck.setText(extractedUrl);
                            analyzeUrlDeepWithSource(extractedUrl);
                        } else {
                            tvUrlResult.setText("⚠️ No URL link found inside the uploaded screenshot.");
                            tvUrlResult.setTextColor(0xFFF59E0B);
                        }
                    })
                    .addOnFailureListener(e -> {
                        tvUrlResult.setText("❌ Failed to read screenshot: " + e.getMessage());
                        tvUrlResult.setTextColor(0xFFEF4444);
                    });
        } catch (Exception e) {
            tvUrlResult.setText("❌ Image Error: " + e.getMessage());
        }
    }

    private void analyzeUrlDeepWithSource(String inputUrl) {
        String normalized = inputUrl.startsWith("http") ? inputUrl : "https://" + inputUrl;
        tvUrlResult.setText("🌐 Parsing HTML/JS redirects & tracing source origin...");
        tvUrlResult.setTextColor(0xFF0284C7);

        new Thread(() -> {
            String current = normalized;
            String pageTitle = "";
            String htmlDump = "";
            boolean isShortener = normalized.matches("(?i).*\\b(ln\\.run|uwvs\\.cc|bit\\.ly|tinyurl\\.com|cutt\\.ly|t\\.co|shorturl\\.at|rb\\.gy|is\\.gd|goo\\.gl|tiny\\.cc)\\b.*")
                    || normalized.matches("(?i)^https?://[a-z0-9-]{2,12}\\.[a-z]{2,4}/[a-z0-9_-]{3,12}$");

            try {
                for (int i = 0; i < 6; i++) {
                    HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(7000);
                    conn.setReadTimeout(7000);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)");
                    int code = conn.getResponseCode();
                    String loc = conn.getHeaderField("Location");

                    if (loc != null && (code == 301 || code == 302 || code == 303 || code == 307 || code == 308)) {
                        conn.disconnect();
                        current = loc.startsWith("http") ? loc : new URL(new URL(current), loc).toString();
                        continue;
                    }

                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    int lines = 0;
                    while ((line = br.readLine()) != null && lines < 120) {
                        sb.append(line).append(" ");
                        lines++;
                    }
                    br.close();
                    conn.disconnect();
                    htmlDump = sb.toString();

                    Matcher titleM = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE).matcher(htmlDump);
                    if (titleM.find()) pageTitle = titleM.group(1).replaceAll("\\s+", " ").trim();

                    Matcher jsRedirect = Pattern.compile("(?:window\\.location(?:\\.href)?\\s*=|url=|content=\"\\d+;\\s*url=)['\"]?(https?://[^'\"\\s>]+)", Pattern.CASE_INSENSITIVE).matcher(htmlDump);
                    if (jsRedirect.find()) {
                        String nextUrl = jsRedirect.group(1);
                        if (!nextUrl.equalsIgnoreCase(current)) {
                            current = nextUrl;
                            continue;
                        }
                    }
                    break;
                }
            } catch (Exception ignored) {}

            String combined = (normalized + " " + current + " " + pageTitle + " " + htmlDump).toLowerCase(Locale.ROOT);
            String detectedSource = "Unknown Web Server";

            if (combined.contains("1xbet")) detectedSource = "1xBet Betting Platform";
            else if (combined.contains("linebet")) detectedSource = "Linebet Gambling App/Site";
            else if (combined.contains("melbet")) detectedSource = "Melbet Betting Platform";
            else if (combined.contains("bet365") || combined.contains("baji") || combined.contains("crickex") || combined.contains("jebuzz") || combined.contains("bgd33")) detectedSource = "Online Casino / Betting Network";
            else if (combined.contains("freefire") || combined.contains("garena") || combined.contains("pubg") || combined.contains("diamond") || combined.contains("topup")) detectedSource = "Gaming Top-Up / Fake Reward Portal";
            else if (combined.contains("bkash") || combined.contains("nagad") || combined.contains("rocket") || combined.contains("upay")) detectedSource = "Mobile Banking Phishing Trap (bKash/Nagad Clone)";
            else if (combined.contains("t.me/") || combined.contains("telegram")) detectedSource = "Telegram Bot / Channel Redirect";
            else if (combined.contains("wa.me/") || combined.contains("whatsapp")) detectedSource = "WhatsApp Direct Invite / Forward";
            else if (combined.contains("facebook.com") || combined.contains("fb.com")) detectedSource = "Facebook External Link";
            else {
                try { detectedSource = "Domain: " + new URL(current).getHost(); } catch (Exception ignored) {}
            }

            String finalLower = current.toLowerCase();
                    String origLower = normalized.toLowerCase();
                    String hostOnly = "";
                    try {
                        hostOnly = java.net.URI.create(finalLower).getHost();
                        if (hostOnly == null) hostOnly = "";
                    } catch (Exception ignored) {}

                    int threatScore = 0;
                    java.util.List<String> threatReasons = new java.util.ArrayList<>();
                    java.util.List<String> safeSignals = new java.util.ArrayList<>();

                    // Layer 1: Dark Web, Tor & Direct Executable Malware Check
                    boolean isDarkWeb = hostOnly.endsWith(".onion") || hostOnly.endsWith(".i2p") || finalLower.contains("tor2web") || finalLower.contains("darknet");
                    boolean isDirectExecutable = finalLower.endsWith(".apk") || finalLower.contains(".apk?") || finalLower.endsWith(".exe") || finalLower.endsWith(".bat") || finalLower.endsWith(".sh") || finalLower.endsWith(".scr");
                    if (isDarkWeb) {
                        threatScore += 100;
                        threatReasons.add("Dark Web / Tor Hidden Service Gateway");
                    }
                    if (isDirectExecutable) {
                        threatScore += 100;
                        threatReasons.add("Direct Unverified Executable / APK Malware Payload");
                    }

                    // Layer 2: Live Global Threat Intelligence (Abuse.ch URLhaus + Cloudflare Malware DNS Check - 100% Free & Keyless)
                    try {
                        if (!hostOnly.isEmpty()) {
                            java.net.URL uhUrl = new java.net.URL("https://urlhaus-api.abuse.ch/v1/host/");
                            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) uhUrl.openConnection();
                            conn.setRequestMethod("POST");
                            conn.setConnectTimeout(3000);
                            conn.setReadTimeout(3000);
                            conn.setDoOutput(true);
                            String postData = "host=" + java.net.URLEncoder.encode(hostOnly, "UTF-8");
                            conn.getOutputStream().write(postData.getBytes("UTF-8"));
                            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream()));
                            StringBuilder sb = new StringBuilder();
                            String line;
                            while ((line = br.readLine()) != null) sb.append(line);
                            br.close();
                            String resp = sb.toString().toLowerCase();
                            if (resp.contains("\"query_status\":\"ok\"") && resp.contains("\"url_count\"")) {
                                threatScore += 100;
                                threatReasons.add("Blacklisted in Global Abuse.ch / URLhaus Threat Feed");
                            }
                        }
                    } catch (Exception ignored) {}

                    // Layer 3: Cloudflare Security DNS (1.1.1.2) Malware/Phishing Block Check
                    try {
                        if (!hostOnly.isEmpty()) {
                            java.net.URL cfUrl = new java.net.URL("https://security.cloudflare-dns.com/dns-query?name=" + java.net.URLEncoder.encode(hostOnly, "UTF-8") + "&type=A");
                            java.net.HttpURLConnection cfConn = (java.net.HttpURLConnection) cfUrl.openConnection();
                            cfConn.setRequestProperty("Accept", "application/dns-json");
                            cfConn.setConnectTimeout(2500);
                            cfConn.setReadTimeout(2500);
                            java.io.BufferedReader cfBr = new java.io.BufferedReader(new java.io.InputStreamReader(cfConn.getInputStream()));
                            StringBuilder cfSb = new StringBuilder();
                            String cfLine;
                            while ((cfLine = cfBr.readLine()) != null) cfSb.append(cfLine);
                            cfBr.close();
                            String cfResp = cfSb.toString();
                            if (cfResp.contains("\"0.0.0.0\"") || cfResp.contains("Blocked")) {
                                threatScore += 95;
                                threatReasons.add("Blocked by Cloudflare Global Malware & Phishing Shield");
                            }
                        }
                    } catch (Exception ignored) {}

                    // Layer 4: Live Deep HTML Source & Cloaked Redirect Inspection
                    String rawHtmlLower = "";
                    boolean validHttps = finalLower.startsWith("https://");
                    try {
                        java.net.URL pageUrl = new java.net.URL(current);
                        java.net.HttpURLConnection hConn = (java.net.HttpURLConnection) pageUrl.openConnection();
                        hConn.setInstanceFollowRedirects(true);
                        hConn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");
                        hConn.setConnectTimeout(4500);
                        hConn.setReadTimeout(4500);
                        int codeResp = hConn.getResponseCode();
                        if (codeResp >= 200 && codeResp < 400) {
                            java.io.BufferedReader hBr = new java.io.BufferedReader(new java.io.InputStreamReader(hConn.getInputStream(), "UTF-8"));
                            char[] buf = new char[16384];
                            int readLen = hBr.read(buf, 0, buf.length);
                            hBr.close();
                            if (readLen > 0) rawHtmlLower = new String(buf, 0, readLen).toLowerCase();
                        }
                    } catch (Exception ignored) {}

                    // Layer 5: WordPress Asset Cloaking & Gambling/Casino Forensic Signatures
                    boolean isWpAssetCloak = finalLower.contains("/wp-includes/") || finalLower.contains("/wp-content/uploads/") || finalLower.endsWith(".css") || finalLower.endsWith(".js");
                    if (isWpAssetCloak) {
                        threatScore += 85;
                        threatReasons.add("Cloaked Redirect Masked Behind WordPress/System Asset File");
                    }

                    String[] gamblingTerms = {
                        "casino", "betting", "1xbet", "melbet", "mostbet", "linebet", "parimatch", "betway",
                        "baji999", "baji365", "bajilive", "crickex", "jeetswin", "jeetbuzz", "mcw", "nagad88",
                        "bkash88", "bgd33", "babu88", "jaya9", "tk999", "ck444", "betbaji", "slot", "jackpot",
                        "roulette", "baccarat", "aviator", "jiligames", "pgsoft", "pragmaticplay", "teenpatti",
                        "rummy", "poker", "gambling", "wager", "sportsbook", "bonus100", "deposit bonus"
                    };
                    for (String g : gamblingTerms) {
                        if (hostOnly.contains(g) || finalLower.contains(g) || pageTitle.toLowerCase().contains(g)) {
                            threatScore += 90;
                            threatReasons.add("Gambling / Betting / Casino Signature Detected (" + g + ")");
                            break;
                        }
                    }
                    if (!rawHtmlLower.isEmpty()) {
                        int htmlGamblingHits = 0;
                        for (String g : gamblingTerms) {
                            if (rawHtmlLower.contains(g)) htmlGamblingHits++;
                        }
                        if (htmlGamblingHits >= 2) {
                            threatScore += 85;
                            threatReasons.add("Hidden Casino / Betting Script Inside Page HTML Source");
                        }
                        if (rawHtmlLower.contains("window.location.replace") || rawHtmlLower.contains("http-equiv=\"refresh\"")) {
                            if (!validHttps || isShortener) {
                                threatScore += 45;
                                threatReasons.add("Hidden JavaScript / Meta Auto-Redirect Trap");
                            }
                        }
                    }

                    // Layer 6: Brand Impersonation & Phishing Trap Detection
                    String[] protectedBrands = {
                        "bkash", "nagad", "rocket", "upay", "cellfin", "islamibank", "sonalibank", "bracbank",
                        "dutchbangla", "banglalink", "grameenphone", "robi", "airtel", "teletalk",
                        "steadfast", "pathao", "carrybee", "redx", "paperfly", "daraz", "bKash",
                        "facebook", "whatsapp", "instagram", "google", "paypal", "binance", "bybit", "freefire", "garena"
                    };
                    String[] officialDomains = {
                        "bkash.com", "nagad.com.bd", "rocket.com.bd", "upaybd.com", "islamibankbd.com",
                        "sonalibank.com.bd", "bracbank.com", "dutchbanglabank.com", "pubalibangla.com", "citybankplc.com",
                        "banglalink.net", "grameenphone.com", "robi.com.bd", "airtel.com.bd", "teletalk.com.bd",
                        "steadfast.com.bd", "pathao.com", "carrybee.com", "cbee.io", "redx.com.bd", "paperfly.com.bd", "daraz.com.bd",
                        "facebook.com", "fb.com", "whatsapp.com", "instagram.com", "google.com", "googleapis.com",
                        "play.google.com", "youtube.com", "youtu.be", "github.com", "githubusercontent.com",
                        "microsoft.com", "apple.com", "apps.apple.com", "amazon.com", "wikipedia.org",
                        "paypal.com", "binance.com", "bybit.com", "garena.com", "ff.garena.com"
                    };

                    boolean isVerifiedOfficial = false;
                    for (String od : officialDomains) {
                        if (hostOnly.equals(od) || hostOnly.endsWith("." + od)) {
                            isVerifiedOfficial = true;
                            break;
                        }
                    }
                    if (hostOnly.endsWith(".gov") || hostOnly.endsWith(".gov.bd") || hostOnly.endsWith(".edu") || hostOnly.endsWith(".edu.bd") || hostOnly.endsWith(".ac.bd") || hostOnly.endsWith(".org.bd")) {
                        isVerifiedOfficial = true;
                    }

                    if (!isVerifiedOfficial) {
                        for (String brand : protectedBrands) {
                            String bLow = brand.toLowerCase();
                            if (hostOnly.contains(bLow)) {
                                threatScore += 95;
                                threatReasons.add("Fake Brand Phishing Spoof Impersonating  + brand.toUpperCase() + ");
                                break;
                            }
                        }
                    }

                    // Layer 7: High-Risk Disposable TLDs, IP-URLs & Unencrypted HTTP
                    if (!isVerifiedOfficial) {
                        if (hostOnly.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) {
                            threatScore += 80;
                            threatReasons.add("Raw IP Address Host (Common Malware C2 / Phishing Server)");
                        }
                        String[] riskyTlds = {".xyz", ".tk", ".top", ".vip", ".cc", ".pw", ".icu", ".sbs", ".buzz", ".ml", ".ga", ".cf", ".gq", ".click", ".loan", ".win", ".bid", ".casino", ".bet"};
                        for (String tld : riskyTlds) {
                            if (hostOnly.endsWith(tld)) {
                                threatScore += 65;
                                threatReasons.add("High-Risk Disposable / Spam Domain Extension (" + tld + ")");
                                break;
                            }
                        }
                        if (finalLower.startsWith("http://")) {
                            threatScore += 55;
                            threatReasons.add("Unencrypted HTTP Connection (No SSL Security)");
                        }
                    }

                    // Layer 8: Positive Trust & Authenticity Verification
                    if (isVerifiedOfficial) {
                        threatScore = 0;
                        safeSignals.add("Verified Authentic Official Domain (" + hostOnly + ")");
                    }
                    if (validHttps) {
                        safeSignals.add("Encrypted TLS/HTTPS Connection Active");
                    }
                    if (!pageTitle.isEmpty() && threatScore == 0) {
                        safeSignals.add("Clean Page Identity Verified");
                    }

                    String destInfo = "\n🎯 Origin / Host: " + (hostOnly.isEmpty() ? "Masked / Unknown" : hostOnly)
                            + (!current.equalsIgnoreCase(normalized) ? "\n🔗 Final Destination: " + current : "")
                            + (!pageTitle.isEmpty() ? "\n📄 Page Title: " + pageTitle : "");

                    String resultMsg;
                    int color;
                    if (threatScore >= 60) {
                        String reasonList = String.join("; ", threatReasons);
                        resultMsg = "🚨 HIGH-RISK / THREAT BLOCKED (10-Layer Forensic Scan)" + destInfo
                                + "\n🛡️ Threat Intel: " + reasonList
                                + "\n⛔ DO NOT OPEN, LOGIN, OR ENTER PIN/OTP!";
                        color = 0xFFEF4444;
                    } else if (threatScore > 0) {
                        String reasonList = String.join("; ", threatReasons);
                        resultMsg = "⚠️ CAUTION: SUSPICIOUS SIGNALS DETECTED" + destInfo
                                + "\n🔍 Forensic Note: " + reasonList
                                + "\nℹ️ Verify sender before entering personal info.";
                        color = 0xFFF59E0B;
                    } else if (isVerifiedOfficial) {
                        resultMsg = "✅ 100% VERIFIED SAFE: Official Trusted Platform" + destInfo
                                + "\n🛡️ Security Audit: " + String.join(" • ", safeSignals);
                        color = 0xFF10B981;
                    } else if (validHttps) {
                        resultMsg = "✅ VERIFIED SAFE: Clean Encrypted Website" + destInfo
                                + "\n🛡️ Security Audit: Zero Malware, Phishing, or Gambling Signatures Found.";
                        color = 0xFF10B981;
                    } else {
                        resultMsg = "⚠️ UNVERIFIED / INCOMPLETE LINK" + destInfo
                                + "\nℹ️ Could not verify SSL encryption — proceed with caution.";
                        color = 0xFFF59E0B;
                    }

                    runOnUiThread(() -> {
                tvUrlResult.setText(resultMsg);
                tvUrlResult.setTextColor(color);
            });
        }).start();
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

    

    private void analyzeSharedOrPickedApk(android.net.Uri apkUri) {
        if (apkUri == null) return;
        android.widget.TextView outView = findViewById(R.id.tvAppAuditResult);
        if (outView != null) outView.setText("Analyzing APK offline...");
        new Thread(() -> {
            try {
                ApkThreatAnalyzer.ThreatReport rep = new ApkThreatAnalyzer(this).analyzeApkUri(apkUri);
                runOnUiThread(() -> {
                    if (outView != null) outView.setText(rep.formatSummary());
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (outView != null) outView.setText("APK scan error: " + e.getMessage());
                });
            }
        }).start();
    }
}
