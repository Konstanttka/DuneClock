package com.duneclock.screensaver;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public class PreviewActivity extends Activity {
    private boolean isTesting = false;
    private DuneDreamService.BouncingClockView testView;

    // Индексы шкалы времени ночного режима: 0 = 15:00, 18 = 09:00 утра
    private static final int TOTAL_NIGHT_STEPS = 18;
    private int startIdx = 8; // 23:00
    private int endIdx = 16;  // 07:00

    private boolean isCompact = false;
    private int screenW = 1280;
    private int screenH = 720;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showSettingsScreen();
    }

    private int indexToHour(int idx) {
        return (15 + idx) % 24;
    }

    private int hourToIndex(int hour) {
        if (hour >= 15 && hour <= 23) return hour - 15;
        if (hour >= 0 && hour <= 9) return hour + 9;
        return 8;
    }

    private StateListDrawable createFocusButtonBg(int normalColor, int focusedColor, int borderColor, int radiusPx) {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(focusedColor);
        focused.setCornerRadius(radiusPx);
        focused.setStroke(4, Color.WHITE);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(normalColor);
        normal.setCornerRadius(radiusPx);
        normal.setStroke(2, borderColor);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    private StateListDrawable createFocusRowBg() {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#2A3B4D"));
        focused.setCornerRadius(10);
        focused.setStroke(3, Color.parseColor("#1E88E5"));

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.TRANSPARENT);
        normal.setCornerRadius(10);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    /**
     * TextView с Gravity.CENTER и нулевыми отступами вместо Button —
     * гарантирует идеальное центрирование символов «−» и «+» на любом экране.
     */
    private TextView createStepButton(String symbol, int borderColor, float textSp) {
        TextView btn = new TextView(this);
        btn.setId(View.generateViewId());
        btn.setText(symbol);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setIncludeFontPadding(false);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(false);
        btn.setPadding(0, 0, 0, 0);
        btn.setBackground(createFocusButtonBg(
                Color.parseColor("#2E2E2E"),
                Color.parseColor("#1E88E5"),
                borderColor,
                10
        ));
        return btn;
    }

    private CheckBox createStyledCheckBox(String text, boolean checked, float textSp, int padV) {
        CheckBox cb = new CheckBox(this);
        cb.setId(View.generateViewId());
        cb.setText("  " + text);
        cb.setChecked(checked);
        cb.setTextColor(Color.parseColor("#E0E0E0"));
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        cb.setFocusable(true);
        cb.setFocusableInTouchMode(false);
        cb.setPadding(12, padV, 12, padV);
        cb.setBackground(createFocusRowBg());
        return cb;
    }

    private FrameLayout wrapSeekBarWithCenterMark(final SeekBar seekBar, final float defaultRatio, int heightPx) {
        FrameLayout wrapper = new FrameLayout(this);

        View tickView = new View(this) {
            private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int padLeft = seekBar.getPaddingLeft();
                int padRight = seekBar.getPaddingRight();
                int trackWidth = getWidth() - padLeft - padRight;
                if (trackWidth <= 0) return;

                float tickX = padLeft + trackWidth * defaultRatio;
                tickPaint.setColor(Color.WHITE);
                tickPaint.setStrokeWidth(3.5f);

                float tickLen = Math.max(8f, getHeight() * 0.22f);
                canvas.drawLine(tickX, 0f, tickX, tickLen, tickPaint);
                canvas.drawLine(tickX, getHeight() - tickLen, tickX, getHeight(), tickPaint);
            }
        };

        FrameLayout.LayoutParams tickLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                heightPx
        );
        wrapper.addView(tickView, tickLp);

        FrameLayout.LayoutParams seekLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        seekLp.gravity = Gravity.CENTER_VERTICAL;
        wrapper.addView(seekBar, seekLp);

        return wrapper;
    }

    private int stepWithCenterSnap(int current, int delta, int min, int max, int center) {
        int next = current + delta;
        if (next < min) next = min;
        if (next > max) next = max;
        if ((current < center && next > center) || (current > center && next < center)) {
            return center;
        }
        return next;
    }

    private class DualHourRangeView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint startThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint endThumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private int draggingThumb = 0;
        private Runnable onChangedCallback;

        public DualHourRangeView(android.content.Context context) {
            super(context);
            trackPaint.setColor(Color.parseColor("#4A4A4A"));
            trackPaint.setStrokeWidth(7f);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);

            activePaint.setColor(Color.parseColor("#FFB300"));
            activePaint.setStrokeWidth(9f);
            activePaint.setStrokeCap(Paint.Cap.ROUND);

            tickPaint.setColor(Color.parseColor("#9E9E9E"));
            tickPaint.setStrokeWidth(2f);

            textPaint.setColor(Color.parseColor("#B0B0B0"));
            textPaint.setTextSize(isCompact ? 14f : 17f);
            textPaint.setTextAlign(Paint.Align.CENTER);

            startThumbPaint.setColor(Color.parseColor("#2196F3")); // Синий маркер включения
            endThumbPaint.setColor(Color.parseColor("#FF7043"));   // Оранжевый маркер выключения

            borderPaint.setColor(Color.WHITE);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(2.5f);
        }

        public void setOnChangedCallback(Runnable cb) {
            this.onChangedCallback = cb;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float pad = 18f;
            float w = getWidth() - 2f * pad;
            if (w <= 0) return;

            float trackY = isCompact ? 18f : 22f;
            float stepW = w / TOTAL_NIGHT_STEPS;

            canvas.drawLine(pad, trackY, pad + w, trackY, trackPaint);

            for (int i = 0; i <= TOTAL_NIGHT_STEPS; i++) {
                float tx = pad + i * stepW;
                boolean isMajor = (i % 3 == 0);
                float tickLen = isMajor ? (isCompact ? 9f : 11f) : 5f;
                canvas.drawLine(tx, trackY + 8f, tx, trackY + 8f + tickLen, tickPaint);
                if (isMajor) {
                    int h = indexToHour(i);
                    canvas.drawText(String.format(java.util.Locale.US, "%02d", h), tx, trackY + (isCompact ? 31f : 37f), textPaint);
                }
            }

            float startX = pad + startIdx * stepW;
            float endX = pad + endIdx * stepW;

            canvas.drawLine(startX, trackY, endX, trackY, activePaint);

            float radius = isCompact ? 11f : 13f;
            canvas.drawCircle(startX, trackY, radius, startThumbPaint);
            canvas.drawCircle(startX, trackY, radius, borderPaint);

            canvas.drawCircle(endX, trackY, radius, endThumbPaint);
            canvas.drawCircle(endX, trackY, radius, borderPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float pad = 18f;
            float w = getWidth() - 2f * pad;
            if (w <= 0) return false;
            float stepW = w / TOTAL_NIGHT_STEPS;
            float x = event.getX();

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    float startX = pad + startIdx * stepW;
                    float endX = pad + endIdx * stepW;
                    if (Math.abs(x - startX) <= Math.abs(x - endX)) {
                        draggingThumb = 1;
                    } else {
                        draggingThumb = 2;
                    }
                    updateFromTouch(x, pad, stepW);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (draggingThumb != 0) {
                        updateFromTouch(x, pad, stepW);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    draggingThumb = 0;
                    return true;
            }
            return super.onTouchEvent(event);
        }

        private void updateFromTouch(float x, float pad, float stepW) {
            int idx = Math.round((x - pad) / stepW);
            if (idx < 0) idx = 0;
            if (idx > TOTAL_NIGHT_STEPS) idx = TOTAL_NIGHT_STEPS;
            if (draggingThumb == 1) {
                if (idx >= endIdx) idx = Math.max(0, endIdx - 1);
                if (startIdx != idx) {
                    startIdx = idx;
                    invalidate();
                    if (onChangedCallback != null) onChangedCallback.run();
                }
            } else if (draggingThumb == 2) {
                if (idx <= startIdx) idx = Math.min(TOTAL_NIGHT_STEPS, startIdx + 1);
                if (endIdx != idx) {
                    endIdx = idx;
                    invalidate();
                    if (onChangedCallback != null) onChangedCallback.run();
                }
            }
        }
    }

    private void showSettingsScreen() {
        isTesting = false;
        if (testView != null) {
            testView.stopAnimationLoop();
            testView = null;
        }

        // Измеряем экран для адаптивной компоновки (планшет / ТВ)
        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        isCompact = (screenH < 880);

        final int cardWidth = Math.min(Math.round(screenW * 0.86f), 1120);
        final float titleSp = isCompact ? 21f : 26f;
        final float labelSp = isCompact ? 14.5f : 17.5f;
        final float btnTextSp = isCompact ? 17f : 20f;
        final float bottomBtnSp = isCompact ? 16f : 19f;

        final int stepBtnW = isCompact ? 50 : 62;
        final int stepBtnH = isCompact ? 38 : 48;
        final int smallBtnW = isCompact ? 42 : 52;
        final int smallBtnH = isCompact ? 38 : 48;

        final int rowGap = isCompact ? 6 : 14;
        final int topMarginRow = isCompact ? 2 : 6;
        final int checkPadV = isCompact ? 4 : 9;
        final int cardPadV = isCompact ? 12 : 20;
        final int cardPadH = isCompact ? 22 : 32;
        final int rootPadV = isCompact ? 10 : 22;

        final SharedPreferences prefs = getSharedPreferences(DuneDreamService.PREFS_NAME, MODE_PRIVATE);

        // 1. Размер шрифта
        final int minSize = Math.round(DuneDreamService.DEFAULT_FONT_SIZE * 0.50f);
        final int maxSize = Math.round(DuneDreamService.DEFAULT_FONT_SIZE * 1.50f);
        final int defaultSizeProgress = DuneDreamService.DEFAULT_FONT_SIZE - minSize;
        final int maxSizeProgress = maxSize - minSize;
        final int stepSize = 16;

        int savedSize = prefs.getInt(DuneDreamService.KEY_FONT_SIZE, DuneDreamService.DEFAULT_FONT_SIZE);
        if (savedSize < minSize) savedSize = minSize;
        if (savedSize > maxSize) savedSize = maxSize;

        // 2. Скорость движения
        final float minSpeed = DuneDreamService.DEFAULT_SPEED * 0.50f;
        final float maxSpeed = DuneDreamService.DEFAULT_SPEED * 1.50f;
        final int defaultSpeedProgress = 50;
        final int stepSpeedPct = 5;

        float savedSpeed = prefs.getFloat(DuneDreamService.KEY_SPEED, DuneDreamService.DEFAULT_SPEED);
        if (savedSpeed < minSpeed) savedSpeed = minSpeed;
        if (savedSpeed > maxSpeed) savedSpeed = maxSpeed;

        // 3. Яркость днём / обычная
        final int minBright = 40;
        final int maxBright = 255;
        final int defaultBrightProgress = DuneDreamService.DEFAULT_BRIGHTNESS - minBright;
        final int maxBrightProgress = maxBright - minBright;
        final int stepBright = 15;

        int savedBright = prefs.getInt(DuneDreamService.KEY_BRIGHTNESS, DuneDreamService.DEFAULT_BRIGHTNESS);
        if (savedBright < minBright) savedBright = minBright;
        if (savedBright > maxBright) savedBright = maxBright;

        // 4. Ночной режим
        boolean savedNightEnabled = prefs.getBoolean(DuneDreamService.KEY_NIGHT_ENABLED, DuneDreamService.DEFAULT_NIGHT_ENABLED);
        int savedStartHour = prefs.getInt(DuneDreamService.KEY_NIGHT_START_HOUR, DuneDreamService.DEFAULT_NIGHT_START_HOUR);
        int savedEndHour = prefs.getInt(DuneDreamService.KEY_NIGHT_END_HOUR, DuneDreamService.DEFAULT_NIGHT_END_HOUR);
        startIdx = hourToIndex(savedStartHour);
        endIdx = hourToIndex(savedEndHour);
        if (endIdx <= startIdx) {
            startIdx = 8; // 23:00
            endIdx = 16;  // 07:00
        }

        final int minNightBright = 13;  // ~5%
        final int maxNightBright = 153; // ~60%
        final int defaultNightBrightProgress = DuneDreamService.DEFAULT_NIGHT_BRIGHTNESS - minNightBright;
        final int maxNightBrightProgress = maxNightBright - minNightBright;
        final int stepNightBright = 8;

        int savedNightBright = prefs.getInt(DuneDreamService.KEY_NIGHT_BRIGHTNESS, DuneDreamService.DEFAULT_NIGHT_BRIGHTNESS);
        if (savedNightBright < minNightBright) savedNightBright = minNightBright;
        if (savedNightBright > maxNightBright) savedNightBright = maxNightBright;

        // 5. Чекбоксы точек и секунд
        boolean savedBlinkDots = prefs.getBoolean(DuneDreamService.KEY_BLINK_DOTS, DuneDreamService.DEFAULT_BLINK_DOTS);
        boolean savedShowSeconds = prefs.getBoolean(DuneDreamService.KEY_SHOW_SECONDS, DuneDreamService.DEFAULT_SHOW_SECONDS);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.parseColor("#121212"));
        scrollView.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(24, rootPadV, 24, rootPadV);

        TextView title = new TextView(this);
        title.setText("Параметры");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSp);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        titleParams.bottomMargin = isCompact ? 8 : 16;
        root.addView(title, titleParams);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(cardPadH, cardPadV, cardPadH, cardPadV);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#1E1E1E"));
        cardBg.setCornerRadius(14);
        card.setBackground(cardBg);

        int defaultBorder = Color.parseColor("#555555");
        int startBorder = Color.parseColor("#2196F3"); // Синяя окантовка для кнопок начала ночи
        int endBorder = Color.parseColor("#FF7043");   // Оранжевая окантовка для кнопок конца ночи

        // --- 1. Размер шрифта ---
        final TextView sizeLabel = new TextView(this);
        sizeLabel.setTextColor(Color.parseColor("#E0E0E0"));
        sizeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        updateSizeLabel(sizeLabel, savedSize);
        card.addView(sizeLabel);

        final SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(maxSizeProgress);
        sizeSeek.setProgress(savedSize - minSize);
        sizeSeek.setFocusable(false);
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = minSize + progress;
                updateSizeLabel(sizeLabel, val);
                prefs.edit().putInt(DuneDreamService.KEY_FONT_SIZE, val).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        final TextView sizeMinus = createStepButton("−", defaultBorder, btnTextSp);
        sizeMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sizeSeek.setProgress(stepWithCenterSnap(sizeSeek.getProgress(), -stepSize, 0, maxSizeProgress, defaultSizeProgress));
            }
        });

        final TextView sizePlus = createStepButton("+", defaultBorder, btnTextSp);
        sizePlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sizeSeek.setProgress(stepWithCenterSnap(sizeSeek.getProgress(), stepSize, 0, maxSizeProgress, defaultSizeProgress));
            }
        });

        float sizeCenterRatio = (float) defaultSizeProgress / (float) maxSizeProgress;
        card.addView(
                createControlRow(sizeMinus, wrapSeekBarWithCenterMark(sizeSeek, sizeCenterRatio, stepBtnH), sizePlus, stepBtnW, stepBtnH),
                createRowParams(topMarginRow, rowGap)
        );

        // --- 2. Скорость движения ---
        final TextView speedLabel = new TextView(this);
        speedLabel.setTextColor(Color.parseColor("#E0E0E0"));
        speedLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        updateSpeedLabel(speedLabel, savedSpeed);
        card.addView(speedLabel);

        final SeekBar speedSeek = new SeekBar(this);
        speedSeek.setMax(100);
        speedSeek.setProgress(Math.round(((savedSpeed - minSpeed) / (maxSpeed - minSpeed)) * 100f));
        speedSeek.setFocusable(false);
        speedSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float val = (progress == defaultSpeedProgress)
                        ? DuneDreamService.DEFAULT_SPEED
                        : minSpeed + ((maxSpeed - minSpeed) * progress / 100f);
                updateSpeedLabel(speedLabel, val);
                prefs.edit().putFloat(DuneDreamService.KEY_SPEED, val).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        final TextView speedMinus = createStepButton("−", defaultBorder, btnTextSp);
        speedMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speedSeek.setProgress(stepWithCenterSnap(speedSeek.getProgress(), -stepSpeedPct, 0, 100, defaultSpeedProgress));
            }
        });

        final TextView speedPlus = createStepButton("+", defaultBorder, btnTextSp);
        speedPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speedSeek.setProgress(stepWithCenterSnap(speedSeek.getProgress(), stepSpeedPct, 0, 100, defaultSpeedProgress));
            }
        });

        card.addView(
                createControlRow(speedMinus, wrapSeekBarWithCenterMark(speedSeek, 0.50f, stepBtnH), speedPlus, stepBtnW, stepBtnH),
                createRowParams(topMarginRow, rowGap)
        );

        // --- 3. Яркость цифр / Яркость днём ---
        final CheckBox nightCheck = createStyledCheckBox("Ночной режим", savedNightEnabled, labelSp, checkPadV);

        final TextView brightLabel = new TextView(this);
        brightLabel.setTextColor(Color.parseColor("#E0E0E0"));
        brightLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        updateBrightLabel(brightLabel, savedBright, savedNightEnabled);
        card.addView(brightLabel);

        final SeekBar brightSeek = new SeekBar(this);
        brightSeek.setMax(maxBrightProgress);
        brightSeek.setProgress(savedBright - minBright);
        brightSeek.setFocusable(false);
        brightSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = minBright + progress;
                updateBrightLabel(brightLabel, val, nightCheck.isChecked());
                prefs.edit().putInt(DuneDreamService.KEY_BRIGHTNESS, val).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        final TextView brightMinus = createStepButton("−", defaultBorder, btnTextSp);
        brightMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                brightSeek.setProgress(stepWithCenterSnap(brightSeek.getProgress(), -stepBright, 0, maxBrightProgress, defaultBrightProgress));
            }
        });

        final TextView brightPlus = createStepButton("+", defaultBorder, btnTextSp);
        brightPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                brightSeek.setProgress(stepWithCenterSnap(brightSeek.getProgress(), stepBright, 0, maxBrightProgress, defaultBrightProgress));
            }
        });

        float brightCenterRatio = (float) defaultBrightProgress / (float) maxBrightProgress;
        card.addView(
                createControlRow(brightMinus, wrapSeekBarWithCenterMark(brightSeek, brightCenterRatio, stepBtnH), brightPlus, stepBtnW, stepBtnH),
                createRowParams(topMarginRow, isCompact ? 4 : 8)
        );

        // --- 4. Чекбокс "Ночной режим" ---
        LinearLayout.LayoutParams nightCheckLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        nightCheckLp.bottomMargin = isCompact ? 4 : 6;
        card.addView(nightCheck, nightCheckLp);

        // --- Контейнер ночных настроек (раскрывается при включении чекбокса) ---
        final LinearLayout nightContainer = new LinearLayout(this);
        nightContainer.setOrientation(LinearLayout.VERTICAL);
        nightContainer.setPadding(isCompact ? 12 : 16, isCompact ? 8 : 10, isCompact ? 12 : 16, isCompact ? 8 : 10);
        GradientDrawable nightBg = new GradientDrawable();
        nightBg.setColor(Color.parseColor("#161A20"));
        nightBg.setCornerRadius(10);
        nightBg.setStroke(1, Color.parseColor("#2E3744"));
        nightContainer.setBackground(nightBg);
        nightContainer.setVisibility(savedNightEnabled ? View.VISIBLE : View.GONE);

        // 4а. Время ночного режима
        final TextView nightTimeLabel = new TextView(this);
        nightTimeLabel.setTextColor(Color.parseColor("#E0E0E0"));
        nightTimeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        updateNightTimeLabel(nightTimeLabel);
        nightContainer.addView(nightTimeLabel);

        final DualHourRangeView dualRangeView = new DualHourRangeView(this);
        dualRangeView.setOnChangedCallback(new Runnable() {
            @Override
            public void run() {
                updateNightTimeLabel(nightTimeLabel);
                prefs.edit()
                        .putInt(DuneDreamService.KEY_NIGHT_START_HOUR, indexToHour(startIdx))
                        .putInt(DuneDreamService.KEY_NIGHT_END_HOUR, indexToHour(endIdx))
                        .apply();
            }
        });

        final TextView startMinus = createStepButton("−", startBorder, btnTextSp);
        startMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (startIdx > 0) {
                    startIdx--;
                    dualRangeView.invalidate();
                    updateNightTimeLabel(nightTimeLabel);
                    prefs.edit().putInt(DuneDreamService.KEY_NIGHT_START_HOUR, indexToHour(startIdx)).apply();
                }
            }
        });

        final TextView startPlus = createStepButton("+", startBorder, btnTextSp);
        startPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (startIdx < endIdx - 1) {
                    startIdx++;
                    dualRangeView.invalidate();
                    updateNightTimeLabel(nightTimeLabel);
                    prefs.edit().putInt(DuneDreamService.KEY_NIGHT_START_HOUR, indexToHour(startIdx)).apply();
                }
            }
        });

        final TextView endMinus = createStepButton("−", endBorder, btnTextSp);
        endMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (endIdx > startIdx + 1) {
                    endIdx--;
                    dualRangeView.invalidate();
                    updateNightTimeLabel(nightTimeLabel);
                    prefs.edit().putInt(DuneDreamService.KEY_NIGHT_END_HOUR, indexToHour(endIdx)).apply();
                }
            }
        });

        final TextView endPlus = createStepButton("+", endBorder, btnTextSp);
        endPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (endIdx < TOTAL_NIGHT_STEPS) {
                    endIdx++;
                    dualRangeView.invalidate();
                    updateNightTimeLabel(nightTimeLabel);
                    prefs.edit().putInt(DuneDreamService.KEY_NIGHT_END_HOUR, indexToHour(endIdx)).apply();
                }
            }
        });

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams smallBtnLp = new LinearLayout.LayoutParams(smallBtnW, smallBtnH);
        smallBtnLp.rightMargin = 5;
        timeRow.addView(startMinus, smallBtnLp);

        LinearLayout.LayoutParams smallBtnLp2 = new LinearLayout.LayoutParams(smallBtnW, smallBtnH);
        timeRow.addView(startPlus, smallBtnLp2);

        LinearLayout.LayoutParams rangeLp = new LinearLayout.LayoutParams(0, isCompact ? 54 : 64, 1.0f);
        rangeLp.leftMargin = 8;
        rangeLp.rightMargin = 8;
        timeRow.addView(dualRangeView, rangeLp);

        LinearLayout.LayoutParams smallBtnLp3 = new LinearLayout.LayoutParams(smallBtnW, smallBtnH);
        smallBtnLp3.rightMargin = 5;
        timeRow.addView(endMinus, smallBtnLp3);

        LinearLayout.LayoutParams smallBtnLp4 = new LinearLayout.LayoutParams(smallBtnW, smallBtnH);
        timeRow.addView(endPlus, smallBtnLp4);

        nightContainer.addView(timeRow, createRowParams(topMarginRow, isCompact ? 6 : 12));

        // 4б. Яркость ночного режима
        final TextView nightBrightLabel = new TextView(this);
        nightBrightLabel.setTextColor(Color.parseColor("#E0E0E0"));
        nightBrightLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);
        updateNightBrightLabel(nightBrightLabel, savedNightBright);
        nightContainer.addView(nightBrightLabel);

        final SeekBar nightBrightSeek = new SeekBar(this);
        nightBrightSeek.setMax(maxNightBrightProgress);
        nightBrightSeek.setProgress(savedNightBright - minNightBright);
        nightBrightSeek.setFocusable(false);
        nightBrightSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = minNightBright + progress;
                updateNightBrightLabel(nightBrightLabel, val);
                prefs.edit().putInt(DuneDreamService.KEY_NIGHT_BRIGHTNESS, val).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        final TextView nightBrightMinus = createStepButton("−", defaultBorder, btnTextSp);
        nightBrightMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                nightBrightSeek.setProgress(stepWithCenterSnap(nightBrightSeek.getProgress(), -stepNightBright, 0, maxNightBrightProgress, defaultNightBrightProgress));
            }
        });

        final TextView nightBrightPlus = createStepButton("+", defaultBorder, btnTextSp);
        nightBrightPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                nightBrightSeek.setProgress(stepWithCenterSnap(nightBrightSeek.getProgress(), stepNightBright, 0, maxNightBrightProgress, defaultNightBrightProgress));
            }
        });

        float nightBrightCenterRatio = (float) defaultNightBrightProgress / (float) maxNightBrightProgress;
        nightContainer.addView(
                createControlRow(nightBrightMinus, wrapSeekBarWithCenterMark(nightBrightSeek, nightBrightCenterRatio, stepBtnH), nightBrightPlus, stepBtnW, stepBtnH),
                createRowParams(topMarginRow, 2)
        );

        LinearLayout.LayoutParams nightContLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        nightContLp.bottomMargin = isCompact ? 4 : 8;
        card.addView(nightContainer, nightContLp);

        // --- 5. Старые чекбоксы: Мигание точек и Показывать секунды ---
        final CheckBox blinkDotsCheck = createStyledCheckBox("Мигание точек", savedBlinkDots, labelSp, checkPadV);
        blinkDotsCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(DuneDreamService.KEY_BLINK_DOTS, isChecked).apply();
            }
        });

        final CheckBox showSecondsCheck = createStyledCheckBox("Показывать секунды", savedShowSeconds, labelSp, checkPadV);
        showSecondsCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(DuneDreamService.KEY_SHOW_SECONDS, isChecked).apply();
            }
        });

        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        checkLp.bottomMargin = isCompact ? 2 : 4;
        card.addView(blinkDotsCheck, checkLp);

        LinearLayout.LayoutParams checkLp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        card.addView(showSecondsCheck, checkLp2);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                cardWidth,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = isCompact ? 10 : 18;
        root.addView(card, cardParams);

        // --- 6. Нижний ряд кнопок: Сброс и Тест скринсейвера ---
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER);

        final Button resetBtn = new Button(this);
        resetBtn.setId(View.generateViewId());
        resetBtn.setText("Сброс");
        resetBtn.setTextColor(Color.WHITE);
        resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, bottomBtnSp);
        resetBtn.setTypeface(Typeface.DEFAULT_BOLD);
        resetBtn.setPadding(isCompact ? 28 : 40, isCompact ? 10 : 14, isCompact ? 28 : 40, isCompact ? 10 : 14);
        resetBtn.setFocusable(true);
        resetBtn.setFocusableInTouchMode(false);
        resetBtn.setBackground(createFocusButtonBg(
                Color.parseColor("#2A2A2A"),
                Color.parseColor("#D32F2F"),
                defaultBorder,
                12
        ));
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sizeSeek.setProgress(defaultSizeProgress);
                speedSeek.setProgress(defaultSpeedProgress);
                brightSeek.setProgress(defaultBrightProgress);
                nightCheck.setChecked(DuneDreamService.DEFAULT_NIGHT_ENABLED);
                startIdx = hourToIndex(DuneDreamService.DEFAULT_NIGHT_START_HOUR);
                endIdx = hourToIndex(DuneDreamService.DEFAULT_NIGHT_END_HOUR);
                dualRangeView.invalidate();
                updateNightTimeLabel(nightTimeLabel);
                nightBrightSeek.setProgress(defaultNightBrightProgress);
                blinkDotsCheck.setChecked(DuneDreamService.DEFAULT_BLINK_DOTS);
                showSecondsCheck.setChecked(DuneDreamService.DEFAULT_SHOW_SECONDS);
                prefs.edit()
                        .putInt(DuneDreamService.KEY_NIGHT_START_HOUR, DuneDreamService.DEFAULT_NIGHT_START_HOUR)
                        .putInt(DuneDreamService.KEY_NIGHT_END_HOUR, DuneDreamService.DEFAULT_NIGHT_END_HOUR)
                        .apply();
            }
        });

        final Button testBtn = new Button(this);
        testBtn.setId(View.generateViewId());
        testBtn.setText("Тест скринсейвера");
        testBtn.setTextColor(Color.WHITE);
        testBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, bottomBtnSp);
        testBtn.setTypeface(Typeface.DEFAULT_BOLD);
        testBtn.setPadding(isCompact ? 32 : 48, isCompact ? 10 : 14, isCompact ? 32 : 48, isCompact ? 10 : 14);
        testBtn.setFocusable(true);
        testBtn.setFocusableInTouchMode(false);
        testBtn.setBackground(createFocusButtonBg(
                Color.parseColor("#2A2A2A"),
                Color.parseColor("#1E88E5"),
                defaultBorder,
                12
        ));
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startScreensaverTest();
            }
        });

        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        resetLp.rightMargin = 24;
        bottomRow.addView(resetBtn, resetLp);

        LinearLayout.LayoutParams testLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bottomRow.addView(testBtn, testLp);

        root.addView(bottomRow);

        // --- Динамическая настройка фокуса для пульта Zidoo ---
        final Runnable updateFocusLinks = new Runnable() {
            @Override
            public void run() {
                boolean nightOn = nightCheck.isChecked();
                if (nightOn) {
                    nightCheck.setNextFocusDownId(startMinus.getId());
                    startMinus.setNextFocusUpId(nightCheck.getId());
                    startPlus.setNextFocusUpId(nightCheck.getId());
                    endMinus.setNextFocusUpId(nightCheck.getId());
                    endPlus.setNextFocusUpId(nightCheck.getId());

                    nightBrightMinus.setNextFocusDownId(blinkDotsCheck.getId());
                    nightBrightPlus.setNextFocusDownId(blinkDotsCheck.getId());
                    blinkDotsCheck.setNextFocusUpId(nightBrightMinus.getId());
                } else {
                    nightCheck.setNextFocusDownId(blinkDotsCheck.getId());
                    blinkDotsCheck.setNextFocusUpId(nightCheck.getId());
                }
            }
        };

        nightCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(DuneDreamService.KEY_NIGHT_ENABLED, isChecked).apply();
                nightContainer.setVisibility(isChecked ? View.VISIBLE : View.GONE);
                updateBrightLabel(brightLabel, minBright + brightSeek.getProgress(), isChecked);
                updateFocusLinks.run();
            }
        });

        // Ряд 1: Размер
        sizeMinus.setNextFocusRightId(sizePlus.getId());
        sizeMinus.setNextFocusDownId(speedMinus.getId());
        sizePlus.setNextFocusLeftId(sizeMinus.getId());
        sizePlus.setNextFocusDownId(speedPlus.getId());

        // Ряд 2: Скорость
        speedMinus.setNextFocusUpId(sizeMinus.getId());
        speedMinus.setNextFocusRightId(speedPlus.getId());
        speedMinus.setNextFocusDownId(brightMinus.getId());
        speedPlus.setNextFocusUpId(sizePlus.getId());
        speedPlus.setNextFocusLeftId(speedMinus.getId());
        speedPlus.setNextFocusDownId(brightPlus.getId());

        // Ряд 3: Яркость днём / обычная
        brightMinus.setNextFocusUpId(speedMinus.getId());
        brightMinus.setNextFocusRightId(brightPlus.getId());
        brightMinus.setNextFocusDownId(nightCheck.getId());
        brightPlus.setNextFocusUpId(speedPlus.getId());
        brightPlus.setNextFocusLeftId(brightMinus.getId());
        brightPlus.setNextFocusDownId(nightCheck.getId());

        // Чекбокс Ночной режим
        nightCheck.setNextFocusUpId(brightMinus.getId());

        // Ряд ночного времени
        startMinus.setNextFocusRightId(startPlus.getId());
        startMinus.setNextFocusDownId(nightBrightMinus.getId());

        startPlus.setNextFocusLeftId(startMinus.getId());
        startPlus.setNextFocusRightId(endMinus.getId());
        startPlus.setNextFocusDownId(nightBrightMinus.getId());

        endMinus.setNextFocusLeftId(startPlus.getId());
        endMinus.setNextFocusRightId(endPlus.getId());
        endMinus.setNextFocusDownId(nightBrightPlus.getId());

        endPlus.setNextFocusLeftId(endMinus.getId());
        endPlus.setNextFocusDownId(nightBrightPlus.getId());

        // Ряд ночной яркости
        nightBrightMinus.setNextFocusUpId(startMinus.getId());
        nightBrightMinus.setNextFocusRightId(nightBrightPlus.getId());
        nightBrightPlus.setNextFocusUpId(endPlus.getId());
        nightBrightPlus.setNextFocusLeftId(nightBrightMinus.getId());

        // Старые чекбоксы и нижние кнопки
        blinkDotsCheck.setNextFocusDownId(showSecondsCheck.getId());

        showSecondsCheck.setNextFocusUpId(blinkDotsCheck.getId());
        showSecondsCheck.setNextFocusDownId(resetBtn.getId());

        resetBtn.setNextFocusUpId(showSecondsCheck.getId());
        resetBtn.setNextFocusRightId(testBtn.getId());
        testBtn.setNextFocusUpId(showSecondsCheck.getId());
        testBtn.setNextFocusLeftId(resetBtn.getId());

        updateFocusLinks.run();

        scrollView.addView(root);
        setContentView(scrollView);
        testBtn.requestFocus();
    }

    private LinearLayout.LayoutParams createRowParams(int topMargin, int bottomMargin) {
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = topMargin;
        rowParams.bottomMargin = bottomMargin;
        return rowParams;
    }

    private LinearLayout createControlRow(View minusBtn, View seekWrapper, View plusBtn, int btnW, int btnH) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(btnW, btnH);
        row.addView(minusBtn, btnLp);

        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1.0f
        );
        seekLp.leftMargin = 12;
        seekLp.rightMargin = 12;
        row.addView(seekWrapper, seekLp);

        row.addView(plusBtn, btnLp);
        return row;
    }

    private void updateSizeLabel(TextView label, int val) {
        int pct = Math.round(((val - DuneDreamService.DEFAULT_FONT_SIZE) * 100f) / DuneDreamService.DEFAULT_FONT_SIZE);
        String sign = pct > 0 ? "+" : "";
        label.setText("Размер шрифта: " + val + " (" + sign + pct + "%)");
    }

    private void updateSpeedLabel(TextView label, float val) {
        int pct = Math.round(((val - DuneDreamService.DEFAULT_SPEED) * 100f) / DuneDreamService.DEFAULT_SPEED);
        String sign = pct > 0 ? "+" : "";
        label.setText(String.format(java.util.Locale.US, "Скорость движения: %.2f (%s%d%%)", val, sign, pct));
    }

    private void updateBrightLabel(TextView label, int val, boolean nightEnabled) {
        int pct = Math.round((val * 100f) / 255f);
        String prefix = nightEnabled ? "Яркость днём: " : "Яркость цифр: ";
        label.setText(prefix + pct + "%");
    }

    private void updateNightTimeLabel(TextView label) {
        int hStart = indexToHour(startIdx);
        int hEnd = indexToHour(endIdx);
        label.setText(String.format(java.util.Locale.US, "Время ночного режима: с %02d:00 до %02d:00", hStart, hEnd));
    }

    private void updateNightBrightLabel(TextView label, int val) {
        int pct = Math.round((val * 100f) / 255f);
        label.setText("Яркость ночного режима: " + pct + "%");
    }

    private void startScreensaverTest() {
        isTesting = true;
        FrameLayout container = new FrameLayout(this);
        container.setBackgroundColor(Color.BLACK);

        testView = new DuneDreamService.BouncingClockView(this);
        testView.setKeepScreenOn(true);
        testView.setFocusable(true);
        testView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettingsScreen();
            }
        });

        container.addView(testView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(container);
        testView.requestFocus();
        testView.startAnimationLoop();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (isTesting) {
            showSettingsScreen();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (isTesting) {
            showSettingsScreen();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (testView != null) {
            testView.stopAnimationLoop();
        }
    }
}
