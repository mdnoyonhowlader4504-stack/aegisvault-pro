package com.aegisvault.pro;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class FakeShutdownActivity extends AppCompatActivity {
    private int tapCount = 0;
    private long lastTapTime = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_fake_shutdown);

        LinearLayout layoutShuttingDown = findViewById(R.id.layoutShuttingDown);
        LinearLayout layoutUnlockTrap = findViewById(R.id.layoutUnlockTrap);
        EditText etStealthPin = findViewById(R.id.etStealthPin);
        Button btnExitStealth = findViewById(R.id.btnExitStealth);

        new Handler().postDelayed(() -> {
            layoutShuttingDown.setVisibility(View.GONE);
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.screenBrightness = 0.01f;
            getWindow().setAttributes(params);
        }, 2500);

        findViewById(R.id.rootFakeShutdown).setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastTapTime < 700) {
                tapCount++;
            } else {
                tapCount = 1;
            }
            lastTapTime = now;

            if (tapCount >= 5) {
                WindowManager.LayoutParams params = getWindow().getAttributes();
                params.screenBrightness = 0.8f;
                getWindow().setAttributes(params);
                layoutUnlockTrap.setVisibility(View.VISIBLE);
            }
        });

        btnExitStealth.setOnClickListener(v -> {
            SharedPreferences prefs = getSharedPreferences("AegisPrefs", MODE_PRIVATE);
            String savedPin = prefs.getString("MASTER_PIN", "1234");
            if (etStealthPin.getText().toString().equals(savedPin)) {
                finish();
            } else {
                Toast.makeText(this, "Invalid Security PIN!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onBackPressed() {}
}
