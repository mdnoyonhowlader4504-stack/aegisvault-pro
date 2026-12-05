package com.aegisvault.pro;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class AegisDeviceAdminReceiver extends DeviceAdminReceiver {
    @Override
    public void onEnabled(Context context, Intent intent) {
        Toast.makeText(context, "AegisVault Anti-Uninstall Protection Enabled!", Toast.LENGTH_SHORT).show();
    }

    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        return "WARNING: Disabling AegisVault Pro Admin removes Anti-Theft & Uninstall protection!";
    }
}
