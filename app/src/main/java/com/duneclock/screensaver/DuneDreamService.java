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
        private static final long FADE_DURATION_MS = 160L;

        private final Paint mainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint secPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect textBounds = new Rect();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Calendar calendar = Calendar.getInstance();

        private float x = -1f, y = -1f;
        private float vx = DEFAULT_SPEED;
        private float vy = DEFAULT_SPEED;
        private int baseBrightness = DEFAULT_BRIGHTNESS;
        private boolean running = false;

        private String prevHoursStr = null;
        private String currHoursStr = null;
        private long hoursChangeTime = 0L;

        private String prevMinutesStr = null;
        private String currMinutesStr = null;
        private long minutesChangeTime = 0L;

        private String prevSecondsStr = null;
        private String currSecondsStr = null;
        private long secondsChangeTime = 0L;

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
            Typeface tf = Typeface.create("sans-serif", Typeface.BOLD);
            mainPaint.setTypeface(tf);
            secPaint.setTypeface(tf);
            dotPaint.setStyle(Paint.Style.FILL);
            reloadPreferences(context);
        }

        public void reloadPreferences(Context context) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int fontSize = prefs.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE);
            float speed = prefs.getFloat(KEY_SPEED, DEFAULT_SPEED);
            int brightness = prefs.getInt(KEY_BRIGHTNESS, DEFAULT_BRIGHTNESS);

            if (brightness < 30) brightness = 30;
            if (brightness > 255) brightness = 255;
            baseBrightness = brightness;

            mainPaint.setTextSize((float) fontSize);
            mainPaint.setColor(Color.rgb(brightness, brightness, brightness));

            secPaint.setTextSize(fontSize / 3f);
            secPaint.setColor(Color.rgb(brightness, brightness, brightness));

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

        private float smoothstep(float edge0, float edge1, float val) {
            if (val <= edge0) return 0f;
            if (val >= edge1) return 1f;
            float t = (val - edge0) / (edge1 - edge0);
            return t * t * (3f - 2f * t);
        }

        private float computeBlinkFactor(int millisInSecond) {
            float fade = (float) FADE_DURATION_MS;
            if (millisInSecond < fade) {
                return smoothstep(0f, fade, (float) millisInSecond);
            } else if (millisInSecond < 500) {
                return 1f;
            } else if (millisInSecond < 500f + fade) {
                return 1f - smoothstep(500f, 500f + fade, (float) millisInSecond);
            } else {
                return 0f;
            }
        }

        private void drawCrossfadeString(Canvas canvas, String prevStr, String currStr,
                                         long changeTime, long now, float startX, float baselineY,
                                         Paint paint, float slotAdvance) {
            if (prevStr == null || prevStr.equals(currStr) || (now - changeTime) >= FADE_DURATION_MS) {
                paint.setAlpha(255);
                drawAlignedChars(canvas, currStr, startX, baselineY, paint, slotAdvance);
                return;
            }

            float progress = smoothstep(0f, (float) FADE_DURATION_MS, (float) (now - changeTime));
            int alphaOut = Math.round(255f * (1f - progress));
            int alphaIn = Math.round(255f * progress);

            int maxLen = Math.max(prevStr.length(), currStr.length());
            int prevOffset = maxLen - prevStr.length();
            int currOffset = maxLen - currStr.length();

            for (int i = 0; i < maxLen; i++) {
                char pCh = (i >= prevOffset) ? prevStr.charAt(i - prevOffset) : 0;
                char cCh = (i >= currOffset) ? currStr.charAt(i - currOffset) : 0;
                float slotCenter = startX + i * slotAdvance + slotAdvance * 0.5f;

                if (pCh == cCh) {
                    if (cCh != 0) {
                        paint.setAlpha(255);
                        String s = String.valueOf(cCh);
                        float cw = paint.measureText(s);
                        canvas.drawText(s, slotCenter - cw * 0.5f, baselineY, paint);
                    }
                } else {
                    if (pCh != 0 && alphaOut > 0) {
                        paint.setAlpha(alphaOut);
                        String s = String.valueOf(pCh);
                        float cw = paint.measureText(s);
                        canvas.drawText(s, slotCenter - cw * 0.5f, baselineY, paint);
                    }
                    if (cCh != 0 && alphaIn > 0) {
                        paint.setAlpha(alphaIn);
                        String s = String.valueOf(cCh);
                        float cw = paint.measureText(s);
                        canvas.drawText(s, slotCenter - cw * 0.5f, baselineY, paint);
                    }
                }
            }
            paint.setAlpha(255);
        }

        private void drawAlignedChars(Canvas canvas, String str, float startX, float baselineY,
                                      Paint paint, float slotAdvance) {
            for (int i = 0; i < str.length(); i++) {
                String s = String.valueOf(str.charAt(i));
                float cw = paint.measureText(s);
                float slotCenter = startX + i * slotAdvance + slotAdvance * 0.5f;
                canvas.drawText(s, slotCenter - cw * 0.5f, baselineY, paint);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            long now = System.currentTimeMillis();
            calendar.setTimeInMillis(now);
            int hour = calendar.get(Calendar.HOUR_OF_DAY);
            int minute = calendar.get(Calendar.MINUTE);
            int second = calendar.get(Calendar.SECOND);
            int millis = calendar.get(Calendar.MILLISECOND);

            String hoursStr = String.valueOf(hour);
            String minutesStr = String.format(Locale.US, "%02d", minute);
            String secondsStr = String.format(Locale.US, "%02d", second);

            if (currHoursStr == null) {
                currHoursStr = hoursStr;
                prevHoursStr = hoursStr;
            } else if (!currHoursStr.equals(hoursStr)) {
                prevHoursStr = currHoursStr;
                currHoursStr = hoursStr;
                hoursChangeTime = now;
            }

            if (currMinutesStr == null) {
                currMinutesStr = minutesStr;
                prevMinutesStr = minutesStr;
            } else if (!currMinutesStr.equals(minutesStr)) {
                prevMinutesStr = currMinutesStr;
                currMinutesStr = minutesStr;
                minutesChangeTime = now;
            }

            if (currSecondsStr == null) {
                currSecondsStr = secondsStr;
                prevSecondsStr = secondsStr;
            } else if (!currSecondsStr.equals(secondsStr)) {
                prevSecondsStr = currSecondsStr;
                currSecondsStr = secondsStr;
                secondsChangeTime = now;
            }

            mainPaint.getTextBounds("00:00", 0, 5, textBounds);
            float textHeight = textBounds.height();

            float mainDigitW = mainPaint.measureText("0");
            float secDigitW = secPaint.measureText("0");

            float hoursW = hoursStr.length() * mainDigitW;
            float colonSpaceW = mainPaint.measureText(":");
            float minutesW = 2f * mainDigitW;
            float secGapW = secDigitW * 0.65f;
            float secondsW = 2f * secDigitW;

            float totalWidth = hoursW + colonSpaceW + minutesW + secGapW + secondsW;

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

            drawCrossfadeString(canvas, prevHoursStr, currHoursStr, hoursChangeTime, now,
                    x, y, mainPaint, mainDigitW);

            float blinkFactor = computeBlinkFactor(millis);
            float topFactor = (second < 30) ? blinkFactor : 1f;
            float bottomFactor = (second < 30) ? 1f : blinkFactor;

            float dotRadius = Math.max(3f, textHeight * 0.085f);
            float colonCenterX = x + hoursW + colonSpaceW * 0.5f;
            float topDotY = y - textHeight * 0.72f;
            float bottomDotY = y - textHeight * 0.24f;

            int topBright = Math.round(baseBrightness * topFactor);
            if (topBright > 0) {
                dotPaint.setColor(Color.rgb(topBright, topBright, topBright));
                canvas.drawCircle(colonCenterX, topDotY, dotRadius, dotPaint);
            }

            int bottomBright = Math.round(baseBrightness * bottomFactor);
            if (bottomBright > 0) {
                dotPaint.setColor(Color.rgb(bottomBright, bottomBright, bottomBright));
                canvas.drawCircle(colonCenterX, bottomDotY, dotRadius, dotPaint);
            }

            float minutesX = x + hoursW + colonSpaceW;
            drawCrossfadeString(canvas, prevMinutesStr, currMinutesStr, minutesChangeTime, now,
                    minutesX, y, mainPaint, mainDigitW);

            float secondsX = minutesX + minutesW + secGapW;
            drawCrossfadeString(canvas, prevSecondsStr, currSecondsStr, secondsChangeTime, now,
                    secondsX, y, secPaint, secDigitW);
        }
    }
}
