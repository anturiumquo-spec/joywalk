package com.example.capture;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.herohan.uvcapp.ImageCapture;
import android.hardware.usb.UsbDevice;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;


import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.herohan.uvcapp.VideoCapture;
import com.serenegiant.usb.Size;
import com.serenegiant.widget.AspectRatioSurfaceView;

import java.io.File;

public class MainActivity extends Activity {
    private AspectRatioSurfaceView view;
    private Button record;
    private TextView noSignal, countdown;
    private View lines, tint, ornaments, grid;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int LILAC = 0xFFCDB4F6, LAVENDER = 0xFFE9DDFF, PINK = 0xFFF2B8E0, VOID = 0xFF15111F;
    private ICameraHelper helper;
    private boolean surfaceReady, cameraOpen, surfaceAdded, recording;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        view = new AspectRatioSurfaceView(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.setBackgroundColor(VOID);
        noSignal = label("N O   S I G N A L\n// подключите карту захвата", 22, LILAC);
        noSignal.setGravity(Gravity.CENTER);
        root.addView(noSignal, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        prefs = getSharedPreferences("ui", MODE_PRIVATE);
        tint = new View(this);
        lines = new Scanlines();
        grid = new Grid();
        ornaments = new Ornaments();
        for (View layer : new View[]{tint, lines, grid, ornaments})
            root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        countdown = label("", 64, LAVENDER);
        root.addView(countdown, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        LinearLayout bar = new LinearLayout(this);
        Button photo = button("◉", LAVENDER);
        photo.setOnClickListener(v -> startPhoto());
        record = button("●", LILAC);
        record.setOnClickListener(v -> toggle());
        Button settings = button("⚙", LILAC);
        settings.setOnClickListener(v -> settings());
        for (Button item : new Button[]{photo, record, settings}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.setMargins(dp(8), 0, dp(8), 0);
            bar.addView(item, lp);
        }
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        barLp.bottomMargin = dp(14);
        root.addView(bar, barLp);
        setContentView(root);
        applySettings();

        view.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; attach(); }
            @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { }
            @Override public void surfaceDestroyed(SurfaceHolder h) { detach(); surfaceReady = false; }
        });
        requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }

    @Override protected void onStart() {
        super.onStart();
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open();
        else toast("Нужно разрешение на камеру");
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.MONOSPACE);
        t.setShadowLayer(1, 3, 0, 0x99F2B8E0);
        return t;
    }

    private Button button(String text, int color) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(VOID);
        btn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        btn.setStateListAnimator(null);
        btn.setPadding(0, 0, 0, 0);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setTextSize(18);
        paint(btn, color);
        return btn;
    }

    private void paint(Button btn, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(22));
        g.setStroke(dp(1), LAVENDER);
        btn.setBackground(g);
    }

    private class Scanlines extends View {
        private final Paint line = new Paint();
        Scanlines() { super(MainActivity.this); line.setColor(0x14CDB4F6); }
        @Override protected void onDraw(Canvas c) {
            for (int y = 0; y < getHeight(); y += dp(4)) c.drawRect(0, y, getWidth(), y + dp(1), line);
        }
    }

    private static final String[] COLORS = {"белый", "лиловый", "розовый"};
    private static final String[] TINTS = {"нет", "фиолет", "розовый", "циан"};
    private static final int[] TIMERS = {0, 3, 10};

    private void applySettings() {
        lines.setVisibility(prefs.getBoolean("lines", true) ? View.VISIBLE : View.GONE);
        grid.setVisibility(prefs.getBoolean("grid", false) ? View.VISIBLE : View.GONE);
        ornaments.setVisibility(prefs.getBoolean("orn", true) ? View.VISIBLE : View.GONE);
        ornaments.invalidate();
        tint.setBackgroundColor(new int[]{0, 0x337B4DFF, 0x33FF6EC7, 0x3300E5FF}[prefs.getInt("tint", 0)]);
        view.setScaleX(prefs.getBoolean("mirror", false) ? -1 : 1);
    }

    private String onOff(String key, boolean def) { return prefs.getBoolean(key, def) ? "вкл" : "выкл"; }

    private void flip(String key, boolean def) { prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply(); }

    private void next(String key, int count) { prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1) % count).apply(); }

    private void settings() {
        String[] items = {
                "Узоры по бокам: " + onOff("orn", true),
                "Цвет узоров: " + COLORS[prefs.getInt("color", 0)],
                "Сканлайны: " + onOff("lines", true),
                "Фильтр на экране: " + TINTS[prefs.getInt("tint", 0)],
                "Сетка: " + onOff("grid", false),
                "Зеркало: " + onOff("mirror", false),
                "Таймер фото: " + TIMERS[prefs.getInt("timer", 0)] + " с"
        };
        new AlertDialog.Builder(this).setTitle("настройки").setItems(items, (d, i) -> {
            if (i == 0) flip("orn", true);
            if (i == 1) next("color", COLORS.length);
            if (i == 2) flip("lines", true);
            if (i == 3) next("tint", TINTS.length);
            if (i == 4) flip("grid", false);
            if (i == 5) flip("mirror", false);
            if (i == 6) next("timer", TIMERS.length);
            applySettings();
            settings();
        }).setNegativeButton("Закрыть", null).show();
    }

    private void startPhoto() {
        handler.removeCallbacksAndMessages(null);
        count(TIMERS[prefs.getInt("timer", 0)]);
    }

    private void count(int left) {
        if (left == 0) { countdown.setText(""); takePhoto(); return; }
        countdown.setText(String.valueOf(left));
        handler.postDelayed(() -> count(left - 1), 1000);
    }

    private void takePhoto() {
        if (helper == null || !cameraOpen) { toast("Подключите карту захвата"); return; }
        String name = "photo_" + System.currentTimeMillis() + ".jpg";
        ImageCapture.OutputFileOptions options;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Capture");
            options = new ImageCapture.OutputFileOptions.Builder(getContentResolver(),
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v).build();
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
            dir.mkdirs();
            options = new ImageCapture.OutputFileOptions.Builder(new File(dir, name)).build();
        }
        helper.takePicture(options, new ImageCapture.OnImageCaptureCallback() {
            @Override public void onImageSaved(ImageCapture.OutputFileResults r) {
                runOnUiThread(() -> toast("Фото сохранено в галерею"));
            }
            @Override public void onError(int code, String msg, Throwable t) {
                runOnUiThread(() -> toast("Ошибка фото: " + msg));
            }
        });
    }

    private class Grid extends View {
        private final Paint line = new Paint();
        Grid() { super(MainActivity.this); line.setColor(0x66E9DDFF); line.setStrokeWidth(dp(1)); }
        @Override protected void onDraw(Canvas c) {
            for (int i = 1; i < 3; i++) {
                c.drawLine(getWidth() * i / 3f, 0, getWidth() * i / 3f, getHeight(), line);
                c.drawLine(0, getHeight() * i / 3f, getWidth(), getHeight() * i / 3f, line);
            }
        }
    }

    private class Ornaments extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        Ornaments() {
            super(MainActivity.this);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override protected void onDraw(Canvas c) {
            pen.setColor(new int[]{0xFFF0ECFA, LILAC, PINK}[prefs.getInt("color", 0)]);
            float k = getHeight() / 400f;
            for (int side = 0; side < 2; side++) {
                c.save();
                if (side == 1) c.scale(-1, 1, getWidth() / 2f, 0);
                c.scale(k, k);
                for (float[] q : CURVES) {
                    pen.setStrokeWidth(q[8]);
                    path.rewind();
                    path.moveTo(q[0], q[1]);
                    path.cubicTo(q[2], q[3], q[4], q[5], q[6], q[7]);
                    c.drawPath(path, pen);
                }
                c.restore();
            }
        }
    }

    private static final float[][] CURVES = {
{6f,6f,60f,40f,4f,110f,30f,160f,2.4f},
{30f,160f,58f,205f,62f,230f,30f,260f,2.4f},
{30f,260f,0f,290f,14f,350f,8f,396f,2f},
{20f,28f,37f,6f,60.8f,31.2f,54f,44f,1.6f},
{54f,44f,47.2f,51.2f,35.3f,45.6f,42.1f,40.8f,1.2f},
{26f,68f,48f,46f,78.8f,72.4f,70f,90f,1.6f},
{70f,90f,61.2f,99.9f,45.8f,92.2f,54.6f,85.6f,1.2f},
{20f,112f,35f,90f,56f,108f,50f,92f,1.6f},
{50f,92f,44f,83f,33.5f,90f,39.5f,96f,1.2f},
{27f,150f,53f,128f,89.4f,155.2f,79f,176f,1.6f},
{79f,176f,68.6f,187.7f,50.4f,178.6f,60.8f,170.8f,1.2f},
{48f,206f,64f,184f,86.4f,201.2f,80f,182f,1.6f},
{80f,182f,73.6f,171.2f,62.4f,179.6f,68.8f,186.8f,1.2f},
{48f,232f,67f,210f,93.6f,236.4f,86f,254f,1.6f},
{86f,254f,78.4f,263.9f,65.1f,256.2f,72.7f,249.6f,1.2f},
{14f,292f,35f,270f,64.4f,287.6f,56f,270f,1.6f},
{56f,270f,47.6f,260.1f,32.9f,267.8f,41.3f,274.4f,1.2f},
{11f,330f,28f,308f,51.8f,334.8f,45f,354f,1.6f},
{45f,354f,38.2f,364.8f,26.3f,356.4f,33.1f,349.2f,1.2f},
{27f,55f,55f,51f,65f,73f,57f,97f,1f},
{27f,55f,39f,65f,49f,63f,51f,53f,1f},
{21f,135f,49f,131f,59f,153f,51f,177f,1f},
{21f,135f,33f,145f,43f,143f,45f,133f,1f},
{38f,182f,66f,178f,76f,200f,68f,224f,1f},
{38f,182f,50f,192f,60f,190f,62f,180f,1f},
{28f,262f,56f,258f,66f,280f,58f,304f,1f},
{28f,262f,40f,272f,50f,270f,52f,260f,1f},
{9f,360f,37f,356f,47f,378f,39f,402f,1f},
{9f,360f,21f,370f,31f,368f,33f,358f,1f},
{4f,200f,30f,196f,50f,198f,72f,200f,1.2f},
{22f,200f,30f,180f,38f,180f,40f,162f,1f},
{22f,200f,30f,220f,38f,220f,40f,238f,1f},
{50f,200f,54f,190f,62f,194f,58f,200f,1f},
{50f,200f,54f,210f,62f,206f,58f,200f,1f}
    };

    private void open() {
        if (helper != null) return;
        helper = new CameraHelper();
        helper.setStateCallback(new ICameraHelper.StateCallback() {
            @Override public void onAttach(UsbDevice d) { if (helper != null) helper.selectDevice(d); }
            @Override public void onDeviceOpen(UsbDevice d, boolean first) { helper.openCamera(); }
            @Override public void onCameraOpen(UsbDevice d) {
                helper.startPreview();
                Size s = helper.getPreviewSize();
                if (s != null) view.setAspectRatio(s.width, s.height);
                cameraOpen = true;
                noSignal.setVisibility(View.GONE);
                attach();
            }
            @Override public void onCameraClose(UsbDevice d) {
                detach();
                cameraOpen = false;
                noSignal.setVisibility(View.VISIBLE);
            }
            @Override public void onDeviceClose(UsbDevice d) { }
            @Override public void onDetach(UsbDevice d) { }
            @Override public void onCancel(UsbDevice d) { toast("Нет доступа к USB"); }
        });
    }

    private void attach() {
        if (helper != null && surfaceReady && cameraOpen && !surfaceAdded) {
            helper.addSurface(view.getHolder().getSurface(), false);
            surfaceAdded = true;
        }
    }

    private void detach() {
        if (helper != null && surfaceAdded) helper.removeSurface(view.getHolder().getSurface());
        surfaceAdded = false;
    }

    private void toggle() {
        if (helper == null || !cameraOpen) { toast("Подключите карту захвата"); return; }
        if (recording) { helper.stopRecording(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("Дайте разрешение на микрофон");
            return;
        }
        String name = "capture_" + System.currentTimeMillis() + ".mp4";
        VideoCapture.OutputFileOptions options;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Capture");
            options = new VideoCapture.OutputFileOptions.Builder(getContentResolver(),
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v).build();
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
            dir.mkdirs();
            options = new VideoCapture.OutputFileOptions.Builder(new File(dir, name)).build();
        }
        recording = true;
        record.setText("■");
        paint(record, PINK);
        helper.startRecording(options, new VideoCapture.OnVideoCaptureCallback() {
            @Override public void onStart() { }
            @Override public void onVideoSaved(VideoCapture.OutputFileResults r) {
                done("Видео сохранено в галерею");
            }
            @Override public void onError(int code, String msg, Throwable t) {
                done("Ошибка записи: " + msg);
            }
        });
    }

    private void done(String message) {
        runOnUiThread(() -> { recording = false; record.setText("●"); paint(record, LILAC); toast(message); });
    }

    @Override protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        countdown.setText("");
        if (helper != null) {
            if (recording) helper.stopRecording();
            detach();
            helper.release();
            helper = null;
            cameraOpen = false;
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
