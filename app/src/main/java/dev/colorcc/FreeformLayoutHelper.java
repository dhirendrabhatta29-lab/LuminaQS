package dev.colorcc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import dev.colorcc.compat.XposedHelpers;
import dev.colorcc.settings.ControlSettings;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FreeformLayoutHelper {
    public static final String KEY_LAYOUT = "layout";
    public static final String KEY_PLACES = "places";
    public static final String KEY_PINS = "pins";
    public static final String KEY_PAGER_SIZES = "pager_sizes";
    public static final String KEY_LAND_LAYOUT = "land_layout";
    public static final String KEY_LAND_PLACES = "land_places";
    public static final String KEY_LAND_PINS = "land_pins";
    public static final String KEY_LAND_PAGER_SIZES = "land_pager_sizes";

    private static final String HANDLE_TAG = "glassui_corner_dragger";
    private static final String BADGE_TAG = "glassui_span_badge";
    private static final String EDITOR_COL_TAG = "glassui_editor_col";

    private static final int[][] SPAN_STEPS = {
        {1, 1}, {2, 1}, {4, 1}, {2, 2}
    };

    private static final Map<String, int[]> belowBarSpans = new LinkedHashMap<>();
    private static boolean pendingPagerDirty = false;
    private static boolean lastEditorSaved = false;
    private static Boolean lastOrientationLand = null;
    private static String savedPortLayout = null;
    private static String savedPortPlaces = null;
    private static String savedPortPins = null;
    private static String savedPortSizes = null;
    private static List<Object> lastPagerTiles = null;
    private static int lastPagerPerPage = 12;

    private FreeformLayoutHelper() {}

    public static int[] limits(char c) {
        char lc = Character.toLowerCase(c);
        if (lc == 'g') return new int[]{4, 4, 4, 4};
        if (lc == 's') return new int[]{2, 4, 1, 2};
        if (lc == 'v' || lc == 'l') return new int[]{1, 4, 1, 4};
        if (lc == 'm') return new int[]{2, 4, 2, 4};
        return new int[]{1, 4, 1, 4};
    }

    public static boolean isLandscapeNow(View v) {
        if (v == null) return false;
        try {
            int orient = v.getResources().getConfiguration().orientation;
            if (orient == android.content.res.Configuration.ORIENTATION_LANDSCAPE) return true;
            if (orient == android.content.res.Configuration.ORIENTATION_PORTRAIT) return false;
            int w = v.getWidth(), h = v.getHeight();
            if (w > 0 && h > 0) return w > h;
            android.util.DisplayMetrics dm = v.getResources().getDisplayMetrics();
            return dm != null && dm.widthPixels > dm.heightPixels;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String emptyToNull(String s) {
        return (s == null || s.trim().isEmpty()) ? null : s;
    }

    private static boolean useSeparateLandscape(View panel) {
        if (panel == null || !isLandscapeNow(panel)) return false;
        try {
            return prefs(panel.getContext()).getBoolean(ControlSettings.LAND_SEPARATE, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
    }

    public static Map<String, int[]> parseSpans(String raw) {
        LinkedHashMap<String, int[]> map = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String item : raw.split(",")) {
            int colon = item.lastIndexOf(':');
            if (colon <= 0 || colon >= item.length() - 1) continue;
            String key = item.substring(0, colon).trim();
            String wh = item.substring(colon + 1).trim();
            int x = wh.indexOf('x');
            if (x <= 0 || x >= wh.length() - 1) continue;
            try {
                int w = Math.max(1, Math.min(4, Integer.parseInt(wh.substring(0, x))));
                int h = Math.max(1, Math.min(3, Integer.parseInt(wh.substring(x + 1))));
                if (w > 1 || h > 1) map.put(key, new int[]{w, h});
            } catch (Throwable ignored) {}
        }
        return map;
    }

    public static String encodeSpans(Map<String, int[]> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, int[]> e : map.entrySet()) {
            int[] sz = e.getValue();
            if (sz == null || sz.length < 2 || (sz[0] <= 1 && sz[1] <= 1)) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(sz[0]).append('x').append(sz[1]);
        }
        return sb.toString();
    }

    private static Map<String, int[]> activePagerSizes(View panel) {
        try {
            SharedPreferences sp = prefs(panel.getContext());
            String raw = useSeparateLandscape(panel)
                    ? sp.getString(KEY_LAND_PAGER_SIZES, "")
                    : sp.getString(KEY_PAGER_SIZES, "");
            return parseSpans(raw);
        } catch (Throwable ignored) {
            return new LinkedHashMap<>();
        }
    }

    @SuppressWarnings("unchecked")
    public static boolean syncProfile(ViewGroup panel) {
        if (panel == null) return false;
        try {
            Object blocks = getField(panel, "blocks");
            if (blocks == null) return false;
            boolean land = useSeparateLandscape(panel);
            if (lastOrientationLand != null && lastOrientationLand.booleanValue() == land) return false;
            lastOrientationLand = land;

            SharedPreferences sp = prefs(panel.getContext());
            String rawLayout = emptyToNull(land ? sp.getString(KEY_LAND_LAYOUT, null) : sp.getString(KEY_LAYOUT, null));
            String rawPlaces = emptyToNull(land ? sp.getString(KEY_LAND_PLACES, null) : sp.getString(KEY_PLACES, null));
            String rawPins = emptyToNull(land ? sp.getString(KEY_LAND_PINS, null) : sp.getString(KEY_PINS, null));
            if (land && rawLayout == null && rawPlaces == null && rawPins == null) {
                String seedL = emptyToNull(sp.getString(KEY_LAYOUT, null));
                String seedP = emptyToNull(sp.getString(KEY_PLACES, null));
                String seedPins = emptyToNull(sp.getString(KEY_PINS, null));
                String seedSizes = emptyToNull(sp.getString(KEY_PAGER_SIZES, null));
                if (seedL != null || seedP != null || seedPins != null || seedSizes != null) {
                    SharedPreferences.Editor seedEd = sp.edit();
                    if (seedL != null) seedEd.putString(KEY_LAND_LAYOUT, seedL);
                    if (seedP != null) seedEd.putString(KEY_LAND_PLACES, seedP);
                    if (seedPins != null) seedEd.putString(KEY_LAND_PINS, seedPins);
                    if (seedSizes != null) seedEd.putString(KEY_LAND_PAGER_SIZES, seedSizes);
                    seedEd.apply();
                }
                rawLayout = seedL;
                rawPlaces = seedP;
                rawPins = seedPins;
            }
            String[] withTiles = Logic.withTiles(Logic.layout(rawLayout), rawPlaces);
            setField(panel, "layout", withTiles[0]);
            setField(panel, "places", withTiles[1]);
            Map<String, int[]> curPins = (Map<String, int[]>) getField(panel, "pins");
            if (curPins != null) {
                curPins.clear();
                curPins.putAll(Logic.pins(rawPins));
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void reapplyCurrentProfile(ViewGroup panel) {
        if (panel == null) return;
        lastOrientationLand = null;
        LandscapeHelper.syncOrientationProfile(panel);
    }

    public static void resetPortraitLayout(Context ctx) {
        if (ctx == null) return;
        try {
            prefs(ctx).edit()
                    .remove(KEY_LAYOUT)
                    .remove(KEY_PLACES)
                    .remove(KEY_PINS)
                    .remove(KEY_PAGER_SIZES)
                    .apply();
            lastOrientationLand = null;
        } catch (Throwable ignored) {}
    }

    public static void resetLandscapeLayout(Context ctx) {
        if (ctx == null) return;
        try {
            prefs(ctx).edit()
                    .remove(KEY_LAND_LAYOUT)
                    .remove(KEY_LAND_PLACES)
                    .remove(KEY_LAND_PINS)
                    .remove(KEY_LAND_PAGER_SIZES)
                    .apply();
            lastOrientationLand = null;
        } catch (Throwable ignored) {}
    }

    public static void beforeEditorOpen(Panel panel) {
        lastOrientationLand = null;
        if (panel != null) {
            try {
                SharedPreferences sp = prefs(panel.getContext());
                savedPortLayout = sp.getString(KEY_LAYOUT, null);
                savedPortPlaces = sp.getString(KEY_PLACES, null);
                savedPortPins = sp.getString(KEY_PINS, null);
                savedPortSizes = sp.getString(KEY_PAGER_SIZES, null);
            } catch (Throwable ignored) {}
        }
        pendingPagerDirty = false;
        belowBarSpans.clear();
        if (panel == null) return;
        try { belowBarSpans.putAll(activePagerSizes(panel)); } catch (Throwable ignored) {}
    }

    public static void afterEditorOpen(Panel panel, ViewGroup editor) {
        if (panel == null || editor == null) return;
        applyEditorLandscape(panel, editor);
        try {
            Object cgObj = getField(editor, "chosenGrid");
            if (!(cgObj instanceof ViewGroup chosen)) return;
            for (int i = 0; i < chosen.getChildCount(); i++) {
                View ch = chosen.getChildAt(i);
                if (ch instanceof FrameLayout fl) attachBelowBarDragger(panel, chosen, fl, i);
            }
            chosen.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override public void onChildViewAdded(View parent, View child) {
                    if (child instanceof FrameLayout fl) {
                        int idx = Math.max(0, chosen.indexOfChild(fl));
                        fl.post(() -> attachBelowBarDragger(panel, chosen, fl, idx));
                    }
                }
                @Override public void onChildViewRemoved(View parent, View child) {}
            });
        } catch (Throwable ignored) {}
    }


    private static View createNativeResizeHandle(Panel panel, Context ctx, float d) {
        try {
            Class<?> cls = Class.forName("dev.colorcc.Panel$ResizeHandle", false, panel.getClass().getClassLoader());
            Constructor<?> ctor = cls.getDeclaredConstructor(Panel.class, Context.class);
            ctor.setAccessible(true);
            View h = (View) ctor.newInstance(panel, ctx);
            h.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            return h;
        } catch (Throwable ignored) {
            return new CornerDraggerView(ctx, d);
        }
    }

    private static void triggerNativeResizeSpring(Panel panel, ViewGroup chosenGrid, FrameLayout cell,
                                                float oldW, float oldH, float vx, float vy) {
        try {
            Object editor = getField(panel, "editor");
            Method animM = editor != null ? findMethod(editor.getClass(), "animateSize",
                    View.class, float.class, float.class, float.class, float.class) : null;
            if (editor != null && animM != null && oldW > 0 && oldH > 0) {
                cell.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                         int ol, int ot, int or, int ob) {
                        v.removeOnLayoutChangeListener(this);
                        try { animM.invoke(editor, v, oldW, oldH, vx, vy); } catch (Throwable ignored) {}
                    }
                });
            }
        } catch (Throwable ignored) {}
        chosenGrid.requestLayout();
    }

    private static View findTileDisc(View cell, float d) {
        int minPx = Math.round(44 * d);
        if (cell instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                View ch = vg.getChildAt(i);
                if (ch == null || HANDLE_TAG.equals(ch.getTag()) || BADGE_TAG.equals(ch.getTag())) continue;
                if (ch instanceof TextView) continue;
                if (ch instanceof ViewGroup sub) {
                    for (int j = 0; j < sub.getChildCount(); j++) {
                        View inner = sub.getChildAt(j);
                        if (inner == null || inner instanceof TextView) continue;
                        if (inner.getWidth() >= minPx && inner.getHeight() >= minPx) return inner;
                    }
                    if (sub.getChildCount() > 0 && !(sub.getChildAt(0) instanceof TextView)) {
                        return sub.getChildAt(0);
                    }
                }
                if (ch.getWidth() >= minPx && ch.getHeight() >= minPx) return ch;
            }
        }
        return null;
    }

    private static void positionHandleInsideDisc(FrameLayout cell, View handle, float d) {
        try {
            int cw = cell.getWidth(), ch = cell.getHeight();
            if (cw <= 0 || ch <= 0) return;

            int handleSize = Math.round(26 * d);
            boolean stretched = cell.getBackground() != null;
            int targetLeft, targetTop;

            if (stretched) {
                boolean isPill = ch < Math.round(130 * d);
                int insetH = Math.round(7 * d);
                int pillH = Math.round(63 * d);
                int insetV = isPill ? Math.max(0, (ch - pillH) / 2) : Math.round(7 * d);
                targetLeft = Math.max(0, cw - insetH - handleSize);
                targetTop = Math.max(0, ch - insetV - handleSize);
            } else {
                View disc = findTileDisc(cell, d);
                int discLeft = 0, discTop = 0, discW = 0, discH = 0;
                if (disc != null && disc.getWidth() > 0 && disc.getHeight() > 0) {
                    discW = disc.getWidth();
                    discH = disc.getHeight();
                    View cur = disc;
                    while (cur != null && cur != cell) {
                        discLeft += cur.getLeft();
                        discTop += cur.getTop();
                        if (!(cur.getParent() instanceof View p)) break;
                        cur = p;
                    }
                } else {
                    discW = Math.min(cw, Math.round(63 * d));
                    discH = discW;
                    discLeft = (cw - discW) / 2;
                    discTop = Math.round(2 * d);
                }
                targetLeft = Math.max(0, discLeft + discW - handleSize);
                targetTop = Math.max(0, discTop + discH - handleSize);
            }

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) handle.getLayoutParams();
            if (lp == null) lp = new FrameLayout.LayoutParams(handleSize, handleSize);
            if (lp.width != handleSize || lp.height != handleSize || lp.leftMargin != targetLeft || lp.topMargin != targetTop) {
                lp.width = handleSize;
                lp.height = handleSize;
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.leftMargin = targetLeft;
                lp.topMargin = targetTop;
                lp.rightMargin = 0;
                lp.bottomMargin = 0;
                handle.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {}
    }

    private static void updateSpanBadge(FrameLayout cell, int w, int h, float d) {
        try {
            View existing = cell.findViewWithTag(BADGE_TAG);
            if (existing != null) existing.setVisibility(View.GONE);

            boolean isPill = (w > 1 && h == 1);
            boolean isCard = (w > 1 || h > 1);
            int insetH = Math.round(7 * d);
            int pillH = Math.round(63 * d);
            int rowH = Math.round(98 * d);
            int insetV = isPill ? Math.max(0, (rowH - pillH) / 2) : Math.round(7 * d);

            cell.setClipChildren(false);
            cell.setClipToPadding(false);
            cell.setPadding(0, 0, 0, 0);

            if (!isCard) {
                cell.setBackground(null);
            } else {
                int idleColor = 0x24FFFFFF;
                try {
                    idleColor = Panel.glassIdle();
                } catch (Throwable ignored) {}
                Glass glass = new Glass(isPill ? -1.0f : (26.0f * d), idleColor, idleColor, 0.5f, 0.5f);
                cell.setBackground(new InsetDrawable(glass, insetH, insetV, insetH, insetV));
            }

            for (int i = 0; i < cell.getChildCount(); i++) {
                View ch = cell.getChildAt(i);
                if (ch == null || HANDLE_TAG.equals(ch.getTag()) || BADGE_TAG.equals(ch.getTag())) continue;
                if (ch instanceof LinearLayout ll) {
                    ll.setClipChildren(false);
                    ll.setClipToPadding(false);
                    ll.setOrientation(isPill ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                    ll.setGravity(isPill ? (Gravity.CENTER_VERTICAL | Gravity.START) : Gravity.CENTER_HORIZONTAL);
                    if (isPill) {
                        ll.setPadding(insetH + Math.round(8 * d), insetV, insetH + Math.round(14 * d), insetV);
                    } else if (isCard) {
                        ll.setPadding(insetH, insetV + Math.round(12 * d), insetH, insetV);
                    } else {
                        ll.setPadding(0, 0, 0, 0);
                    }
                    for (int j = 0; j < ll.getChildCount(); j++) {
                        View sub = ll.getChildAt(j);
                        if (sub instanceof ViewGroup vg) {
                            vg.setClipChildren(false);
                            vg.setClipToPadding(false);
                        }
                        if (sub instanceof TextView tv) {
                            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, isPill ? 13.5f : 10.0f);
                            tv.setGravity(isPill ? (Gravity.START | Gravity.CENTER_VERTICAL) : Gravity.CENTER_HORIZONTAL);
                            tv.setMaxLines(2);
                            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                            LinearLayout.LayoutParams ltlp = new LinearLayout.LayoutParams(
                                    isPill ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    isPill ? 1.0f : 0.0f
                            );
                            ltlp.leftMargin = isPill ? Math.round(10 * d) : 0;
                            ltlp.topMargin = isPill ? 0 : Math.round(3 * d);
                            ltlp.gravity = isPill ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL;
                            tv.setLayoutParams(ltlp);
                        } else if (sub != null) {
                            int targetDisc = isPill ? Math.round(42 * d) : Math.round(63 * d);
                            ViewGroup.LayoutParams dlp = sub.getLayoutParams();
                            if (dlp != null && (dlp.width != targetDisc || dlp.height != targetDisc)) {
                                dlp.width = targetDisc;
                                dlp.height = targetDisc;
                                sub.setLayoutParams(dlp);
                            }
                        }
                    }
                }
            }

            View handle = cell.findViewWithTag(HANDLE_TAG);
            if (handle != null) {
                cell.post(() -> positionHandleInsideDisc(cell, handle, d));
            }
        } catch (Throwable ignored) {}
    }

    private static void blockAncestorsIntercept(View start, ViewGroup stopAt, boolean block) {
        try {
            View cur = start;
            while (cur != null) {
                if (cur.getParent() instanceof ViewGroup vg) {
                    vg.requestDisallowInterceptTouchEvent(block);
                    if (cur == stopAt || vg == stopAt) break;
                    cur = vg;
                } else break;
            }
        } catch (Throwable ignored) {}
    }

    private static String tileKey(View cell, int idx) {
        try {
            Object tag = cell.getTag();
            if (tag instanceof String s && !s.trim().isEmpty()) return s.trim();
        } catch (Throwable ignored) {}
        return "below_tile_" + idx;
    }

    private static void attachBelowBarDragger(Panel panel, ViewGroup chosenGrid, FrameLayout cell, int idx) {
        try {
            if (cell.findViewWithTag(HANDLE_TAG) != null) return;
            Context ctx = cell.getContext();
            if (ctx == null) return;
            float d = ctx.getResources().getDisplayMetrics().density;
            String key = tileKey(cell, idx);

            int[] saved = belowBarSpans.get(key);
            final int[] span = saved != null ? new int[]{saved[0], saved[1]} : new int[]{1, 1};
            final float[] downPos = new float[2];
            final float[] liveSize = new float[2];
            final float[] startSize = new float[2];
            final float[] editorScaleHolder = new float[]{1.0f};
            final boolean[] dragging = new boolean[]{false};
            final boolean[] sized = new boolean[]{false};
            final VelocityTracker[] vtHolder = new VelocityTracker[1];
            final Motion.Value[] resizeSprings = new Motion.Value[2];
            final float[] dragSpring = Logic.Spring.of(ResizePhysics.DRAG_RESPONSE, ResizePhysics.DRAG_BOUNCE);

            View dragger = createNativeResizeHandle(panel, ctx, d);
            dragger.setTag(HANDLE_TAG);
            dragger.setClickable(true);
            dragger.setLongClickable(true);
            dragger.setOnClickListener(v -> {});
            dragger.setOnLongClickListener(v -> true);

            dragger.setOnTouchListener((v, ev) -> {
                try {
                    int action = ev.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN) {
                        dragging[0] = true;
                        sized[0] = false;
                        downPos[0] = ev.getRawX();
                        downPos[1] = ev.getRawY();
                        float edScale = 1.0f;
                        try {
                            Object edObj = getField(panel, "editor");
                            Object scObj = edObj != null ? getField(edObj, "scale") : null;
                            if (scObj instanceof Float f && f > 0f) edScale = f;
                        } catch (Throwable ignored) {}
                        editorScaleHolder[0] = edScale;
                        startSize[0] = Math.max(1f, cell.getWidth());
                        startSize[1] = Math.max(1f, cell.getHeight());
                        liveSize[0] = startSize[0];
                        liveSize[1] = startSize[1];
                        cell.setPivotX(0.0f);
                        cell.setPivotY(0.0f);
                        resizeSprings[0] = panel.spring(cell, View.SCALE_X, dragSpring);
                        resizeSprings[1] = panel.spring(cell, View.SCALE_Y, dragSpring);
                        resizeSprings[0].snap(1.0f);
                        resizeSprings[1].snap(1.0f);
                        if (vtHolder[0] != null) vtHolder[0].recycle();
                        vtHolder[0] = VelocityTracker.obtain();
                        MotionEvent mCopy = MotionEvent.obtainNoHistory(ev);
                        mCopy.setLocation(ev.getRawX(), ev.getRawY());
                        vtHolder[0].addMovement(mCopy);
                        mCopy.recycle();
                        blockAncestorsIntercept(v, chosenGrid, true);
                        v.performHapticFeedback(0);
                        return true;
                    }
                    if (action == MotionEvent.ACTION_MOVE && dragging[0]) {
                        blockAncestorsIntercept(v, chosenGrid, true);
                        if (vtHolder[0] != null) {
                            MotionEvent mCopy = MotionEvent.obtainNoHistory(ev);
                            mCopy.setLocation(ev.getRawX(), ev.getRawY());
                            vtHolder[0].addMovement(mCopy);
                            mCopy.recycle();
                        }
                        float edScale = editorScaleHolder[0];
                        float dx = (ev.getRawX() - downPos[0]) / edScale;
                        float dy = (ev.getRawY() - downPos[1]) / edScale;
                        if (sized[0] || Math.max(Math.abs(dx), Math.abs(dy)) * edScale >= ResizePhysics.MIN_DISTANCE) {
                            sized[0] = true;
                            float gap = dp(panel, 14f);
                            float unitW = Math.max(dp(panel, 48f), (chosenGrid.getWidth() - chosenGrid.getPaddingLeft() - chosenGrid.getPaddingRight() - 3 * gap) / 4f);
                            float cellStepW = unitW + gap;
                            float cellStepH = dp(panel, 98f);
                            liveSize[0] = ResizePhysics.constrain(
                                    (startSize[0] + dx) * edScale,
                                    unitW * edScale,
                                    ((4 * cellStepW) - gap) * edScale) / edScale;
                            liveSize[1] = ResizePhysics.constrain(
                                    (startSize[1] + dy) * edScale,
                                    (cellStepH - gap) * edScale,
                                    ((2 * cellStepH) - gap) * edScale) / edScale;
                            if (ValueAnimator.areAnimatorsEnabled() && resizeSprings[0] != null && resizeSprings[1] != null) {
                                float sx = liveSize[0] / startSize[0];
                                float sy = liveSize[1] / startSize[1];
                                resizeSprings[0].to(sx);
                                resizeSprings[1].to(sy);
                                counterScaleInner(cell, sx, sy);
                            }
                        }
                        return true;
                    }
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        boolean wasDragging = dragging[0];
                        dragging[0] = false;
                        blockAncestorsIntercept(v, chosenGrid, false);
                        float vx = 0f, vy = 0f;
                        if (vtHolder[0] != null) {
                            if (action == MotionEvent.ACTION_UP) {
                                MotionEvent mCopy = MotionEvent.obtainNoHistory(ev);
                                mCopy.setLocation(ev.getRawX(), ev.getRawY());
                                vtHolder[0].addMovement(mCopy);
                                mCopy.recycle();
                                vtHolder[0].computeCurrentVelocity(1000, ResizePhysics.TRACKING_VELOCITY);
                                vx = vtHolder[0].getXVelocity();
                                vy = vtHolder[0].getYVelocity();
                            }
                            vtHolder[0].recycle();
                            vtHolder[0] = null;
                        }
                        resizeSprings[0] = null;
                        resizeSprings[1] = null;
                        counterScaleInner(cell, 1.0f, 1.0f);
                        float oldW = cell.getWidth() * cell.getScaleX();
                        float oldH = cell.getHeight() * cell.getScaleY();
                        if (!wasDragging) return true;

                        if (action == MotionEvent.ACTION_CANCEL) {
                            try {
                                Object editor = getField(panel, "editor");
                                Method animM = editor != null ? findMethod(editor.getClass(), "animateSize",
                                        View.class, float.class, float.class, float.class, float.class) : null;
                                if (editor != null && animM != null && oldW > 0 && oldH > 0) {
                                    animM.invoke(editor, cell, oldW, oldH, 0f, 0f);
                                } else {
                                    cell.setScaleX(1f);
                                    cell.setScaleY(1f);
                                }
                            } catch (Throwable ignored) {
                                cell.setScaleX(1f);
                                cell.setScaleY(1f);
                            }
                            return true;
                        }

                        int nextW = span[0], nextH = span[1];
                        if (sized[0]) {
                            float edScale = editorScaleHolder[0];
                            float gap = dp(panel, 14f);
                            float unitW = Math.max(dp(panel, 48f), (chosenGrid.getWidth() - chosenGrid.getPaddingLeft() - chosenGrid.getPaddingRight() - 3 * gap) / 4f);
                            float cellStepW = unitW + gap;
                            float cellStepH = dp(panel, 98f);
                            float[][] candidates = new float[SPAN_STEPS.length][2];
                            for (int s = 0; s < SPAN_STEPS.length; s++) {
                                candidates[s][0] = ((SPAN_STEPS[s][0] * cellStepW) - gap) * edScale;
                                candidates[s][1] = ((SPAN_STEPS[s][1] * cellStepH) - gap) * edScale;
                            }
                            int picked = ResizePhysics.target(liveSize[0] * edScale, liveSize[1] * edScale, vx, vy, candidates);
                            nextW = SPAN_STEPS[picked][0];
                            nextH = SPAN_STEPS[picked][1];
                        } else {
                            int stepIdx = 0;
                            for (int s = 0; s < SPAN_STEPS.length; s++) {
                                if (SPAN_STEPS[s][0] == span[0] && SPAN_STEPS[s][1] == span[1]) {
                                    stepIdx = (s + 1) % SPAN_STEPS.length;
                                    break;
                                }
                            }
                            nextW = SPAN_STEPS[stepIdx][0];
                            nextH = SPAN_STEPS[stepIdx][1];
                        }

                        if (nextW == span[0] && nextH == span[1]) {
                            try {
                                Object editor = getField(panel, "editor");
                                Method animM = editor != null ? findMethod(editor.getClass(), "animateSize",
                                        View.class, float.class, float.class, float.class, float.class) : null;
                                if (editor != null && animM != null && oldW > 0 && oldH > 0) {
                                    animM.invoke(editor, cell, oldW, oldH, vx, vy);
                                } else {
                                    cell.setScaleX(1f);
                                    cell.setScaleY(1f);
                                }
                            } catch (Throwable ignored) {
                                cell.setScaleX(1f);
                                cell.setScaleY(1f);
                            }
                            return true;
                        }

                        span[0] = nextW;
                        span[1] = nextH;
                        if (nextW == 1 && nextH == 1) belowBarSpans.remove(key);
                        else belowBarSpans.put(key, new int[]{nextW, nextH});
                        pendingPagerDirty = true;
                        cell.setScaleX(1f);
                        cell.setScaleY(1f);
                        updateSpanBadge(cell, nextW, nextH, d);
                        triggerNativeResizeSpring(panel, chosenGrid, cell, oldW, oldH, vx, vy);
                        v.performHapticFeedback(4);
                        return true;
                    }
                } catch (Throwable ignored) {}
                return true;
            });

            int initSize = Math.round(34 * d);
            cell.addView(dragger, new FrameLayout.LayoutParams(initSize, initSize, Gravity.TOP | Gravity.START));
            cell.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
                if (l != ol || t != ot || r != or || b != ob) {
                    view.post(() -> positionHandleInsideDisc(cell, dragger, d));
                }
            });
            cell.post(() -> {
                positionHandleInsideDisc(cell, dragger, d);
                if (span[0] > 1 || span[1] > 1) { updateSpanBadge(cell, span[0], span[1], d); chosenGrid.requestLayout(); }
            });
        } catch (Throwable ignored) {}
    }

    private static final class CornerDraggerView extends View {
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcBounds = new RectF();
        private final float density;
        private float discDiameter = 0f;

        CornerDraggerView(Context ctx, float d) {
            super(ctx);
            density = d;
            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(3.1f * d);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(0xF2FFFFFF);
        }

        void setDiscDiameter(float diameterPx) {
            if (Math.abs(discDiameter - diameterPx) > 1f) {
                discDiameter = diameterPx;
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float inset = 6.5f * density;
            float dPx = discDiameter > 10f ? discDiameter : Math.min(w, h) * 1.85f;
            float radius = Math.max(8f * density, (dPx * 0.5f) - inset);
            float cx = w - (dPx * 0.5f);
            float cy = h - (dPx * 0.5f);
            arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
            canvas.drawArc(arcBounds, 13f, 64f, false, arcPaint);
        }
    }


    /** Called at end of Panel$TileGrid.size() so chosenGrid natively stretches & reflows resized tiles live. */
    @SuppressWarnings("unchecked")
    public static void applyChosenGridSizes(ViewGroup grid) {
        if (grid == null || belowBarSpans.isEmpty()) return;
        try {
            Object spansObj = getField(grid, "spans");
            if (spansObj instanceof Boolean b && b) return; // blockGrid/hiddenGrid already handle spans
            Object orderObj = getField(grid, "order");
            Object sizesObj = getField(grid, "sizes");
            if (!(orderObj instanceof List<?> order) || !(sizesObj instanceof int[][] sizes) || sizes.length < 2) return;
            int n = Math.min(order.size(), Math.min(sizes[0].length, sizes[1].length));
            for (int i = 0; i < n; i++) {
                Object item = order.get(i);
                if (!(item instanceof View cell)) continue;
                int[] sz = belowBarSpans.get(tileKey(cell, i));
                if (sz != null && sz.length >= 2) {
                    sizes[0][i] = Math.max(1, Math.min(4, sz[0]));
                    sizes[1][i] = Math.max(1, Math.min(3, sz[1]));
                }
            }
        } catch (Throwable ignored) {}
    }

    /** Called right before super.onMeasure in Panel$Editor to split into 2 side-by-side panes in Landscape. */

    private static volatile float lastEditorTouchRawX = -1f;

    public static void recordEditorTouch(MotionEvent ev) {
        if (ev != null) lastEditorTouchRawX = ev.getRawX();
    }

    /** In side-by-side Landscape, overBlocks is only true when the finger is actually over the left blockGrid pane. */
    public static boolean filterOverBlocks(boolean yOverBlocks, ViewGroup editor) {
        if (!yOverBlocks || editor == null || lastEditorTouchRawX < 0f) return yOverBlocks;
        try {
            Object bodyObj = getField(editor, "body");
            if (!(bodyObj instanceof ViewGroup body) || body.findViewWithTag("glassui_land_right_scroll") == null) {
                return yOverBlocks; // Portrait single-column: keep native Y-only check
            }
            Object bgObj = getField(editor, "blockGrid");
            if (!(bgObj instanceof View bg) || bg.getWidth() <= 0) return yOverBlocks;
            int[] loc = new int[2];
            bg.getLocationOnScreen(loc);
            float scale = 1.0f;
            Object scObj = getField(editor, "scale");
            if (scObj instanceof Float f && f > 0f) scale = f;
            float rightEdge = loc[0] + (bg.getWidth() * scale);
            return lastEditorTouchRawX <= rightEdge;
        } catch (Throwable ignored) {
            return yOverBlocks;
        }
    }

    public static void beforeEditorMeasure(Panel panel, ViewGroup editor, int wSpec, int hSpec) {
        if (panel == null || editor == null) return;
        try {
            int availW = View.MeasureSpec.getSize(wSpec);
            int availH = View.MeasureSpec.getSize(hSpec);
            boolean land = availW > availH || isLandscapeNow(editor);
            Object pageObj = getField(editor, "page");
            Object bodyObj = getField(editor, "body");
            Object scrollObj = getField(editor, "scroll");
            if (!(pageObj instanceof View page) || !(bodyObj instanceof LinearLayout body) || !(scrollObj instanceof android.widget.ScrollView leftScroll)) return;

            syncEditorSplitPanes(panel, editor, body, leftScroll, land);

            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) page.getLayoutParams();
            if (flp != null) {
                if (land) {
                    int desiredW = dp(panel, 700f);
                    int maxW = Math.max(dp(panel, 340f), availW - dp(panel, 24f));
                    float sc = maxW < desiredW ? (float) maxW / desiredW : 1.0f;
                    flp.width = desiredW;
                    flp.height = sc < 1.0f ? Math.round(availH / sc) : ViewGroup.LayoutParams.MATCH_PARENT;
                    setField(editor, "scale", sc);
                    page.setPivotX(desiredW / 2.0f);
                    page.setPivotY(0.0f);
                    page.setScaleX(sc);
                    page.setScaleY(sc);
                } else {
                    flp.width = dp(panel, 340.0f);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void syncEditorSplitPanes(Panel panel, ViewGroup editor, LinearLayout body, android.widget.ScrollView leftScroll, boolean land) {
        try {
            View leftColObj = leftScroll.getChildCount() > 0 ? leftScroll.getChildAt(0) : null;
            if (!(leftColObj instanceof LinearLayout leftCol)) return;
            View rightScrollExisting = body.findViewWithTag("glassui_land_right_scroll");

            if (land && rightScrollExisting == null) {
                Object chosenObj = getField(editor, "chosenGrid");
                if (!(chosenObj instanceof View chosen)) return;
                int splitIdx = leftCol.indexOfChild(chosen);
                if (splitIdx < 0) return;

                Context ctx = editor.getContext();
                android.widget.ScrollView rightScroll = new android.widget.ScrollView(ctx);
                rightScroll.setTag("glassui_land_right_scroll");
                rightScroll.setVerticalScrollBarEnabled(false);
                rightScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
                rightScroll.setClipChildren(false);
                rightScroll.setClipToPadding(false);

                LinearLayout rightCol = new LinearLayout(ctx);
                rightCol.setOrientation(LinearLayout.VERTICAL);
                rightCol.setClipChildren(false);
                int pad = dp(panel, 14f);
                rightCol.setPadding(pad, 0, pad, dp(panel, 24f));

                List<View> toMove = new ArrayList<>();
                for (int i = splitIdx; i < leftCol.getChildCount(); i++) {
                    toMove.add(leftCol.getChildAt(i));
                }
                for (View v : toMove) {
                    ViewGroup.LayoutParams vlp = v.getLayoutParams();
                    leftCol.removeView(v);
                    rightCol.addView(v, vlp != null ? vlp : new LinearLayout.LayoutParams(-1, -2));
                }
                rightScroll.addView(rightCol, new FrameLayout.LayoutParams(-1, -2));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -1, 1.0f);
                rlp.leftMargin = dp(panel, 12f);
                body.addView(rightScroll, rlp);
            } else if (!land && rightScrollExisting instanceof android.widget.ScrollView rightScroll) {
                View rc = rightScroll.getChildCount() > 0 ? rightScroll.getChildAt(0) : null;
                if (rc instanceof LinearLayout rightCol) {
                    List<View> toMove = new ArrayList<>();
                    for (int i = 0; i < rightCol.getChildCount(); i++) toMove.add(rightCol.getChildAt(i));
                    for (View v : toMove) {
                        ViewGroup.LayoutParams vlp = v.getLayoutParams();
                        rightCol.removeView(v);
                        leftCol.addView(v, vlp != null ? vlp : new LinearLayout.LayoutParams(-1, -2));
                    }
                }
                body.removeView(rightScroll);
            }
        } catch (Throwable ignored) {}
    }

    public static void applyEditorLandscape(Panel panel, ViewGroup editor) {
        if (panel == null || editor == null) return;
        try {
            boolean land = isLandscapeNow(editor);
            int edW = editor.getWidth();
            if (edW <= 0) edW = editor.getResources().getDisplayMetrics().widthPixels;
            int portW = dp(panel, 340f);
            int targetW = land ? Math.max(portW, Math.min(edW - dp(panel, 48f), dp(panel, 680f))) : portW;
            widenEditorColumns(editor, targetW, dp(panel, 300f), dp(panel, 400f), 0);
        } catch (Throwable ignored) {}
    }

    private static void widenEditorColumns(ViewGroup vg, int targetW, int minPort, int maxPort, int depth) {
        if (vg == null || depth > 3) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (!(ch instanceof ViewGroup childVg)) continue;
            ViewGroup.LayoutParams lp = childVg.getLayoutParams();
            if (lp != null) {
                boolean isCol = EDITOR_COL_TAG.equals(childVg.getTag())
                        || (lp.width >= minPort && lp.width <= maxPort);
                if (isCol) {
                    childVg.setTag(EDITOR_COL_TAG);
                    if (lp.width != targetW) {
                        lp.width = targetW;
                        childVg.post(() -> {
                            try { childVg.setLayoutParams(lp); } catch (Throwable ignored) {}
                        });
                    }
                    continue;
                }
            }
            widenEditorColumns(childVg, targetW, minPort, maxPort, depth + 1);
        }
    }

    public static void saveEditorProfile(Panel panel, ViewGroup editor, String pinsStr) {
        if (panel == null) return;
        try {
            boolean land = useSeparateLandscape(panel);
            String layout = (String) getField(panel, "layout");
            String places = (String) getField(panel, "places");
            String encodedBelowSpans = encodeSpans(belowBarSpans);
            SharedPreferences.Editor ed = prefs(panel.getContext()).edit();
            if (land) {
                ed.putString(KEY_LAND_LAYOUT, layout);
                ed.putString(KEY_LAND_PLACES, places);
                ed.putString(KEY_LAND_PINS, pinsStr);
                ed.putString(KEY_LAND_PAGER_SIZES, encodedBelowSpans);
                // Stock Panel$Editor also writes portrait keys directly; restore snapshot
                // so editing Landscape never leaks into Portrait!
                if (savedPortLayout != null) ed.putString(KEY_LAYOUT, savedPortLayout);
                if (savedPortPlaces != null) ed.putString(KEY_PLACES, savedPortPlaces);
                if (savedPortPins != null) ed.putString(KEY_PINS, savedPortPins);
                if (savedPortSizes != null) ed.putString(KEY_PAGER_SIZES, savedPortSizes);
            } else {
                ed.putString(KEY_LAYOUT, layout);
                ed.putString(KEY_PLACES, places);
                ed.putString(KEY_PINS, pinsStr);
                ed.putString(KEY_PAGER_SIZES, encodedBelowSpans);
            }
            ed.apply();
            lastOrientationLand = land;
        } catch (Throwable ignored) {}
    }

    public static void beforeEditorClose(boolean saved) { lastEditorSaved = saved; }

    public static void afterEditorClose(Panel panel, ViewGroup editor) {
        if (panel != null) {
            Runnable refreshHeader = () -> {
                try {
                    StatusBarTransitionHelper.apply(panel);
                } catch (Throwable ignored) {}
            };
            panel.post(refreshHeader);
            panel.postDelayed(refreshHeader, 180L);
            panel.postDelayed(refreshHeader, 380L);
        }
        boolean shouldRebuild = lastEditorSaved && pendingPagerDirty && panel != null;
        lastEditorSaved = false;
        if (!shouldRebuild) return;
        try {
            boolean land = useSeparateLandscape(panel);
            prefs(panel.getContext()).edit()
                    .putString(land ? KEY_LAND_PAGER_SIZES : KEY_PAGER_SIZES, encodeSpans(belowBarSpans))
                    .apply();
            pendingPagerDirty = false;
            Object pagerObj = getField(panel, "pager");
            if (pagerObj instanceof ViewGroup pager && lastPagerTiles != null) {
                pager.post(() -> rebuildPagerIfCustom(panel, pager));
            }
        } catch (Throwable ignored) {}
    }

    public static void rememberPagerArgs(List<Object> tiles, int perPage) {
        lastPagerTiles = tiles;
        lastPagerPerPage = perPage;
    }

    public static void rebuildPagerIfCustom(Panel panel, ViewGroup pager) {
        if (panel == null || pager == null || lastPagerTiles == null) return;
        buildPagerPages(panel, pager, lastPagerTiles, lastPagerPerPage);
    }

    @SuppressWarnings("unchecked")
    public static boolean buildPagerPages(Panel panel, ViewGroup pager, List<Object> tiles, int perPage) {
        if (panel == null || pager == null || tiles == null) return false;
        Map<String, int[]> sizeMap = activePagerSizes(panel);
        if (sizeMap.isEmpty()) return false;
        boolean anyCustom = false;
        int maxH = 1;
        for (Object tile : tiles) {
            try {
                String spec = String.valueOf(XposedHelpers.callMethod(tile, "getTileSpec", new Object[0]));
                int[] sz = sizeMap.get(spec);
                if (sz != null && (sz[0] > 1 || sz[1] > 1)) {
                    anyCustom = true;
                    maxH = Math.max(maxH, sz[1]);
                }
            } catch (Throwable ignored) {}
        }
        if (!anyCustom) return false;
        try {
            Context ctx = pager.getContext();
            LinearLayout content = (LinearLayout) getField(pager, "content");
            if (content == null) return false;
            content.removeAllViews();
            setField(pager, "pagesLayered", Boolean.FALSE);

            int rowsPerPage = Math.max(Math.max(1, perPage / 4), maxH);
            setField(panel, "gridRowCount", rowsPerPage);
            Method tileRowM = findMethod(panel.getClass(), "tileRow");
            int tileRowDp = tileRowM != null ? (Integer) tileRowM.invoke(panel) : 92;
            int rowH = dp(panel, tileRowDp);
            ViewGroup.LayoutParams lp = pager.getLayoutParams();
            if (lp != null && lp.height != rowH * rowsPerPage) {
                lp.height = rowH * rowsPerPage;
                pager.post(pager::requestLayout);
            }

            Object tbObj = getField(panel, "tileBase");
            int tileBase = tbObj instanceof Integer i ? i : 0;
            List<Object> tileBodies = (List<Object>) getField(panel, "tileBodies");
            Method tileViewM = findMethod(pager.getClass(), "tileView", Context.class, Object.class, int.class);
            if (tileViewM == null) return false;

            Class<?> cardCls = Class.forName("dev.colorcc.Panel$Card", false, panel.getClass().getClassLoader());
            Constructor<?> cardCtor = cardCls.getDeclaredConstructor(Panel.class, Context.class); cardCtor.setAccessible(true);
            Method cardShape = cardCls.getDeclaredMethod("shape", int.class, int.class); cardShape.setAccessible(true);
            Method cardBind = cardCls.getDeclaredMethod("bind", Object.class); cardBind.setAccessible(true);
            Field cardBodyF = cardCls.getDeclaredField("body"); cardBodyF.setAccessible(true);

            Class<?> bodyCls = Class.forName("dev.colorcc.Panel$Body", false, panel.getClass().getClassLoader());
            Constructor<?> bodyCtor = bodyCls.getDeclaredConstructor(Panel.class, View.class, int.class); bodyCtor.setAccessible(true);
            Method bodyPress = bodyCls.getDeclaredMethod("pressable"); bodyPress.setAccessible(true);

            List<List<PageItem>> pages = new ArrayList<>();
            List<boolean[][]> grids = new ArrayList<>();
            for (Object tile : tiles) {
                String spec = String.valueOf(XposedHelpers.callMethod(tile, "getTileSpec", new Object[0]));
                int[] sz = sizeMap.get(spec);
                int sw = sz != null ? Math.max(1, Math.min(4, sz[0])) : 1;
                int sh = sz != null ? Math.max(1, Math.min(rowsPerPage, sz[1])) : 1;
                int pIdx = -1, pC = 0, pR = 0;
                for (int p = 0; p < grids.size() && pIdx < 0; p++) {
                    int[] pos = findSlot(grids.get(p), rowsPerPage, sw, sh);
                    if (pos != null) { pIdx = p; pC = pos[0]; pR = pos[1]; }
                }
                if (pIdx < 0) {
                    boolean[][] g = new boolean[rowsPerPage][4];
                    grids.add(g); pages.add(new ArrayList<>()); pIdx = grids.size() - 1;
                    int[] pos = findSlot(g, rowsPerPage, sw, sh);
                    if (pos != null) { pC = pos[0]; pR = pos[1]; }
                }
                boolean[][] g = grids.get(pIdx);
                for (int rr = pR; rr < Math.min(rowsPerPage, pR + sh); rr++)
                    for (int cc = pC; cc < Math.min(4, pC + sw); cc++) g[rr][cc] = true;
                pages.get(pIdx).add(new PageItem(tile, pC, pR, sw, sh));
            }
            if (pages.isEmpty()) pages.add(new ArrayList<>());
            for (int p = 0; p < pages.size(); p++) {
                PageGridLayout pv = new PageGridLayout(ctx, panel, rowsPerPage, rowH);
                pv.setVisibility(p == 0 ? View.VISIBLE : View.INVISIBLE);
                pv.forceHasOverlappingRendering(false);
                for (PageItem it : pages.get(p)) {
                    int order = tileBase + (it.row * 3) + it.col;
                    View v;
                    if (it.spanW > 1 || it.spanH > 1) {
                        View card = (View) cardCtor.newInstance(panel, ctx);
                        cardShape.invoke(card, it.spanW, it.spanH);
                        Object body = bodyCtor.newInstance(panel, card, order);
                        bodyPress.invoke(body);
                        if (tileBodies != null) tileBodies.add(body);
                        cardBodyF.set(card, body);
                        cardBind.invoke(card, it.tile);
                        v = card;
                    } else {
                        v = (View) tileViewM.invoke(pager, ctx, it.tile, order);
                    }
                    v.setTranslationZ(-it.col);
                    pv.addCell(v, it.col, it.row, it.spanW, it.spanH);
                }
                content.addView(pv, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            setField(pager, "pageCount", pages.size());
            setField(pager, "resetPage", Boolean.TRUE);
            setField(pager, "pagesChecked", Boolean.FALSE);
            return true;
        } catch (Throwable ignored) { return false; }
    }

    private static int[] findSlot(boolean[][] grid, int rows, int w, int h) {
        for (int r = 0; r <= rows - h; r++)
            for (int c = 0; c <= 4 - w; c++) {
                boolean ok = true;
                for (int rr = r; rr < r + h && ok; rr++)
                    for (int cc = c; cc < c + w; cc++) if (grid[rr][cc]) { ok = false; break; }
                if (ok) return new int[]{c, r};
            }
        return null;
    }

    private static final class PageItem {
        final Object tile; final int col, row, spanW, spanH;
        PageItem(Object t, int c, int r, int w, int h) { tile = t; col = c; row = r; spanW = w; spanH = h; }
    }

    private static final class PageGridLayout extends ViewGroup {
        private final Panel panel; private final int rows, rowH;
        private final List<int[]> cells = new ArrayList<>();
        PageGridLayout(Context ctx, Panel p, int r, int rh) {
            super(ctx); panel = p; rows = r; rowH = rh;
            setClipChildren(false); setClipToPadding(false);
            int pad = dp(p, 24.0f); setPadding(pad, 0, pad, 0);
        }
        void addCell(View v, int c, int r, int w, int h) { cells.add(new int[]{c, r, w, h}); addView(v); }
        private int edge(int col, int uw, int gap) { return Math.round((col * (uw + gap)) / 4.0f); }
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int tw = MeasureSpec.getSize(wSpec), uw = Math.max(0, tw - getPaddingLeft() - getPaddingRight());
            int gap = dp(panel, 14.0f), unitH = dp(panel, 63.0f);
            for (int i = 0; i < getChildCount() && i < cells.size(); i++) {
                int[] c = cells.get(i);
                int cw = edge(c[0] + c[2], uw, gap) - gap - edge(c[0], uw, gap);
                int ch = (c[2] > 1 || c[3] > 1) ? (c[3] == 1 ? unitH : (c[3] * rowH) - gap) : rowH;
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.max(0, cw), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.max(0, ch), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(tw, rows * rowH);
        }
        @Override protected void onLayout(boolean chg, int l, int t, int r, int b) {
            int pl = getPaddingLeft(), uw = Math.max(0, (r - l) - pl - getPaddingRight()), gap = dp(panel, 14.0f);
            for (int i = 0; i < getChildCount() && i < cells.size(); i++) {
                View v = getChildAt(i); int[] c = cells.get(i);
                int left = pl + edge(c[0], uw, gap), top = c[1] * rowH;
                v.layout(left, top, left + v.getMeasuredWidth(), top + v.getMeasuredHeight());
            }
        }
    }

    private static void counterScaleInner(FrameLayout cell, float sx, float sy) {
        if (cell == null) return;
        float invX = sx > 0.05f ? (1.0f / sx) : 1.0f;
        float invY = sy > 0.05f ? (1.0f / sy) : 1.0f;
        for (int i = 0; i < cell.getChildCount(); i++) {
            View ch = cell.getChildAt(i);
            if (ch instanceof LinearLayout ll) {
                for (int j = 0; j < ll.getChildCount(); j++) {
                    View sub = ll.getChildAt(j);
                    if (sub != null && !(sub instanceof TextView)) {
                        sub.setScaleX(invX);
                        sub.setScaleY(invY);
                    }
                }
            }
        }
    }

    public static void squareBlocksDiscs(ViewGroup blocks) {
        if (blocks == null) return;
        for (int i = 0; i < blocks.getChildCount(); i++) {
            View v = blocks.getChildAt(i);
            if (v == null || !v.getClass().getName().endsWith("$Disc")) continue;
            int w = v.getWidth();
            int h = v.getHeight();
            if (w > 0 && h > 0 && Math.abs(w - h) > 1) {
                int side = Math.min(w, h);
                int cx = (v.getLeft() + v.getRight()) / 2;
                int cy = (v.getTop() + v.getBottom()) / 2;
                int nl = cx - (side / 2);
                int nt = cy - (side / 2);
                v.measure(View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY));
                v.layout(nl, nt, nl + side, nt + side);
            }
        }
    }

    public static void splitLandscapePanes(Panel panel, ViewGroup blocks) {}

    private static int dp(Panel p, float v) {
        try {
            Method m = findMethod(p.getClass(), "dp", float.class);
            if (m != null) return (Integer) m.invoke(p, v);
        } catch (Throwable ignored) {}
        return Math.round(v * p.getResources().getDisplayMetrics().density);
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null) {
            try { Field f = cur.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignored) { cur = cur.getSuperclass(); }
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        Class<?> cur = cls;
        while (cur != null) {
            try { Method m = cur.getDeclaredMethod(name, params); m.setAccessible(true); return m; }
            catch (NoSuchMethodException ignored) { cur = cur.getSuperclass(); }
        }
        return null;
    }

    private static Object getField(Object o, String n) {
        if (o == null) return null;
        try { Field f = findField(o.getClass(), n); return f != null ? f.get(o) : null; }
        catch (Throwable ignored) { return null; }
    }

    private static void setField(Object o, String n, Object v) {
        if (o == null) return;
        try { Field f = findField(o.getClass(), n); if (f != null) f.set(o, v); }
        catch (Throwable ignored) {}
    }
}
