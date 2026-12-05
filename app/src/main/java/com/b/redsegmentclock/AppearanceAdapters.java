package com.b.redsegmentclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native dropdown rows with readable names and visual samples. */
final class AppearanceAdapters {
    private AppearanceAdapters() { }

    static final class Styles extends BaseAdapter {
        private final Context context;
        private final Path[][] glyphCache = new Path[DigitStyles.count()][];

        Styles(Context context) {
            this.context = context;
        }

        @Override public int getCount() { return DigitStyles.count(); }
        @Override public Object getItem(int position) { return DigitStyles.idAt(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            return makeRow(position, convertView);
        }

        @Override
        public View getDropDownView(int position, View convertView, ViewGroup parent) {
            return makeRow(position, convertView);
        }

        private View makeRow(int position, View convertView) {
            LinearLayout row = convertView instanceof LinearLayout
                    ? (LinearLayout) convertView : row(context);
            if (row.getChildCount() == 0) {
                TextView label = text(context);
                row.addView(label, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                DigitSample sample = new DigitSample(context);
                row.addView(sample, new LinearLayout.LayoutParams(dp(context, 116), dp(context, 42)));
            }
            ((TextView) row.getChildAt(0)).setText(DigitStyles.labelAt(position));
            if (glyphCache[position] == null) {
                glyphCache[position] = DigitStyles.createDigits(DigitStyles.idAt(position));
            }
            ((DigitSample) row.getChildAt(1)).setDigits(glyphCache[position],
                    "nixie tube".equals(DigitStyles.idAt(position)));
            return row;
        }
    }

    static final class Colors extends BaseAdapter {
        private final Context context;
        private final boolean includeCustom;
        private int customColor;

        Colors(Context context, int customColor) {
            this(context, customColor, true);
        }

        Colors(Context context, int customColor, boolean includeCustom) {
            this.context = context;
            this.customColor = customColor;
            this.includeCustom = includeCustom;
        }

        void setCustomColor(int color) {
            customColor = color;
            notifyDataSetChanged();
        }

        @Override public int getCount() {
            return includeCustom ? ClockPalette.count() : ClockPalette.CUSTOM_INDEX;
        }
        @Override public Object getItem(int position) { return ClockPalette.idAt(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            return makeRow(position, convertView);
        }

        @Override
        public View getDropDownView(int position, View convertView, ViewGroup parent) {
            return makeRow(position, convertView);
        }

        private View makeRow(int position, View convertView) {
            LinearLayout row = convertView instanceof LinearLayout
                    ? (LinearLayout) convertView : row(context);
            if (row.getChildCount() == 0) {
                View swatch = new View(context);
                swatch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(
                        dp(context, 22), dp(context, 22));
                swatchParams.setMargins(0, 0, dp(context, 12), 0);
                row.addView(swatch, swatchParams);
                TextView label = text(context);
                row.addView(label, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView hex = text(context);
                hex.setTextSize(12f);
                hex.setTextColor(0xffbdbdbd);
                row.addView(hex);
            }
            int color = ClockPalette.colorAt(position, customColor);
            GradientDrawable swatch = new GradientDrawable();
            swatch.setColor(color);
            swatch.setCornerRadius(dp(context, 3));
            swatch.setStroke(dp(context, 1), 0xff888888);
            row.getChildAt(0).setBackground(swatch);
            ((TextView) row.getChildAt(1)).setText(ClockPalette.labelAt(position));
            ((TextView) row.getChildAt(2)).setText(ClockPalette.hex(color));
            return row;
        }
    }

    private static LinearLayout row(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 48));
        row.setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3));
        row.setBackgroundColor(0xff191919);
        return row;
    }

    private static TextView text(Context context) {
        TextView text = new TextView(context);
        text.setTextColor(Color.WHITE);
        text.setTextSize(15f);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        return text;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class DigitSample extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path[] digits;
        private boolean nixie;

        DigitSample(Context context) {
            super(context);
            paint.setColor(0xffeeeeee);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setDigits(Path[] value, boolean isNixie) {
            digits = value;
            nixie = isNixie;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (digits == null) {
                return;
            }
            float width = ClockGeometry.contentWidth(false, true);
            float scale = Math.min(getWidth() / width, getHeight() / ClockGeometry.DIGIT_HEIGHT) * 0.88f;
            canvas.save();
            canvas.translate((getWidth() - width * scale) / 2f,
                    (getHeight() - ClockGeometry.DIGIT_HEIGHT * scale) / 2f);
            canvas.scale(scale, scale);
            String sample = "12:34";
            float x = 0f;
            for (int i = 0; i < sample.length(); i++) {
                char glyph = sample.charAt(i);
                canvas.save();
                canvas.translate(x, 0f);
                if (glyph == ':') {
                    float cx = ClockGeometry.COLON_WIDTH / 2f;
                    if (nixie) {
                        canvas.drawCircle(cx, ClockGeometry.COLON_TOP_CENTER, 3.5f, paint);
                        canvas.drawCircle(cx, ClockGeometry.COLON_BOTTOM_CENTER, 3.5f, paint);
                    } else {
                        canvas.drawRect(cx - 6f, 53f, cx + 6f, 65f, paint);
                        canvas.drawRect(cx - 6f, 119f, cx + 6f, 131f, paint);
                    }
                } else {
                    canvas.drawPath(digits[glyph - '0'], paint);
                }
                canvas.restore();
                x += ClockGeometry.glyphAdvance(glyph);
            }
            canvas.restore();
        }
    }
}
