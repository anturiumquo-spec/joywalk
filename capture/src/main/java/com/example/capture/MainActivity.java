package com.example.capture;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.herohan.uvcapp.CameraHelper;
import com.herohan.uvcapp.ICameraHelper;
import com.herohan.uvcapp.VideoCapture;
import com.serenegiant.usb.Size;
import com.serenegiant.widget.AspectRatioSurfaceView;

import java.io.File;

public class MainActivity extends Activity {
    private AspectRatioSurfaceView view;
    private Button record;
    private ICameraHelper helper;
    private boolean surfaceReady, cameraOpen, surfaceAdded, recording;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        view = new AspectRatioSurfaceView(this);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        record = new Button(this);
        record.setText("● Запись");
        record.setOnClickListener(v -> toggle());
        root.addView(record, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setContentView(root);

        view.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(@NonNull SurfaceHolder h) { surfaceReady = true; attach(); }
            @Override public void surfaceChanged(@NonNull SurfaceHolder h, int f, int w, int ht) { }
            @Override public void surfaceDestroyed(@NonNull SurfaceHolder h) { detach(); surfaceReady = false; }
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
                attach();
            }
            @Override public void onCameraClose(UsbDevice d) { detach(); cameraOpen = false; }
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
        record.setText("■ Стоп");
        helper.startRecording(options, new VideoCapture.OnVideoCaptureCallback() {
            @Override public void onStart() { }
            @Override public void onVideoSaved(@NonNull VideoCapture.OutputFileResults r) {
                done("Видео сохранено в галерею");
            }
            @Override public void onError(int code, @NonNull String msg, @Nullable Throwable t) {
                done("Ошибка записи: " + msg);
            }
        });
    }

    private void done(String message) {
        runOnUiThread(() -> { recording = false; record.setText("● Запись"); toast(message); });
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
