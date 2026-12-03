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
import android.os.Handler;
import android.os.HandlerThread;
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

/** User-consented screen analysis for training-video review. */
public class ScreenCaptureService extends Service {
    static final String EXTRA_RESULT_CODE = "resultCode";
    static final String EXTRA_RESULT_DATA = "resultData";
    private static final String CHANNEL = "cod12_screen_training";
    private static final int MAX_ANALYSIS_DIMENSION = 1280;
    private static final long MIN_FRAME_INTERVAL_MS = 180L;

    private MediaProjection projection;
    private MediaProjection.Callback projectionCallback;
    private VirtualDisplay virtualDisplay;
    private ImageReader reader;
    private ObjectDetector detector;
    private WindowManager windowManager;
    private volatile DetectionOverlay overlay;
    private HandlerThread captureThread;
    private Handler captureHandler;
    private int width, height, density;
    private final AtomicBoolean processing = new AtomicBoolean(false);
    private volatile boolean shuttingDown = false;
    private volatile boolean detectorClosed = false;
    private long lastFrameAt = 0L;

    @Override public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        ObjectDetectorOptions options = new ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build();
        detector = ObjectDetection.getClient(options);
        captureThread = new HandlerThread("Cod12-FrameCapture");
        captureThread.start();
        captureHandler = new Handler(captureThread.getLooper());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (shuttingDown || projection != null) return START_NOT_STICKY;
        if (intent == null || !intent.hasExtra(EXTRA_RESULT_DATA)) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7403, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(7403, notification);
        }
        try {
            int result = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent data = intent.getParcelableExtra(EXTRA_RESULT_DATA);
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(result, data);
            if (projection == null) {
                stopSelf(startId);
                return START_NOT_STICKY;
            }
            // Android 14+ requires a callback before creating the virtual display.
            projectionCallback = new MediaProjection.Callback() {
                @Override public void onStop() { stopSelf(); }
            };
            projection.registerCallback(projectionCallback, captureHandler);
            startCapture();
        } catch (Exception e) {
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    private void startCapture() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        width = dm.widthPixels;
        height = dm.heightPixels;
        density = dm.densityDpi;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        reader.setOnImageAvailableListener(this::analyzeLatestFrame, captureHandler);
        virtualDisplay = projection.createVirtualDisplay("Cod12TrainingCapture", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, captureHandler);

        overlay = new DetectionOverlay(this);
        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        try {
            windowManager.addView(overlay, lp);
        } catch (Exception e) {
            stopSelf();
        }
    }

    private void analyzeLatestFrame(ImageReader source) {
        Image image = null;
        Bitmap full = null;
        Bitmap analysisBitmap = null;
        try {
            if (shuttingDown || detector == null) return;
            image = source.acquireLatestImage();
            if (image == null) return;
            long now = System.currentTimeMillis();
            if (now - lastFrameAt < MIN_FRAME_INTERVAL_MS || !processing.compareAndSet(false, true)) return;
            lastFrameAt = now;

            Image.Plane[] planes = image.getPlanes();
            if (planes == null || planes.length == 0) {
                processing.set(false);
                return;
            }
            Image.Plane plane = planes[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            if (pixelStride <= 0 || rowStride < pixelStride * width) {
                processing.set(false);
                return;
            }
            int paddedWidth = rowStride / pixelStride;
            buffer.rewind();
            Bitmap padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888);
            padded.copyPixelsFromBuffer(buffer);
            if (paddedWidth == width) {
                full = padded;
            } else {
                full = Bitmap.createBitmap(padded, 0, 0, width, height);
                if (full != padded) padded.recycle();
            }

            float scale = Math.min(1f, (float) MAX_ANALYSIS_DIMENSION / Math.max(width, height));
            if (scale < 1f) {
                int scaledWidth = Math.max(1, Math.round(width * scale));
                int scaledHeight = Math.max(1, Math.round(height * scale));
                analysisBitmap = Bitmap.createScaledBitmap(full, scaledWidth, scaledHeight, true);
            } else {
                analysisBitmap = full;
                full = null;
            }
            image.close();
            image = null;

            final Bitmap bitmapForTask = analysisBitmap;
            final Bitmap fullBitmapForTask = full;
            final float coordinateScale = scale;
            Task<List<DetectedObject>> task = detector.process(InputImage.fromBitmap(bitmapForTask, 0));
            task.addOnSuccessListener(objects -> {
                if (shuttingDown) return;
                List<RectF> boxes = new ArrayList<>();
                for (DetectedObject object : objects) {
                    boolean person = false;
                    for (DetectedObject.Label label : object.getLabels()) {
                        if (label.getText() != null && label.getText().equalsIgnoreCase("Person")) {
                            person = true;
                            break;
                        }
                    }
                    if (person) {
                        RectF rect = new RectF(object.getBoundingBox());
                        if (coordinateScale < 1f) rect.set(rect.left / coordinateScale,
                                rect.top / coordinateScale, rect.right / coordinateScale,
                                rect.bottom / coordinateScale);
                        boxes.add(rect);
                    }
                }
                DetectionOverlay currentOverlay = overlay;
                if (currentOverlay != null) currentOverlay.update(boxes, "Pessoas: " + boxes.size());
            }).addOnFailureListener(e -> {
                DetectionOverlay currentOverlay = overlay;
                if (!shuttingDown && currentOverlay != null)
                    currentOverlay.update(new ArrayList<>(), "Falha na análise");
            }).addOnCompleteListener(t -> {
                if (!bitmapForTask.isRecycled()) bitmapForTask.recycle();
                if (fullBitmapForTask != null && !fullBitmapForTask.isRecycled()) fullBitmapForTask.recycle();
                processing.set(false);
                if (shuttingDown) closeDetectorOnce();
            });
            // Ownership of both bitmaps transfers to the task completion listener.
            analysisBitmap = null;
            full = null;
        } catch (Exception e) {
            processing.set(false);
            DetectionOverlay currentOverlay = overlay;
            if (!shuttingDown && currentOverlay != null)
                currentOverlay.update(new ArrayList<>(), "Falha na captura");
        } finally {
            if (image != null) image.close();
            if (analysisBitmap != null && !analysisBitmap.isRecycled()) analysisBitmap.recycle();
            if (full != null && !full.isRecycled()) full.recycle();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "Reconhecimento de treinamento", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(this, CHANNEL)
                    .setContentTitle("Cod12 — análise de treinamento")
                    .setContentText("Captura autorizada ativa. Toque em Parar no aplicativo para encerrar.")
                    .setSmallIcon(android.R.drawable.ic_menu_view).build();
        }
        return new Notification.Builder(this).setContentTitle("Cod12 — análise de treinamento")
                .setContentText("Captura autorizada ativa")
                .setSmallIcon(android.R.drawable.ic_menu_view).build();
    }

    private void closeDetectorOnce() {
        if (!detectorClosed && detector != null && !processing.get()) {
            detectorClosed = true;
            detector.close();
            detector = null;
        }
    }

    @Override public void onDestroy() {
        shuttingDown = true;
        if (reader != null) {
            reader.setOnImageAvailableListener(null, null);
            try { reader.close(); } catch (Exception ignored) { }
            reader = null;
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }
        if (projection != null) {
            try {
                if (projectionCallback != null) projection.unregisterCallback(projectionCallback);
                projection.stop();
            } catch (Exception ignored) { }
            projection = null;
        }
        DetectionOverlay currentOverlay = overlay;
        overlay = null;
        if (currentOverlay != null) {
            try { windowManager.removeView(currentOverlay); } catch (Exception ignored) { }
        }
        // Do not close ML Kit while a native task may still be using its pipeline.
        if (!processing.get()) closeDetectorOnce();
        if (captureThread != null) {
            captureThread.quitSafely();
            captureThread = null;
            captureHandler = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
