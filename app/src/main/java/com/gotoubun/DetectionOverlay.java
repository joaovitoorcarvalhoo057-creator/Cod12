package com.gotoubun;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

final class DetectionOverlay extends View {
    private final Paint paint = new Paint(3);
    private List<RectF> boxes = new ArrayList<>();
    private String status = "Aguardando quadros...";
    DetectionOverlay(Context context) { super(context); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
    void update(List<RectF> next, String message) {
        boxes = new ArrayList<>(next); status = message; postInvalidate();
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        paint.setColor(Color.GREEN); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(4f);
        for (RectF r : boxes) c.drawRect(r, paint);
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xCC101820); c.drawRect(8, 8, 310, 48, paint);
        paint.setColor(Color.WHITE); paint.setTextSize(20f); c.drawText(status, 16, 34, paint);
    }
}
