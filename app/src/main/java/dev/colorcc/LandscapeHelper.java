package dev.colorcc;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import dev.colorcc.settings.ControlSettings;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class LandscapeHelper {
    private static Field fOpen;
    private static Field fInteractive;
    private static Field fColumn;
    private static Field fSide;
    private static Field fContent;
    private static Field fEditor;
    private static Field fSheet;
    private static Field fSheetBack;
    private static Field fPlayer;
    private static Field fPlayerBack;
    private static Field fHeaderPadding;
    private static Field fGridRowCount;
    private static Field fPaneScale;
    private static Field fTwoPane;
    private static Field fTileNames;
    private static Field fTileRows;
    private static Field fWideConnections;
    private static Field fBlocks;
    private static Field fLayout;
    private static Field fCurrentTiles;
    private static Method mArrange;
    private static Method mSyncTiles;
    private static Method mSetTilesListening;
    private static boolean fieldsResolved;
    private static boolean edgeTouchActive;
    private static int lastSyncedOrientation = -1;

    private LandscapeHelper() {
    }

    private static void resolve(Class<?> panelCls) {
        if (fieldsResolved) {
            return;
        }
        fieldsResolved = true;
        fOpen = field(panelCls, "open");
        fInteractive = field(panelCls, "interactive");
        fColumn = field(panelCls, "column");
        fSide = field(panelCls, "side");
        fContent = field(panelCls, "content");
        fEditor = field(panelCls, "editor");
        fSheet = field(panelCls, "sheet");
        fSheetBack = field(panelCls, "sheetBack");
        fPlayer = field(panelCls, "player");
        fPlayerBack = field(panelCls, "playerBack");
        fHeaderPadding = field(panelCls, "headerPadding");
        fGridRowCount = field(panelCls, "gridRowCount");
        fPaneScale = field(panelCls, "paneScale");
        fTwoPane = field(panelCls, "twoPane");
        fTileNames = field(panelCls, "tileNames");
        fTileRows = field(panelCls, "tileRows");
        fWideConnections = field(panelCls, "wideConnections");
        fBlocks = field(panelCls, "blocks");
        fLayout = field(panelCls, "layout");
        fCurrentTiles = field(panelCls, "currentTiles");
    }

    private static Field field(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable unused) {
            return null;
        }
    }

    private static boolean boolField(Field f, Object obj) {
        try {
            return f != null && f.getBoolean(obj);
        } catch (Throwable unused) {
            return false;
        }
    }

    private static int intField(Field f, Object obj, int fallback) {
        try {
            return f != null ? f.getInt(obj) : fallback;
        } catch (Throwable unused) {
            return fallback;
        }
    }

    private static float floatField(Field f, Object obj, float fallback) {
        try {
            return f != null ? f.getFloat(obj) : fallback;
        } catch (Throwable unused) {
            return fallback;
        }
    }

    private static View viewField(Field f, Object obj) {
        try {
            Object v = f != null ? f.get(obj) : null;
            return v instanceof View ? (View) v : null;
        } catch (Throwable unused) {
            return null;
        }
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
    }

    public static void syncOrientationProfile(ViewGroup panel) {
        if (panel == null) {
            return;
        }
        if (panel.getWidth() > 0 && panel.getHeight() > 0) {
            lastSyncedOrientation = panel.getResources().getConfiguration().orientation;
        }
        resolve(panel.getClass());
        try {
            Context ctx = panel.getContext();
            SharedPreferences sp = prefs(ctx);
            boolean isLand = panel.getResources().getConfiguration().orientation == 2;
            boolean useLand = isLand && sp.getBoolean(ControlSettings.LAND_SEPARATE, true);

            boolean wantNames = useLand
                    ? sp.getBoolean(ControlSettings.LAND_TILE_NAMES, true)
                    : sp.getBoolean("tileNames", true);
            int wantRows = Math.max(1, Math.min(4, useLand
                    ? sp.getInt(ControlSettings.LAND_TILE_ROWS, 3)
                    : sp.getInt("tileRows", 3)));
            String wantWide = (sp.getBoolean(useLand ? ControlSettings.LAND_WIDE_WIFI : ControlSettings.WIDE_WIFI, false) ? "w" : "")
                    + (sp.getBoolean(useLand ? ControlSettings.LAND_WIDE_BLUETOOTH : ControlSettings.WIDE_BLUETOOTH, false) ? "b" : "")
                    + (sp.getBoolean(useLand ? ControlSettings.LAND_WIDE_MOBILE_DATA : ControlSettings.WIDE_MOBILE_DATA, false) ? "d" : "");

            boolean rowsChanged = false;
            if (fTileRows != null && fTileRows.getInt(panel) != wantRows) {
                fTileRows.setInt(panel, wantRows);
                rowsChanged = true;
            }
            if (fTileNames != null && fTileNames.getBoolean(panel) != wantNames) {
                fTileNames.setBoolean(panel, wantNames);
                rowsChanged = true;
            }
            boolean profileChanged = FreeformLayoutHelper.syncProfile(panel);
            boolean wideChanged = false;
            if (fWideConnections != null) {
                String curWide = (String) fWideConnections.get(panel);
                if (!wantWide.equals(curWide)) {
                    fWideConnections.set(panel, wantWide);
                    wideChanged = true;
                }
            }
            if (rowsChanged || profileChanged) {
                try {
                    if (fCurrentTiles != null) {
                        fCurrentTiles.set(panel, new java.util.ArrayList<>());
                    }
                    if (mSyncTiles == null) {
                        mSyncTiles = panel.getClass().getDeclaredMethod("syncTiles");
                        mSyncTiles.setAccessible(true);
                    }
                    mSyncTiles.invoke(panel);
                    if (boolField(fOpen, panel)) {
                        if (mSetTilesListening == null) {
                            mSetTilesListening = panel.getClass().getDeclaredMethod("setTilesListening");
                            mSetTilesListening.setAccessible(true);
                        }
                        mSetTilesListening.invoke(panel);
                    }
                } catch (Throwable ignored) {
                }
            } else if (wideChanged) {
                Object blocks = fBlocks != null ? fBlocks.get(panel) : null;
                Object layout = fLayout != null ? fLayout.get(panel) : null;
                if (blocks != null && layout instanceof String layoutStr) {
                    if (mArrange == null) {
                        mArrange = blocks.getClass().getDeclaredMethod("arrange", String.class);
                        mArrange.setAccessible(true);
                    }
                    mArrange.invoke(blocks, layoutStr);
                    if (blocks instanceof View bv) bv.requestLayout();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void disableClippingUpward(View view) {
        View cur = view;
        int depth = 0;
        while (cur != null && depth < 5) {
            if (cur instanceof ViewGroup vg) {
                vg.setClipChildren(false);
                vg.setClipToPadding(false);
            }
            if (cur.getClass().getName().contains("NotificationsQuickSettingsContainer")) {
                break;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
            depth++;
        }
    }

    private static boolean isInsideAncestorChain(View panel, float rawX, float rawY) {
        int[] loc = new int[2];
        View cur = panel;
        int depth = 0;
        while (cur != null && depth < 6) {
            if (cur.getClass().getName().contains("NotificationsQuickSettingsContainer")) {
                break;
            }
            if (cur.getWidth() > 0 && cur.getHeight() > 0) {
                cur.getLocationOnScreen(loc);
                if (rawX < loc[0] || rawX >= loc[0] + cur.getWidth()
                        || rawY < loc[1] || rawY >= loc[1] + cur.getHeight()) {
                    return false;
                }
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
            depth++;
        }
        return true;
    }

    public static boolean contains(View view, float rawX, float rawY) {
        if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        float scaleX = 1.0f;
        float scaleY = 1.0f;
        View cur = view;
        while (cur != null) {
            scaleX *= cur.getScaleX();
            scaleY *= cur.getScaleY();
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        float w = view.getWidth() * scaleX;
        float h = view.getHeight() * scaleY;
        return rawX >= loc[0] && rawX <= loc[0] + w && rawY >= loc[1] && rawY <= loc[1] + h;
    }

    public static boolean handleShadeTouch(ViewGroup panel, MotionEvent ev) {
        if (panel == null || ev == null) {
            return false;
        }
        Configuration cfg = panel.getResources().getConfiguration();
        if (cfg.orientation != 2) {
            edgeTouchActive = false;
            return false;
        }
        resolve(panel.getClass());
        if (!boolField(fOpen, panel)
                || panel.getVisibility() != View.VISIBLE || panel.getAlpha() < 0.05f) {
            edgeTouchActive = false;
            return false;
        }
        View editor = viewField(fEditor, panel);
        if (editor != null && editor.getVisibility() == View.VISIBLE) {
            edgeTouchActive = false;
            return false;
        }
        View sheet = viewField(fSheet, panel);
        if (floatField(fSheetBack, panel, 0.0f) > 0.02f
                || (sheet != null && sheet.getVisibility() == View.VISIBLE)) {
            edgeTouchActive = false;
            return false;
        }
        View player = viewField(fPlayer, panel);
        if (floatField(fPlayerBack, panel, 0.0f) > 0.02f
                || (player != null && player.getVisibility() == View.VISIBLE)) {
            edgeTouchActive = false;
            return false;
        }

        int action = ev.getActionMasked();
        int[] panelLoc = new int[2];
        panel.getLocationOnScreen(panelLoc);

        if (action == MotionEvent.ACTION_DOWN) {
            edgeTouchActive = false;
            float rx = ev.getRawX();
            float ry = ev.getRawY();
            View col = viewField(fColumn, panel);
            View side = viewField(fSide, panel);
            boolean hitPane = contains(col, rx, ry) || contains(side, rx, ry);
            if (!hitPane) {
                return false;
            }
            View root = panel.getRootView();
            int rootH = root != null && root.getHeight() > 0 ? root.getHeight() : panel.getHeight();
            boolean isPhone = cfg.smallestScreenWidthDp < 600;
            boolean insideChain = isInsideAncestorChain(panel, rx, ry);
            if (!insideChain || (isPhone && ry >= rootH * 0.52f)) {
                edgeTouchActive = true;
            } else {
                return false;
            }
        }

        if (!edgeTouchActive) {
            return false;
        }

        MotionEvent copy = MotionEvent.obtain(ev);
        copy.setLocation(ev.getRawX() - panelLoc[0], ev.getRawY() - panelLoc[1]);
        boolean handled = panel.dispatchTouchEvent(copy);
        copy.recycle();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            edgeTouchActive = false;
        }
        return handled;
    }

    public static void adjustLandscapeLayout(ViewGroup panel) {
        if (panel == null) {
            return;
        }
        if (GlassEffects.closingShade) {
            return;
        }
        resolve(panel.getClass());
        int curOrient = panel.getResources().getConfiguration().orientation;
        if (curOrient != lastSyncedOrientation
                && panel.getWidth() > 0 && panel.getHeight() > 0
                && (curOrient == 2) == (panel.getWidth() > panel.getHeight())) {
            lastSyncedOrientation = curOrient;
            if (!panel.isInLayout()) {
                syncOrientationProfile(panel);
            } else {
                panel.post(() -> syncOrientationProfile(panel));
            }
        } else if (curOrient == 2) {
            syncOrientationProfile(panel);
        }

        View col = viewField(fColumn, panel);
        View side = viewField(fSide, panel);
        View content = viewField(fContent, panel);
        View editor = viewField(fEditor, panel);
        if (col == null || side == null || content == null) {
            return;
        }

        Configuration cfg = panel.getResources().getConfiguration();
        if (cfg.orientation != 2) {
            if (content.getLayoutParams() instanceof FrameLayout.LayoutParams contentLp) {
                if (contentLp.width != ViewGroup.LayoutParams.MATCH_PARENT
                        || contentLp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    contentLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    contentLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    content.requestLayout();
                }
            }
            ViewGroup.LayoutParams colLp = col.getLayoutParams();
            if (colLp != null && colLp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                colLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                col.requestLayout();
            }
            ViewGroup.LayoutParams sideLp = side.getLayoutParams();
            if (sideLp != null && sideLp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                sideLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                side.requestLayout();
            }
            return;
        }

        int width = panel.getWidth();
        int height = panel.getHeight();
        if (width <= 0 || height <= 0 || width <= height) {
            return;
        }
        if (!boolField(fTwoPane, panel)) {
            return;
        }

        disableClippingUpward(panel);
        if (content instanceof ViewGroup vg) {
            vg.setClipChildren(false);
            vg.setClipToPadding(false);
        }
        if (col instanceof ViewGroup vg) {
            vg.setClipChildren(false);
            vg.setClipToPadding(false);
        }
        if (side instanceof ViewGroup vg) {
            vg.setClipChildren(false);
            vg.setClipToPadding(false);
        }

        Context ctx = panel.getContext();
        SharedPreferences sp = prefs(ctx);
        int densityMode = sp.getInt(ControlSettings.LAND_DENSITY, 1); // 0=Compact, 1=Balanced, 2=Cozy
        float densityMul = densityMode == 0 ? 0.90f : (densityMode == 2 ? 1.05f : 0.98f);

        int headerPad = intField(fHeaderPadding, panel, dp(ctx, 14.0f));
        int gridRows = Math.max(1, intField(fGridRowCount, panel, 3));
        boolean namesOn = boolField(fTileNames, panel);
        float sideNeededH = headerPad + (gridRows * dp(ctx, namesOn ? 94.0f : 78.0f)) + dp(ctx, 28.0f);

        float colBottom = 0.0f;
        if (col instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (child.getVisibility() != View.GONE) {
                    colBottom = Math.max(colBottom, child.getBottom() + dp(ctx, 18.0f));
                }
            }
        }
        // Safe first-frame floor so the left column (Header + Wi-Fi/BT + Media/Sliders + Ringer/Data)
        // never overflows the bottom edge before layout settles.
        float colFloor = headerPad + dp(ctx, 410.0f);
        float neededH = Math.max(sideNeededH, Math.max(colBottom, colFloor));

        View root = panel.getRootView();
        int rootH = root != null && root.getHeight() > 0 ? root.getHeight() : height;
        int navBottom = 0;
        WindowInsets insets = panel.getRootWindowInsets();
        if (insets != null) {
            navBottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
        }
        int usableH = Math.max(dp(ctx, 220.0f), rootH - Math.max(navBottom, dp(ctx, 10.0f)) - dp(ctx, 10.0f));

        float fitWidth = (float) width / (dp(ctx, 340.0f) * 2.0f);
        float fitHeight = usableH / Math.max(1.0f, neededH);
        float fitScale = Math.min(1.0f, Math.min(fitWidth, fitHeight));
        float fMin = Math.max(0.55f, Math.min(1.0f, fitScale * densityMul));

        int iMax = Math.max(dp(ctx, 340.0f), (int) Math.ceil((width / 2.0f) / fMin));
        int targetPaneH = Math.max(Math.max(height, (int) Math.ceil(neededH)),
                (int) Math.ceil(rootH / Math.max(0.45f, fMin)));
        int targetContentH = Math.max(rootH, (int) Math.ceil(targetPaneH * fMin));
        boolean changedLayout = false;

        ViewGroup.LayoutParams colLp = col.getLayoutParams();
        if (colLp != null && (colLp.width != iMax || colLp.height != targetPaneH)) {
            colLp.width = iMax;
            colLp.height = targetPaneH;
            col.requestLayout();
            changedLayout = true;
        }
        ViewGroup.LayoutParams sideLp = side.getLayoutParams();
        if (sideLp != null && (sideLp.width != iMax || sideLp.height != targetPaneH)) {
            sideLp.width = iMax;
            sideLp.height = targetPaneH;
            side.requestLayout();
            changedLayout = true;
        }

        if (content.getLayoutParams() instanceof FrameLayout.LayoutParams contentLp) {
            int targetContentW = (2 * iMax > width) ? (2 * iMax) : ViewGroup.LayoutParams.MATCH_PARENT;
            int targetGravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
            if (contentLp.width != targetContentW || contentLp.height != targetContentH
                    || contentLp.gravity != targetGravity) {
                contentLp.width = targetContentW;
                contentLp.height = targetContentH;
                contentLp.gravity = targetGravity;
                content.requestLayout();
                changedLayout = true;
            }
        }

        col.setPivotX(iMax);
        col.setPivotY(0.0f);
        col.setScaleX(fMin);
        col.setScaleY(fMin);

        side.setPivotX(0.0f);
        side.setPivotY(0.0f);
        side.setScaleX(fMin);
        side.setScaleY(fMin);

        float prevScale = floatField(fPaneScale, panel, 1.0f);
        if (fPaneScale != null && (Math.abs(prevScale - fMin) > 0.001f || changedLayout)) {
            try {
                fPaneScale.setFloat(panel, fMin);
            } catch (Throwable ignored) {
            }
            if (editor != null) {
                editor.requestLayout();
            }
        }
    }
}
