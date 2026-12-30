package dev.colorcc;

import android.animation.Animator;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import dev.colorcc.compat.IXposedHookLoadPackage;
import dev.colorcc.compat.XC_MethodHook;
import dev.colorcc.compat.XposedBridge;
import dev.colorcc.compat.XposedHelpers;
import dev.colorcc.compat.callbacks.XC_LoadPackage;

public final class Hook implements IXposedHookLoadPackage {
    static final String SUI = "com.android.systemui";
    private static final String TAG = "ColorCC: ";
    private static final String DATA = "/data/user_de/0/" + SUI + "/files/";
    private static final File CRASHES = new File(DATA + "colorcc_crashes");
    private static final int MAX_CRASHES = 3;
    /**
     * The shade's blur per editor choice, light, normal and strong, as a share of One UI's. Samsung blurs a screenshot
     * shrunk five times, where its own 250 smears everything into one plain colour and glass has nothing to show. At
     * the normal share the screen's shapes still show, softly, as on ColorOS; strong leaves only soft blobs.
     */
    private static final float[] BLUR = {0.075f, 0.13f, 0.25f};
    /**
     * The same for the live window blur some phones use instead. Its radius is in screen pixels and Samsung has
     * already cut it to the phone's own share, so normal keeps it: the captured shares above left it almost sharp.
     */
    private static final float[] WINDOW_BLUR = {0.58f, 1f, 1.6f};
    /** Set while Samsung makes its captured blur, on the main thread: only that one is a picture shrunk five times. */
    private static boolean capturing;
    /**
     * How much larger Samsung's still picture of the screen is made than its own fifth of the screen: blurred lightly
     * and stretched five times it looked blocky.
     */
    private static final float STILL_SCALE = 2.5f;
    /**
     * How much larger Samsung's still picture is made for this pull. Not on the lock screen: made larger there it took
     * 164 ms on the main thread, a stall on every pull. Nor where ColorCC's own picture takes its place a few frames
     * into the pull: made larger it took 30 to 45 ms on the main thread at every opening (user: a lag at first).
     */
    private static float stillScale(Panel current) {
        return current != null && (current.locked() || current.ownsStillPicture()) ? 1f : STILL_SCALE;
    }

    /** The light choice for AOSP's shade blur, whose radius is in screen pixels on the unshrunk screen. */
    private static final float LIGHT_DEPTH = 0.35f;
    /** The shade blur last logged, as kind and radius, as proof the choice reached Samsung's curve. */
    private static String blurNote = "";
    /** Samsung's live window blur and the kind it last made, so a new blur choice can be shown at once there too. */
    private static volatile Object windowBinder;
    private static volatile Object windowType;
    /** The same for the shade blur's colours. */
    private static boolean colourLogged;
    /** Samsung's blur maker, the kind it was asked for, and the picture it last made for the shade. */
    private static volatile Object blurGenerator;
    private static volatile Object blurType;
    private static volatile Drawable shadeBlur;
    /**
     * Whether the shade's picture was made during this pull, and how much of it should show. A picture left from the
     * last pull showed the screen as it was then, until this pull's came half a second later on a slow phone.
     */
    private static volatile boolean shadeBlurFresh;
    /**
     * Pictures still to describe in the log after a switch between light and dark, which some phones follow with a
     * solid green shade background. Samsung's own and ColorCC's are both described, so one log tells which is green.
     */
    static volatile int themeLogs;

    /** A background picture for the log: its kind, format, size and middle colour. */
    static String describe(Object picture) {
        try {
            android.graphics.Bitmap b = picture instanceof android.graphics.Bitmap ? (android.graphics.Bitmap) picture
                    : picture instanceof android.graphics.drawable.BitmapDrawable
                    ? ((android.graphics.drawable.BitmapDrawable) picture).getBitmap() : null;
            if (b == null) return picture == null ? "none" : picture.getClass().getSimpleName();
            android.graphics.Bitmap.Config config = b.getConfig();
            android.graphics.Bitmap readable = config == android.graphics.Bitmap.Config.HARDWARE
                    ? b.copy(android.graphics.Bitmap.Config.ARGB_8888, false) : b;
            return picture.getClass().getSimpleName() + " " + config + " " + b.getWidth() + "x" + b.getHeight()
                    + " middle " + Integer.toHexString(readable.getPixel(b.getWidth() / 2, b.getHeight() / 2));
        } catch (Throwable t) {
            return "not read: " + t;
        }
    }

    /** How far Samsung's blur curve last was, 0 to 1: its blur's own progress, for the log. */
    private static volatile float blurCurve = -1f;

    static float blurCurve() {
        return blurCurve;
    }
    private static volatile float shadeBlurWanted = 1f;
    /** The strongest window blur radius Samsung set during the current pull, logged when the shade closes. */
    private static int blurPeak;
    /** The same for AOSP's shade blur. */
    private static int depthPeak;
    /**
     * The quickest the shade may close while ColorCC shows, as the time a close from fully open takes. After a flick
     * Samsung closed it in about 150 ms, so the panel's closing sequence was gone before it could be seen; 450 ms on a
     * slowing curve showed it but left a long, empty tail that felt like a delay.
     */
    private static final long CLOSE_MIN_MS = 200;
    /** When Samsung started its captured blur, to log how long the shade's opening waits for it. */
    private static long blurStartNs;

    static volatile Object host;
    static volatile Object adapter;
    private static volatile Object splitHelper;
    private static volatile float shadeFraction = -1f;
    /** QSImpl's quick settings position, -1 until it reports: One UI 8's old View panel gives it only there. */
    static volatile float qsExpansion = -1f;
    private static boolean qsExpansionLogged;
    /** When notification glass last asked for a backdrop. */
    private static long backdropAskedAt;
    /** Samsung asked for its still picture off the lock screen this run: its window blur is not what shows. */
    static volatile boolean stillAsked;
    /** Notification card draw states logged so far this run, and the last one. */
    private static int noteStateLogs = 25;
    private static String noteState;

    private static String coarse(float alpha) {
        return alpha < 0.01f ? "0" : alpha > 0.99f ? "1" : "part";
    }
    /** A stock detail screen was told to close and its state has not caught up yet. */
    static volatile boolean detailClosing;
    private static volatile Object sceneViewModel;
    private static volatile Panel panel;

    /** Whether Samsung's own live window blur runs on this phone, which ColorCC then leaves to it. */
    static boolean samsungLive() {
        if (windowBinder == null && !samsungLiveSeen) return false;
        // Only while it can show: with window blur off, in power saving or with less transparency, or blocked by Samsung,
        // it draws nothing, and the still picture skipped for it left the shade with no blur at all.
        Panel current = panel;
        return current == null || current.windowBlurUsable();
    }

    /** Samsung's own word on whether its live window blur is blocked now; false when it cannot be read. */
    static boolean windowBlurBlocked() {
        Object binder = windowBinder;
        if (binder == null) return false;
        try {
            Object blocked = XposedHelpers.callMethod(XposedHelpers.getObjectField(XposedHelpers.getObjectField(
                    binder, "secPanelWindowBlurInteractor"), "shouldBlockWindowBlur"), "getValue");
            return Boolean.TRUE.equals(blocked);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Samsung's live blur was seen on this phone before, saved by the panel. Known only once Samsung first blurred, the
     * first pull after each start took ColorCC's own live blur instead, and that one notification page looked different.
     */
    static volatile boolean samsungLiveSeen;
    /** The editor's choice to draw the notification cards in the panel's glass instead of Samsung's. */
    static volatile boolean notifGlass;
    /**
     * A notification card's glass. In dark mode as light as the panel's tiles, so it reads as the same glass, its white
     * text clear on the blurred screen; at 72% it was a flat grey slab. In light mode a little white under the dark
     * text, not thinned by the tint choice: at 60% it read as a grey background, not glass (user screenshot).
     */
    private static final int NOTE_GLASS_DARK = 0x1AFFFFFF;
    private static final int NOTE_GLASS_LIGHT = 0x33FFFFFF;

    /** The notification card glass, for dark or light mode as Glass.dark has it now. */
    private static Glass noteGlass() {
        return Glass.dark ? new Glass(-1, NOTE_GLASS_DARK, NOTE_GLASS_DARK, 0.5f, 0.5f).forNotes()
                : new Glass(-1, NOTE_GLASS_LIGHT, NOTE_GLASS_LIGHT, 0.5f, 0.5f).steady().forNotes();
    }

    /** The editor's choice to draw the notifications' Notification settings, History and Clear buttons in glass. */
    static volatile boolean footerGlass;
    /** Notification card backgrounds drawn, and of them in glass, since the last frame report: the lag with many notifications. */
    static int noteDraws, noteGlassDraws;
    /**
     * What holds the notifications' Notification settings and Clear buttons, once Samsung made them, so a new choice
     * reaches them at once: One UI's shelf manager, which shows them, and AOSP's footer, kept should a build use it.
     */
    private static volatile java.lang.ref.WeakReference<Object> footer, shelfButtons;
    private static final String[] FOOTER_BUTTONS = {"mSettingsButton", "mSettingButton", "mHistoryButton", "mClearAllButton"};

    /**
     * The footer's buttons in the notification glass, or in Samsung's own background again. Samsung sets theirs as it
     * updates them, so this runs after that too. The glass takes the whole button, and the button keeps its padding.
     */
    static void glazeFooter() {
        for (java.lang.ref.WeakReference<Object> ref : new java.lang.ref.WeakReference[] {footer, shelfButtons}) {
            Object owner = ref == null ? null : ref.get();
            if (owner != null) glazeButtons(owner);
        }
    }

    private static void glazeButtons(Object owner) {
        for (String name : FOOTER_BUTTONS) {
            Object field;
            try {
                field = XposedHelpers.getObjectField(owner, name);
            } catch (Throwable t) {
                continue;
            }
            if (!(field instanceof View)) continue;
            View button = (View) field;
            Glass.dark = (button.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            boolean glassy = footerGlass && !(Glass.look == Glass.OPAQUE && !Glass.dark);
            Drawable now = button.getBackground();
            Object saved = XposedHelpers.getAdditionalInstanceField(button, "colorccOwn");
            int l = button.getPaddingLeft(), t = button.getPaddingTop(), r = button.getPaddingRight(), b = button.getPaddingBottom();
            if (glassy) {
                // Already glass: these run often, and new glass each time drew it again for nothing. A light or dark
                // switch has Samsung set its own again first, so the glass then is new.
                if (now instanceof Glass) continue;
                // Samsung's own, kept for when the choice goes back.
                XposedHelpers.setAdditionalInstanceField(button, "colorccOwn", now);
                button.setBackground(noteGlass());
            } else if (now instanceof Glass) {
                button.setBackground(saved instanceof Drawable ? (Drawable) saved : null);
            }
            button.setPadding(l, t, r, b);
        }
    }

    /**
     * Whether this notification card is drawn in the panel's glass now. Not the shelf, not while a card opens into its
     * app, and not black opaque glass in light mode, where its dark text would be lost.
     */
    static volatile boolean layeredOverscroll = true;
    static boolean noteGlassy(View v) {
        Glass.dark = (v.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        return notifGlass && !(Glass.look == Glass.OPAQUE && !Glass.dark)
                && !v.getClass().getSimpleName().contains("Shelf") && !XposedHelpers.getBooleanField(v, "mExpandAnimationRunning");
    }

    /** Whether Samsung's still picture is the shade's background now. */
    static boolean hasShadeBlur() {
        Drawable picture = shadeBlur;
        return picture != null && picture.getCallback() instanceof View && ((View) picture.getCallback()).getBackground() == picture;
    }

    /** How much of Samsung's live blur shows, 1 whole: a brightness drag clears it to show the screen. */
    static volatile float peekClear = 1f;
    /** How far this pull's blur has come in, 1 whole: it comes in with the cards, not at once on a flick. See Panel. */
    static volatile float blurArrived = 1f;

    /** The captured blur's share of One UI's for an editor choice, for ColorCC's own capture. */
    static float capturedShare(int level, float custom) {
        return Logic.level(BLUR, level, custom);
    }

    /**
     * Fades Samsung's still blurred picture behind the shade, 0 gone to 1 full, for the brightness drag that shows
     * the screen as it is. shortcut: Samsung's live window blur, on phones that use it, stays; setting the window's
     * blur over Samsung's cleared it before. Upgrade by driving its curve's fraction if those phones need it.
     */
    static void fadeShadeBlur(float shown) {
        float t = Math.max(0f, Math.min(1f, shown));
        shadeBlurWanted = t * t * (3f - 2f * t);
        Drawable picture = shadeBlur;
        if (picture == null || !(picture.getCallback() instanceof View)) return;
        if (((View) picture.getCallback()).getBackground() != picture) return;
        // Not one from an earlier pull: the background waits for this pull's picture instead.
        int alpha = shadeBlurFresh ? Math.round(255 * shadeBlurWanted) : 0;
        if (picture.getAlpha() != alpha) picture.setAlpha(alpha);
    }

    /** The shade has shut: the picture shown is of the screen as it was, and must not come back with the next pull. */
    static void staleShadeBlur() {
        shadeBlurFresh = false;
        fadeShadeBlur(shadeBlurWanted);
    }

    /** The picture there is shows, old or not: better the last screen blurred than no background. */
    static void freshenShadeBlur() {
        if (shadeBlurFresh) return;
        shadeBlurFresh = true;
        fadeShadeBlur(shadeBlurWanted);
        log("no new still picture in time: the last one shows, a new one asked for");
        // The old one can be from another strength or the lock screen, which blurs a smaller picture: it looked
        // weaker than the choice until a change in the editor made a new one, as this does.
        try {
            reblur();
        } catch (Throwable t) {
            log("still picture not made again: " + t);
        }
    }

    /** The background's state, for the log. */
    static String backgroundState() {
        Drawable picture = shadeBlur;
        return "picture " + (picture == null ? "none" : "alpha " + picture.getAlpha() + (shadeBlurFresh ? " fresh" : " old"))
                + ", live blur strength " + peekClear;
    }

    /**
     * Shows a newer blurred capture of the screen in place of Samsung's still picture, on phones without a live window
     * blur, so the background follows what plays behind it. Coloured as Samsung's is, by the caller.
     */
    static void showShadeBlur(android.graphics.Bitmap picture) {
        Drawable shown = shadeBlur;
        if (shown == null || !(shown.getCallback() instanceof View)) return;
        View holder = (View) shown.getCallback();
        if (holder.getBackground() != shown) return;
        Drawable next = new android.graphics.drawable.BitmapDrawable(holder.getResources(), picture);
        if (themeLogs > 0) {
            themeLogs--;
            log("after light or dark switched, ColorCC's picture: " + describe(picture));
        }
        // A brightness drag or a close may have it faded; a stale one is hidden, not faded.
        next.setAlpha(Math.round(255 * shadeBlurWanted));
        holder.setBackground(next);
        shadeBlur = next;
        shadeBlurFresh = true;
    }

    /** Has Samsung make the shade's blur again, with the blur now chosen, in place of the one shown. */
    static void reblur() {
        redoLiveBlur();
        Drawable shown = shadeBlur;
        if (blurGenerator == null || shown == null || !(shown.getCallback() instanceof View)) return;
        View container = (View) shown.getCallback();
        // Gone once the shade closed: the next pull makes a new one anyway.
        if (container.getBackground() != shown) return;
        Object fresh = XposedHelpers.callMethod(blurGenerator, "getBlurredBitmapWithEffect", blurType);
        if (fresh instanceof Drawable) container.setBackground((Drawable) fresh);
    }

    /** Has Samsung's live window blur, where it runs, set again with the share the curve hook now gives it. */
    static void redoLiveBlur() {
        Object binder = windowBinder;
        if (binder == null) return;
        try {
            // The live blur takes its radius from this curve, set again here so the hook applies the new share.
            Object curve = XposedHelpers.getObjectField(XposedHelpers.getObjectField(XposedHelpers.getObjectField(
                    binder, "secPanelWindowBlurInteractor"), "secPanelWindowBlurRepository"), "qsColorCurve");
            XposedHelpers.callMethod(curve, "setFraction", XposedHelpers.getFloatField(curve, "fraction"));
            XposedHelpers.callMethod(binder, "doBlur", windowType);
            dimWindow(binder);
        } catch (Throwable t) {
            log("live blur not redone: " + t);
        }
    }

    /** The shade's position as Samsung's live blur last had it, which its dim follows. -1 before any. */
    private static volatile float windowFraction = -1f;
    private static boolean lightDimLogged, lightDimBroken;

    /**
     * The dim Samsung lays over its live blur, the shade window's background, kept with the blur: Samsung sets it at
     * once with the shade, while the blur reaches the window a frame or more later, so a fast pull flashed dark before it
     * blurred. It comes in as the blur does, and clears with it for a brightness drag.
     */
    private static void dimWindow(Object binder) {
        if (windowFraction < 0f) return;
        try {
            // Samsung's pop-over layout dims with views of its own and leaves this background alone.
            if ((boolean) XposedHelpers.callMethod(XposedHelpers.getObjectField(binder, "secQsUiDisplayModeInteractor"),
                    "isPopOverEnabled")) return;
        } catch (Throwable t) {
            // Not known: the background is Samsung's dim, as on most layouts.
        }
        Drawable dim = ((View) XposedHelpers.getObjectField(binder, "view")).getBackground();
        if (dim != null) dim.setAlpha(Math.round(255 * Logic.clamp(windowFraction) * blurArrived * peekClear));
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!SUI.equals(lp.packageName) || !SUI.equals(lp.processName)) return;
        if (readCrashes() >= MAX_CRASHES) {
            log("disabled after repeated crashes. Delete " + CRASHES + " to re-enable.");
            return;
        }
        install(lp.classLoader, "load");
        // Some phones call this with a class loader that lacks SystemUI's classes: try again with the app's own.
        if (installed || retrying) return;
        retrying = true;
        try {
            XposedHelpers.findAndHookMethod(android.app.Instrumentation.class, "callApplicationOnCreate",
                    android.app.Application.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    android.app.Application app = (android.app.Application) p.args[0];
                    if (SUI.equals(app.getPackageName())) install(app.getClassLoader(), "app start");
                }
            });
        } catch (Throwable t) {
            log("no second try at the hooks: " + t);
        }
    }

    /**
     * Set once the hooks are in. SystemUI can load this module more than once; hooked twice, it made two panels (a
     * second status row) and scaled the blur radius twice, near nothing, which left the background see-through.
     */
    private static boolean installed;
    private static boolean retrying;
    private static final String INSTALLED_MARK = "dev.colorcc.hooked";

    private static synchronized void install(ClassLoader cl, String when) {
        if (installed) return;
        // Loaded again in another class loader, this class and its static are new: the process-wide mark says so.
        if (System.getProperty(INSTALLED_MARK) != null) {
            installed = true;
            log("another copy of ColorCC already hooked this SystemUI: this one stays out (would make a second panel)");
            return;
        }
        // Any missing class leaves the stock panel fully intact: nothing is hidden until all hooks exist.
        try {
            install(cl);
            installed = true;
            System.setProperty(INSTALLED_MARK, "1");
        } catch (XposedHelpers.ClassNotFoundError t) {
            // The classes are looked up before any hook, so nothing is in yet and a later try is safe.
            log("hooks not installed at " + when + ", stock panel stays: " + t);
        } catch (Throwable t) {
            // Some hooks may be in: never again, or they would run twice.
            installed = true;
            log("hooks not installed at " + when + ", stock panel stays: " + t);
        }
    }

    private static void install(ClassLoader cl) {
        Class<?> hostClass = XposedHelpers.findClass(SUI + ".qs.QSHostAdapter", cl);
        Class<?> adapterClass = XposedHelpers.findClass(SUI + ".samsung.quicksetting.SecQSPanelComposeAdapter", cl);
        Class<?> containerClass = XposedHelpers.findClass(SUI + ".qs.QSContainerImpl", cl);
        // Required: without it the panel could not tell the notification page from the controls page.
        Class<?> splitClass = XposedHelpers.findClass(SUI + ".shade.SecPanelSplitHelper", cl);
        // One UI 8's adapter is the thin one, without the edit mode 8.5 added: its quick panel is laid out differently.
        oneUi8 = XposedHelpers.findFieldIfExists(adapterClass, "editMode") == null;
        log("SystemUI read as One UI " + (oneUi8 ? "8" : "8.5 or later"));

        // Order matters: the container hook goes last, so the panel can never run without the crash guard.
        XposedHelpers.findAndHookMethod(Thread.class, "dispatchUncaughtException", Throwable.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (isOurs((Throwable) p.args[0])) writeCrashes(readCrashes() + 1);
            }
        });
        XposedBridge.hookAllConstructors(hostClass, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) { host = p.thisObject; }
        });
        XposedBridge.hookAllConstructors(adapterClass, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) { adapter = p.thisObject; }
        });
        XposedBridge.hookAllConstructors(splitClass, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) { splitHelper = p.thisObject; }
        });
        // The sideways swipe between the pages follows the finger: see PageSwipe. Optional: without it ColorCC's own
        // side slide plays instead.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI + ".qs.animator.PanelTransitionAnimator", cl), "slide",
                    new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current == null || !current.replacesStockGrid() || p.args.length != 4) return;
                    try {
                        PageSwipe.onSlide(p.thisObject, p.args);
                    } catch (Throwable t) {
                        log("page swipe not followed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            log("page swipe not hooked, the side slide plays instead: " + t);
        }
        // Let go, Samsung changes the page only if the finger still moves on: flung, or dragged past half the screen.
        // A slow swipe all the way across stops at the end and lifts with a jitter back, which counted as a turn back,
        // so it never changed. Not flung, past half way now always changes; a fling still goes its own way.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".shade.PanelSlideEventHandler", cl, "createSlideAnimatorAndRun",
                    float.class, float.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current == null || !current.replacesStockGrid()) return;
                    // Only sideways: a pull down's speed is up and down, and turns the other way round.
                    Object way = XposedHelpers.getObjectField(p.thisObject, "direction");
                    if (way == null || !(way.toString().equals("LEFT") || way.toString().equals("RIGHT"))) return;
                    float speed = (float) p.args[0], dragged = (float) p.args[1];
                    float width = Math.abs(XposedHelpers.getFloatField(p.thisObject, "maxDragWidth"));
                    float fling = XposedHelpers.getFloatField(XposedHelpers.getObjectField(p.thisObject, "flingAnimationUtils"),
                            "mMinVelocityPxPerSecond");
                    boolean slowPastHalf = Math.abs(speed) < fling && Math.abs(dragged) > width * 0.5f && dragged != 0f;
                    log("swipe let go: " + Math.round(dragged) + " of " + Math.round(width) + " px at " + Math.round(speed)
                            + " px/s" + (slowPastHalf ? ", slow past half way: changes page" : ""));
                    // A small speed the way it was dragged, which Samsung takes as moving on; it also sets the side.
                    if (slowPastHalf) p.args[0] = Math.copySign(1f, dragged);
                }
            });
        } catch (Throwable t) {
            log("slow swipe fix missing: " + t);
        }
        // One UI 8 with the old View quick panel: its position, which the compose adapter never gets there.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI + ".qs.QSImpl", cl), "setQsExpansion", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (p.args.length == 0 || !(p.args[0] instanceof Float)) return;
                    if (!qsExpansionLogged) log("quick settings position from QSImpl: the old View panel runs here, at " + p.args[0]);
                    qsExpansionLogged = true;
                    qsExpansion = (Float) p.args[0];
                }
            });
        } catch (Throwable t) {
            log("old quick settings position missing: " + t);
        }
        // Optional: without it the panel falls back to the quick settings position, which runs late.
        try {
            XposedBridge.hookAllMethods(splitClass, "onPanelExpansionChanged", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    shadeFraction = XposedHelpers.getFloatField(p.args[0], "fraction");
                    Panel current = panel;
                    if (current != null) current.onShadeExpansion(shadeFraction);
                }
            });
        } catch (Throwable t) {
            log("shade position missing, animations may lag the shade: " + t);
        }

        // Every path that closes a tile detail, so going back hides the stock panel as quickly as Done does.
        XC_MethodHook detailCloses = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (p.args.length == 0 || Boolean.FALSE.equals(p.args[0])) detailClosing = true;
            }
        };
        for (String owner : new String[] {"qs.SecQSDetailController", "qs.QSImpl", "qs.QSFragmentLegacy",
                "qs.composefragment.QSFragmentCompose"}) {
            try {
                XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI + "." + owner, cl), "closeDetail", detailCloses);
            } catch (Throwable t) {
                log("detail close path missing: " + owner);
            }
        }
        try {
            XposedHelpers.findAndHookMethod(adapterClass, "setLegacyDetailVisible", boolean.class, detailCloses);
        } catch (Throwable t) {
            log("legacy detail close path missing: " + t);
        }
        // The Compose detail's Done button. Its detail flags only clear once the closing animation ends, so the
        // stock panel showed for about a second. DetailViewModel is an interface with a default method.
        String details = SUI + ".samsung.quicksetting.ui.details.";
        for (String owner : new String[] {"DetailViewModel", "screenprivacy.ScreenPrivacyDetailViewModel"}) {
            try {
                XposedBridge.hookAllMethods(XposedHelpers.findClass(details + owner, cl), "onDoneClicked", detailCloses);
            } catch (Throwable t) {
                log("detail done path missing: " + owner);
            }
        }
        // Back, by key or gesture, while the shade is open: ColorCC's menus close first, as a stock detail does.
        // Without it back closed the whole shade from a Wi-Fi or Bluetooth menu.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".back.domain.interactor.BackActionInteractor", cl, "onBackRequested",
                    new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current != null && current.handleBack()) p.setResult(true);
                }
            });
        } catch (Throwable t) {
            log("back not hooked, back closes the whole shade: " + t);
        }
        // Optional: without it the power button does nothing, and the stock panel can flash as a detail closes.
        try {
            Class<?> sceneClass = XposedHelpers.findClass(SUI + ".samsung.quicksetting.ui.panel.QuickSettingSceneViewModel", cl);
            XposedBridge.hookAllConstructors(sceneClass, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) { sceneViewModel = p.thisObject; }
            });
            XposedHelpers.findAndHookMethod(sceneClass, "setDetailVisible", boolean.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) { detailClosing = !(boolean) p.args[0]; }
            });
        } catch (Throwable t) {
            log("stock scene source missing: " + t);
        }

        // ColorCC decides where a swipe up closes: sliders and menus keep their drags, the rest closes the shade.
        // One UI 8 has no such areas: its shade leaves a drag to the view that asked not to be intercepted. Unguarded,
        // it stopped every hook after it there, the panel's own included.
        try {
            XposedHelpers.findAndHookMethod(adapterClass, "isInNonCollapsibleArea", float.class, float.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    Boolean collapsible = current == null ? null : current.collapsibleAt((float) p.args[0], (float) p.args[1]);
                    if (collapsible != null) p.setResult(!collapsible);
                }
            });
        } catch (Throwable t) {
            log("no collapsible areas on this One UI, the shade decides swipes up: " + t);
        }
        // isInCollapsibleArea stays stock: forcing it true made the shade take taps and sideways swipes on the tiles.
        // Only while Samsung's panel is parked it is false: its areas are left from when it was last laid out, and
        // with nothing there to take a swipe up, one started in them closed nothing.
        try {
            XposedHelpers.findAndHookMethod(adapterClass, "isInCollapsibleArea", float.class, float.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current != null && current.stockParked()) p.setResult(false);
                }
            });
        } catch (Throwable t) {
            log("collapsible areas not followed, a swipe up may not close from every spot: " + t);
        }

        // Samsung sets isCollapsible = !(grid can scroll || available tiles || edit mode || detail). With more tiles
        // the hidden stock grid can scroll, so a swipe up stopped closing. Only that first input is cleared.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI
                    + ".samsung.quicksetting.ui.panel.QuickSettingTileGridKt$QuickSettingTileGrid$4$1$2", cl), "emit",
                    new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current == null || !current.replacesStockGrid() || !(p.args[0] instanceof java.util.List)) return;
                    java.util.List<Object> inputs = new java.util.ArrayList<>((java.util.List<?>) p.args[0]);
                    // The shape this was read from; another build may order them differently.
                    if (inputs.size() != 4 || !(inputs.get(0) instanceof Boolean)) return;
                    inputs.set(0, Boolean.FALSE);
                    p.args[0] = inputs;
                }
            });
        } catch (Throwable t) {
            log("collapse fix missing, many tiles may block swipe up: " + t);
        }

        // Stops the shade's horizontal page slide from taking a swipe that the tile pager or a slider owns.
        XC_MethodHook slideGuard = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                Panel current = panel;
                if (current != null && current.blocksShadeSlide((MotionEvent) p.args[0])) p.setResult(false);
            }
        };
        try {
            XposedHelpers.findAndHookMethod(splitClass, "onIntercept", MotionEvent.class, slideGuard);
            XposedHelpers.findAndHookMethod(splitClass, "handleTouch", MotionEvent.class, slideGuard);
        } catch (Throwable t) {
            log("slide guard missing, tile pages may not swipe: " + t);
        }

        // One UI's blur smears what lies behind into a plain gradient; ColorOS's keeps the screen's shapes, softly.
        // Samsung takes its blur radius from this curve, for the window blur, the pop-over blur and its captured blur
        // alike, so the editor's choice here reaches all of them.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".blur.QSColorCurve", cl, "setFraction", float.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (Looper.myLooper() == Looper.getMainLooper()) blurCurve = (float) p.args[0];
                    // Off the main thread it is ColorCC's own capture, which applies the choice itself.
                    if (current == null || !current.replacesStockGrid() || Looper.myLooper() != Looper.getMainLooper()) return;
                    // The still picture is made larger here, and its radius is in its own pixels. Not on the lock screen,
                    // where the screenshot hook leaves it its own size: scaled anyway, it was blurred 2.5 times too much.
                    float share = capturing ? Logic.level(BLUR, current.blur, current.blurCustom) * stillScale(current)
                            : Logic.level(WINDOW_BLUR, current.blur, current.blurCustom) * peekClear * blurArrived;
                    float radius = XposedHelpers.getFloatField(p.thisObject, "radius");
                    XposedHelpers.setFloatField(p.thisObject, "radius", radius * share);
                    String note = (capturing ? "captured " : "window ") + radius + " made " + radius * share;
                    if ((float) p.args[0] >= 1f && !note.equals(blurNote)) {
                        blurNote = note;
                        log("shade blur " + note);
                    }
                }
            });
        } catch (Throwable t) {
            log("shade blur strength missing, the shade keeps its own: " + t);
        }
        // The shade's blurred capture of the screen, which Samsung's curve leaves grey: coloured as ColorOS's, so the
        // background shows the screen's colours and the glass has something to show.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI + ".blur.domain.interactor.SecCapturedBlurBitmapGenerator", cl),
                    "getBlurredBitmapWithEffect", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    capturing = "QUICK_PANEL".equals(String.valueOf(p.args[0]));
                    blurStartNs = System.nanoTime();
                    Panel current = panel;
                    // Off the lock screen, Samsung asks for one only where its window blur does not show.
                    if (capturing && !stillAsked && current != null && !current.locked()) {
                        stillAsked = true;
                        if (oneUi8) log("One UI 8 asked for a still picture: its window blur is not live here");
                    }
                    // ColorCC's live blur shows instead: this picture would cover it, and making it costs frames. Where
                    // Samsung's own live window blur runs, it is left to show: this still picture covered it, so a
                    // video behind the shade stood still.
                    if (capturing && current != null && (current.liveBackground() || (samsungLive() && !current.locked()))) {
                        p.setResult(null);
                    }
                }

                @Override protected void afterHookedMethod(MethodHookParam p) {
                    // Evidence for a slow first frame: the opening waits for this when it runs on the main thread.
                    if (capturing) log("shade blur made in " + (System.nanoTime() - blurStartNs) / 1_000_000 + " ms on "
                            + Thread.currentThread().getName() + (p.getResult() == null ? ", skipped" : ""));
                    if (capturing && p.getResult() != null && themeLogs > 0) {
                        themeLogs--;
                        log("after light or dark switched, Samsung's picture: " + describe(p.getResult()));
                    }
                    capturing = false;
                    Panel current = panel;
                    if (current == null || !current.replacesStockGrid() || !(p.getResult() instanceof Drawable)
                            || !"QUICK_PANEL".equals(String.valueOf(p.args[0]))) return;
                    // On the lock screen toned as the home screen's background is, which is mostly a live blur there:
                    // made more colourful and contrasty here, it was much more saturated than the same shade at home.
                    android.graphics.ColorFilter tone = !current.locked() ? Glass.SHADE_COLOURS
                            : samsungLive() ? null : current.windowBlurUsable() ? Glass.LIVE_COLOURS : Glass.SHADE_COLOURS;
                    ((Drawable) p.getResult()).setColorFilter(tone);
                    blurGenerator = p.thisObject;
                    blurType = p.args[0];
                    shadeBlur = (Drawable) p.getResult();
                    shadeBlurFresh = true;
                    // ColorCC's live picture takes its place, on whichever page the shade opened.
                    current.post(current::stillPictureCame);
                    if (!colourLogged) {
                        colourLogged = true;
                        log("shade blur coloured");
                    }
                }
            });
        } catch (Throwable t) {
            log("shade blur not coloured, it stays grey: " + t);
        }
        // Samsung's still picture of the screen, taken larger than its fifth of the screen while it makes the shade's.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass("com.samsung.android.view.SemWindowManager", cl),
                    "screenshot", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    // Off the main thread it is ColorCC's own capture, which picks its own size.
                    if (!capturing || p.args.length != 9 || Looper.myLooper() != Looper.getMainLooper()) return;
                    float scale = stillScale(panel);
                    if (scale == 1f) return;
                    p.args[4] = Math.round((int) p.args[4] * scale);
                    p.args[5] = Math.round((int) p.args[5] * scale);
                }
            });
        } catch (Throwable t) {
            log("still picture stays a fifth of the screen: " + t);
        }
        // How far the finger pulls the shade past fully open as it opens, in pixels: the panel stretches with it.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".shade.NotificationPanelViewController", cl, "setOverExpansionInternal",
                    float.class, boolean.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current != null) current.onOverExpansion((float) p.args[0], (boolean) p.args[1]);
                }
            });
        } catch (Throwable t) {
            log("opening stretch missing, the panel stretches only once open: " + t);
        }
        // The shade's close, slowed while ColorCC shows so its closing sequence can be seen. Every close, a flick, a
        // tap outside or back, goes through here, and the animator it makes has just started when it returns.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".shade.NotificationPanelViewController", cl, "flingToHeight",
                    float.class, boolean.class, float.class, float.class, boolean.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    p.setObjectExtra("running", XposedHelpers.getObjectField(p.thisObject, "mFlingAnimator"));
                    p.setObjectExtra("from", XposedHelpers.getFloatField(p.thisObject, "mExpandedFraction"));
                }

                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    Object fling = XposedHelpers.getObjectField(p.thisObject, "mFlingAnimator");
                    // An opening, or a fling already running that this call left alone, keeps its pace.
                    if ((boolean) p.args[1] || current == null || !current.showing()
                            || !(fling instanceof Animator) || fling == p.getObjectExtra("running")) return;
                    Animator close = (Animator) fling;
                    // A close from part of the way open keeps the same speed, not the same time, so it does not crawl.
                    long least = Math.round(CLOSE_MIN_MS * Math.min(1f, (float) p.getObjectExtra("from")));
                    // 1 ms is Samsung's close with the screen off.
                    if (close.getDuration() <= 1 || close.getDuration() >= least) return;
                    // Samsung's own curve is kept: it starts at the finger's speed, so a flick carries on into the close.
                    // A steady one in its place braked every flick the moment the finger let go.
                    close.setDuration(least);
                }
            });
        } catch (Throwable t) {
            log("shade close not slowed, the closing sequence plays as fast as Samsung closes: " + t);
        }
        // The notification cards in the panel's glass, when the editor says so: in place of Samsung's card drawable,
        // inside the same clip Samsung uses. Not the shelf, not while a card opens into its app, and not black opaque
        // glass in light mode, where its dark text would be lost. No glass at all draws them flat as the panel's tiles:
        // left as Samsung's, they did not match the panel in dark mode.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".statusbar.notification.row.NotificationBackgroundView", cl, "onDraw",
                    android.graphics.Canvas.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    boolean glassy = noteGlassy(v);
                    noteDraws++;
                    if (noteStateLogs > 0) {
                        // Evidence for glass that shows once and goes: each new state a card is drawn in, a few times a run.
                        String state = "glassy " + glassy + ", backdrop " + Glass.bending() + ", hardware "
                                + ((android.graphics.Canvas) p.args[0]).isHardwareAccelerated() + ", shade "
                                + (panel == null ? "?" : panel.showing() ? "panel" : "notes")
                                + ", under " + (v.getBackground() == null ? "none" : v.getBackground().getClass().getSimpleName())
                                + ", alpha " + coarse(v.getAlpha()) + ", row alpha " + (v.getParent() instanceof View ? coarse(((View) v.getParent()).getAlpha()) : "?");
                        if (!state.equals(noteState)) {
                            noteState = state;
                            noteStateLogs--;
                            log("notification card drawn: " + state);
                        }
                    }
                    // Samsung's own blurred card under it, near square and dark, drawn before this. Samsung sizes it in the
                    // drawing this replaces, so it kept an old, taller size and its sides stood out below the pill as lines;
                    // hidden by its alpha, it still showed. Taken off while the glass stands in, put back as soon as not.
                    Object saved = XposedHelpers.getAdditionalInstanceField(v, "colorccUnder");
                    if (glassy && v.getBackground() != null) {
                        XposedHelpers.setAdditionalInstanceField(v, "colorccUnder", v.getBackground());
                        v.setBackground(null);
                    } else if (!glassy && saved instanceof Drawable) {
                        XposedHelpers.removeAdditionalInstanceField(v, "colorccUnder");
                        if (v.getBackground() == null) v.setBackground((Drawable) saved);
                    }
                    if (!glassy) return;
                    // A card has two of these: its background and an effect layer over it, which keeps the open card's
                    // height when the card is closed. In glass too, its straight sides showed past the pill's rounded
                    // corners as lines. Only the background is glass; the other draws nothing.
                    boolean main = true;
                    try {
                        main = XposedHelpers.getObjectField(v.getParent(), "mBackgroundNormal") == v;
                    } catch (Throwable ignored) {
                        // Not in a notification row: drawn as it is.
                    }
                    if (!main) {
                        p.setResult(null);
                        return;
                    }
                    int top = Math.max(0, XposedHelpers.getIntField(v, "mClipTopAmount"));
                    int bottom = Math.max(0, XposedHelpers.getIntField(v, "mClipBottomAmount"));
                    int height = (int) XposedHelpers.callMethod(v, "getActualHeight");
                    int width = XposedHelpers.getIntField(v, "mActualWidth");
                    if (width <= -1) width = v.getWidth();
                    // A pill as the panel's cards are, up to the media card's rounding: Samsung rounds its cards in its own
                    // drawable, and its corner field read 0, which drew squares.
                    String key = Glass.dark ? "colorccGlassDark" : "colorccGlassLight";
                    Object kept = XposedHelpers.getAdditionalInstanceField(v, key);
                    Glass glass = kept instanceof Glass ? (Glass) kept : noteGlass();
                    if (glass != kept) XposedHelpers.setAdditionalInstanceField(v, key, glass);
                    // Its rim bends what is behind it, as the panel's glass does: it is drawn for this view.
                    glass.setCallback(v);
                    p.setResult(null);
                    if (top + bottom >= height) return;
                    noteGlassDraws++;
                    android.graphics.Canvas c = (android.graphics.Canvas) p.args[0];
                    int save = c.save();
                    c.clipRect(0, top, v.getWidth(), height - bottom);
                    int left = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? v.getWidth() - width : 0;
                    glass.setBounds(left, 0, left + width, height);
                    glass.draw(c);
                    c.restoreToCount(save);
                    // Nothing behind it to show, as a heads-up over the home screen, where no pull captured one: it was
                    // plain, near invisible. One capture asked for, at most once a second.
                    long now = android.os.SystemClock.uptimeMillis();
                    Panel current = panel;
                    if (Glass.look != Glass.PLAIN && !Glass.bending() && current != null && now - backdropAskedAt > 1000) {
                        backdropAskedAt = now;
                        current.post(current::notesWantBackdrop);
                    }
                }
            });
        } catch (Throwable t) {
            log("notification glass not hooked, Samsung's cards stay: " + t);
        }
        // Samsung sets its blurred card back as the background while a card is swiped away, and that frame drew it
        // before the glass: the glass flickered (log: "under BackgroundBlurDrawable" and "under none" in turn). Kept
        // aside at once instead, for when the glass goes.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".statusbar.notification.row.NotificationBackgroundView", cl, "setBackground",
                    Drawable.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    if (p.args[0] == null || p.args[0] instanceof Glass || !noteGlassy(v)) return;
                    // Turned off as View.setBackground turns off one it replaces: a blur drawable counts in the window's
                    // blur regions while visible, attached or not. Kept aside still on, each one Samsung made stayed in
                    // every frame sent to SurfaceFlinger; with hundreds of notifications that grew into lag, then the
                    // shade's transaction failed and SystemUI died (tester, One UI 8.5, 8 times: "acquireNextBufferLocked
                    // failed to apply transaction"). Put back as the background, View turns it on again.
                    ((Drawable) p.args[0]).setVisible(false, false);
                    XposedHelpers.setAdditionalInstanceField(v, "colorccUnder", p.args[0]);
                    p.args[0] = null;
                }
            });
        } catch (Throwable t) {
            log("notification card background not followed, the glass may flicker: " + t);
        }
        // The notifications' footer buttons in glass when the editor says so; after Samsung colours them, which sets
        // their background again.
        try {
            XC_MethodHook glaze = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    footer = new java.lang.ref.WeakReference<>(p.thisObject);
                    glazeButtons(p.thisObject);
                }
            };
            Class<?> footerClass = XposedHelpers.findClass(SUI + ".statusbar.notification.footer.ui.view.FooterView", cl);
            for (String method : new String[] {"onFinishInflate", "updateColors$1", "onConfigurationChanged"}) {
                XposedBridge.hookAllMethods(footerClass, method, glaze);
            }
        } catch (Throwable t) {
            log("footer glass not hooked: " + t);
        }
        // The pencil and gear stand above the panel's own top where they trade places with the status row: the panel
        // takes taps there on its buttons. At the shade window's root, before any intercept: from the shade container
        // they did nothing on One UI 9.5 (tester), something above it taking them.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".shade.NotificationShadeWindowView", cl, "dispatchTouchEvent",
                    MotionEvent.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    TouchLight.shadeTouch((MotionEvent) p.args[0], current);
                    if (current != null && current.headerTouch((MotionEvent) p.args[0])) p.setResult(true);
                }
            });
        } catch (Throwable t) {
            log("buttons above the panel not reachable: " + t);
        }
        // One UI's own Notification settings and Clear buttons, in the notification shelf: these are the ones shown.
        // Samsung sets their background as it updates them, for button shapes among others.
        try {
            XC_MethodHook glaze = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    shelfButtons = new java.lang.ref.WeakReference<>(p.thisObject);
                    glazeButtons(p.thisObject);
                }
            };
            Class<?> managerClass = XposedHelpers.findClass(SUI + ".statusbar.NotificationShelfManager", cl);
            int hooked = 0;
            for (String method : new String[] {"updateAccessibility", "updateResources", "updateShelfTextArea", "updateClearButton"}) {
                hooked += XposedBridge.hookAllMethods(managerClass, method, glaze).size();
            }
            if (hooked == 0) log("shelf buttons not found, Samsung's stay");
        } catch (Throwable t) {
            log("shelf button glass not hooked, Samsung's buttons stay: " + t);
        }
        // Samsung's dim over its live blur, kept with the blur as it comes in: see dimWindow.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI + ".blur.ui.viewbinder.SecPanelWindowBlurBinder", cl),
                    "setFraction", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (current == null || !current.replacesStockGrid() || !(p.args[0] instanceof Float)) return;
                    windowFraction = (float) p.args[0];
                    dimWindow(p.thisObject);
                }
            });
        } catch (Throwable t) {
            log("live blur dim not followed, it may show before the blur: " + t);
        }
        // Samsung's live window blur, remembered so a new blur choice in the editor can be shown at once.
        try {
            XposedBridge.hookAllMethods(XposedHelpers.findClass(SUI + ".blur.ui.viewbinder.SecPanelWindowBlurBinder", cl),
                    "doBlur", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    boolean first = windowBinder == null;
                    windowBinder = p.thisObject;
                    windowType = p.args[0];
                    Panel current = panel;
                    if (first && current != null) current.rememberSamsungLive();
                }
            });
        } catch (Throwable t) {
            log("live blur not followed, a new blur choice shows on the next pull: " + t);
        }
        // Evidence for the blur setting: the radius Samsung really gave the shade window, and whether it blocked it.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".blur.domain.interactor.SecPanelWindowBlurInteractor", cl,
                    "getSemBlurInfoBuilder", int.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    int radius = (int) p.args[0];
                    if (radius > blurPeak) {
                        blurPeak = radius;
                    } else if (radius == 0 && blurPeak > 0) {
                        Object blocked = XposedHelpers.callMethod(XposedHelpers.getObjectField(p.thisObject, "shouldBlockWindowBlur"), "getValue");
                        log("window blur peaked at " + blurPeak + ", blocked " + blocked);
                        blurPeak = 0;
                    }
                }

                // One UI 8 in light mode lifts its blur toward white (colour curve up to 206 of 255): the panel's white
                // glass and icons were lost on a white screen. Dimmed as ColorCC's own live blur is. shortcut: One UI 8
                // only, the one report; drop the oneUi8 check if 8.5/9 light mode shows the same.
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Panel current = panel;
                    if (!oneUi8 || lightDimBroken || Glass.dark || current == null || !current.replacesStockGrid() || p.getResult() == null) return;
                    int dim = Math.round((Panel.LIVE_DIM >>> 24) * Logic.clamp(windowFraction) * blurArrived * peekClear) << 24;
                    try {
                        XposedHelpers.callMethod(p.getResult(), "setBackgroundColor", dim);
                        if (!lightDimLogged && dim != 0) {
                            lightDimLogged = true;
                            log("light mode: Samsung's shade blur dimmed for the panel, " + Integer.toHexString(dim));
                        }
                    } catch (Throwable t) {
                        lightDimBroken = true;
                        log("light mode dim not set, the panel stays light there: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            log("window blur not logged: " + t);
        }
        // AOSP's shade blur, which this build may use instead of Samsung's own: the same light option, and evidence.
        try {
            XposedHelpers.findAndHookMethod(SUI + ".statusbar.NotificationShadeDepthController", cl, "computeBlurAndZoomOut",
                    new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Object pair = p.getResult();
                    int radius = (Integer) XposedHelpers.getObjectField(pair, "first");
                    if (radius > depthPeak) {
                        depthPeak = radius;
                    } else if (radius == 0 && depthPeak > 0) {
                        log("depth blur peaked at " + depthPeak);
                        depthPeak = 0;
                    }
                    Panel current = panel;
                    if (radius == 0 || current == null || !current.replacesStockGrid() || current.blur != 0) return;
                    p.setResult(XposedHelpers.newInstance(pair.getClass(), Math.round(radius * LIGHT_DEPTH),
                            XposedHelpers.getObjectField(pair, "second")));
                }
            });
        } catch (Throwable t) {
            log("depth blur not hooked: " + t);
        }

        // Parent of both the Compose panel and the legacy panel, so it works whichever one is live.
        XposedHelpers.findAndHookMethod(containerClass, "onFinishInflate", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                // Inside the quick panel page, so it rides Samsung's page switch as FluidMotion's pieces do, and
                // Samsung's page sees the swipes that switch pages. On the shade panel the swipe left broke.
                place((ViewGroup) p.thisObject);
            }
        });
        try { NotifCards.install(cl); } catch (Throwable t) { log("NotifCards not installed: " + t); }
        try { dev.colorcc.feedback.NotifSwipeHaptics.install(cl); } catch (Throwable t) { log("NotifSwipeHaptics not installed: " + t); }
        log("hooks installed");
    }

    private static void place(ViewGroup container) {
        Panel before = panel;
        // Evidence for two panels on screen at once (tiles of two pagers over each other): the last one never left.
        if (before != null && before.isAttachedToWindow()) {
            log("panel made while the last one is still on screen, "
                    + (before.getParent() == container ? "in the same container" : "in another container"));
        }
        try {
            Panel created = new Panel(container.getContext(), container);
            container.addView(created, new FrameLayout.LayoutParams(-1, -1));
            panel = created;
            // Samsung inflated its quick panel again (a theme or light/dark switch): the old panel's threads end.
            if (before != null) before.retire();
        } catch (Throwable t) {
            panel = null;
            log("panel not created, stock panel stays: " + t);
        }
    }

    /** A new panel in the old one's place, sized for the screen it is on now. */
    static void remake(Panel old) {
        if (panel != old || !(old.getParent() instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) old.getParent();
        // Detached, it gives back the stock panel and lets go of what it listened to.
        container.removeView(old);
        // place() retires the old one.
        place(container);
        log("panel made again for a new screen size");
    }

    static boolean splitEnabled() {
        Object helper = splitHelper;
        return helper != null && (boolean) XposedHelpers.callStaticMethod(helper.getClass(), "isEnabled");
    }

    /** How far the shade itself is open, which is what the background follows. */
    static float shadeFraction(float fallback) {
        float value = shadeFraction;
        return value >= 0f ? Logic.clamp(value) : fallback;
    }

    /** True while the shade is between its notifications and controls pages. */
    static boolean isSliding() {
        Object helper = splitHelper;
        if (helper == null) return false;
        try {
            return stateField(helper, "currentState") == 2;
        } catch (Throwable t) {
            return false;
        }
    }

    private static final java.util.Map<String, java.lang.reflect.Field> STATE_FIELDS = new java.util.HashMap<>();

    // Read every frame, so each field is looked up once.
    private static java.lang.reflect.Field splitFieldOf(Object helper, String name) {
        java.lang.reflect.Field f = STATE_FIELDS.get(name);
        if (f == null) {
            f = XposedHelpers.findField(helper.getClass(), name);
            STATE_FIELDS.put(name, f);
        }
        return f;
    }

    private static int stateField(Object helper, String name) throws IllegalAccessException {
        return splitFieldOf(helper, name).getInt(helper);
    }

    /**
     * The page a sideways drag would land on if let go now, as Samsung's own getSplitTouchingState decides it: the
     * other page only past half way. stateToChange is the other page from the first pixel, and following it slid the
     * whole panel in over the notifications on the slightest sideways touch. -1 when it cannot be read.
     */
    static int splitHeading() {
        return splitHeading(0.5f);
    }

    /** The same from a share of the way: the side slide starts sooner than the page is decided. */
    static int splitHeading(float at) {
        Object helper = splitHelper;
        if (helper == null) return -1;
        try {
            float dragged = splitFieldOf(helper, "draggedFraction").getFloat(helper);
            return stateField(helper, dragged >= at ? "stateToChange" : "stateOnDown");
        } catch (Throwable t) {
            return -1;
        }
    }

    /**
     * During a swipe down between the pages, how far it has got toward the controls, 0 to 1; -1 otherwise. From the
     * notifications it is the drag itself, back up from the controls what is left of it.
     */
    static float downToControls() {
        Object helper = splitHelper;
        if (helper == null || !isSliding() || !slidingDown()) return -1f;
        try {
            float dragged = Logic.clamp(splitFieldOf(helper, "draggedFraction").getFloat(helper));
            if (stateField(helper, "stateToChange") == 0) return dragged;
            if (stateField(helper, "stateOnDown") == 0) return 1f - dragged;
        } catch (Throwable t) {
            // Not known: the page decides, as before.
        }
        return -1f;
    }

    static boolean isControlsPageState() {
        Object helper = splitHelper;
        if (helper == null) return false;
        boolean qsState = (boolean) XposedHelpers.callMethod(helper, "isQSState");
        try {
            return Logic.controlsPage(stateField(helper, "currentState"), splitHeading(), qsState);
        } catch (Throwable t) {
            // These fields are not in every One UI build. Without them the panel only reacts when a slide ends.
            return qsState;
        }
    }

    /** An int field of the shade's split helper, or -1 when it cannot be read. */
    static int splitField(String name) {
        Object helper = splitHelper;
        if (helper == null) return -1;
        try {
            return stateField(helper, name);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** True when the shade's slide is a pull down, not a sideways page change. */
    static boolean slidingDown() {
        return "DOWN".equals(slideDirection());
    }

    /** The shade slide's direction as Samsung names it (LEFT, RIGHT, DOWN…), or null when it cannot be read. */
    static String slideDirection() {
        Object helper = splitHelper;
        if (helper == null) return null;
        try {
            Object handler = XposedHelpers.getObjectField(helper, "panelSlideEventHandler");
            Object direction = handler == null ? null : XposedHelpers.getObjectField(handler, "direction");
            return direction == null ? null : direction.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** True when the notifications page sits right of the controls page instead of left. */
    static boolean isReversed() {
        Object helper = splitHelper;
        if (helper == null) return false;
        try {
            return (boolean) XposedHelpers.callMethod(helper, "isReversed");
        } catch (Throwable t) {
            return false;
        }
    }

    /** This SystemUI is One UI 8's, whose quick panel sits in more pieces in its container; see Panel.onAttachedToWindow. */
    static volatile boolean oneUi8;

    static boolean controlsCoverNotifications() {
        Panel current = panel;
        return current != null && current.coversNotifications();
    }

    static int notificationClipTop(View view) {
        Panel current = panel;
        return current == null ? 0 : current.notificationClipTop(view);
    }

    static boolean canStretchNotifications() {
        Panel current = panel;
        return current != null && current.canStretchNotifications();
    }

    static Object sceneViewModel() {
        return sceneViewModel;
    }

    private static boolean isOurs(Throwable t) {
        StringWriter out = new StringWriter();
        t.printStackTrace(new PrintWriter(out));
        return out.toString().contains("dev.colorcc.");
    }

    private static int readCrashes() {
        try {
            return Integer.parseInt(new String(Files.readAllBytes(CRASHES.toPath()), StandardCharsets.UTF_8).trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void writeCrashes(int count) {
        try {
            CRASHES.getParentFile().mkdirs();
            Files.write(CRASHES.toPath(), String.valueOf(count).getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            log("crash count not saved: " + t);
        }
    }

    /** Called after a long stable run, so rare crashes never add up to a false disable. */
    static void clearCrashes() {
        CRASHES.delete();
    }

    static void log(String message) {
        android.util.Log.i("LuminaQS", message);
        XposedBridge.log(TAG + message);
    }
}
