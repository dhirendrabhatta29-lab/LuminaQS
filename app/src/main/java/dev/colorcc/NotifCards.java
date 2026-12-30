package dev.colorcc;

import android.animation.ValueAnimator;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import dev.colorcc.compat.XC_MethodHook;
import dev.colorcc.compat.XposedBridge;
import dev.colorcc.compat.XposedHelpers;
import dev.colorcc.unified.NotificationBounds;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

final class NotifCards {
    private static final String ARRANGED = "colorccArranged";
    private static final Map<ViewTreeObserver, Boolean> CHECKED;
    private static final float[] GROUP_BASE;
    private static final float[] GROUP_MIDDLE;
    private static final Map<View, Float> HELD;
    private static final Object[] NO_ARGS;
    private static final Paint RIM;
    private static final RectF RIM_RECT;
    private static final Map<View, Float> SET;
    private static final String STACK = "colorccStack";
    private static final int STATUS_BAR_SHADE = 0;
    private static final String STRETCH = "colorccNotificationStretch";
    private static final String TOP_WATCHED = "glassuiTopLineWatched";
    private static volatile Method attachedChildren = null;
    private static volatile Method childCount = null;
    private static volatile Method childrenExpanded = null;
    private static int pillId = -1;
    private static final java.util.Set<Class<?>> HOOKED_TIME_PARENTS = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private static final java.util.WeakHashMap<View, Boolean> TIME_PARENTS = new java.util.WeakHashMap<>();
    private static int rightIconId = -1;
    private static int putBack = 0;
    static volatile int radius = 34;
    private static volatile Class<?> rowClass;
    private static Class<?> rowType;
    private static int startTagId;
    private static volatile Method summaryWithChildren;
    private static int timeId;
    private static int topId;

    // Fast-path caches to avoid per-frame reflection and String allocations on SystemUI UI thread
    private static final Map<View, Glass> GLASS_DARK_CACHE = new WeakHashMap<>();
    private static final Map<View, Glass> GLASS_LIGHT_CACHE = new WeakHashMap<>();
    private static int cachedGlassRadiusRound = -1;
    private static final Map<View, Stack> STACK_CACHE = new WeakHashMap<>();
    private static WeakReference<ViewGroup> cachedStretchHost = null;
    private static Stretch cachedStretch = null;
    private static volatile boolean activeGroupAnimation = false;
    private static Field fRowBgNormal;
    private static Field fRowShowNoBg;
    private static Method mBgGetActualHeight;
    private static Field fBgClipBottom;
    private static Field fBgActualWidth;
    private static boolean bgMembersResolved = false;

    private static float radius(Resources resources) {
        DisplayMetrics displayMetrics = resources.getDisplayMetrics();
        return NotifLayout.cardRadius(Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels), radius);
    }

    private NotifCards() {
    }

    private static Method findMethodOrNull(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) return null;
        try {
            return XposedHelpers.findMethodBestMatch(cls, name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void resolveBgMembers(View row, View bg) {
        if (bgMembersResolved) return;
        try {
            if (fRowBgNormal == null && row != null) {
                fRowBgNormal = XposedHelpers.findFieldIfExists(row.getClass(), "mBackgroundNormal");
            }
            if (fRowShowNoBg == null && row != null) {
                fRowShowNoBg = XposedHelpers.findFieldIfExists(row.getClass(), "mShowNoBackground");
            }
            if (bg != null) {
                if (mBgGetActualHeight == null) {
                    mBgGetActualHeight = findMethodOrNull(bg.getClass(), "getActualHeight");
                }
                if (fBgClipBottom == null) {
                    fBgClipBottom = XposedHelpers.findFieldIfExists(bg.getClass(), "mClipBottomAmount");
                }
                if (fBgActualWidth == null) {
                    fBgActualWidth = XposedHelpers.findFieldIfExists(bg.getClass(), "mActualWidth");
                }
                if (mBgGetActualHeight != null && fBgClipBottom != null && fBgActualWidth != null) {
                    bgMembersResolved = true;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static Glass cardGlass(View view, boolean z) {
        Glass glassForNotes;
        float fRadius = radius(view.getResources());
        int radRound = Math.round(fRadius);
        if (radRound != cachedGlassRadiusRound) {
            GLASS_DARK_CACHE.clear();
            GLASS_LIGHT_CACHE.clear();
            cachedGlassRadiusRound = radRound;
        }
        Map<View, Glass> cache = z ? GLASS_DARK_CACHE : GLASS_LIGHT_CACHE;
        Glass cached = cache.get(view);
        if (cached != null) {
            return cached;
        }
        if (z) {
            glassForNotes = new Glass(fRadius, Palette.GLASS_DARK, Palette.GLASS_DARK, 0.5f, 0.5f).forNotes();
        } else {
            glassForNotes = new Glass(fRadius, 0x33FFFFFF, 0x33FFFFFF, 0.5f, 0.5f).steady().forNotes();
        }
        cache.put(view, glassForNotes);
        return glassForNotes;
    }

    static {
        Paint paint = new Paint(1);
        RIM = paint;
        RIM_RECT = new RectF();
        paint.setStyle(Paint.Style.STROKE);
        NO_ARGS = new Object[0];
        GROUP_BASE = SpringCascade.tuning(0, 1, false, true);
        GROUP_MIDDLE = SpringCascade.tuning(1, 2, false, true);
        HELD = new WeakHashMap();
        CHECKED = new WeakHashMap();
        SET = new WeakHashMap();
    }

    private static final class Stack {
        boolean collapsed;
        boolean dark;
        long lastFrame;
        boolean started;
        int tuningDepth;
        final Glass[] ghosts = new Glass[2];
        final Logic.Spring[] springs = new Logic.Spring[2];
        float radius = -1.0f;
        int depth = 1;

        Stack() {
            int i = 0;
            while (true) {
                Logic.Spring[] springArr = this.springs;
                if (i >= springArr.length) {
                    return;
                }
                springArr[i] = new Logic.Spring(Logic.Spring.REVEAL);
                i++;
            }
        }
    }

    public static void drawGroupStack(Canvas canvas, ViewGroup viewGroup, View view) throws ReflectiveOperationException {
        return;
    }

    private static void unusedDrawGroupStack(Canvas canvas, ViewGroup viewGroup, View view) throws ReflectiveOperationException {
        int iIntValue;
        if (Hook.notifGlass && rowType.isInstance(view) && resolve(view)) {
            Boolean bool = Boolean.TRUE;
            Method method = summaryWithChildren;
            Object[] objArr = NO_ARGS;
            if (bool.equals(method.invoke(view, objArr))) {
                boolean zEquals = Boolean.TRUE.equals(childrenExpanded.invoke(view, objArr));
                boolean z = !zEquals;
                Stack stack = STACK_CACHE.get(view);
                if (zEquals && stack == null) {
                    return;
                }
                Object objInvoke = attachedChildren == null ? null : attachedChildren.invoke(view, objArr);
                List list = objInvoke instanceof List ? (List) objInvoke : null;
                resolveBgMembers(view, null);
                View view2 = fRowBgNormal != null ? (View) fRowBgNormal.get(view) : null;
                boolean showNoBg = fRowShowNoBg != null && fRowShowNoBg.getBoolean(view);
                if (view2 == null || view2.getVisibility() != 0 || showNoBg) {
                    if (list == null || list.isEmpty() || fRowBgNormal == null) {
                        return;
                    } else {
                        view2 = (View) fRowBgNormal.get(list.get(0));
                    }
                }
                View view3 = view2;
                if (view3 == null || !Hook.noteGlassy(view3)) {
                    return;
                }
                resolveBgMembers(view, view3);
                if (mBgGetActualHeight == null) {
                    return;
                }
                Object hRes = mBgGetActualHeight.invoke(view3, NO_ARGS);
                iIntValue = hRes instanceof Integer ? ((Integer) hRes).intValue() : 0;
                int clipBottom = fBgClipBottom != null ? fBgClipBottom.getInt(view3) : 0;
                if (iIntValue <= 0 || clipBottom > 0) {
                    return;
                }
                int intField = fBgActualWidth != null ? fBgActualWidth.getInt(view3) : view3.getWidth();
                if (intField < 0) {
                    intField = view3.getWidth();
                }
                if (intField <= 0) {
                    return;
                }
                int width = view3.getLayoutDirection() == 1 ? view3.getWidth() - intField : 0;
                Glass glassCardGlass = cardGlass(view3, Glass.dark);
                NotificationBounds.set(glassCardGlass, view3, width, intField + width, iIntValue);
                Rect bounds = glassCardGlass.getBounds();
                int iSave = canvas.save();
                try {
                    float fTransformFromList = transformFromList(canvas, viewGroup, view3);
                    if (fTransformFromList > 0.0f) {
                        drawStack(canvas, viewGroup, view, view3, glassCardGlass, bounds.left, bounds.right, iIntValue, z, stack, list, fTransformFromList);
                    }
                } finally {
                    canvas.restoreToCount(iSave);
                }
            }
        }
    }

    private static float transformFromList(Canvas canvas, ViewGroup viewGroup, View view) {
        if (view == viewGroup) {
            return 1.0f;
        }
        if (!(view.getParent() instanceof View) || view.getVisibility() != 0) {
            return 0.0f;
        }
        View view2 = (View) view.getParent();
        float fTransformFromList = transformFromList(canvas, viewGroup, view2) * view.getAlpha();
        if (fTransformFromList > 0.0f) {
            canvas.translate(view.getLeft() - view2.getScrollX(), view.getTop() - view2.getScrollY());
            canvas.concat(view.getMatrix());
        }
        return fTransformFromList;
    }

    private static void drawStack(Canvas canvas, ViewGroup viewGroup, View view, View view2, Glass glass, int i, int i2, int i3, boolean z, Stack stack, List<?> list, float f) throws ReflectiveOperationException {
        Stack stack2;
        float f2;
        Glass glassSteady;
        float f3;
        int size;
        long jUptimeMillis = SystemClock.uptimeMillis();
        if (stack == null) {
            stack2 = new Stack();
            STACK_CACHE.put(view, stack2);
        } else {
            stack2 = stack;
        }
        if (z) {
            Object objInvoke = childCount == null ? null : childCount.invoke(view, NO_ARGS);
            if (objInvoke instanceof Integer) {
                size = ((Integer) objInvoke).intValue();
            } else {
                size = list != null ? list.size() : 2;
            }
            stack2.depth = NotifLayout.stackDepth(size);
        }
        boolean zAreAnimatorsEnabled = ValueAnimator.areAnimatorsEnabled();
        boolean z2 = (stack2.collapsed == z && stack2.depth == stack2.tuningDepth) ? false : true;
        float f4 = stack2.lastFrame == 0 ? 0.0f : (jUptimeMillis - stack2.lastFrame) / 1000.0f;
        int i4 = 0;
        boolean zStep = true;
        boolean z3 = false;
        while (i4 < stack2.springs.length) {
            Logic.Spring spring = stack2.springs[i4];
            if (z2) {
                f3 = 0.0f;
                spring.tune(SpringCascade.layerFraction(i4, stack2.depth, z ^ true) == 0.0f ? GROUP_BASE : GROUP_MIDDLE);
            } else {
                f3 = 0.0f;
            }
            float f5 = (!z || i4 >= stack2.depth) ? f3 : 1.0f;
            spring.target = f5;
            if (!stack2.started || !zAreAnimatorsEnabled) {
                spring.value = f5;
                spring.velocity = f3;
            } else {
                zStep &= spring.step(f4);
            }
            z3 |= spring.value > 0.002f;
            i4++;
        }
        float f6 = 0.0f;
        if (stack2.started && stack2.collapsed != z) {
            int i5 = stack2.depth;
            StringBuilder sb = new StringBuilder("group expanded=");
            sb.append(!z);
            sb.append(" layers=");
            sb.append(i5);
            sb.append(" animated=");
            sb.append(zAreAnimatorsEnabled);
            Log.d("GlassUI-Cascade", sb.toString());
        }
        stack2.started = true;
        stack2.collapsed = z;
        stack2.tuningDepth = stack2.depth;
        if (zStep) {
            jUptimeMillis = 0;
        }
        stack2.lastFrame = jUptimeMillis;
        activeGroupAnimation = !zStep;
        if (!zStep) {
            viewGroup.postInvalidateOnAnimation();
        }
        if (z3) {
            Resources resources = view2.getResources();
            int i6 = resources.getDisplayMetrics().widthPixels;
            float f7 = resources.getDisplayMetrics().density;
            float fRadius = radius(resources);
            if (stack2.dark != Glass.dark || stack2.radius != fRadius || stack2.ghosts[0] == null) {
                stack2.dark = Glass.dark;
                stack2.radius = fRadius;
                int i7 = 0;
                while (i7 < stack2.ghosts.length) {
                    Glass[] glassArr = stack2.ghosts;
                    if (Glass.dark) {
                        f2 = fRadius;
                        glassSteady = new Glass(f2, GlassTokens.ghost(true), GlassTokens.ghost(true), 0.5f, 0.5f);
                    } else {
                        f2 = fRadius;
                        glassSteady = new Glass(f2, GlassTokens.ghost(false), GlassTokens.ghost(false), 0.5f, 0.5f).steady();
                    }
                    glassArr[i7] = glassSteady;
                    i7++;
                    fRadius = f2;
                }
            }
            int iMax = Math.max(0, i3 - Math.round(glass.getBounds().height() * 0.5f));
            int i8 = stack2.depth;
            while (i8 >= 1) {
                int i9 = i8 - 1;
                float f8 = stack2.springs[i9].value;
                float fStackPeek = NotifLayout.stackPeek(i6, f7, i8, stack2.depth, f8);
                int iRound = i3 + Math.round(NotifLayout.stackPeek(i6, f7, i9, stack2.depth, i8 > 1 ? stack2.springs[i8 - 2].value : f6));
                int iRound2 = i3 + Math.round(fStackPeek);
                if (iRound2 > iRound) {
                    int iRound3 = Math.round(NotifLayout.stackLayerInset(i6, f7, i8));
                    Glass glass2 = stack2.ghosts[i9];
                    int iSave = canvas.save();
                    canvas.clipRect(i, iRound, i2, iRound2);
                    int i10 = i + iRound3;
                    int i11 = i2 - iRound3;
                    glass2.setBounds(i10, iMax, i11, iRound2);
                    int iRound4 = Math.round(NotifLayout.stackAlpha(i8) * Math.min(1.0f, f8) * f);
                    glass2.setAlpha(iRound4);
                    glass2.draw(canvas);
                    float fMax = Math.max(1.0f, 0.8f * f7);
                    Paint paint = RIM;
                    paint.setStrokeWidth(fMax);
                    paint.setColor(Glass.dark ? -1 : 0xFF000000);
                    paint.setAlpha(Math.round(iRound4 * (Glass.dark ? 0.32f : 0.14f)));
                    float fCornerFor = glass2.cornerFor((i2 - i) - (iRound3 * 2), iRound2 - iMax);
                    RectF rectF = RIM_RECT;
                    float f9 = fMax / 2.0f;
                    rectF.set(i10 + f9, iMax + f9, i11 - f9, iRound2 - f9);
                    canvas.drawRoundRect(rectF, fCornerFor, fCornerFor, paint);
                    canvas.restoreToCount(iSave);
                }
                i8--;
                f6 = 0.0f;
            }
        }
    }

    private static Method findZeroArgMethod(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static boolean resolve(Object obj) {
        Class<?> cls = obj == null ? null : obj.getClass();
        if (cls == null) {
            return false;
        }
        if (cls == rowClass) {
            return (summaryWithChildren == null || childrenExpanded == null) ? false : true;
        }
        Method method = findZeroArgMethod(cls, "isSummaryWithChildren");
        Method method2 = findZeroArgMethod(cls, "areChildrenExpanded");
        attachedChildren = findZeroArgMethod(cls, "getAttachedChildren");
        summaryWithChildren = method;
        childrenExpanded = method2;
        childCount = findZeroArgMethod(cls, "getNotificationChildCount");
        rowClass = cls;
        return (method == null || method2 == null) ? false : true;
    }

    static void install(ClassLoader classLoader) {
        Log.i("GlassUI_Time", "NotifCards.install() called");
        try {
            rowType = XposedHelpers.findClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", classLoader);
        } catch (Throwable th) {
            Hook.log("notification stack: row class not found: " + String.valueOf(th));
        }
        try {
            Set<XC_MethodHook.Unhook> setHookAllMethods = XposedBridge.hookAllMethods(XposedHelpers.findClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", classLoader), "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    try {
                        NotifCards.arrange((ViewGroup) methodHookParam.thisObject);
                    } catch (Throwable th2) {
                        Hook.log("notification card layout skipped: " + String.valueOf(th2));
                    }
                }
            });
            if (setHookAllMethods == null || setHookAllMethods.isEmpty()) {
                Hook.log("notification card layout: no onLayout to hook");
            }
        } catch (Throwable th2) {
            Hook.log("notification card layout not hooked: " + String.valueOf(th2));
        }
        for (String headerCls : new String[]{"android.view.NotificationTopLineView", "android.view.NotificationHeaderView"}) {
            try {
                Class<?> cls = XposedHelpers.findClass(headerCls, classLoader);
                XposedBridge.hookAllMethods(cls, "onLayout", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                        try {
                            if (!Hook.notifGlass || !(param.thisObject instanceof View)) {
                                return;
                            }
                            ViewGroup row = NotifCards.rowOf((View) param.thisObject);
                            if (row != null) {
                                NotifCards.arrange(row);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
        installStackDrawing(classLoader);
        installTapFeedback(classLoader);
        dev.colorcc.feedback.NotifSwipeHaptics.install(classLoader);
    }

    private static void installStackDrawing(ClassLoader classLoader) {
        if (rowType == null) {
            return;
        }
        try {
            Class<?> clsFindClass = XposedHelpers.findClass("com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout", classLoader);
            XposedHelpers.findAndHookMethod(clsFindClass, "drawChild", Canvas.class, View.class, Long.TYPE, new XC_MethodHook() {
                private boolean reportedFailure;
                private int stretchSave = -1;

                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    ViewGroup viewGroup = (ViewGroup) methodHookParam.thisObject;
                    View view = (View) methodHookParam.args[1];
                    Canvas canvas = (Canvas) methodHookParam.args[0];
                    try {
                        Stretch stretch = (cachedStretchHost != null && cachedStretchHost.get() == viewGroup)
                                ? cachedStretch
                                : (Stretch) XposedHelpers.getAdditionalInstanceField(viewGroup, NotifCards.STRETCH);
                        if (stretch != null && (cachedStretchHost == null || cachedStretchHost.get() != viewGroup)) {
                            cachedStretchHost = new WeakReference<>(viewGroup);
                            cachedStretch = stretch;
                        }
                        float fOffset = stretch == null ? 0.0f : stretch.offset(viewGroup, view);
                        int footerClipY = NotificationFooterClip.getCanvasClipBottom(viewGroup, view);
                        boolean iosStacked = NotificationFooterClip.applyCanvasStack(canvas, viewGroup, view);
                        if (fOffset > 0.0f || footerClipY >= 0 || iosStacked) {
                            if (!iosStacked) {
                                this.stretchSave = canvas.save();
                            } else {
                                this.stretchSave = NotificationFooterClip.consumeCanvasSave();
                            }
                            if (footerClipY >= 0 && !iosStacked) {
                                canvas.clipRect(0, 0, viewGroup.getWidth(), footerClipY);
                            }
                            if (fOffset > 0.0f) {
                                canvas.translate(0.0f, fOffset);
                            }
                        }
                        NotifCards.drawGroupStack(canvas, viewGroup, view);
                    } catch (Throwable th) {
                        if (this.reportedFailure) {
                            return;
                        }
                        this.reportedFailure = true;
                        Hook.log("notification stack drawing skipped: " + String.valueOf(th));
                    }
                }

                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (this.stretchSave < 0) {
                        return;
                    }
                    ((Canvas) methodHookParam.args[0]).restoreToCount(this.stretchSave);
                    this.stretchSave = -1;
                }
            });
            installStackInvalidation(clsFindClass);
            installHeaderClip(clsFindClass);
            installStretchTracking(clsFindClass);
        } catch (Throwable th) {
            Hook.log("notification stack drawing unavailable: " + String.valueOf(th));
        }
    }

    private static void installStackInvalidation(Class<?> cls) {
        XposedBridge.hookAllMethods(cls, "avoidNotificationOverlaps", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                if (!activeGroupAnimation) {
                    return;
                }
                View view = (View) methodHookParam.thisObject;
                if (!Hook.controlsCoverNotifications() && Hook.notifGlass && view.isShown()) {
                    view.invalidate();
                }
            }
        });
    }

    private static void installHeaderClip(Class<?> cls) {
        XposedHelpers.findAndHookMethod(cls, "dispatchDraw", Canvas.class, new XC_MethodHook() {
            private int saved = -1;

            @Override
            protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                View view = (View) methodHookParam.thisObject;
                if (view instanceof ViewGroup vg) {
                    NotificationFooterClip.beginStackDraw(vg);
                }
                int iNotificationClipTop = Math.max(
                        Hook.notificationClipTop(view),
                        StatusBarTransitionHelper.getStackClipTopLocal(view)
                );
                if (iNotificationClipTop == 0) {
                    return;
                }
                Canvas canvas = (Canvas) methodHookParam.args[0];
                this.saved = canvas.save();
                canvas.clipRect(0, iNotificationClipTop, view.getWidth(), view.getHeight());
            }

            @Override
            protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                if (this.saved < 0) {
                    return;
                }
                ((Canvas) methodHookParam.args[0]).restoreToCount(this.saved);
                this.saved = -1;
            }
        });
    }

    private static void installStretchTracking(Class<?> cls) {
        try {
            final Field declaredField = cls.getDeclaredField("mOwnScrollY");
            declaredField.setAccessible(true);
            XposedHelpers.findAndHookMethod(cls, "dispatchTouchEvent", MotionEvent.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    ViewGroup viewGroup = (ViewGroup) methodHookParam.thisObject;
                    MotionEvent motionEvent = (MotionEvent) methodHookParam.args[0];
                    Stretch stretch = (Stretch) XposedHelpers.getAdditionalInstanceField(viewGroup, NotifCards.STRETCH);
                    if (!Hook.layeredOverscroll || !Hook.notifGlass || !ValueAnimator.areAnimatorsEnabled() || !Hook.canStretchNotifications()) {
                        if (stretch != null) {
                            stretch.cancel();
                            return;
                        }
                        return;
                    }
                    if (stretch == null && motionEvent.getActionMasked() == 0) {
                        stretch = new Stretch(viewGroup);
                        XposedHelpers.setAdditionalInstanceField(viewGroup, NotifCards.STRETCH, stretch);
                        cachedStretchHost = new WeakReference<>(viewGroup);
                        cachedStretch = stretch;
                    }
                    if (stretch != null) {
                        try {
                            stretch.touch(viewGroup, motionEvent, declaredField.getInt(viewGroup) <= 0);
                        } catch (IllegalAccessException unused) {
                            stretch.cancel();
                        }
                    }
                }
            });
        } catch (Throwable th) {
            Hook.log("notification stretch unavailable: " + String.valueOf(th));
        }
    }

    static final class Stretch {
        private boolean armed;
        private float downX;
        private float downY;
        private boolean dragging;
        private final WeakReference<ViewGroup> list;
        private final LayeredPullMotion pull = new LayeredPullMotion(new Motion(new Runnable() {
            @Override
            public final void run() {
                Stretch.this.cancel();
            }
        }), new Motion.Listener() {
            @Override
            public final void onValue(float f, float f2) {
                Stretch.this.drawAgain(f, f2);
            }
        });
        private final float slop;

        Stretch(ViewGroup viewGroup) {
            this.list = new WeakReference<>(viewGroup);
            this.slop = ViewConfiguration.get(viewGroup.getContext()).getScaledTouchSlop();
        }

        public void drawAgain(float f, float f2) {
            ViewGroup viewGroup = this.list.get();
            if (viewGroup != null) {
                viewGroup.invalidate();
            }
        }

        void touch(ViewGroup viewGroup, MotionEvent motionEvent, boolean z) {
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                this.armed = z;
                this.dragging = false;
                this.downX = motionEvent.getRawX();
                this.downY = motionEvent.getRawY();
                return;
            }
            if (actionMasked != 1) {
                if (actionMasked == 2) {
                    if (!z) {
                        this.armed = false;
                        this.dragging = false;
                        this.pull.release();
                        return;
                    }
                    float rawY = motionEvent.getRawY() - this.downY;
                    if (this.armed && Math.max(Math.abs(rawY), Math.abs(motionEvent.getRawX() - this.downX)) > this.slop) {
                        this.dragging = rawY > Math.abs(motionEvent.getRawX() - this.downX);
                        this.armed = false;
                    }
                    if (this.dragging) {
                        this.pull.follow(LayeredOverscroll.fraction(rawY - this.slop, viewGroup.getHeight()));
                        return;
                    }
                    return;
                }
                if (actionMasked != 3 && actionMasked != 5) {
                    return;
                }
            }
            this.armed = false;
            this.dragging = false;
            this.pull.release();
        }

        float offset(ViewGroup viewGroup, View view) {
            if (Hook.layeredOverscroll && Hook.notifGlass && this.pull.value() > 0.0f && NotifCards.rowType.isInstance(view)) {
                int i = 0;
                for (int i2 = 0; i2 < viewGroup.getChildCount(); i2++) {
                    View childAt = viewGroup.getChildAt(i2);
                    if (childAt == view) {
                        return LayeredOverscroll.rowOffset(this.pull.value(), i);
                    }
                    if (childAt.getVisibility() == 0 && NotifCards.rowType.isInstance(childAt)) {
                        i++;
                    }
                }
            }
            return 0.0f;
        }

        void cancel() {
            this.dragging = false;
            this.armed = false;
            this.pull.reset();
        }
    }

    private static void installTapFeedback(ClassLoader classLoader) {
        try {
            XposedHelpers.findAndHookMethod("com.android.systemui.statusbar.notification.collection.NotificationEntryAdapter", classLoader, "onEntryClicked", XposedHelpers.findClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", classLoader), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (Hook.notifGlass && (methodHookParam.args[0] instanceof View)) {
                        View view = (View) methodHookParam.args[0];
                        try {
                            Object objectField = XposedHelpers.getObjectField(view, "mStatusBarStateController");
                            if (!view.isShown() || objectField == null) {
                                return;
                            }
                            Integer num = 0;
                            if (num.equals(XposedHelpers.callMethod(objectField, "getState", new Object[0])) && Boolean.FALSE.equals(XposedHelpers.callMethod(view, "isHeadsUpState", new Object[0]))) {
                                view.performHapticFeedback(6);
                            }
                        } catch (Throwable unused) {
                        }
                    }
                }
            });
        } catch (Throwable th) {
            Hook.log("notification card tap feedback unavailable: " + String.valueOf(th));
        }
    }

    static void arrange(ViewGroup viewGroup) {
        boolean z;
        float f;
        boolean z2;
        ViewGroup viewGroup2 = viewGroup;
        boolean z3 = Hook.notifGlass;
        if (putBack < 12) {
            Log.i("GlassUI_Time", "arrange() row=" + (viewGroup2 != null ? viewGroup2.getClass().getSimpleName() : "null")
                    + " notifGlass=" + z3 + " pillId=" + pillId + " timeId=" + timeId);
        }
        Resources resources = viewGroup2.getResources();
        if (pillId == -1) {
            pillId = resources.getIdentifier("expand_button_pill", "id", "android");
            topId = resources.getIdentifier("notification_top_line", "id", "android");
            timeId = resources.getIdentifier("time", "id", "android");
            rightIconId = resources.getIdentifier("right_icon", "id", "android");
            startTagId = resources.getIdentifier("transformation_start_x_tag", "id", "com.android.systemui");
        }
        if (z3 || XposedHelpers.getAdditionalInstanceField(viewGroup2, ARRANGED) != null) {
            XposedHelpers.setAdditionalInstanceField(viewGroup2, ARRANGED, z3 ? Boolean.TRUE : null);
            ArrayList<View> arrayList = new ArrayList();
            collect(viewGroup2, pillId, arrayList);
            int iRound = Math.round(resources.getDisplayMetrics().density * 8.0f);
            Rect rect = new Rect();
            Rect rect2 = new Rect();
            Rect rect3 = new Rect();
            Rect rect4 = new Rect();
            for (View view : arrayList) {
                ViewGroup viewGroupOwner = owner(view, topId, viewGroup2);
                View viewFindViewById = viewGroupOwner == null ? null : viewGroupOwner.findViewById(topId);
                View viewFindViewById2 = findTimestampView(viewGroupOwner, viewFindViewById);
                if (viewFindViewById2 != null && putBack < 8) {
                    Log.d("GlassUI_Time", "timeView=" + viewFindViewById2.getClass().getName()
                            + " id=" + viewFindViewById2.getId()
                            + " parent=" + (viewFindViewById2.getParent() != null ? viewFindViewById2.getParent().getClass().getName() : "null")
                            + " l=" + viewFindViewById2.getLeft() + " r=" + viewFindViewById2.getRight());
                }
                if (viewFindViewById != null) {
                    watchTopLine(viewFindViewById);
                }
                if (viewFindViewById2 != null) {
                    watchTopLine(viewFindViewById2);
                    if (viewFindViewById2.getParent() instanceof ViewGroup timeParent) {
                        hookTimeParent(timeParent);
                    }
                }
                float fMax = 0.0f;
                if (!z3 || viewFindViewById == null || viewFindViewById.getHeight() <= 0 || view.getHeight() <= 0) {
                    z = z3;
                    f = 0.0f;
                } else {
                    place(viewGroupOwner, view, rect);
                    place(viewGroupOwner, viewFindViewById, rect2);
                    float fExactCenterY = rect2.exactCenterY() - rect.exactCenterY();
                    if (viewFindViewById2 == null || viewFindViewById2.getVisibility() != 0 || viewFindViewById2.getWidth() <= 0) {
                        z = z3;
                    } else {
                        place(viewGroupOwner, viewFindViewById2, rect3);
                        int iMin = rect.left - iRound;
                        // Allow time to draw cleanly past wrap_content parent bounds up to viewGroupOwner
                        for (ViewParent p = viewFindViewById2.getParent(); p instanceof ViewGroup vg; p = vg.getParent()) {
                            vg.setClipChildren(false);
                            vg.setClipToPadding(false);
                            if (vg == viewGroupOwner) {
                                break;
                            }
                        }
                        int minLeftInParent = 0;
                        if (viewFindViewById2.getParent() instanceof ViewGroup) {
                            ViewGroup viewGroup3 = (ViewGroup) viewFindViewById2.getParent();
                            int timeIdx = viewGroup3.indexOfChild(viewFindViewById2);
                            for (int i = 0; i < viewGroup3.getChildCount(); i++) {
                                View childAt = viewGroup3.getChildAt(i);
                                if (childAt == viewFindViewById2 || childAt.getVisibility() != 0 || childAt.getWidth() <= 0) {
                                    continue;
                                }
                                if (i < timeIdx) {
                                    minLeftInParent = Math.max(minLeftInParent, childAt.getRight() + (iRound / 2));
                                } else if (childAt.getLeft() >= viewFindViewById2.getRight()) {
                                    place(viewGroupOwner, childAt, rect4);
                                    iMin = Math.min(iMin, rect4.left - (iRound / 2));
                                }
                            }
                        }
                        if (rightIconId != 0 && viewGroupOwner != null) {
                            View rightIcon = viewGroupOwner.findViewById(rightIconId);
                            if (rightIcon != null && rightIcon.getVisibility() == 0 && rightIcon.getWidth() > 0) {
                                place(viewGroupOwner, rightIcon, rect4);
                                if (rect4.left > rect2.left) {
                                    iMin = Math.min(iMin, rect4.left - iRound);
                                }
                            }
                        }
                        if (viewGroupOwner != null) {
                            int ownerHalfX = viewGroupOwner.getWidth() / 2;
                            iMin = clampTimeBeforeRightViews(viewGroupOwner, viewGroupOwner, viewFindViewById2, rect2, rect3, rect4, iRound, ownerHalfX, iMin, 0);
                        }
                        int dx = iMin - rect3.right;
                        int targetLeft = Math.max(minLeftInParent, viewFindViewById2.getLeft() + dx);
                        int clampedDx = targetLeft - viewFindViewById2.getLeft();
                        if (clampedDx != 0) {
                            viewFindViewById2.offsetLeftAndRight(clampedDx);
                        }
                        z = z3;
                        fMax = 0.0f;
                    }
                    f = 0.0f;
                    fMax = fExactCenterY;
                }
                if (view.getTranslationY() != fMax) {
                    view.setTranslationY(fMax);
                }
                if (viewFindViewById2 != null) {
                    if (viewFindViewById2.getTranslationX() != 0.0f) {
                        viewFindViewById2.setTranslationX(0.0f);
                    }
                    hold(viewFindViewById2, z3 ? 0.0f : Float.NaN);
                }
                viewGroup2 = viewGroup;
                z3 = z;
            }
        }
    }

    private static int clampTimeBeforeRightViews(
            ViewGroup owner, ViewGroup parent, View timeView,
            Rect titleRect, Rect timeRect, Rect tmpRect,
            int pad, int ownerHalfX, int curMaxRight, int depth) {
        if (parent == null || depth > 3) {
            return curMaxRight;
        }
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == null || child == timeView || child.getVisibility() != 0 || child.getWidth() <= 0 || child.getHeight() <= 0) {
                continue;
            }
            if (isAncestorOrSame(child, timeView)) {
                if (child instanceof ViewGroup childVg) {
                    curMaxRight = clampTimeBeforeRightViews(owner, childVg, timeView, titleRect, timeRect, tmpRect, pad, ownerHalfX, curMaxRight, depth + 1);
                }
                continue;
            }
            place(owner, child, tmpRect);
            boolean vertOverlap = tmpRect.top < timeRect.bottom && tmpRect.bottom > timeRect.top;
            if (vertOverlap && tmpRect.left > titleRect.left && tmpRect.centerX() >= ownerHalfX && !(child instanceof ViewGroup)) {
                curMaxRight = Math.min(curMaxRight, tmpRect.left - pad);
            } else if (child instanceof ViewGroup childVg && !(child instanceof android.widget.Button)) {
                // Check leaf widgets or avatar ImageViews inside right-side containers
                curMaxRight = clampTimeBeforeRightViews(owner, childVg, timeView, titleRect, timeRect, tmpRect, pad, ownerHalfX, curMaxRight, depth + 1);
            }
        }
        return curMaxRight;
    }

    private static boolean isAncestorOrSame(View candidate, View target) {
        if (candidate == target) return true;
        ViewParent p = target != null ? target.getParent() : null;
        while (p != null) {
            if (p == candidate) return true;
            p = p.getParent();
        }
        return false;
    }

    private static float transformStart(View view) {
        int i = startTagId;
        if (i == 0) {
            return Float.NaN;
        }
        Object tag = view.getTag(i);
        if (tag instanceof Float) {
            Float f = (Float) tag;
            if (f.floatValue() != -1.0f) {
                return f.floatValue();
            }
        }
        return Float.NaN;
    }

    private static void hookTimeParent(ViewGroup parent) {
        TIME_PARENTS.put(parent, Boolean.TRUE);
        Class<?> cls = parent.getClass();
        if (!HOOKED_TIME_PARENTS.add(cls)) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(cls, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam param) {
                    if (!Hook.notifGlass || !(param.thisObject instanceof View v) || !TIME_PARENTS.containsKey(v)) {
                        return;
                    }
                    ViewGroup row = NotifCards.rowOf(v);
                    if (row != null) {
                        NotifCards.arrange(row);
                    }
                }
            });
            Hook.log("NotifCards: hooked time parent " + cls.getName());
        } catch (Throwable ignored) {
        }
    }

    private static void hold(View view, float f) {
        if (Float.isNaN(f)) {
            HELD.remove(view);
            SET.remove(view);
            return;
        }
        HELD.put(view, Float.valueOf(f));
        ViewTreeObserver viewTreeObserver = view.getViewTreeObserver();
        if (viewTreeObserver.isAlive()) {
            Map<ViewTreeObserver, Boolean> map = CHECKED;
            if (map.containsKey(viewTreeObserver)) {
                return;
            }
            map.put(viewTreeObserver, Boolean.TRUE);
            viewTreeObserver.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public final boolean onPreDraw() {
                    return NotifCards.lambda$hold$0();
                }
            });
        }
    }

    static void enforceHeldForRow(View row) {
        if (!Hook.notifGlass || rowType == null || !rowType.isInstance(row)) {
            return;
        }
        for (Map.Entry<View, Float> entry : HELD.entrySet()) {
            View key = entry.getKey();
            if (key != null && key.getVisibility() == 0 && key.isAttachedToWindow()) {
                float target = entry.getValue().floatValue();
                if (Math.abs(key.getTranslationX() - target) > 0.5f) {
                    key.setTranslationX(target);
                }
            }
        }
    }

    private static android.widget.TextView findTimestampView(ViewGroup owner, View topLine) {
        if (timeId != 0 && owner != null) {
            View v = owner.findViewById(timeId);
            if (v instanceof android.widget.TextView tv && v.getVisibility() == View.VISIBLE && v.getWidth() > 0) {
                return tv;
            }
        }
        ViewGroup root = topLine instanceof ViewGroup ? (ViewGroup) topLine : owner;
        if (root == null) return null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof android.widget.TextView tv && child.getVisibility() == View.VISIBLE && child.getWidth() > 0) {
                String clsName = tv.getClass().getName();
                if (clsName.contains("DateTimeView") || clsName.contains("Time")) {
                    return tv;
                }
            } else if (child instanceof ViewGroup vg) {
                android.widget.TextView found = findTimestampView(vg, vg);
                if (found != null) return found;
            }
        }
        return null;
    }

    static boolean lambda$hold$0() {
        try {
            if (!Hook.notifGlass) {
                return true;
            }
            for (Map.Entry<View, Float> entry : HELD.entrySet()) {
                View key = entry.getKey();
                float fFloatValue = entry.getValue().floatValue();
                if (key != null && key.isAttachedToWindow()) {
                    float translationX = key.getTranslationX();
                    SET.remove(key);
                    if (key.getVisibility() == 0 && Math.abs(translationX - fFloatValue) > 0.5f) {
                        key.setTranslationX(fFloatValue);
                        int i = putBack;
                        putBack = i + 1;
                        if (i < 5) {
                            Hook.log("notification time locked against Samsung jump");
                        }
                    }
                }
            }
        } catch (Throwable th) {
            Hook.log("notification time check: " + String.valueOf(th));
        }
        return true;
    }

    private static void watchTopLine(View view) {
        if (XposedHelpers.getAdditionalInstanceField(view, TOP_WATCHED) != null) {
            return;
        }
        XposedHelpers.setAdditionalInstanceField(view, TOP_WATCHED, Boolean.TRUE);
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public final void onLayoutChange(View view2, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
                NotifCards.lambda$watchTopLine$1(view2, i, i2, i3, i4, i5, i6, i7, i8);
            }
        });
    }

    static void lambda$watchTopLine$1(View view, int i, int i2, int i3, int i4, int i5, int i6, int i7, int i8) {
        ViewGroup viewGroupRowOf = rowOf(view);
        if (viewGroupRowOf == null) {
            return;
        }
        try {
            arrange(viewGroupRowOf);
        } catch (Throwable th) {
            Hook.log("notification time not placed: " + String.valueOf(th));
        }
    }

    private static ViewGroup rowOf(View view) {
        for (ViewParent parent = view.getParent(); parent instanceof ViewGroup; parent = ((ViewGroup) parent).getParent()) {
            if (parent.getClass().getName().endsWith("ExpandableNotificationRow")) {
                return (ViewGroup) parent;
            }
        }
        return null;
    }

    private static ViewGroup owner(View view, int i, ViewGroup viewGroup) {
        ViewParent parent = view.getParent();
        while (parent instanceof ViewGroup) {
            ViewGroup viewGroup2 = (ViewGroup) parent;
            if (viewGroup2.findViewById(i) != null) {
                return viewGroup2;
            }
            if (viewGroup2 == viewGroup) {
                return null;
            }
            parent = viewGroup2.getParent();
        }
        return null;
    }

    private static void place(ViewGroup viewGroup, View view, Rect rect) {
        rect.set(0, 0, view.getWidth(), view.getHeight());
        viewGroup.offsetDescendantRectToMyCoords(view, rect);
    }

    private static void collect(View view, int i, List<View> list) {
        if (i == 0) {
            return;
        }
        if (view.getId() == i) {
            list.add(view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            for (int i2 = 0; i2 < viewGroup.getChildCount(); i2++) {
                collect(viewGroup.getChildAt(i2), i, list);
            }
        }
    }
}
