package com.aegisvault.pro;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class AegisAccessibilityService extends AccessibilityService {
    private long lastTriggerTime = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!SecurityCryptoVault.isPowerLockEnabled(this)) return;
        if (System.currentTimeMillis() < SecurityCryptoVault.powerBypassUntil) return;
        if (PowerVerifyActivity.isShowing) return;

        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;

        String pkg = event.getPackageName() != null ? event.getPackageName().toString().toLowerCase() : "";
        String cls = event.getClassName() != null ? event.getClassName().toString().toLowerCase() : "";

        if (pkg.contains("aegisvault") || pkg.contains("launcher") || pkg.contains("inputmethod")) return;

        boolean isSystemPowerDialog = (pkg.equals("android") || pkg.contains("systemui"))
                && (cls.contains("globalactions") || cls.contains("powermenu") || cls.contains("shutdown"));

        if (!isSystemPowerDialog && (pkg.equals("android") || pkg.contains("systemui"))) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                boolean hasPowerOff = !root.findAccessibilityNodeInfosByText("Power off").isEmpty()
                        || !root.findAccessibilityNodeInfosByText("Shut down").isEmpty();
                boolean hasRestart = !root.findAccessibilityNodeInfosByText("Restart").isEmpty()
                        || !root.findAccessibilityNodeInfosByText("Reboot").isEmpty();
                if (hasPowerOff && hasRestart) {
                    isSystemPowerDialog = true;
                }
            }
        }

        if (isSystemPowerDialog) {
            long now = System.currentTimeMillis();
            if (now - lastTriggerTime > 2000) {
                lastTriggerTime = now;
                performGlobalAction(GLOBAL_ACTION_BACK);

                PowerVerifyActivity.isShowing = true;
                Intent verifyIntent = new Intent(this, PowerVerifyActivity.class);
                verifyIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(verifyIntent);
            }
        }
    }

    @Override
    public void onInterrupt() {}
}
