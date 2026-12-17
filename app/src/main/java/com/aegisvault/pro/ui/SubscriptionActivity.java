package com.aegisvault.pro.ui;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.aegisvault.pro.R;
import com.aegisvault.pro.security.LicenseGuard;

public class SubscriptionActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_subscription);

        findViewById(R.id.btnCopyBkash).setOnClickListener(v -> copy("bKash", "01909662166"));
        findViewById(R.id.btnCopyNagad).setOnClickListener(v -> copy("Nagad", "01908951470"));
        findViewById(R.id.btnCopyRocket).setOnClickListener(v -> copy("Rocket", "01908951470"));

        RadioGroup rg = findViewById(R.id.rgPlans);
        RadioButton rb1 = findViewById(R.id.rb1Month);
        RadioButton rb6 = findViewById(R.id.rb6Month);
        RadioButton rb12 = findViewById(R.id.rb1Year);

        rg.setOnCheckedChangeListener((group, checkedId) -> {
            rb1.setBackgroundResource(checkedId == R.id.rb1Month ? R.drawable.bg_plan_selected : R.drawable.bg_plan_default);
            rb6.setBackgroundResource(checkedId == R.id.rb6Month ? R.drawable.bg_plan_selected : R.drawable.bg_plan_default);
            rb12.setBackgroundResource(checkedId == R.id.rb1Year ? R.drawable.bg_plan_selected : R.drawable.bg_plan_default);
        });

        EditText etS = findViewById(R.id.etSenderNumber);
        EditText etT = findViewById(R.id.etTrxId);
        TextView tv = findViewById(R.id.tvPaymentStatus);

        findViewById(R.id.btnVerifyPayment).setOnClickListener(v -> {
            String s = etS.getText().toString().trim();
            String t = etT.getText().toString().trim().toUpperCase();
            if (s.length() < 11 || t.length() < 6) {
                Toast.makeText(this, "সঠিক নম্বর ও TrxID দিন", Toast.LENGTH_SHORT).show();
                return;
            }
            String p = rb1.isChecked() ? "1M_69" : (rb6.isChecked() ? "6M_249" : "1Y_449");
            String d = LicenseGuard.getDeviceFingerprint(this).substring(0, 12);
            tv.setTextColor(0xFFF59E0B);
            tv.setText("⏳ PENDING VERIFICATION\nPlan: " + p + " | TrxID: " + t + "\nDevice ID: " + d);
            Toast.makeText(this, "রিকোয়েস্ট জমা হয়েছে (যাচাই চলছে)", Toast.LENGTH_SHORT).show();
        });
    }

    private void copy(String label, String number) {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(ClipData.newPlainText(label, number));
        Toast.makeText(this, label + " নম্বর কপি হয়েছে: " + number, Toast.LENGTH_SHORT).show();
    }
}
