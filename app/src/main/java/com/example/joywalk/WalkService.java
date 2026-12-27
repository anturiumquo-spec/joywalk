package com.example.joywalk;

import android.app.*;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.location.Location;
import android.location.LocationManager;
import android.os.*;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Toast;

public class WalkService extends Service {
    private static final String[] PROVIDERS = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private WindowManager wm;
    private JoystickView joystick;
    private double lat, lon, speed;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            double v = speed / 3.6 * Math.hypot(joystick.x, joystick.y);
            double step = speed / 3.6 * 0.5; // интервал 0.5 с
            lat += joystick.y * step / 111320.0;
            lon += joystick.x * step / (111320.0 * Math.cos(Math.toRadians(lat)));
            float bearing = (float) ((Math.toDegrees(Math.atan2(joystick.x, joystick.y)) + 360) % 360);
            for (String p : PROVIDERS) {
                Location l = new Location(p);
                l.setLatitude(lat);
                l.setLongitude(lon);
                l.setAccuracy(3f);
                l.setSpeed((float) v);
                l.setBearing(bearing);
                l.setTime(System.currentTimeMillis());
                l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
                try { lm.setTestProviderLocation(p, l); }
                catch (SecurityException | IllegalArgumentException e) { fail(); return; }
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i == null) { stopSelf(); return START_NOT_STICKY; }
        lat = i.getDoubleExtra("lat", 0);
        lon = i.getDoubleExtra("lon", 0);
        speed = i.getDoubleExtra("speed", 5);

        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("walk", "JoyWalk", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "walk")
                .setContentTitle("JoyWalk: тестовая геолокация включена")
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build());

        lm = getSystemService(LocationManager.class);
        try {
            for (String p : PROVIDERS) {
                lm.addTestProvider(p, false, false, false, false, true, true, true, 1, 1);
                lm.setTestProviderEnabled(p, true);
            }
        } catch (SecurityException e) { fail(); return START_NOT_STICKY; }

        if (joystick == null) showJoystick();
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_NOT_STICKY;
    }

    private void showJoystick() {
        wm = getSystemService(WindowManager.class);
        joystick = new JoystickView(this);
        int size = (int) (160 * getResources().getDisplayMetrics().density);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.x = 40;
        lp.y = 200;
        wm.addView(joystick, lp);
    }

    private void fail() {
        Toast.makeText(this, "Выберите JoyWalk как приложение для фиктивных местоположений", Toast.LENGTH_LONG).show();
        stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        if (joystick != null) wm.removeView(joystick);
        if (lm != null) for (String p : PROVIDERS) {
            try { lm.removeTestProvider(p); } catch (SecurityException | IllegalArgumentException ignored) { }
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
