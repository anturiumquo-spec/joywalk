package com.example.capture;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.UsbDevice;
import android.media.MediaActionSound;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.WindowManager;
import android.widget.Chronometer;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.herohan.uvcapp.ImageCapture;
import com.herohan.uvcapp.VideoCapture;
import com.serenegiant.usb.Size;
import com.serenegiant.widget.AspectRatioSurfaceView;

import java.io.File;

public class MainActivity extends Activity {
    private static final int LILAC = 0xFFCDB4F6, LAVENDER = 0xFFE9DDFF, PINK = 0xFFF2B8E0,
            VOID = 0xFF15111F, PANEL = 0xF21C1629, GLASS = 0x99100C18, RED = 0xFFFF4D6D;
    private static final int PHOTO = 0, VIDEO = 1, GEAR = 2;

    private AspectRatioSurfaceView view;
    private TextView noSignal, countdown, message;
    private View backdrop, lines, tint, ornaments, grid, flash, redFrame, sheet;
    private LinearLayout recPill, rows;
    private Chronometer clock;
    private Control record;
    private SharedPreferences prefs;
    private MediaActionSound sound;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideMessage = () -> message.animate().alpha(0).setDuration(300);
    private ICameraHelper helper;
    private boolean surfaceReady, cameraOpen, surfaceAdded, recording;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = getSharedPreferences("ui", MODE_PRIVATE);
        sound = new MediaActionSound();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(VOID);
        view = new AspectRatioSurfaceView(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        ImageView art = new ImageView(this);
        art.setImageResource(R.drawable.bg);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop = art;
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        noSignal = label("N O   S I G N A L\n// подключите карту захвата", 20, LILAC);
        noSignal.setGravity(Gravity.CENTER);
        root.addView(noSignal, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        tint = new View(this);
        lines = new Scanlines();
        grid = new Grid();
        ornaments = new Ornaments();
        redFrame = new View(this);
        redFrame.setBackground(shape(0, RED, 0, 3));
        redFrame.setVisibility(View.GONE);
        for (View layer : new View[]{tint, lines, grid, ornaments, redFrame})
            root.addView(layer, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        column.setBackgroundColor(GLASS);
        Control settings = new Control(GEAR);
        settings.setOnClickListener(v -> showSettings(true));
        record = new Control(VIDEO);
        record.setOnClickListener(v -> toggle());
        Control photo = new Control(PHOTO);
        photo.setOnClickListener(v -> startPhoto());
        addControl(column, settings, 56);
        addControl(column, record, 76);
        addControl(column, photo, 76);
        root.addView(column, new FrameLayout.LayoutParams(dp(108), -1, Gravity.END));

        recPill = new LinearLayout(this);
        recPill.setGravity(Gravity.CENTER_VERTICAL);
        recPill.setPadding(dp(14), dp(6), dp(14), dp(6));
        recPill.setBackground(shape(GLASS, RED, 20, 1));
        TextView dot = label("● REC  ", 14, RED);
        clock = new Chronometer(this);
        clock.setTextColor(0xFFFFFFFF);
        clock.setTextSize(16);
        clock.setTypeface(Typeface.MONOSPACE);
        clock.setOnChronometerTickListener(c ->
                dot.setAlpha(dot.getAlpha() > 0.5f ? 0.2f : 1f));
        recPill.addView(dot);
        recPill.addView(clock);
        recPill.setVisibility(View.GONE);
        root.addView(recPill, top(16));

        message = label("", 14, LAVENDER);
        message.setPadding(dp(18), dp(8), dp(18), dp(8));
        message.setBackground(shape(PANEL, LILAC, 20, 1));
        message.setAlpha(0);
        root.addView(message, top(62));

        countdown = label("", 80, LAVENDER);
        root.addView(countdown, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        flash = new View(this);
        flash.setBackgroundColor(0xFFFFFFFF);
        flash.setAlpha(0);
        root.addView(flash, new FrameLayout.LayoutParams(-1, -1));

        sheet = buildSheet();
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -1));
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
        else say("Нужно разрешение на камеру");
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private FrameLayout.LayoutParams top(int margin) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(margin);
        return lp;
    }

    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.MONOSPACE);
        return t;
    }

    private GradientDrawable shape(int fill, int stroke, int radius, int width) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setStroke(dp(width), stroke);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private void addControl(LinearLayout column, View v, int size) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(size), dp(size));
        lp.setMargins(0, dp(10), 0, dp(10));
        column.addView(v, lp);
    }

    private void say(String text) {
        handler.removeCallbacks(hideMessage);
        message.setText(text);
        message.animate().alpha(1).setDuration(150);
        handler.postDelayed(hideMessage, 2200);
    }

    private void click(int which) {
        if (prefs.getBoolean("sound", true)) sound.play(which);
    }

    /** Кнопка камеры: рисуется сама, сжимается и вибрирует при нажатии */
    private class Control extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int kind;
        boolean active;
        Control(int kind) {
            super(MainActivity.this);
            this.kind = kind;
            setClickable(true);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                animate().scaleX(0.85f).scaleY(0.85f).setDuration(70);
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                animate().scaleX(1f).scaleY(1f).setDuration(120);
            }
            return super.onTouchEvent(e);
        }
        @Override protected void onDraw(Canvas c) {
            float m = getWidth() / 2f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(kind == GEAR ? LILAC : 0xFFFFFFFF);
            float ring = kind == GEAR ? m - dp(2) : m - dp(7);
            c.drawCircle(m, m, ring, paint);
            if (kind != GEAR) {
                paint.setStrokeWidth(dp(1));
                for (int i = 0; i < 36; i++) {
                    double a = i * Math.PI / 18;
                    float end = ring + (i % 3 == 0 ? dp(7) : dp(3));
                    c.drawLine(m + (float) Math.cos(a) * ring, m + (float) Math.sin(a) * ring,
                            m + (float) Math.cos(a) * end, m + (float) Math.sin(a) * end, paint);
                }
            }
            if (kind == GEAR) {
                for (int i = 0; i < 3; i++) {
                    float y = m + (i - 1) * dp(9), knob = m + (i == 1 ? dp(7) : -dp(5));
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(2));
                    c.drawLine(m - dp(13), y, m + dp(13), y, paint);
                    paint.setStyle(Paint.Style.FILL);
                    c.drawCircle(knob, y, dp(3), paint);
                }
                return;
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(kind == VIDEO ? (active ? RED : LILAC) : LAVENDER);
            if (active) {
                float r = m * 0.38f;
                c.drawRoundRect(m - r, m - r, m + r, m + r, dp(6), dp(6), paint);
            } else {
                c.drawCircle(m, m, ring - dp(5), paint);
            }
        }
    }

    private View buildSheet() {
        FrameLayout shade = new FrameLayout(this);
        shade.setBackgroundColor(0x66000000);
        shade.setOnClickListener(v -> showSettings(false));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PANEL);
        scroll.setClickable(true);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(20), dp(16), dp(20), dp(16));
        scroll.addView(rows);
        shade.addView(scroll, new FrameLayout.LayoutParams(dp(330), -1, Gravity.END));
        shade.setVisibility(View.GONE);
        return shade;
    }

    private void showSettings(boolean show) {
        if (show) fillSettings();
        sheet.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void fillSettings() {
        rows.removeAllViews();
        TextView close = label("НАСТРОЙКИ                ✕", 17, LAVENDER);
        close.setPadding(0, dp(4), 0, dp(8));
        close.setOnClickListener(v -> showSettings(false));
        rows.addView(close);
        header("КАДР");
        toggleRow("Сетка", "grid", false);
        toggleRow("Зеркало", "mirror", false);
        chips("Таймер фото", "timer", "нет", "3 с", "10 с");
        header("СТИЛЬ");
        toggleRow("Узоры по бокам", "orn", true);
        chips("Цвет узоров", "color", "белый", "лиловый", "розовый");
        toggleRow("Сканлайны", "lines", true);
        chips("Фильтр экрана", "tint", "нет", "фиол", "роз", "циан");
        header("ОТКЛИК");
        toggleRow("Звуки", "sound", true);
        toggleRow("Вспышка на экране", "flash", true);
    }

    private void header(String text) {
        TextView t = label(text, 11, PINK);
        t.setPadding(0, dp(14), 0, dp(4));
        rows.addView(t);
    }

    private void toggleRow(String text, String key, boolean def) {
        Switch sw = new Switch(this);
        sw.setText(text);
        sw.setTextColor(LAVENDER);
        sw.setTextSize(15);
        sw.setMinHeight(dp(44));
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener((button, on) -> {
            prefs.edit().putBoolean(key, on).apply();
            applySettings();
        });
        rows.addView(sw, new LinearLayout.LayoutParams(-1, -2));
    }

    private void chips(String text, String key, String... values) {
        TextView title = label(text, 14, LAVENDER);
        title.setPadding(0, dp(8), 0, dp(6));
        rows.addView(title);
        LinearLayout line = new LinearLayout(this);
        for (int i = 0; i < values.length; i++) {
            final int index = i;
            boolean on = prefs.getInt(key, 0) == i;
            TextView chip = label(values[i], 13, on ? VOID : LAVENDER);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(shape(on ? LILAC : 0, LILAC, 18, 1));
            chip.setOnClickListener(v -> {
                prefs.edit().putInt(key, index).apply();
                applySettings();
                fillSettings();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            line.addView(chip, lp);
        }
        rows.addView(line);
    }

    private void applySettings() {
        lines.setVisibility(prefs.getBoolean("lines", true) ? View.VISIBLE : View.GONE);
        grid.setVisibility(prefs.getBoolean("grid", false) ? View.VISIBLE : View.GONE);
        ornaments.setVisibility(cameraOpen && prefs.getBoolean("orn", true) ? View.VISIBLE : View.GONE);
        ornaments.invalidate();
        tint.setBackgroundColor(new int[]{0, 0x337B4DFF, 0x33FF6EC7, 0x3300E5FF}[prefs.getInt("tint", 0)]);
        view.setScaleX(prefs.getBoolean("mirror", false) ? -1 : 1);
    }

    private void startPhoto() {
        if (helper == null || !cameraOpen) { say("Подключите карту захвата"); return; }
        handler.removeCallbacksAndMessages(null);
        message.setAlpha(0);
        count(new int[]{0, 3, 10}[prefs.getInt("timer", 0)]);
    }

    private void count(int left) {
        if (left == 0) { countdown.setText(""); takePhoto(); return; }
        countdown.setText(String.valueOf(left));
        countdown.setScaleX(1.6f);
        countdown.setScaleY(1.6f);
        countdown.animate().scaleX(1).scaleY(1).setDuration(300);
        click(MediaActionSound.FOCUS_COMPLETE);
        handler.postDelayed(() -> count(left - 1), 1000);
    }

    private void takePhoto() {
        if (helper == null || !cameraOpen) return;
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
        click(MediaActionSound.SHUTTER_CLICK);
        if (prefs.getBoolean("flash", true)) {
            flash.setAlpha(0.9f);
            flash.animate().alpha(0).setDuration(350);
        }
        helper.takePicture(options, new ImageCapture.OnImageCaptureCallback() {
            @Override public void onImageSaved(ImageCapture.OutputFileResults r) {
                runOnUiThread(() -> say("✓ Фото в галерее"));
            }
            @Override public void onError(int code, String msg, Throwable t) {
                runOnUiThread(() -> say("Ошибка фото: " + msg));
            }
        });
    }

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
                cameraOpen = true;
                noSignal.setVisibility(View.GONE);
                backdrop.setVisibility(View.GONE);
                applySettings();
                attach();
            }
            @Override public void onCameraClose(UsbDevice d) {
                detach();
                cameraOpen = false;
                cameraOpen = false;
                noSignal.setVisibility(View.VISIBLE);
                backdrop.setVisibility(View.VISIBLE);
                applySettings();
            }
            @Override public void onDeviceClose(UsbDevice d) { }
            @Override public void onDetach(UsbDevice d) { }
            @Override public void onCancel(UsbDevice d) { say("Нет доступа к USB"); }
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
        if (helper == null || !cameraOpen) { say("Подключите карту захвата"); return; }
        if (recording) { helper.stopRecording(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            say("Дайте разрешение на микрофон");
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
        click(MediaActionSound.START_VIDEO_RECORDING);
        showRecording(true);
        helper.startRecording(options, new VideoCapture.OnVideoCaptureCallback() {
            @Override public void onStart() { }
            @Override public void onVideoSaved(VideoCapture.OutputFileResults r) {
                done("✓ Видео в галерее");
            }
            @Override public void onError(int code, String msg, Throwable t) {
                done("Ошибка записи: " + msg);
            }
        });
    }

    private void showRecording(boolean on) {
        record.active = on;
        record.invalidate();
        recPill.setVisibility(on ? View.VISIBLE : View.GONE);
        redFrame.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) {
            clock.setBase(SystemClock.elapsedRealtime());
            clock.start();
        } else {
            clock.stop();
        }
    }

    private void done(String text) {
        runOnUiThread(() -> {
            recording = false;
            click(MediaActionSound.STOP_VIDEO_RECORDING);
            showRecording(false);
            say(text);
        });
    }

    @Override protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        countdown.setText("");
        message.setAlpha(0);
        if (helper != null) {
            if (recording) helper.stopRecording();
            detach();
            helper.release();
            helper = null;
            cameraOpen = false;
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        sound.release();
    }

    @Override public void onBackPressed() {
        if (sheet.getVisibility() == View.VISIBLE) showSettings(false);
        else super.onBackPressed();
    }

    private class Scanlines extends View {
        private final Paint line = new Paint();
        Scanlines() { super(MainActivity.this); line.setColor(0x14CDB4F6); }
        @Override protected void onDraw(Canvas c) {
            for (int y = 0; y < getHeight(); y += dp(4)) c.drawRect(0, y, getWidth(), y + dp(1), line);
        }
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
                if (side == 1) {
                    c.translate(-dp(108), 0);
                    c.scale(-1, 1, getWidth() / 2f, 0);
                }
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
}
