package com.example.joywalk;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    private EditText lat, lon, speed;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 96, 48, 48);
        lat = field(root, "Широта", "43.238949");
        lon = field(root, "Долгота", "76.889709");
        speed = field(root, "Скорость, км/ч", "5");
        button(root, "1. Разрешения", v -> {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    "android.permission.POST_NOTIFICATIONS"}, 1);
            if (!Settings.canDrawOverlays(this))
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
        });
        button(root, "2. Для разработчиков", v ->
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        button(root, "3. Старт", v -> start());
        button(root, "Стоп", v -> stopService(new Intent(this, WalkService.class)));
        setContentView(root);
    }

    private void start() {
        if (!Settings.canDrawOverlays(this)
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            toast("Сначала дайте разрешения (кнопка 1)");
            return;
        }
        try {
            double a = num(lat), o = num(lon), s = num(speed);
            if (Math.abs(a) > 85 || Math.abs(o) > 180 || s <= 0) throw new NumberFormatException();
            startForegroundService(new Intent(this, WalkService.class)
                    .putExtra("lat", a).putExtra("lon", o).putExtra("speed", s));
        } catch (NumberFormatException e) {
            toast("Проверьте координаты и скорость");
        }
    }

    private double num(EditText e) { return Double.parseDouble(e.getText().toString().trim().replace(',', '.')); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private EditText field(LinearLayout root, String label, String value) {
        TextView t = new TextView(this);
        t.setText(label);
        root.addView(t);
        EditText e = new EditText(this);
        e.setText(value);
        root.addView(e);
        return e;
    }

    private void button(LinearLayout root, String text, View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setOnClickListener(l);
        root.addView(btn);
    }
}
