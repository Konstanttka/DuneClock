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
        private final Handler handler = new Handler(Looper.getMainLooper());

        private float x = -1f, y = -1f;
        private float vx = DEFAULT_SPEED;
        private float vy = DEFAULT_SPEED;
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

            int textColor = Color.rgb(brightness, brightness, brightness);
            mainPaint.setTextSize((float) fontSize);
            mainPaint.setColor(textColor);

            dotPaint.setTextSize((float) fontSize);
            dotPaint.setColor(textColor);

            secPaint.setTextSize((float) fontSize / 3f);
            secPaint.setColor(textColor);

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

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            Calendar cal = Calendar.getInstance();
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int minute = cal.get(Calendar.MINUTE);
            int second = cal.get(Calendar.SECOND);
            int millis = cal.get(Calendar.MILLISECOND);

            String hourStr = String.format(Locale.getDefault(), "%d", hour);
            String colonStr = ":";
            String minStr = String.format(Locale.getDefault(), "%02d", minute);
            String secStr = String.format(Locale.getDefault(), "%02d", second);
            String hmSample = hourStr + colonStr + minStr;

            mainPaint.getTextBounds(hmSample, 0, hmSample.length(), mainBounds);
            float textHeight = mainBounds.height();

            float hourWidth = mainPaint.measureText(hourStr);
            float colonWidth = mainPaint.measureText(colonStr);
            float minWidth = mainPaint.measureText(minStr);
            float secGap = mainPaint.getTextSize() * 0.08f;
            float secWidth = secPaint.measureText(secStr);

            float totalWidth = hourWidth + colonWidth + minWidth + secGap + secWidth;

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

            // Рисуем часы
            canvas.drawText(hourStr, x, y, mainPaint);

            // Логика мигания точек двоеточия в такт секундам (500 мс горит, 500 мс погашена)
            boolean pulseOn = millis < 500;
            boolean topDotVisible;
            boolean bottomDotVisible;

            if (second < 30) {
                // 00..29 сек: верхняя точка мигает, нижняя горит
                topDotVisible = pulseOn;
                bottomDotVisible = true;
            } else {
                // 30..59 сек: верхняя точка горит, нижняя мигает
                topDotVisible = true;
                bottomDotVisible = pulseOn;
            }

            mainPaint.getTextBounds(colonStr, 0, 1, colonBounds);
            float colonX = x + hourWidth;
            float colonTop = y + colonBounds.top;
            float colonBottom = y + colonBounds.bottom;
            float colonMidY = (colonTop + colonBottom) / 2f;

            if (topDotVisible) {
                canvas.save();
                canvas.clipRect(colonX - 10f, colonTop - 20f, colonX + colonWidth + 10f, colonMidY);
                canvas.drawText(colonStr, colonX, y, dotPaint);
                canvas.restore();
            }

            if (bottomDotVisible) {
                canvas.save();
                canvas.clipRect(colonX - 10f, colonMidY, colonX + colonWidth + 10f, colonBottom + 20f);
                canvas.drawText(colonStr, colonX, y, dotPaint);
                canvas.restore();
            }

            // Рисуем минуты
            float minX = colonX + colonWidth;
            canvas.drawText(minStr, minX, y, mainPaint);

            // Рисуем секунды правее минут (размер 1/3 от основного шрифта) на той же базовой линии
            float secX = minX + minWidth + secGap;
            canvas.drawText(secStr, secX, y, secPaint);
        }
    }
}
