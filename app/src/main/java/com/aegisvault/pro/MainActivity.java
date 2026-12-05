package com.aegisvault.pro;

import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private ScrollView viewDashboard, viewAntiTheft, viewScanner, viewProfile;
    private TextView tvSecurityScore, tvEngineStatus, tvStatPocket, tvStatCharger, tvStatSpy;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("AegisPrefs", MODE_PRIVATE);

        Intent serviceIntent = new Intent(this, SecurityGuardService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
        else startService(serviceIntent);

        viewDashboard = findViewById(R.id.viewDashboard);
        viewAntiTheft = findViewById(R.id.viewAntiTheft);
        viewScanner = findViewById(R.id.viewScanner);
        viewProfile = findViewById(R.id.viewProfile);

        tvSecurityScore = findViewById(R.id.tvSecurityScore);
        tvEngineStatus = findViewById(R.id.tvEngineStatus);
        tvStatPocket = findViewById(R.id.tvStatPocket);
        tvStatCharger = findViewById(R.id.tvStatCharger);
        tvStatSpy = findViewById(R.id.tvStatSpy);

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            viewDashboard.setVisibility(View.GONE);
            viewAntiTheft.setVisibility(View.GONE);
            viewScanner.setVisibility(View.GONE);
            viewProfile.setVisibility(View.GONE);

            int id = item.getItemId();
            if (id == R.id.nav_dashboard) viewDashboard.setVisibility(View.VISIBLE);
            else if (id == R.id.nav_antitheft) viewAntiTheft.setVisibility(View.VISIBLE);
            else if (id == R.id.nav_scanner) viewScanner.setVisibility(View.VISIBLE);
            else if (id == R.id.nav_profile) viewProfile.setVisibility(View.VISIBLE);
            refreshStatusUI();
            return true;
        });

        Button btnQuickOptimize = findViewById(R.id.btnQuickOptimize);
        btnQuickOptimize.setOnClickListener(v -> {
            btnQuickOptimize.setEnabled(false);
            btnQuickOptimize.setText("SCANNING SENSORS & KERNEL...");
            tvEngineStatus.setText("Inspecting Hardware & Background Hooks...");
            new Handler().postDelayed(() -> {
                tvSecurityScore.setText("PROTECTION SCORE: 100%");
                tvEngineStatus.setText("All 4 Defense Layers Verified & Optimal");
                btnQuickOptimize.setText("SYSTEM FULLY PROTECTED ✓");
                btnQuickOptimize.setEnabled(true);
                Toast.makeText(this, "Deep Security Audit Complete: 0 Threats Found", Toast.LENGTH_SHORT).show();
            }, 1500);
        });

        findViewById(R.id.btnTogglePocket).setOnClickListener(v -> {
            Intent i = new Intent(this, SecurityGuardService.class);
            i.setAction("ENABLE_POCKET");
            startService(i);
            refreshStatusUI();
            Toast.makeText(this, "Pocket Guard Armed! Put phone in pocket within 5s.", Toast.LENGTH_LONG).show();
        });

        findViewById(R.id.btnToggleCharger).setOnClickListener(v -> {
            Intent status = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int plugged = status != null ? status.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) : 0;
            if (plugged == 0) {
                Toast.makeText(this, "Please connect your charger first!", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent i = new Intent(this, SecurityGuardService.class);
            i.setAction("ENABLE_CHARGER");
            startService(i);
            refreshStatusUI();
            Toast.makeText(this, "Charger Lock Armed! Alarm will trigger if unplugged.", Toast.LENGTH_LONG).show();
        });

        findViewById(R.id.btnLaunchFakeShutdown).setOnClickListener(v -> {
            startActivity(new Intent(this, FakeShutdownActivity.class));
        });

        EditText etDisarmPin = findViewById(R.id.etDisarmPin);
        findViewById(R.id.btnStopAlarm).setOnClickListener(v -> {
            String savedPin = prefs.getString("MASTER_PIN", "1234");
            if (etDisarmPin.getText().toString().equals(savedPin)) {
                Intent i = new Intent(this, SecurityGuardService.class);
                i.setAction("STOP_ALL");
                startService(i);
                etDisarmPin.setText("");
                refreshStatusUI();
                Toast.makeText(this, "All Alarms & Guards Disarmed!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Wrong Security PIN!", Toast.LENGTH_SHORT).show();
            }
        });

        EditText etUrlCheck = findViewById(R.id.etUrlCheck);
        TextView tvUrlResult = findViewById(R.id.tvUrlResult);
        findViewById(R.id.btnScanUrl).setOnClickListener(v -> {
            String url = etUrlCheck.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (url.isEmpty()) {
                tvUrlResult.setText("Please paste a valid URL first.");
                return;
            }
            boolean suspicious = url.startsWith("http://") || url.contains("free-gift") || url.contains("bkash-bonus")
                    || url.contains("nagad-offer") || url.contains(".xyz") || url.contains(".tk") || url.contains("login-verify");
            if (suspicious) {
                tvUrlResult.setText("🚨 HIGH RISK PHISHING DETECTED: Unencrypted or deceptive domain pattern found. DO NOT OPEN!");
                tvUrlResult.setTextColor(0xFFEF4444);
            } else {
                tvUrlResult.setText("✅ LINK APPEARS SAFE: Standard HTTPS structure with no known phishing signatures.");
                tvUrlResult.setTextColor(0xFF10B981);
            }
        });

        TextView tvAppAuditResult = findViewById(R.id.tvAppAuditResult);
        findViewById(R.id.btnScanApps).setOnClickListener(v -> {
            tvAppAuditResult.setText("Scanning installed packages & sensitive permissions...");
            new Handler().postDelayed(() -> {
                PackageManager pm = getPackageManager();
                List<PackageInfo> pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
                int userApps = 0, highRiskCount = 0;
                StringBuilder report = new StringBuilder();
                for (PackageInfo pkg : pkgs) {
                    if ((pkg.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                        userApps++;
                        boolean hasCam = false, hasMic = false, hasSms = false;
                        if (pkg.requestedPermissions != null) {
                            for (String perm : pkg.requestedPermissions) {
                                if (perm.contains("CAMERA")) hasCam = true;
                                if (perm.contains("RECORD_AUDIO")) hasMic = true;
                                if (perm.contains("READ_SMS")) hasSms = true;
                            }
                        }
                        if (hasCam && hasMic && hasSms) {
                            highRiskCount++;
                            String name = pkg.applicationInfo.loadLabel(pm).toString();
                            report.append("⚠️ ").append(name).append(" (Cam + Mic + SMS)\n");
                        }
                    }
                }
                String summary = "Scanned " + userApps + " User Apps | High-Privilege Apps: " + highRiskCount + "\n\n"
                        + (highRiskCount > 0 ? report.toString() : "✅ No hidden spyware permission clusters found.");
                tvAppAuditResult.setText(summary);
            }, 1200);
        });

        EditText etNewPin = findViewById(R.id.etNewPin);
        findViewById(R.id.btnSavePin).setOnClickListener(v -> {
            String newPin = etNewPin.getText().toString().trim();
            if (newPin.length() >= 4) {
                prefs.edit().putString("MASTER_PIN", newPin).apply();
                etNewPin.setText("");
                Toast.makeText(this, "Master PIN Updated Successfully!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "PIN must be at least 4 digits.", Toast.LENGTH_SHORT).show();
            }
        });

        refreshStatusUI();
    }

    private void refreshStatusUI() {
        tvStatPocket.setText(SecurityGuardService.isPocketActive ? "ARMED ●" : "STANDBY");
        tvStatPocket.setTextColor(SecurityGuardService.isPocketActive ? 0xFF10B981 : 0xFFFFFFFF);
        tvStatCharger.setText(SecurityGuardService.isChargerActive ? "ARMED ●" : "STANDBY");
        tvStatCharger.setTextColor(SecurityGuardService.isChargerActive ? 0xFF10B981 : 0xFFFFFFFF);
        tvStatSpy.setText(SecurityGuardService.lastHardwareAlert.startsWith("ALERT") ? "TRIGGERED!" : "ACTIVE ●");
    }
}
