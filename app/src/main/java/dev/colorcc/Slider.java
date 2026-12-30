package dev.colorcc;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.SeekBar;

/**
 * Tall slider with a liquid fill: the surface bulges with its speed and the whole body stretches
 * past the ends, keeping its volume. Dragging is relative, so a touch never makes the value jump.
 */
final class Slider extends View {
    interface Listener {
        void onChange(float value, boolean finished);
    }

    private static final float A11Y_STEP = 0.05f;
    private static final int ICON_DARK = Color.argb(235, 34, 34, 42);
    // Solid white, as on ColorOS: a see-through fill read as grey.
    private static final int FILL_COLOR = 0xFAFFFFFF;
    private static final int TICKS = 15;
    private static final float TICK_KICK = 12f;
    /**
     * The editor's jelly: how much the liquid's surface sloshes and the slider stretches past its ends, 1 as designed,
     * 0 rigid. Up to 1.5: stretched further it reached into the cards around it.
     */
    static float jelly = 1f;
    static final float JELLY_MAX = 1.5f;

    private final float radius;
    private final float iconSize;
    private final float maxBulge;
    private final Glass fillGlass;
    private final Path clip = new Path();
    private final Path surface = new Path();
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private final Motion.Value fill;
    private final Motion.Value stretch;
    private final Motion.Value surfaceLag;
    private final Motion.Value press;
    private final Motion.Value pop;
    /** How far the mute line is drawn across the icon, 0 to 1. */
    private final Motion.Value slash;
    private final Paint slashLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Clears a gap beside the line, so it reads as a cut through the icon, as system mute icons do. */
    private final Paint slashGap = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean muteSlash;
    private Drawable icon;
    private Listener listener;
    private float iconSpin;
    private int iconColor = ICON_DARK;
    private Runnable onHold;
    private final Runnable holdCheck = this::fireHold;
    private boolean held;
    private float startValue;
    private float downX;
    private float downY;
    private float lastX;
    private final int slop;
    private float value;
    private float raw;
    private float lastY;
    private int lastTick;

    Slider(Context ctx, Motion motion, float radius, float iconSize) {
        super(ctx);
        this.radius = radius;
        this.iconSize = iconSize;
        maxBulge = radius * 0.55f;
        slop = android.view.ViewConfiguration.get(ctx).getScaledTouchSlop();
        // Same shading as an active disc, so the fill looks like thick glass and not a flat white block.
        // A full pill, as on ColorOS. The radius still sets how far the liquid surface bulges.
        fillGlass = new Glass(-1, FILL_COLOR, FILL_COLOR, 0.5f, 0.5f);
        // Drawn as an "on" surface: lit white. The idle shading darkened the bottom of the fill to grey.
        fillGlass.setLevel(1f);
        setFocusable(true);
        // The line draws across like a pen stroke when the level reaches zero, and pulls back when it rises.
        slash = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> invalidate());
        slashLine.setStyle(Paint.Style.STROKE);
        slashLine.setStrokeCap(Paint.Cap.ROUND);
        slashLine.setStrokeWidth(iconSize * 0.09f);
        slashGap.set(slashLine);
        slashGap.setStrokeWidth(iconSize * 0.24f);
        slashGap.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        // The surface trails the fill on a loose spring, so it sloshes and keeps wobbling after the finger stops.
        surfaceLag = motion.value(Logic.Spring.SLOSH, (v, velocity) -> invalidate());
        fill = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> {
            surfaceLag.to(v);
            // Every change of value moves the fill, so this sees each one.
            if (muteSlash) slash.to(value == 0f ? 1f : 0f);
            invalidate();
        });
        stretch = motion.value(Logic.Spring.BOUNCY, (v, velocity) -> applyScale());
        press = motion.value(Logic.Spring.BOUNCY, (v, velocity) -> applyScale());
        pop = motion.value(Logic.Spring.BOUNCY, (v, velocity) -> invalidate());
    }

    private void applyScale() {
        // Pulled past an end it stretches by up to 8%: at 14%, and further as it sprang back, it reached into the cards
        // around it.
        float along = 1f + press.value() * 0.025f + stretch.value() * 0.08f * jelly;
        float side = 1f + press.value() * 0.06f - stretch.value() * 0.04f * jelly;
        // Stretches along its length, upright or across.
        setScaleX(across() ? along : side);
        setScaleY(across() ? side : along);
    }

    /** Wider than tall, as the editor can make it: it then fills from the left instead of from the bottom. */
    private boolean across() {
        return getWidth() > getHeight();
    }

    void setListener(Listener l) { listener = l; }

    /** Runs when the slider is held still, instead of dragged. */
    void setOnHold(Runnable r) { onHold = r; }

    private void fireHold() {
        if (!isPressed()) return;
        held = true;
        setPressed(false);
        press.to(0f);
        stretch.to(0f);
        // A hold is not a change: what the finger moved within the slop goes back.
        if (value != startValue) {
            value = startValue;
            fill.to(value);
            if (listener != null) listener.onChange(value, true);
        }
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        onHold.run();
    }

    /** Degrees the icon turns from empty to full. */
    void setIconSpin(float degrees) { iconSpin = degrees; }

    void setIconColor(int color) { iconColor = color; }

    /** Crosses the icon out while the level is zero, as a muted stream shows. */
    void setMuteSlash(boolean on) { muteSlash = on; }

    void setIcon(Drawable d) {
        icon = d;
        invalidate();
    }

    /** External update (shade opening). Ignored during a drag, so it cannot fight the finger. */
    void setValue(float v) {
        if (isPressed()) return;
        value = Logic.clamp(v);
        fill.to(value);
        updateA11y();
    }

    float value() {
        return value;
    }

    /** Drops the liquid to empty at once, so the next value pours in. */
    void empty() {
        value = 0f;
        fill.snap(0f);
        surfaceLag.snap(0f);
    }

    private void updateA11y() {
        setStateDescription(Math.round(value * 100) + "%");
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        clip.reset();
        // Rounded as its glass is: a slider made two cells each way is a rounded square, not a circle.
        float round = getBackground() instanceof Glass ? ((Glass) getBackground()).cornerFor(w, h) : Glass.pillRadius(w, h);
        clip.addRoundRect(0, 0, w, h, round, round, Path.Direction.CW);
        setPivotX(w / 2f);
        setPivotY(h / 2f);
        fillGlass.setBounds(0, 0, w, h);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        boolean across = w > h;
        float level = fill.value();
        float most = maxBulge * jelly;
        float bulge = Math.max(-most, Math.min(most, (level - surfaceLag.value()) * (across ? w : h) * jelly));

        int save = c.save();
        c.clipPath(clip);
        surface.reset();
        if (across) {
            float x = w * level;
            surface.moveTo(x, 0);
            surface.quadTo(x + bulge * 2f, h / 2f, x, h);
            surface.lineTo(0, h);
            surface.lineTo(0, 0);
        } else {
            float y = h * (1f - level);
            surface.moveTo(0, y);
            surface.quadTo(w / 2f, y - bulge * 2f, w, y);
            surface.lineTo(w, h);
            surface.lineTo(0, h);
        }
        surface.close();
        int saveFill = c.save();
        c.clipPath(surface);
        fillGlass.draw(c);
        c.restoreToCount(saveFill);
        c.restoreToCount(save);

        if (icon != null) {
            // Upright the icon sits at the bottom, across at the left: where the liquid starts.
            int pad = (int) (((across ? h : w) - iconSize) / 2);
            int bottom = across ? (int) (pad + iconSize) : h - pad;
            // Fades from white to dark as the liquid rises past the icon.
            float covered = Logic.clamp((((across ? w : h) * level) - pad) / iconSize);
            int tint = (int) argb.evaluate(covered, Color.WHITE, iconColor);
            icon.setTint(tint);
            // An icon that draws its level, like the speaker's waves, follows the fill.
            icon.setLevel(Math.round(Logic.clamp(level) * 10000));
            icon.setBounds(pad, (int) (bottom - iconSize), (int) (pad + iconSize), bottom);
            // The icon grows and turns with the level, and pops each time it crosses a step.
            float scale = (0.86f + 0.24f * Logic.clamp(level)) * (1f + 0.35f * Logic.clamp(pop.value()));
            int saveIcon = c.save();
            c.rotate(iconSpin * level, pad + iconSize / 2f, bottom - iconSize / 2f);
            c.scale(scale, scale, pad + iconSize / 2f, bottom - iconSize / 2f);
            float cross = Logic.clamp(slash.value());
            // Its own layer, so the gap clears the icon and not the slider under it.
            if (cross > 0f) c.saveLayer(pad - iconSize * 0.2f, bottom - iconSize * 1.2f, pad + iconSize * 1.2f, bottom + iconSize * 0.2f, null);
            icon.draw(c);
            if (cross > 0f) {
                float fromX = pad + iconSize * 0.12f, fromY = bottom - iconSize * 0.88f, length = iconSize * 0.76f * cross;
                c.drawLine(fromX, fromY, fromX + length, fromY + length, slashGap);
                slashLine.setColor(tint);
                c.drawLine(fromX, fromY, fromX + length, fromY + length, slashLine);
            }
            c.restoreToCount(saveIcon);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                setPressed(true);
                held = false;
                startValue = value;
                downX = e.getRawX();
                downY = e.getRawY();
                if (onHold != null) postDelayed(holdCheck, android.view.ViewConfiguration.getLongPressTimeout());
                lastX = e.getRawX();
                lastY = e.getRawY();
                raw = value;
                lastTick = Math.round(value * TICKS);
                setPivotX(getWidth() / 2f);
                setPivotY(getHeight() / 2f);
                press.to(1f);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (held) return true;
                if (Math.hypot(e.getRawX() - downX, e.getRawY() - downY) > slop) removeCallbacks(holdCheck);
                // Screen coordinates, because the stretch moves the view under the finger. Across, right is more.
                raw += across() ? (e.getRawX() - lastX) / getWidth() : (lastY - e.getRawY()) / getHeight();
                lastX = e.getRawX();
                lastY = e.getRawY();
                value = Logic.clamp(raw);
                fill.to(value);
                int tick = Math.round(value * TICKS);
                if (tick != lastTick) {
                    lastTick = tick;
                    pop.kick(TICK_KICK);
                }
                float over = raw > 1f ? raw - 1f : raw < 0f ? -raw : 0f;
                // Stretches away from the end it is pulled past.
                if (across()) setPivotX(raw > 1f ? 0f : getWidth());
                else setPivotY(raw > 1f ? getHeight() : 0f);
                stretch.to(Math.min(over * 1.6f, 1f));
                if (listener != null) listener.onChange(value, false);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(holdCheck);
                if (held) {
                    held = false;
                    return true;
                }
                endPress();
                return true;
            default:
                return false;
        }
    }

    private void endPress() {
        setPressed(false);
        press.to(0f);
        stretch.to(0f);
        updateA11y();
        if (listener != null) listener.onChange(value, true);
    }

    /** Hidden while pressed, no touch end came: left so it stayed grown and ignored every volume change. */
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible || !isPressed()) return;
        Hook.log("slider hidden while pressed: its touch never ended");
        removeCallbacks(holdCheck);
        held = false;
        endPress();
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(SeekBar.class.getName());
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT, 0f, 1f, value));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (action != AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                && action != AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            return super.performAccessibilityAction(action, args);
        }
        value = Logic.clamp(value + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? A11Y_STEP : -A11Y_STEP));
        fill.to(value);
        updateA11y();
        if (listener != null) listener.onChange(value, true);
        return true;
    }
}
