package dev.colorcc;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.AlarmClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextClock;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Keeps a single unified static clock + status bar pinned across both the Notification
 * shade and QS panel while arranging QS header actions [Edit  Power  Settings] on the right,
 * and wires QoL tap shortcuts on Clock (Alarms) and Date (Calendar).
 */
public final class HeaderLayoutHelper {

    private static final int TAG_SHORTCUT_WIRED = 0x7A310405;

    private HeaderLayoutHelper() {}

    private static Object getField(Object obj, String name) {
        if (obj == null) return null;
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static int dp(View v, float dp) {
        float d = v.getResources().getDisplayMetrics().density;
        return Math.round(dp * d);
    }

    /**
     * Called at the end of Panel.<init>:
     * - Hides `panel.clock` so the unified static clock in `notifChrome` stays fixed in place
     *   when swiping horizontally between Notifications and QS.
     * - Moves `pencil` (Edit) to the right group: [pencil, more (Power), gear (Settings)].
     */
    public static void applyStockQsHeader(Panel panel) {
        if (panel == null) return;
        try {
            Object hrObj = getField(panel, "headerRow");
            Object clkObj = getField(panel, "clock");
            Object pencilObj = getField(panel, "pencil");
            Object moreObj = getField(panel, "more");
            Object gearObj = getField(panel, "gear");
            if (!(hrObj instanceof LinearLayout) || !(clkObj instanceof LinearLayout)) return;

            LinearLayout headerRow = (LinearLayout) hrObj;
            LinearLayout clock = (LinearLayout) clkObj;
            View pencil = pencilObj instanceof View ? (View) pencilObj : null;
            View more = moreObj instanceof View ? (View) moreObj : null;
            View gear = gearObj instanceof View ? (View) gearObj : null;

            // Hide QS-local clock with GONE (not INVISIBLE) so it leaves zero ghost layout bounds
            // to the left of Edit while the unified static clock from NotifChrome stays pinned.
            clock.setOrientation(LinearLayout.HORIZONTAL);
            clock.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            clock.setAlpha(0.0f);
            clock.setVisibility(View.GONE);
            clock.setClickable(false);

            if (headerRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams hlp = (LinearLayout.LayoutParams) headerRow.getLayoutParams();
                hlp.height = dp(headerRow, 38f);
                headerRow.setLayoutParams(hlp);
            }

            // Move pencil (Edit) to the right group: [pencil, more (Power), gear (Settings)]
            if (pencil != null && more != null && pencil.getParent() == headerRow && more.getParent() == headerRow) {
                int gap = dp(headerRow, 10f);
                headerRow.removeView(pencil);
                int moreIdx = headerRow.indexOfChild(more);
                if (moreIdx >= 0) {
                    ViewGroup.LayoutParams pLp = pencil.getLayoutParams();
                    if (pLp instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) pLp;
                        lp.leftMargin = 0;
                        lp.setMarginStart(0);
                        lp.setMarginEnd(0);
                    }
                    headerRow.addView(pencil, moreIdx, pLp);

                    if (more.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams mlp = (LinearLayout.LayoutParams) more.getLayoutParams();
                        mlp.leftMargin = gap;
                        mlp.setMarginStart(gap);
                        more.setLayoutParams(mlp);
                    }
                    if (gear != null && gear.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams glp = (LinearLayout.LayoutParams) gear.getLayoutParams();
                        glp.leftMargin = gap;
                        glp.setMarginStart(gap);
                        gear.setLayoutParams(glp);
                    }
                }
            }

            // Ensure QS pagination dots have clean bottom safe-area breathing room
            Object dotsObj = getField(panel, "dots");
            if (dotsObj instanceof View dots && dots.getLayoutParams() instanceof ViewGroup.MarginLayoutParams dlp) {
                int minBottom = dp(dots, 12f);
                if (dlp.bottomMargin < minBottom) {
                    dlp.bottomMargin = minBottom;
                    dots.setLayoutParams(dlp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called at the final return of Panel$NotifChrome.layoutFor(...):
     * Clears any minWidth padding on `clock` and `date` so StatusBarTransitionHelper can
     * place them tightly side-by-side in the stock One UI horizontal arrangement.
     */
    public static void applyStockNotifHeader(ViewGroup notifChrome) {
        if (notifChrome == null) return;
        try {
            Object clkObj = getField(notifChrome, "clock");
            Object dateObj = getField(notifChrome, "date");
            if (clkObj instanceof TextClock) {
                ((TextClock) clkObj).setMinWidth(0);
                ((TextClock) clkObj).setMinimumWidth(0);
            }
            if (dateObj instanceof TextClock) {
                ((TextClock) dateObj).setMinWidth(0);
                ((TextClock) dateObj).setMinimumWidth(0);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * QoL shortcuts:
     * - Tap Clock -> Alarms
     * - Long-press Clock -> Timers
     * - Tap Date -> Calendar
     * - Tap Carrier (Namaste) -> Open Glass QS companion app
     */
    public static void wireHeaderShortcuts(final View carrier, final View clock, final View date) {
        if (carrier != null && !Boolean.TRUE.equals(carrier.getTag(TAG_SHORTCUT_WIRED))) {
            carrier.setTag(TAG_SHORTCUT_WIRED, Boolean.TRUE);
            carrier.setClickable(true);
            carrier.setLongClickable(true);
            carrier.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    launchGlassApp(v.getContext());
                    collapseShade(v);
                }
            });
            carrier.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    launchSystemSettings(v.getContext());
                    collapseShade(v);
                    return true;
                }
            });
        }
        if (clock != null && !Boolean.TRUE.equals(clock.getTag(TAG_SHORTCUT_WIRED))) {
            clock.setTag(TAG_SHORTCUT_WIRED, Boolean.TRUE);
            clock.setClickable(true);
            clock.setLongClickable(true);
            clock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    launchClock(v.getContext());
                    collapseShade(v);
                }
            });
            clock.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    launchTimers(v.getContext());
                    collapseShade(v);
                    return true;
                }
            });
        }
        if (date != null && !Boolean.TRUE.equals(date.getTag(TAG_SHORTCUT_WIRED))) {
            date.setTag(TAG_SHORTCUT_WIRED, Boolean.TRUE);
            date.setClickable(true);
            date.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    launchCalendar(v.getContext());
                    collapseShade(v);
                }
            });
        }
    }

    public static void wireClockShortcuts(final View clock, final View date) {
        wireHeaderShortcuts(null, clock, date);
    }

    private static void launchGlassApp(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = ctx.getPackageManager().getLaunchIntentForPackage("dev.luminaqs");
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                ctx.startActivity(i);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void launchSystemSettings(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private static void launchTimers(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent("android.intent.action.SHOW_TIMERS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
            try {
                Intent i2 = new Intent(AlarmClock.ACTION_SET_TIMER);
                i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                ctx.startActivity(i2);
            } catch (Throwable ignored2) {
            }
        }
    }

    private static void launchClock(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private static void launchCalendar(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("content://com.android.calendar/time/" + System.currentTimeMillis()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private static void collapseShade(View v) {
        try {
            Object sbm = v.getContext().getSystemService("statusbar");
            if (sbm != null) {
                Method m = sbm.getClass().getMethod("collapsePanels");
                m.invoke(sbm);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Self-heal + diagnostic: if wifiCard, bluetoothCard, or simCard is VISIBLE with an empty title
     * when QS opens, clear currentTiles and force syncTiles() to rebind them.
     */
    public static void healUnboundCards(Panel panel) {
        if (panel == null) return;
        try {
            Object wifi = getField(panel, "wifiCard");
            Object bt = getField(panel, "bluetoothCard");
            Object sim = getField(panel, "simCard");
            boolean wifiBad = isCardUnbound(wifi);
            boolean btBad = isCardUnbound(bt);
            boolean simBad = isCardUnbound(sim);
            if (!wifiBad && !btBad && !simBad) {
                return;
            }
            Hook.log("self-heal: unbound cards detected on open (wifi=" + wifiBad
                    + ", bt=" + btBad + ", sim=" + simBad + "), forcing syncTiles()");
            Object curTiles = getField(panel, "currentTiles");
            if (curTiles instanceof java.util.List<?> list) {
                list.clear();
            }
            Method syncMethod = Panel.class.getDeclaredMethod("syncTiles");
            syncMethod.setAccessible(true);
            syncMethod.invoke(panel);
        } catch (Throwable t) {
            Hook.log("self-heal failed: " + t);
        }
    }

    private static Field fBoundOuter;
    private static Field fBoundHeld;
    private static Field fPanelSettleWorkPending;
    private static Field fPanelSlide;
    private static Field fSlideRunning;
    private static Method mPanelReleaseHeld;
    private static boolean boundHoldResolved = false;
    private static volatile boolean heldDuringSlide = false;

    /**
     * Called at the entry of Panel$Bound.deliver(Object):
     * Defers tile state updates (Disc.render / label / word() lookups) while the Control Centre
     * open animation (settleWorkPending) or horizontal swipe (slide.running) is in progress.
     */
    public static boolean holdTileDuringOpen(Object bound, Object state) {
        if (bound == null) return false;
        try {
            if (!boundHoldResolved) {
                fBoundOuter = bound.getClass().getDeclaredField("this$0");
                fBoundOuter.setAccessible(true);
                fBoundHeld = bound.getClass().getDeclaredField("held");
                fBoundHeld.setAccessible(true);
                Object outer = fBoundOuter.get(bound);
                if (outer != null) {
                    fPanelSettleWorkPending = outer.getClass().getDeclaredField("settleWorkPending");
                    fPanelSettleWorkPending.setAccessible(true);
                    fPanelSlide = outer.getClass().getDeclaredField("slide");
                    fPanelSlide.setAccessible(true);
                    Object slideObj = fPanelSlide.get(outer);
                    if (slideObj != null) {
                        fSlideRunning = slideObj.getClass().getDeclaredField("running");
                        fSlideRunning.setAccessible(true);
                    }
                    mPanelReleaseHeld = outer.getClass().getDeclaredMethod("releaseHeld");
                    mPanelReleaseHeld.setAccessible(true);
                }
                boundHoldResolved = true;
            }
            if (fBoundOuter == null || fBoundHeld == null || fPanelSettleWorkPending == null) {
                return false;
            }
            Object panel = fBoundOuter.get(bound);
            if (panel != null) {
                boolean settlePending = fPanelSettleWorkPending.getBoolean(panel);
                boolean slideRunning = false;
                if (fPanelSlide != null && fSlideRunning != null) {
                    Object slideObj = fPanelSlide.get(panel);
                    if (slideObj != null) {
                        slideRunning = fSlideRunning.getBoolean(slideObj);
                    }
                }
                if (settlePending || slideRunning) {
                    fBoundHeld.set(bound, state);
                    if (slideRunning) {
                        heldDuringSlide = true;
                    }
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void flushSlideHeldIfNeeded(Panel panel) {
        if (!heldDuringSlide || panel == null || !boundHoldResolved) {
            return;
        }
        try {
            boolean settlePending = fPanelSettleWorkPending != null && fPanelSettleWorkPending.getBoolean(panel);
            boolean slideRunning = false;
            if (fPanelSlide != null && fSlideRunning != null) {
                Object slideObj = fPanelSlide.get(panel);
                if (slideObj != null) {
                    slideRunning = fSlideRunning.getBoolean(slideObj);
                }
            }
            if (!settlePending && !slideRunning) {
                heldDuringSlide = false;
                if (mPanelReleaseHeld != null) {
                    mPanelReleaseHeld.invoke(panel);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isCardUnbound(Object cardObj) {
        if (!(cardObj instanceof View v) || v.getVisibility() != View.VISIBLE) {
            return false;
        }
        try {
            Object titleObj = getField(cardObj, "title");
            if (titleObj instanceof android.widget.TextView tv) {
                CharSequence txt = tv.getText();
                return txt == null || txt.length() == 0;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
