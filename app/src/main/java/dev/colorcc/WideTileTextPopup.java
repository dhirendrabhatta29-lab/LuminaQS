package dev.colorcc;

import android.content.Intent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import dev.colorcc.compat.XposedHelpers;
import java.util.WeakHashMap;

/**
 * Routes taps on any wide tile (Panel$Card, including Torch, Wi-Fi, Bluetooth, Mobile Data,
 * Hotspot, DND, Quick Share, etc.) by hit-testing the inner icon circle vs the outer pill:
 *   - Inside icon circle -> toggles the tile
 *   - Outer pill area    -> opens the popup menu / detail sheet
 * Compact 1x1 cards continue toggling on any tap.
 */
public final class WideTileTextPopup {
    private static final WeakHashMap<View, float[]> LAST_TOUCH = new WeakHashMap<>();

    private WideTileTextPopup() {
    }

    public static void recordTouch(View card, MotionEvent ev) {
        if (card == null || ev == null) return;
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
            float[] pt = LAST_TOUCH.get(card);
            if (pt == null) {
                pt = new float[2];
                LAST_TOUCH.put(card, pt);
            }
            pt[0] = ev.getX();
            pt[1] = ev.getY();
        }
    }

    public static void bind(Panel panel, View tileView, Object tile) {
        if (panel == null || tile == null || !(tileView instanceof ViewGroup tileGroup)) {
            return;
        }
        if (!tileView.getClass().getName().endsWith("$Card") || tileGroup.getChildCount() < 2) {
            return;
        }
        final View disc = tileGroup.getChildAt(0);
        final View texts = tileGroup.getChildAt(1);

        // Keep child text container non-clickable so Body press physics & TouchLight stay intact
        texts.setOnClickListener(null);
        texts.setClickable(false);

        tileView.setOnClickListener(v -> {
            boolean isWide = texts.getVisibility() == View.VISIBLE
                    && disc.getWidth() > 0
                    && (disc.getWidth() < v.getWidth() - 4 || disc.getHeight() < v.getHeight() - 4);

            if (!isWide) {
                panel.feel(disc);
                panel.clickTile(tile, v);
                return;
            }

            float[] pt = LAST_TOUCH.get(v);
            boolean insideCircle = true;
            if (pt != null) {
                float density = v.getResources().getDisplayMetrics().density;
                float cx = disc.getLeft() + disc.getWidth() * 0.5f;
                float cy = disc.getTop() + disc.getHeight() * 0.5f;
                float r = Math.min(disc.getWidth(), disc.getHeight()) * 0.5f + (2.0f * density);
                float dx = pt[0] - cx;
                float dy = pt[1] - cy;
                insideCircle = (dx * dx + dy * dy) <= (r * r);
            }

            if (insideCircle) {
                panel.feel(disc);
                panel.clickTile(tile, v);
            } else {
                panel.feel(v);
                openPopupOrDetail(panel, tile, v);
            }
        });
    }

    private static void openPopupOrDetail(Panel panel, Object tile, View tileView) {
        try {
            String spec = String.valueOf(XposedHelpers.callMethod(tile, "getTileSpec", new Object[0]));
            if (Logic.menu(spec) != 0) {
                panel.longClickTile(tile, tileView);
                return;
            }
            Object intent = null;
            try {
                intent = XposedHelpers.callMethod(tile, "getLongClickIntent", new Object[0]);
            } catch (Throwable ignored) {
            }
            if (intent instanceof Intent) {
                panel.longClickTile(tile, tileView);
                return;
            }
            // Fallback for One UI tiles without a getLongClickIntent
            try {
                XposedHelpers.callMethod(tile, "secondaryClick", (Object) null);
                return;
            } catch (Throwable ignored) {
            }
            try {
                XposedHelpers.callMethod(tile, "longClick", (Object) null);
                return;
            } catch (Throwable ignored) {
            }
            panel.longClickTile(tile, tileView);
        } catch (Throwable ignored) {
        }
    }
}
