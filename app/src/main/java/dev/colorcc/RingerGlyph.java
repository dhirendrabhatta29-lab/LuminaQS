package dev.colorcc;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Ringer icon that acts out its mode: the bell swings with its clapper trailing, the phone buzzes with
 * its waves pulsing outward, and the silent bell swings while its slash draws across it.
 */
final class RingerGlyph extends View {
    static final int SOUND = 0, VIBRATE = 1, SILENT = 2;

    private static final float BELL_PIVOT_Y = 3f;
    private static final float SWING_KICK_DEGREES = 620f;
    private static final float SILENT_KICK_DEGREES = 300f;
    private static final float BUZZ_KICK = 80f;
    private static final float BUZZ_REACH = 1.6f;

    private final int kind;
    private final float size;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint slashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path main;
    private final Path detail;
    private final Path outer;
    private final Motion.Value swing;
    private final Motion.Value slash;
    private int color = Color.WHITE;

    RingerGlyph(Context ctx, Motion motion, int kind, float size) {
        super(ctx);
        this.kind = kind;
        this.size = size;
        paint.setColor(color);
        slashPaint.setStyle(Paint.Style.STROKE);
        slashPaint.setStrokeCap(Paint.Cap.ROUND);
        slashPaint.setStrokeWidth(2f);
        if (kind == VIBRATE) {
            main = Icons.path(Icons.PHONE);
            detail = Icons.path(Icons.WAVES_INNER);
            outer = Icons.path(Icons.WAVES_OUTER);
        } else {
            main = Icons.path(Icons.BELL_BODY);
            detail = Icons.path(Icons.BELL_CLAPPER);
            outer = null;
        }
        swing = motion.value(kind == VIBRATE ? Logic.Spring.BUZZ : Logic.Spring.SWING, (v, velocity) -> invalidate());
        slash = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> invalidate());
        slash.snap(1f);
    }

    void setColor(int value) {
        if (value == color) return;
        color = value;
        paint.setColor(value);
        invalidate();
    }

    void play() {
        if (kind == VIBRATE) {
            swing.kick(BUZZ_KICK);
        } else if (kind == SOUND) {
            swing.kick(SWING_KICK_DEGREES);
        } else {
            swing.kick(SILENT_KICK_DEGREES);
            slash.snap(0f);
            slash.to(1f);
        }
    }

    @Override protected void onDraw(Canvas c) {
        int save = c.save();
        c.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        c.scale(size / 24f, size / 24f);
        if (kind == VIBRATE) drawVibrate(c);
        else drawBell(c);
        c.restoreToCount(save);
    }

    private void drawBell(Canvas c) {
        float degrees = swing.value();
        int save = c.save();
        c.rotate(degrees, 12f, BELL_PIVOT_Y);
        c.drawPath(main, paint);
        // Moving against the swing makes the clapper look like it hangs loose.
        c.translate(-degrees * 0.05f, 0f);
        c.drawPath(detail, paint);
        c.restoreToCount(save);
        if (kind == SILENT) {
            slashPaint.setColor(color);
            float end = 3.5f + 17f * Logic.clamp(slash.value());
            c.drawLine(3.5f, 3.5f, end, end, slashPaint);
        }
    }

    private void drawVibrate(Canvas c) {
        float x = swing.value();
        float reach = Logic.clamp(Math.abs(x) / BUZZ_REACH);
        int save = c.save();
        c.translate(x, 0f);
        c.rotate(x * 2.2f, 12f, 12f);
        c.drawPath(main, paint);
        c.restoreToCount(save);
        // The two wave rows dim in turn as they spread, which reads as vibration travelling outward.
        drawWaves(c, detail, 1f + reach * 0.1f, 1f - 0.5f * Logic.clamp(-x / BUZZ_REACH));
        drawWaves(c, outer, 1f + reach * 0.14f, 1f - 0.5f * Logic.clamp(x / BUZZ_REACH));
    }

    private void drawWaves(Canvas c, Path waves, float spread, float alpha) {
        int save = c.save();
        c.scale(spread, 1f, 12f, 12f);
        paint.setAlpha(Math.round(Color.alpha(color) * alpha));
        c.drawPath(waves, paint);
        paint.setColor(color);
        c.restoreToCount(save);
    }
}
