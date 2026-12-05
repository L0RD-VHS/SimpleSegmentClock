package com.b.redsegmentclock;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Calendar;
import java.util.TimeZone;

/** A scalable vector digit display: crisp at every supported size and color. */
public final class SevenSegmentView extends View {
    public interface InteractionListener {
        void onClockTapped();
        void onScaleChanged(float scale, boolean finished);
    }

    public static final int SEGMENT_RED = ClockPalette.DEFAULT_RED;

    private final Paint segmentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint filamentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ClockGlow glow = new ClockGlow();
    private final Path displayPath = new Path();
    private final Path filamentPath = new Path();
    private final RectF clockBounds = new RectF();
    private Path[] digits;
    private String digitStyle = "classic";
    private final Calendar calendar = Calendar.getInstance();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private InteractionListener interactionListener;
    private boolean scaleGestureOccurred;
    private float userScale = ClockGeometry.MAX_SCALE;
    private float reservedBottom;
    private float glowAmount;
    private boolean displayPathDirty = true;
    private long shapeRevision;
    private String displayText = "00:00";

    public SevenSegmentView(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_NONE);

        segmentPaint.setColor(SEGMENT_RED);
        segmentPaint.setStyle(Paint.Style.FILL);

        digits = centeredDigits(digitStyle);

        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(ScaleGestureDetector detector) {
                        scaleGestureOccurred = true;
                        return true;
                    }

                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        setUserScale(userScale * detector.getScaleFactor());
                        if (interactionListener != null) {
                            interactionListener.onScaleChanged(userScale, false);
                        }
                        return true;
                    }

                    @Override
                    public void onScaleEnd(ScaleGestureDetector detector) {
                        if (interactionListener != null) {
                            interactionListener.onScaleChanged(userScale, true);
                        }
                    }
                });
        // A one-finger double tap is not a zoom gesture; sizing is always deliberate.
        scaleDetector.setQuickScaleEnabled(false);
        gestureDetector = new GestureDetector(context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent event) {
                        return true;
                    }

                    @Override
                    public boolean onSingleTapUp(MotionEvent event) {
                        if (!scaleGestureOccurred) {
                            return performClick();
                        }
                        return true;
                    }
                });
        updateTime(System.currentTimeMillis());
    }

    public void setInteractionListener(InteractionListener listener) {
        interactionListener = listener;
    }

    public void setDigitStyle(String styleId) {
        String safeStyle = DigitStyles.idAt(DigitStyles.indexOf(styleId));
        if (!safeStyle.equals(digitStyle)) {
            digitStyle = safeStyle;
            digits = centeredDigits(digitStyle);
            displayPathDirty = true;
            invalidate();
        }
    }

    public String getDigitStyle() {
        return digitStyle;
    }

    /** Translate display copies only; the reference outlines keep their original coordinates. */
    private static Path[] centeredDigits(String styleId) {
        Path[] originals = DigitStyles.createDigits(styleId);
        Path[] centered = new Path[originals.length];
        RectF bounds = new RectF();
        for (int i = 0; i < originals.length; i++) {
            centered[i] = new Path(originals[i]);
            centered[i].computeBounds(bounds, true);
            centered[i].offset(ClockGeometry.DIGIT_WIDTH / 2f - bounds.centerX(),
                    ClockGeometry.DIGIT_HEIGHT / 2f - bounds.centerY());
        }
        return centered;
    }

    public void setDigitColor(int color) {
        int next = ClockPalette.opaque(color);
        if (segmentPaint.getColor() != next) {
            segmentPaint.setColor(next);
            invalidate();
        }
    }

    public int getDigitColor() {
        return segmentPaint.getColor();
    }

    /** Zero is the original crisp display; one is the strongest soft halo. */
    public void setGlowAmount(float amount) {
        float next = Float.isNaN(amount) || Float.isInfinite(amount)
                ? 0f : Math.max(0f, Math.min(1f, amount));
        if (Float.compare(glowAmount, next) != 0) {
            glowAmount = next;
            if (next == 0f) {
                glow.clear();
            }
            invalidate();
        }
    }

    public float getGlowAmount() {
        return glowAmount;
    }

    public void setUserScale(float scale) {
        float next = ClockGeometry.clampScale(scale);
        if (Float.compare(userScale, next) != 0) {
            userScale = next;
            invalidate();
        }
    }

    public float getUserScale() {
        return userScale;
    }

    public void setReservedBottom(float pixels) {
        float next = Math.max(0f, pixels);
        if (Float.compare(reservedBottom, next) != 0) {
            reservedBottom = next;
            invalidate();
        }
    }

    public void refreshTimeZone() {
        calendar.setTimeZone(TimeZone.getDefault());
        updateTime(System.currentTimeMillis());
    }

    public void updateTime(long nowMillis) {
        calendar.setTimeInMillis(nowMillis);
        int hour24 = calendar.get(Calendar.HOUR_OF_DAY);
        // This display is deliberately fixed to 24-hour HH:MM.
        String text = ClockGeometry.formatTime(hour24, calendar.get(Calendar.MINUTE),
                0, true, false);
        if (!text.equals(displayText)) {
            displayText = text;
            displayPathDirty = true;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = updateClockBounds();
        if (scale <= 0f) {
            return;
        }
        float x = clockBounds.left;
        float y = clockBounds.top;

        boolean luminous = glowAmount > 0f && (segmentPaint.getColor() & 0x00ffffff) != 0;
        if (luminous) {
            ensureDisplayPath();
            glow.draw(canvas, displayPath, shapeRevision, x, y, scale,
                    segmentPaint.getColor(), glowAmount);
        } else {
            glow.clear();
        }

        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        float cursor = 0f;
        for (int i = 0; i < displayText.length(); i++) {
            char glyph = displayText.charAt(i);
            canvas.save();
            canvas.translate(cursor, 0f);
            if (glyph == ':') {
                drawColon(canvas, segmentPaint);
            } else {
                canvas.drawPath(digits[glyph - '0'], segmentPaint);
            }
            canvas.restore();
            cursor += ClockGeometry.glyphAdvance(glyph);
        }
        if (luminous && isNixie() && !filamentPath.isEmpty()) {
            filamentPaint.setColor(hotCoreColor(segmentPaint.getColor(), glowAmount * 0.5f));
            canvas.drawPath(filamentPath, filamentPaint);
        }
        canvas.restore();
    }

    /** Fixed digit cells keep the colon centered regardless of the current numeral shapes. */
    private float updateClockBounds() {
        float padding = 16f * getResources().getDisplayMetrics().density;
        float scale;
        if (glowAmount > 0f) {
            // Reserve the complete halo rather than clipping it at maximum size.
            // The reserved margin is constant across nonzero glow strengths.
            float width = Math.max(0f, getWidth() - padding * 2f);
            float height = Math.max(0f, getHeight() - padding * 2f - reservedBottom);
            scale = Math.min(width / (ClockGeometry.contentWidth(false, true) + ClockGlow.MARGIN * 2f),
                    height / (ClockGeometry.DIGIT_HEIGHT + ClockGlow.MARGIN * 2f)) * userScale;
        } else {
            scale = ClockGeometry.fitScale(getWidth(), getHeight(), padding,
                    reservedBottom, false, true, userScale);
        }
        if (scale <= 0f) {
            clockBounds.setEmpty();
            return 0f;
        }
        float contentWidth = ClockGeometry.contentWidth(false, true);
        float availableHeight = Math.max(0f, getHeight() - padding * 2f - reservedBottom);
        float x = (getWidth() - contentWidth * scale) / 2f;
        float y = padding + (availableHeight - ClockGeometry.DIGIT_HEIGHT * scale) / 2f;
        clockBounds.set(x, y, x + contentWidth * scale, y + ClockGeometry.DIGIT_HEIGHT * scale);
        return scale;
    }

    /** Always painted; there is intentionally no timing condition or alpha animation. */
    private void drawColon(Canvas canvas, Paint paint) {
        float centerX = ClockGeometry.COLON_WIDTH / 2f;
        if (isNixie()) {
            canvas.drawCircle(centerX, ClockGeometry.COLON_TOP_CENTER, 3.5f, paint);
            canvas.drawCircle(centerX, ClockGeometry.COLON_BOTTOM_CENTER, 3.5f, paint);
            return;
        }
        float half = ClockGeometry.COLON_DOT_SIZE / 2f;
        float top = ClockGeometry.COLON_TOP_CENTER;
        float bottom = ClockGeometry.COLON_BOTTOM_CENTER;
        canvas.drawRoundRect(centerX - half, top - half, centerX + half, top + half,
                1f, 1f, paint);
        canvas.drawRoundRect(centerX - half, bottom - half, centerX + half, bottom + half,
                1f, 1f, paint);
    }

    private boolean isNixie() {
        return "nixie tube".equals(digitStyle);
    }

    private void ensureDisplayPath() {
        if (!displayPathDirty) {
            return;
        }
        displayPath.reset();
        displayPath.setFillType(Path.FillType.EVEN_ODD);
        float cursor = 0f;
        for (int i = 0; i < displayText.length(); i++) {
            char glyph = displayText.charAt(i);
            if (glyph == ':') {
                float cx = cursor + ClockGeometry.COLON_WIDTH / 2f;
                if (isNixie()) {
                    displayPath.addCircle(cx, ClockGeometry.COLON_TOP_CENTER, 3.5f, Path.Direction.CW);
                    displayPath.addCircle(cx, ClockGeometry.COLON_BOTTOM_CENTER, 3.5f, Path.Direction.CW);
                } else {
                    float half = ClockGeometry.COLON_DOT_SIZE / 2f;
                    float top = ClockGeometry.COLON_TOP_CENTER;
                    float bottom = ClockGeometry.COLON_BOTTOM_CENTER;
                    displayPath.addRoundRect(new RectF(cx - half, top - half, cx + half, top + half),
                            1f, 1f, Path.Direction.CW);
                    displayPath.addRoundRect(new RectF(cx - half, bottom - half, cx + half, bottom + half),
                            1f, 1f, Path.Direction.CW);
                }
            } else {
                displayPath.addPath(digits[glyph - '0'], cursor, 0f);
            }
            cursor += ClockGeometry.glyphAdvance(glyph);
        }
        filamentPath.reset();
        if (isNixie()) {
            // Erode the filled wire's boundary to make a narrower bright center.
            // It follows the original contours, including every counter and curve.
            Paint boundaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            boundaryPaint.setStyle(Paint.Style.STROKE);
            boundaryPaint.setStrokeWidth(3.2f);
            boundaryPaint.setStrokeJoin(Paint.Join.ROUND);
            Path boundary = new Path();
            boundaryPaint.getFillPath(displayPath, boundary);
            filamentPath.set(displayPath);
            if (!filamentPath.op(boundary, Path.Op.DIFFERENCE)) {
                filamentPath.reset();
            }
        }
        shapeRevision++;
        displayPathDirty = false;
    }

    private static int hotCoreColor(int color, float amount) {
        return Color.rgb(Color.red(color) + Math.round((255 - Color.red(color)) * amount),
                Color.green(color) + Math.round((255 - Color.green(color)) * amount),
                Color.blue(color) + Math.round((255 - Color.blue(color)) * amount));
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE && glow != null) {
            glow.clear();
        } else if (visibility == VISIBLE && glowAmount > 0f) {
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        glow.clear();
        super.onDetachedFromWindow();
    }

    // GestureDetector.onSingleTapUp calls performClick(); calling it on every ACTION_UP
    // here would incorrectly open controls after a pinch. TalkBack uses the override below.
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            scaleGestureOccurred = false;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
            // Even a short two-finger gesture must never accidentally toggle controls.
            scaleGestureOccurred = true;
        }
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (interactionListener != null) {
            interactionListener.onClockTapped();
        }
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(getContext().getString(R.string.clock_description, displayText));
        info.setClassName("android.widget.Button");
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
        if (userScale < ClockGeometry.MAX_SCALE) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        }
        if (userScale > ClockGeometry.MIN_SCALE) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            setUserScale(userScale + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    ? 0.05f : -0.05f));
            if (interactionListener != null) {
                interactionListener.onScaleChanged(userScale, true);
            }
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }
}
