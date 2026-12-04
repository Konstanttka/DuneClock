package com.duneclock.screensaver;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.View;
import java.util.Calendar;
import java.util.Locale;
import java.util.Random;

public class DuneDreamService extends DreamService {
    public static final String PREFS_NAME = "DuneClockPrefs";
    public static final String KEY_FONT_SIZE = "font_size";
    public static final String KEY_SPEED = "speed";
    public static final String KEY_BRIGHTNESS = "brightness";

    public static final int DEFAULT_FONT_SIZE = 325;
    public static final float DEFAULT_SPEED = 0.88f;
    public static final int DEFAULT_BRIGHTNESS = 150;

    private BouncingClockView clockView;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            setInteractive(false);
            setFullscreen(true);
            clockView = new BouncingClockView(this);
            setContentView(clockView);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (clockView != null) {
            clockView.startAnimationLoop();
        }
    }

    @Override
    public void onDreamingStopped() {
        super.onDreamingStopped();
        if (clockView != null) {
            clockView.stopAnimationLoop();
        }
    }

    public static class BouncingClockView extends View {
        private final Paint mainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint secPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Rect mainBounds = new Rect();
        private final Rect colonBounds = new Rect();
        private final Rect secBounds = new Rect();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Calendar calendar = Calendar.getInstance();

        private float x = -1f, y = -1f;
        private float vx = DEFAULT_SPEED;
        private float vy = DEFAULT_SPEED;
        private int currentBrightness = DEFAULT_BRIGHTNESS;
        private boolean running = false;

        private final Runnable frameRunnable = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                invalidate();
                handler.postDelayed(this, 16);
            }
        };

        public BouncingClockView(Context context) {
            super(context);
            Typeface boldTypeface = Typeface.create("sans-serif", Typeface.BOLD);
            mainPaint.setTypeface(boldTypeface);
            dotPaint.setTypeface(boldTypeface);
            secPaint.setTypeface(boldTypeface);
            reloadPreferences(context);
        }

        public void reloadPreferences(Context context) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int fontSize = prefs.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE);
            float speed = prefs.getFloat(KEY_SPEED, DEFAULT_SPEED);
            int brightness = prefs.getInt(KEY_BRIGHTNESS, DEFAULT_BRIGHTNESS);

            if (brightness < 30) brightness = 30;
            if (brightness > 255) brightness = 255;

            currentBrightness = brightness;
            int color = Color.rgb(brightness, brightness, brightness);

            mainPaint.setTextSize((float) fontSize);
            mainPaint.setColor(color);

            dotPaint.setTextSize((float) fontSize);
            dotPaint.setColor(color);

            secPaint.setTextSize(fontSize / 3f);
            secPaint.setColor(color);

            float dirX = (vx < 0) ? -1f : 1f;
            float dirY = (vy < 0) ? -1f : 1f;
            vx = dirX * speed;
            vy = dirY * speed;
            invalidate();
        }

        public void startAnimationLoop() {
            if (!running) {
                running = true;
                handler.removeCallbacks(frameRunnable);
                handler.post(frameRunnable);
            }
        }

        public void stopAnimationLoop() {
            running = false;
            handler.removeCallbacks(frameRunnable);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startAnimationLoop();
        }

        @Override
        protected void onDetachedFromWindow() {
            stopAnimationLoop();
            super.onDetachedFromWindow();
        }

        /**
         * Вычисляет множитель яркости (от 0.0 до 1.0) с коротким плавным фронтом
         * нарастания и затухания (160 мс), чтобы исключить резкое мерцание.
         */
        private float computeSmoothPulse(int millis) {
            final float fadeMs = 160f;
            if (millis < fadeMs) {
                float t = millis / fadeMs;
                return t * t * (3f - 2f * t);
            } else if (millis < 500f) {
                return 1f;
            } else if (millis < 500f + fadeMs) {
                float t = 1f - (millis - 500f) / fadeMs;
                return t * t * (3f - 2f * t);
            } else {
                return 0f;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            calendar.setTimeInMillis(System.currentTimeMillis());
            int hour = calendar.get(Calendar.HOUR_OF_DAY);
            int minute = calendar.get(Calendar.MINUTE);
            int second = calendar.get(Calendar.SECOND);
            int millis = calendar.get(Calendar.MILLISECOND);

            String hourStr = String.format(Locale.US, "%d", hour);
            String minStr = String.format(Locale.US, "%02d", minute);
            String secStr = String.format(Locale.US, "%02d", second);
            String fullMainStr = hourStr + ":" + minStr;

            mainPaint.getTextBounds(fullMainStr, 0, fullMainStr.length(), mainBounds);
            mainPaint.getTextBounds(":", 0, 1, colonBounds);
            secPaint.getTextBounds("00", 0, 2, secBounds);

            float hourWidth = mainPaint.measureText(hourStr);
            float colonWidth = mainPaint.measureText(":");
            float minWidth = mainPaint.measureText(minStr);
            float secGap = mainPaint.getTextSize() * 0.08f;
            float secWidth = secPaint.measureText(secStr);

            float totalWidth = hourWidth + colonWidth + minWidth + secGap + secWidth;
            float textHeight = mainBounds.height();

            if (x < 0f || y < 0f) {
                Random r = new Random();
                int maxX = Math.max(1, (int) (w - totalWidth));
                int maxY = Math.max(1, (int) (h - textHeight));
                x = r.nextInt(maxX);
                y = textHeight + r.nextInt(maxY);
            }

            x += vx;
            y += vy;

            if (x <= 0f) {
                x = 0f;
                vx = Math.abs(vx);
            } else if (x + totalWidth >= w) {
                x = Math.max(0f, w - totalWidth);
                vx = -Math.abs(vx);
            }

            if (y - textHeight <= 0f) {
                y = textHeight;
                vy = Math.abs(vy);
            } else if (y >= h) {
                y = h;
                vy = -Math.abs(vy);
            }

            // 1. Часы
            canvas.drawText(hourStr, x, y, mainPaint);

            // 2. Двоеточие с коротким плавным фронтом вспыхивания и погасания
            float pulse = computeSmoothPulse(millis);
            float topFactor = (second < 30) ? pulse : 1f;
            float bottomFactor = (second < 30) ? 1f : pulse;

            float colonX = x + hourWidth;
            float midY = y + (colonBounds.top + colonBounds.bottom) / 2f;

            if (topFactor > 0.01f) {
                int bTop = Math.round(currentBrightness * topFactor);
                dotPaint.setColor(Color.rgb(bTop, bTop, bTop));
                canvas.save();
                canvas.clipRect(colonX - 20f, y + colonBounds.top - 40f, colonX + colonWidth + 20f, midY);
                canvas.drawText(":", colonX, y, dotPaint);
                canvas.restore();
            }

            if (bottomFactor > 0.01f) {
                int bBot = Math.round(currentBrightness * bottomFactor);
                dotPaint.setColor(Color.rgb(bBot, bBot, bBot));
                canvas.save();
                canvas.clipRect(colonX - 20f, midY, colonX + colonWidth + 20f, y + colonBounds.bottom + 40f);
                canvas.drawText(":", colonX, y, dotPaint);
                canvas.restore();
            }

            // 3. Минуты
            float minX = colonX + colonWidth;
            canvas.drawText(minStr, minX, y, mainPaint);

            // 4. Секунды (1/3 от основного шрифта)
            float secX = minX + minWidth + secGap;
            canvas.drawText(secStr, secX, y, secPaint);
        }
    }
}
