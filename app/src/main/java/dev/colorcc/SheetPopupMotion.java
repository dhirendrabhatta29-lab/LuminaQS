package dev.colorcc;

import android.content.Context;
import android.content.res.Configuration;
import android.hardware.camera2.CameraManager;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import dev.colorcc.compat.XposedHelpers;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Critically damps Panel$Sheet's native Motion.Value ("show") spring on both
 * open and close (Back gesture + scrim tap) to eliminate all bounce/jitter,
 * sizes the Torch popup uniformly across portrait/landscape, prevents Panel
 * swipe interception during sheet/slider drags, and coalesces camera torch
 * strength updates off the UI thread.
 */
public final class SheetPopupMotion {
    private static final Interpolator OPEN_CURVE = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
    // Critically damped (dampingRatio = 1.0f): zero overshoot, zero rebound jitter
    private static final float[] OPEN_SPRING = new float[]{760.0f, 1.0f};
    private static final float[] CLOSE_SPRING = new float[]{820.0f, 1.0f};

    private static final ExecutorService TORCH_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GlassTorch");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicInteger PENDING_STEP = new AtomicInteger(-1);
    private static final AtomicBoolean WORKER_RUNNING = new AtomicBoolean(false);
    private static volatile Context pendingAppCtx;
    private static volatile String pendingCamera;
    private static volatile int pendingMax = 1;

    private SheetPopupMotion() {
    }

    public static void onOpen(View sheet, View originTile) {
        if (sheet == null) {
            return;
        }
        ensureSheetInTouchControls(sheet);
        fitTorchMenuForViewport(sheet);
        try {
            GlassEffects.ensureLoaded(sheet.getContext());
            if (!GlassEffects.smoothPopupAnim) {
                return;
            }
            tuneShowSpring(sheet, OPEN_SPRING);

            View card = (View) XposedHelpers.getObjectField(sheet, "card");
            if (card instanceof ViewGroup vg) {
                float dyPx = 8.0f * card.getResources().getDisplayMetrics().density;
                int idx = 0;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    if (child.getVisibility() != View.VISIBLE) continue;
                    child.animate().cancel();
                    child.setAlpha(0.0f);
                    child.setTranslationY(dyPx);
                    long delay = idx == 0 ? 0L : Math.min(40L, 10L + (idx - 1) * 10L);
                    child.animate()
                            .alpha(1.0f)
                            .translationY(0.0f)
                            .setStartDelay(delay)
                            .setDuration(110L)
                            .setInterpolator(OPEN_CURVE)
                            .start();
                    idx++;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("unchecked")
    private static void ensureSheetInTouchControls(View sheet) {
        try {
            Object panel = XposedHelpers.getObjectField(sheet, "this$0");
            if (panel == null) return;
            List<View> tc = (List<View>) XposedHelpers.getObjectField(panel, "touchControls");
            if (tc != null && !tc.contains(sheet)) {
                tc.add(sheet);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void fitTorchMenuForViewport(View sheet) {
        try {
            View beam = (View) XposedHelpers.getObjectField(sheet, "beam");
            View torchMenu = (View) XposedHelpers.getObjectField(sheet, "torchMenu");
            if (beam != null && (torchMenu == null || torchMenu.getVisibility() == View.VISIBLE)
                    && beam.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp) {
                DisplayMetrics dm = sheet.getResources().getDisplayMetrics();
                float density = dm.density;
                boolean isLand = sheet.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                        || dm.widthPixels > dm.heightPixels;
                int availH = isLand
                        ? Math.min(dm.widthPixels, dm.heightPixels)
                        : Math.max(dm.widthPixels, dm.heightPixels);

                int targetTop;
                int targetH;
                int targetW;
                if (isLand) {
                    targetTop = Math.round(12.0f * density);
                    targetH = Math.max(Math.round(220.0f * density), availH - Math.round(96.0f * density));
                    targetW = Math.max(Math.round(200.0f * density), Math.round(targetH * 0.74f));
                } else {
                    targetTop = Math.round(36.0f * density);
                    targetH = Math.round(400.0f * density);
                    targetW = ViewGroup.LayoutParams.MATCH_PARENT;
                }

                boolean changed = lp.width != targetW || lp.height != targetH || lp.topMargin != targetTop;
                if (lp instanceof LinearLayout.LayoutParams llp && llp.gravity != Gravity.CENTER_HORIZONTAL) {
                    llp.gravity = Gravity.CENTER_HORIZONTAL;
                    changed = true;
                }
                if (changed) {
                    lp.width = targetW;
                    lp.height = targetH;
                    lp.topMargin = targetTop;
                    beam.setLayoutParams(lp);
                    beam.requestLayout();
                    sheet.requestLayout();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onTorch(View sheet, float level) {
        if (sheet == null) {
            return;
        }
        try {
            int torchMax = Math.max(1, XposedHelpers.getIntField(sheet, "torchMax"));
            int curLevel = XposedHelpers.getIntField(sheet, "torchLevel");
            String camId = (String) XposedHelpers.getObjectField(sheet, "torchCamera");

            int step = level < 0.03f
                    ? 0
                    : Math.max(1, Math.min(torchMax, Math.round(level * torchMax)));
            if (step == curLevel || camId == null) {
                return;
            }

            XposedHelpers.findField(sheet.getClass(), "torchLevel").setInt(sheet, step);
            if (step > 0) {
                XposedHelpers.findField(sheet.getClass(), "torchStrength")
                        .setFloat(sheet, (float) step / (float) torchMax);
            }

            try {
                TextView label = (TextView) XposedHelpers.getObjectField(sheet, "torchLabel");
                Object panel = XposedHelpers.getObjectField(sheet, "this$0");
                if (label != null && panel != null) {
                    String text = (String) XposedHelpers.callMethod(
                            panel, "word", step > 0 ? "torch_on" : "torch_off", new Object[0]);
                    if (text != null) {
                        label.setText(text);
                    }
                }
            } catch (Throwable ignored) {
            }

            pendingAppCtx = sheet.getContext().getApplicationContext();
            pendingCamera = camId;
            pendingMax = torchMax;
            PENDING_STEP.set(step);

            if (WORKER_RUNNING.compareAndSet(false, true)) {
                TORCH_EXEC.execute(SheetPopupMotion::drainTorchQueue);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void drainTorchQueue() {
        try {
            while (true) {
                int s = PENDING_STEP.getAndSet(-1);
                if (s < 0) {
                    break;
                }
                Context ctx = pendingAppCtx;
                String cam = pendingCamera;
                int max = pendingMax;
                if (ctx == null || cam == null) {
                    continue;
                }
                try {
                    CameraManager cm = ctx.getSystemService(CameraManager.class);
                    if (cm == null) continue;
                    if (s <= 0) {
                        cm.setTorchMode(cam, false);
                    } else if (max < 2) {
                        cm.setTorchMode(cam, true);
                    } else {
                        cm.turnOnTorchWithStrengthLevel(cam, s);
                    }
                } catch (Throwable ignored) {
                }
            }
        } finally {
            WORKER_RUNNING.set(false);
            if (PENDING_STEP.get() >= 0 && WORKER_RUNNING.compareAndSet(false, true)) {
                TORCH_EXEC.execute(SheetPopupMotion::drainTorchQueue);
            }
        }
    }

    public static void onClose(View sheet) {
        if (sheet == null) {
            return;
        }
        try {
            GlassEffects.ensureLoaded(sheet.getContext());
            if (!GlassEffects.smoothPopupAnim) {
                return;
            }
            // Critically damp the native close spring so dismissing never bounces or jitters
            tuneShowSpring(sheet, CLOSE_SPRING);

            View card = (View) XposedHelpers.getObjectField(sheet, "card");
            if (card instanceof ViewGroup vg) {
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    child.animate().cancel();
                    if (child.getTranslationY() != 0.0f) child.setTranslationY(0.0f);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tuneShowSpring(View sheet, float[] tuning) {
        try {
            Object showVal = XposedHelpers.getObjectField(sheet, "show");
            if (showVal != null) {
                XposedHelpers.callMethod(showVal, "tune", (Object) tuning);
            }
        } catch (Throwable ignored) {
        }
    }
}
