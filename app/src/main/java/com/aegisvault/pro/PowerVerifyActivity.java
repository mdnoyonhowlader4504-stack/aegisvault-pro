package com.aegisvault.pro;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import java.util.concurrent.Executor;

public class PowerVerifyActivity extends AppCompatActivity {
    public static volatile boolean isShowing = false;
    private LinearLayout fallbackPinBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        isShowing = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#050A18"));
        root.setPadding(64, 64, 64, 64);

        TextView title = new TextView(this);
        title.setText("🛡️ POWER-OFF VERIFICATION");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(20f);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);

        TextView sub = new TextView(this);
        sub.setText("\nVerify Fingerprint or Phone Lock Password to shut down or restart.\n");
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(14f);
        sub.setGravity(Gravity.CENTER);

        Button btnRetryBio = new Button(this);
        btnRetryBio.setText("VERIFY FINGERPRINT / DEVICE LOCK");
        btnRetryBio.setBackgroundColor(Color.parseColor("#10B981"));
        btnRetryBio.setTextColor(Color.WHITE);
        btnRetryBio.setTypeface(null, Typeface.BOLD);

        Button btnCancel = new Button(this);
        btnCancel.setText("CANCEL (RETURN TO PHONE)");
        btnCancel.setBackgroundColor(Color.parseColor("#1E293B"));
        btnCancel.setTextColor(Color.parseColor("#94A3B8"));

        fallbackPinBox = new LinearLayout(this);
        fallbackPinBox.setOrientation(LinearLayout.VERTICAL);
        fallbackPinBox.setVisibility(View.GONE);
        fallbackPinBox.setPadding(0, 24, 0, 24);

        EditText etPin = new EditText(this);
        etPin.setHint("Enter App Master PIN");
        etPin.setHintTextColor(Color.parseColor("#64748B"));
        etPin.setTextColor(Color.WHITE);
        etPin.setBackgroundColor(Color.parseColor("#1E293B"));
        etPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin.setPadding(36, 28, 36, 28);

        Button btnVerifyPin = new Button(this);
        btnVerifyPin.setText("UNLOCK WITH APP PIN");
        btnVerifyPin.setBackgroundColor(Color.parseColor("#00E5FF"));
        btnVerifyPin.setTextColor(Color.parseColor("#050A18"));
        btnVerifyPin.setTypeface(null, Typeface.BOLD);

        fallbackPinBox.addView(etPin);
        fallbackPinBox.addView(btnVerifyPin);

        root.addView(title);
        root.addView(sub);
        root.addView(btnRetryBio);
        root.addView(fallbackPinBox);
        root.addView(btnCancel);
        setContentView(root);

        btnRetryBio.setOnClickListener(v -> launchSystemAuth());
        btnCancel.setOnClickListener(v -> {
            isShowing = false;
            finish();
        });

        btnVerifyPin.setOnClickListener(v -> {
            if (SecurityCryptoVault.verifyPin(this, etPin.getText().toString().trim())) {
                grantTemporaryShutdown();
            } else {
                Toast.makeText(this, "Incorrect App PIN!", Toast.LENGTH_SHORT).show();
            }
        });

        launchSystemAuth();
    }

    private void launchSystemAuth() {
        BiometricManager bm = BiometricManager.from(this);
        int authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
                | BiometricManager.Authenticators.BIOMETRIC_WEAK
                | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

        if (bm.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            fallbackPinBox.setVisibility(View.VISIBLE);
            return;
        }

        Executor executor = ContextCompat.getMainExecutor(this);
        BiometricPrompt bp = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                grantTemporaryShutdown();
            }

            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                fallbackPinBox.setVisibility(View.VISIBLE);
            }
        });

        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("AegisVault Power Guard")
                .setSubtitle("Scan Fingerprint or enter Phone Password")
                .setAllowedAuthenticators(authenticators)
                .build();
        try {
            bp.authenticate(info);
        } catch (Exception e) {
            fallbackPinBox.setVisibility(View.VISIBLE);
        }
    }

    private void grantTemporaryShutdown() {
        SecurityCryptoVault.powerBypassUntil = System.currentTimeMillis() + 15000;
        isShowing = false;
        Toast.makeText(this, "Verified! Power Menu unlocked for 15s.", Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        isShowing = false;
        super.onDestroy();
    }
}
