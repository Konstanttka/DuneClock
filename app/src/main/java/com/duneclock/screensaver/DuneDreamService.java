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
    public static final String KEY_BLINK_DOTS = "blink_dots";
    public static final String KEY_SHOW_SECONDS = "show_seconds";

    public static final int DEFAULT_FONT_SIZE = 325;
    public static final float DEFAULT_SPEED = 0.88f;
    public static final int DEFAULT_BRIGHTNESS = 150;
    public static final boolean DEFAULT_BLINK_DOTS = true;
    public static final boolean DEFAULT_SHOW_SECONDS = true;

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
        private static final long DOT_FADE_MS = 160L;
        private static final long SEC_FADE_MS = 260L;
        private static final long MAIN_FADE_MS = 420L;

        private final Paint mainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint secPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect textBounds = new Rect();
        private final Handler handler = new Handler(Looper.getMainLooper());

        private float x = -1f, y = -1f;
        private float vx = DEFAULT_SPEED;
        private float vy = DEFAULT_SPEED;
        private int baseBrightness = DEFAULT_BRIGHTNESS;
        private boolean blinkDots = DEFAULT_BLINK_DOTS;
        private boolean showSeconds = DEFAULT_SHOW_SECONDS;
        private boolean running = false;

        private final String[] prevChars = new String[6];
        private final String[] currChars = new String[6];
        private final long[] changeTimes = new long[6];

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
            secPaint.setTypeface(boldTypeface);
            reloadPreferences(context);
        }

        public void reloadPreferences(Context context) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int fontSize = prefs.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE);
            float speed = prefs.getFloat(KEY_SPEED, DEFAULT_SPEED);
            int brightness = prefs.getInt(KEY_BRIGHTNESS, DEFAULT_BRIGHTNESS);
            blinkDots = prefs.getBoolean(KEY_BLINK_DOTS, DEFAULT_BLINK_DOTS);
            showSeconds = prefs.getBoolean(KEY_SHOW_SECONDS, DEFAULT_SHOW_SECONDS);

            if (brightness < 30) brightness = 30;
            if (brightness > 255) brightness = 255;

            baseBrightness = brightness;
            mainPaint.setTextSize((float) fontSize);
            secPaint.setTextSize((float) fontSize / 3f);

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

        private float smoothStep(float edge0, float edge1, float val) {
            float t = (val - edge0) / (edge1 - edge0);
            if (t < 0f) t = 0f;
            if (t > 1f) t = 1f;
            return t * t * (3f - 2f * t);
        }

        private void drawCrossfadeDigit(Canvas canvas, int idx, String digit, float drawX, float drawY,
                                        Paint paint, float slotWidth, long now, long fadeMs) {
            if (currChars[idx] == null) {
                currChars[idx] = digit;
                prevChars[idx] = digit;
                changeTimes[idx] = 0L;
            } else if (!currChars[idx].equals(digit)) {
                prevChars[idx] = currChars[idx];
                currChars[idx] = digit;
                changeTimes[idx] = now;
            }

            float progress = 1f;
            if (changeTimes[idx] > 0L) {
                long elapsed = now - changeTimes[idx];
                if (elapsed < fadeMs) {
                    progress = smoothStep(0f, (float) fadeMs, (float) elapsed);
                }
            }

            if (progress < 1f && prevChars[idx] != null && !prevChars[idx].equals(currChars[idx])) {
                int oldAlpha = Math.round(255f * (1f - progress));
                paint.setColor(Color.argb(oldAlpha, baseBrightness, baseBrightness, baseBrightness));
                float oldW = paint.measureText(prevChars[idx]);
                canvas.drawText(prevChars[idx], drawX + (slotWidth - oldW) / 2f, drawY, paint);
            }

            int newAlpha = Math.round(255f * progress);
            paint.setColor(Color.argb(newAlpha, baseBrightness, baseBrightness, baseBrightness));
            float newW = paint.measureText(currChars[idx]);
            canvas.drawText(currChars[idx], drawX + (slotWidth - newW) / 2f, drawY, paint);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            long now = System.currentTimeMillis();
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(now);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int minute = cal.get(Calendar.MINUTE);
            int second = cal.get(Calendar.SECOND);
            int millis = cal.get(Calendar.MILLISECOND);

            String hourStr = String.valueOf(hour);
            String minStr = String.format(Locale.US, "%02d", minute);
            String secStr = String.format(Locale.US, "%02d", second);

            mainPaint.getTextBounds("8", 0, 1, textBounds);
            float mainHeight = textBounds.height();
            float digitW = mainPaint.measureText("0");
            float colonW = mainPaint.measureText(":");
            float secDigitW = secPaint.measureText("0");
            float secGap = secDigitW * 0.45f;

            float hoursW = hourStr.length() * digitW;
            float totalWidth = hoursW + colonW + (2f * digitW);
            if (showSeconds) {
                totalWidth += secGap + (2f * secDigitW);
            }

            if (x < 0f || y < 0f) {
                Random r = new Random();
                int maxX = Math.max(1, (int) (w - totalWidth));
                int maxY = Math.max(1, (int) (h - mainHeight));
                x = r.nextInt(maxX);
                y = mainHeight + r.nextInt(maxY);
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

            if (y - mainHeight <= 0f) {
                y = mainHeight;
                vy = Math.abs(vy);
            } else if (y >= h) {
                y = h;
                vy = -Math.abs(vy);
            }

            float curX = x;

            // Часы (плавная смена MAIN_FADE_MS = 420 мс)
            if (hourStr.length() == 1) {
                currChars[0] = "";
                prevChars[0] = "";
                drawCrossfadeDigit(canvas, 1, hourStr, curX, y, mainPaint, digitW, now, MAIN_FADE_MS);
                curX += digitW;
            } else {
                drawCrossfadeDigit(canvas, 0, hourStr.substring(0, 1), curX, y, mainPaint, digitW, now, MAIN_FADE_MS);
                curX += digitW;
                drawCrossfadeDigit(canvas, 1, hourStr.substring(1, 2), curX, y, mainPaint, digitW, now, MAIN_FADE_MS);
                curX += digitW;
            }

            // Точки двоеточия
            float topFactor = 1f;
            float bottomFactor = 1f;

            if (blinkDots) {
                float blinkFactor;
                if (millis < DOT_FADE_MS) {
                    blinkFactor = smoothStep(0f, (float) DOT_FADE_MS, (float) millis);
                } else if (millis < 500) {
                    blinkFactor = 1f;
                } else if (millis < 500 + DOT_FADE_MS) {
                    blinkFactor = 1f - smoothStep(500f, 500f + (float) DOT_FADE_MS, (float) millis);
                } else {
                    blinkFactor = 0f;
                }
                topFactor = (second < 30) ? blinkFactor : 1f;
                bottomFactor = (second < 30) ? 1f : blinkFactor;
            }

            float dotRadius = mainHeight * 0.085f;
            float dotCenterX = curX + (colonW / 2f);
            float topDotY = y - mainHeight * 0.68f;
            float bottomDotY = y - mainHeight * 0.22f;

            if (topFactor > 0.01f) {
                int alpha = Math.round(255f * topFactor);
                mainPaint.setColor(Color.argb(alpha, baseBrightness, baseBrightness, baseBrightness));
                canvas.drawCircle(dotCenterX, topDotY, dotRadius, mainPaint);
            }

            if (bottomFactor > 0.01f) {
                int alpha = Math.round(255f * bottomFactor);
                mainPaint.setColor(Color.argb(alpha, baseBrightness, baseBrightness, baseBrightness));
                canvas.drawCircle(dotCenterX, bottomDotY, dotRadius, mainPaint);
            }

            curX += colonW;

            // Минуты (плавная смена MAIN_FADE_MS = 420 мс)
            drawCrossfadeDigit(canvas, 2, minStr.substring(0, 1), curX, y, mainPaint, digitW, now, MAIN_FADE_MS);
            curX += digitW;
            drawCrossfadeDigit(canvas, 3, minStr.substring(1, 2), curX, y, mainPaint, digitW, now, MAIN_FADE_MS);
            curX += digitW;

            // Секунды (1/3 размера, плавная смена SEC_FADE_MS = 260 мс)
            if (showSeconds) {
                curX += secGap;
                drawCrossfadeDigit(canvas, 4, secStr.substring(0, 1), curX, y, secPaint, secDigitW, now, SEC_FADE_MS);
                curX += secDigitW;
                drawCrossfadeDigit(canvas, 5, secStr.substring(1, 2), curX, y, secPaint, secDigitW, now, SEC_FADE_MS);
            } else {
                currChars[4] = null;
                currChars[5] = null;
            }
        }
    }
}
