package dev.colorcc;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import dev.colorcc.compat.XposedHelpers;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

public final class NotificationFooterClip {
    private static final WeakHashMap<Panel, View> TARGETS = new WeakHashMap<>();
    private static final Object[] NO_ARGS = new Object[0];
    private static volatile int activeClipScreenY = Integer.MAX_VALUE;
    private static volatile int activeHardFloorScreenY = Integer.MAX_VALUE;
    private static volatile int cachedStackScreenTop = 0;
    private static volatile float cachedDensity = 3.0f;
    private static volatile int pendingCanvasSave = -1;
    private static final int[] STACK_LOC = new int[2];
    private static final int[] TMP_LOC = new int[2];

    // Cached Panel / NotifChrome / Footer / Row reflection handles (zero XposedHelpers lookups per frame)
    private static Field fPanelNotifChrome;
    private static Field fPanelNotifShow;
    private static Field fPanelOpen;
    private static Method mPanelLiveNotifAlpha;
    private static Method mPanelStockView;
    private static Method mPanelLocked;
    private static boolean panelResolved = false;
    private static boolean lastIdleCollapsed = false;
    private static boolean lastLockedState = false;

    private static Field fChromeBell;
    private static Field fChromeClear;

    private static Class<?> rowClass;
    private static Method mRowIsInShelf;
    private static Method mRowGetIntrinsicHeight;
    private static Method mRowGetAttachedChildren;
    private static Method mRowGetActualHeight;
    private static Method mRowGetClipBottomAmount;
    private static Field fRowBgNormal;

    private static Method mBgGetActualHeight;
    private static Field fBgClipBottom;

    private static WeakReference<View> cachedSettingBtn;
    private static WeakReference<View> cachedClearBtn;
    private static WeakReference<View> cachedStackRef;
    private static int cachedSettingId = 0;
    private static int cachedClearId = 0;
    private static int cachedStackId = -1;
    private static int lastGlazedLook = -99;
    private static boolean lastGlazedDark = false;
    private static boolean lastGlazedFooter = false;
    private static boolean cachedFooterInsideStack = false;
    private static boolean footerRelationResolved = false;
    private static int lastSyncedPanelW = -1;
    private static int lastSyncedPanelH = -1;
    private static boolean lastFooterVisible = false;

    private NotificationFooterClip() {
    }

    private static Method findMethodOrNull(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) return null;
        try {
            return XposedHelpers.findMethodBestMatch(cls, name, params);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void resolvePanel(Panel panel, Object chrome) {
        if (!panelResolved && panel != null) {
            fPanelNotifChrome = XposedHelpers.findFieldIfExists(panel.getClass(), "notifChrome");
            fPanelNotifShow = XposedHelpers.findFieldIfExists(panel.getClass(), "notifShow");
            fPanelOpen = XposedHelpers.findFieldIfExists(panel.getClass(), "open");
            mPanelLiveNotifAlpha = findMethodOrNull(panel.getClass(), "liveNotifAlpha");
            mPanelStockView = findMethodOrNull(panel.getClass(), "stockView", String.class);
            mPanelLocked = findMethodOrNull(panel.getClass(), "locked");
            panelResolved = true;
        }
        if (chrome != null && fChromeBell == null) {
            fChromeBell = XposedHelpers.findFieldIfExists(chrome.getClass(), "bell");
            fChromeClear = XposedHelpers.findFieldIfExists(chrome.getClass(), "clear");
        }
    }

    private static void resolveRow(View child) {
        if (rowClass != null) return;
        Class<?> cls = child.getClass();
        rowClass = cls;
        mRowIsInShelf = findMethodOrNull(cls, "isInShelf");
        mRowGetIntrinsicHeight = findMethodOrNull(cls, "getIntrinsicHeight");
        mRowGetAttachedChildren = findMethodOrNull(cls, "getAttachedChildren");
        mRowGetActualHeight = findMethodOrNull(cls, "getActualHeight");
        mRowGetClipBottomAmount = findMethodOrNull(cls, "getClipBottomAmount");
        fRowBgNormal = XposedHelpers.findFieldIfExists(cls, "mBackgroundNormal");
    }

    private static void resolveBg(View bg) {
        if (mBgGetActualHeight != null || bg == null) return;
        Class<?> cls = bg.getClass();
        mBgGetActualHeight = findMethodOrNull(cls, "getActualHeight");
        fBgClipBottom = XposedHelpers.findFieldIfExists(cls, "mClipBottomAmount");
    }

    private static boolean isPanelLocked(Panel panel) {
        if (panel == null || mPanelLocked == null) {
            return false;
        }
        try {
            Object res = mPanelLocked.invoke(panel, NO_ARGS);
            return res instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isStackVisiblyOpen() {
        View st = cachedStackRef != null ? cachedStackRef.get() : null;
        return st != null
                && st.isAttachedToWindow()
                && st.isShown()
                && st.getAlpha() >= 0.96f
                && !Hook.controlsCoverNotifications();
    }

    private static boolean isCollapsedIdleState(Panel panel, Object chrome) {
        try {
            if (isStackVisiblyOpen()) {
                return false;
            }
            boolean notifShow = fPanelNotifShow != null && fPanelNotifShow.getBoolean(panel);
            boolean qsOpen = fPanelOpen != null && fPanelOpen.getBoolean(panel);
            if (notifShow || qsOpen) {
                return false;
            }
            if (panel.getVisibility() == View.VISIBLE && panel.getAlpha() > 0.001f) {
                return false;
            }
            if (chrome instanceof View v && v.getVisibility() == View.VISIBLE) {
                return false;
            }
            return activeClipScreenY == Integer.MAX_VALUE;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean shouldSkipIdleSync(Panel panel) {
        if (panel == null) {
            return false;
        }
        try {
            resolvePanel(panel, null);
            boolean locked = isPanelLocked(panel);
            if (locked != lastLockedState) {
                lastLockedState = locked;
                lastIdleCollapsed = false;
                return false;
            }
            boolean notifShow = fPanelNotifShow != null && fPanelNotifShow.getBoolean(panel);
            boolean qsOpen = fPanelOpen != null && fPanelOpen.getBoolean(panel);
            if (notifShow || qsOpen || isStackVisiblyOpen() || (panel.getVisibility() == View.VISIBLE && panel.getAlpha() > 0.001f)) {
                lastIdleCollapsed = false;
                return false;
            }
            Object chrome = fPanelNotifChrome != null ? fPanelNotifChrome.get(panel) : null;
            if (chrome instanceof View v && v.getVisibility() == View.VISIBLE) {
                lastIdleCollapsed = false;
                return false;
            }
            if (activeClipScreenY != Integer.MAX_VALUE) {
                lastIdleCollapsed = false;
                return false;
            }
            return lastIdleCollapsed;
        } catch (Throwable ignored) {
            lastIdleCollapsed = false;
            return false;
        }
    }

    public static void sync(Panel panel) {
        if (panel == null) {
            return;
        }
        try {
            StatusBarTransitionHelper.apply(panel);
        } catch (Throwable ignored) {
        }
        try {
            resolvePanel(panel, null);
            Object chrome = fPanelNotifChrome != null ? fPanelNotifChrome.get(panel) : null;
            // Keep Samsung's native "Notification settings" + "Clear" glass footer pills
            // instead of NotifChrome's top-right bell disc and bottom-center X pill.
            if (chrome != null) {
                resolvePanel(panel, chrome);
                if (fChromeBell != null) hideView(fChromeBell.get(chrome));
                if (fChromeClear != null) hideView(fChromeClear.get(chrome));
            }

            View stack = TARGETS.get(panel);
            View root = panel.getRootView();
            if (root == null || root.getHeight() <= 0) {
                restore(panel);
                if (isCollapsedIdleState(panel, chrome)) {
                    lastIdleCollapsed = true;
                }
                return;
            }
            if (stack == null || !stack.isAttachedToWindow() || stack.getRootView() != root) {
                stack = findStack(panel, root);
            }
            if (stack == null || stack.getWidth() <= 0 || stack.getHeight() <= 0) {
                restore(panel);
                if (isCollapsedIdleState(panel, chrome)) {
                    lastIdleCollapsed = true;
                }
                return;
            }
            cachedStackRef = new WeakReference<>(stack);

            boolean shown = fPanelNotifShow != null && fPanelNotifShow.getBoolean(panel);
            float liveAlpha = 0.0f;
            if (shown && mPanelLiveNotifAlpha != null) {
                try {
                    Object res = mPanelLiveNotifAlpha.invoke(panel, NO_ARGS);
                    if (res instanceof Number n) {
                        liveAlpha = n.floatValue();
                    }
                } catch (Throwable ignored) {
                    liveAlpha = 1.0f;
                }
            }
            // Only apply bottom stacking and clip bounds once the shade has settled open.
            // Mid-pull-down / mid-close transitions stay completely untouched at native 120fps.
            boolean stackVisible = stack.isShown() && stack.getAlpha() >= 0.96f && !Hook.controlsCoverNotifications();
            boolean settledOpen = shown ? (liveAlpha >= 0.96f && !Hook.controlsCoverNotifications()) : stackVisible;
            if (!settledOpen) {
                if (activeClipScreenY != Integer.MAX_VALUE && stack.isShown() && stack.getAlpha() > 0.05f) {
                    lastIdleCollapsed = false;
                    return;
                }
                restore(panel);
                if (isCollapsedIdleState(panel, chrome)) {
                    lastIdleCollapsed = true;
                }
                return;
            }
            lastIdleCollapsed = false;

            View previous = TARGETS.get(panel);
            if (previous != null && previous != stack) {
                previous.setClipBounds(null);
            }
            TARGETS.put(panel, stack);

            View settingBtn = cachedSettingBtn != null ? cachedSettingBtn.get() : null;
            if (settingBtn == null || !settingBtn.isAttachedToWindow()) {
                settingBtn = findStock(panel, root, "noti_setting", true);
                cachedSettingBtn = settingBtn != null ? new WeakReference<>(settingBtn) : null;
            }
            View clearBtn = cachedClearBtn != null ? cachedClearBtn.get() : null;
            if (clearBtn == null || !clearBtn.isAttachedToWindow()) {
                clearBtn = findStock(panel, root, "clear_all", false);
                cachedClearBtn = clearBtn != null ? new WeakReference<>(clearBtn) : null;
            }

            // Only call Hook.glazeFooter() when theme state changes or native footer lost its Glass drawable
            boolean needsGlaze = Hook.footerGlass && (
                    lastGlazedLook != Glass.look
                    || lastGlazedDark != Glass.dark
                    || !lastGlazedFooter
                    || (settingBtn != null && settingBtn.isShown() && !(settingBtn.getBackground() instanceof Glass))
                    || (clearBtn != null && clearBtn.isShown() && !(clearBtn.getBackground() instanceof Glass)));
            if (needsGlaze) {
                try {
                    Hook.glazeFooter();
                    lastGlazedLook = Glass.look;
                    lastGlazedDark = Glass.dark;
                    lastGlazedFooter = true;
                } catch (Throwable ignored) {
                }
            } else if (!Hook.footerGlass && lastGlazedFooter) {
                lastGlazedFooter = false;
            }

            boolean footerVis = (settingBtn != null && settingBtn.isShown()) || (clearBtn != null && clearBtn.isShown());
            int pW = panel.getWidth();
            int pH = panel.getHeight();
            if (activeClipScreenY != Integer.MAX_VALUE
                    && pW == lastSyncedPanelW && pH == lastSyncedPanelH
                    && footerVis == lastFooterVisible) {
                return;
            }

            int footerTop = Integer.MAX_VALUE;
            footerTop = minVisibleTop(settingBtn, footerTop);
            footerTop = minVisibleTop(clearBtn, footerTop);
            if (footerTop == Integer.MAX_VALUE) {
                activeClipScreenY = Integer.MAX_VALUE;
                activeHardFloorScreenY = Integer.MAX_VALUE;
                lastFooterVisible = false;
                clearClip(stack);
                return;
            }

            float density = panel.getResources().getDisplayMetrics().density;
            cachedDensity = density;
            int newClipY = footerTop - Math.round(12.0f * density);
            int newFloorY = footerTop - Math.round(4.0f * density);
            boolean boundsChanged = activeClipScreenY == Integer.MAX_VALUE
                    || Math.abs(newClipY - activeClipScreenY) >= 4
                    || Math.abs(newFloorY - activeHardFloorScreenY) >= 4;
            boolean fullySettled = shown ? (liveAlpha >= 0.999f) : (stack.getAlpha() >= 0.999f);
            activeClipScreenY = newClipY;
            activeHardFloorScreenY = newFloorY;
            if (fullySettled) {
                lastSyncedPanelW = pW;
                lastSyncedPanelH = pH;
                lastFooterVisible = footerVis;
            } else {
                lastSyncedPanelW = -1;
            }

            if (!footerRelationResolved) {
                cachedFooterInsideStack = isDescendant(stack, settingBtn) || isDescendant(stack, clearBtn);
                footerRelationResolved = true;
            }

            if (cachedFooterInsideStack) {
                clearClip(stack);
            } else {
                stack.getLocationOnScreen(STACK_LOC);
                int clipBottom = activeHardFloorScreenY - STACK_LOC[1];
                if (clipBottom > 0 && clipBottom < stack.getHeight()) {
                    Rect cur = stack.getClipBounds();
                    if (cur == null || cur.left != 0 || cur.top != 0
                            || cur.right != stack.getWidth() || cur.bottom != clipBottom) {
                        stack.setClipBounds(new Rect(0, 0, stack.getWidth(), clipBottom));
                    }
                } else {
                    clearClip(stack);
                }
            }
            if (boundsChanged) {
                stack.invalidate();
            }
        } catch (Throwable ignored) {
            restore(panel);
        }
    }

    /** Called once per frame inside dispatchDraw to cache stack screen-Y for O(1) row math. */
    static void beginStackDraw(ViewGroup stack) {
        if (stack != null && activeClipScreenY != Integer.MAX_VALUE) {
            stack.getLocationOnScreen(STACK_LOC);
            cachedStackScreenTop = STACK_LOC[1];
            cachedDensity = stack.getResources().getDisplayMetrics().density;
        }
    }

    private static int getRowActualHeight(View child) {
        if (child == null) return 0;
        resolveRow(child);
        int best = Integer.MAX_VALUE;
        // 1. Check collapsed/intrinsic height first (handles collapsed notification groups accurately)
        if (mRowGetIntrinsicHeight != null) {
            try {
                Object intr = mRowGetIntrinsicHeight.invoke(child, NO_ARGS);
                if (intr instanceof Integer i && i > 0) {
                    best = Math.min(best, i);
                }
            } catch (Throwable ignored) {
            }
        }
        // 2. Check mBackgroundNormal on row OR first attached child (matches NotifCards.drawGroupStack)
        if (fRowBgNormal != null) {
            try {
                View bg = null;
                Object bgObj = fRowBgNormal.get(child);
                if (bgObj instanceof View v && v.getVisibility() == View.VISIBLE) {
                    bg = v;
                } else if (mRowGetAttachedChildren != null) {
                    Object childrenObj = mRowGetAttachedChildren.invoke(child, NO_ARGS);
                    if (childrenObj instanceof java.util.List<?> list && !list.isEmpty()) {
                        Object first = list.get(0);
                        Object childBg = fRowBgNormal.get(first);
                        if (childBg instanceof View v2) bg = v2;
                    }
                }
                if (bg != null) {
                    resolveBg(bg);
                    if (mBgGetActualHeight != null) {
                        Object res = mBgGetActualHeight.invoke(bg, NO_ARGS);
                        if (res instanceof Integer i && i > 0) {
                            int clipBottom = 0;
                            if (fBgClipBottom != null) {
                                try {
                                    clipBottom = Math.max(0, fBgClipBottom.getInt(bg));
                                } catch (Throwable ignored) {
                                }
                            }
                            int visible = i - clipBottom;
                            if (visible > 0) {
                                best = Math.min(best, visible);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // 3. Fallback to row's own getActualHeight()
        if (mRowGetActualHeight != null) {
            try {
                Object res = mRowGetActualHeight.invoke(child, NO_ARGS);
                if (res instanceof Integer i && i > 0) {
                    int clipBottom = 0;
                    if (mRowGetClipBottomAmount != null) {
                        try {
                            Object clipRes = mRowGetClipBottomAmount.invoke(child, NO_ARGS);
                            if (clipRes instanceof Integer c && c > 0) clipBottom = c;
                        } catch (Throwable ignored) {
                        }
                    }
                    int visible = i - clipBottom;
                    if (visible > 0) {
                        best = Math.min(best, visible);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (best != Integer.MAX_VALUE) {
            return best;
        }
        return child.getHeight();
    }

    /**
     * Applies 120fps iOS-style bottom card stacking directly on the Canvas inside
     * NotificationStackScrollLayout.drawChild() with zero uncached reflection.
     */
    static boolean applyCanvasStack(Canvas canvas, ViewGroup stack, View child) {
        pendingCanvasSave = -1;
        // Disabled: user requested removing the shrinking/smaller bottom notification stacking.
        // NotifCards falls back to getCanvasClipBottom() for clean footer clipping.
        return false;
    }

    private static boolean applyCanvasStackLegacyUnused(Canvas canvas, ViewGroup stack, View child) {
        pendingCanvasSave = -1;
        int stackLineY = activeClipScreenY;
        int hardFloorY = activeHardFloorScreenY;
        if (stackLineY == Integer.MAX_VALUE || canvas == null || stack == null || child == null) {
            return false;
        }
        if (child.getVisibility() != View.VISIBLE) {
            return false;
        }
        if (rowClass != null) {
            if (!rowClass.isInstance(child)) {
                return false;
            }
        } else {
            if (!child.getClass().getName().endsWith("ExpandableNotificationRow")) {
                return false;
            }
            resolveRow(child);
        }

        int viewH = child.getHeight();
        if (viewH <= 0) {
            return false;
        }

        // Fast O(1) geometric early exit: rows clearly above the footer threshold skip all work.
        float rowTopLocal = child.getTop() + child.getTranslationY();
        int rowTopScreen = Math.round(cachedStackScreenTop + rowTopLocal);
        if (rowTopScreen + viewH <= stackLineY) {
            return false;
        }

        int rowH = getRowActualHeight(child);
        if (rowH <= 0) {
            return false;
        }
        int rowBottomScreen = rowTopScreen + rowH;
        if (rowBottomScreen <= stackLineY) {
            return false;
        }

        // Let Samsung's hidden/shelf-collapsed rows stay hidden instead of jumping upward.
        if (mRowIsInShelf != null) {
            try {
                if (Boolean.TRUE.equals(mRowIsInShelf.invoke(child, NO_ARGS))) {
                    pendingCanvasSave = canvas.save();
                    canvas.clipRect(0, 0, 0, 0);
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }

        float overflow = rowBottomScreen - stackLineY;
        if (rowTopScreen >= hardFloorY || overflow > (rowH * 1.15f)) {
            pendingCanvasSave = canvas.save();
            canvas.clipRect(0, 0, 0, 0);
            return true;
        }

        float density = cachedDensity;
        float frac = Math.max(0.0f, Math.min(1.0f, overflow / Math.max(1.0f, rowH)));
        float scale = 1.0f - (frac * 0.08f);
        float tuckY = -Math.min(overflow * 0.30f, 16.0f * density);
        float alpha = Math.max(0.0f, 1.0f - (frac * 0.65f));

        if (alpha <= 0.03f) {
            pendingCanvasSave = canvas.save();
            canvas.clipRect(0, 0, 0, 0);
            return true;
        }

        int localHardFloor = hardFloorY - cachedStackScreenTop;
        int save = canvas.save();
        pendingCanvasSave = save;

        if (localHardFloor < stack.getHeight()) {
            canvas.clipRect(0, 0, stack.getWidth(), Math.max(0, localHardFloor));
        }

        float cx = child.getLeft() + child.getTranslationX() + (child.getWidth() * 0.5f);
        canvas.translate(0.0f, tuckY);
        canvas.scale(scale, scale, cx, rowTopLocal);
        return true;
    }

    static int consumeCanvasSave() {
        int s = pendingCanvasSave;
        pendingCanvasSave = -1;
        return s;
    }

    static int getCanvasClipBottom(ViewGroup stack, View child) {
        int floorY = activeHardFloorScreenY;
        if (floorY == Integer.MAX_VALUE || stack == null || child == null) {
            return -1;
        }
        if (rowClass != null ? !rowClass.isInstance(child) : !child.getClass().getName().endsWith("ExpandableNotificationRow")) {
            return -1;
        }
        int localBottom = floorY - cachedStackScreenTop;
        if (localBottom < stack.getHeight()) {
            return Math.max(0, localBottom);
        }
        return -1;
    }

    public static void clear(Panel panel) {
        lastIdleCollapsed = false;
        restore(panel);
    }

    private static void hideView(Object obj) {
        if (obj instanceof View v) {
            if (v.getVisibility() != View.GONE) {
                v.setVisibility(View.GONE);
            }
            if (v.getAlpha() != 0.0f) {
                v.setAlpha(0.0f);
            }
        }
    }

    private static void clearClip(View stack) {
        if (stack != null && stack.getClipBounds() != null) {
            stack.setClipBounds(null);
        }
    }

    private static int minVisibleTop(View v, int currentMin) {
        if (v == null || !v.isShown() || v.getHeight() <= 0 || v.getAlpha() <= 0.05f) {
            return currentMin;
        }
        v.getLocationOnScreen(TMP_LOC);
        int restingTop = Math.round(TMP_LOC[1] - v.getTranslationY());
        return Math.min(currentMin, restingTop);
    }

    private static boolean isDescendant(View ancestor, View child) {
        if (ancestor == null || child == null) {
            return false;
        }
        ViewParent p = child.getParent();
        while (p != null) {
            if (p == ancestor) {
                return true;
            }
            p = p.getParent();
        }
        return false;
    }

    private static View findStock(Panel panel, View root, String idName, boolean isSetting) {
        if (mPanelStockView != null) {
            try {
                Object v = mPanelStockView.invoke(panel, idName);
                if (v instanceof View view && view.isAttachedToWindow()) {
                    return view;
                }
            } catch (Throwable ignored) {
            }
        }
        int id = isSetting ? cachedSettingId : cachedClearId;
        if (id == 0) {
            id = panel.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (isSetting) cachedSettingId = id; else cachedClearId = id;
        }
        return id == 0 ? null : root.findViewById(id);
    }

    private static View findStack(Panel panel, View root) {
        if (cachedStackId == -1) {
            cachedStackId = panel.getResources().getIdentifier(
                    "notification_stack_scroller", "id", "com.android.systemui");
        }
        View byId = cachedStackId <= 0 ? null : root.findViewById(cachedStackId);
        if (byId != null) {
            return byId;
        }
        if (mPanelStockView != null) {
            try {
                View container = (View) mPanelStockView.invoke(panel, "notification_container_parent");
                View found = descend(container);
                if (found != null) {
                    return found;
                }
            } catch (Throwable ignored) {
            }
        }
        return descend(root);
    }

    private static View descend(View view) {
        if (view == null) {
            return null;
        }
        if (view.getClass().getName().contains("NotificationStackScrollLayout")) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = descend(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void restore(Panel panel) {
        lastSyncedPanelW = -1;
        lastSyncedPanelH = -1;
        lastFooterVisible = false;
        footerRelationResolved = false;
        if (activeClipScreenY == Integer.MAX_VALUE
                && activeHardFloorScreenY == Integer.MAX_VALUE
                && !TARGETS.containsKey(panel)) {
            return;
        }
        activeClipScreenY = Integer.MAX_VALUE;
        activeHardFloorScreenY = Integer.MAX_VALUE;
        View stack = TARGETS.remove(panel);
        clearClip(stack);
    }
}
