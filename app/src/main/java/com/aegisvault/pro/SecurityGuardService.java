package com.aegisvault.pro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;

public class SecurityGuardService extends Service implements SensorEventListener {
    public static boolean isPocketActive = false;
    public static boolean isChargerActive = false;
    public static boolean isAlarmRinging = false;
    public static String lastHardwareAlert = "No unauthorized Camera/Mic triggers detected.";

    private SensorManager sensorManager;
    private Sensor proximitySensor;
    private Sensor accelerometer;
    private boolean wasCovered = false;
    private Ringtone sirenRingtone;
    private Handler handler = new Handler(Looper.getMainLooper());
    private CameraManager cameraManager;
    private CameraManager.AvailabilityCallback camCallback;

    private final BroadcastReceiver powerReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isChargerActive && Intent.ACTION_POWER_DISCONNECTED.equals(intent.getAction())) {
                triggerSiren("CHARGER UNPLUGGED ALERT!");
            }
        }
    };

    private final Runnable volumeLockTask = new Runnable() {
        @Override
        public void run() {
            if (isAlarmRinging) {
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                    am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0);
                }
                if (sirenRingtone != null && !sirenRingtone.isPlaying()) {
                    sirenRingtone.play();
                }
                handler.postDelayed(this, 400);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundNotification();
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        registerReceiver(powerReceiver, new IntentFilter(Intent.ACTION_POWER_DISCONNECTED));
        setupCameraWatchdog();
    }

    private void setupCameraWatchdog() {
        try {
            cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (cameraManager != null) {
                camCallback = new CameraManager.AvailabilityCallback() {
                    @Override
                    public void onCameraUnavailable(String cameraId) {
                        lastHardwareAlert = "ALERT: Camera ID " + cameraId + " accessed in background!";
                        handler.post(() -> Toast.makeText(getApplicationContext(),
                                "⚠️ AegisVault: Camera Hardware Activated!", Toast.LENGTH_LONG).show());
                    }
                };
                cameraManager.registerAvailabilityCallback(camCallback, handler);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case "ENABLE_POCKET":
                    isPocketActive = true;
                    wasCovered = false;
                    if (proximitySensor != null)
                        sensorManager.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL);
                    if (accelerometer != null)
                        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL);
                    break;
                case "ENABLE_CHARGER":
                    isChargerActive = true;
                    break;
                case "STOP_ALL":
                    stopSirenAndGuards();
                    break;
            }
        }
        return START_STICKY;
    }

    public void triggerSiren(String reason) {
        if (isAlarmRinging) return;
        isAlarmRinging = true;
        handler.post(() -> Toast.makeText(getApplicationContext(), "🚨 " + reason, Toast.LENGTH_LONG).show());
        try {
            Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (alarmUri == null) alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            sirenRingtone = RingtoneManager.getRingtone(getApplicationContext(), alarmUri);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                sirenRingtone.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
            }
            sirenRingtone.play();
            handler.post(volumeLockTask);
        } catch (Exception ignored) {}
    }

    public void stopSirenAndGuards() {
        isAlarmRinging = false;
        isPocketActive = false;
        isChargerActive = false;
        wasCovered = false;
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (sirenRingtone != null && sirenRingtone.isPlaying()) sirenRingtone.stop();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!isPocketActive) return;
        if (event.sensor.getType() == Sensor.TYPE_PROXIMITY) {
            float dist = event.values[0];
            if (dist < event.sensor.getMaximumRange()) {
                wasCovered = true;
            } else if (wasCovered) {
                triggerSiren("POCKET REMOVAL DETECTED!");
            }
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER && wasCovered) {
            float x = event.values[0], y = event.values[1], z = event.values[2];
            double g = Math.sqrt(x * x + y * y + z * z);
            if (g > 18.0) {
                triggerSiren("SUDDEN SNATCH MOVEMENT DETECTED!");
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void startForegroundNotification() {
        String chId = "aegis_guard_channel";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(chId, "AegisVault Active Shield", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
        Notification notif = new Notification.Builder(this, chId)
                .setContentTitle("AegisVault Pro Shield Active")
                .setContentText("Hardware Anti-Theft & Spyware Watchdog Running")
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .build();
        startForeground(101, notif);
    }

    @Override
    public void onDestroy() {
        stopSirenAndGuards();
        try { unregisterReceiver(powerReceiver); } catch (Exception ignored) {}
        if (cameraManager != null && camCallback != null) cameraManager.unregisterAvailabilityCallback(camCallback);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
