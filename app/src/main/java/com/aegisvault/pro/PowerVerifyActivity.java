package com.aegisvault.pro;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import java.util.concurrent.Executor;

public class PowerVerifyActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#050A18"));
        root.setPadding(60, 60, 60, 60);

        TextView title = new TextView(this);
        title.setText("🛑 POWER-OFF SECURITY LOCK");
        title.setTextColor(Color.parseColor("#EF4444"));
        title.setTextSize(20f);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);

        TextView sub = new TextView(this);
        sub.setText("\nBiometric Fingerprint or Master PIN is required before shutting down or restarting this device.\n");
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(14f);
        sub.setGravity(Gravity.CENTER);

        EditText etPin = new EditText(this);
        etPin.setHint("Enter Master PIN");
        etPin.setHintTextColor(Color.parseColor("#64748B"));
        etPin.setTextColor(Color.WHITE);
        etPin.setBackgroundColor(Color.parseColor("#1E293B"));
        etPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin.setPadding(36, 30, 36, 30);

        Button btnVerifyPin = new Button(this);
        btnVerifyPin.setText("VERIFY PIN TO ALLOW POWER-OFF");
        btnVerifyPin.setBackgroundColor(Color.parseColor("#00E5FF"));
        btnVerifyPin.setTextColor(Color.parseColor("#050A18"));
        btnVerifyPin.setTypeface(null, Typeface.BOLD);

        Button btnBio = new Button(this);
        btnBio.setText("SCAN FINGERPRINT");
        btnBio.setBackgroundColor(Color.parseColor("#10B981"));
        btnBio.setTextColor(Color.WHITE);
        btnBio.setTypeface(null, Typeface.BOLD);

        root.addView(title);
        root.addView(sub);
        root.addView(etPin);
        root.addView(btnVerifyPin);
        root.addView(btnBio);
        setContentView(root);

        btnVerifyPin.setOnClickListener(v -> {
            if (SecurityCryptoVault.verifyPin(this, etPin.getText().toString().trim())) {
                grantTemporaryShutdown();
            } else {
                triggerTheftAlarm();
            }
        });

        btnBio.setOnClickListener(v -> showFingerprintPrompt());
        showFingerprintPrompt();
    }

    private void showFingerprintPrompt() {
        Executor executor = ContextCompat.getMainExecutor(this);
        BiometricPrompt bp = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                grantTemporaryShutdown();
            }
        });
        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify Identity to Power Off")
                .setSubtitle("Scan Fingerprint to unlock Power Menu for 15 seconds")
                .setNegativeButtonText("Use Master PIN")
                .build();
        try { bp.authenticate(info); } catch (Exception ignored) {}
    }

    private void grantTemporaryShutdown() {
        SecurityCryptoVault.powerBypassUntil = System.currentTimeMillis() + 15000;
        Toast.makeText(this, "Verified! Power Menu unlocked for 15 seconds.", Toast.LENGTH_LONG).show();
        finish();
    }

    private void triggerTheftAlarm() {
        Toast.makeText(this, "UNAUTHORIZED SHUTDOWN ATTEMPT!", Toast.LENGTH_SHORT).show();
        Intent alarm = new Intent(this, SecurityGuardService.class);
        alarm.setAction("ENABLE_POCKET");
        startService(alarm);
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName cn = new ComponentName(this, AegisDeviceAdminReceiver.class);
            if (dpm != null && dpm.isAdminActive(cn)) dpm.lockNow();
        } catch (Exception ignored) {}
    }

    @Override
    public void onBackPressed() {
        triggerTheftAlarm();
    }
}
