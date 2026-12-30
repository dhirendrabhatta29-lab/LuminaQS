package dev.colorcc;

import android.graphics.Rect;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import dev.colorcc.compat.XposedHelpers;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class StatusBarTransitionHelper {
    private static final int[] LOC_STATUS = new int[2];
    private static final int[] LOC_VIEW = new int[2];
    private static final Object[] NO_ARGS = new Object[0];
    private static volatile float clockBottomScreenY = 0.0f;
    private static volatile float lastDensity = 3.0f;
    private static volatile boolean shadeSettledOpen = false;
    private static volatile float liveExpansion = 0.0f;
    private static volatile boolean expansionSeen = false;

    // Cached reflection handles
    private static Field fPanelStatusRow;
    private static Field fPanelPencil;
    private static Field fPanelNotifChrome;
    private static Field fPanelNotifShow;
    private static Field fPanelOpen;
    private static Field fPanelSheetBack;
    private static Field fPanelPlayerBack;
    private static Field fPanelEditor;
    private static Method mPanelLiveNotifAlpha;
    private static boolean panelResolved = false;

    private static Field fChromeCarrier;
    private static Field fChromeDate;
    private static Field fChromeClock;

    private static int cachedPanelWidthForCenter = -1;
    private static float cachedHomeCenterY = -1.0f;
    private static boolean layoutGeometryValid = false;
    private static int lastGeoW = -1;
    private static int lastGeoH = -1;
    private static int lastGeoStatusH = -1;
    private static int lastGeoClockH = -1;
    private static int lastGeoDateH = -1;
    private static int lastGeoCarrierH = -1;
    private static float cachedStatusTy = 0.0f;
    private static float cachedCarrierTy = 0.0f;
    private static float cachedClockTy = 0.0f;
    private static float cachedDateTy = 0.0f;
    private static float cachedDateTx = 0.0f;
    private static boolean hasCachedDateTx = false;
    private static WeakReference<View> lastWiredCarrier;
    private static WeakReference<View> lastWiredClock;
    private static WeakReference<View> lastWiredDate;

    private StatusBarTransitionHelper() {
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
            fPanelStatusRow = XposedHelpers.findFieldIfExists(panel.getClass(), "statusRow");
            fPanelPencil = XposedHelpers.findFieldIfExists(panel.getClass(), "pencil");
            fPanelNotifChrome = XposedHelpers.findFieldIfExists(panel.getClass(), "notifChrome");
            fPanelNotifShow = XposedHelpers.findFieldIfExists(panel.getClass(), "notifShow");
            fPanelOpen = XposedHelpers.findFieldIfExists(panel.getClass(), "open");
            fPanelSheetBack = XposedHelpers.findFieldIfExists(panel.getClass(), "sheetBack");
            fPanelPlayerBack = XposedHelpers.findFieldIfExists(panel.getClass(), "playerBack");
            fPanelEditor = XposedHelpers.findFieldIfExists(panel.getClass(), "editor");
            mPanelLiveNotifAlpha = findMethodOrNull(panel.getClass(), "liveNotifAlpha");
            panelResolved = true;
        }
        if (chrome != null && fChromeCarrier == null) {
            fChromeCarrier = XposedHelpers.findFieldIfExists(chrome.getClass(), "carrier");
            fChromeDate = XposedHelpers.findFieldIfExists(chrome.getClass(), "date");
            fChromeClock = XposedHelpers.findFieldIfExists(chrome.getClass(), "clock");
        }
    }

    private static float getHomeStatusBarCenterY(Panel panel, float density) {
        int w = panel.getWidth();
        if (cachedHomeCenterY > 0.0f && w > 0 && w == cachedPanelWidthForCenter) {
            return cachedHomeCenterY;
        }
        float center = -1.0f;
        try {
            WindowInsets insets = panel.getRootWindowInsets();
            if (insets != null) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    Rect topRect = cutout.getBoundingRectTop();
                    if (topRect != null && topRect.height() > 0) {
                        center = topRect.top + (topRect.height() * 0.5f);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (center <= 0.0f) {
            int sbId = panel.getResources().getIdentifier("status_bar_height", "dimen", "android");
            float sbH = sbId != 0 ? panel.getResources().getDimensionPixelSize(sbId) : (32.0f * density);
            center = sbH * 0.5f;
        }
        if (w > 0) {
            cachedPanelWidthForCenter = w;
            cachedHomeCenterY = center;
        }
        return center;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - edge0) / Math.max(0.0001f, edge1 - edge0)));
        return t * t * (3.0f - 2.0f * t);
    }

    public static void onShadeExpansion(View panelView, float expansion) {
        liveExpansion = Math.max(0.0f, Math.min(1.0f, expansion));
        expansionSeen = true;
        if (panelView instanceof Panel panel) {
            apply(panel);
        }
    }

    private static void hideChromeViews(Object chrome) {
        if (chrome == null) return;
        try {
            View carrier = fChromeCarrier != null ? (View) fChromeCarrier.get(chrome) : null;
            View date = fChromeDate != null ? (View) fChromeDate.get(chrome) : null;
            View clock = fChromeClock != null ? (View) fChromeClock.get(chrome) : null;
            if (carrier != null) {
                if (carrier.getAlpha() != 0.0f) carrier.setAlpha(0.0f);
                if (carrier.getVisibility() != View.INVISIBLE) carrier.setVisibility(View.INVISIBLE);
            }
            if (clock != null) {
                if (clock.getAlpha() != 0.0f) clock.setAlpha(0.0f);
                if (clock.getVisibility() != View.INVISIBLE) clock.setVisibility(View.INVISIBLE);
            }
            if (date != null) {
                if (date.getAlpha() != 0.0f) date.setAlpha(0.0f);
                if (date.getVisibility() != View.INVISIBLE) date.setVisibility(View.INVISIBLE);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setTyIfChanged(View v, float targetTy) {
        if (v != null && Math.abs(v.getTranslationY() - targetTy) > 0.5f) {
            v.setTranslationY(targetTy);
        }
    }

    public static void apply(Panel panel) {
        if (panel == null) {
            return;
        }
        try {
            resolvePanel(panel, null);
            View statusRow = fPanelStatusRow != null ? (View) fPanelStatusRow.get(panel) : null;
            Object chrome = fPanelNotifChrome != null ? fPanelNotifChrome.get(panel) : null;
            boolean notifShow = fPanelNotifShow != null && fPanelNotifShow.getBoolean(panel);
            boolean qsOpen = fPanelOpen != null && fPanelOpen.getBoolean(panel);
            if (!notifShow && !qsOpen) {
                shadeSettledOpen = false;
                clockBottomScreenY = 0.0f;
                layoutGeometryValid = false;
                return;
            }
            float density = panel.getResources().getDisplayMetrics().density;

            if (statusRow == null || statusRow.getHeight() <= 0) {
                return;
            }

            if (chrome == null || (!notifShow && !qsOpen)) {
                shadeSettledOpen = false;
                clockBottomScreenY = 0.0f;
                layoutGeometryValid = false;
                return;
            }
            resolvePanel(panel, chrome);
            View carrier = fChromeCarrier != null ? (View) fChromeCarrier.get(chrome) : null;
            View date = fChromeDate != null ? (View) fChromeDate.get(chrome) : null;
            View clock = fChromeClock != null ? (View) fChromeClock.get(chrome) : null;

            View pencil = fPanelPencil != null ? (View) fPanelPencil.get(panel) : null;
            float qsReveal = (qsOpen && pencil != null) ? (panel.getAlpha() * pencil.getAlpha()) : (qsOpen ? panel.getAlpha() : 0.0f);
            float liveNotif = 0.0f;
            if (mPanelLiveNotifAlpha != null) {
                try {
                    Object res = mPanelLiveNotifAlpha.invoke(panel, NO_ARGS);
                    if (res instanceof Number n) liveNotif = n.floatValue();
                } catch (Throwable ignored) {
                }
            }

            int pW = panel.getWidth();
            int pH = panel.getHeight();
            boolean isLand = pW > pH;

            float unifiedProgress = Math.max(0.0f, Math.min(1.0f, Math.max(liveNotif, qsReveal)));
            if (liveNotif > 0.05f && qsReveal > 0.05f) {
                unifiedProgress = 1.0f;
            }
            float rawExp = expansionSeen ? liveExpansion : unifiedProgress;
            if (unifiedProgress <= 0.005f || (expansionSeen && liveExpansion <= 0.005f)) {
                hideChromeViews(chrome);
                shadeSettledOpen = false;
                clockBottomScreenY = 0.0f;
                layoutGeometryValid = false;
                return;
            }

            float minStatusAlpha = smoothstep(0.02f, 0.22f, Math.max(unifiedProgress, rawExp));
            if (statusRow.getAlpha() < minStatusAlpha) {
                statusRow.setAlpha(minStatusAlpha);
            }

            float sheetBack = fPanelSheetBack != null ? fPanelSheetBack.getFloat(panel) : 0.0f;
            float playerBack = fPanelPlayerBack != null ? fPanelPlayerBack.getFloat(panel) : 0.0f;
            float editorFade = 0.0f;
            if (fPanelEditor != null && (fPanelEditor.get(panel) instanceof View ev) && ev.getVisibility() == View.VISIBLE) {
                editorFade = Math.max(0.0f, Math.min(1.0f, ev.getAlpha()));
            }
            float overlayFade = 1.0f - Math.max(editorFade, Math.max(0.0f, Math.min(1.0f, Math.max(sheetBack, playerBack))));
            float clockAlpha = smoothstep(0.04f, 0.92f, unifiedProgress) * overlayFade;
            float carrierAlpha = smoothstep(0.02f, 0.65f, unifiedProgress) * overlayFade;

            if (unifiedProgress > 0.01f) {
                if (chrome instanceof ViewGroup chromeVg) {
                    if (chromeVg.getVisibility() != View.VISIBLE) chromeVg.setVisibility(View.VISIBLE);
                    if (chromeVg.getAlpha() != 1.0f) chromeVg.setAlpha(1.0f);
                }
                int clockVis = clockAlpha > 0.015f ? View.VISIBLE : View.INVISIBLE;
                int carrierVis = carrierAlpha > 0.015f ? View.VISIBLE : View.INVISIBLE;
                if (isLand) {
                    // In landscape, Samsung's stock statusRow already shows Namaste;
                    // keep notifChrome clock + date static at top-left across both panels.
                    if (carrier != null) {
                        if (carrier.getAlpha() != 0.0f) carrier.setAlpha(0.0f);
                        if (carrier.getVisibility() != View.INVISIBLE) carrier.setVisibility(View.INVISIBLE);
                    }
                } else if (carrier != null) {
                    if (carrier.getAlpha() != carrierAlpha) carrier.setAlpha(carrierAlpha);
                    if (carrier.getVisibility() != carrierVis) carrier.setVisibility(carrierVis);
                }
                if (clock != null) {
                    if (clock.getAlpha() != clockAlpha) clock.setAlpha(clockAlpha);
                    if (clock.getVisibility() != clockVis) clock.setVisibility(clockVis);
                }
                if (date != null) {
                    if (date.getAlpha() != clockAlpha) date.setAlpha(clockAlpha);
                    if (date.getVisibility() != clockVis) date.setVisibility(clockVis);
                }
            }

            int statusH = statusRow.getHeight();
            int cH = carrier != null ? carrier.getHeight() : 0;
            int clkH = clock != null ? clock.getHeight() : 0;
            int dH = date != null ? date.getHeight() : 0;

            boolean geoMatch = layoutGeometryValid
                    && pW == lastGeoW && pH == lastGeoH
                    && statusH == lastGeoStatusH
                    && clkH == lastGeoClockH
                    && dH == lastGeoDateH
                    && cH == lastGeoCarrierH;

            if (!geoMatch) {
                // 1. Pin statusRow icon center to the exact top home status bar / camera cutout center
                statusRow.getLocationOnScreen(LOC_STATUS);
                float curTy = statusRow.getTranslationY();
                float statusBaseTop = LOC_STATUS[1] - curTy;
                float padTop = statusRow.getPaddingTop();
                float padBottom = statusRow.getPaddingBottom();
                float contentHeight = Math.max(1.0f, statusH - padTop - padBottom);
                float statusBaseCenterY = statusBaseTop + padTop + (contentHeight * 0.5f);

                float homeCenterY = getHomeStatusBarCenterY(panel, density);
                float targetStatusTy = homeCenterY - statusBaseCenterY;
                float minSafeTy = (2.0f * density) - (statusBaseTop + padTop);
                targetStatusTy = Math.max(Math.max(-22.0f * density, minSafeTy), Math.min(0.0f, targetStatusTy));
                cachedStatusTy = targetStatusTy;

                float finalStatusCenterY = statusBaseCenterY + targetStatusTy;

                // 3. Lock Namaste to the exact same vertical center as the aligned status icons
                float carrierBottom = finalStatusCenterY + (contentHeight * 0.5f);
                if (carrier != null && cH > 0) {
                    carrier.getLocationOnScreen(LOC_VIEW);
                    float carrierBaseCenterY = (LOC_VIEW[1] - carrier.getTranslationY()) + (cH * 0.5f);
                    cachedCarrierTy = finalStatusCenterY - carrierBaseCenterY;
                    carrierBottom = finalStatusCenterY + (cH * 0.5f);
                }

                // 4. Stock One UI arrangement: [Clock  Date] side-by-side horizontally on the left,
                //    pinned consistently below Namaste across both Notification and QS panels.
                float clockScale = isLand ? 0.72f : 0.78f;
                float dateH = dH > 0 ? dH : 0.0f;
                float clockH = clkH > 0 ? (clkH * clockScale) : 0.0f;
                float rowH = Math.max(clockH, dateH);
                float desiredRowTop = carrierBottom + ((isLand ? 4.0f : 10.0f) * density);

                float clockVisualRight = -1.0f;
                if (clock != null && clkH > 0) {
                    if (clock.getPivotX() != 0.0f) clock.setPivotX(0.0f);
                    if (clock.getPivotY() != 0.0f) clock.setPivotY(0.0f);
                    if (clock.getScaleX() != clockScale) {
                        clock.setScaleX(clockScale);
                        clock.setScaleY(clockScale);
                    }
                    clock.getLocationOnScreen(LOC_VIEW);
                    float clockBaseTop = LOC_VIEW[1] - clock.getTranslationY();
                    cachedClockTy = desiredRowTop - clockBaseTop;
                    clockVisualRight = LOC_VIEW[0] + (clock.getWidth() * clockScale);
                }

                hasCachedDateTx = false;
                if (date != null && dH > 0) {
                    date.getLocationOnScreen(LOC_VIEW);
                    float dateBaseLeft = LOC_VIEW[0] - date.getTranslationX();
                    float dateBaseTop = LOC_VIEW[1] - date.getTranslationY();

                    float baselineOffset = Math.max(0.0f, clockH - dateH - (3.0f * density));
                    cachedDateTy = (desiredRowTop + baselineOffset) - dateBaseTop;

                    if (clockVisualRight > 0.0f) {
                        float desiredDateLeft = clockVisualRight + (8.0f * density);
                        cachedDateTx = desiredDateLeft - dateBaseLeft;
                        hasCachedDateTx = true;
                    }
                }

                clockBottomScreenY = (rowH > 0.0f) ? (desiredRowTop + rowH) : 0.0f;
                if (pW > 0 && pH > 0 && statusH > 0 && clkH > 0) {
                    lastGeoW = pW;
                    lastGeoH = pH;
                    lastGeoStatusH = statusH;
                    lastGeoClockH = clkH;
                    lastGeoDateH = dH;
                    lastGeoCarrierH = cH;
                    layoutGeometryValid = true;
                }
            }

            float inv = 1.0f - unifiedProgress;
            float easeOut = 1.0f - (inv * inv * inv);
            float travelPx = (isLand ? 12.0f : 18.0f) * density;
            float pullOffsetY = -travelPx * (1.0f - easeOut);
            float clockRestScale = isLand ? 0.72f : 0.78f;
            float clockLiveScale = clockRestScale * (0.94f + (0.06f * easeOut));

            setTyIfChanged(statusRow, cachedStatusTy);
            if (!isLand && carrier != null && cH > 0) {
                setTyIfChanged(carrier, cachedCarrierTy + (pullOffsetY * 0.25f));
            }
            if (clock != null && clkH > 0) {
                setTyIfChanged(clock, cachedClockTy + pullOffsetY);
                if (Math.abs(clock.getScaleX() - clockLiveScale) > 0.002f) {
                    clock.setScaleX(clockLiveScale);
                    clock.setScaleY(clockLiveScale);
                }
            }
            if (date != null && dH > 0) {
                setTyIfChanged(date, cachedDateTy + pullOffsetY);
                if (hasCachedDateTx && Math.abs(date.getTranslationX() - cachedDateTx) > 0.5f) {
                    date.setTranslationX(cachedDateTx);
                }
            }

            // 5. Wire QoL tap/long-press shortcuts in its own guard so it never aborts alignment
            if ((carrier != null && (lastWiredCarrier == null || lastWiredCarrier.get() != carrier))
                    || (clock != null && (lastWiredClock == null || lastWiredClock.get() != clock))
                    || (date != null && (lastWiredDate == null || lastWiredDate.get() != date))) {
                try {
                    HeaderLayoutHelper.wireHeaderShortcuts(carrier, clock, date);
                    lastWiredCarrier = carrier != null ? new WeakReference<>(carrier) : null;
                    lastWiredClock = clock != null ? new WeakReference<>(clock) : null;
                    lastWiredDate = date != null ? new WeakReference<>(date) : null;
                } catch (Throwable ignored) {
                }
            }

            // 6. Flush any tile updates held during horizontal slide & record settled state
            HeaderLayoutHelper.flushSlideHeldIfNeeded(panel);
            lastDensity = density;
            shadeSettledOpen = (unifiedProgress >= 0.96f) && (notifShow || !qsOpen);
        } catch (Throwable ignored) {
        }
    }

    public static int getStackClipTopLocal(View stack) {
        if (!shadeSettledOpen || clockBottomScreenY <= 0.0f || stack == null) {
            return 0;
        }
        float density = stack.getResources().getDisplayMetrics().density;
        stack.getLocationOnScreen(LOC_VIEW);
        int localTop = Math.round((clockBottomScreenY + (GlassEffects.notifClockGap * density)) - LOC_VIEW[1]);
        return Math.max(0, localTop);
    }

    public static int getDesiredStackTopPadding(View stack) {
        if (clockBottomScreenY <= 0.0f || stack == null) {
            return -1;
        }
        float density = stack.getResources().getDisplayMetrics().density;
        stack.getLocationOnScreen(LOC_VIEW);
        int desired = Math.round((clockBottomScreenY + (GlassEffects.notifClockGap * density)) - LOC_VIEW[1]);
        return Math.max(0, desired);
    }

    public static int getDesiredTopPaddingPx() {
        if (clockBottomScreenY <= 0.0f) {
            return -1;
        }
        return Math.max(0, Math.round(clockBottomScreenY + (GlassEffects.notifClockGap * lastDensity)));
    }
}
