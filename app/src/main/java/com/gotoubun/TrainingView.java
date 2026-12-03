package com.gotoubun;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Pixel-based detector for the red practice dummies drawn inside this activity only. */
public class TrainingView extends View {
    private static final int TARGET = Color.rgb(235, 45, 45);
    private final Paint p = new Paint(3);
    private final Random random = new Random();
    private final List<RectF> detections = new ArrayList<>();
    private Bitmap frame;
    private int hits = 0;
    private int misses = 0;
    private long lastSpawn = 0;

    public TrainingView(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w < 2 || h < 2) return;
        if (frame == null || frame.getWidth() != w || frame.getHeight() != h) {
            if (frame != null) frame.recycle();
            frame = Bitmap.createBitmap(Math.max(1, w / 4), Math.max(1, h / 4), Bitmap.Config.ARGB_8888);
        }
        Canvas scene = new Canvas(frame);
        scene.scale(0.25f, 0.25f);
        drawScene(scene, w, h, false);
        detectRedTargets();
        drawScene(canvas, w, h, true);
        postInvalidateDelayed(80);
    }

    private void drawScene(Canvas c, int w, int h, boolean overlay) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.rgb(24, 31, 42)); c.drawColor(p.getColor());
        p.setColor(Color.rgb(39, 52, 65));
        for (int y = h / 2; y < h; y += 42) c.drawLine(0, y, w, y, p);
        // Three isolated, fictional training dummies.
        long t = System.currentTimeMillis();
        for (int i = 0; i < 3; i++) {
            float cx = w * (0.22f + i * 0.28f) + (float)Math.sin(t / 900.0 + i) * 18f;
            float cy = h * (0.43f + (i % 2) * 0.13f);
            drawDummy(c, cx, cy, 0.82f + i * 0.08f);
        }
        if (overlay) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(Color.GREEN);
            for (RectF r : detections) c.drawRoundRect(r, 7, 7, p);
            p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); p.setTextSize(22);
            c.drawText("RECONHECIMENTO DE ALVOS", 18, 34, p);
            p.setTextSize(18); c.drawText("Detectados: " + detections.size() + "   Acertos: " + hits + "   Erros: " + misses, 18, 62, p);
            p.setColor(Color.YELLOW); c.drawText("Toque em um alvo marcado", 18, h - 24, p);
        }
    }

    private void drawDummy(Canvas c, float x, float y, float s) {
        p.setColor(TARGET); p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y - 42*s, 20*s, p);
        c.drawRoundRect(x - 18*s, y - 25*s, x + 18*s, y + 24*s, 8*s, 8*s, p);
        c.drawRoundRect(x - 30*s, y - 20*s, x - 18*s, y + 15*s, 5*s, 5*s, p);
        c.drawRoundRect(x + 18*s, y - 20*s, x + 30*s, y + 15*s, 5*s, 5*s, p);
        c.drawRoundRect(x - 15*s, y + 20*s, x - 3*s, y + 62*s, 5*s, 5*s, p);
        c.drawRoundRect(x + 3*s, y + 20*s, x + 15*s, y + 62*s, 5*s, 5*s, p);
    }

    private void detectRedTargets() {
        int w = frame.getWidth(), h = frame.getHeight();
        int[] pixels = new int[w*h]; frame.getPixels(pixels, 0, w, 0, 0, w, h);
        boolean[] seen = new boolean[pixels.length];
        int[] queue = new int[pixels.length];
        detections.clear();
        for (int i = 0; i < pixels.length; i++) {
            if (seen[i] || !isTargetColor(pixels[i])) continue;
            int head = 0, tail = 0; queue[tail++] = i; seen[i] = true;
            int minX=w, minY=h, maxX=0, maxY=0, area=0;
            while (head < tail) {
                int at = queue[head++], x = at % w, y = at / w; area++;
                if (x<minX) minX=x; if (x>maxX) maxX=x; if (y<minY) minY=y; if (y>maxY) maxY=y;
                if (x>0) tail=push(at-1,pixels,seen,queue,tail);
                if (x+1<w) tail=push(at+1,pixels,seen,queue,tail);
                if (y>0) tail=push(at-w,pixels,seen,queue,tail);
                if (y+1<h) tail=push(at+w,pixels,seen,queue,tail);
            }
            if (area > 100 && maxX-minX > 12 && maxY-minY > 30)
                detections.add(new RectF((minX-2)*4, (minY-2)*4, (maxX+2)*4, (maxY+2)*4));
        }
    }

    private int push(int at, int[] pixels, boolean[] seen, int[] queue, int tail) {
        if (!seen[at] && isTargetColor(pixels[at])) { seen[at]=true; queue[tail++]=at; }
        return tail;
    }
    private boolean isTargetColor(int color) {
        int r=Color.red(color), g=Color.green(color), b=Color.blue(color);
        return r > 180 && g < 90 && b < 90;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_UP) {
            boolean found = false;
            for (RectF r : detections) if (r.contains(e.getX(), e.getY())) { found=true; break; }
            if (found) hits++; else misses++;
            invalidate(); return true;
        }
        return true;
    }

    @Override protected void onDetachedFromWindow() {
        if (frame != null) { frame.recycle(); frame = null; }
        super.onDetachedFromWindow();
    }
}
