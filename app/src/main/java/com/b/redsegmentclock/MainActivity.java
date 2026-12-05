package com.b.redsegmentclock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Full-screen, landscape-only foreground clock. No services or permissions are needed. */
public final class MainActivity extends Activity {
    private static final String PREFS = "clock_preferences";
    private static final String KEY_SCALE = "digit_scale";
    private static final String KEY_STYLE = "digit_style";
    private static final String KEY_GLOW = "glow_amount";
    private static final String KEY_COLOR = "color_id";
    private static final String KEY_CUSTOM_COLOR = "custom_rgb";
    private static final String KEY_HEX_DRAFT = "custom_hex_draft";
    private static final String KEY_HINT_SHOWN = "hint_shown";
    private static final String KEY_SUN_BRIGHTNESS = "sun_brightness_enabled";
    private static final long CONTROLS_TIMEOUT_MS = 15000L;
    private static final int UI_ACCENT = 0xffff5252;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rect visibleFrame = new Rect();
    private final int[] rootLocation = new int[2];
    private final SeekBar[] rgbSliders = new SeekBar[3];
    private final TextView[] rgbLabels = new TextView[3];
    private final SimpleDateFormat sunTimeFormat = new SimpleDateFormat("HH:mm", Locale.ROOT);
    private SharedPreferences preferences;
    private FrameLayout root;
    private SevenSegmentView clock;
    private PanelScrollView controls;
    private SeekBar sizeSlider;
    private TextView sizeLabel;
    private SeekBar glowSlider;
    private TextView glowLabel;
    private Switch sunBrightnessSwitch;
    private TextView sunBrightnessStatus;
    private Spinner styleSpinner;
    private Spinner colorSpinner;
    private AlertDialog colorPicker;
    private AppearanceAdapters.Colors colorAdapter;
    private LinearLayout rgbControls;
    private EditText hexEditor;
    private TextView hexHint;
    private int customColor;
    private int keyboardInset;
    private int visibleLeftInset;
    private int visibleRightInset;
    private String colorId;
    private boolean resumed;
    private boolean receiverRegistered;
    private boolean touchInProgress;
    private boolean updatingRgb;
    private boolean hexDraftDirty;
    private boolean sunBrightnessEnabled;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!resumed) {
                return;
            }
            long now = System.currentTimeMillis();
            clock.updateTime(now);
            // Also refresh at each minute, so date changes or delayed callbacks
            // cannot leave a stale brightness or sunrise/sunset label behind.
            refreshSunBrightness(now);
            handler.postDelayed(this,
                    ClockGeometry.millisUntilNextMinute(System.currentTimeMillis()));
        }
    };

    private final Runnable sunBrightnessChange = new Runnable() {
        @Override
        public void run() {
            if (resumed) {
                refreshSunBrightness(System.currentTimeMillis());
            }
        }
    };

    private final Runnable hideControls = new Runnable() {
        @Override
        public void run() {
            if (resumed && hasWindowFocus() && !isEditingColor() && !touchInProgress
                    && !isColorPickerOpen()) {
                setControlsVisible(false);
            }
        }
    };

    private final Runnable restoreImmersive = new Runnable() {
        @Override
        public void run() {
            if (resumed && hasWindowFocus() && !isEditingColor() && !isColorPickerOpen()) {
                enterImmersiveMode();
            }
        }
    };

    private final BroadcastReceiver clockChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            clock.refreshTimeZone();
            refreshSunBrightness(System.currentTimeMillis());
            restartTicker();
        }
    };

    private final ViewTreeObserver.OnGlobalLayoutListener keyboardLayoutListener =
            new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    // Full-screen Android 6 windows may pan instead of resizing for the IME.
                    // Keep the scrollable controls above the actual visible keyboard area.
                    root.getWindowVisibleDisplayFrame(visibleFrame);
                    root.getLocationOnScreen(rootLocation);
                    int obscured = Math.max(0,
                            root.getHeight() - (visibleFrame.bottom - rootLocation[1]));
                    int next = obscured > root.getHeight() / 5 ? obscured : 0;
                    // A landscape IME also reveals Android's side navigation bar.
                    // Respect either side so Apply and slider thumbs remain reachable.
                    int nextLeft = Math.max(0, visibleFrame.left - rootLocation[0]);
                    int nextRight = Math.max(0,
                            root.getWidth() - (visibleFrame.right - rootLocation[0]));
                    if (next != keyboardInset || nextLeft != visibleLeftInset
                            || nextRight != visibleRightInset) {
                        keyboardInset = next;
                        visibleLeftInset = nextLeft;
                        visibleRightInset = nextRight;
                        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams)
                                controls.getLayoutParams();
                        params.bottomMargin = dp(12) + keyboardInset;
                        params.leftMargin = dp(16) + visibleLeftInset;
                        params.rightMargin = dp(16) + visibleRightInset;
                        controls.setLayoutParams(params);
                        updateClockInset();
                        if (isColorPickerOpen()) {
                            fitColorPicker();
                        }
                        if (keyboardInset > 0 && hexEditor.hasFocus()) {
                            hexEditor.post(new Runnable() {
                                @Override
                                public void run() {
                                    hexEditor.requestRectangleOnScreen(new Rect(0, 0,
                                            hexEditor.getWidth(), hexEditor.getHeight()), false);
                                }
                            });
                        }
                    }
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        sunBrightnessEnabled = preferences.getBoolean(KEY_SUN_BRIGHTNESS, false);
        sunTimeFormat.setTimeZone(TimeZone.getTimeZone(SunSchedule.TIME_ZONE_ID));
        customColor = ClockPalette.opaque(preferences.getInt(KEY_CUSTOM_COLOR,
                ClockPalette.DEFAULT_RED));
        colorId = ClockPalette.idAt(ClockPalette.indexOf(preferences.getString(KEY_COLOR, "red")));

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setFocusableInTouchMode(true);
        clock = new SevenSegmentView(this);
        clock.setUserScale(preferences.getFloat(KEY_SCALE, ClockGeometry.MAX_SCALE));
        clock.setDigitStyle(preferences.getString(KEY_STYLE, "classic"));
        clock.setDigitColor(ClockPalette.colorAt(ClockPalette.indexOf(colorId), customColor));
        // Existing installations keep their exact flat appearance until glow is chosen.
        clock.setGlowAmount(preferences.getFloat(KEY_GLOW, 0f));
        root.addView(clock, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        controls = createControls();
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        panelParams.setMargins(dp(16), dp(12), dp(16), dp(12));
        root.addView(controls, panelParams);
        controls.setVisibility(View.GONE);
        controls.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                updateClockInset();
            }
        });

        clock.setInteractionListener(new SevenSegmentView.InteractionListener() {
            @Override
            public void onClockTapped() {
                setControlsVisible(controls.getVisibility() != View.VISIBLE);
            }

            @Override
            public void onScaleChanged(float scale, boolean finished) {
                updateSizeControls();
                if (finished) {
                    saveScale();
                }
                scheduleControlsHide();
            }
        });
        setContentView(root);
        root.requestFocus();
        root.getViewTreeObserver().addOnGlobalLayoutListener(keyboardLayoutListener);
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(
                new View.OnSystemUiVisibilityChangeListener() {
                    @Override
                    public void onSystemUiVisibilityChange(int visibility) {
                        handler.removeCallbacks(restoreImmersive);
                        if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0
                                && !isEditingColor()) {
                            handler.postDelayed(restoreImmersive, 1800L);
                        }
                    }
                });
        enterImmersiveMode();

        if (!preferences.getBoolean(KEY_HINT_SHOWN, false)) {
            Toast.makeText(this, R.string.gesture_hint, Toast.LENGTH_LONG).show();
            preferences.edit().putBoolean(KEY_HINT_SHOWN, true).apply();
        }
    }

    private PanelScrollView createControls() {
        PanelScrollView panel = new PanelScrollView(this);
        panel.setFillViewport(false);
        panel.setClipToPadding(false);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(18, 18, 18));
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), Color.rgb(48, 48, 48));
        panel.setBackground(background);
        panel.setElevation(dp(6));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(6), dp(14), dp(8));
        panel.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout heading = row();
        TextView title = label(getString(R.string.app_name), 16f);
        title.setTextColor(Color.WHITE);
        heading.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button hide = button(getString(R.string.hide_controls));
        hide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setControlsVisible(false);
            }
        });
        heading.addView(hide);
        body.addView(heading);

        sunBrightnessSwitch = new Switch(this);
        sunBrightnessSwitch.setText(R.string.sun_brightness_label);
        sunBrightnessSwitch.setTextColor(Color.WHITE);
        sunBrightnessSwitch.setTextSize(14f);
        sunBrightnessSwitch.setMinimumHeight(dp(48));
        sunBrightnessSwitch.setSwitchMinWidth(dp(48));
        sunBrightnessSwitch.setSwitchPadding(dp(20));
        sunBrightnessSwitch.setPadding(dp(2), 0, dp(4), 0);
        sunBrightnessSwitch.setChecked(sunBrightnessEnabled);
        body.addView(sunBrightnessSwitch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView sunBrightnessHint = label(getString(R.string.sun_brightness_hint), 12f);
        sunBrightnessHint.setTextColor(0xffbdbdbd);
        sunBrightnessHint.setPadding(dp(2), 0, dp(2), 0);
        body.addView(sunBrightnessHint);
        sunBrightnessStatus = label(getString(R.string.sun_brightness_disabled), 12f);
        sunBrightnessStatus.setTextColor(0xffbdbdbd);
        sunBrightnessStatus.setPadding(dp(2), dp(2), dp(2), dp(6));
        body.addView(sunBrightnessStatus);
        sunBrightnessSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean checked) {
                sunBrightnessEnabled = checked;
                preferences.edit().putBoolean(KEY_SUN_BRIGHTNESS, checked).apply();
                finishHexEditing();
                refreshSunBrightness(System.currentTimeMillis());
                scheduleControlsHide();
            }
        });

        LinearLayout sizeRow = row();
        sizeLabel = rowLabel("");
        sizeRow.addView(sizeLabel);
        sizeSlider = slider(getString(R.string.size_control), 65, UI_ACCENT);
        sizeRow.addView(sizeSlider, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button fit = button(getString(R.string.fit_screen));
        fit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                clock.setUserScale(ClockGeometry.MAX_SCALE);
                updateSizeControls();
                saveScale();
                scheduleControlsHide();
            }
        });
        sizeRow.addView(fit);
        body.addView(sizeRow);
        sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    clock.setUserScale(ClockGeometry.MIN_SCALE + progress / 100f);
                    sizeLabel.setText(getString(R.string.size_percent,
                            Math.round(clock.getUserScale() * 100f)));
                    saveScale();
                    scheduleControlsHide();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                handler.removeCallbacks(hideControls);
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                saveScale();
                scheduleControlsHide();
            }
        });

        LinearLayout glowRow = row();
        glowLabel = rowLabel("");
        glowRow.addView(glowLabel);
        glowSlider = slider(getString(R.string.glow_control), 100, UI_ACCENT);
        glowRow.addView(glowSlider, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button nixiePreset = button(getString(R.string.nixie_preset));
        nixiePreset.setContentDescription(getString(R.string.nixie_preset_description));
        nixiePreset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                applyNixiePreset();
            }
        });
        glowRow.addView(nixiePreset);
        body.addView(glowRow);
        glowSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    clock.setGlowAmount(progress / 100f);
                    updateGlowLabel();
                    saveGlow();
                    scheduleControlsHide();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                handler.removeCallbacks(hideControls);
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                saveGlow();
                scheduleControlsHide();
            }
        });

        LinearLayout styleRow = row();
        styleRow.addView(rowLabel(getString(R.string.digit_style_label)));
        styleSpinner = new Spinner(this, Spinner.MODE_DROPDOWN);
        styleSpinner.setContentDescription(getString(R.string.digit_style_control));
        styleSpinner.setAdapter(new AppearanceAdapters.Styles(this));
        styleSpinner.setSelection(DigitStyles.indexOf(clock.getDigitStyle()), false);
        styleRow.addView(styleSpinner, new LinearLayout.LayoutParams(0, dp(48), 1f));
        body.addView(styleRow);
        styleSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String next = DigitStyles.idAt(position);
                if (!next.equals(clock.getDigitStyle())) {
                    clock.setDigitStyle(next);
                    preferences.edit().putString(KEY_STYLE, next).apply();
                }
                scheduleControlsHide();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        LinearLayout colorRow = row();
        colorRow.addView(rowLabel(getString(R.string.clock_color_label)));
        // Keep the native selected-value face and accessibility actions, but use
        // a bounded dialog instead of anchoring a long popup near the screen edge.
        colorSpinner = new Spinner(this, Spinner.MODE_DIALOG) {
            @Override
            public boolean performClick() {
                showColorPicker();
                return true;
            }
        };
        colorSpinner.setContentDescription(getString(R.string.clock_color_control));
        colorAdapter = new AppearanceAdapters.Colors(this, customColor);
        colorSpinner.setAdapter(colorAdapter);
        colorSpinner.setSelection(ClockPalette.indexOf(colorId), false);
        colorRow.addView(colorSpinner, new LinearLayout.LayoutParams(0, dp(48), 1f));
        body.addView(colorRow);

        rgbControls = createRgbControls();
        body.addView(rgbControls);
        rgbControls.setVisibility(isCustomColor() ? View.VISIBLE : View.GONE);
        colorSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String next = ClockPalette.idAt(position);
                if (!next.equals(colorId)) {
                    if (ClockPalette.CUSTOM_ID.equals(next)
                            && !preferences.contains(KEY_CUSTOM_COLOR)) {
                        customColor = clock.getDigitColor();
                        preferences.edit().putInt(KEY_CUSTOM_COLOR, customColor).apply();
                        updateRgbControls(false);
                    }
                    colorId = next;
                    preferences.edit().putString(KEY_COLOR, colorId).apply();
                    clock.setDigitColor(ClockPalette.colorAt(position, customColor));
                    rgbControls.setVisibility(isCustomColor() ? View.VISIBLE : View.GONE);
                    if (!isCustomColor()) {
                        finishHexEditing();
                    }
                    colorAdapter.setCustomColor(customColor);
                    controls.requestLayout();
                    if (isCustomColor()) {
                        revealRgbControls();
                    }
                }
                scheduleControlsHide();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        updateSizeControls();
        updateGlowControls();
        return panel;
    }

    private boolean isColorPickerOpen() {
        return colorPicker != null && colorPicker.isShowing();
    }

    private void showColorPicker() {
        if (!resumed || isFinishing() || isColorPickerOpen()) {
            return;
        }
        finishHexEditing();
        handler.removeCallbacks(hideControls);
        handler.removeCallbacks(restoreImmersive);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.clock_color_control)
                .setAdapter(new AppearanceAdapters.Colors(this, customColor, false),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface ignored, int position) {
                                colorSpinner.setSelection(position, false);
                            }
                        })
                // Custom RGB is outside the scrolling preset list. Its action
                // stays fully visible even on the short landscape viewport.
                .setNeutralButton(ClockPalette.labelAt(ClockPalette.CUSTOM_INDEX),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface ignored, int which) {
                                boolean alreadyCustom = isCustomColor();
                                colorSpinner.setSelection(ClockPalette.CUSTOM_INDEX, false);
                                if (alreadyCustom) {
                                    revealRgbControls();
                                }
                            }
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        colorPicker = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface ignored) {
                if (colorPicker == dialog) {
                    colorPicker = null;
                }
                if (resumed && !isFinishing()) {
                    refreshSunBrightness(System.currentTimeMillis());
                    enterImmersiveMode();
                    scheduleControlsHide();
                }
            }
        });
        // A dialog is its own window: apply the same value before its first
        // frame, then keep it in sync if sunrise/sunset happens while it is open.
        setWindowBrightness(dialog.getWindow(), getWindow().getAttributes().screenBrightness);
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setAllCaps(false);
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setTextColor(UI_ACCENT);
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setAllCaps(false);
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setTextColor(0xffe0e0e0);
        dialog.getListView().setVerticalScrollBarEnabled(true);
        dialog.getListView().setScrollbarFadingEnabled(false);
        int selected = ClockPalette.indexOf(colorId);
        if (selected < ClockPalette.CUSTOM_INDEX) {
            dialog.getListView().setSelection(selected);
        }
        fitColorPicker();
    }

    private void fitColorPicker() {
        if (!isColorPickerOpen()) {
            return;
        }
        Window window = colorPicker.getWindow();
        if (window == null) {
            return;
        }
        Rect frame = new Rect();
        getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        int availableWidth = frame.width() > 0 ? frame.width() : root.getWidth();
        int availableHeight = frame.height() > 0 ? frame.height() : root.getHeight();
        int width = Math.max(1, Math.min(dp(560), availableWidth - dp(32)));
        int height = Math.max(1, availableHeight - dp(32));
        // A fixed-height dialog gives its ListView the remaining space while
        // Android keeps the title and Custom RGB/Cancel action row outside it.
        window.setLayout(width, height);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setWindowBrightness(window, getWindow().getAttributes().screenBrightness);
    }

    private void dismissColorPicker() {
        if (colorPicker != null) {
            AlertDialog dialog = colorPicker;
            colorPicker = null;
            dialog.dismiss();
        }
    }

    private void revealRgbControls() {
        rgbControls.setVisibility(View.VISIBLE);
        controls.requestLayout();
        controls.post(new Runnable() {
            @Override
            public void run() {
                controls.smoothScrollTo(0, Math.max(0, rgbControls.getTop() - dp(6)));
            }
        });
    }

    /** One explicit shortcut; ordinary style/color selection stays independent. */
    private void applyNixiePreset() {
        finishHexEditing();
        clock.setDigitStyle("nixie tube");
        colorId = ClockPalette.NIXIE_ORANGE_ID;
        clock.setDigitColor(ClockPalette.NIXIE_ORANGE);
        clock.setGlowAmount(0.65f);
        preferences.edit()
                .putString(KEY_STYLE, clock.getDigitStyle())
                .putString(KEY_COLOR, colorId)
                .putFloat(KEY_GLOW, clock.getGlowAmount())
                .apply();
        // A named color keeps the user's independent Custom RGB value and draft intact.
        styleSpinner.setSelection(DigitStyles.indexOf(clock.getDigitStyle()), false);
        colorSpinner.setSelection(ClockPalette.indexOf(colorId), false);
        rgbControls.setVisibility(View.GONE);
        updateGlowControls();
        controls.requestLayout();
        controls.smoothScrollTo(0, 0);
        enterImmersiveMode();
        scheduleControlsHide();
    }

    private LinearLayout createRgbControls() {
        LinearLayout custom = new LinearLayout(this);
        custom.setOrientation(LinearLayout.VERTICAL);
        custom.setPadding(0, dp(6), 0, dp(2));
        final int[] channelColors = {0xffff6262, 0xff78e878, 0xff789fff};
        final int[] channelLabels = {R.string.red_channel, R.string.green_channel, R.string.blue_channel};
        for (int i = 0; i < 3; i++) {
            final int channel = i;
            LinearLayout channelRow = row();
            rgbLabels[i] = rowLabel("");
            channelRow.addView(rgbLabels[i]);
            rgbSliders[i] = slider(getString(channelLabels[i]), 255, channelColors[i]);
            channelRow.addView(rgbSliders[i], new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            custom.addView(channelRow);
            rgbSliders[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && !updatingRgb) {
                        finishHexEditing();
                        int shift = (2 - channel) * 8;
                        int next = (customColor & ~(255 << shift)) | (progress << shift);
                        setCustomColor(next, true);
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {
                    handler.removeCallbacks(hideControls);
                }
                @Override public void onStopTrackingTouch(SeekBar seekBar) {
                    scheduleControlsHide();
                }
            });
        }

        LinearLayout hexRow = row();
        hexRow.addView(rowLabel(getString(R.string.hex_label)));
        hexEditor = new EditText(this);
        hexEditor.setTextColor(Color.WHITE);
        hexEditor.setTextSize(16f);
        hexEditor.setSingleLine(true);
        hexEditor.setSelectAllOnFocus(true);
        hexEditor.setMinimumHeight(dp(48));
        hexEditor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hexEditor.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        // Keep a pasted invalid/ARGB value intact so Apply can reject it, instead
        // of silently truncating it into a different valid six-digit RGB color.
        hexEditor.setFilters(new InputFilter[] {new InputFilter.LengthFilter(32)});
        hexEditor.setHint("#RRGGBB");
        hexEditor.setContentDescription(getString(R.string.rgb_hex_control));
        hexRow.addView(hexEditor, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button apply = button(getString(R.string.apply_color));
        apply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                applyHex();
            }
        });
        hexRow.addView(apply);
        custom.addView(hexRow);
        hexHint = label(getString(R.string.rgb_hint), 12f);
        hexHint.setTextColor(0xffbdbdbd);
        hexHint.setPadding(dp(2), 0, dp(2), dp(4));
        custom.addView(hexHint);
        updateRgbControls(false);
        String draft = preferences.getString(KEY_HEX_DRAFT, null);
        if (draft != null) {
            hexEditor.setText(draft);
            hexDraftDirty = true;
            hexHint.setText(R.string.hex_pending);
        }
        hexEditor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable text) {
                if (!updatingRgb) {
                    hexDraftDirty = true;
                    hexEditor.setError(null);
                    hexHint.setText(R.string.hex_pending);
                    preferences.edit().putString(KEY_HEX_DRAFT, text.toString()).apply();
                    handler.removeCallbacks(hideControls);
                }
            }
        });
        hexEditor.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View view, boolean focused) {
                if (focused) {
                    handler.removeCallbacks(hideControls);
                } else {
                    scheduleControlsHide();
                }
            }
        });
        hexEditor.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView view, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_UP)) {
                    applyHex();
                    return true;
                }
                return false;
            }
        });
        return custom;
    }

    private void applyHex() {
        Integer color = ClockPalette.parseHex(hexEditor.getText().toString());
        if (color == null) {
            hexEditor.setError(getString(R.string.hex_error));
            hexEditor.requestFocus();
            handler.removeCallbacks(hideControls);
            return;
        }
        setCustomColor(color, true);
        finishHexEditing();
        enterImmersiveMode();
        scheduleControlsHide();
    }

    private void setCustomColor(int color, boolean replaceDraft) {
        customColor = ClockPalette.opaque(color);
        SharedPreferences.Editor editor = preferences.edit().putInt(KEY_CUSTOM_COLOR, customColor);
        if (replaceDraft) {
            hexDraftDirty = false;
            editor.remove(KEY_HEX_DRAFT);
        }
        editor.apply();
        updateRgbControls(replaceDraft);
        if (isCustomColor()) {
            clock.setDigitColor(customColor);
        }
        colorAdapter.setCustomColor(customColor);
        scheduleControlsHide();
    }

    private void updateRgbControls(boolean replaceDraft) {
        if (hexEditor == null) {
            return;
        }
        updatingRgb = true;
        int[] values = {(customColor >> 16) & 255, (customColor >> 8) & 255, customColor & 255};
        int[] labels = {R.string.red_value, R.string.green_value, R.string.blue_value};
        for (int i = 0; i < 3; i++) {
            rgbSliders[i].setProgress(values[i]);
            rgbLabels[i].setText(getString(labels[i], values[i]));
        }
        if (replaceDraft || !hexDraftDirty) {
            hexEditor.setText(ClockPalette.hex(customColor));
            hexEditor.setError(null);
            hexHint.setText(R.string.rgb_hint);
        }
        updatingRgb = false;
    }

    private boolean isCustomColor() {
        return ClockPalette.CUSTOM_ID.equals(colorId);
    }

    private boolean isEditingColor() {
        return controls != null && controls.getVisibility() == View.VISIBLE
                && isCustomColor() && hexEditor != null
                && (hexEditor.hasFocus() || hexDraftDirty || keyboardInset > 0);
    }

    private void finishHexEditing() {
        if (hexEditor == null) {
            return;
        }
        InputMethodManager ime = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (ime != null) {
            ime.hideSoftInputFromWindow(hexEditor.getWindowToken(), 0);
        }
        hexEditor.clearFocus();
        if (root != null) {
            root.requestFocus();
        }
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private TextView label(String text, float sizeSp) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sizeSp);
        view.setTextColor(0xffe0e0e0);
        return view;
    }

    private TextView rowLabel(String text) {
        TextView label = label(text, 14f);
        label.setMinWidth(dp(84));
        return label;
    }

    private Button button(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14f);
        button.setTextColor(UI_ACCENT);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(dp(64));
        button.setMinimumWidth(dp(64));
        button.setPadding(dp(10), 0, dp(10), 0);
        return button;
    }

    private SeekBar slider(String description, int max, int accent) {
        SeekBar slider = new SeekBar(this);
        slider.setContentDescription(description);
        slider.setMax(max);
        slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setThumbTintList(ColorStateList.valueOf(accent));
        slider.setMinimumHeight(dp(48));
        return slider;
    }

    private void updateSizeControls() {
        if (sizeSlider == null || sizeLabel == null) {
            return;
        }
        int percent = Math.round(clock.getUserScale() * 100f);
        sizeLabel.setText(getString(R.string.size_percent, percent));
        sizeSlider.setProgress(percent - Math.round(ClockGeometry.MIN_SCALE * 100f));
    }

    private void saveScale() {
        preferences.edit().putFloat(KEY_SCALE, clock.getUserScale()).apply();
    }

    private void updateGlowLabel() {
        int percent = Math.round(clock.getGlowAmount() * 100f);
        glowLabel.setText(percent == 0 ? getString(R.string.glow_off)
                : getString(R.string.glow_percent, percent));
    }

    private void updateGlowControls() {
        if (glowSlider == null || glowLabel == null) {
            return;
        }
        updateGlowLabel();
        glowSlider.setProgress(Math.round(clock.getGlowAmount() * 100f));
    }

    private void saveGlow() {
        preferences.edit().putFloat(KEY_GLOW, clock.getGlowAmount()).apply();
    }

    /** The override belongs to this app window, never to the phone's settings. */
    private void refreshSunBrightness(long now) {
        handler.removeCallbacks(sunBrightnessChange);
        SunSchedule.State state = sunBrightnessEnabled ? SunSchedule.at(now) : null;
        float brightness = resumed && state != null
                ? (state.isDaytime ? SunSchedule.DAY_BRIGHTNESS : SunSchedule.NIGHT_BRIGHTNESS)
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        setWindowBrightness(getWindow(), brightness);
        if (colorPicker != null) {
            setWindowBrightness(colorPicker.getWindow(), brightness);
        }
        updateSunBrightnessStatus(state);
        if (resumed && state != null) {
            // Handler uses monotonic time; wall-clock/timezone broadcasts and
            // the minute ticker recompute this delay if the phone time changes.
            long delay = Math.max(1L, state.nextChangeMillis - System.currentTimeMillis());
            handler.postDelayed(sunBrightnessChange, delay);
        }
    }

    private void updateSunBrightnessStatus(SunSchedule.State state) {
        if (sunBrightnessStatus == null) {
            return;
        }
        String text;
        if (state == null) {
            text = getString(R.string.sun_brightness_disabled);
        } else {
            String phase = getString(state.isDaytime ? R.string.sun_brightness_day
                    : R.string.sun_brightness_night);
            text = getString(R.string.sun_brightness_status, phase,
                    sunTimeFormat.format(new Date(state.sunriseMillis)),
                    sunTimeFormat.format(new Date(state.sunsetMillis)));
        }
        if (!text.contentEquals(sunBrightnessStatus.getText())) {
            sunBrightnessStatus.setText(text);
        }
    }

    private static void setWindowBrightness(Window window, float brightness) {
        if (window == null) {
            return;
        }
        WindowManager.LayoutParams attributes = window.getAttributes();
        if (attributes.screenBrightness != brightness) {
            attributes.screenBrightness = brightness;
            window.setAttributes(attributes);
        }
    }

    private void setControlsVisible(boolean visible) {
        if (!visible) {
            dismissColorPicker();
            finishHexEditing();
        }
        controls.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            updateSizeControls();
            updateGlowControls();
            refreshSunBrightness(System.currentTimeMillis());
            controls.post(new Runnable() {
                @Override
                public void run() {
                    updateClockInset();
                }
            });
            scheduleControlsHide();
        } else {
            handler.removeCallbacks(hideControls);
            clock.setReservedBottom(0f);
        }
        enterImmersiveMode();
    }

    private void updateClockInset() {
        clock.setReservedBottom(controls.getVisibility() == View.VISIBLE
                ? controls.getHeight() + dp(20) + keyboardInset : 0f);
    }

    private void scheduleControlsHide() {
        handler.removeCallbacks(hideControls);
        AccessibilityManager accessibility = (AccessibilityManager)
                getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) {
            return;
        }
        if (isEditingColor() || isColorPickerOpen() || touchInProgress || !hasWindowFocus()) {
            return;
        }
        if (controls != null && controls.getVisibility() == View.VISIBLE && resumed) {
            handler.postDelayed(hideControls, CONTROLS_TIMEOUT_MS);
        }
    }

    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private void restartTicker() {
        handler.removeCallbacks(ticker);
        if (resumed) {
            handler.post(ticker);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            filter.addAction(Intent.ACTION_DATE_CHANGED);
            registerReceiver(clockChangeReceiver, filter);
            receiverRegistered = true;
        }
        clock.refreshTimeZone();
        refreshSunBrightness(System.currentTimeMillis());
        restartTicker();
        enterImmersiveMode();
        scheduleControlsHide();
    }

    @Override
    protected void onPause() {
        resumed = false;
        dismissColorPicker();
        touchInProgress = false;
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(sunBrightnessChange);
        handler.removeCallbacks(hideControls);
        handler.removeCallbacks(restoreImmersive);
        if (receiverRegistered) {
            unregisterReceiver(clockChangeReceiver);
            receiverRegistered = false;
        }
        saveScale();
        saveGlow();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setWindowBrightness(getWindow(), WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dismissColorPicker();
        handler.removeCallbacksAndMessages(null);
        setWindowBrightness(getWindow(), WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
        if (root != null && root.getViewTreeObserver().isAlive()) {
            root.getViewTreeObserver().removeOnGlobalLayoutListener(keyboardLayoutListener);
        }
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            if (resumed) {
                refreshSunBrightness(System.currentTimeMillis());
            }
            if (!isEditingColor()) {
                enterImmersiveMode();
            }
            scheduleControlsHide();
        } else {
            handler.removeCallbacks(hideControls);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        refreshSunBrightness(System.currentTimeMillis());
        controls.requestLayout();
        if (isColorPickerOpen()) {
            colorPicker.getWindow().getDecorView().post(new Runnable() {
                @Override
                public void run() {
                    fitColorPicker();
                }
            });
        }
        if (!isEditingColor()) {
            enterImmersiveMode();
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            touchInProgress = true;
            handler.removeCallbacks(hideControls);
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            touchInProgress = false;
            scheduleControlsHide();
        }
        return handled;
    }

    @Override
    public void onBackPressed() {
        if (isColorPickerOpen()) {
            dismissColorPicker();
        } else if (hexEditor != null && hexEditor.hasFocus()) {
            finishHexEditing();
            enterImmersiveMode();
        } else if (controls.getVisibility() == View.VISIBLE) {
            setControlsVisible(false);
        } else {
            super.onBackPressed();
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Settings remain scrollable at larger system fonts and while the IME is shown. */
    private static final class PanelScrollView extends ScrollView {
        PanelScrollView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int available = Math.max(0, MeasureSpec.getSize(heightMeasureSpec));
            int maxHeight = Math.round(getResources().getDisplayMetrics().heightPixels * 0.60f);
            super.onMeasure(widthMeasureSpec,
                    MeasureSpec.makeMeasureSpec(Math.min(available, maxHeight), MeasureSpec.AT_MOST));
        }
    }
}
