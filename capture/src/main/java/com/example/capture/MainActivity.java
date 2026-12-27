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


import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.herohan.uvcapp.VideoCapture;
import com.serenegiant.usb.Size;
import com.serenegiant.widget.AspectRatioSurfaceView;

import java.io.File;

public class MainActivity extends Activity {
    private AspectRatioSurfaceView view;
    private Button record;
    private TextView status, noSignal;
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
        root.addView(new Scanlines(), new FrameLayout.LayoutParams(-1, -1));
        status = label("sys://capture_ idle", 13, LAVENDER);
        status.setPadding(dp(20), dp(14), dp(20), 0);
        root.addView(status, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        LinearLayout bar = new LinearLayout(this);
        Button photo = button("[ ◉ ФОТО ]", LAVENDER);
        photo.setOnClickListener(v -> takePhoto());
        record = button("[ ● ЗАПИСЬ ]", LILAC);
        record.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(170), dp(54));
        lp.setMargins(dp(10), 0, dp(10), 0);
        bar.addView(photo, lp);
        bar.addView(record, lp);
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        barLp.bottomMargin = dp(18);
        root.addView(bar, barLp);
        setContentView(root);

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
        paint(btn, color);
        return btn;
    }

    private void paint(Button btn, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(6));
        g.setStroke(dp(2), LAVENDER);
        btn.setBackground(g);
    }

    private class Scanlines extends View {
        private final Paint line = new Paint();
        Scanlines() { super(MainActivity.this); line.setColor(0x14CDB4F6); }
        @Override protected void onDraw(Canvas c) {
            for (int y = 0; y < getHeight(); y += dp(4)) c.drawRect(0, y, getWidth(), y + dp(1), line);
        }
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
                status.setText("sys://capture_ online");
                attach();
            }
            @Override public void onCameraClose(UsbDevice d) {
                detach();
                cameraOpen = false;
                noSignal.setVisibility(View.VISIBLE);
                status.setText("sys://capture_ idle");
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
        record.setText("[ ■ СТОП ]");
        paint(record, PINK);
        status.setText("sys://capture_ REC");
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
        runOnUiThread(() -> { recording = false; record.setText("[ ● ЗАПИСЬ ]"); paint(record, LILAC); status.setText(cameraOpen ? "sys://capture_ online" : "sys://capture_ idle"); toast(message); });
    }

    @Override protected void onStop() {
        super.onStop();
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
