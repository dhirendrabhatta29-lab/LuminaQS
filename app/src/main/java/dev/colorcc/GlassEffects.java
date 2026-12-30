package dev.colorcc;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.View;
import android.view.ViewParent;
import dev.colorcc.settings.ControlSettings;
import java.lang.reflect.Field;

public final class GlassEffects {
    public static volatile float refractionScale = 1.0f;
    public static volatile float strokeScale = 1.0f;
    public static volatile float liftScale = 1.0f;
    public static volatile float outlineBorderAlpha = 0.36f;
    public static volatile float outlineFillAlpha = 0.22f;
    public static volatile int notifClockGap = 10;

    public static volatile boolean shadeOpenAnim = false;
    public static volatile int shadeAnimStyle = 0;
    public static volatile boolean nowBarMediaGlass = true;
    public static volatile boolean smoothPopupAnim = true; // 0=Smooth Glide, 1=Genie, 2=Depth Zoom, 3=Curtain, 4=Pure Fade
    public static volatile int statusBarMode = 1;  // 0=Classic, 1=Balanced, 2=Pinned
    public static volatile int shadeOpenDuration = 340;

    public static volatile boolean panelSwipeAnim = true;
    public static volatile boolean disablePanelSwipe = false;
    public static volatile int panelSwipeSpeed = 320;

    public static volatile boolean swipeHaptics = true;
    public static volatile boolean notifSwipeHaptics = true;
    public static volatile int swipeHapticStyle = 1;
    public static volatile int swipeHapticStrength = 65;
    public static volatile boolean richHaptics = false;

    // Independent Notification Glass
    public static volatile boolean notifGlassSeparate = false;
    public static volatile int notifGlassLook = 0;
    public static volatile int notifGlassPlain = 0;
    public static volatile float notifGlassTint = 1.0f;
    public static volatile float notifGlassShine = 1.0f;
    public static volatile float notifGlassFrost = 1.0f;
    public static volatile float notifGlassRefraction = 1.0f;
    public static volatile float notifGlassStroke = 1.0f;
    public static volatile float notifGlassLift = 1.0f;

    // Runtime shade states for 120fps close & haptic isolation
    public static volatile boolean qsOpen = false;
    public static volatile boolean closingShade = false;

    private static volatile boolean loaded;
    private static volatile long lastSwitchAt;
    private static volatile long lastSlideActiveAt;
    private static volatile long lastQsTouchAt;

    private GlassEffects() {
    }

    public static void sync(SharedPreferences sp) {
        if (sp == null) {
            return;
        }
        refractionScale = clampF(sp.getFloat(ControlSettings.GLASS_REFRACTION, 1.0f), 0.0f, 2.0f);
        strokeScale = 1.0f;
        liftScale = 1.0f;
        outlineBorderAlpha = clampF(sp.getFloat(ControlSettings.OUTLINE_BORDER_ALPHA, 0.36f), 0.05f, 0.90f);
        outlineFillAlpha = clampF(sp.getFloat(ControlSettings.OUTLINE_FILL_ALPHA, 0.22f), 0.00f, 0.60f);
        notifClockGap = clampI(sp.getInt(ControlSettings.NOTIF_CLOCK_GAP, 10), 4, 32);

        shadeOpenAnim = false;
        shadeAnimStyle = sp.getInt(ControlSettings.SHADE_ANIM_STYLE, 0) <= 0 ? 0 : 1;
        nowBarMediaGlass = sp.getBoolean(ControlSettings.NOW_BAR_MEDIA_GLASS, true);
        smoothPopupAnim = sp.getBoolean(ControlSettings.SMOOTH_POPUP_ANIM, true);
        statusBarMode = clampI(sp.getInt(ControlSettings.STATUS_BAR_MODE, 1), 0, 2);
        shadeOpenDuration = clampI(sp.getInt(ControlSettings.SHADE_OPEN_DURATION, 340), 140, 650);

        panelSwipeAnim = sp.getBoolean(ControlSettings.PANEL_SWIPE_ANIM, true);
        disablePanelSwipe = sp.getBoolean(ControlSettings.DISABLE_PANEL_SWIPE, false);
        panelSwipeSpeed = clampI(sp.getInt(ControlSettings.PANEL_SWIPE_SPEED, 320), 120, 600);

        swipeHaptics = sp.getBoolean(ControlSettings.SWIPE_HAPTICS, true);
        notifSwipeHaptics = sp.getBoolean(ControlSettings.NOTIF_SWIPE_HAPTICS, true);
        swipeHapticStyle = clampI(sp.getInt(ControlSettings.SWIPE_HAPTIC_STYLE, 1), 0, 3);
        swipeHapticStrength = clampI(sp.getInt(ControlSettings.SWIPE_HAPTIC_STRENGTH, 65), 10, 100);
        richHaptics = sp.getBoolean(ControlSettings.RICH_HAPTICS, false);

        notifGlassSeparate = sp.getBoolean(ControlSettings.NOTIF_GLASS_SEPARATE, false);
        notifGlassLook = clampI(sp.getInt(ControlSettings.NOTIF_GLASS_LOOK, 0), 0, 4);
        notifGlassPlain = clampI(sp.getInt(ControlSettings.NOTIF_GLASS_PLAIN, 0), 0, 2);
        notifGlassTint = clampF(sp.getFloat(ControlSettings.NOTIF_GLASS_TINT, 1.0f), 0.0f, 2.5f);
        notifGlassShine = clampF(sp.getFloat(ControlSettings.NOTIF_GLASS_SHINE, 1.0f), 0.0f, 2.0f);
        notifGlassFrost = 1.0f;
        notifGlassRefraction = clampF(sp.getFloat(ControlSettings.NOTIF_GLASS_REFRACTION, 1.0f), 0.0f, 2.0f);
        notifGlassStroke = 1.0f;
        notifGlassLift = 1.0f;
        loaded = true;
    }

    public static void ensureLoaded(Context ctx) {
        if (loaded || ctx == null) {
            return;
        }
        try {
            SharedPreferences sp = ctx.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
            sync(sp);
        } catch (Throwable ignored) {
        }
    }

    public static void markSlideActivity() {
        lastSlideActiveAt = SystemClock.uptimeMillis();
    }

    public static void markQsActive(boolean open) {
        qsOpen = open;
        if (open) {
            lastQsTouchAt = SystemClock.uptimeMillis();
        }
    }

    private static boolean isPanelSwipingNow() {
        long now = SystemClock.uptimeMillis();
        boolean active = false;
        try {
            if (PageSwipe.following() || Hook.isSliding()) {
                lastSlideActiveAt = now;
                active = true;
            }
        } catch (Throwable ignored) {
        }
        return active || (now - lastSlideActiveAt < 400L);
    }

    private static boolean isModuleView(View view) {
        String clsName = view.getClass().getName();
        if (clsName.startsWith("dev.colorcc.") || clsName.startsWith("dev.luminaqs.")) {
            return true;
        }
        ViewParent p = view.getParent();
        int depth = 0;
        while (p != null && depth < 12) {
            if (p.getClass().getName().startsWith("dev.colorcc.")) {
                return true;
            }
            p = p.getParent();
            depth++;
        }
        return false;
    }

    public static boolean shouldSuppressViewHaptic(Object target) {
        if (!(target instanceof View view)) {
            return false;
        }
        ensureLoaded(view.getContext());

        if (!swipeHaptics && isPanelSwipingNow()) {
            return true;
        }
        if (!richHaptics && (isModuleView(view) || qsOpen)) {
            return true;
        }
        return false;
    }

    public static boolean shouldSuppressVibrator(Object firstArg) {
        if (dev.colorcc.feedback.NotifSwipeHaptics.emitting) {
            return false;
        }
        // Suppress Samsung SecPanelSplitHelper direct vibrator calls when swipe haptics are off
        if (!swipeHaptics && isPanelSwipingNow()) {
            return true;
        }
        // Suppress short touch/UI clicks inside SystemUI while QS is open and richHaptics is off
        if (!richHaptics && (qsOpen || SystemClock.uptimeMillis() - lastQsTouchAt < 350L)) {
            if (firstArg instanceof Long ms) {
                return ms <= 65L;
            }
            if (firstArg instanceof Integer) {
                return true; // Samsung semVibrate(int type, ...)
            }
            if (firstArg instanceof VibrationEffect effect) {
                try {
                    Object res = VibrationEffect.class.getMethod("getDuration").invoke(effect);
                    return !(res instanceof Number n) || n.longValue() <= 80L;
                } catch (Throwable ignored) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void onPanelSwitch() {
        try {
            markSlideActivity();
            long now = SystemClock.uptimeMillis();
            if (now - lastSwitchAt < 180L) {
                return;
            }
            Field f = Hook.class.getDeclaredField("panel");
            f.setAccessible(true);
            Object obj = f.get(null);
            if (!(obj instanceof View view)) {
                return;
            }
            Context ctx = view.getContext();
            ensureLoaded(ctx);
            if (!swipeHaptics) {
                return;
            }
            lastSwitchAt = now;
            playHaptic(ctx, swipeHapticStyle, swipeHapticStrength);
        } catch (Throwable ignored) {
        }
    }

    public static void playHaptic(Context ctx, int style, int strength) {
        if (ctx == null) {
            return;
        }
        try {
            VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            Vibrator vib = vm != null ? vm.getDefaultVibrator() : null;
            if (vib == null || !vib.hasVibrator()) {
                return;
            }
            int pct = clampI(strength, 10, 100);
            int amp = vib.hasAmplitudeControl()
                    ? clampI(Math.round((pct / 100.0f) * 255.0f), 18, 255)
                    : VibrationEffect.DEFAULT_AMPLITUDE;
            int softAmp = vib.hasAmplitudeControl()
                    ? clampI(Math.round(amp * 0.65f), 12, 255)
                    : VibrationEffect.DEFAULT_AMPLITUDE;

            VibrationEffect effect;
            switch (style) {
                case 0:
                    effect = VibrationEffect.createOneShot(11L, amp);
                    break;
                case 2:
                    effect = VibrationEffect.createOneShot(26L, softAmp);
                    break;
                case 3:
                    effect = VibrationEffect.createWaveform(
                            new long[]{0L, 10L, 26L, 14L},
                            new int[]{0, softAmp, 0, amp},
                            -1);
                    break;
                default:
                    effect = VibrationEffect.createOneShot(17L, amp);
                    break;
            }
            vib.vibrate(effect);
        } catch (Throwable ignored) {
        }
    }

    private static float clampF(float v, float min, float max) {
        if (Float.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }

    private static int clampI(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
