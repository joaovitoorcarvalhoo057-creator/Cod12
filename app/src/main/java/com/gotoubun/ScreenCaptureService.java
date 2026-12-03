package com.gotoubun;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.objects.DetectedObject;
import com.google.mlkit.vision.objects.ObjectDetection;
import com.google.mlkit.vision.objects.ObjectDetector;
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-consented MediaProjection analysis. Intended for training-video review, not game-memory access. */
public class ScreenCaptureService extends Service {
    static final String EXTRA_RESULT_CODE = "resultCode";
    static final String EXTRA_RESULT_DATA = "resultData";
    private static final String CHANNEL = "cod12_screen_training";
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader reader;
    private ObjectDetector detector;
    private WindowManager windowManager;
    private DetectionOverlay overlay;
    private int width, height, density;
    private final AtomicBoolean processing = new AtomicBoolean(false);
    private long lastFrameAt = 0;

    @Override public void onCreate() {
        super.onCreate(); createNotificationChannel();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        ObjectDetectorOptions options = new ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build();
        detector = ObjectDetection.getClient(options);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || !intent.hasExtra(EXTRA_RESULT_DATA)) { stopSelf(); return START_NOT_STICKY; }
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) startForeground(7403, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(7403, notification);
        int result = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = manager.getMediaProjection(result, data);
        if (projection == null) { stopSelf(); return START_NOT_STICKY; }
        startCapture(); return START_NOT_STICKY;
    }

    private void startCapture() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        width = dm.widthPixels; height = dm.heightPixels; density = dm.densityDpi;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(r -> analyzeLatestFrame(), null);
        virtualDisplay = projection.createVirtualDisplay("Cod12TrainingCapture", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, null);
        overlay = new DetectionOverlay(this);
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        try { windowManager.addView(overlay, lp); } catch (Exception e) { stopSelf(); }
    }

    private void analyzeLatestFrame() {
        Image image = reader.acquireLatestImage();
        if (image == null) return;
        long now = System.currentTimeMillis();
        if (now - lastFrameAt < 180 || !processing.compareAndSet(false, true)) { image.close(); return; }
        lastFrameAt = now;
        try {
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride(), rowStride = plane.getRowStride();
            int rowPadding = rowStride - pixelStride * width;
            Bitmap padded = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888);
            padded.copyPixelsFromBuffer(buffer);
            Bitmap full = Bitmap.createBitmap(padded, 0, 0, width, height);
            padded.recycle();
            image.close();
            InputImage input = InputImage.fromBitmap(full, 0);
            Task<List<DetectedObject>> task = detector.process(input);
            task.addOnSuccessListener(objects -> {
                List<RectF> boxes = new ArrayList<>();
                for (DetectedObject object : objects) {
                    boolean person = false;
                    for (DetectedObject.Label label : object.getLabels()) {
                        if (label.getText() != null && label.getText().equalsIgnoreCase("Person")) person = true;
                    }
                    if (person) boxes.add(new RectF(object.getBoundingBox()));
                }
                if (overlay != null) overlay.update(boxes, "Pessoas: " + boxes.size());
            }).addOnFailureListener(e -> { if (overlay != null) overlay.update(new ArrayList<>(), "Falha na análise"); })
              .addOnCompleteListener(t -> { full.recycle(); processing.set(false); });
        } catch (Exception e) {
            try { image.close(); } catch (Exception ignored) { }
            processing.set(false);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Reconhecimento de treinamento", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }
    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= 26) return new Notification.Builder(this, CHANNEL).setContentTitle("Cod12 — análise de treinamento")
                .setContentText("Captura autorizada ativa. Toque em Parar no aplicativo para encerrar.")
                .setSmallIcon(android.R.drawable.ic_menu_view).build();
        return new Notification.Builder(this).setContentTitle("Cod12 — análise de treinamento")
                .setContentText("Captura autorizada ativa").setSmallIcon(android.R.drawable.ic_menu_view).build();
    }
    @Override public void onDestroy() {
        if (reader != null) { reader.setOnImageAvailableListener(null, null); reader.close(); reader = null; }
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        if (projection != null) { projection.stop(); projection = null; }
        if (overlay != null) { try { windowManager.removeView(overlay); } catch (Exception ignored) { } overlay = null; }
        if (detector != null) { detector.close(); detector = null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
