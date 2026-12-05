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

        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        boolean isPhoneLocked = km != null && km.isKeyguardLocked();
        if (!isPhoneLocked) return;

        String pkg = event.getPackageName() != null ? event.getPackageName().toString().toLowerCase() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString().toLowerCase() : "";
        String text = event.getText() != null ? event.getText().toString().toLowerCase() : "";

        boolean isPowerOrSystemMenu = cls.contains("globalactions")
                || cls.contains("shutdown")
                || text.contains("power off")
                || text.contains("restart")
                || text.contains("reboot")
                || text.contains("emergency")
                || (pkg.contains("systemui") && (cls.contains("dialog") || cls.contains("panel") || cls.contains("statusbar")));

        if (!isPowerOrSystemMenu) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                if (!root.findAccessibilityNodeInfosByText("Power off").isEmpty()
                        || !root.findAccessibilityNodeInfosByText("Restart").isEmpty()
                        || !root.findAccessibilityNodeInfosByText("Shut down").isEmpty()) {
                    isPowerOrSystemMenu = true;
                }
            }
        }

        if (isPowerOrSystemMenu) {
            long now = System.currentTimeMillis();
            if (now - lastActionTime > 400) {
                lastActionTime = now;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
                }
                performGlobalAction(GLOBAL_ACTION_BACK);
                performGlobalAction(GLOBAL_ACTION_HOME);

                Intent alarmIntent = new Intent(this, SecurityGuardService.class);
                alarmIntent.setAction("ENABLE_POCKET");
                startService(alarmIntent);
            }
        }
    }

    @Override
    public void onInterrupt() {}
}
