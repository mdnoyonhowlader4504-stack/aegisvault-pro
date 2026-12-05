package com.aegisvault.pro;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class AegisAccessibilityService extends AccessibilityService {
    private long lastActionTime = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!SecurityCryptoVault.isPowerLockEnabled(this)) return;
        if (System.currentTimeMillis() < SecurityCryptoVault.powerBypassUntil) return;

        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        boolean isPhoneLocked = km != null && km.isKeyguardLocked();

        String pkg = event.getPackageName() != null ? event.getPackageName().toString().toLowerCase() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString().toLowerCase() : "";
        String text = event.getText() != null ? event.getText().toString().toLowerCase() : "";

        boolean isPowerMenu = cls.contains("globalactions")
                || cls.contains("shutdown")
                || text.contains("power off")
                || text.contains("restart")
                || text.contains("reboot");

        boolean isLockedShade = isPhoneLocked && (text.contains("emergency")
                || (pkg.contains("systemui") && (cls.contains("dialog") || cls.contains("panel") || cls.contains("statusbar"))));

        if (!isPowerMenu) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                if (!root.findAccessibilityNodeInfosByText("Power off").isEmpty()
                        || !root.findAccessibilityNodeInfosByText("Restart").isEmpty()
                        || !root.findAccessibilityNodeInfosByText("Shut down").isEmpty()) {
                    isPowerMenu = true;
                }
            }
        }

        if (isPowerMenu || isLockedShade) {
            long now = System.currentTimeMillis();
            if (now - lastActionTime > 500) {
                lastActionTime = now;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
                }
                performGlobalAction(GLOBAL_ACTION_BACK);

                if (isPowerMenu) {
                    Intent verifyIntent = new Intent(this, PowerVerifyActivity.class);
                    verifyIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(verifyIntent);
                }
            }
        }
    }

    @Override
    public void onInterrupt() {}
}
