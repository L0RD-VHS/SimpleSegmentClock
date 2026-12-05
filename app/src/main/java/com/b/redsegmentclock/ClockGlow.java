package com.b.redsegmentclock;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** A small cached halo; the view itself keeps its normal hardware drawing path. */
final class ClockGlow {
    // This is larger than the support of the strongest outer blur, leaving a
    // fully transparent border even with the digits fitted to the screen.
    static final float MARGIN = 72f;
    private static final int MAX_PIXELS = 1280 * 720;

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private final Path pixelPath = new Path();
    private final RectF destination = new RectF();
    private Bitmap bitmap;
    private float rasterScale = 1f;
    private float cachedScale = -1f;
    private float cachedAmount = -1f;
    private int cachedColor;
    private long cachedShapeRevision = -1L;

    void draw(Canvas target, Path shape, long shapeRevision, float x, float y,
              float scale, int color, float amount) {
        if (amount <= 0f || (color & 0x00ffffff) == 0) {
            clear();
            return;
        }
        if (bitmap == null || cachedShapeRevision != shapeRevision
                || Float.compare(cachedScale, scale) != 0
                || Float.compare(cachedAmount, amount) != 0 || cachedColor != color) {
            rebuild(shape, shapeRevision, scale, color, amount);
        }
        float left = x - MARGIN * scale;
        float top = y - MARGIN * scale;
        destination.set(left, top, left + bitmap.getWidth() / rasterScale,
                top + bitmap.getHeight() / rasterScale);
        target.drawBitmap(bitmap, null, destination, bitmapPaint);
    }

    private void rebuild(Path shape, long shapeRevision, float scale, int color, float amount) {
        float width = (ClockGeometry.contentWidth(false, true) + MARGIN * 2f) * scale;
        float height = (ClockGeometry.DIGIT_HEIGHT + MARGIN * 2f) * scale;
        // On larger displays only the soft halo is downsampled. The foreground
        // digits are always vectors, and the retained cache stays below 3.6 MB.
        rasterScale = Math.min(1f, (float) Math.sqrt(MAX_PIXELS / (double) (width * height)));
        int bitmapWidth = Math.max(1, (int) Math.floor(width * rasterScale));
        int bitmapHeight = Math.max(1, (int) Math.floor(height * rasterScale));
        if (bitmap == null || bitmap.getWidth() != bitmapWidth || bitmap.getHeight() != bitmapHeight) {
            clear();
            bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
        } else {
            bitmap.eraseColor(Color.TRANSPARENT);
        }

        float pixelsPerUnit = scale * rasterScale;
        matrix.setScale(pixelsPerUnit, pixelsPerUnit);
        matrix.postTranslate(MARGIN * pixelsPerUnit, MARGIN * pixelsPerUnit);
        shape.transform(matrix, pixelPath);
        Canvas software = new Canvas(bitmap);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setColor(color);

        // Dilating the blurred source gives thin wires enough light to make a
        // visible bloom, instead of dissolving their small area into a faint blur.
        // The wide outer bloom, middle aura and tight edge keep distinct roles;
        // the crisp foreground is still painted separately as unchanged vectors.
        // BlurMaskFilter is used only on this software bitmap when appearance
        // changes; ordinary frame drawing just reuses the finished texture.
        glowPaint.setStyle(Paint.Style.FILL_AND_STROKE);
        glowPaint.setStrokeWidth((8f + 10f * amount) * pixelsPerUnit);
        glowPaint.setAlpha(Math.round(242f * amount));
        glowPaint.setMaskFilter(new BlurMaskFilter((12f + 20f * amount) * pixelsPerUnit,
                BlurMaskFilter.Blur.NORMAL));
        software.drawPath(pixelPath, glowPaint);
        glowPaint.setStrokeWidth((3f + 6f * amount) * pixelsPerUnit);
        glowPaint.setAlpha(Math.round(245f * amount));
        glowPaint.setMaskFilter(new BlurMaskFilter((4f + 10f * amount) * pixelsPerUnit,
                BlurMaskFilter.Blur.NORMAL));
        software.drawPath(pixelPath, glowPaint);
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setAlpha(Math.round(255f * amount));
        glowPaint.setMaskFilter(new BlurMaskFilter((1f + 3f * amount) * pixelsPerUnit,
                BlurMaskFilter.Blur.NORMAL));
        software.drawPath(pixelPath, glowPaint);
        glowPaint.setMaskFilter(null);
        software.setBitmap(null);

        cachedShapeRevision = shapeRevision;
        cachedScale = scale;
        cachedAmount = amount;
        cachedColor = color;
    }

    void clear() {
        // A hardware display list can still reference the previous frame. Drop
        // our ownership and let Android reclaim it when that frame is finished;
        // explicitly recycling a displayed bitmap could invalidate that frame.
        bitmap = null;
        cachedShapeRevision = -1L;
        cachedScale = -1f;
        cachedAmount = -1f;
    }
}
