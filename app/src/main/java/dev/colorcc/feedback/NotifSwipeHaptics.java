package dev.colorcc.feedback;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.MotionEvent;
import android.view.View;
import dev.colorcc.GlassEffects;
import dev.colorcc.compat.XC_MethodHook;
import dev.colorcc.compat.XposedBridge;
import dev.colorcc.compat.XposedHelpers;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Progressive notification dismissal haptics modeled on MetroTaptic
 * (progressive PRIMITIVE_TICK -> LOW_TICK -> CLICK ramp + detent snap).
 */
public final class NotifSwipeHaptics {
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final VibrationAttributes TOUCH_ATTRS =
            new VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build();

    private static volatile boolean isFingerDown = false;
    private static volatile long lastTouchMs = 0L;
    private static volatile int activeViewId = 0;
    private static volatile int lastStep = 0;
    private static volatile long lastTickMs = 0L;
    private static volatile long lastFrameMs = 0L;

    public static volatile boolean emitting = false;
    private static volatile Vibrator cachedVibrator;
    private static volatile boolean capsProbed = false;
    private static volatile boolean hasClick = false;
    private static volatile boolean hasTick = false;
    private static volatile boolean hasLowTick = false;
    private static volatile boolean hasThud = false;

    private NotifSwipeHaptics() {
    }

    public static void install(ClassLoader classLoader) {
        if (classLoader == null || !INSTALLED.compareAndSet(false, true)) {
            return;
        }
        try {
            XC_MethodHook touchHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args == null) return;
                    for (Object arg : param.args) {
                        if (arg instanceof MotionEvent ev) {
                            switch (ev.getActionMasked()) {
                                case MotionEvent.ACTION_DOWN -> {
                                    isFingerDown = true;
                                    lastTouchMs = SystemClock.uptimeMillis();
                                    lastStep = 0;
                                    activeViewId = 0;
                                }
                                case MotionEvent.ACTION_MOVE -> {
                                    isFingerDown = true;
                                    lastTouchMs = SystemClock.uptimeMillis();
                                }
                                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    isFingerDown = false;
                                    lastStep = 0;
                                    activeViewId = 0;
                                }
                            }
                            break;
                        }
                    }
                }
            };

            Class<?> nssl = XposedHelpers.findClassIfExists(
                    "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout", classLoader);
            if (nssl != null) {
                XposedBridge.hookAllMethods(nssl, "dispatchTouchEvent", touchHook);
            }

            String[] swipeHelpers = {
                    "com.android.systemui.SwipeHelper",
                    "com.android.systemui.statusbar.notification.stack.NotificationSwipeHelper"
            };
            for (String clsName : swipeHelpers) {
                Class<?> helperCls = XposedHelpers.findClassIfExists(clsName, classLoader);
                if (helperCls == null) continue;
                XposedBridge.hookAllMethods(helperCls, "onInterceptTouchEvent", touchHook);
                XposedBridge.hookAllMethods(helperCls, "onTouchEvent", touchHook);
                XposedBridge.hookAllMethods(helperCls, "setTranslation", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args == null) return;
                        View view = null;
                        Float tx = null;
                        for (Object a : param.args) {
                            if (a instanceof View v && view == null) view = v;
                            else if (a instanceof Float f && tx == null) tx = f;
                        }
                        if (view != null && tx != null) {
                            handleSwipeTranslation(view, tx);
                        }
                    }
                });
                XposedBridge.hookAllMethods(helperCls, "updateSwipeProgressFromOffset", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args == null || param.thisObject == null) return;
                        View view = null;
                        for (Object a : param.args) {
                            if (a instanceof View v) { view = v; break; }
                        }
                        if (view != null) {
                            try {
                                Object tx = XposedHelpers.callMethod(param.thisObject, "getTranslation", view);
                                if (tx instanceof Float f) {
                                    handleSwipeTranslation(view, f);
                                }
                            } catch (Throwable ignored) {}
                        }
                    }
                });
            }

            Class<?> rowCls = XposedHelpers.findClassIfExists(
                    "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", classLoader);
            if (rowCls != null) {
                XposedBridge.hookAllMethods(rowCls, "onTouchEvent", touchHook);
                XposedBridge.hookAllMethods(rowCls, "setTranslation", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!(param.thisObject instanceof View view) || param.args == null) return;
                        for (Object a : param.args) {
                            if (a instanceof Float f) {
                                handleSwipeTranslation(view, f);
                                break;
                            }
                        }
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static Vibrator getVibrator(Context ctx) {
        Vibrator v = cachedVibrator;
        if (v != null) return v;
        if (ctx == null) return null;
        try {
            VibratorManager vm = ctx.getSystemService(VibratorManager.class);
            v = vm != null ? vm.getDefaultVibrator() : (Vibrator) ctx.getSystemService(Vibrator.class);
            if (v != null && v.hasVibrator()) {
                cachedVibrator = v;
                if (!capsProbed) {
                    capsProbed = true;
                    hasClick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK);
                    hasTick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK);
                    hasLowTick = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK);
                    hasThud = v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD);
                }
                return v;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    @SuppressLint("MissingPermission")
    private static void handleSwipeTranslation(View view, float translation) {
        if (!GlassEffects.notifSwipeHaptics) return;
        long now = SystemClock.uptimeMillis();
        if (!isFingerDown || (now - lastTouchMs) > 1000L) return;
        if (now - lastFrameMs < 8L) return;
        lastFrameMs = now;

        int viewId = System.identityHashCode(view);
        if (viewId != activeViewId) {
            activeViewId = viewId;
            lastStep = 0;
        }

        float absTrans = Math.abs(translation);
        if (absTrans < 14.0f) {
            lastStep = 0;
            return;
        }

        float dismissThreshold = Math.max(view.getWidth() * 0.42f, 200.0f);
        float progress = Math.max(0.0f, Math.min(1.15f, absTrans / dismissThreshold));
        int step = Math.max(0, Math.min(8, (int) (progress * 8.0f)));
        if (step == lastStep) return;

        boolean crossedDetent = (step == 8 && lastStep < 8) || (lastStep == 8 && step < 8);
        long minGap = crossedDetent ? 10L : 18L;
        if (now - lastTickMs < minGap) return;

        boolean movingOutward = step > lastStep;
        lastStep = step;
        lastTickMs = now;

        Vibrator vib = getVibrator(view.getContext());
        if (vib == null) return;

        emitting = true;
        try {
            VibrationEffect effect = buildSwipeStep(step, movingOutward, crossedDetent, 1.0f);
            vib.vibrate(effect, TOUCH_ATTRS);
        } catch (Throwable ignored) {
        } finally {
            emitting = false;
        }
    }

    private static VibrationEffect buildSwipeStep(int step, boolean movingOutward, boolean crossedDetent, float intensity) {
        float scale = Math.max(0.20f, Math.min(1.0f, intensity));
        if (!hasClick) {
            long dur = crossedDetent ? 16L : (9L + step);
            int amp = Math.max(90, Math.min(255, Math.round((crossedDetent ? 255 : (145 + step * 16)) * scale)));
            return VibrationEffect.createOneShot(dur, amp);
        }
        VibrationEffect.Composition comp = VibrationEffect.startComposition();
        int clickId = VibrationEffect.Composition.PRIMITIVE_CLICK;
        int lowTickId = hasLowTick ? VibrationEffect.Composition.PRIMITIVE_LOW_TICK : clickId;
        int thudId = hasThud ? VibrationEffect.Composition.PRIMITIVE_THUD : lowTickId;

        if (crossedDetent && movingOutward) {
            comp.addPrimitive(clickId, Math.min(1.0f, scale));
            comp.addPrimitive(thudId, Math.min(1.0f, 0.95f * scale), 6);
        } else if (crossedDetent) {
            comp.addPrimitive(clickId, Math.max(0.45f, Math.min(1.0f, 0.82f * scale)));
        } else if (movingOutward) {
            if (step <= 2) {
                float amp = (step == 1 ? 0.58f : 0.72f) * scale;
                comp.addPrimitive(lowTickId, Math.min(1.0f, amp));
            } else {
                float frac = Math.max(0, Math.min(4, step - 3)) / 4.0f;
                float amp = Math.min(1.0f, (0.72f + frac * 0.28f) * scale);
                comp.addPrimitive(clickId, amp);
            }
        } else {
            float frac = Math.max(1, Math.min(7, step)) / 7.0f;
            float amp = Math.max(0.40f, Math.min(0.85f, (0.45f + frac * 0.35f) * scale));
            comp.addPrimitive(clickId, amp);
        }
        return comp.compose();
    }
}
