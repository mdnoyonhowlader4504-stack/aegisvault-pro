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
        EditText etS = findViewById(R.id.etSenderNumber), etT = findViewById(R.id.etTrxId);
        TextView tv = findViewById(R.id.tvPaymentStatus);
        RadioButton rb1 = findViewById(R.id.rb1Month), rb6 = findViewById(R.id.rb6Month);
        findViewById(R.id.btnVerifyPayment).setOnClickListener(v -> {
            String s = etS.getText().toString().trim(), t = etT.getText().toString().trim().toUpperCase();
            if (s.length() < 11 || t.length() < 6) {
                Toast.makeText(this, "সঠিক নম্বর ও TrxID দিন", Toast.LENGTH_SHORT).show();
                return;
            }
            String p = rb1.isChecked() ? "1M_69" : (rb6.isChecked() ? "6M_249" : "1Y_449");
            String d = LicenseGuard.getDeviceFingerprint(this).substring(0, 12);
            tv.setText("PENDING: " + p + " | TrxID: " + t + "\nDevice: " + d);
            Toast.makeText(this, "রিকোয়েস্ট জমা হয়েছে", Toast.LENGTH_SHORT).show();
        });
    }
    private void copy(String l, String n) {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(ClipData.newPlainText(l, n));
        Toast.makeText(this, l + " কপি হয়েছে: " + n, Toast.LENGTH_SHORT).show();
    }
}
