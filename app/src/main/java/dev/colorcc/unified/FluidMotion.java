package dev.colorcc.unified;

import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import dev.colorcc.GlassEffects;
import dev.colorcc.NowBarMediaGlass;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

public final class FluidMotion implements Choreographer.FrameCallback {
    private static volatile Bundle settings;
    private static float[] sideDefaults;
    private static Handler worker;
    private float dropPx;
    private long durationNs;
    private long maxDelayNs;
    private View panel;
    private boolean isNotifRun;
    private boolean running;
    private long staggerNs;
    private long startNs;
    private float rootHeight = 2340.0f;
    private static volatile float lastShadeExp;
    private static volatile View lastRoot;
    private static volatile boolean hwLayerActive;
    private static int cachedStackId = -1;
    private static int cachedScrimId = -1;
    private static final Rect LIVE_CLIP_RECT = new Rect();
    private static final Uri URI = Uri.parse("content://dev.flexy.fluidmotion.settings");
    private static final FluidMotion INSTANCE = new FluidMotion();
    private final List<Piece> pieces = new ArrayList<>();
    private final Rect rect = new Rect();

    private static final class Piece {
        long delayNs;
        boolean drop = true;
        View view;
    }

    private FluidMotion() {
    }

    private static synchronized void watch(Context context) {
        if (worker != null) return;
        HandlerThread handlerThread = new HandlerThread("GlassUI-FluidMotion");
        handlerThread.start();
        worker = new Handler(handlerThread.getLooper());
        final Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        final Runnable runnable = () -> pollSettings(appCtx);
        try {
            appCtx.getContentResolver().registerContentObserver(URI, false, new ContentObserver(worker) {
                @Override
                public void onChange(boolean z) {
                    runnable.run();
                }
            });
        } catch (Throwable unused) {
        }
        worker.post(runnable);
    }

    static void pollSettings(Context context) {
        try {
            Bundle bundleCall = context.getContentResolver().call(URI, "get", null, null);
            settings = bundleCall != null ? bundleCall : new Bundle();
        } catch (Throwable unused) {
            settings = null;
        }
    }

    public static void refreshSideSlide() {
        tuneSideSlide(settings);
    }

    private static void tuneSideSlide(Bundle bundle) {
        try {
            Field declaredField = Class.forName("dev.colorcc.SideSlide").getDeclaredField("SETTLE");
            declaredField.setAccessible(true);
            float[] fArr = (float[]) declaredField.get(null);
            if (sideDefaults == null) sideDefaults = fArr.clone();
            if (!GlassEffects.panelSwipeAnim) {
                fArr[0] = 28000.0f;
                fArr[1] = 1.0f;
                return;
            }
            float speedMs = Math.max(120.0f, Math.min(600.0f, (float) GlassEffects.panelSwipeSpeed));
            float scale = 320.0f / speedMs;
            fArr[0] = sideDefaults[0] * scale * scale;
            fArr[1] = sideDefaults[1];
        } catch (Throwable unused) {
        }
    }

    private boolean load(View view, boolean isNotif) {
        GlassEffects.ensureLoaded(view.getContext());
        tuneSideSlide(settings);
        if (!GlassEffects.shadeOpenAnim) return false;
        this.isNotifRun = isNotif;
        long durMs = Math.max(140L, Math.min(650L, GlassEffects.shadeOpenDuration));
        this.durationNs = durMs * 1000000L;
        float density = view.getResources().getDisplayMetrics().density;
        this.dropPx = (isNotif ? 18.0f : 24.0f) * density;
        this.staggerNs = isNotif ? 16000000L : 18000000L;
        this.maxDelayNs = 130000000L;
        View root = view.getRootView();
        this.rootHeight = Math.max(1.0f, root != null && root.getHeight() > 0 ? root.getHeight() : 2340.0f);
        return true;
    }

    public static boolean ownsRows() {
        return false;
    }

    static void prepare(Context context) {
        try {
            watch(context);
        } catch (Throwable unused) {
        }
    }

    public static void open(View view) {
        try {
            if (view == null) return;
            GlassEffects.ensureLoaded(view.getContext());
            GlassEffects.markQsActive(true);
            GlassEffects.closingShade = false;
            lastRoot = view.getRootView();
            NowBarMediaGlass.apply(lastRoot);
            watch(view.getContext());
            tuneSideSlide(settings);
            resetLiveTransforms(view, findNotifStack(lastRoot));
            INSTANCE.finish();
        } catch (Throwable unused) {
            INSTANCE.finish();
        }
    }

    private static View findNotifStack(View root) {
        if (root == null) return null;
        if (cachedStackId == -1) {
            cachedStackId = root.getResources().getIdentifier(
                    "notification_stack_scroller", "id", "com.android.systemui");
        }
        return cachedStackId != 0 ? root.findViewById(cachedStackId) : null;
    }

    private static View findScrimBehind(View root) {
        if (root == null) return null;
        if (cachedScrimId == -1) {
            cachedScrimId = root.getResources().getIdentifier(
                    "scrim_behind", "id", "com.android.systemui");
        }
        return cachedScrimId != 0 ? root.findViewById(cachedScrimId) : null;
    }

    private static void resetLiveTransforms(View panelView, View notifStack) {
        if (hwLayerActive && panelView != null) {
            hwLayerActive = false;
            if (panelView.getLayerType() == View.LAYER_TYPE_HARDWARE) {
                panelView.setLayerType(View.LAYER_TYPE_NONE, null);
            }
        }
        if (panelView != null) {
            if (panelView.getScaleX() != 1.0f) panelView.setScaleX(1.0f);
            if (panelView.getScaleY() != 1.0f) panelView.setScaleY(1.0f);
            if (panelView.getTranslationY() != 0.0f) panelView.setTranslationY(0.0f);
            if (panelView.getAlpha() != 1.0f && panelView.getVisibility() == View.VISIBLE) {
                panelView.setAlpha(1.0f);
            }
            if (panelView.getClipBounds() != null) panelView.setClipBounds(null);
        }
        if (notifStack != null) {
            if (notifStack.getAlpha() != 1.0f) notifStack.setAlpha(1.0f);
            if (notifStack.getClipBounds() != null) notifStack.setClipBounds(null);
        }
    }

    public static void onShadeExpansion(View panelView, float expansion) {
        try {
            if (panelView == null) return;
            GlassEffects.ensureLoaded(panelView.getContext());
            lastRoot = panelView.getRootView();
            float prev = lastShadeExp;
            lastShadeExp = expansion;

            float p = clamp01(expansion);
            boolean visible = panelView.getVisibility() == View.VISIBLE;
            boolean closing = p < prev - 0.002f && p < 0.99f && p > 0.01f;
            GlassEffects.markQsActive(visible && p > 0.02f);
            GlassEffects.closingShade = closing;
            dev.colorcc.StatusBarTransitionHelper.onShadeExpansion(panelView, p);

            View notifStack = findNotifStack(lastRoot);
            if (p > 0.03f && prev <= 0.03f) {
                NowBarMediaGlass.apply(lastRoot);
            }
            if (INSTANCE.running) {
                INSTANCE.finish();
            }
            resetLiveTransforms(panelView, notifStack);
        } catch (Throwable ignored) {
        }
    }

    public static void onSlideToNotifications() {
        try {
            GlassEffects.markSlideActivity();
            if (lastRoot != null) {
                NowBarMediaGlass.apply(lastRoot);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void openNotifications(View root) {
        try {
            if (root == null) return;
            NowBarMediaGlass.apply(root);
        } catch (Throwable unused) {
            INSTANCE.finish();
        }
    }

    private void start(View view, boolean isNotif) {
        finish();
        if (load(view, isNotif)) {
            this.panel = view;
            this.running = true;
            collect(isNotif);
            this.startNs = this.pieces.isEmpty() ? 0L : System.nanoTime();
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void collect(boolean isNotif) {
        this.pieces.clear();
        if (isNotif && this.panel instanceof ViewGroup vg) {
            int rH = Math.max(1, vg.getRootView().getHeight());
            int[] loc = new int[2];
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE && child.getWidth() > 0 && child.getHeight() > 0) {
                    child.getLocationOnScreen(loc);
                    if (loc[1] < rH) {
                        Piece p = new Piece();
                        p.view = child;
                        p.drop = true;
                        this.pieces.add(p);
                    }
                }
            }
        } else {
            walk(this.panel);
        }
        if (this.pieces.isEmpty()) return;

        int[] loc = new int[2];
        float[] centersY = new float[this.pieces.size()];
        float minTop = Float.MAX_VALUE;
        for (int i = 0; i < this.pieces.size(); i++) {
            View v = this.pieces.get(i).view;
            v.getLocationOnScreen(loc);
            centersY[i] = loc[1] + (v.getHeight() * 0.5f);
            minTop = Math.min(minTop, loc[1]);
        }
        if (!isNotif) {
            for (Piece piece : this.pieces) {
                View cur = piece.view;
                while (true) {
                    Object parent = cur.getParent();
                    if (!(parent instanceof View) || parent == this.panel) break;
                    if (!parent.getClass().getName().endsWith("$Pager")) {
                        cur = (View) parent;
                    } else {
                        piece.drop = false;
                        break;
                    }
                }
            }
        }
        for (int i = 0; i < this.pieces.size(); i++) {
            float norm = Math.max(0.0f, (centersY[i] - minTop) / (0.14f * this.rootHeight));
            Piece p = this.pieces.get(i);
            p.delayNs = Math.min(this.maxDelayNs, (long) (this.staggerNs * norm));
            applyDefault(p, 0.0f);
        }
    }

    private void walk(View view) {
        if (view.getVisibility() != View.VISIBLE || view.getWidth() == 0 || view.getHeight() == 0) return;
        String name = view.getClass().getName();
        boolean isContainer = view == this.panel
                || name.endsWith("$Column")
                || name.endsWith("$Blocks")
                || name.endsWith("$Pager")
                || (view instanceof ViewGroup && view.getBackground() == null);
        if (!isContainer && isPiece(view)) {
            if (view.getGlobalVisibleRect(this.rect)) {
                Piece p = new Piece();
                p.view = view;
                this.pieces.add(p);
            }
            return;
        }
        if (view instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) walk(vg.getChildAt(i));
        }
    }

    private static boolean isPiece(View view) {
        if (view instanceof TextView) return true;
        String name = view.getClass().getName();
        if (name.endsWith("$Disc") || name.equals("dev.colorcc.Slider") || name.endsWith("$Card")
                || name.endsWith("$MediaCard") || name.endsWith("$RingerPill")) return true;
        Drawable background = view.getBackground();
        return background != null && background.getClass().getName().equals("dev.colorcc.Glass");
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / Math.max(0.0001f, edge1 - edge0));
        return t * t * (3.0f - 2.0f * t);
    }

    private static float easeOutQuart(float t) {
        float inv = 1.0f - clamp01(t);
        float i2 = inv * inv;
        return 1.0f - (i2 * i2);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!this.running) return;
        try {
            View v = this.panel;
            if (v != null && v.isAttachedToWindow() && v.isShown()) {
                long now = System.nanoTime();
                if (this.startNs == 0L) {
                    collect(this.isNotifRun);
                    if (this.pieces.isEmpty()) {
                        finish();
                        return;
                    }
                    this.startNs = now;
                    Choreographer.getInstance().postFrameCallback(this);
                    return;
                }
                boolean active = false;
                for (Piece p : this.pieces) {
                    long elapsed = now - this.startNs - p.delayNs;
                    float rawT = elapsed <= 0L ? 0.0f : Math.min(1.0f, (float) elapsed / (float) Math.max(1L, this.durationNs));
                    if (rawT < 1.0f) active = true;
                    applyDefault(p, easeOutQuart(rawT));
                }
                if (active) {
                    Choreographer.getInstance().postFrameCallback(this);
                    return;
                }
            }
            finish();
        } catch (Throwable unused) {
            finish();
        }
    }

    private void applyDefault(Piece p, float progress) {
        View v = p.view;
        float inv = 1.0f - progress;
        float s = 0.95f + 0.05f * progress;
        v.setScaleX(s);
        v.setScaleY(s);
        v.setTranslationX(0.0f);
        if (p.drop) v.setTranslationY((-this.dropPx) * inv);
        v.setAlpha(Math.min(1.0f, progress * 1.45f));
    }

    private void finish() {
        this.running = false;
        for (Piece p : this.pieces) {
            p.view.setScaleX(1.0f);
            p.view.setScaleY(1.0f);
            p.view.setTranslationX(0.0f);
            p.view.setTranslationY(0.0f);
            p.view.setAlpha(1.0f);
        }
        this.pieces.clear();
        this.panel = null;
    }
}
