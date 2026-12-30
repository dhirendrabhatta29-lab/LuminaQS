package dev.colorcc;

import android.animation.ArgbEvaluator;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import dev.colorcc.compat.XposedHelpers;
import dev.colorcc.unified.FluidMotion;

/**
 * The ColorOS-style control center. It exists only on the controls page and only takes touches
 * when fully open. Every element is its own spring-driven body chasing the shade's position, so the
 * motion follows the finger and overshoots on release. Tiles are Samsung's real QSTile objects, and
 * tile details, editing, landscape and large screens stay on the stock UI.
 */
final class Panel extends FrameLayout {
    private static final int TILES_PER_ROW = 4;
    private static final int GLASS_IDLE = 0x1AFFFFFF;
    // ColorOS keeps an "on" card as dark as an off one: the white disc inside it carries the state.
    private static final int GLASS_CARD_ON = 0x22FFFFFF;
    private static final int GLASS_DISC_ON = 0xFAFFFFFF;
    /**
     * A menu's glass: a little denser than the panel's, to stay readable, but clear enough to show what lies behind,
     * as ColorOS's. At 0x40 it was a milky grey slab.
     */
    private static final int SHEET_GLASS = 0x1FFFFFFF;
    /** Readable blue on dark glass, for the connected device in a tile menu. */
    private static final int ACTIVE_BLUE_LIGHT = 0xFF5B9BFF;
    private static final int LIST_ROW = 50;
    /** A tile's menu card, as ColorOS's: one height whatever it lists. */
    private static final int MENU_HEIGHT = 380;
    /** What a menu grown by a long list leaves free of the screen's height, above and below it together. */
    private static final int MENU_ROOM = 96;
    private static final int ACTIVE_BLUE = 0xFF1565E8;
    private static final int ACTIVE_RED = 0xFFE5332A;
    /** The ringer modes that are not chosen are dimmed, as on ColorOS, so the chosen one stands out. */
    private static final int RINGER_IDLE = 0xA6FFFFFF;
    private static final int STATE_ACTIVE = 2;
    private static final int STATE_UNAVAILABLE = 0;
    private static final int RINGER_NORMAL = 2;
    private static final int RINGER_VIBRATE = 1;
    private static final int RINGER_SILENT = 0;
    private static final float TOGGLE_KICK = 7f;
    /** How far a disc's "on" flood has spread when it covers the glyph in its middle. */
    private static final float ICON_COVERED = 0.15f;
    private static final float TAP_DEPTH = 0.6f;
    /** How much faster a menu or the player closes than it opens, along the same curve. */
    private static final float CLOSE_PACE = 1.4f;
    /** How far a held tile or card sinks: 14% was a deep, wobbly dip. */
    private static final float PRESS_DEPTH = 0.08f;
    private static final float FULLY_OPEN = 0.99f;
    /** Lets a stock detail screen finish covering the stock panel before any of it is shown. */
    private static final long STOCK_SCREEN_DELAY_MS = 180;
    /** How long to wait for a stock screen that was asked for, before going back to the panel. */
    private static final long STOCK_SCREEN_TIMEOUT_MS = 1000;
    /** A close signal this soon after a detail opened is Samsung resetting it, not the user leaving. */
    private static final long STOCK_CLOSE_GRACE_MS = 300;
    private static final long PAGE_SETTLE_MS = 40;
    // Layout, in design units measured from a ColorOS screenshot.
    private static final int RADIUS = 26;
    /**
     * The screen's side margin. At 34 of 360 units the panel sat in a box with empty bands on both sides; at 24 of
     * 340 the cards and tiles keep their proportions, fill more of the width and are 6% bigger. Bigger still, three
     * rows of tiles under four of cards ran under the gesture bar.
     */
    private static final int MARGIN = 24;
    private static final int GAP = 14;
    /** From the top of the screen to the buttons' row: at 80 a wide empty band lay between it and the status bar. */
    private static final int HEADER_TOP = 64;
    private static final int HEADER_TOP_LANDSCAPE = 12;
    /**
     * The phone screen's shorter side in design units, the width of one column with its margins. In landscape the
     * panel is two panes of this width, controls on the left and tiles on the right.
     */
    private static final int PANE_WIDTH = 340;
    /** A design unit on a large screen, in dp: about what it is on a phone. */
    private static final float LARGE_UNIT_DP = 1.1f;
    /** Between the editor's two panes when they show side by side. */
    private static final int PANE_GAP = 24;
    /** The editor's top bar and tabs with their margins, which go up out of the way as the lists scroll down. */
    private static final int HEADER_ROOM = 94;
    /** About how long the editor takes to move in, after which the panel under it stands still. */
    private static final long EDITOR_SETTLE_MS = 320;
    /** One row of the cards' grid: a card's height. Media and the sliders take two rows and the gap between. 55, as ColorOS's
     * proportions, made the cards look too boxy to the user (0.99.98): kept at 63. */
    private static final int ROW_HEIGHT = 63;
    /** A disc, a two-line name and room under it. At 93 two-line names touched the disc below. */
    private static final int TILE_ROW_HEIGHT = 98;
    /** A row of tiles with their names hidden: the disc and a little room under it. */
    private static final int TILE_ROW_BARE = 74;
    /** The editor's choice to show the names under the tiles. */
    private boolean tileNames = true;

    /** How tall a row of the panel's tiles is, with or without their names. */
    private int tileRow() {
        return tileNames ? TILE_ROW_HEIGHT : TILE_ROW_BARE;
    }
    private static final int TILE_DISC = 63;
    private static final float SLIDER_ICON = 26f;
    /** 5% up from 26 (user: slightly bigger). */
    private static final float TILE_ICON = 27.3f;
    /**
     * Puts the tile discs on the cards' columns: each page cell is then a card column and its gap wide, the first disc
     * flush with the cards' left edge and the last with their right. At 27 they sat 7 units in on each side and closer
     * together, and looked smaller than the round tiles above (user).
     */
    private static final int PAGE_PADDING = MARGIN - GAP / 2;
    /** A row of the editor's small copy of the cards' grid, and the gap between its items. */
    private static final int EDIT_ROW = ROW_HEIGHT;
    private static final int EDIT_GAP = GAP;
    /** The − on what can be removed in the editor: grey, as ColorOS's. */
    private static final int BADGE_REMOVE = 0xF0505058;
    /** How far the control centre blurs behind a menu or the large player, in design units. */
    private static final int BACKDROP_BLUR = 24;
    /** View tag holding a view's springs; any key above the framework's own ids is allowed. */
    private static final int SPRINGS = 0x7e000001;
    /** The furthest a pull past fully open can move the panel, in design units: room to give, as iOS's does. */
    private static final int PULL_LIMIT = 140;
    /** How far a held tile or slider swells before its menu grows out of it, as a press depth, and for how long. */
    private static final float SWELL = -1.1f;
    private static final long SWELL_MS = 90;
    /** How long to hold an editor item before it lifts to be dragged: quicker than a system long press. */
    private static final long HOLD_MS = 280;
    /** The square media card is the one surface that is not a pill or a circle on ColorOS, just very round. */
    private static final int MEDIA_RADIUS = 34;
    /**
     * The large player's width, of the column's 292: at 260 testers found it big, and 236 with the square cover of
     * 0.99.114 the user found a little small.
     */
    private static final int PLAYER_WIDTH = 250;
    /** The player's artwork pane: inset this far in the glass, with corners this round. */
    private static final int COVER_INSET = 14;
    /** The big player's artwork, in design units: square and whole, as in ColorOS's player (user's picture). */
    private static final int COVER_HEIGHT = PLAYER_WIDTH - 2 * COVER_INSET;
    private static final int COVER_RADIUS = 24;
    /** How strongly the artwork colours show through the media glass, at the bottom edge where they are strongest. */
    private static final int MEDIA_TINT_ALPHA = 0xF0;
    /** The large player's tint, as a share of that: light enough that its glass shows the background everywhere. */
    private static final float PLAYER_TINT = 0.22f;
    /** Where the tint ramps up, top to bottom, read off a ColorOS media card: clear at the top, most at the bottom. */
    private static final float[] MEDIA_TINT_STOPS = {0f, 0.35f, 0.8f, 1f};
    /** How much lighter the bottom edge is than the colour, like light caught in the edge of the glass. */
    private static final float MEDIA_EDGE_LIGHT = 0.3f;
    /** Gap between the ringer thumb and the pill edge, the same on every side. */
    private static final int RINGER_INSET = 9;
    private static final long STABLE_RUN_MS = 5 * 60 * 1000;
    private static final long PREBUILD_DELAY_MS = 4000;

    private final ViewGroup container;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** One design unit, 1/PANE_WIDTH of the short screen side, so display zoom cannot change the proportions. */
    private final float density;
    /** A phone that folds open, whose large inner screen ColorCC serves; a tablet's it leaves to Samsung. */
    private final boolean foldable;
    private final int touchSlop;
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private final Motion motion = new Motion(this::die);
    private final Motion.Value stockValue;
    /** Each owner's flows by field, and each flow class's getValue: read every frame, so looked up once. */
    private final Map<Object, Map<String, Object>> flows = new java.util.IdentityHashMap<>();
    private final Map<Class<?>, Method> flowGetters = new HashMap<>();
    /** A field this build does not have, as One UI 8's adapter lacks most of 8.5's: read as no value. */
    private static final Object NO_FLOW = new Object();
    private int lastLogKey = -1;
    /**
     * ColorCC's own motion: every card, slider and tile moves on its own spring, following the shade. Each starts as the
     * shade passes its share of the way, the lower the later (STAGGER_START, STAGGER_STEP, STAGGER_SPAN), and comes down
     * from above, the lower the further, curving in from toward the middle. Fast, it stretches along its fall; past
     * its place it squashes and swings back. A slow pull pours them in under the finger, a flick throws them and they
     * bounce; closing, they go back up the same way, the lowest first, with no bounce.
     * Each is drawn into its own layer only while it moves, so a frame puts small pictures on screen rather than
     * drawing every glass surface again; as they start one after another, so are the layers made.
     */
    private static final float STAGGER_START = 0.06f, STAGGER_STEP = 0.045f, STAGGER_SPAN = 0.42f;
    /** How far above its place an element starts, in design units: the header, the top row, and more for each row. */
    private static final float DROP_HEADER = 16f, DROP_TOP = 36f, DROP_STEP = 12f;
    /** Its size away, and how far toward the middle it starts, in design units. */
    private static final float AWAY_SIZE = 0.84f, ARC = 22f;
    /**
     * Its spring in: about a quarter second a swing, a little slower each row down, and past its place by about a
     * twelfth of its way, 9 to 24 pixels down the panel, and back. Out: quicker, with no bounce.
     */
    private static final float IN_S = 0.24f, IN_STEP_S = 0.012f, IN_BOUNCE = 0.38f;
    private static final float[] OUT = Logic.Spring.of(0.12f, 0f);
    /**
     * Closing, the lowest row leaves as soon as the shade starts to close and each row above a little later, every one
     * gone by the time the shade is under half open. Leaving on the opening's shares, the top rows waited until the
     * shade was half closed and then trailed after it, and the close felt slow.
     */
    private static final float CLOSE_SPAN = 0.32f, CLOSE_STEP = 0.035f;
    private int lastRow;
    /** On the swipe the panel stretches by up to this share of its width, its back edge trailing its front. */
    // Up to 5% wider while it slides: at 20% every round tile was drawn as an oval mid-swipe, which read as distortion.
    private static final float MAX_SMEAR = 0.05f;
    private boolean sheetLayered;
    /** Where the panel is held on screen, before the swipe's own moves. */
    private float heldX, heldTop;
    private final Column column;
    private final LinearLayout side;
    private final LinearLayout content;
    private boolean twoPane;
    private int headerPadding;
    private final List<View> stock = new ArrayList<>();
    private final List<View> touchControls = new ArrayList<>();
    private final List<Bound> bound = new ArrayList<>();
    private final List<Body> staticBodies = new ArrayList<>();
    private final List<Body> tileBodies = new ArrayList<>();
    private List<Object> currentTiles = new ArrayList<>();

    private final AudioManager audio;
    private final DisplayManager display;
    /** The screen's brightness range, read with each opening, off the main thread. */
    private volatile float brightMin = 0f;
    private volatile float brightMax = 1f;

    /**
     * The screen's brightness while the shade is open, as Samsung's own bar follows it. Read only on opening, the
     * slider stayed where it was when auto brightness, turned on in the menu, moved the screen.
     */
    private final DisplayManager.DisplayListener brightnessWatch = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}

        @Override public void onDisplayRemoved(int id) {}

        @Override public void onDisplayChanged(int id) {
            // A drag writes the brightness itself, on every move.
            if (id != android.view.Display.DEFAULT_DISPLAY || !open || brightness.isPressed() || sheet.level.isPressed()) return;
            guard(() -> {
                float v = Logic.toSlider((float) XposedHelpers.callMethod(display, "getBrightness", id), brightMin, brightMax);
                brightness.setValue(v);
                sheet.showBrightness(v);
            });
        }
    };

    /** The display event for a brightness change, by name; One UI 9's SystemUI asks for it as 32. */
    private static long brightnessEvents() {
        try {
            return XposedHelpers.getStaticLongField(DisplayManager.class, "EVENT_FLAG_DISPLAY_BRIGHTNESS");
        } catch (Throwable t) {
            return 32L;
        }
    }
    private final KeyguardManager keyguard;
    private final MediaSessionManager mediaSessions;

    private final LinearLayout headerRow;
    /** Samsung's carrier and status icons row, and its carrier part, which marks the row's height. */
    private View statusRow;
    private View statusCarrier;
    private boolean statusSearched;
    private float shownStatusShift;
    private final Card bluetoothCard;
    private final Card wifiCard;
    private final Card simCard;
    private final RingerPill ringer;
    private final Slider brightness;
    private final Slider volume;
    private final MediaCard media;
    private final FrameLayout brightnessHost;
    private final FrameLayout volumeHost;
    private final Pager pager;
    private final Dots dots;
    private final Blocks blocks;
    private String layout = Logic.COMPONENTS;
    /** The tile pages' place in the cards' grid, and where the tiles come in the opening's order. */
    private final FrameLayout tilesHost;
    private int tileBase = 11;
    /** Tiles the user put one by one among the cards, by spec, at their column and row, and their views there. */
    private final Map<String, int[]> pins = new java.util.LinkedHashMap<>();
    private final Map<String, View> pinViews = new HashMap<>();
    /** Where each card and slider in the layout sits, as Logic.spots reads it; null until the editor saves one. */
    private String places;
    /** Tile icons that changed while the panel was opening, drawn once it stands still. */
    private final List<Disc> lateIcons = new ArrayList<>();
    /** How far each overlay has come in, for the blur behind them, which follows the further one. */
    private float sheetBack;
    private float playerBack;
    private int shownBlur;
    private final Disc gear;
    private final Disc pencil;

    private MediaController controller;
    private boolean settleWorkPending;
    private boolean systemWatched;
    private int gridRowCount = 3;
    /** The rows a page could hold when the tiles were last laid out; gridRowCount is only as many as they fill. */
    private int pageRows;
    /** Rows of tiles on a page, from the editor: 2 to 4. */
    private int tileRows = 3;
    /**
     * The "on" colour of the tiles, cards, switches and sliders' icons: ColorOS's colour per tile, the system's accent
     * for all, or one the user picks for all. The picked one is kept apart, so it comes back when chosen again.
     */
    private static final int ICONS_COLOROS = 0, ICONS_SYSTEM = 1, ICONS_CUSTOM = 2;
    private int iconMode = ICONS_COLOROS;
    private int customColour = ACTIVE_BLUE;

    /** The "on" colour for what ColorOS colours this way: the system's or the picked colour where one of those is chosen. */
    private int theme(int colorOs) {
        return iconMode == ICONS_SYSTEM ? getContext().getColor(android.R.color.system_accent1_600)
                : iconMode == ICONS_CUSTOM ? customColour : colorOs;
    }
    private boolean open;
    private boolean dead;
    private boolean override;
    private boolean sawStockScreen;
    private boolean interactive;
    private boolean stockHidden;
    private int swipeOwner = Logic.OWNER_SHADE;
    private float swipeDownX;
    private float swipeDownY;
    private boolean closing;
    /** 1 while closing: the panel then follows the shade up instead of holding still. */
    private final Motion.Value closeRide;
    /** A pull down on the open panel, in pixels: it gives a little, stretching lower elements more, and springs back. */
    private final Motion.Value pull;
    /** The gesture may still turn into a pull, until it has moved far enough to tell its direction. */
    private boolean pullArmed;
    private boolean pulling;
    /** The swipe began with the panel closed, so it may pull on once the panel is fully open. */
    private boolean pullOnOpen;
    /** The shade itself reports the finger pulling past fully open, so that drives the give instead. */
    private boolean overPulling;
    /** How fast the finger moves the pull, in pixels a second, and when it last did: let go, it carries on from it. */
    private float pullSpeed;
    private long pullAt;
    /** Where the finger was when the pull started, on screen. */
    private float pullFromY;
    /** How far the cards and tiles can scroll, in pixels: above 0 when the user made them taller than the screen. */
    private int scrollMax;
    /** How far they are scrolled; a fling glides on it. */
    private final Motion.Value scroller;
    private boolean scrolling;
    private float scrollFromY;
    private float scrollStart;
    /** The finger's speed down the screen, in pixels a second, and its last sample, for a fling. */
    private float scrollSpeed;
    private float scrollLastY;
    private long scrollLastAt;
    /** A fling slows as this spring settles: about 170 ms to lose two thirds of its speed. */
    private static final float[] SCROLL_GLIDE = {36f, 1f};
    /** How far past the bottom the cards may reach, in design units, before they scroll at all. */
    private static final int SCROLL_SLACK = 40;
    /** Kept clear at the screen's foot for the gesture bar, in design units. */
    private static final int GESTURE_ROOM = 22;
    /** How long a pull waits for its own still picture before the last one shows instead. */
    private static final long STALE_PICTURE_MS = 400;
    /**
     * How far below the header scrolled cards and tiles fade out, in design units. At 40, less than a tile's height,
     * a tile going under the header looked cut off at a line rather than fading away.
     */
    private static final int SCROLL_FADE = 64;
    /** Quick and with no bounce, so the screen shows as soon as the finger moves and the panel returns as it lifts. */
    private static final float[] PEEK = {320f, 1f};
    /** VPN networks up right now, to show the VPN pill as the stock panel shows its VPN note. */
    private final Map<android.net.Network, String> vpnNetworks = new HashMap<>();
    private android.net.ConnectivityManager.NetworkCallback vpnWatch;
    private final TextView vpn;
    /** The live background's blur per choice, light, normal and strong, in design units. */
    private static final float[] LIVE_BLUR = {27, 46, 80};
    /** Black laid over the live background, as Samsung's still picture was dimmed. */
    static final int LIVE_DIM = 0x66000000;
    /** Whether this pull's background is ColorCC's live blur, its radius now, and whether the phone refused it. */
    private boolean liveOn;
    private int liveRadius;
    private int liveDim;
    /** 1 while the brightness slider is dragged: the rest of the panel and the background fade away. */
    private final Motion.Value peek;
    /**
     * How far this pull's live blur has come in, 0 to 1. It follows the shade, which a flick opens in a few frames: the
     * blur was whole at once while the cards were still falling in, which looked like a lag. It comes in over the time
     * the cards take instead, however fast the shade opened; a slow pull is slower than this and is not held back.
     */
    private final Motion.Value blurArrive;
    private static final float[] BLUR_ARRIVE = Logic.Spring.of(0.26f, 0f);
    /** Where the slider was as the drag began, -1 between drags. */
    private float peekFrom = -1f;
    private boolean liveBroken;
    private int liveFailures;
    private long pullStartedAt;
    private boolean pullLogged;
    private int pullsLogged;
    private float lastExpansion;
    /** The phone's tilt, from gravity, for the light on the glass, and when the glass was last drawn for it. */
    private final float[] gravity = new float[3];
    private boolean gravityRead;
    private long tiltDrawnAt;
    private final android.hardware.SensorEventListener tilt = new android.hardware.SensorEventListener() {
        @Override public void onSensorChanged(android.hardware.SensorEvent e) { guard(() -> onTilt(e.values)); }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int accuracy) {}
    };
    /** How much quicker the current opening plays, from how fast the shade opened. */
    private float openPace = 1f;
    /** How much quicker the current closing plays, from how fast the shade closes. */
    private float closePace = 1f;
    private float lastFraction;
    private long lastFractionAt;
    /** The editor's blur choice, read by the shade's blur hook: 0 light, 1 ColorOS's strength, 2 strong, 3 custom. */
    volatile int blur = 1;
    static final int BLUR_CUSTOM = 3;
    /** Custom blur, as a share of ColorOS's strength: none up to this. */
    static final float BLUR_CUSTOM_MAX = 2.5f;
    volatile float blurCustom = 1f;
    /** The furthest the shade got in the current direction, opening or closing. */
    private float turnFrom;
    private final int[] containerAt = new int[2];
    private final int[] pageAt = new int[2];
    /** Samsung's own quick panel view, which FluidMotion watches: Samsung shows and hides it per page. */
    private View stockPage;
    /** One UI 8's SecQuickStatusBarHeader, kept out of stock: the notifications page shows its clock. */
    private View header8;
    private long stockScreenSince;
    private long stockFlowsSince;
    private boolean lastStockFlows;
    private long overrideSince;
    private Editor editor;
    private Sheet sheet;
    private Player player;
    /** The current artwork's two tint colours, worked out once per artwork. */
    private int[] mediaTones;
    private Bitmap tonedArt;
    private boolean page;
    private boolean pendingPage;
    private long pendingPageSince;
    // FluidMotion's sideways page slide, driving these elements.
    private final SideSlide slide = new SideSlide(new SideSlide.Host() {
        @Override public List<SideSlide.Piece> pieces() {
            List<SideSlide.Piece> all = new ArrayList<>();
            for (Body b : staticBodies) all.add(b.piece);
            for (Body b : tileBodies) all.add(b.piece);
            return all;
        }
        // As FluidMotion, on the same view it watches: slide in once Samsung's own quick panel is shown and on
        // screen. The panel rides that page sideways, so before then the slide would play off screen.
        @Override public boolean shown() {
            View page = stockPage();
            if (!page.isShown()) return false;
            page.getLocationOnScreen(pageAt);
            int screen = getRootView().getWidth();
            // Its compose view parked, the page can be empty and measure no width: it is screen wide when it shows.
            return pageAt[0] < screen && pageAt[0] + Math.max(page.getWidth(), screen) > 0;
        }
        // Samsung hides its quick panel once the notifications are up. FluidMotion's hold after a slide out ends
        // there, so the way back is a fresh, staggered slide in and not an instant turn back.
        @Override public boolean drawn() { return stockPage().isShown(); }        @Override public boolean visible() { return open && getVisibility() == VISIBLE && drawn(); }
        @Override public int rootHeight() { return getRootView().getHeight(); }
        @Override public boolean locked() { return Panel.this.locked(); }
        @Override public void onSlideIn() { setReveal(1f); }
        @Override public void onAway() { setReveal(0f); }
        @Override public void apply() {
            applySheet();
        }
    });

    private final ViewTreeObserver.OnPreDrawListener preDraw = () -> {
        tick();
        return true;
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            list -> guard(() -> syncMedia(list));

    private final MediaController.Callback mediaCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { guard(Panel.this::renderMedia); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { guard(Panel.this::renderMedia); }
    };

    // Ringer mode or volume changed anywhere: the pill, a volume key, the system panel or this slider.
    private final BroadcastReceiver ringReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            guard(Panel.this::refreshRing);
            guard(player::readVolume);
        }
    };
    /**
     * The panel's volume slider always shows and sets media: following whichever stream the volume buttons or the
     * sound modes last changed, it set the ringtone when people meant the music. The volume menu sets the others.
     */
    private static final int PANEL_STREAM = AudioManager.STREAM_MUSIC;
    private int shownRingerSlot = -1;
    private boolean ringRefreshQueued;
    private final ExecutorService audioThread = Executors.newSingleThreadExecutor(r -> new Thread(r, "ColorCC-audio"));
    /** Per stream, the volume a slider asked for that the audio thread has not sent yet. */
    private final java.util.concurrent.ConcurrentHashMap<Integer, Float> volumeWanted = new java.util.concurrent.ConcurrentHashMap<>();

    Panel(Context ctx, ViewGroup container) {
        super(ctx);
        this.container = container;
        panelsMade++;
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        foldable = ctx.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE);
        density = unitNow();
        uiNight = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        Hook.log("panel made for a " + metrics.widthPixels + "x" + metrics.heightPixels + " screen, "
                + getResources().getConfiguration().smallestScreenWidthDp + " dp at its narrowest"
                + (large() ? ", large: phone-sized panes" : ""));
        touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        audio = ctx.getSystemService(AudioManager.class);
        display = ctx.getSystemService(DisplayManager.class);
        keyguard = ctx.getSystemService(KeyguardManager.class);
        mediaSessions = ctx.getSystemService(MediaSessionManager.class);

        // Invisible, not gone: going back to visible then needs no layout pass of the whole shade.
        setVisibility(INVISIBLE);
        stockValue = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> {
            for (View s : stock) s.setAlpha(Logic.clamp(v));
        });
        // Starts up, so the first hide is a real change and reaches the stock views.
        stockValue.snap(1f);
        // These move the panel by its properties only: invalidated, its layer was drawn again on every frame.
        closeRide = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> applySheet());
        pull = motion.value(Logic.Spring.PULL, (v, velocity) -> {
            for (Body b : staticBodies) b.apply();
            for (Body b : tileBodies) b.apply();
            // Frosted glass is filled with what lies behind it, so through the bounce it is drawn where it now is;
            // liquid glass shows it only at its rim, where a still copy is not seen.
            if (Glass.look == Glass.FROSTED && Glass.bending()) reglaze(this);
        });
        scroller = motion.value(SCROLL_GLIDE, (v, velocity) -> scrollCards(v));
        peek = motion.value(PEEK, (v, velocity) -> {
            for (Body b : staticBodies) b.apply();
            for (Body b : tileBodies) b.apply();
            if (liveOn) guard(() -> applyLiveBlur(lastExpansion));
            Hook.fadeShadeBlur(1f - Logic.clamp(v));
            // Samsung's own live blur too: left as it was, a brightness drag hid the panel but not the blur, and the
            // screen it was meant to show stayed hidden. In eight steps: each is a window update.
            float clear = Math.round((1f - Logic.clamp(v)) * 8f) / 8f;
            // Kept whether or not Samsung's live blur runs now: set only while it did, a drag that ended after it
            // stopped left its strength at nothing, and every pull after had no blur at all.
            if (clear != Hook.peekClear) {
                Hook.peekClear = clear;
                // Whole again, always: skipped while Samsung's blur did not count as live, the blur stayed at the
                // strength of the last step until the editor's choice was changed.
                if (clear >= 1f || Hook.samsungLive()) guard(Hook::redoLiveBlur);
            }
        });
        blurArrive = motion.value(BLUR_ARRIVE, (v, velocity) -> {
            if (liveOn) guard(() -> applyLiveBlur(lastExpansion));
            // Samsung's own live blur in eight steps, as the brightness drag clears it: each is a window update.
            float arrived = Math.round(Logic.clamp(v) * 8f) / 8f;
            if (arrived != Hook.blurArrived) {
                Hook.blurArrived = arrived;
                // Arrived, always: see the peek's.
                if (arrived >= 1f || Hook.samsungLive()) guard(Hook::redoLiveBlur);
            }
        });
        blurArrive.snap(1f);

        column = new Column(ctx);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        column.setPadding(dp(MARGIN), dp(HEADER_TOP), dp(MARGIN), 0);
        side = new LinearLayout(ctx);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setClipChildren(false);
        side.setClipToPadding(false);
        side.setPadding(dp(MARGIN), dp(HEADER_TOP), dp(MARGIN), 0);
        side.setVisibility(GONE);
        // Faded whole (the editor, a menu), it would be drawn into a layer cut at its edge: not while the pencil and gear
        // stand above it, which came in only after the editor had gone.
        content = new LinearLayout(ctx) {
            @Override public boolean hasOverlappingRendering() {
                return buttonsLift == 0f;
            }
        };
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setClipChildren(false);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.addView(column, new LinearLayout.LayoutParams(0, -1, 1f));
        content.addView(side, new LinearLayout.LayoutParams(dp(PANE_WIDTH), -1));
        addView(content, new LayoutParams(-1, -1));
        setClipChildren(false);
        // The panel's own glass sits right on the shade, so its rims bend what lies behind the shade.
        Glass.bendRoot = content;

        guard(() -> {
            // Up to v0.64 the editor had Glass or Blur, saved as blur_only; Blur is now the frosted look.
            android.content.SharedPreferences p = prefs();
            int look = p.getInt("look", p.getBoolean("blur_only", false) ? Glass.FROSTED : Glass.LIQUID);
            Glass.look = Math.max(Glass.LIQUID, Math.min(Glass.PLAIN, look));
            // Before the picked colour it was a yes or no for the system's.
            iconMode = Math.max(ICONS_COLOROS, Math.min(ICONS_CUSTOM, p.getInt("iconColours",
                    p.getBoolean("systemIcons", false) ? ICONS_SYSTEM : ICONS_COLOROS)));
            customColour = p.getInt("customColour", ACTIVE_BLUE) | 0xFF000000;
            tileNames = p.getBoolean("tileNames", true);
            Glass.plainColour = Math.max(Glass.PLAIN_AUTO, Math.min(Glass.PLAIN_BLACK, p.getInt("plainColour", Glass.PLAIN_AUTO)));
            PageSwipe.moveRows = p.getBoolean("notifSwipe", false);
            float[][] tunes = Logic.tunes(p.getString("glassTune", null), 3, Glass.TUNES);
            if (!p.contains("glassTune")) {
                // Saved before the sliders: the three steps of tint and shine, for every look.
                for (float[] row : tunes) {
                    row[Glass.TINT] = Glass.OLD_STEPS[Math.max(0, Math.min(2, p.getInt("glassTint", 1)))];
                    row[Glass.SHINE] = Glass.OLD_STEPS[Math.max(0, Math.min(2, p.getInt("edgeShine", 1)))];
                }
            }
            for (int l = 0; l < 3; l++) {
                for (int t = 0; t < Glass.TUNES; t++) {
                    Glass.tune[l][t] = Math.max(Glass.TUNE_RANGE[t][0], Math.min(Glass.TUNE_RANGE[t][1], tunes[l][t]));
                }
            }
            Slider.jelly = Math.max(0f, Math.min(Slider.JELLY_MAX, p.getFloat("jelly", 1f)));
            Hook.notifGlass = p.getBoolean("notifGlass", false);
            Hook.footerGlass = p.getBoolean("footerGlass", false);
            // Samsung may have made the footer before this panel read the choice.
            Hook.glazeFooter();
            // Before the strong choice it was a yes or no for light.
            blur = Math.max(0, Math.min(BLUR_CUSTOM, p.getInt("blur", p.getBoolean("light_blur", false) ? 0 : 1)));
            blurCustom = Math.max(0f, Math.min(BLUR_CUSTOM_MAX, p.getFloat("blurCustom", 1f)));
            GlassEffects.sync(p);
        });
        pencil = new Disc(ctx, dp(16));
        pencil.icon.setImageDrawable(Icons.of(Icons.PENCIL));
        pencil.setContentDescription(word("edit_tiles"));
        pencil.setOnClickListener(v -> guard(this::openEditor));
        gear = new Disc(ctx, dp(16));
        gear.icon.setImageDrawable(Icons.of(Icons.GEAR));
        gear.setContentDescription(word("settings"));
        gear.setOnClickListener(v -> guard(() -> openSettings(Settings.ACTION_SETTINGS)));
        // A line at the bottom while a VPN is up, as the stock panel's note, naming the app; a tap opens VPN settings.
        vpn = label(ctx, 12, Color.WHITE, 1);
        vpn.setGravity(Gravity.CENTER);
        vpn.setIncludeFontPadding(false);
        // On a dark pill with a shadow under the text: bare grey text was lost over a bright background.
        GradientDrawable vpnPill = new GradientDrawable();
        vpnPill.setColor(0x66000000);
        vpnPill.setCornerRadius(dp(14));
        vpn.setBackground(vpnPill);
        vpn.setPadding(dp(12), 0, dp(14), 0);
        vpn.setShadowLayer(dp(3), 0f, dp(1), 0x99000000);
        Drawable key = Icons.of(Icons.KEY);
        key.setTint(Color.WHITE);
        key.setBounds(0, 0, dp(13), dp(13));
        vpn.setCompoundDrawables(key, null, null, null);
        vpn.setCompoundDrawablePadding(dp(6));
        vpn.setVisibility(GONE);
        vpn.setOnClickListener(v -> guard(() -> openSettings(Settings.ACTION_VPN_SETTINGS)));
        // As on ColorOS: only edit on the left and settings on the right, no clock or power button between them.
        // swapStatusRow lifts this row above the status row.
        headerRow = horizontal(ctx);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setClipChildren(false);
        headerRow.addView(pencil, headerDisc(0));
        FrameLayout middle = new FrameLayout(ctx);
        middle.setClipChildren(false);
        middle.addView(vpn, new FrameLayout.LayoutParams(-2, dp(28), Gravity.CENTER));
        LinearLayout.LayoutParams middleParams = new LinearLayout.LayoutParams(0, -1, 1f);
        middleParams.leftMargin = middleParams.rightMargin = dp(8);
        headerRow.addView(middle, middleParams);
        headerRow.addView(gear, headerDisc(0));
        headerRow.setMinimumHeight(dp(32));
        column.addView(headerRow, new LinearLayout.LayoutParams(-1, -2));

        // Each card and slider is placed on its own grid, in the user's order: Blocks.arrange puts them there.
        wifiCard = new Card(ctx);
        bluetoothCard = new Card(ctx);
        media = new MediaCard(ctx);
        // Up from 22 (user: the icons looked very small).
        brightness = new Slider(ctx, motion, dp(RADIUS), dp(SLIDER_ICON));
        brightness.setIcon(Icons.of(Icons.SUN));
        brightness.setIconSpin(180f);
        // ColorOS's sun turns amber under the white fill.
        brightness.setIconColor(0xFFF2A60C);
        brightness.setContentDescription(word("brightness"));
        brightness.setListener(this::onBrightness);
        brightness.setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
        volume = new Slider(ctx, motion, dp(RADIUS), dp(SLIDER_ICON));
        volume.setIcon(volumeSpeaker);
        // White fill as brightness; the speaker turns blue under it, as the Wi-Fi and Bluetooth glyphs.
        volume.setIconColor(theme(ACTIVE_BLUE));
        volume.setContentDescription(word("media_volume"));
        volume.setListener(this::onVolume);
        // A lambda: the sheet is built further down.
        volume.setOnHold(() -> swell(volume, () -> sheet.openVolumes()));
        brightness.setOnHold(() -> swell(brightness, () -> sheet.openBrightness()));
        volume.setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
        brightnessHost = host(ctx, brightness);
        volumeHost = host(ctx, volume);
        ringer = new RingerPill(ctx);
        simCard = new Card(ctx);
        blocks = new Blocks(ctx);
        LinearLayout.LayoutParams blocksParams = new LinearLayout.LayoutParams(-1, -2);
        blocksParams.topMargin = dp(20);
        column.addView(blocks, blocksParams);

        pager = new Pager(ctx);
        // On the cards' grid as one more block, so the user can put it anywhere among them.
        tilesHost = new FrameLayout(ctx);
        tilesHost.setClipChildren(false);
        tilesHost.addView(pager, new FrameLayout.LayoutParams(-1, -2));

        dots = new Dots(ctx);
        column.addView(dots, new LinearLayout.LayoutParams(-1, dp(20)));
        // What comes in first stays on top as the panel opens, and what follows slides in under it: the cards over
        // the tiles, the tiles over the page dots. Below zero, so nothing casts a shadow.
        blocks.setTranslationZ(-1f);
        pager.setTranslationZ(-2f);
        dots.setTranslationZ(-3f);

        int order = 0;
        addStaticBody(pencil, order++, true);
        addStaticBody(gear, order++, true);
        addStaticBody(vpn, 2, true);
        addStaticBody(wifiCard, order++, true);
        addStaticBody(bluetoothCard, order++, true);
        addStaticBody(media, order++, true);
        addStaticBody(brightnessHost, order++, false);
        addStaticBody(volumeHost, order++, false);
        addStaticBody(ringer, order++, false);
        addStaticBody(simCard, order++, true);
        addStaticBody(dots, 21, false);
        touchControls.add(brightness);
        touchControls.add(volume);
        // Its thumb slides along with the finger, as the sliders do.
        touchControls.add(ringer);
        editor = new Editor(ctx);
        addView(editor, new LayoutParams(-1, -1));
        // The whole editor keeps its touches: dragging there must not close or slide the shade.
        touchControls.add(editor);
        sheet = new Sheet(ctx);
        addView(sheet, new LayoutParams(-1, -1));
        Glass.menuRoot = sheet;
        // Glass is placed where things land, not where an animation has them: see Glass.restPosition.
        Glass.slideRoot = this;
        Glass.moving = bodyViews;
        touchControls.add(sheet);
        player = new Player(ctx);
        addView(player, new LayoutParams(-1, -1));
        touchControls.add(player);
        guard(() -> {
            String[] saved = Logic.withTiles(Logic.layout(prefs().getString("layout", null)), prefs().getString("places", null));
            layout = saved[0];
            places = saved[1];
            pins.putAll(Logic.pins(prefs().getString("pins", null)));
            tileRows = Math.max(1, Math.min(4, prefs().getInt("tileRows", 3)));
            Hook.samsungLiveSeen = prefs().getBoolean("samsungLive", false);
        });
        if (layout.indexOf(Logic.TILES) < 0) {
            String[] fresh = Logic.withTiles(layout, null);
            layout = fresh[0];
            places = fresh[1];
        }
        blocks.arrange(layout);
    }

    /**
     * The cards' column. Scrolled, its header stays put and what goes up under it fades out and is gone above it:
     * scrolled cards and tiles drew over Samsung's status icons. Unscrolled it draws as a plain column, at no cost.
     */
    private final class Column extends LinearLayout {
        private final Paint fade = new Paint();
        private boolean underHeader;

        Column(Context ctx) {
            super(ctx);
            fade.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
        }

        @Override protected void dispatchDraw(Canvas c) {
            int y = getScrollY();
            if (y <= 0 || headerRow.getParent() != this) {
                super.dispatchDraw(c);
                return;
            }
            // Under the header where it is laid out: Samsung's status row takes that place when the two swap.
            float line = y + headerRow.getBottom() + dp(4), length = dp(SCROLL_FADE);
            int save = c.saveLayer(0f, line, getWidth(), y + getHeight(), null);
            underHeader = true;
            super.dispatchDraw(c);
            underHeader = false;
            // Comes in with the scroll, so the first pixels scrolled do not cut into the top cards at once.
            int strength = Math.round(255 * Logic.clamp(y / length));
            fade.setShader(new LinearGradient(0f, line, 0f, line + length, strength << 24, 0, Shader.TileMode.CLAMP));
            c.drawRect(0f, line, getWidth(), line + length, fade);
            c.restoreToCount(save);
            super.drawChild(c, headerRow, getDrawingTime());
        }

        @Override protected boolean drawChild(Canvas c, View child, long time) {
            return !(underHeader && child == headerRow) && super.drawChild(c, child, time);
        }
    }

    // Device protected, because SystemUI builds the panel before the phone is first unlocked.
    private android.content.SharedPreferences prefs() {
        return getContext().createDeviceProtectedStorageContext().getSharedPreferences("colorcc", Context.MODE_PRIVATE);
    }

    /**
     * The cards and sliders, each where the user put it, on a grid of four columns and card-high rows. Columns are
     * spread to the exact width, so a card's edge lines up with the slider beside it and the tiles below.
     */
    private final class Blocks extends ViewGroup {
        private String order = "";
        private int[][] spots = new int[0][];
        private int[][] spans = new int[2][0];

        Blocks(Context ctx) {
            super(ctx);
            setClipChildren(false);
        }

        void arrange(String layout) {
            spans = Logic.sizes(places, layout);
            spots = Logic.spots(places, layout, 4);
            // The tile pages go in at the row the editor put them, among the cards; in two panes they have their own
            // pane. The cards close up over the place saved for them, which is put back in below.
            int skip = layout.indexOf(Logic.TILES);
            int tilesWanted = Integer.MAX_VALUE;
            if (skip >= 0) {
                tilesWanted = spots[skip][1];
                List<int[]> left = new ArrayList<>(java.util.Arrays.asList(spots));
                left.remove(skip);
                int[][] sized = {new int[spots.length - 1], new int[spots.length - 1]};
                for (int i = 0, j = 0; i < spots.length; i++) {
                    if (i == skip) continue;
                    sized[0][j] = spans[0][i];
                    sized[1][j++] = spans[1][i];
                }
                spans = sized;
                // Closed up below, with the tiles put among the cards: see Logic.liftWith.
                spots = left.toArray(new int[0][]);
                layout = layout.substring(0, skip) + layout.substring(skip + 1);
            }
            order = layout;
            removeAllViews();
            for (int i = 0; i < layout.length(); i++) {
                char c = layout.charAt(i);
                View v = viewOf(Character.toLowerCase(c));
                // A card one cell wide is only its disc.
                if (v instanceof Card) ((Card) v).shape(spans[0][i], spans[1][i]);
                addView(v);
            }
            int cards = spots.length;
            // Tiles put one by one among the cards, each a disc in one cell: where it was put, or the nearest free
            // cell should a card have grown over it.
            for (Map.Entry<String, int[]> e : pins.entrySet()) {
                View v = pinViews.get(e.getKey());
                if (v == null) continue;
                int n = spots.length;
                int[][] at = java.util.Arrays.copyOf(spots, n + 1);
                int[][] sized = {java.util.Arrays.copyOf(spans[0], n + 1), java.util.Arrays.copyOf(spans[1], n + 1)};
                int[] size = Logic.pinSize(e.getValue());
                sized[0][n] = size[0];
                sized[1][n] = size[1];
                if (v instanceof Card) ((Card) v).shape(size[0], size[1]);
                at[n] = Logic.nearest(sized[0], sized[1], at, n, e.getValue(), 4);
                spots = at;
                spans = sized;
                addView(v);
            }
            if (skip >= 0) {
                int[][] closed = Logic.liftWith(spots, spans[1], tilesWanted);
                tilesWanted = closed[spots.length][1];
                spots = java.util.Arrays.copyOf(closed, spots.length);
            }
            int base = 11;
            if (!twoPane) {
                // As many card rows as the tile rows take, and whatever comes after them moved down by that. The
                // pages go past the tiles put among the cards too, not through one two rows high.
                int n = spots.length, tall = (int) Math.ceil((gridRowCount * tileRow() + GAP) / (float) (ROW_HEIGHT + GAP));
                int at = Logic.tilesRow(spots, spans[1], tilesWanted);
                spots = Logic.below(spots, at, tall);
                spots = java.util.Arrays.copyOf(spots, n + 1);
                spots[n] = new int[] {0, at};
                spans = new int[][] {java.util.Arrays.copyOf(spans[0], n + 1), java.util.Arrays.copyOf(spans[1], n + 1)};
                spans[0][n] = Logic.spanW(Logic.TILES);
                spans[1][n] = tall;
                addView(tilesHost);
                base = 3 + at * 2;
            }
            // Top left first as the panel opens, wherever each one now is, and an earlier one over a later one where
            // they cross on the way in. The tile pages' own tiles have their turns from base.
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v == tilesHost) continue;
                int turn = 3 + spots[i][1] * 2 + spots[i][0] / 2;
                Body b = bodyOf(v);
                if (b != null) {
                    b.order = turn;
                    v.setTranslationZ(-turn);
                }
                for (Body t : tileBodies) {
                    if (t.view == v) t.order = turn;
                }
            }
            // The tiles come in after the cards above them; the ones put among the cards keep their own turn.
            for (Body b : tileBodies) {
                if (b.view.getParent() != this) b.order += base - tileBase;
            }
            tileBase = base;
            FreeformLayoutHelper.splitLandscapePanes(Panel.this, this);
            requestLayout();
        }

        private View viewOf(char c) {
            switch (c) {
                case 'w': return wifiCard;
                case 'b': return bluetoothCard;
                case 'm': return media;
                case 'l': return brightnessHost;
                case 'v': return volumeHost;
                case 's': return ringer;
                default: return simCard;
            }
        }

        private int edge(int column, int width) {
            return Math.round(column * (width + dp(GAP)) / 4f);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), bottom = 0;
            for (int i = 0; i < spots.length; i++) {
                int col = spots[i][0];
                int w = edge(col + spans[0][i], width) - dp(GAP) - edge(col, width);
                // The tile pages reach the screen's edges, so tiles swipe off it and the next page never peeks in.
                if (getChildAt(i) == tilesHost) w += 2 * dp(MARGIN);
                int h = getChildAt(i) == tilesHost ? gridRowCount * dp(tileRow())
                        : spans[1][i] * dp(ROW_HEIGHT) + (spans[1][i] - 1) * dp(GAP);
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
                // To the bottom of what is in it: the tiles end short of the card rows kept for them, and that room
                // under them was scrolled into before a swipe up closed the shade.
                bottom = Math.max(bottom, rowTop(spots[i][1]) + h);
            }
            setMeasuredDimension(width, bottom);
        }

        /**
         * Where a row starts. Past the tile pages it is their own height and a gap below them, not the whole card rows
         * kept for them: two rows of tiles without names fill under three card rows, and a blank band was left below.
         */
        private int rowTop(int row) {
            int unit = dp(ROW_HEIGHT) + dp(GAP), t = indexOfChild(tilesHost);
            if (t < 0 || t >= spots.length || row < spots[t][1] + spans[1][t]) return row * unit;
            return row * unit - (spans[1][t] * unit - gridRowCount * dp(tileRow()) - dp(GAP));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < spots.length; i++) {
                View v = getChildAt(i);
                int x = edge(spots[i][0], r - l) - (v == tilesHost ? dp(MARGIN) : 0), y = rowTop(spots[i][1]);
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            }
            FreeformLayoutHelper.squareBlocksDiscs(this);
        }
    }

    /** A view property on a spring, made on first use and kept on the view, so it goes when the view does. */
    @SuppressWarnings("unchecked")
    static int glassIdle() {
        return GLASS_IDLE;
    }

    Motion.Value spring(View v, android.util.Property<View, Float> p, float[] params) {
        Map<android.util.Property<View, Float>, Motion.Value> mine = (Map<android.util.Property<View, Float>, Motion.Value>) v.getTag(SPRINGS);
        if (mine == null) {
            mine = new HashMap<>();
            v.setTag(SPRINGS, mine);
        }
        Motion.Value s = mine.get(p);
        if (s == null) {
            // The view's own properties take a plain float, so a frame boxes nothing for the collector to clear.
            android.util.FloatProperty<View> plain = p instanceof android.util.FloatProperty ? (android.util.FloatProperty<View>) p : null;
            s = motion.value(params, plain != null ? (value, velocity) -> plain.setValue(v, value) : (value, velocity) -> p.set(v, value));
            mine.put(p, s);
        }
        s.tune(params);
        // Picks up the property from wherever it was left, so the move never jumps.
        s.track(p.get(v));
        return s;
    }

    /** Springs both scales together, as every press, lift and pop here does. */
    private void scaleTo(View v, float scale, float[] params) {
        spring(v, View.SCALE_X, params).to(scale);
        spring(v, View.SCALE_Y, params).to(scale);
    }

    /** Which way the last skip went, 1 on and -1 back, and when: the next song comes in from that side. */
    private int skipWay = 1;
    private long skipAt;

    private void skipped(int way) {
        skipWay = way;
        skipAt = SystemClock.uptimeMillis();
    }

    /**
     * A new song's title and artist: in from the side the music moved to, carried a little past and settling back as
     * a liquid does, fading up as they come. They rose 6 units before, which hardly read as a change.
     */
    private void slideIn(View... views) {
        int way = SystemClock.uptimeMillis() - skipAt < 3000 ? skipWay : 1;
        for (View v : views) {
            Motion.Value fade = spring(v, View.ALPHA, Logic.Spring.SNAPPY);
            Motion.Value move = spring(v, View.TRANSLATION_X, Logic.Spring.BOUNCY);
            fade.snap(0f);
            move.snap(way * dp(32));
            fade.to(1f);
            move.to(0f);
        }
    }

    /** A new song's artwork: in from a little large and faint, settling to its size with a soft bounce. */
    private void swellIn(View art) {
        Motion.Value fade = spring(art, View.ALPHA, Logic.Spring.SNAPPY);
        fade.snap(0.3f);
        fade.to(1f);
        spring(art, View.SCALE_X, Logic.Spring.BOUNCY).snap(1.08f);
        spring(art, View.SCALE_Y, Logic.Spring.BOUNCY).snap(1.08f);
        scaleTo(art, 1f, Logic.Spring.BOUNCY);
    }

    /** Shrinks under the finger and springs back, so a plain button answers a press as the tiles do. */
    private void squish(View v) {
        v.setOnTouchListener((view, e) -> {
            int action = e.getActionMasked();
            // Down to 92% at once, with no bounce under the finger; at 88% on a bouncy spring buttons jumped about.
            if (action == MotionEvent.ACTION_DOWN) scaleTo(view, 0.92f, Logic.Spring.PRESS_IN);
            else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) scaleTo(view, 1f, Logic.Spring.PRESS_OUT);
            return false;
        });
    }

    /** A pill's lit state, 0 to 1: its glass floods white and its text turns dark, as a tile's does. */
    private final android.util.FloatProperty<View> litLevel = new android.util.FloatProperty<View>("lit") {
        @Override public void setValue(View v, float value) {
            ((Glass) v.getBackground()).setLevel(value);
            ((TextView) v).setTextColor((int) argb.evaluate(Logic.clamp(value), Color.WHITE, 0xFF202028));
        }

        @Override public Float get(View v) {
            return ((Glass) v.getBackground()).level();
        }
    };

    /** The scrim behind a menu: darker at the top and bottom, so the menu in the middle reads as lit. */
    private static Drawable scrim() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x73000000, 0x26000000, 0x73000000});
    }

    /**
     * The control centre behind a menu or the large player: blurred and dimmed a little as they come in, as on
     * ColorOS. A real blur of the panel's own drawing, so it works whatever Samsung's window blur does.
     */
    private void backdrop() {
        float s = Logic.clamp(Math.max(sheetBack, playerBack));
        // A menu all but hides the panel, as ColorOS's do, so it and its glass stand on what is behind the shade.
        // The large player only dims it.
        content.setAlpha(1f - Math.max(0.9f * Logic.clamp(sheetBack), 0.3f * Logic.clamp(playerBack)));
        // Samsung's status row is not in the panel, so it stayed sharp behind a menu or the player: it fades out with
        // them. Transition alpha, as Samsung sets this row's own alpha itself.
        if (statusRow != null && statusRow.getTransitionAlpha() != 1f - s) statusRow.setTransitionAlpha(1f - s);
        int radius = Math.round(dp(BACKDROP_BLUR) * s);
        if (radius == shownBlur) return;
        shownBlur = radius;
        content.setRenderEffect(radius < 1 ? null
                : android.graphics.RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
    }

    // Full pane width, so tiles swipe off the pane edge and the next page never peeks into the margin.
    private LinearLayout.LayoutParams pagerParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, gridRowCount * dp(tileRow()));
        p.leftMargin = -dp(MARGIN);
        p.rightMargin = -dp(MARGIN);
        return p;
    }

    private boolean landscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /**
     * Portrait is one column. When the panel is wider than tall the tiles move to a second pane on the
     * right, and both panes shrink together if the screen is too short or narrow for them.
     */
    private void arrange() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        // An unfolded Fold is nearly square: one column across it stretched every card; two panes, as on its side.
        boolean wide = w > h || large();
        if (wide != twoPane) {
            twoPane = wide;
            ((ViewGroup) pager.getParent()).removeView(pager);
            ((ViewGroup) dots.getParent()).removeView(dots);
            // The tiles go where the user put them among the cards in one column, or in their own pane.
            LinearLayout pane = wide ? side : column;
            if (wide) side.addView(pager, pagerParams());
            else tilesHost.addView(pager, new FrameLayout.LayoutParams(-1, -2));
            pane.addView(dots, new LinearLayout.LayoutParams(-1, dp(20)));
            column.setLayoutParams(wide ? new LinearLayout.LayoutParams(dp(PANE_WIDTH), -1)
                    : new LinearLayout.LayoutParams(0, -1, 1f));
            side.setVisibility(wide ? VISIBLE : GONE);
            blocks.arrange(layout);
        }
        // Both panes at the size the tiles fit at, and cards that do not fit scroll in their pane, as in portrait.
        // Fitted to the cards, five rows of them, everything came out at three quarters of its size; fitted each on
        // its own, the cards were smaller than the tiles beside them.
        // Fitted to the tiles alone, the cards beside them ran off the bottom of a phone on its side: both panes fit the
        // taller of the two in what can be seen, down to PANE_LEAST, past which the cards scroll.
        // An unfolded Fold shows the notifications beside the controls: centred on the whole screen, the tiles' pane
        // went under them. The panes keep to the room left of them.
        int room = roomBesideNotes(w);
        ViewGroup.MarginLayoutParams contentAt = (ViewGroup.MarginLayoutParams) content.getLayoutParams();
        if (contentAt.rightMargin != w - room) {
            contentAt.rightMargin = w - room;
            content.requestLayout();
            Hook.log("large screen: notifications beside from " + room + " of " + w + " px, the panes kept left of them");
        }
        float half = room / (float) (2 * dp(PANE_WIDTH));
        float tiles = headerPadding + gridRowCount * dp(tileRow()) + dp(32);
        View last = lastShown(column);
        float cards = last == null ? 0f : last.getBottom() + dp(12);
        arrangedCards = last == null ? 0 : last.getBottom();
        float size = wide ? Math.min(1f, Math.min(half, Math.max(PANE_LEAST, visibleHeight() / Math.max(tiles, cards)))) : 1f;
        if (wide) {
            // The height decides the size, and two panes that size left a wide empty band at each side of a phone on its
            // side: each pane is laid out wider, to half the room once scaled. Card rows keep their height, so the size
            // above does not change with it.
            int paneWidth = Math.max(dp(PANE_WIDTH), (int) (room / 2f / size));
            // As tall, once scaled, as the panel: only the panel's height before scaling, a scaled pane ended above
            // the screen's bottom, and the cards drawn below that end took no taps (user: mobile data, screen
            // curtain and sound mode did nothing on a phone on its side).
            int paneHeight = (int) Math.ceil(h / size);
            for (View pane : new View[] {column, side}) {
                ViewGroup.LayoutParams at = pane.getLayoutParams();
                if (at.width != paneWidth || at.height != paneHeight) {
                    at.width = paneWidth;
                    at.height = paneHeight;
                    pane.requestLayout();
                }
            }
        }
        // They meet in the middle, each shrinking towards the other.
        scalePane(column, size, wide ? column.getLayoutParams().width : dp(PANE_WIDTH));
        scalePane(side, size, 0);
        // The editor on its side at the same size; see Editor.onMeasure.
        if (size != paneScale) {
            paneScale = size;
            editor.requestLayout();
        }
        measureScroll();
    }

    /**
     * The editor ends where the screen can be seen, above the gesture bar. From where the panel is on screen, not where
     * it is laid out: Samsung moves the shade's container itself, and from the layout the editor still ran past the
     * bottom, so the end of its lists could not be scrolled into view.
     */
    private void fitEditor() {
        int[] at = new int[2], rootAt = new int[2];
        getLocationOnScreen(at);
        View root = getRootView();
        root.getLocationOnScreen(rootAt);
        android.view.WindowInsets insets = getRootWindowInsets();
        int nav = Math.max(insets == null ? 0 : insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom, dp(GESTURE_ROOM));
        // As tall as from the panel's top to there, whatever the panel's own height: Samsung's container can be shorter
        // than the screen too, and the editor then ended at its foot with an empty band under it.
        int tall = rootAt[1] + root.getHeight() - nav - at[1];
        if (tall <= 0) return;
        LayoutParams editorAt = (LayoutParams) editor.getLayoutParams();
        if (editorAt.height == tall && editorAt.bottomMargin == 0) return;
        post(() -> {
            editorAt.height = tall;
            editorAt.bottomMargin = 0;
            editor.requestLayout();
        });
    }

    /** The panel's width left of the notifications where they show beside it, as on an unfolded Fold; else all of it. */
    private int roomBesideNotes(int w) {
        if (!large()) return w;
        View stack = noteStack();
        if (stack == null || !stack.isShown() || stack.getWidth() == 0) return w;
        int[] at = new int[2], me = new int[2];
        stack.getLocationOnScreen(at);
        getLocationOnScreen(me);
        int left = at[0] - me[0];
        // Beside, not under: a stack across the whole width starts at the panel's left.
        return left > w / 3 && left < w ? left : w;
    }

    /** The smallest the two landscape panes are drawn to fit; below it, the cards scroll instead. */
    private static final float PANE_LEAST = 0.6f;
    /** The landscape panes' size, 1 in one column; the editor takes it too. */
    private float paneScale = 1f;
    /**
     * The cards' bottom that size was taken from. Turned on its side, the column is measured before it is laid out
     * again without the tiles, so the first size was taken from the portrait column and came out at the smallest.
     */
    private int arrangedCards = -1;

    private View lastShown(ViewGroup g) {
        // The last shown: the VPN line is gone without a VPN, and a gone view keeps no place.
        View last = null;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (g.getChildAt(i).getVisibility() != GONE) last = g.getChildAt(i);
        }
        return last;
    }

    /** The panel's height that can be seen, above the navigation or gesture bar. */
    private int visibleHeight() {
        int top = layoutTop(this);
        android.view.WindowInsets insets = getRootWindowInsets();
        int nav = insets == null ? 0 : insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
        // The shade's window can report no navigation bar at all, and the dots stayed under the gesture bar: room is
        // kept for it whatever the window says.
        nav = Math.max(nav, dp(GESTURE_ROOM));
        return Math.min(getRootView().getHeight() - nav, top + getHeight()) - top;
    }

    /**
     * Cards made taller than the screen pushed the tiles off its bottom with no way to reach them: the column scrolls
     * by what does not fit, in its own pixels, which a landscape pane scales. In landscape only the cards' pane.
     */
    private void measureScroll() {
        View last = lastShown(column);
        int top = layoutTop(this);
        // Above the navigation bar: the page dots ran under the gesture bar and were cut off by it.
        int seen = top + visibleHeight();
        // One column a little too tall is drawn a little smaller to fit, rather than scrolling a few pixels or running
        // under the gesture bar; far too tall it stays whole and scrolls. Two panes take their size in arrange.
        if (!twoPane && last != null) {
            float room = seen - top - column.getTop(), need = last.getBottom();
            float fit = need > room && need - room <= dp(SCROLL_SLACK) ? room / need : 1f;
            if (column.getScaleY() != fit) scalePane(column, fit, column.getWidth() / 2);
        }
        float scale = Math.max(0.1f, column.getScaleY());
        int over = last == null ? 0 : Math.round(last.getBottom() - (seen - top - column.getTop()) / scale);
        // Only a real overflow: the page dots sitting a few pixels into the bottom made every close take two swipes,
        // the first one scrolling by those pixels.
        scrollMax = over > dp(SCROLL_SLACK) ? over + dp(16) : 0;
        if (scroller.value() > scrollMax) scroller.snap(scrollMax);
    }

    /** In two panes, whether a touch is over the cards' pane, which scrolls; the tiles' pane beside it does not. */
    private boolean overCards(float x) {
        if (!twoPane) return true;
        int[] at = new int[2];
        column.getLocationOnScreen(at);
        return x <= at[0] + column.getWidth() * column.getScaleX();
    }

    private static void scalePane(View pane, float scale, int pivotX) {
        pane.setPivotX(pivotX);
        pane.setPivotY(0f);
        pane.setScaleX(scale);
        pane.setScaleY(scale);
    }

    /**
     * Follows every VPN network for as long as the panel exists: the callbacks come only when one goes up, changes or
     * goes down, so the line is right the moment the shade opens. On the main thread, where the line is.
     */
    private void watchVpn() {
        android.net.NetworkRequest vpns = new android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        vpnWatch = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(android.net.Network n, android.net.NetworkCapabilities caps) {
                vpnNetworks.put(n, guarded(() -> vpnName(caps)));
                guard(Panel.this::showVpn);
            }

            @Override public void onLost(android.net.Network n) {
                vpnNetworks.remove(n);
                guard(Panel.this::showVpn);
            }
        };
        getContext().getSystemService(android.net.ConnectivityManager.class).registerNetworkCallback(vpns, vpnWatch, main);
    }

    private void showVpn() {
        String name = null;
        for (String n : vpnNetworks.values()) {
            if (n != null) name = n;
        }
        // Short, to fit beside the clock: the key says it is a VPN.
        setTextIfChanged(vpn, name == null ? "VPN" : name);
        vpn.setContentDescription((name == null ? word("vpn_connected") : word("vpn_connected_to", name)));
        int want = vpnNetworks.isEmpty() ? GONE : VISIBLE;
        if (vpn.getVisibility() != want) vpn.setVisibility(want);
    }

    /**
     * The VPN app's name, as the stock panel's note finds it: the package in the current user's VPN settings, which
     * SystemUI may read. Null when none is known. The network's owner is hidden from SystemUI, and the session name
     * used before was the server, such as Proton's "NL#12", not the app.
     */
    private String vpnName(android.net.NetworkCapabilities caps) {
        android.content.pm.PackageManager pm = getContext().getPackageManager();
        String app = null;
        Object vpns = getContext().getSystemService("vpn_management");
        int user = (int) XposedHelpers.callStaticMethod(android.app.ActivityManager.class, "getCurrentUser");
        Object config = vpns == null ? null : XposedHelpers.callMethod(vpns, "getVpnConfig", user);
        if (config != null && !XposedHelpers.getBooleanField(config, "legacy")) app = (String) XposedHelpers.getObjectField(config, "user");
        if (app == null && caps.getOwnerUid() > 0) {
            String[] packages = pm.getPackagesForUid(caps.getOwnerUid());
            if (packages != null && packages.length > 0) app = packages[0];
        }
        if (app == null) return null;
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(app, 0)).toString();
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** The value, or null where it threw: the VPN line then just has no name. */
    private static <T> T guarded(java.util.concurrent.Callable<T> read) {
        try {
            return read.call();
        } catch (Throwable t) {
            Hook.log("VPN name not read: " + t);
            return null;
        }
    }

    private LinearLayout.LayoutParams headerDisc(int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(32), dp(32));
        p.leftMargin = leftMargin;
        return p;
    }

    // ---- lifecycle ----

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        stock.clear();
        header8 = null;
        StringBuilder seen = new StringBuilder();
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child == this) continue;
            String name = child.getClass().getSimpleName();
            // One UI 8's header also carries the notifications page's clock: hidden only on the controls page.
            // One UI 9.5 put its clock, date and edit/power/settings buttons back in it (SecClockDateContainerRoot), and
            // they showed over the status row and the pencil and gear (tester screenshot): the same treatment there.
            boolean header = name.equals("SecQuickStatusBarHeader") && (Hook.oneUi8 || clockDateIn(child));
            if (header) header8 = child;
            // One UI 8 shows its panel from more of these, its header with the quick tiles and buttons among them, and
            // they stayed on screen under this panel: every one is the stock panel there.
            boolean ours = !header && (name.equals("SecQSPanelComposeRoot") || name.equals("SecQSPanel") || Hook.oneUi8);
            if (ours) stock.add(child);
            seen.append(seen.length() == 0 ? "" : ", ").append(name).append(ours ? " (hidden)" : "")
                    .append(header ? " (notifications page only)" : "")
                    .append(child.getVisibility() == VISIBLE ? "" : " not shown");
        }
        // Evidence for a stock panel that still shows: what the container holds on this build.
        Hook.log("quick panel container holds: " + seen);
        // Runs only when the window redraws, so an idle or closed shade costs nothing.
        getViewTreeObserver().addOnPreDrawListener(preDraw);
        watchFrames();
        guard(this::watchVpn);
        // Media is followed all the time, not from when the opening settles: a song that started while the shade was
        // closed showed only some time into the next pull. Callbacks come only when something plays or changes.
        guard(() -> android.app.WallpaperManager.getInstance(getContext()).addOnColorsChangedListener(wallpaperChanged, main));
        guard(() -> audio.registerAudioDeviceCallback(soundDevices, main));
        guard(() -> {
            mediaSessions.addOnActiveSessionsChangedListener(sessionsListener, null, main);
            syncMedia(mediaSessions.getActiveSessions(null));
        });
        main.postDelayed(Hook::clearCrashes, STABLE_RUN_MS);
        // Every tile compiles a shader, so building them in the first pull would freeze it.
        main.postDelayed(() -> guard(() -> {
            if (!open && currentTiles.isEmpty() && Hook.host != null) syncTiles();
            if (!open && Hook.adapter != null && Hook.host != null && supportedScreen()) parkStock(true);
            Glass.prepare();
        }), PREBUILD_DELAY_MS);
    }

    /**
     * Every size here comes from the screen's shorter side when the panel was made. A Fold's cover screen showed it at
     * the inner screen's size, discs over each other and text cut off: a screen of another size, folded, unfolded or
     * set to another resolution, gets a new panel.
     */
    @Override protected void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (Math.abs(unitNow() - density) > 0.01f) main.post(() -> guard(() -> Hook.remake(this)));
        // Turned while open (a menu open over it, say): the background pictures were taken the other way round and
        // showed stretched, and with the live capture paused under a menu nothing replaced them. Made again once the
        // turn has played.
        if (c.orientation != uiOrientation) {
            boolean turned = uiOrientation != -1;
            uiOrientation = c.orientation;
            if (turned && open) {
                main.postDelayed(() -> guard(() -> {
                    if (!open) return;
                    Hook.log("turned while open: background pictures made again");
                    Hook.reblur();
                    quickCapture = true;
                    captureBackdrop();
                }), TURN_SETTLE_MS);
            }
        }
        int night = c.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (night != uiNight) {
            uiNight = night;
            // After a switch between light and dark the shade's background came out solid green: SystemUI redoes its
            // GPU state then, and the blur made on the GPU before it gave a broken picture. It is made again, and the
            // next picture's middle colour logged, to tell if that was it.
            releaseGpu.run();
            backdropLogged = false;
            Hook.themeLogs = 4;
            Hook.log("light or dark switched: the GPU blur is made again");
        }
    }

    /** The light or dark mode the panel last saw. */
    private int uiNight = -1;
    /** The orientation the panel last saw, and how long a turn takes to play before the screen is captured again. */
    private int uiOrientation = -1;
    private static final long TURN_SETTLE_MS = 450;

    /**
     * The size of a design unit in pixels. On a phone the screen's shorter side is PANE_WIDTH of them. On a large screen,
     * an unfolded Fold, that made every part five times its phone size: units are about a phone's there instead,
     * and the cards and tiles stand in two phone-sized panes.
     */
    private float unitNow() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return large() ? m.density * LARGE_UNIT_DP : Math.min(m.widthPixels, m.heightPixels) / (float) PANE_WIDTH;
    }

    /** At least 600 dp both ways: an unfolded Fold, where ColorCC runs, or a tablet, where the stock panel stays. */
    private boolean large() {
        return getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    /** Taken out for good, as a new panel replaces it: its audio thread ends. */
    void retire() {
        panelsRetired++;
        audioThread.shutdown();
        // Its backdrop thread and GPU blur too: kept, each light/dark switch or screen change left one more behind.
        main.removeCallbacks(releaseGpu);
        guard(releaseGpu);
        backdropThread.shutdown();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        getViewTreeObserver().removeOnPreDrawListener(preDraw);
        guard(() -> android.app.WallpaperManager.getInstance(getContext()).removeOnColorsChangedListener(wallpaperChanged));
        guard(() -> audio.unregisterAudioDeviceCallback(soundDevices));
        guard(() -> mediaSessions.removeOnActiveSessionsChangedListener(sessionsListener));
        guard(() -> {
            if (controller != null) controller.unregisterCallback(mediaCallback);
            controller = null;
        });
        if (vpnWatch != null) {
            android.net.ConnectivityManager.NetworkCallback watch = vpnWatch;
            vpnWatch = null;
            guard(() -> getContext().getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(watch));
        }
        if (frameObserver != null) {
            Object listener = frameObserver;
            View root = frameRoot;
            guard(() -> {
                XposedHelpers.callMethod(root, "removeFrameMetricsListener", listener);
                frameListeners--;
            });
            frameObserver = null;
            frameRoot = null;
        }
        main.removeCallbacksAndMessages(null);
        // Their ends are posted here and may just have been dropped: left set, the live picture and the volume never
        // came again until SystemUI restarted.
        backdropBusy = false;
        ringRefreshQueued = false;
        // Settled, not frozen: a page swipe or a slider press stopped half way stayed so after the panel came back.
        guard(motion::settleAll);
        // A stopped player or menu would leave the card hidden and the panel blurred.
        media.setVisibility(VISIBLE);
        sheetBack = playerBack = 0f;
        backdrop();
        if (open) guard(this::onClose);
        guard(this::unbindTiles);
        showStock();
        resetStatusRow();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        // The panel starts at a different height on each phone, and the header must not.
        int top = 0, left = 0;
        for (View v = this; v != null; ) {
            top += v.getTop();
            left += v.getLeft();
            ViewParent parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        int padding = Math.max(0, dp(landscape() ? HEADER_TOP_LANDSCAPE : HEADER_TOP) - top);
        headerPadding = padding;
        measureScroll();
        if (padding != column.getPaddingTop()) post(() -> {
            column.setPadding(dp(MARGIN), padding, dp(MARGIN), 0);
            side.setPadding(dp(MARGIN), padding, dp(MARGIN), 0);
        });
        // The panel starts below Samsung's status row, which stayed lit above a menu's scrim as a bar. Menus and the
        // player reach up to the top of the window instead; the shade does not clip them there.
        // The same at the sides: in landscape the shade sits inside the camera cutout and the navigation bar, and the
        // scrim stopped short of the screen's edges, leaving a bar on each side.
        int lift = -top, wideLeft = -left, wideRight = -Math.max(0, getRootView().getWidth() - left - getWidth());
        LayoutParams sheetAt = (LayoutParams) sheet.getLayoutParams();
        if (sheetAt.topMargin != lift || sheetAt.leftMargin != wideLeft || sheetAt.rightMargin != wideRight) post(() -> {
            for (View v : new View[] {sheet, player}) {
                LayoutParams p = (LayoutParams) v.getLayoutParams();
                p.topMargin = lift;
                p.leftMargin = wideLeft;
                p.rightMargin = wideRight;
                v.requestLayout();
            }
        });
        // The editor ends where the screen can be seen, above the gesture bar: the panel can run past both, most of all
        // in landscape, and the end of its lists could not be scrolled into view.
        fitEditor();
        if (slide.running || closing || settleWorkPending) layoutsDuringMotion++;
        // Each rim bends the spot behind its glass, which moves with the layout.
        if (Glass.bending()) post(() -> reglaze(content));
        View lastCard = lastShown(column);
        if (changed || (twoPane && lastCard != null && lastCard.getBottom() != arrangedCards)) post(this::arrange);
        for (Body body : staticBodies) body.aim();
        for (Body body : tileBodies) body.aim();
        assignRows();
        LandscapeHelper.adjustLandscapeLayout(this);
    }

    // Outside the fully open state the panel must not exist for touch: notifications stay swipeable.
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        // The shade taking over a swipe sends this view a cancel while the finger is still down.
        // The hook sees the real gesture, so here a cancel only ends this view's claim on the swipe.
        if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) swipeOwner = Logic.OWNER_SHADE;
        else trackSwipe(e);
        if (!interactive && e.getActionMasked() == MotionEvent.ACTION_DOWN) return false;
        return super.dispatchTouchEvent(e);
    }

    /** Safe to call twice per event: the shade hook sees each event before this view does. */
    private void trackSwipe(MotionEvent e) {
        float x = e.getRawX(), y = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                PageSwipe.touching = true;
                swipeDownX = x;
                swipeDownY = y;
                // A finger on a gliding scroll stops it where it is.
                if (scroller.running()) scroller.snap(Math.max(0f, Math.min(scrollMax, scroller.value())));
                swipeOwner = isOverControl(x, y) ? Logic.OWNER_PAGER
                        : interactive && pager.pageCount > 1 && contains(pager, x, y) ? Logic.OWNER_UNDECIDED
                        : Logic.OWNER_SHADE;
                // A pull whose lift went to the shade instead still springs back.
                if (pulling) releasePull();
                // Sliders, menus, the player and the editor keep their own drags.
                pullArmed = interactive && swipeOwner != Logic.OWNER_PAGER;
                // A swipe that opens the shade pulls on past fully open in the same move, as One UI's does.
                pullOnOpen = !interactive;
                pulling = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (swipeOwner == Logic.OWNER_UNDECIDED) {
                    swipeOwner = Logic.swipeOwner(x - swipeDownX, y - swipeDownY, touchSlop,
                            pager.canScrollHorizontally(-1), pager.canScrollHorizontally(1));
                    if (swipeOwner != Logic.OWNER_UNDECIDED) {
                        Hook.log("tile swipe goes to " + (swipeOwner == Logic.OWNER_PAGER ? "pager" : "shade"));
                    }
                }
                if (pullArmed && Math.max(Math.abs(x - swipeDownX), Math.abs(y - swipeDownY)) > touchSlop) {
                    pullArmed = false;
                    boolean vertical = Math.abs(y - swipeDownY) > Math.abs(x - swipeDownX);
                    // Cards and tiles taller than the screen scroll first; only scrolled to the top does a pull
                    // down stretch them, and only scrolled to the bottom does a swipe up close the shade.
                    scrolling = vertical && scrollMax > 0 && overCards(swipeDownX) && (y < swipeDownY || scroller.value() > 0f);
                    // Otherwise only straight down: up closes the shade and sideways changes the page.
                    pulling = !scrolling && y - swipeDownY > Math.abs(x - swipeDownX);
                    pullFromY = swipeDownY + touchSlop;
                    scrollFromY = y;
                    scrollStart = scroller.value();
                    scrollSpeed = 0f;
                    scrollLastY = y;
                    scrollLastAt = e.getEventTime();
                }
                if (scrolling) {
                    // In the column's own pixels, which a landscape pane scales, so the cards stay under the finger.
                    scroller.snap(Math.max(0f, Math.min(scrollMax, scrollStart - (y - scrollFromY) / column.getScaleY())));
                    // Called twice for each event, so a repeat with no time between is skipped.
                    long dt = e.getEventTime() - scrollLastAt;
                    if (dt > 0) {
                        scrollSpeed = 0.6f * scrollSpeed + 0.4f * (y - scrollLastY) * 1000f / dt;
                        scrollLastY = y;
                        scrollLastAt = e.getEventTime();
                    }
                }
                if (pullOnOpen && interactive && !pulling && !overPulling) {
                    pullOnOpen = false;
                    pulling = true;
                    pullFromY = y;
                }
                if (pulling) dragPull(Logic.rubber(y - pullFromY, dp(PULL_LIMIT)), e.getEventTime());
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                PageSwipe.touching = false;
                swipeOwner = Logic.OWNER_SHADE;
                if (pulling) releasePull();
                if (scrolling) {
                    // Glides on at the finger's speed and slows to a stop, within the ends.
                    float glide = -scrollSpeed / column.getScaleY();
                    float omega = (float) Math.sqrt(SCROLL_GLIDE[0]);
                    scroller.to(Math.max(0f, Math.min(scrollMax, scroller.value() + glide / omega)));
                    scroller.kick(glide);
                }
                pulling = pullArmed = pullOnOpen = scrolling = false;
                break;
            default:
                break;
        }
    }

    /**
     * True when the shade must not start a page slide. Only moves are blocked: the shade still sees
     * the down and up, so its own gesture state stays correct when a page edge hands it a swipe.
     */
    boolean blocksShadeSlide(MotionEvent e) {
        if (GlassEffects.disablePanelSwipe) return true;
        trackSwipe(e);
        // Never while the editor is open: a swipe from its top corner, outside its own touch area, slid the
        // notifications in over it half drawn. Done, the cross or Back leave it.
        return e.getActionMasked() == MotionEvent.ACTION_MOVE && (swipeOwner != Logic.OWNER_SHADE || editor.active);
    }

    // Swallows gaps between controls when open, so a touch never reaches an invisible stock tile.
    @Override public boolean onTouchEvent(MotionEvent e) {
        return true;
    }

    // A pull that started on a card or tile takes the gesture over, so lifting the finger never taps it.
    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        return pulling || scrolling || super.onInterceptTouchEvent(e);
    }

    private void tick() {
        if (dead) return;
        try {
            long start = System.nanoTime();
            update();
            measureClose(start, System.nanoTime());
        } catch (Throwable t) {
            // Falling back beats a crash loop: the user keeps a working stock panel.
            Hook.log("panel disabled until SystemUI restarts: " + t);
            die();
        }
    }

    private int closeFrames;
    /** Layout passes that reached the panel during a close or slide: each runs over the whole shade window. */
    private int layoutsDuringMotion;
    private String motionKind = "close";
    private long closeLastNs, closeMaxGapNs, closeWorkNs, closeMaxWorkNs;
    /** This panel's own drawing during the motion: with its tick, all the main thread time it takes from a frame. */
    private long drawNs, drawMaxNs;
    /** A frame at 60 Hz. Every frame of an opening, close or slide is meant to fit, whatever the screen's rate. */
    private static final long FRAME_BUDGET_NS = 16_700_000L;

    /**
     * One log line per opening, close or slide, judged against the frame budget: PASS when every frame fit. It says how
     * much of each frame was this panel's, and where the slow frames spent their time, so a stall is pinned on this
     * panel's tick or drawing, or on the rest of SystemUI (the anim stage: Samsung's own animations and other modules).
     */
    private void measureClose(long start, long end) {
        if ((closing || slide.running || settleWorkPending) && getVisibility() == VISIBLE) {
            String kind = slide.running ? "slide" : closing ? "close" : "open";
            // A close that cuts an opening short gets its own line.
            if (closeFrames > 0 && !kind.equals(motionKind)) reportMotion();
            motionKind = kind;
            if (closeFrames > 0) closeMaxGapNs = Math.max(closeMaxGapNs, start - closeLastNs);
            closeLastNs = start;
            closeFrames++;
            closeWorkNs += end - start;
            closeMaxWorkNs = Math.max(closeMaxWorkNs, end - start);
        } else {
            reportMotion();
        }
    }

    private void reportMotion() {
        if (closeFrames == 0) return;
        String verdict = renderedFrames == 0 ? "UNMEASURED" : renderedSlow == 0 ? "PASS" : "FAIL";
        double[] slow = new double[STAGES.length];
        for (int i = 0; i < slow.length; i++) slow[i] = renderedSlow == 0 ? 0 : slowStages[i] / renderedSlow;
        Hook.log(String.format(Locale.ROOT, "%s %s: %d of %d frames over 16.7 ms; ColorCC per frame: tick avg %.2f max %.2f ms,"
                        + " draw avg %.2f max %.2f ms; longest gap %.1f ms", motionKind, verdict, renderedSlow, renderedFrames,
                closeWorkNs / 1e6 / closeFrames, closeMaxWorkNs / 1e6, drawNs / 1e6 / closeFrames, drawMaxNs / 1e6, closeMaxGapNs / 1e6)
                + "; slow frames avg " + (renderedSlow == 0 ? "none" : stages(slow)) + "; worst frame " + worstFrame
                + "; icons built " + iconBuilds + ", panel layouts " + layoutsDuringMotion
                + "; redrawn by " + (redrawnBy.isEmpty() ? "nothing" : redrawnBy.toString())
                // Evidence for "lags more over time": whether the slow frames grow with SystemUI's age and its heap.
                + String.format(Locale.ROOT, "; SystemUI up %.1f h, heap %d MB, threads %d",
                        (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) / 3.6e6,
                        (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20, Thread.activeCount())
                // Which of these grows with the lag: panels left alive, listeners left on, or views piling up in the shade.
                + String.format(Locale.ROOT, "; panels made %d retired %d, frame listeners %d, shade views %d, panel views %d",
                        panelsMade, panelsRetired, frameListeners, countViews(getRootView()), countViews(this))
                // Whether Samsung's notifications draw under the panel as it moves, and how many in glass.
                + "; notification cards drawn " + Hook.noteDraws + ", in glass " + Hook.noteGlassDraws + "; " + notesState());
        Hook.noteDraws = Hook.noteGlassDraws = 0;
        redrawnBy.clear();
        iconBuilds = 0;
        layoutsDuringMotion = 0;
        closeFrames = 0;
        closeMaxGapNs = closeWorkNs = closeMaxWorkNs = drawNs = drawMaxNs = 0;
        resetFrameStats();
    }

    /**
     * What changed inside the panel while its sheet was layered, by kind of view and times: each change draws the whole
     * layer again, so a name here every frame is what still lags an opening or close.
     */
    private final Map<String, Integer> redrawnBy = new HashMap<>();
    private final Set<View> bodyViews = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    @Override public void onDescendantInvalidated(View child, View target) {
        super.onDescendantInvalidated(child, target);
        // An element's own move only shifts its picture; anything else inside draws a picture again.
        if (closeFrames > 0 && !bodyViews.contains(target)) redrawnBy.merge(target.getClass().getName().replaceFirst(".*\\.", ""), 1, Integer::sum);
    }

    @Override protected void dispatchDraw(Canvas c) {
        long start = System.nanoTime();
        super.dispatchDraw(c);
        if (closeFrames > 0) {
            long took = System.nanoTime() - start;
            drawNs += took;
            drawMaxNs = Math.max(drawMaxNs, took);
        }
    }

    private void resetFrameStats() {
        renderedFrames = renderedSlow = 0;
        worstFrameNs = 0;
        worstFrame = "not measured";
        java.util.Arrays.fill(slowStages, 0);
    }

    /** The window's frame stages, in the order a frame goes through them. */
    private static final int[] STAGES = {android.view.FrameMetrics.UNKNOWN_DELAY_DURATION,
            android.view.FrameMetrics.INPUT_HANDLING_DURATION, android.view.FrameMetrics.ANIMATION_DURATION,
            android.view.FrameMetrics.LAYOUT_MEASURE_DURATION, android.view.FrameMetrics.DRAW_DURATION,
            android.view.FrameMetrics.SYNC_DURATION, android.view.FrameMetrics.COMMAND_ISSUE_DURATION,
            android.view.FrameMetrics.SWAP_BUFFERS_DURATION, android.view.FrameMetrics.GPU_DURATION};
    private static final String[] STAGE_NAMES = {"wait", "input", "anim", "layout", "draw", "sync", "issue", "swap", "gpu"};
    /** Each stage summed over the frames that went over budget. */
    private final double[] slowStages = new double[STAGES.length];

    private static String stages(double[] ms) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < ms.length; i++) {
            s.append(i == 0 ? "" : " ").append(STAGE_NAMES[i]).append(' ').append(String.format(Locale.ROOT, "%.1f", ms[i]));
        }
        return s.toString();
    }

    /** Tile icon masks by drawable. Bounded, because an app's custom tile can bring a new drawable each refresh. */
    private final android.util.LruCache<Drawable.ConstantState, Bitmap> masks = new android.util.LruCache<>(96);
    private int iconBuilds;
    private Object frameObserver;
    /** The view the timings were asked of: removed from it, not from whatever is the root by the time it detaches. */
    private View frameRoot;
    /** Android hands frame timings only to an observer whose window still exists, and the shade has none. */
    private android.view.Window frameWindow;
    /**
     * Evidence for the lag that grows over time (a One UI 8.5 tester): panels made and retired this run, and frame
     * timing listeners still on a window. Each listener left behind costs a main-thread message every shade frame.
     */
    private static int panelsMade, panelsRetired, frameListeners;
    private long worstFrameNs;
    private String worstFrame = "not measured";
    /** Frames the renderer finished during the motion being measured, and how many took over 20 ms. */
    private int renderedFrames, renderedSlow;

    /**
     * The window's own per-frame timings, so a close log names the stage that stalls: the wait before the frame,
     * this thread's layout and drawing, or the render thread and GPU. Hidden API, so it is optional.
     */
    private void watchFrames() {
        try {
            android.view.Window.OnFrameMetricsAvailableListener listener = (w, m, dropped) -> {
                if (closing || slide.running || settleWorkPending) guard(() -> onFrame(m));
            };
            // What Window.addOnFrameMetricsAvailableListener calls on its decor view. The shade has no Window, and with
            // none passed no timing ever arrived, so a stand-in is made and kept: the observer holds it only weakly.
            frameWindow = (android.view.Window) XposedHelpers.newInstance(
                    XposedHelpers.findClass("com.android.internal.policy.PhoneWindow", null), getContext());
            View root = getRootView();
            XposedHelpers.callMethod(root, "addFrameMetricsListener",
                    new Class<?>[] {android.view.Window.class, android.view.Window.OnFrameMetricsAvailableListener.class, Handler.class},
                    frameWindow, listener, main);
            frameObserver = listener;
            frameRoot = root;
            frameListeners++;
        } catch (Throwable t) {
            frameObserver = null;
            Hook.log("frame stages not measured: " + t);
        }
    }

    private void onFrame(android.view.FrameMetrics m) {
        long total = m.getMetric(android.view.FrameMetrics.TOTAL_DURATION);
        renderedFrames++;
        if (total > FRAME_BUDGET_NS) {
            renderedSlow++;
            for (int i = 0; i < STAGES.length; i++) slowStages[i] += stage(m, STAGES[i]);
        }
        if (total <= worstFrameNs) return;
        worstFrameNs = total;
        double[] ms = new double[STAGES.length];
        for (int i = 0; i < ms.length; i++) ms[i] = stage(m, STAGES[i]);
        worstFrame = String.format(Locale.ROOT, "%.1f ms: ", total / 1e6) + stages(ms);
    }

    /** Every view in a tree, the tree root counted. */
    private static int countViews(View v) {
        int n = 1;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countViews(g.getChildAt(i));
        }
        return n;
    }

    private static double stage(android.view.FrameMetrics m, int id) {
        return m.getMetric(id) / 1e6;
    }

    private void die() {
        // The live blur set on the shade window would stay behind the stock panel.
        if (liveRadius > 0) {
            liveOn = false;
            guard(() -> applyLiveBlur(0f));
        }
        dead = true;
        interactive = false;
        setVisibility(GONE);
        showStock();
        resetStatusRow();
    }

    private void update() {
        holdInPlace();

        Object adapter = Hook.adapter;
        float fraction = adapter == null ? 0f : Logic.clamp(flowNumber(adapter, "expansionFraction"));
        // One UI 8 running its old View panel never moves the compose adapter's fraction: the panel stayed shut over an
        // empty blurred shade. QSImpl's position is read there.
        if (Hook.oneUi8 && Hook.qsExpansion >= 0f) fraction = Math.max(fraction, Logic.clamp(Hook.qsExpansion));
        // One UI 8 keeps fewer of these on the adapter: its detail only as _detailVisible, its edit mode on the scene.
        // A field a build lacks reads as false.
        Object scene = Hook.sceneViewModel();
        boolean stockFlows = adapter != null && (flowTrue(adapter, "detailVisible") || flowTrue(adapter, "_detailVisible")
                || flowTrue(adapter, "legacyDetailVisible") || flowTrue(adapter, "legacyCustomizerVisible")
                || flowTrue(adapter, "editMode") || scene != null && flowTrue(scene, "editMode"));
        if (!stockFlows) Hook.detailClosing = false;
        long now = SystemClock.uptimeMillis();
        if (stockFlows && !lastStockFlows) stockFlowsSince = now;
        lastStockFlows = stockFlows;
        if (Hook.detailClosing && now - stockFlowsSince < STOCK_CLOSE_GRACE_MS) Hook.detailClosing = false;
        // A detail reports closing before these flows follow, and the stock panel shows in between.
        boolean stockScreen = stockFlows && !Hook.detailClosing;

        // Return to our panel as soon as the stock detail or editor closes.
        if (stockScreen) {
            if (!sawStockScreen) {
                stockScreenSince = now;
                main.postDelayed(this::tick, STOCK_SCREEN_DELAY_MS + 1);
            }
            sawStockScreen = true;
        } else if (sawStockScreen) {
            sawStockScreen = false;
            override = false;
        } else if (override && now - overrideSince >= STOCK_SCREEN_TIMEOUT_MS) {
            override = false;
        }
        if (fraction <= 0.001f) override = false;

        boolean split = Hook.splitEnabled();
        // The quick settings position stays near full until late in a close, while the background has
        // already gone. With separate pages, the shade position is the one that matches what is seen.
        if (split && !locked()) fraction = Hook.shadeFraction(fraction);
        boolean qsState = Hook.isControlsPageState();
        boolean useStock = adapter == null || Hook.host == null || override || stockScreen || !supportedScreen();
        boolean pageSliding = Hook.isSliding();
        // Outside a slide a page change must hold for a moment: as a slide ends the shade can report the
        // old page for a frame, which sent the panel back and out again.
        boolean rawPage = Logic.onControlPage(split, qsState);
        if (rawPage != pendingPage) {
            pendingPage = rawPage;
            pendingPageSince = now;
            if (!pageSliding) main.postDelayed(this::tick, PAGE_SETTLE_MS + 1);
        }
        if (pageSliding || fraction <= 0.5f || now - pendingPageSince >= PAGE_SETTLE_MS) page = rawPage;
        boolean sliding = slide.running;
        // Stays up during a slide, because the panel leaves sideways and not by flying back up. While a slide
        // in waits for the panel to be shown it stays hidden, so it never flies in from the top instead.
        // Swiping down from the notifications to the controls: the controls come with the swipe, so a light one shows
        // nothing. Following Samsung's half-way page decision, the whole panel showed as soon as it was passed.
        float down = Hook.downToControls();
        float target = useStock ? 0f : down >= 0f ? down : sliding ? (slide.away ? 0f : 1f)
                : slide.waitingToSlideIn() ? 0f : Logic.revealTarget(fraction, page);
        logState(split, qsState, fraction, useStock);

        if (target > 0f && !open) onOpen();
        else if (target <= 0f && open) onClose();

        // Also while sliding back in: refusing touches then let them through to Samsung's hidden panel underneath,
        // whose brightness slider sat where a moved volume slider now is.
        interactive = Logic.takesTouches(fraction, target) && (!sliding || slide.target == 1f);
        // A pull ends with the panel's touches, should the shade start to close or slide under the finger.
        if (!interactive && (pulling || pullArmed)) {
            pulling = pullArmed = false;
            releasePull();
        }
        whenSettled();
        if (target > 0f && getVisibility() != VISIBLE) setVisibility(VISIBLE);

        // The opening follows the finger: a flick plays it quicker, a slow pull at its own pace.
        long nowNs = System.nanoTime();
        if (open && !closing && fraction > lastFraction && nowNs - lastFractionAt > 4_000_000L) {
            float pace = Logic.openPace((fraction - lastFraction) / ((nowNs - lastFractionAt) / 1e9f));
            if (pace > openPace) openPace = pace;
        } else if (open && closing && fraction < lastFraction && nowNs - lastFractionAt > 4_000_000L) {
            float pace = Logic.openPace((lastFraction - fraction) / ((nowNs - lastFractionAt) / 1e9f));
            if (pace > closePace) closePace = pace;
        }
        lastFraction = fraction;
        lastFractionAt = nowNs;

        boolean nowClosing = Logic.closing(closing, target, turnFrom);
        if (nowClosing != closing) {
            closing = nowClosing;
            turnFrom = target;
            closeRide.to(closing ? 1f : 0f);
            if (closing) closePace = 1f;
            else {
                // Turned back mid-close: the still picture comes back whole, and the tiles show what they reported.
                Hook.fadeShadeBlur(1f - Logic.clamp(peek.value()));
                releaseHeld();
            }
        } else {
            turnFrom = closing ? Math.min(turnFrom, target) : Math.max(turnFrom, target);
        }
        // Samsung only shows or hides its still blurred picture: left whole as the panel went, it blurred the bare
        // screen until the shade had shut. It fades as the shade shuts instead: with the shade, not the panel, which
        // also goes as the notifications page comes, where the blur faded away with it.
        if (closing && stillBehind()) Hook.fadeShadeBlur(Logic.clamp(fraction) * (1f - Logic.clamp(peek.value())));
        // A menu or the player open as the shade closes goes with it: they stood in full until the shade was shut, and
        // only then shrank back into a card that had already gone.
        float overlays = closing ? Logic.clamp(target * 2f) : 1f;
        if (sheet.getAlpha() != overlays) sheet.setAlpha(overlays);
        if (player.getAlpha() != overlays) player.setAlpha(overlays);
        boolean allDown = stepRows(target, SystemClock.uptimeMillis());
        if (target <= 0f && allDown && getVisibility() != INVISIBLE) setVisibility(INVISIBLE);

        // Hidden even while closed: the shade position arrives a frame late, so hiding it only once the
        // shade had opened let its coloured tiles flash at the start of every pull. For a detail screen it
        // shows only when the detail has covered the main stock panel, which must never be seen.
        boolean stockAlways = adapter == null || Hook.host == null || !supportedScreen();
        boolean stockShown = stockAlways || (stockScreen && now - stockScreenSince >= STOCK_SCREEN_DELAY_MS);
        // Back in as soon as a stock screen is wanted, so it has built itself by the time it shows.
        stockNeeded = stockAlways || stockScreen;
        if (stockNeeded) parkStock(false);
        if (stockShown) stockValue.to(1f);
        else stockValue.snap(0f);
        setStockHidden(!stockShown);
        // Every frame, because Samsung sets this alpha itself as the shade moves.
        float stockAlpha = Logic.clamp(stockValue.value());
        for (View v : stock) {
            if (v.getAlpha() != stockAlpha) v.setAlpha(stockAlpha);
        }
        if (header8 != null) {
            float headerAlpha = Math.max(stockAlpha, page ? 0f : 1f);
            if (header8.getAlpha() != headerAlpha) {
                header8.setAlpha(headerAlpha);
                header8.setImportantForAccessibility(headerAlpha > 0f
                        ? IMPORTANT_FOR_ACCESSIBILITY_AUTO : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
        }
        swapStatusRow();
        if (interactive && page && !stockNeeded && !locked()) showStatusRow();
    }

    private boolean statusRowLogged;

    /**
     * Samsung hides its status row, the carrier and the icons, while it takes its own quick panel to be away or its
     * tile editor to be open. With that panel parked under ColorCC's, those flags could stay set, and some had no status
     * row on any pull. Shown again while ColorCC shows; Samsung sets it again on its next change of state.
     */
    private void showStatusRow() {
        View row = statusRow;
        if (!statusRowLogged) {
            // Once a run, whatever is found: what hides the row on the phones that lose it is not yet known.
            statusRowLogged = true;
            if (row == null) {
                Hook.log("status row: not found");
            } else {
                int[] at = new int[2];
                row.getLocationOnScreen(at);
                View up = row.getParent() instanceof View ? (View) row.getParent() : null;
                Hook.log("status row: visibility " + row.getVisibility() + ", alpha " + row.getAlpha() + ", moved "
                        + row.getTranslationY() + ", at " + at[1] + ", " + row.getWidth() + "x" + row.getHeight() + ", shown "
                        + row.isShown() + (up == null ? "" : ", parent " + up.getClass().getSimpleName() + " alpha "
                        + up.getAlpha() + " visibility " + up.getVisibility()));
            }
        }
        if (row == null) return;
        if (row.getVisibility() == INVISIBLE) row.setVisibility(VISIBLE);
        // Faded out by Samsung with a shade it takes as not open: the shade is open, so the row shows.
        if (row.getAlpha() < 1f) row.setAlpha(1f);
    }

    private View stockPage() {
        if (stockPage == null || !stockPage.isAttachedToWindow()) {
            stockPage = null;
            // The Compose panel wherever it is among them, else the first one shown: One UI 8 has several, some gone.
            for (View v : stock) {
                // One UI 8 can run its old View panel with the compose root gone: a page that never shows.
                if (Hook.oneUi8 && v.getVisibility() == GONE) continue;
                stockPage = composeIn(v);
                if (stockPage != null) break;
            }
            for (View v : stock) {
                if (stockPage == null && v.getVisibility() == VISIBLE) stockPage = v;
            }
            if (stockPage == null && !stock.isEmpty()) stockPage = stock.get(0);
        }
        return stockPage != null ? stockPage : container;
    }

    /** One UI 9.5's header: its date and buttons row is SecClockDateContainerRoot (9.0 has a plain layout there). */
    private boolean clockDateIn(View header) {
        int id = getResources().getIdentifier("quick_qs_date_buttons", "id", "com.android.systemui");
        View row = id == 0 ? null : header.findViewById(id);
        return row != null && row.getClass().getSimpleName().equals("SecClockDateContainerRoot");
    }

    private static View composeIn(View v) {
        if (v.getClass().getName().equals("androidx.compose.ui.platform.AndroidComposeView")) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = composeIn(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    // Samsung moves the container up and down as the shade opens and closes, which dragged the whole panel with
    // it and hid its animations, so that is cancelled out. Sideways it rides Samsung's page, as FluidMotion's
    // pieces ride the stock page: a slide then follows the finger, and a quick turn back travels instead of snapping.
    private void holdInPlace() {
        if (getVisibility() != VISIBLE) return;
        int top = 0, left = 0;
        for (View v = container; v != null; ) {
            top += v.getTop();
            left += v.getLeft();
            ViewParent parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        container.getLocationOnScreen(containerAt);
        // Closing rides the shade up with the finger, so a slow swipe up no longer looks stuck in place. The
        // blend is a spring, so turning between opening and closing never jumps.
        heldTop = top - containerAt[1];
        // Sideways only during a page slide: on the lock screen Samsung brings its page in from the side, and the
        // panel came in right to left with it, as if it were switching pages.
        heldX = slide.running || Hook.isSliding() ? 0f : left - containerAt[0];
        applySheet();
    }

    /**
     * The panel's own pose: where it is held, and on a page swipe its move, as one liquid sheet: its front edge goes
     * with the page and its back edge trails on a looser spring, so it stretches out as it moves, thinning a little,
     * and draws together with a wobble as it stops. Layered through the swipe, so each frame puts one picture on screen.
     */
    private void applySheet() {
        float page = slide.running ? slide.page() : 1f;
        float smear = 0f, left = 0f;
        if (slide.running) {
            int screen = getRootView().getWidth();
            float front = slide.sideAt(page, screen), back = slide.sideAt(slide.tail(), screen);
            smear = Math.min(Math.abs(front - back), MAX_SMEAR * getWidth());
            left = front <= back ? front : front - smear;
        }
        float spread = smear / Math.max(1, getWidth());
        // From its left edge, so its stretch is placed by that edge.
        if (getPivotX() != 0f) setPivotX(0f);
        setScaleX(1f + spread);
        setScaleY(1f - 0.25f * spread);
        setAlpha(SideSlide.alphaAt(page));
        setTranslationX(heldX + left);
        setTranslationY(heldTop * (1f - closeRide.value()));
        // Not with the buttons above the panel's top: a layer is cut at the panel's edge, and through the swipe from the
        // notifications only the lower rims of the pencil and gear showed, the rest coming as it ended.
        boolean layered = slide.running && buttonsLift == 0f;
        if (layered != sheetLayered) {
            sheetLayered = layered;
            setLayerType(sheetLayered ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
        }
    }

    /** Faded whole, it is drawn into a layer cut at its edge too: not while the buttons stand above it. */
    @Override public boolean hasOverlappingRendering() {
        return buttonsLift == 0f;
    }
    /**
     * ColorOS has the edit and settings buttons at the very top and the carrier and status icons below them. Samsung
     * draws that status row itself, so while the panel shows the row is moved down into the buttons' row and the
     * buttons go up into its place. It follows the pencil's fade, so it moves with every open, close and page slide.
     */
    private void swapStatusRow() {
        float lift = column.getScrollY() - buttonsLift;
        if (headerRow.getTranslationY() != lift) headerRow.setTranslationY(lift);
        if (statusRow != null && (statusRow.getTranslationY() != 0f || statusRow.getScaleX() != 1f || statusRow.getScaleY() != 1f)) {
            statusRow.setTranslationY(0f);
            statusRow.setScaleX(1f);
            statusRow.setScaleY(1f);
        }
        StatusBarTransitionHelper.apply(this);
    }

    /** The status row's left and right groups (carrier, icons), each moved back toward its edge as the row grows. */
    private List<View> statusSides;

    /**
     * Grown from its middle, the carrier name went past the pencil's left edge and the icons past the gear's right
     * (user screenshot): each side group moves in by what the growth pushed its outer edge out, so the edges stay.
     */
    private void keepStatusEdges(float size) {
        if (statusSides == null) {
            statusSides = new ArrayList<>();
            collectSides(statusRow);
            StringBuilder names = new StringBuilder();
            for (View v : statusSides) names.append(' ').append(v.getClass().getSimpleName()).append('@').append(v.getLeft()).append('+').append(v.getWidth());
            Hook.log("status row sides kept at the edges:" + (names.length() == 0 ? " none found" : names));
        }
        float c = statusRow.getWidth() / 2f;
        for (View v : statusSides) {
            float left = 0f;
            for (View p = v; p != statusRow && p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) left += p.getLeft();
            float edge = left + v.getWidth() / 2f < c ? left : left + v.getWidth();
            v.setTranslationX((c - edge) * (1f - 1f / size));
        }
    }

    /** Groups narrower than most of what holds them, searched down through the full-width ones. */
    private void collectSides(View v) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            if (child.getVisibility() != VISIBLE || child.getWidth() == 0) continue;
            if (child.getWidth() < g.getWidth() * 0.7f) statusSides.add(child);
            else collectSides(child);
        }
    }

    /** How much larger the status row is drawn under the buttons. */
    private static final float STATUS_GROW = 0.1f;

    private boolean statusOverwriteLogged;

    private void resetStatusRow() {
        if (statusRow != null) {
            statusRow.setTranslationY(0f);
            statusRow.setScaleX(1f);
            statusRow.setScaleY(1f);
            statusRow.setTransitionAlpha(1f);
        }
        if (statusSides != null) for (View v : statusSides) v.setTranslationX(0f);
        statusSides = null;
        shownStatusShift = 0f;
        statusSearched = false;
        statusRow = statusCarrier = null;
    }

    private float loggedShift = -1f;
    /** How far the buttons' row goes up in the swap. */
    private float buttonsLift;

    /** How far the status row and the buttons' row trade places, from where each is laid out. 0 if they cannot. */
    private float statusShift() {
        // Sideways the buttons stay in their row: a lift left from upright put them on the status row.
        if (twoPane || landscape()) {
            buttonsLift = 0f;
            return 0f;
        }
        if (!statusSearched) {
            statusSearched = true;
            int id = getResources().getIdentifier("split_shade_status_bar", "id", "com.android.systemui");
            int carrierId = getResources().getIdentifier("carrier_group", "id", "com.android.systemui");
            statusRow = id == 0 ? null : getRootView().findViewById(id);
            statusCarrier = statusRow == null || carrierId == 0 ? null : statusRow.findViewById(carrierId);
            if (statusCarrier == null) Hook.log("status row not found, the buttons stay below it");
        }
        if (statusCarrier == null || statusCarrier.getHeight() == 0 || headerRow.getHeight() == 0) return 0f;
        float rowCentre = layoutTop(statusCarrier) + statusCarrier.getHeight() / 2f;
        int buttonsTop = layoutTop(headerRow);
        float shift = buttonsTop + headerRow.getHeight() / 2f - rowCentre;
        // They trade places whole, the buttons up into the status row's place. Above the panel's own top, as on the
        // user's phone (panel top 169), taps there go to Samsung's container, which hands them on (headerTouch).
        boolean swap = shift > dp(8) && buttonsTop - shift >= 0;
        float result = swap ? shift : 0f;
        buttonsLift = result;
        if (Math.abs(result - loggedShift) >= 1f) {
            loggedShift = result;
            Hook.log("status row swap " + Math.round(shift) + " px, buttons top " + buttonsTop + ", panel top "
                    + layoutTop(this) + (swap ? "" : ", not done"));
        }
        return result;
    }

    /** The pencil or gear a touch above the panel went down on, which gets the rest of it. */
    private View headerTarget;

    /**
     * A touch reaching Samsung's shade container (Hook): one going down on the pencil or gear where they stand above
     * the panel's own top is handed to that button, and so is the rest of it. Returns whether it was taken.
     */
    private boolean headerTouchLogged;

    boolean headerTouch(MotionEvent e) {
        if (LandscapeHelper.handleShadeTouch(this, e)) return true;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            headerTarget = null;
            if (!open || !interactive || getVisibility() != VISIBLE || buttonsLift == 0f) return false;
            int[] at = new int[2];
            getLocationOnScreen(at);
            if (e.getRawY() >= at[1]) return false;
            for (View b : new View[] {pencil, gear}) {
                b.getLocationOnScreen(at);
                if (b.getAlpha() > 0.5f && e.getRawX() >= at[0] && e.getRawX() < at[0] + b.getWidth()
                        && e.getRawY() >= at[1] && e.getRawY() < at[1] + b.getHeight()) {
                    headerTarget = b;
                }
            }
            if (headerTarget != null && !headerTouchLogged) {
                headerTouchLogged = true;
                Hook.log("tap on the " + (headerTarget == pencil ? "pencil" : "gear") + " above the panel taken at the shade window");
            }
        }
        View target = headerTarget;
        if (target == null) return false;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) headerTarget = null;
        // In the button's own coordinates, so its press and click work as for a touch that reached it.
        int[] at = new int[2];
        target.getLocationOnScreen(at);
        MotionEvent local = MotionEvent.obtain(e);
        local.setLocation(e.getRawX() - at[0], e.getRawY() - at[1]);
        target.dispatchTouchEvent(local);
        local.recycle();
        return true;
    }

    /** Where a view is laid out in its window, without any movement applied on top. */
    private static int layoutTop(View view) {
        int top = 0;
        for (View v = view; v != null; ) {
            top += v.getTop();
            ViewParent parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        return top;
    }

    /**
     * Back, by key or gesture: a menu, the player or the editor closes first, as a stock tile detail does, and only
     * then the shade. Back in the editor drops the changes, as the cross does: kept as Done keeps them, leaving
     * without Done still saved what was moved. Returns whether it was taken.
     */
    boolean handleBack() {
        if (dead || !open) return false;
        if (editor.active) {
            Hook.log("back closes the editor without saving");
            guard(() -> editor.close(false));
            return true;
        }
        if (sheet.tile != null || sheet.volumesOpen || sheet.brightnessOpen || sheet.outputOpen) {
            Hook.log("back closes a menu");
            guard(sheet::close);
            return true;
        }
        if (player.opened) {
            Hook.log("back closes the player");
            guard(player::close);
            return true;
        }
        // Still on its way back: a second back, as a gesture can send, closed the whole shade mid-way and broke it.
        if (sheet.getVisibility() == VISIBLE || player.getVisibility() == VISIBLE || editor.getVisibility() == VISIBLE) {
            Hook.log("back while a menu closes, kept");
            return true;
        }
        return false;
    }

    /** Whether ColorCC is what the shade shows, so the shade's close can be slowed for it. */
    boolean showing() {
        return open && !dead;
    }

    /** From the shade, for the page slide, which starts and stops with the shade as FluidMotion's does. */
    void onShadeExpansion(float fraction) {
        if (dead) return;
        FluidMotion.onShadeExpansion(this, fraction);
        guard(() -> slide.onExpansion(fraction));
        guard(() -> applyLiveBlur(fraction));
    }

    /**
     * The shade pulled past fully open by the finger as it opens: the panel gives as it does to a pull once open,
     * stretching like a rubber sheet, as iOS's does. The shade measures it in pixels while it tracks the finger.
     */
    void onOverExpansion(float pixels, boolean fromFinger) {
        // A pull on the open panel drives the same spring from its own touches.
        if (dead || !open || pulling) return;
        if (fromFinger && pixels > 0f) {
            overPulling = true;
            dragPull(Logic.rubber(pixels, dp(PULL_LIMIT)), SystemClock.uptimeMillis());
        } else if (overPulling) {
            overPulling = false;
            releasePull();
        }
    }

    /** The pull where the finger has it, its speed kept. */
    private void dragPull(float value, long at) {
        long dt = at - pullAt;
        // Some events come twice: a repeat with no time between is skipped. After a pause the finger was still.
        if (dt > 0) {
            pullSpeed = dt > 100 ? 0f : 0.6f * pullSpeed + 0.4f * (value - pull.value()) * 1000f / dt;
            pullAt = at;
        }
        pull.snap(value);
    }

    /** Let go: the panel carries on at the finger's speed and eases back from it, not from a standstill. */
    private void releasePull() {
        float most = dp(6000);
        pull.to(0f);
        pull.kick(Math.max(-most, Math.min(most, pullSpeed)));
        pullSpeed = 0f;
    }

    /**
     * Whether the shade's background is a live blur of what lies behind, set here as Samsung's own window blur sets
     * it on phones that use one: a video behind keeps moving through the glass, as sharp as the screen. Samsung's
     * still picture is skipped then. Not on the lock screen, which draws its own wallpaper, nor where the phone has
     * blur turned off, nor where Samsung's live blur already runs.
     */
    boolean liveBackground() {
        if (dead || liveBroken || !replacesStockGrid() || Hook.samsungLive() || keyguard.isKeyguardLocked()) return false;
        android.view.WindowManager wm = getContext().getSystemService(android.view.WindowManager.class);
        return wm != null && wm.isCrossWindowBlurEnabled() && phoneBlursLive();
    }

    /**
     * Samsung's own switch for a live shade blur on this phone (QpRune.QUICK_PANEL_BLUR_DEFAULT, from the floating
     * feature for 3D surface transitions); without it Samsung makes a still picture. A tester's phone there drew nothing
     * for ColorCC's live blur, with no error, and the screen showed through sharp.
     */
    private boolean phoneBlursLive() {
        if (blursLive == null) {
            try {
                blursLive = XposedHelpers.getStaticBooleanField(XposedHelpers.findClass("com.android.systemui.QpRune",
                        getContext().getClassLoader()), "QUICK_PANEL_BLUR_DEFAULT");
            } catch (Throwable t) {
                // Not on this build: as before, cross window blur alone decides.
                blursLive = true;
                Hook.log("Samsung's live blur switch not read: " + t);
            }
            Hook.log("Samsung's live shade blur on this phone: " + blursLive
                    + (blursLive ? "" : ", so ColorCC's own live blur is off and Samsung's still picture stays"));
        }
        return blursLive;
    }

    private Boolean blursLive;

    /** The live blur's strength, following the shade as it opens, as Samsung's own follows it. */
    private void applyLiveBlur(float fraction) {
        // Decided once a pull, as the shade starts to open, so it agrees with Samsung's skipped picture.
        if (fraction > 0f && lastExpansion <= 0f) {
            liveOn = liveBackground();
            guard(this::wholeBackground);
            // Only on the control centre's own pages: on the lock screen the shade stands open and nothing falls in.
            if (!locked()) {
                blurArrive.snap(0f);
                blurArrive.to(1f);
            }
            // Notification cards in glass need this pull's screen behind them as the panel does, whichever page opens,
            // and so does a notifications page whose background is ColorCC's live picture.
            if (Hook.notifGlass || Hook.footerGlass || stillBehind()) {
                Glass.noteRoot = noteStack();
                if (gpuWorks && Glass.bending()) Glass.staleBackdrop();
                quickCapture = true;
                guard(this::captureBackdrop);
            }
            pullStartedAt = SystemClock.uptimeMillis();
            pullLogged = false;
        }
        // Shut: the still picture shows the screen as it was, and waits for the next pull's own.
        else if (fraction <= 0f && lastExpansion > 0f) Hook.staleShadeBlur();
        // Evidence for a slow pull that seemed to open at once: the cards follow the shade, so how far behind it the
        // background's blur was when the shade got there.
        if (!pullLogged && fraction >= 0.999f && pullsLogged < 6) {
            pullLogged = true;
            pullsLogged++;
            Hook.log("pull: shade open in " + (SystemClock.uptimeMillis() - pullStartedAt) + " ms on the "
                    + (page ? "controls" : "notifications") + (locked() ? " (locked)" : "") + ", background "
                    + (liveOn ? "ColorCC live blur" : Hook.samsungLive() ? "Samsung live blur at " + Hook.blurCurve() : "still picture")
                    + "; " + Hook.backgroundState() + ", window blur " + (windowBlurUsable() ? "on" : "off"));
        }
        lastExpansion = fraction;
        // A brightness drag clears it, blur and dim alike, to show the screen as it is.
        float clear = (1f - Logic.clamp(peek.value())) * Logic.clamp(blurArrive.value());
        // In steps of two design units and eight levels of dim: each change is a window update, and one per pixel
        // of radius sent over a hundred during every opening.
        int step = Math.max(1, dp(2));
        int radius = liveOn ? Math.round(dp(Logic.level(LIVE_BLUR, blur, blurCustom)) * Logic.clamp(fraction) * clear / step) * step : 0;
        // The dim fades with the blur: at full strength with a last one-pixel radius it flashed as the shade shut.
        int dim = radius < 1 ? 0 : (Math.round((LIVE_DIM >>> 24) * clear * Logic.clamp(fraction)) & ~7) << 24;
        if (radius == liveRadius && dim == liveDim) return;
        liveRadius = radius;
        liveDim = dim;
        try {
            ClassLoader cl = getContext().getClassLoader();
            Object info = null;
            if (radius > 0) {
                Object builder = XposedHelpers.newInstance(XposedHelpers.findClass("android.view.SemBlurInfo$Builder", cl), 0);
                XposedHelpers.callMethod(builder, "setRadius", radius);
                // Dimmed a little, as Samsung's picture was, so white text stays readable over a bright screen.
                XposedHelpers.callMethod(builder, "setBackgroundColor", dim);
                info = XposedHelpers.callMethod(builder, "build");
            }
            XposedHelpers.callMethod(getRootView(), "semSetBlurInfo",
                    new Class<?>[] {XposedHelpers.findClass("android.view.SemBlurInfo", cl)}, info);
            liveFailures = 0;
        } catch (Throwable t) {
            // One failure, such as a window not ready yet, turned the live blur off until SystemUI restarted, and the
            // background was Samsung's still picture from then on: only three in a row do now.
            liveBroken = ++liveFailures >= 3;
            liveOn = false;
            Hook.log("live background failed" + (liveBroken ? " three times, Samsung's still picture stays" : ", tried again next pull")
                    + ": " + t);
        }
    }

    /** Light from above, wherever the phone points: as it tilts, the shine slides round the glass, as on iOS. */
    private void onTilt(float[] g) {
    }

    /** Follows the phone's tilt only while the panel is open, so it costs nothing otherwise. */
    private void watchTilt(boolean on) {
    }

    /** Every element shown or hidden at once, as a page slide lands or starts: no reveal plays. */
    private void setReveal(float value) {
        boolean shown = value >= 1f;
        for (Body b : staticBodies) b.place(shown);
        for (Body b : tileBodies) b.place(shown);
    }

    private float shortSide() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return Math.min(m.widthPixels, m.heightPixels);
    }

    /** One frame of the reveal model; true once every element is gone. */
    private boolean stepRows(float target, long now) {
        boolean down = true;
        for (List<Body> bodies : java.util.Arrays.asList(staticBodies, tileBodies)) {
            for (Body b : bodies) {
                float start, span;
                if (closing) {
                    span = CLOSE_SPAN;
                    start = 1f - span - CLOSE_STEP * (lastRow - (b.header ? -1 : b.row));
                } else {
                    span = STAGGER_SPAN;
                    start = b.header ? 0f : STAGGER_START + STAGGER_STEP * b.row;
                }
                b.follow(Logic.clamp((target - start) / span));
                down &= b.drop.value() <= 0.004f && !b.drop.running();
            }
        }
        return target <= 0f && down;
    }

    /** Each element's row from the top, by where it sits, and whether it is in the header. After every layout. */
    private void assignRows() {
        List<Float> tops = new ArrayList<>();
        List<Body> all = new ArrayList<>(staticBodies);
        all.addAll(tileBodies);
        for (Body b : all) {
            b.header = false;
            for (ViewParent p = b.view.getParent(); p instanceof View; p = p.getParent()) {
                if (p == headerRow) b.header = true;
            }
            if (!b.header) tops.add(b.piece.topY);
        }
        java.util.Collections.sort(tops);
        List<Float> rows = new ArrayList<>();
        for (float t : tops) {
            if (rows.isEmpty() || t - rows.get(rows.size() - 1) > dp(24)) rows.add(t);
        }
        lastRow = 0;
        for (Body b : all) {
            if (b.header) continue;
            int row = 0;
            for (int i = 0; i < rows.size(); i++) {
                if (b.piece.topY >= rows.get(i) - dp(24)) row = i;
            }
            b.row = Math.min(23, row);
            b.in = Logic.Spring.of(IN_S + IN_STEP_S * b.row, IN_BOUNCE);
            lastRow = Math.max(lastRow, b.row);
        }
    }

    // Logged on change only: this is the evidence needed when something misbehaves on a device.
    private void logState(boolean split, boolean qsState, float fraction, boolean useStock) {
        int bucket = fraction <= 0f ? 0 : fraction >= 1f ? 1 : 2;
        int key = (split ? 1 : 0) | (qsState ? 2 : 0) | (useStock ? 4 : 0) | bucket << 3;
        if (key == lastLogKey) return;
        lastLogKey = key;
        String shown = bucket == 0 ? "0" : bucket == 1 ? "1" : "mid";
        Hook.log("split=" + split + " qsState=" + qsState + " fraction=" + shown + " stock=" + useStock);
    }

    private void showStock() {
        parkStock(false);
        stockValue.snap(1f);
        setStockHidden(false);
    }

    /** Samsung's own quick panel, taken out of the shade while ColorCC stands in for it, and where each piece was. */
    private final List<View> parkedViews = new ArrayList<>();
    private final List<ViewGroup> parkedIn = new ArrayList<>();
    /** Where each sat among its parent's children: One UI 8's scroll view goes back under the header, not over it. */
    private final List<Integer> parkedAt = new ArrayList<>();
    private boolean stockNeeded;

    /**
     * Takes Samsung's quick panel's compose view out of the shade while the shade is shut, and puts it back the moment a
     * stock screen is wanted. Hidden only by its alpha, it still built, laid out and drew itself as the shade opened,
     * which is why every control centre opening stalled for 35 to 50 ms a frame at its start, whatever this panel drew,
     * while the notifications, which do not show it, opened at 120 frames a second. Out of the window it does nothing;
     * Samsung keeps its own reference to it, and Compose builds it again when it is back.
     */
    private void parkStock(boolean park) {
        if (!park) {
            for (int i = 0; i < parkedViews.size(); i++) {
                ViewGroup root = parkedIn.get(i);
                // Samsung may have made a new one meanwhile, as after a theme change: then the old one stays out.
                if (parkedViews.get(i).getParent() == null && root.isAttachedToWindow() && composeChild(root) == null) {
                    root.addView(parkedViews.get(i), Math.min(parkedAt.get(i), root.getChildCount()));
                }
            }
            if (goneView != null) {
                goneView.setVisibility(goneWas);
                goneView = null;
                Hook.log("stock quick panel put back");
            }
            if (!parkedViews.isEmpty()) Hook.log("stock quick panel put back");
            parkedViews.clear();
            parkedIn.clear();
            parkedAt.clear();
            return;
        }
        boolean was = stockParked();
        for (View v : stock) {
            if (!(v instanceof ViewGroup)) continue;
            View compose = composeChild((ViewGroup) v);
            // One UI 8's old View panel has no compose view: its scroll view, hidden only by alpha, still laid out and
            // drew every frame (tester log: open FAIL, every frame over 16.7 ms, anim 10 layout 6 draw 8 ms, ColorCC 0.2).
            // It is set GONE, not taken out: Samsung's page animator does nothing while its SecQSPanel is off the window
            // (isThereNoView), so the notifications stayed over the controls or blank, and the slide's blur never ran.
            if (compose == null && Hook.oneUi8 && v.getClass().getSimpleName().equals("NonInterceptingScrollView")
                    && v.getParent() == container) {
                if (goneView == null) {
                    goneWas = v.getVisibility();
                    goneView = v;
                }
                v.setVisibility(View.GONE);
                continue;
            }
            if (compose == null || !(compose.getParent() instanceof ViewGroup)) continue;
            ViewGroup from = (ViewGroup) compose.getParent();
            parkedAt.add(from.indexOfChild(compose));
            from.removeView(compose);
            parkedViews.add(compose);
            parkedIn.add(from);
        }
        if (!was && stockParked()) Hook.log("stock quick panel parked" + (goneView != null ? " (One UI 8 scroll view gone, still attached)" : ""));
        markCollapsible();
    }

    /** One UI 8's scroll view, parked by GONE in place, and the visibility it had. */
    private View goneView;
    private int goneWas;

    /** Samsung's panel is out of the shade, so what it would say about touches is said here (Hook). */
    boolean stockParked() {
        return !parkedViews.isEmpty() || goneView != null;
    }

    /**
     * The shade takes a swipe up and closes only while Samsung's adapter says its panel is collapsible, which its tile
     * grid sets as it is composed. Parked, the grid never was, the flag kept its starting false, and a swipe up did not
     * close the control centre: so it is set here, for as long as the grid is out.
     */
    private void markCollapsible() {
        Object adapter = Hook.adapter;
        if (!stockParked() || adapter == null || noCollapsible) return;
        try {
            XposedHelpers.callMethod(XposedHelpers.getObjectField(adapter, "_isCollapsible"), "setValue", Boolean.TRUE);
        } catch (NoSuchFieldError e) {
            // One UI 8 has no such flag: its shade closes on a swipe up whatever the grid is.
            noCollapsible = true;
        } catch (Throwable t) {
            Hook.log("action failed: " + t);
        }
    }

    private static boolean noCollapsible;

    private static View composeChild(ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View c = root.getChildAt(i);
            if (c.getClass().getName().equals("androidx.compose.ui.platform.ComposeView")) return c;
        }
        return null;
    }

    private void setStockHidden(boolean hidden) {
        if (hidden == stockHidden) return;
        stockHidden = hidden;
        for (View v : stock) {
            v.setImportantForAccessibility(hidden
                    ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }
    }

    // Phone-sized screens and an unfolded Fold. Stock UI stays on tablets and any cover display a Flip shows apart.
    private boolean supportedScreen() {
        return (!large() || foldable)
                && getDisplay() != null && getDisplay().getDisplayId() == android.view.Display.DEFAULT_DISPLAY;
    }

    private static final int SOUND_PHONE = 0, SOUND_WIRED = 1, SOUND_BLUETOOTH = 2;

    /**
     * Where sound goes: the phone, headphones on a wire, or Bluetooth. shortcut: any Bluetooth audio counts as earbuds,
     * a speaker or car too; check the device's class if that shows wrong.
     */
    private int soundOut() {
        int out = SOUND_PHONE;
        for (android.media.AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case android.media.AudioDeviceInfo.TYPE_BLE_HEADSET:
                    return SOUND_BLUETOOTH;
                case android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case android.media.AudioDeviceInfo.TYPE_USB_HEADSET:
                    out = SOUND_WIRED;
                    break;
                default:
            }
        }
        return out;
    }

    /** The volume slider's glyph follows where the sound goes, as ColorOS's: earbuds while Bluetooth plays. */
    private final Drawable volumeSpeaker = Icons.speaker();
    private final Drawable volumeHeadphones = Icons.of(Icons.HEADPHONES);
    private final Drawable volumeEarbuds = Icons.earbuds();

    private void showSoundOut() {
        int out = soundOut();
        volume.setIcon(out == SOUND_BLUETOOTH ? volumeEarbuds : out == SOUND_WIRED ? volumeHeadphones : volumeSpeaker);
    }

    /** Earbuds connected or taken out while the shade is open change the glyph then, not on the next pull (user). */
    private final android.media.AudioDeviceCallback soundDevices = new android.media.AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] added) { guard(Panel.this::showSoundOut); }
        @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] removed) { guard(Panel.this::showSoundOut); }
    };

    private void onOpen() {
        long start = SystemClock.uptimeMillis();
        // Checked each pull: earbuds put in or taken out while the shade was shut.
        guard(this::showSoundOut);
        // Ten failed captures in a row (a protected video, the screen going off) stopped the glass for the rest of the
        // run, stuck on its last picture until SystemUI restarted: each pull tries again.
        if (backdropBroken) {
            backdropBroken = false;
            backdropFailures = 0;
            Hook.log("backdrop capture tried again after 10 failures");
        }
        wholeBackground();
        // New ground: what Samsung's shade gives the panel on an unfolded Fold.
        if (large()) {
            // The notifications beside may only show now, after the last layout.
            guard(this::arrange);
            Hook.log("open on the large screen: panel " + getWidth() + "x" + getHeight() + " in "
                    + container.getClass().getSimpleName() + " " + container.getWidth() + "x" + container.getHeight()
                    + ", " + (twoPane ? "two panes" : "one column") + ", page shown " + stockPage().isShown()
                    + ", room beside the notifications " + roomBesideNotes(getWidth()) + ", pane size " + paneScale);
        }
        openNow();
        // What the tiles reported since the last close began, shown as the panel comes in.
        releaseHeld();
        // Should anything have cleared it since the panel was parked.
        markCollapsible();
        HeaderLayoutHelper.healUnboundCards(this);
        logSlow("open", start);
    }

    /**
     * The background whole again for a new pull, whichever page it opens on. Done only as the controls showed, a pull
     * onto the notifications kept the last close's faded picture and strength until the controls were visited.
     */
    private void wholeBackground() {
        // Whatever a last brightness drag left, and Samsung's live blur told: set here alone, it kept the old strength.
        if (Hook.peekClear != 1f) {
            Hook.peekClear = 1f;
            guard(Hook::redoLiveBlur);
        }
        // The last pull's picture, hidden until this pull's comes, shows if none has come soon: Samsung can keep its
        // picture without making a new one, and the shade then had no background at all.
        main.postDelayed(() -> guard(Hook::freshenShadeBlur), STALE_PICTURE_MS);
        // Faded out by the last close, should Samsung show the same picture again.
        Hook.fadeShadeBlur(1f);
    }

    /** Evidence for lag: a step of the opening that held the main thread long enough to cost frames. */
    private void logSlow(String step, long start) {
        long took = SystemClock.uptimeMillis() - start;
        if (took >= 8) Hook.log(step + " took " + took + " ms" + (locked() ? " on the lock screen" : ""));
    }

    private boolean lockedNow;
    private long lockedReadAt = -1000L;

    /**
     * Whether the phone is locked. Read each frame, so asked of the system twice a second at most. On the lock screen
     * the shade stands fully open on the notifications page, so pulling the controls down is not a page change.
     */
    boolean locked() {
        long now = SystemClock.uptimeMillis();
        if (now - lockedReadAt > 500) {
            lockedNow = keyguard.isKeyguardLocked();
            lockedReadAt = now;
        }
        return lockedNow;
    }

    private void openNow() {
        LandscapeHelper.syncOrientationProfile(this);
        LandscapeHelper.adjustLandscapeLayout(this);
        // This runs inside the first frame of the pull, so slow system calls wait or go off the main thread.
        open = true;
        // A new pull holds still again, whatever the last close left behind, and starts at the top.
        closeRide.snap(0f);
        backdropSum = 0L;
        scroller.snap(0f);
        pager.home();
        // Each pull starts at its own pace, for the landing bounce, and from closed it reveals as ColorOS does.
        openPace = 1f;
        if (currentTiles.isEmpty()) syncTiles();
        setTilesListening();
        readControlsInBackground();
        // The last pull's backdrop stays until a new one comes, so frosted glass is frosted from the first frame:
        // cleared, it waited a second or two for the capture. Captured at once on every phone, small and quick, then
        // in full once the opening settles. Glass with nothing behind it draws white, which on a light background
        // showed bright white tiles for a second on phones that waited for the settle.
        main.removeCallbacks(releaseGpu);
        Glass.dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        // The screen is captured once the opening settles, and the last pull's picture serves until then. Captured
        // here, SurfaceFlinger drew the whole screen again on the GPU at the first frame and the new picture faded into
        // every glass surface for 180 ms, so a recording showed the opening near 55 fps with a 50 ms stall at its start,
        // the notifications at 120. Only glass with no picture yet, which would draw white, or a still picture that
        // ColorCC shows as the shade's own background, takes one now.
        // On the GPU a capture takes about 25 ms, so the glass waits for this pull's picture, put in at once with no
        // fade: with the last pull's, opened over another app, the outlines came in with the colours of the screen left
        // before, blue over a dark music app, and changed once the opening settled.
        boolean fresh = gpuWorks && Glass.bending();
        if (fresh) Glass.staleBackdrop();
        if (fresh || !Glass.bending() || stillBehind()) {
            quickCapture = true;
            guard(this::captureBackdrop);
        }
        settleWorkPending = true;
    }

    private void setTilesListening() {
        for (Bound b : bound) XposedHelpers.callMethod(b.tile, "setListening", this, true);
    }

    private void readControlsInBackground() {
        android.view.Display screen = getDisplay();
        new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            try {
                // The range the screen can reach now, which Samsung's bar spans; it moves with extra brightness.
                try {
                    Object info = XposedHelpers.callMethod(screen, "getBrightnessInfo");
                    float low = XposedHelpers.getFloatField(info, "brightnessMinimum");
                    float high = XposedHelpers.getFloatField(info, "brightnessMaximum");
                    if (high > low) {
                        brightMin = low;
                        brightMax = high;
                    }
                } catch (Throwable t) {
                    Hook.log("brightness range not read, 0 to 1 used: " + t);
                }
                float linear = (float) XposedHelpers.callMethod(display, "getBrightness", android.view.Display.DEFAULT_DISPLAY);
                int max = audio.getStreamMaxVolume(PANEL_STREAM);
                int level = audio.getStreamVolume(PANEL_STREAM);
                int mode = (int) XposedHelpers.callMethod(audio, "getRingerModeInternal");
                main.post(() -> guard(() -> {
                    if (!open) return;
                    brightness.setValue(Logic.toSlider(linear, brightMin, brightMax));
                    showRing(mode, level, max, false);
                }));
            } catch (Throwable t) {
                Hook.log("controls not read: " + t);
            }
        }, "ColorCC-read").start();
    }

    /**
     * Shows a new blur choice at once, on the shade's background and through the glass. Samsung otherwise keeps its
     * blurred picture until the shade fully closes, so a change in the editor showed nothing.
     */
    private void reblur() {
        if (!open) return;
        guard(Hook::reblur);
        // ColorCC's live blur takes the new strength at once. Only its own: setting the window's blur again where
        // Samsung's live blur runs cleared Samsung's, and the background vanished until the next pull.
        if (liveOn) {
            liveRadius = -1;
            guard(() -> applyLiveBlur(lastExpansion));
        }
        guard(this::captureBackdrop);
    }

    /** How many times smaller than the screen the capture is: half, so the glass shows a sharp picture, not blocks. */
    private static final int BACKDROP_SHRINK = 2;
    /** The pause between captures of a live backdrop, on top of the capture's own time. */
    // Four a second: twelve kept the screen being captured all the while the panel stood open, and budget phones lagged.
    private static final long LIVE_BACKDROP_MS = 250;
    private final ExecutorService backdropThread = Executors.newSingleThreadExecutor();
    private boolean backdropBusy;
    private boolean backdropAgain;
    /** The next capture is the quick one at the start of an opening: a quarter of the screen's size. */
    private boolean quickCapture;
    private long backdropSum;
    /** Set when the capture is not possible on this build, so it is not tried on every pull. */
    private boolean backdropBroken;
    /** Captures failed in a row: a protected video fails a few, which must not stop the background for good. */
    private int backdropFailures;
    /** The fastest a live backdrop follows the screen: thirty a second. */
    private static final long BACKDROP_FRAME_MS = 33;
    /**
     * The same for ColorCC's picture standing in for Samsung's still one: fifteen a second. Each swaps the whole shade
     * window's background, and at thirty the notifications page lagged.
     */
    private static final long STILL_FRAME_MS = 66;
    /** The backdrop's GPU blur, at the capture's size and at the soft copy's; the backdrop thread's only. */
    private GpuBlur gpu;
    private GpuBlur gpuSoft;
    private volatile boolean gpuWorks = true;
    /** The GPU blur is kept a while after a close, so the next pull's first capture does not wait to set it up. */
    private static final long GPU_KEEP_MS = 30000;
    private final Runnable releaseGpu = () -> backdropThread.execute(() -> {
        if (gpu == null) return;
        gpu.release();
        gpuSoft.release();
        gpu = gpuSoft = null;
    });
    private boolean backdropLogged;
    /** The blur radius whose detail was last logged. */
    private volatile float loggedBlur = -1f;

    /**
     * What lies behind the shade, for the glass rims to bend: captured and blurred as Samsung's own captured blur
     * does it, off the main thread. The rims draw unbent until it arrives, a few frames into the opening.
     */
    private void captureBackdrop() {
        if (backdropBroken) return;
        // The lock screen draws its wallpaper in the shade window itself, so nothing below it is the backdrop: the
        // wallpaper is. Cleared there instead, notification glass showed once, with the home screen's, then went plain.
        boolean locked = keyguard.isKeyguardLocked();
        // One at a time: a request while one runs is taken up as it ends.
        if (backdropBusy) {
            backdropAgain = true;
            return;
        }
        backdropBusy = true;
        backdropAgain = false;
        android.graphics.Point size = new android.graphics.Point();
        getDisplay().getRealSize(size);
        int displayId = getDisplay().getDisplayId();
        boolean wide = landscape();
        // The light blur leaves detail, which at half size the rims showed as blocks: it is captured at full size.
        // Frosted glass softens it to a twelfth anyway: a quarter is captured, so a live backdrop can keep pace.
        // The quick one at an opening is half size even for the light blur: a quarter showed blocky rims for a second.
        // On the GPU the quick one is no quicker smaller, and a size change set the blur up again: same size then.
        // On the GPU always a quarter: blurred by 27 units or more, it looks the same, and a full size capture took so
        // long that the rims trailed the screen and the opening showed the last pull's picture for a moment.
        int shrink = Glass.look == Glass.FROSTED || gpuWorks ? 4 : blur == 0 && !quickCapture ? 1 : BACKDROP_SHRINK;
        boolean quick = quickCapture;
        quickCapture = false;
        int w = (wide ? Math.max(size.x, size.y) : Math.min(size.x, size.y)) / shrink;
        int h = (wide ? Math.min(size.x, size.y) : Math.max(size.x, size.y)) / shrink;
        Context ctx = getContext();
        ClassLoader cl = ctx.getClassLoader();
        // Toned as the background around the glass is: ColorCC's own live blur, or Samsung's still picture.
        android.graphics.ColorFilter toned = liveOn ? Glass.LIVE_COLOURS : Glass.SHADE_COLOURS;
        android.graphics.ColorFilter raw = liveOn ? Glass.LIVE_FROM_SCREEN : Glass.SHADE_FROM_SCREEN;
        backdropThread.execute(() -> {
            // Not background: Samsung keeps background threads on the slow cores, and the opening's capture came a
            // second late. The opening's own one goes first of all.
            Process.setThreadPriority(quick ? Process.THREAD_PRIORITY_DISPLAY : Process.THREAD_PRIORITY_DEFAULT);
            long started = SystemClock.uptimeMillis();
            try {
                Bitmap shot;
                if (locked) {
                    shot = lockWallpaper(w, h);
                    if (shot == null) {
                        // A live or video lock screen: plain glass there, as before. Not a failed capture.
                        main.post(() -> {
                            backdropBusy = false;
                            if (Glass.setBackdrop(null, null, 0f)) reglaze(this);
                        });
                        return;
                    }
                } else {
                    Object windows = XposedHelpers.callStaticMethod(
                            XposedHelpers.findClass("com.samsung.android.view.SemWindowManager", cl), "getInstance");
                    // Every window below the status bar's layer, so the shade itself is left out, as Samsung captures it.
                    shot = (Bitmap) XposedHelpers.callMethod(windows, "screenshot", displayId, 2000, false,
                            new Rect(), w, h, false, 0, true);
                }
                if (shot == null) throw new IllegalStateException("no screenshot");
                Bitmap ready = null, soft = null;
                long sum = 0;
                if (gpuWorks) {
                    try {
                        if (gpu == null || gpu.width != w || gpu.height != h) {
                            if (gpu != null) {
                                gpu.release();
                                gpuSoft.release();
                            }
                            gpu = new GpuBlur(w, h);
                            gpuSoft = new GpuBlur(Math.max(1, w * shrink / Glass.SOFT_OF_SCREEN), Math.max(1, h * shrink / Glass.SOFT_OF_SCREEN));
                        }
                        // The live blur's radius, in the picture's pixels, so it looks as ColorCC's window blur does.
                        ready = gpu.draw(shot, dp(Logic.level(LIVE_BLUR, blur, blurCustom)) / (float) shrink, raw);
                        // Blurred as much as the old 48th of the screen was, about 50 screen pixels, at four times its detail.
                        soft = ready == null ? null : gpuSoft.draw(ready, 6f, null);
                        // Never the same twice: comparing would mean copying it out of the GPU, the slow part.
                        sum = started;
                    } catch (Throwable t) {
                        gpuWorks = false;
                        ready = null;
                        Hook.log("GPU blur not used, the slower one instead: " + t);
                    }
                }
                if (ready == null || soft == null) {
                if (shot.getConfig() == Bitmap.Config.HARDWARE) shot = shot.copy(Bitmap.Config.ARGB_8888, false);
                Bitmap blurred;
                float radius = 0f;
                boolean curved = true;
                try {
                    // Samsung's own filter with the shade's own curve, so the rims match the blur around them.
                    Object curve = XposedHelpers.newInstance(XposedHelpers.findClass(Hook.SUI + ".blur.QSColorCurve", cl), ctx);
                    XposedHelpers.callMethod(curve, "setFraction", 1f);
                    Object filter = XposedHelpers.newInstance(
                            XposedHelpers.findClass("com.samsung.android.graphics.SemGfxImageFilter", cl));
                    // The shade's blur hook leaves this thread alone, so the blur choice is applied here. Samsung's
                    // radius is for a fifth of the screen, in the picture's own pixels, so it grows with the picture.
                    radius = XposedHelpers.getFloatField(curve, "radius") * Hook.capturedShare(blur, blurCustom) * 5f / shrink;
                    XposedHelpers.callMethod(filter, "setBlurRadius", radius);
                    XposedHelpers.callMethod(filter, "setProportionalSaturation", 0f);
                    XposedHelpers.callMethod(filter, "setCurveLevel", XposedHelpers.getFloatField(curve, "curve"));
                    XposedHelpers.callMethod(filter, "setCurveMinX", XposedHelpers.getFloatField(curve, "minX"));
                    XposedHelpers.callMethod(filter, "setCurveMaxX", XposedHelpers.getFloatField(curve, "maxX"));
                    XposedHelpers.callMethod(filter, "setCurveMinY", XposedHelpers.getFloatField(curve, "minY"));
                    XposedHelpers.callMethod(filter, "setCurveMaxY", XposedHelpers.getFloatField(curve, "maxY"));
                    blurred = (Bitmap) XposedHelpers.callMethod(filter, "applyToBitmap", shot);
                    if (blurred == null) throw new IllegalStateException("filter gave nothing");
                } catch (Throwable t) {
                    // Shrunk to a few pixels and grown back, which keeps only the broad colours, as a heavy blur does.
                    blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(shot, Math.max(1, w / 12),
                            Math.max(1, h / 12), true), w, h, true);
                    curved = false;
                    Hook.log("Samsung's blur filter not used, a plain one instead: " + t);
                }
                // Coloured as the shade's background now is, so the glass shows the colours around it.
                if (blurred.getConfig() == Bitmap.Config.HARDWARE) blurred = blurred.copy(Bitmap.Config.ARGB_8888, false);
                // Evidence for the blur choices, once per radius: how much detail Samsung's filter leaves at each.
                if (radius != loggedBlur) {
                    loggedBlur = radius;
                    int[] px = new int[blurred.getWidth() * blurred.getHeight()];
                    blurred.getPixels(px, 0, blurred.getWidth(), 0, 0, blurred.getWidth(), blurred.getHeight());
                    Hook.log("backdrop blur " + radius + " leaves detail " + Logic.detail(px, blurred.getWidth()));
                }
                ready = Bitmap.createBitmap(blurred.getWidth(), blurred.getHeight(), Bitmap.Config.ARGB_8888);
                Paint tone = new Paint();
                tone.setColorFilter(curved ? toned : raw);
                new Canvas(ready).drawBitmap(blurred, 0, 0, tone);
                sum = sumOf(ready);
                soft = Glass.soften(ready, shrink);
                }
                Bitmap picture = ready, softened = soft;
                long frameSum = sum, took = SystemClock.uptimeMillis() - started;
                main.post(() -> guard(() -> {
                    backdropFailures = 0;
                    backdropDone();
                    if (!backdropLogged) {
                        // Once per run: evidence that the capture works and shows the screen, not black or the shade.
                        backdropLogged = true;
                        Hook.log("backdrop " + picture.getWidth() + "x" + picture.getHeight() + " in " + took + " ms, "
                                + (gpuWorks ? "GPU" : "CPU") + ", middle " + Integer.toHexString(picture.copy(Bitmap.Config.ARGB_8888,
                                false).getPixel(picture.getWidth() / 2, picture.getHeight() / 2)));
                    }
                    // The notifications page wants it too, with the panel not open: when its cards are glass, and when
                    // it is the shade's background (see notesStill).
                    // Also for a card that drew with no backdrop while the shade was shut, as a heads-up over the home screen.
                    boolean asked = notesAsked;
                    notesAsked = false;
                    boolean forNotes = !open && (lastExpansion > 0f || asked) && (Hook.notifGlass || Hook.footerGlass || stillBehind());
                    if (!open && !forNotes) return;
                    // Redrawn only when what lies behind changed: a still screen costs no frames. Not mid-close,
                    // where it drew every glass surface again on the way out.
                    if (frameSum != backdropSum && (forNotes || !closing)) {
                        backdropSum = frameSum;
                        Glass.setBackdrop(picture, softened, 1f / shrink);
                        if (stillBehind() && (open || forNotes && lastExpansion > 0f)) Hook.showShadeBlur(picture);
                        reglaze(this);
                        // Flat None glass shows nothing of the picture behind it.
                        if ((Hook.notifGlass || Hook.footerGlass) && Glass.look != Glass.PLAIN) redrawNotifications();
                        removeCallbacks(fadeBackdrop);
                        postOnAnimation(fadeBackdrop);
                    }
                    // With ColorCC's own live blur, as soon as the last one is in, so the glass moves with what is behind
                    // it; four a second looked choppy. Samsung's live blur phones lagged at that, so they keep four.
                    if (liveBackdrop()) {
                        // One waiting at a time: a capture asked for meanwhile, as the settle's, would start a second run.
                        main.removeCallbacks(refreshBackdrop);
                        long every = liveOn ? BACKDROP_FRAME_MS : stillBehind() ? STILL_FRAME_MS : LIVE_BACKDROP_MS;
                        main.postDelayed(refreshBackdrop, Math.max(0, every - took));
                    } else {
                        pauseBackdrop(refreshBackdrop);
                    }
                }));
            } catch (Throwable t) {
                main.post(() -> {
                    // A protected video, or the screen turning off, fails a capture now and then: tried again shortly.
                    backdropBroken = ++backdropFailures >= 10;
                    backdropBusy = false;
                    if (!backdropBroken && liveBackdrop()) main.postDelayed(refreshBackdrop, 500);
                });
                Hook.log("backdrop not captured" + (backdropFailures >= 9 ? ", glass rims stay unbent: " : ": ") + t);
            }
        });
    }

    /** Draws the glass each frame while a new capture fades in over the last. */
    private final Runnable fadeBackdrop = new Runnable() {
        @Override public void run() {
            if (!Glass.blending()) return;
            reglaze(Panel.this);
            postOnAnimation(this);
        }
    };

    private void backdropDone() {
        backdropBusy = false;
        if (backdropAgain) captureBackdrop();
    }

    /**
     * With a live background the glass follows it too: the screen behind is captured again a dozen times a second
     * while the panel stands open and still, so a video behind shows in the glass as it does around it. Captured once
     * a pull, the glass kept the first frame while the video moved on. Not while anything moves or covers the panel.
     */
    private boolean liveBackdrop() {
        if (notesStill()) return peek.value() == 0f;
        // Not while it opens, where each capture cost the opening frames, unless the picture is the shade's own
        // background: there it follows the screen before the panel is fully out.
        return open && !closing && (!settleWorkPending || gpuWorks && stillBehind()) && (liveOn || Hook.samsungLive() || stillBehind())
                && editor.getVisibility() != VISIBLE && sheetBack == 0f && playerBack == 0f && peek.value() == 0f;
    }

    /**
     * Whether the background is Samsung's still picture: no live window blur, ColorCC's or Samsung's. ColorCC then
     * captures the screen again as fast as it can and shows each in its place, so a video behind keeps moving.
     */
    private boolean stillBehind() {
        // Only with a picture to replace: with window blur off Samsung makes none, and the screen was captured
        // 30 times a second for nothing, which on those phones, often in power saving, lagged the whole shade.
        return !liveOn && !Hook.samsungLive() && !keyguard.isKeyguardLocked() && Hook.hasShadeBlur();
    }

    /** A notification's glass drew with nothing behind it while the shade was shut, as a heads-up: one capture for it. */
    void notesWantBackdrop() {
        guard(() -> {
            if (open) return;
            notesAsked = true;
            if (!notesAskLogged) {
                notesAskLogged = true;
                Hook.log("notification glass had no backdrop: one captured (shade at " + lastExpansion + ", locked "
                        + keyguard.isKeyguardLocked() + ")");
            }
            captureBackdrop();
        });
    }

    /** A capture asked for by notification glass with the shade shut; taken up by the capture's result. */
    private volatile boolean notesAsked;
    private boolean notesAskLogged;
    /** The lock screen wallpaper at capture size, kept by its id: decoding it is slow and it rarely changes. */
    private volatile int lockShotId = Integer.MIN_VALUE;
    private Bitmap lockShot;
    /**
     * A new wallpaper drops the cached one. Samsung's lock screen wallpaper can change without its id changing, and the
     * glass kept showing the old wallpaper.
     */
    private final android.app.WallpaperManager.OnColorsChangedListener wallpaperChanged = (colors, which) -> {
        if (lockShotId != Integer.MIN_VALUE) Hook.log("wallpaper changed (which " + which + "): lock screen glass picture read again");
        lockShotId = Integer.MIN_VALUE;
    };

    /** The lock screen's wallpaper (or the home one, if it shares it), drawn to fill w by h; null for a live one. */
    private Bitmap lockWallpaper(int w, int h) {
        android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(getContext());
        int id = wm.getWallpaperId(android.app.WallpaperManager.FLAG_LOCK);
        if (id <= 0) id = -2 - wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM);
        if (id == lockShotId && (lockShot == null || lockShot.getWidth() == w && lockShot.getHeight() == h)) return lockShot;
        lockShotId = id;
        lockShot = null;
        try {
            Drawable d = wm.getDrawable(android.app.WallpaperManager.FLAG_LOCK);
            if (d == null) d = wm.getDrawable(android.app.WallpaperManager.FLAG_SYSTEM);
            int dw = d == null ? 0 : d.getIntrinsicWidth(), dh = d == null ? 0 : d.getIntrinsicHeight();
            if (dw <= 0 || dh <= 0) {
                Hook.log("lock screen glass: no wallpaper picture, plain glass there");
                return null;
            }
            // Filling the screen from its middle, as a wallpaper shows.
            float s = Math.max(w / (float) dw, h / (float) dh);
            int sw = Math.round(dw * s), sh = Math.round(dh * s);
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            d.setBounds((w - sw) / 2, (h - sh) / 2, (w - sw) / 2 + sw, (h - sh) / 2 + sh);
            d.draw(new Canvas(out));
            lockShot = out;
            Hook.log("lock screen glass from the wallpaper, " + dw + "x" + dh);
        } catch (Throwable t) {
            Hook.log("lock screen glass: wallpaper not read: " + t);
        }
        return lockShot;
    }

    /** Whether ColorCC's own picture of the screen takes the place of Samsung's still one, a few frames into a pull. */
    boolean ownsStillPicture() {
        return !backdropBroken && !liveOn && !Hook.samsungLive() && !keyguard.isKeyguardLocked();
    }

    /** Samsung's still picture came: ColorCC's live one follows the screen in its place, on either page. */
    void stillPictureCame() {
        guard(() -> {
            if (!notesStill() && !(open && stillBehind())) return;
            quickCapture = true;
            captureBackdrop();
        });
    }

    /**
     * The shade stands open on the notifications, over a still picture: ColorCC's own live picture goes there too.
     * Shown only with the panel open, the notifications page had Samsung's frozen, differently coloured picture until
     * the controls had been visited in that pull, and kept ColorCC's after.
     */
    private boolean notesStill() {
        return !open && lastExpansion > 0f && stillBehind();
    }

    private final Runnable refreshBackdrop = new Runnable() {
        @Override public void run() {
            guard(() -> {
                if (liveBackdrop()) captureBackdrop();
                else pauseBackdrop(this);
            });
        }
    };

    /**
     * The live glass paused while the panel is open, by a menu, the player, the editor, a brightness drag or the
     * settling: checked again shortly. Stopped for good, the glass kept the first colour it caught while the
     * background behind moved on.
     */
    private void pauseBackdrop(Runnable again) {
        // The notifications page's live picture pauses too, as for a brightness drag, and must come back after.
        if (!open && !notesStill()) return;
        main.removeCallbacks(again);
        main.postDelayed(again, BACKDROP_RECHECK_MS);
        if (backdropPauseLogged) return;
        backdropPauseLogged = true;
        Hook.log("live glass paused: closing " + closing + ", settling " + settleWorkPending + ", background "
                + (liveOn ? "ColorCC live" : Hook.samsungLive() ? "Samsung live" : stillBehind() ? "still" : "none")
                + ", editor " + (editor.getVisibility() == VISIBLE) + ", menu " + sheetBack + ", player " + playerBack
                + ", peek " + peek.value());
    }

    private static final long BACKDROP_RECHECK_MS = 500;
    /** Once a run: evidence that a swap to the notifications page kept the live picture going. */
    private boolean notesLoopLogged;
    /** Once a pull: why the live glass paused. */
    private boolean backdropPauseLogged;

    /** A checksum of a tiny copy, to tell a changed backdrop from the same one again. */
    private static long sumOf(Bitmap picture) {
        Bitmap tiny = Bitmap.createScaledBitmap(picture, 12, 24, true);
        int[] px = new int[12 * 24];
        tiny.getPixels(px, 0, 12, 0, 0, 12, 24);
        long sum = 0;
        for (int p : px) sum = sum * 31 + p;
        return sum;
    }

    /** The slow part of opening. Nothing moves by now, so a few lost frames cannot be seen. */
    private void onSettled() {
        long start = SystemClock.uptimeMillis();
        // Icons that came in while everything moved, built now that a slow frame cannot be seen.
        for (Disc d : lateIcons) d.showLateIcon();
        lateIcons.clear();
        logSlow("late icons", start);
        start = SystemClock.uptimeMillis();
        // isAvailable can reach into other services for each tile.
        if (syncTiles()) setTilesListening();
        logSlow("tile check", start);
        systemWatched = true;
        guard(() -> {
            IntentFilter filter = new IntentFilter("android.media.INTERNAL_RINGER_MODE_CHANGED_ACTION");
            filter.addAction("android.media.VOLUME_CHANGED_ACTION");
            getContext().registerReceiver(ringReceiver, filter, null, main, Context.RECEIVER_EXPORTED);
            refreshRing();
        });
        guard(() -> XposedHelpers.callMethod(display, "registerDisplayListener", brightnessWatch, main, brightnessEvents()));
        boolean locked = keyguard.isKeyguardLocked();
        gear.setEnabled(!locked);
        gear.icon.setAlpha(locked ? 0.4f : 1f);
        // Starting the sensor is a few calls to the sensor service, too slow for the first frame of a pull, and
        // the shine cannot be seen moving while everything else does.
        guard(() -> watchTilt(true));
        guard(this::captureBackdrop);
        // The opening's line, now that it is over: no frame may come before the next close starts.
        reportMotion();
    }

    private void onClose() {
        open = false;
        backdropPauseLogged = false;
        // Evidence for a background left showing as the shade shuts: which one this phone has.
        Hook.log("close, background " + (liveOn ? "ColorCC live blur" : Hook.samsungLive() ? "Samsung live blur" : "still picture"));
        guard(() -> watchTilt(false));
        main.removeCallbacks(refreshBackdrop);
        // Swapped to the notifications page: ColorCC's live picture goes on there. Dropped here, it stayed frozen until
        // Samsung happened to make a new still picture or a capture was still on its way.
        if (!page && notesStill()) {
            main.postDelayed(refreshBackdrop, STILL_FRAME_MS);
            if (!notesLoopLogged) Hook.log("live picture kept going on the notifications page");
            notesLoopLogged = true;
        }
        // The GPU blur's pictures are let go once it has stayed closed a while; the glass keeps its last one.
        main.removeCallbacks(releaseGpu);
        main.postDelayed(releaseGpu, GPU_KEEP_MS);
        peek.snap(0f);
        // Closing the shade without Done leaves the tiles as they were.
        guard(() -> editor.close(false));
        guard(() -> sheet.close());
        guard(() -> player.close());
        for (Bound b : bound) guard(() -> XposedHelpers.callMethod(b.tile, "setListening", this, false));
        // Out of the hierarchy only after this frame, and only while no stock screen is wanted.
        if (!stockNeeded) main.post(() -> guard(() -> {
            if (!open && !stockNeeded) parkStock(true);
        }));
        settleWorkPending = false;
        if (systemWatched) {
            systemWatched = false;
            guard(() -> getContext().unregisterReceiver(ringReceiver));
            guard(() -> display.unregisterDisplayListener(brightnessWatch));
        }
    }

    private static boolean settled(List<Body> bodies) {
        for (Body b : bodies) {
            if (b.drop.running() || Math.abs(b.drop.value() - 1f) > 0.001f) return false;
        }
        return true;
    }

    private void whenSettled() {
        // Not mid-slide either: a slide puts every element in place at once, while the panel still moves.
        if (!settleWorkPending || slide.running || !settled(staticBodies) || !settled(tileBodies)) return;
        settleWorkPending = false;
        onSettled();
    }

    // ---- motion ----

    /** A view with its own springs: fade, size and drop follow the reveal model, press follows the finger. */
    private final class Body {
        final View view;
        /** Its stacking: earlier for what sits higher and further left, drawn over what comes later. */
        int order;
        /** Its row from the top, and whether it is in the header, which reveals on its own. */
        int row;
        boolean header;
        /** How far in it is: 0 away, 1 in place, past 1 as it lands. */
        final Motion.Value drop;
        final Motion.Value press;
        /** Its spring in, set by its row; the one it last set out on, and where it is heading. */
        float[] in = Logic.Spring.of(IN_S, IN_BOUNCE);
        private float[] tuned;
        private float goal = -1f;
        /** How far left or right of the middle it sits, -1 to 1: it curves in from toward the middle. */
        private float side;
        private boolean layered;
        final SideSlide.Piece piece = new SideSlide.Piece();
        private boolean releaseAtDepth;

        Body(View view, int order) {
            this.view = view;
            this.order = order;
            // Fading then works per drawing step instead of through an offscreen copy of the whole view.
            view.forceHasOverlappingRendering(false);
            bodyViews.add(view);
            drop = motion.value(in, (v, velocity) -> apply());
            // A tile built mid-slide joins the slide.
            slide.adopt(piece);
            press = motion.value(Logic.Spring.PRESS, (v, velocity) -> {
                if (releaseAtDepth && v >= TAP_DEPTH) release();
                apply();
            });
            apply();
        }

        /** Shown or hidden at once, as a page slide lands or starts. */
        void place(boolean visible) {
            goal = visible ? 1f : 0f;
            drop.snap(goal);
            apply();
        }

        /** Heads for how far in the shade wants it: in on its own springy spring, out on a quick plain one. */
        void follow(float to) {
            if (to == goal) return;
            // Aimed again, as a page swipe since the last layout moved it sideways.
            aim();
            float[] spring = to > goal ? in : OUT;
            goal = to;
            if (spring != tuned) {
                tuned = spring;
                drop.tune(spring);
            }
            drop.to(to);
        }

        /** Where it sits. It depends on layout, so it runs after every layout. */
        void aim() {
            if (Panel.this.getWidth() == 0) return;
            float y = view.getHeight() / 2f, x = view.getWidth() / 2f;
            for (View v = view; v != null && v != Panel.this; ) {
                y += v.getTop();
                x += v.getLeft();
                ViewParent parent = v.getParent();
                v = parent instanceof View ? (View) parent : null;
                // Less the tile pages' scroll: on the second page its tiles counted as off to the right and closed
                // up and to the left (user).
                if (v != null && v != Panel.this) x -= v.getScrollX();
            }
            piece.centerY = y;
            piece.topY = y - view.getHeight() / 2f;
            // A tile on a page not shown counts as at the edge.
            side = Math.max(-1f, Math.min(1f, x / Math.max(1f, Panel.this.getWidth() / 2f) - 1f));
            apply();
        }

        void apply() {
            float d = drop.value(), away = 1f - d;
            float scale = (AWAY_SIZE + (1f - AWAY_SIZE) * d) * (1f - PRESS_DEPTH * press.value());
            // Speed squashes one axis and stretches the other, so a press wobbles like jelly; lightly, as it lets go.
            float jelly = press.velocity() * 0.002f;
            // Stretched along its fall while it is fast, squashed where it has come past its place.
            float fall = Logic.stretch(drop.velocity(), 0.012f, 0.12f) - 0.6f * Math.max(0f, -away);
            view.setScaleX(scale * (1f + jelly) * (1f - 0.5f * fall));
            view.setScaleY(scale * (1f - jelly) * (1f + fall));
            // In over its first third, so it is seen moving and not just appearing. While brightness is dragged
            // everything else fades, so the screen behind can be judged.
            float shown = Logic.clamp(d * 3f);
            view.setAlpha(shown * (view == brightnessHost ? 1f : 1f - Logic.clamp(peek.value())));
            // Its sideways part goes as the square of how far it has to go, so it gets there before its fall does
            // and comes in along a curve.
            view.setTranslationX(-side * dp(ARC) * away * Math.abs(away));
            float fallFrom = dp(header ? DROP_HEADER : DROP_TOP + DROP_STEP * row);
            // A pull moves lower elements further, so the panel stretches like a sheet of rubber and not as one block.
            float give = pull.value() * (0.35f + 0.65f * Logic.clamp(piece.centerY / Math.max(1, Panel.this.getHeight())));
            view.setTranslationY(-away * fallFrom + give);
            // Moving, it is drawn once into its own layer and then only moved, scaled and faded.
            boolean moving = drop.running();
            if (moving != layered) {
                layered = moving;
                // A slider grows past its host as it is pressed and stretched; a layer on the host cut it square.
                View layer = view == brightnessHost ? brightness : view == volumeHost ? volume : view;
                layer.setLayerType(moving ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
            }
        }

        void pressable() {
            view.setOnTouchListener((v, e) -> {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    releaseAtDepth = false;
                    // Down at once with no bounce under the finger; back up on a spring with a little give.
                    press.tune(Logic.Spring.PRESS_IN);
                    press.to(1f);
                } else if (action == MotionEvent.ACTION_CANCEL) {
                    release();
                } else if (action == MotionEvent.ACTION_UP) {
                    // A quick tap ends before the spring has moved, so it finishes the dip first.
                    if (press.value() >= TAP_DEPTH) release();
                    else releaseAtDepth = true;
                }
                return false;
            });
        }

        private void release() {
            releaseAtDepth = false;
            press.tune(Logic.Spring.PRESS_OUT);
            press.to(0f);
        }
    }

    /** The moving body a view belongs to: its own, or the nearest of its parents'. */
    private Body bodyAround(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
            for (List<Body> bodies : java.util.Arrays.asList(staticBodies, tileBodies)) {
                for (Body b : bodies) {
                    if (b.view == v) return b;
                }
            }
        }
        return null;
    }

    /** As ColorOS: what is held swells for a moment, then its menu grows out of it as it goes back. */
    private void swell(View held, Runnable open) {
        Body b = bodyAround(held);
        if (b != null) b.press.to(SWELL);
        main.postDelayed(() -> {
            if (b != null) b.press.to(0f);
            guard(open);
        }, SWELL_MS);
    }

    private void addStaticBody(View view, int order, boolean pressable) {
        Body b = new Body(view, order);
        if (pressable) b.pressable();
        staticBodies.add(b);
    }

    // ---- tile menu ----

    /**
     * ColorCC's own menu for a held tile, in place of Samsung's detail screen. Leaving Samsung's showed its stock
     * panel for a moment whatever close signal was caught, so ColorCC never opens it. A ColorOS-style card.
     */
    private final class Sheet extends FrameLayout {
        private final LinearLayout card;
        private final TextView title;
        private final TextView sub;
        private final Toggle toggle;
        private final TextView settings;
        private final LinearLayout list;
        private final ScrollView listScroll;
        /** Do Not Disturb's menu while it is off: the moon and a line saying so, as ColorOS's. */
        private final LinearLayout note;
        private final Motion.Value show;
        private final Rewind back;
        /** What the held tile's menu shows: one of Logic's MENU_ kinds. */
        private int menu;
        private boolean listWatched;
        private final BroadcastReceiver listReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { guard(Sheet.this::refreshList); }
        };
        /** The menu's lines, gathered before any view is touched. */
        private final List<Row> rows = new ArrayList<>();
        private String shownRows = "";
        private Object tile;
        private Bound watch;
        private boolean leaving;
        /** The view the menu grew out of, which takes it back with a little bounce as it lands. */
        private View held;
        private String torchCamera;
        private int torchMax;
        private int torchLevel = -1;
        /** The torch's strength while on, shown when the menu opens: 1 where it has no levels. */
        private float torchStrength = 1f;
        /** ColorOS's torch menu: its state above a glass box with the torch and its beam, dragged up to brighten. */
        private final LinearLayout torchMenu;
        private final TextView torchLabel;
        private final TorchBeam beam;
        /** The volume menu, from holding the volume slider: as ColorOS's, one tall slider and the silent switch. */
        private final LinearLayout volumes;
        private final ImageView loudIcon;
        /** As ColorOS's: the speaker, or headphones or earbuds while sound goes to them. */
        private final Drawable speaker = Icons.speaker();
        private final Drawable headphones = Icons.of(Icons.HEADPHONES);
        private final Drawable earbuds = Icons.earbuds();
        private final TextView loudHeading;
        private final Slider loud;
        private final ImageView sun;
        private Disc silent;
        /** The sounds the volume menu's slider can set, their buttons, and the one it sets now. */
        private final int[] STREAMS = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING,
                AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM};
        private final Disc[] streamButtons = new Disc[STREAMS.length];
        private final String[] STREAM_ICONS = {Icons.MUSIC, Icons.BELL_BODY + Icons.BELL_CLAPPER, Icons.NOTE, Icons.PHONE};
        /** Which stream buttons show crossed out now, so a read with no change sets no icon. */
        private final boolean[] mutedShown = new boolean[STREAMS.length];
        volatile int menuStream = AudioManager.STREAM_MUSIC;
        boolean volumesOpen;
        /** The media output menu is open, for the app whose package is named; its router while it lists. */
        boolean outputOpen;
        private String outputPackage;
        private Object outputRouter;
        /** What the output menu last logged, so a scan's refreshes log only a change. */
        private String outputNote = "";
        /** The brightness menu, from holding the brightness slider: the slider again, and two switches. */
        private boolean brightnessOpen;
        private final LinearLayout extras;
        private final Slider level;
        private Disc adaptive;
        private Disc dark;
        private boolean adaptiveOn;
        /** Samsung's extra brightness and adaptive colour tone, as its own brightness menu has them. */
        private Disc extra, tone;
        private boolean extraOn, toneOn;
        private boolean darkOn;
        private Glass cardGlass;
        /** Mobile data used today and this month, read off the main thread when the menu opens. */
        private String usage;
        /** The Do Not Disturb length last picked here, in hours: 0 until turned off, -1 none yet. */
        private int dndHours = -1;
        /** The centre of what was held, on screen: the menu grows out of it and shrinks back into it. */
        private final int[] origin = new int[2];
        private final float[] heldSize = new float[2];
        /** The window the card shows through while it opens or closes, in its own pixels, and its rounding. */
        private float windowW, windowH, windowRound;
        private final int[] at = new int[2];

        Sheet(Context ctx) {
            super(ctx);
            setVisibility(GONE);
            setBackground(scrim());
            // Faded per drawing step, not through an offscreen copy of the whole screen each frame.
            forceHasOverlappingRendering(false);
            // A tap beside the card closes it, as on ColorOS.
            setOnClickListener(v -> close());
            card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setClickable(true);
            card.setPadding(dp(20), dp(20), dp(20), dp(10));
            // The sliders stretch past their own box when pulled, as the panel sliders do; clipping cut their ends flat.
            card.setClipChildren(false);
            cardGlass = new Glass(dp(MEDIA_RADIUS), SHEET_GLASS, SHEET_GLASS, 0.5f, 0.5f);
            card.setBackground(cardGlass);
            // Moved and scaled only as it grows out of what was held: its glass shows where it lands.
            bodyViews.add(card);
            // The window the card opens through, round its middle: the held tile's shape at the start, its own at the end.
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    float l = (v.getWidth() - windowW) / 2f, t = (v.getHeight() - windowH) / 2f;
                    o.setRoundRect(Math.round(l), Math.round(t), Math.round(l + windowW), Math.round(t + windowH),
                            Math.min(windowRound, Math.min(windowW, windowH) / 2f));
                }
            });

            // As ColorOS's: the name and a switch, with no icon.
            LinearLayout head = horizontal(ctx);
            head.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = new LinearLayout(ctx);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = label(ctx, 20, Color.WHITE, 1);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            sub = label(ctx, 13, 0x99FFFFFF, 1);
            texts.addView(title);
            texts.addView(sub);
            head.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            toggle = new Toggle(ctx);
            toggle.setOnClickListener(v -> guard(() -> XposedHelpers.callMethod(tile, "click", new Object[] {null})));
            head.addView(toggle, new LinearLayout.LayoutParams(dp(52), dp(30)));
            card.addView(head);

            // The volume menu, as ColorOS's: the speaker and the level in words, one tall slider, the silent switch.
            loudIcon = new ImageView(ctx);
            loudIcon.setImageDrawable(speaker);
            loudHeading = label(ctx, 17, Color.WHITE, 1);
            loud = new Slider(ctx, motion, dp(RADIUS), dp(26));
            loud.setContentDescription(word("volume"));
            loud.setListener((value, finished) -> {
                setVolume(menuStream, value);
                if (menuStream == PANEL_STREAM) volume.setValue(value);
                showLoudness(value);
                // As ColorOS: the ringtone all the way down is silent mode, and any ringtone again turns it off.
                if (menuStream != AudioManager.STREAM_RING) return;
                boolean quiet = value <= 0f;
                if (quiet != (shownRingerSlot == RingerGlyph.SILENT)) onRingerTap(quiet ? RingerGlyph.SILENT : RingerGlyph.SOUND);
            });
            // A full pill, as ColorOS's: capped as the panel's pills are, its ends were squared off.
            loud.setBackground(new Glass(Glass.ROUND, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
            // Which sound the slider sets: media as the panel's slider, or the ringtone, notifications or the system's.
            LinearLayout streamRow = horizontal(ctx);
            streamRow.setClipChildren(false);
            for (int i = 0; i < STREAMS.length; i++) streamButtons[i] = streamButton(ctx, streamRow, i);
            LinearLayout silentRow = horizontal(ctx);
            silentRow.setClipChildren(false);
            silent = roundSwitch(ctx, silentRow, Icons.VOLUME_OFF, word("silent_mode"),
                    () -> onRingerTap(shownRingerSlot == RingerGlyph.SILENT ? RingerGlyph.SOUND : RingerGlyph.SILENT));
            LinearLayout under = new LinearLayout(ctx);
            under.setOrientation(LinearLayout.VERTICAL);
            under.addView(streamRow, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams silentParams = new LinearLayout.LayoutParams(-1, -2);
            silentParams.topMargin = dp(22);
            under.addView(silentRow, silentParams);
            volumes = column(ctx, loudIcon, loudHeading, loud, under);

            // As ColorOS 17's: no card, the sun and the name at the top, one tall slider, and two round switches
            // along the bottom, each with its name and state. The panel's slider follows this one.
            sun = new ImageView(ctx);
            sun.setImageDrawable(Icons.of(Icons.SUN));
            TextView heading = label(ctx, 17, Color.WHITE, 1);
            heading.setText(word("brightness"));
            level = new Slider(ctx, motion, dp(RADIUS), dp(26));
            level.setContentDescription(word("brightness"));
            level.setListener((value, finished) -> {
                applyBrightness(value, finished);
                brightness.setValue(value);
                showSun(value);
            });
            level.setBackground(new Glass(Glass.ROUND, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
            LinearLayout switches = horizontal(ctx);
            adaptive = roundSwitch(ctx, switches, Icons.SUN, word("auto_brightness"), () -> {
                adaptiveOn = !adaptiveOn;
                showSwitch(adaptive, adaptiveOn, true);
                boolean on = adaptiveOn;
                audioThread.execute(() -> writeSetting(Settings.System.class, Settings.System.SCREEN_BRIGHTNESS_MODE, on));
            });
            dark = roundSwitch(ctx, switches, Icons.CONTRAST, word("dark_mode"), () -> {
                darkOn = !darkOn;
                showSwitch(dark, darkOn, true);
                boolean on = darkOn;
                audioThread.execute(() -> writeDarkMode(on));
            });
            extra = roundSwitch(ctx, switches, Icons.BRIGHT_HIGH, word("extra_brightness"), () -> {
                extraOn = !extraOn;
                showSwitch(extra, extraOn, true);
                boolean on = extraOn;
                audioThread.execute(() -> writeSetting(Settings.Secure.class, EXTRA_BRIGHTNESS, on));
            });
            // Only where Samsung offers it, as its own menu: the panel's column, so the row closes up without it.
            if (!samsungRune("QUICK_BAR_BRIGHTNESS_EXTRA_BRIGHTNESS")) ((View) extra.getParent()).setVisibility(GONE);
            tone = roundSwitch(ctx, switches, Icons.PALETTE, word("colour_tone"), () -> {
                toneOn = !toneOn;
                showSwitch(tone, toneOn, true);
                boolean on = toneOn;
                audioThread.execute(() -> writeSetting(Settings.System.class, COLOUR_TONE, on));
            });
            extras = column(ctx, sun, heading, level, switches);

            // Devices, networks, SIMs or choices, as in ColorOS's menus.
            list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);
            listScroll = new ScrollView(ctx);
            listScroll.setVerticalScrollBarEnabled(false);
            // Faded at an edge with more past it, so a list that still scrolls says so.
            listScroll.setVerticalFadingEdgeEnabled(true);
            listScroll.setFadingEdgeLength(dp(24));
            // The card lets the sliders stretch past it, which let scrolled rows draw over the title and the foot too.
            // Clipped to its own box, the list stays between them.
            listScroll.setOutlineProvider(ViewOutlineProvider.BOUNDS);
            listScroll.setClipToOutline(true);
            listScroll.addView(list, new FrameLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(-1, 0, 1f);
            listParams.topMargin = dp(14);
            card.addView(listScroll, listParams);

            note = new LinearLayout(ctx);
            note.setOrientation(LinearLayout.VERTICAL);
            note.setGravity(Gravity.CENTER);
            note.setVisibility(GONE);
            ImageView moon = new ImageView(ctx);
            moon.setImageDrawable(Icons.of(Icons.MOON));
            moon.setImageTintList(ColorStateList.valueOf(0x80FFFFFF));
            note.addView(moon, new LinearLayout.LayoutParams(dp(72), dp(72)));
            TextView off = label(ctx, 15, 0x99FFFFFF, 1);
            off.setText(word("dnd_off"));
            LinearLayout.LayoutParams offParams = new LinearLayout.LayoutParams(-2, -2);
            offParams.topMargin = dp(16);
            note.addView(off, offParams);
            card.addView(note, new LinearLayout.LayoutParams(-1, 0, 1f));

            torchMenu = new LinearLayout(ctx);
            torchMenu.setOrientation(LinearLayout.VERTICAL);
            torchMenu.setGravity(Gravity.CENTER_HORIZONTAL);
            torchMenu.setVisibility(GONE);
            torchLabel = label(ctx, 16, Color.WHITE, 1);
            torchMenu.addView(torchLabel, new LinearLayout.LayoutParams(-2, -2));
            beam = new TorchBeam(ctx, value -> guard(() -> onTorch(value)));
            beam.setContentDescription(word("torch_brightness"));
            beam.setBackground(new Glass(dp(MEDIA_RADIUS), SHEET_GLASS, SHEET_GLASS, 0.5f, 0.5f));
            LinearLayout.LayoutParams beamParams = new LinearLayout.LayoutParams(-1, dp(400));
            beamParams.topMargin = dp(40);
            torchMenu.addView(beam, beamParams);
            card.addView(torchMenu, new LinearLayout.LayoutParams(-1, -2));

            // ColorOS's foot: a line across, and More settings in the middle. A tap beside the card or back closes it.
            LinearLayout foot = new LinearLayout(ctx);
            foot.setOrientation(LinearLayout.VERTICAL);
            View rule = new View(ctx);
            rule.setBackgroundColor(0x1FFFFFFF);
            foot.addView(rule, new LinearLayout.LayoutParams(-1, 1));
            settings = label(ctx, 16, Color.WHITE, 1);
            settings.setText(word("more_settings"));
            settings.setGravity(Gravity.CENTER);
            settings.setOnClickListener(v -> guard(this::openTileSettings));
            foot.addView(settings, new LinearLayout.LayoutParams(-1, dp(52)));
            LinearLayout.LayoutParams footParams = new LinearLayout.LayoutParams(-1, -2);
            footParams.topMargin = dp(8);
            card.addView(foot, footParams);

            addView(card, new LayoutParams(dp(PANE_WIDTH - 2 * MARGIN), dp(MENU_HEIGHT), Gravity.CENTER));
            show = motion.value(Logic.Spring.MENU, this::applyShow);
            back = new Rewind(show, this::applyShow);
        }

        /** A menu standing on the blurred panel, as ColorOS's brightness and volume: icon, name, slider, switches. */
        private LinearLayout column(Context ctx, ImageView icon, TextView heading, Slider slider, LinearLayout switches) {
            LinearLayout c = new LinearLayout(ctx);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setVisibility(GONE);
            c.setClipChildren(false);
            icon.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            c.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(-2, -2);
            headingParams.topMargin = dp(8);
            c.addView(heading, headingParams);
            LinearLayout.LayoutParams sliderParams = new LinearLayout.LayoutParams(dp(104), dp(250));
            sliderParams.topMargin = dp(24);
            c.addView(host(ctx, slider), sliderParams);
            switches.setClipChildren(false);
            LinearLayout.LayoutParams switchesParams = new LinearLayout.LayoutParams(-1, -2);
            switchesParams.topMargin = dp(36);
            c.addView(switches, switchesParams);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = dp(10);
            card.addView(c, params);
            return c;
        }

        /** Shows one of the menu's bodies and hides the others. */
        private void only(View which) {
            for (View v : new View[] {volumes, extras, listScroll, note, torchMenu}) v.setVisibility(v == which ? VISIBLE : GONE);
        }

        /** Opening, also part of the way through a close: it grows again from wherever it got to. */
        private void arrive() {
            leaving = false;
            back.stop();
        }

        /**
         * Closing is the opening played backwards, contents and all: it shrinks back into what was held along the way
         * it came, and fades only as it lands. The contents used to drop away first and a slower spring took the card.
         */
        private void leave() {
            leaving = true;
            back.start();
        }

        /** What the menu came from takes it back with a little bounce, as it lands in it. */
        private void land() {
            Body b = bodyAround(held);
            if (b != null) b.press.kick(TOGGLE_KICK);
        }

        // A menu taller than the screen, as in landscape, is measured whole and shrunk to fit as it shows: squeezed
        // into the screen's height, its slider and switches were cut off at the bottom.
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(widthSpec, heightSpec);
            if (card.getLayoutParams().height == LayoutParams.WRAP_CONTENT) {
                card.measure(MeasureSpec.makeMeasureSpec(card.getMeasuredWidth(), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            } else if (listScroll.getVisibility() == VISIBLE) {
                // A list longer than the card grows it, up to the screen: at one height only four Bluetooth devices
                // showed, the rest below with nothing to say the list went on.
                int spare = list.getMeasuredHeight() - listScroll.getMeasuredHeight();
                int tall = Math.min(card.getMeasuredHeight() + Math.max(0, spare), getMeasuredHeight() - dp(MENU_ROOM));
                if (tall > card.getMeasuredHeight()) {
                    card.measure(MeasureSpec.makeMeasureSpec(card.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY));
                }
            }
        }

        // The shade must not take a drag on the menu as a close.
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            FreeformLayoutHelper.recordEditorTouch(e);
            return super.dispatchTouchEvent(e);
        }

        /** Remembers what the menu grows out of. */
        private void from(View v) {
            held = v;
            v.getLocationOnScreen(origin);
            // Its size as seen: a landscape pane and a press both scale it.
            float scale = 1f;
            for (View p = v; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) scale *= p.getScaleX();
            heldSize[0] = v.getWidth() * scale;
            heldSize[1] = v.getHeight() * scale;
            origin[0] += Math.round(heldSize[0] / 2f);
            origin[1] += Math.round(heldSize[1] / 2f);
        }

        /**
         * The brightness menu, from holding the brightness slider: auto brightness and dark mode, as ColorOS's.
         * Samsung keeps auto brightness as a plain setting, which the display follows by itself.
         */
        /**
         * Where the music plays, as a menu of the control centre's own in place of Samsung's dialog: this phone, earbuds,
         * speakers and screens it can play on, the one in use marked; a tap moves the music there. It grows out of the
         * button pressed, as the other menus do. More settings opens Samsung's dialog.
         */
        void openOutput(View held, String pkg) {
            if (tile != null || volumesOpen || brightnessOpen || outputOpen) close();
            from(held);
            player.close();
            outputOpen = true;
            outputPackage = pkg;
            menu = Logic.MENU_OUTPUT;
            title.setText(word("media_output"));
            toggle.setVisibility(GONE);
            sub.setVisibility(GONE);
            list.removeAllViews();
            shownRows = "";
            bare(false);
            only(listScroll);
            startOutputScan();
            refreshList();
            // Devices the scan finds come in over a few seconds.
            for (long later : new long[] {700, 1800, 3500}) postDelayed(() -> guard(this::refreshList), later);
            settings.setVisibility(VISIBLE);
            arrive();
            setVisibility(VISIBLE);
            show.to(1f);
        }

        /** The playing app's routes, as SystemUI's own output switcher reads them, scanning while the menu is open. */
        private void startOutputScan() {
            outputRouter = null;
            if (outputPackage == null) return;
            try {
                Object router = XposedHelpers.callStaticMethod(android.media.MediaRouter2.class, "getInstance", getContext(), outputPackage);
                outputRouter = router;
                try {
                    XposedHelpers.callMethod(router, "startScan");
                } catch (Throwable t) {
                    Hook.log("outputs not scanned, the known ones only: " + t);
                }
            } catch (Throwable t) {
                Hook.log("outputs not read: " + t);
            }
        }

        private void stopOutputScan() {
            Object router = outputRouter;
            outputRouter = null;
            if (router == null) return;
            try {
                XposedHelpers.callMethod(router, "stopScan");
            } catch (Throwable ignored) {
                // Nothing was scanning.
            }
        }

        private void listOutputs() {
            Object router = outputRouter;
            if (router == null) {
                item(null, word("no_outputs"), null, false, null);
                return;
            }
            List<?> controllers = (List<?>) XposedHelpers.callMethod(router, "getControllers");
            Set<String> playing = new HashSet<>();
            // Outputs that can join or leave the ones playing, so it plays on two at once, as two pairs of earbuds.
            Set<String> joinable = new HashSet<>();
            Set<String> leavable = new HashSet<>();
            Object current = controllers.isEmpty() ? null : controllers.get(controllers.size() - 1);
            if (current != null) {
                for (Object r : (List<?>) XposedHelpers.callMethod(current, "getSelectedRoutes")) {
                    playing.add(((android.media.MediaRoute2Info) r).getId());
                }
                for (Object r : (List<?>) XposedHelpers.callMethod(current, "getSelectableRoutes")) {
                    joinable.add(((android.media.MediaRoute2Info) r).getId());
                }
                for (Object r : (List<?>) XposedHelpers.callMethod(current, "getDeselectableRoutes")) {
                    leavable.add(((android.media.MediaRoute2Info) r).getId());
                }
            }
            String note = playing.size() + " playing, " + joinable.size() + " can join";
            if (!note.equals(outputNote)) {
                outputNote = note;
                Hook.log("media output: " + note);
            }
            List<android.media.MediaRoute2Info> routes = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Object o : (List<?>) XposedHelpers.callMethod(router, "getAllRoutes")) {
                android.media.MediaRoute2Info r = (android.media.MediaRoute2Info) o;
                if (TextUtils.isEmpty(r.getName()) || !seen.add(r.getId())) continue;
                routes.add(r);
            }
            // This phone first, then the one playing, then the rest as found.
            routes.sort((a, b) -> Integer.compare(outputRank(a, playing), outputRank(b, playing)));
            for (android.media.MediaRoute2Info r : routes) {
                boolean on = playing.contains(r.getId());
                boolean join = !on && joinable.contains(r.getId());
                boolean leave = on && playing.size() > 1 && leavable.contains(r.getId());
                // A tap moves the music there; on one that can join, it plays there as well; on one of several playing,
                // it stops there.
                Runnable tap = leave ? () -> XposedHelpers.callMethod(current, "deselectRoute", r)
                        : join ? () -> XposedHelpers.callMethod(current, "selectRoute", r)
                        : on ? null : () -> XposedHelpers.callMethod(router, "transferTo", r);
                item(outputIcon(r.getType()), r.getName().toString(), on ? word("connected") : join ? word("add") : null, on,
                        tap == null ? null : () -> {
                            tap.run();
                            postDelayed(() -> guard(this::refreshList), 600);
                        }).radio = on;
            }
            if (routes.isEmpty()) item(null, word("no_outputs"), null, false, null);
        }

        private int outputRank(android.media.MediaRoute2Info r, Set<String> playing) {
            return r.getType() == android.media.MediaRoute2Info.TYPE_BUILTIN_SPEAKER ? 0 : playing.contains(r.getId()) ? 1 : 2;
        }

        private String outputIcon(int type) {
            switch (type) {
                case android.media.MediaRoute2Info.TYPE_BUILTIN_SPEAKER:
                    return Icons.PHONE;
                case android.media.MediaRoute2Info.TYPE_WIRED_HEADSET:
                case android.media.MediaRoute2Info.TYPE_WIRED_HEADPHONES:
                case android.media.MediaRoute2Info.TYPE_BLUETOOTH_A2DP:
                case android.media.MediaRoute2Info.TYPE_BLE_HEADSET:
                case android.media.MediaRoute2Info.TYPE_HEARING_AID:
                case android.media.MediaRoute2Info.TYPE_USB_HEADSET:
                    return Icons.HEADPHONES;
                default:
                    return Icons.OUTPUT;
            }
        }

        void openBrightness() {
            if (tile != null || volumesOpen) close();
            player.close();
            from(brightness);
            brightnessOpen = true;
            bare(true);
            only(extras);
            level.setValue(brightness.value());
            showSun(brightness.value());
            darkOn = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            showSwitch(dark, darkOn, false);
            audioThread.execute(() -> {
                boolean auto = readSetting(Settings.System.class, Settings.System.SCREEN_BRIGHTNESS_MODE);
                boolean more = readSetting(Settings.Secure.class, EXTRA_BRIGHTNESS);
                boolean adapt = readSetting(Settings.System.class, COLOUR_TONE);
                main.post(() -> {
                    if (!brightnessOpen) return;
                    adaptiveOn = auto;
                    showSwitch(adaptive, auto, false);
                    extraOn = more;
                    showSwitch(extra, more, false);
                    toneOn = adapt;
                    showSwitch(tone, adapt, false);
                });
            });
            arrive();
            setVisibility(VISIBLE);
            show.to(1f);
        }

        /**
         * Brightness, volume and the torch stand on the blurred panel with no card, title row or foot, as ColorOS's.
         * The tiles' menus are a card of one height, as ColorOS's, whatever they list.
         */
        private void bare(boolean on) {
            card.setBackground(on ? null : cardGlass);
            // No card to see, so a tap on its empty space is a tap beside the menu and closes it, as on the tiles' menus.
            card.setClickable(!on);
            card.getChildAt(0).setVisibility(on ? GONE : VISIBLE);
            card.getChildAt(card.getChildCount() - 1).setVisibility(on ? GONE : VISIBLE);
            card.getLayoutParams().height = on ? -2 : dp(MENU_HEIGHT);
            card.requestLayout();
        }

        /** One of the round switches under a slider: a glass disc, its name under it, and On or Off. */
        private Disc roundSwitch(Context ctx, LinearLayout row, String icon, String name, Runnable flip) {
            LinearLayout column = new LinearLayout(ctx);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setClipChildren(false);
            Disc d = new Disc(ctx, dp(24));
            d.icon.setImageDrawable(Icons.of(icon));
            d.setOnClickListener(v -> guard(flip));
            column.addView(d, new LinearLayout.LayoutParams(dp(58), dp(58)));
            TextView title = label(ctx, 12, Color.WHITE, 2);
            title.setText(name);
            title.setGravity(Gravity.CENTER_HORIZONTAL);
            title.setIncludeFontPadding(false);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-2, -2);
            titleParams.topMargin = dp(8);
            column.addView(title, titleParams);
            TextView state = label(ctx, 11, 0xB3FFFFFF, 1);
            state.setGravity(Gravity.CENTER_HORIZONTAL);
            d.setTag(state);
            column.addView(state, new LinearLayout.LayoutParams(-2, -2));
            row.addView(column, new LinearLayout.LayoutParams(0, -2, 1f));
            d.setContentDescription(name.replace('\n', ' '));
            return d;
        }

        /** A button picking the sound the volume menu's slider sets: a small disc, lit while picked, its name under it. */
        private Disc streamButton(Context ctx, LinearLayout row, int which) {
            LinearLayout column = new LinearLayout(ctx);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setClipChildren(false);
            Disc d = new Disc(ctx, dp(20));
            String[] names = {word("media"), word("ringtone"), word("notifications"), word("system")};
            d.icon.setImageDrawable(Icons.of(STREAM_ICONS[which]));
            d.setContentDescription(names[which]);
            d.setOnClickListener(v -> guard(() -> pickStream(which, true)));
            column.addView(d, new LinearLayout.LayoutParams(dp(46), dp(46)));
            TextView title = label(ctx, 11, Color.WHITE, 1);
            title.setText(names[which]);
            title.setGravity(Gravity.CENTER_HORIZONTAL);
            title.setIncludeFontPadding(false);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-2, -2);
            titleParams.topMargin = dp(6);
            column.addView(title, titleParams);
            row.addView(column, new LinearLayout.LayoutParams(0, -2, 1f));
            return d;
        }

        /** The slider now sets this sound: its button lit, the others not, and the slider at its level. */
        private void pickStream(int which, boolean animate) {
            menuStream = STREAMS[which];
            for (int i = 0; i < STREAMS.length; i++) {
                if (animate) streamButtons[i].level.to(i == which ? 1f : 0f);
                else streamButtons[i].level.snap(i == which ? 1f : 0f);
                streamButtons[i].setSelected(i == which);
            }
            loudIcon.setImageDrawable(menuStream != PANEL_STREAM ? Icons.of(STREAM_ICONS[which])
                    : soundOut() == SOUND_BLUETOOTH ? earbuds : soundOut() == SOUND_WIRED ? headphones : speaker);
            loud.setContentDescription(streamButtons[which].getContentDescription());
            refreshRing();
        }

        private void showSwitch(Disc d, boolean on, boolean animate) {
            if (animate) d.level.to(on ? 1f : 0f);
            else d.level.snap(on ? 1f : 0f);
            ((TextView) d.getTag()).setText(word(on ? "on" : "off"));
            d.setStateDescription(word(on ? "on" : "off"));
        }

        void openVolumes() {
            if (tile != null || brightnessOpen) close();
            player.close();
            from(volume);
            volumesOpen = true;
            bare(true);
            only(volumes);
            // Each time on media, as the slider it grew out of.
            pickStream(0, false);
            loud.setValue(volume.value());
            showLoudness(volume.value());
            showSwitch(silent, shownRingerSlot == RingerGlyph.SILENT, false);
            showSilentIcon(shownRingerSlot == RingerGlyph.SILENT);
            refreshRing();
            arrive();
            setVisibility(VISIBLE);
            show.to(1f);
        }


        /** As ColorOS's: the level in words while there is one, and the speaker's waves come and go with it. */
        private void showLoudness(float value) {
            int percent = Math.round(Logic.clamp(value) * 100);
            loudHeading.setText(percent == 0 ? word("volume") : percent + "%");
            // Muted at zero: the speaker draws its own slash.
            loudIcon.getDrawable().setLevel(Math.round(Logic.clamp(value) * 10000));
        }

        /** The sun turns and grows as the screen brightens. */
        private void showSun(float value) {
            float v = Logic.clamp(value);
            sun.setRotation(v * 120f);
            sun.setScaleX(0.8f + 0.35f * v);
            sun.setScaleY(0.8f + 0.35f * v);
        }

        /** The screen's brightness as it changes, while the brightness menu is open. */
        void showBrightness(float value) {
            if (!brightnessOpen) return;
            // setValue leaves a slider under the finger alone.
            level.setValue(value);
            showSun(level.value());
        }

        /** A sound's volume and the ringer as read, while the volume menu is open. */
        void showRing(int stream, float value, boolean quiet, boolean animate) {
            if (!volumesOpen) return;
            // setValue leaves a slider under the finger alone; a level read for a sound since unpicked is not shown.
            if (stream == menuStream) {
                loud.setValue(value);
                showLoudness(loud.value());
            }
            showSwitch(silent, quiet, animate);
            showSilentIcon(quiet);
        }

        /** Silent mode's switch shows the state it is in: the slashed speaker while silent, a bell with sound on. */
        private void showSilentIcon(boolean quiet) {
            if (silentShown != null && silentShown == quiet) return;
            silentShown = quiet;
            silent.icon.setImageDrawable(Icons.of(quiet ? Icons.VOLUME_OFF : Icons.BELL_BODY + Icons.BELL_CLAPPER));
        }

        private Boolean silentShown;

        /** Each stream button crossed out while its sound is muted or at zero, as silent mode's switch is. */
        void showMuted(boolean[] muted) {
            for (int i = 0; i < muted.length; i++) {
                if (muted[i] == mutedShown[i]) continue;
                mutedShown[i] = muted[i];
                streamButtons[i].icon.setImageDrawable(muted[i] ? Icons.muted(STREAM_ICONS[i]) : Icons.of(STREAM_ICONS[i]));
            }
        }

        void open(Object t, View held) {
            if (tile != null || volumesOpen || brightnessOpen) close();
            player.close();
            from(held);
            try {
                watch = new Bound(t, this::render);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            tile = t;
            toggle.setVisibility(VISIBLE);
            menu = Logic.menu(String.valueOf(XposedHelpers.callMethod(t, "getTileSpec")));
            title.setText(word(Logic.MENU_WORDS[menu]));
            sub.setVisibility(GONE);
            list.removeAllViews();
            shownRows = "";
            boolean torchy = menu == Logic.MENU_TORCH;
            bare(torchy);
            only(torchy ? torchMenu : listScroll);
            if (torchy) {
                if (!findTorch()) Hook.log("torch menu without a camera torch");
            } else {
                watchList();
            }
            render(XposedHelpers.callMethod(t, "getState"));
            settings.setVisibility(VISIBLE);
            arrive();
            setVisibility(VISIBLE);
            show.to(1f);
            SheetPopupMotion.onOpen(this, held);
        }

        void close() {
            if (volumesOpen || brightnessOpen || outputOpen) {
                if (outputOpen) stopOutputScan();
                volumesOpen = brightnessOpen = outputOpen = false;
                leave();
                SheetPopupMotion.onClose(this);
                return;
            }
            if (tile == null) return;
            Object closing = tile;
            Object callback = watch.callback;
            guard(() -> XposedHelpers.callMethod(closing, "removeCallback", callback));
            tile = null;
            watch = null;
            leaving = true;
            shownRows = "";
            if (listWatched) {
                listWatched = false;
                guard(() -> getContext().unregisterReceiver(listReceiver));
            }
            leave();
            SheetPopupMotion.onClose(this);
        }

        /**
         * Turned with the menu open, its size is worked out again for the new screen: set only as the spring moved, it
         * kept the size that fitted the other way round, smaller than it should be, until it was closed.
         */
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (changed && getVisibility() == VISIBLE && show != null) applyShow(show.value(), 0f);
        }

        private void applyShow(float v, float velocity) {
            float shown = Logic.clamp(v);
            // The scrim follows the menu; the card stays in view while it shrinks, and fades only as it lands.
            getBackground().setAlpha(Math.round(255 * shown));
            // Solid while it travels; it comes out of and melts into what was held only in the stretch nearest it.
            card.setAlpha(Logic.clamp(v * 2.5f));
            // What is on it comes in once the glass has grown some way and goes before it shrinks back: shown all the
            // way, its text and switches were seen squeezed to the held tile's shape.
            float inner = Logic.clamp((v - 0.3f) / 0.5f);
            for (int i = 0; i < card.getChildCount(); i++) card.getChildAt(i).setAlpha(inner);
            // Grows out of what was held and goes back into it: from that tile or slider's own size, shape and place to
            // its own, both ways, so it is clear where the menu came from and where it went. Not clamped: past its size
            // and back is the spring's bounce. It used to shrink by half where it stood and fade.
            if (card.getWidth() > 0) {
                getLocationOnScreen(at);
                int w = card.getWidth(), h = card.getHeight();
                float cx = at[0] + card.getLeft() + w / 2f, cy = at[1] + card.getTop() + h / 2f;
                float away = 1f - v, k = Logic.clamp(v);
                card.setPivotX(w / 2f);
                card.setPivotY(h / 2f);
                card.setTranslationX((origin[0] - cx) * away);
                card.setTranslationY((origin[1] - cy) * away);
                // Its size once out: whole, or smaller where it is taller than the screen.
                float fit = Math.min(1f, (getHeight() - dp(24)) / (float) h);
                // One scale both ways, so the card is never squeezed: stretched to the held tile's shape, its glass,
                // text and switches were drawn distorted, and with a wobble from the speed on top it looked like jelly
                // and not like a card opening. The held shape comes from a window onto it that opens with it instead.
                float from = Math.max(0.05f, Math.max(heldSize[0] / w, heldSize[1] / h));
                float scale = from + (fit - from) * v;
                card.setScaleX(scale);
                card.setScaleY(scale);
                float heldW = Math.min(w, heldSize[0] / from), heldH = Math.min(h, heldSize[1] / from);
                float heldRound = Glass.pillRadius(heldSize[0], heldSize[1]) / from;
                windowW = heldW + (w - heldW) * k;
                windowH = heldH + (h - heldH) * k;
                windowRound = heldRound + (dp(MEDIA_RADIUS) - heldRound) * k;
                // Open, nothing is cut: the sliders stretch past the card when pulled.
                boolean cut = k < 0.999f;
                if (card.getClipToOutline() != cut) card.setClipToOutline(cut);
                if (cut) card.invalidateOutline();
            }
            // The control centre blurs and dims behind the menu.
            sheetBack = shown;
            backdrop();
            if (leaving && v <= 0.01f && getVisibility() != GONE) {
                setVisibility(GONE);
                land();
            }
        }

        private void render(Object state) {
            if (state == null || tile == null) return;
            int s = stateOf(state);
            boolean active = s == STATE_ACTIVE;
            toggle.set(active, getVisibility() == VISIBLE);
            toggle.setEnabled(s != STATE_UNAVAILABLE);
            if (menu == Logic.MENU_TORCH) {
                torchLabel.setText(word(active ? "torch_on" : "torch_off"));
                if (!beam.held()) beam.set(active ? torchStrength : 0f, getVisibility() == VISIBLE);
                return;
            }
            // Hotspot devices, the default SIM and Do Not Disturb's end all show in the tile's state.
            refreshList();
        }

        private void watchList() {
            IntentFilter f = new IntentFilter();
            if (menu == Logic.MENU_BLUETOOTH) {
                f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
                f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
                f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
                f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            } else if (menu == Logic.MENU_WIFI) {
                f.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
                f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
                f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
                guard(() -> getContext().getSystemService(WifiManager.class).startScan());
            } else if (menu == Logic.MENU_DATA) {
                usage = null;
                audioThread.execute(() -> {
                    String used = readUsage();
                    main.post(() -> {
                        usage = used;
                        guard(this::refreshList);
                    });
                });
            }
            if (f.countActions() > 0) {
                getContext().registerReceiver(listReceiver, f, null, main, Context.RECEIVER_EXPORTED);
                listWatched = true;
            }
        }

        private void refreshList() {
            if (tile == null && !outputOpen) return;
            rows.clear();
            try {
                if (menu == Logic.MENU_BLUETOOTH) listBluetooth();
                else if (menu == Logic.MENU_WIFI) listWifi();
                else if (menu == Logic.MENU_DATA) listSims();
                else if (menu == Logic.MENU_HOTSPOT) listHotspot();
                else if (menu == Logic.MENU_DND) listDnd();
                else if (menu == Logic.MENU_OUTPUT) listOutputs();
            } catch (Throwable t) {
                Hook.log("menu not listed: " + t);
            }
            StringBuilder sig = new StringBuilder();
            for (Row r : rows) sig.append(r).append('\n');
            // Rebuilt only on a change: scans land every few seconds, and a rebuild under the finger lost the tap.
            if (sig.toString().equals(shownRows)) return;
            shownRows = sig.toString();
            list.removeAllViews();
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                boolean rule = !r.header && i + 1 < rows.size() && !rows.get(i + 1).header;
                addRow(r, rule);
            }
        }

        private void heading(String name, String side, Runnable sideAction) {
            Row r = new Row();
            r.header = true;
            r.name = name;
            r.side = side;
            r.sideAction = sideAction;
            rows.add(r);
        }

        private Row item(String icon, String name, String status, boolean on, Runnable action) {
            Row r = new Row();
            r.icon = icon;
            r.name = name;
            r.status = status;
            r.on = on;
            r.action = action;
            rows.add(r);
            return r;
        }

        private void listBluetooth() {
            BluetoothAdapter adapter = getContext().getSystemService(BluetoothManager.class).getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                item(null, word("bluetooth_off"), null, false, null);
                return;
            }
            List<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
            // Connected first.
            devices.sort((a, b) -> Boolean.compare(connected(b), connected(a)));
            heading(word("paired_devices"), null, null);
            for (BluetoothDevice d : devices) {
                boolean on = connected(d);
                String name = d.getAlias() != null ? d.getAlias() : d.getName() != null ? d.getName() : d.getAddress();
                item(Icons.BLUETOOTH, name, on ? word("connected") : null, on, () -> bluetoothTap(d, on));
            }
            if (devices.isEmpty()) item(null, word("no_paired"), null, false, null);
        }

        // SystemUI's own device object, as the stock detail uses: it connects each audio profile. The plain
        // BluetoothDevice call only returns an error code, so a failed connect did nothing without a word.
        private void bluetoothTap(BluetoothDevice d, boolean on) {
            Object cached = null;
            try {
                Object controller = XposedHelpers.getObjectField(tile, "mController");
                for (Object c : (Collection<?>) XposedHelpers.callMethod(controller, "getDevices")) {
                    if (d.equals(XposedHelpers.getObjectField(c, "mDevice"))) cached = c;
                }
            } catch (Throwable t) {
                Hook.log("bluetooth devices not read from SystemUI: " + t);
            }
            Hook.log("bluetooth " + (on ? "disconnect" : "connect") + (cached != null ? " via SystemUI" : " direct"));
            if (cached == null) {
                Hook.log("bluetooth result: " + XposedHelpers.callMethod(d, on ? "disconnect" : "connect"));
                return;
            }
            if (on) {
                XposedHelpers.callMethod(cached, "disconnect");
                return;
            }
            // The name differs between builds: R8 renamed it in this one.
            for (String m : new String[] {"connect", "connect$1", "connectDevice"}) {
                try {
                    XposedHelpers.callMethod(cached, m);
                    return;
                } catch (NoSuchMethodError e) {
                    // Try the next name.
                }
            }
            Hook.log("bluetooth connect method missing");
        }

        private boolean connected(BluetoothDevice d) {
            try {
                return (boolean) XposedHelpers.callMethod(d, "isConnected");
            } catch (Throwable t) {
                return false;
            }
        }

        private void listWifi() {
            WifiManager wifi = getContext().getSystemService(WifiManager.class);
            if (!wifi.isWifiEnabled()) {
                item(null, word("wifi_off"), null, false, null);
                return;
            }
            String current = ssid(wifi.getConnectionInfo().getSSID());
            Map<String, Integer> saved = new HashMap<>();
            List<WifiConfiguration> configs = wifi.getConfiguredNetworks();
            if (configs != null) for (WifiConfiguration c : configs) saved.put(ssid(c.SSID), c.networkId);
            List<ScanResult> scans = new ArrayList<>(wifi.getScanResults());
            scans.sort((a, b) -> Integer.compare(b.level, a.level));
            // One row per network name, strongest first, the connected one on top.
            Map<String, ScanResult> best = new java.util.LinkedHashMap<>();
            for (ScanResult s : scans) {
                String name = ssid(s.SSID);
                if (!name.isEmpty() && !best.containsKey(name)) best.put(name, s);
            }
            List<String> names = new ArrayList<>(best.keySet());
            if (names.remove(current)) names.add(0, current);
            if (names.size() > 12) names = names.subList(0, 12);
            // As ColorOS's: the saved networks in range, then the others under a heading with Refresh.
            boolean savedShown = false;
            for (String name : names) {
                boolean on = name.equals(current);
                Integer id = saved.get(name);
                if (!on && id == null) continue;
                if (!savedShown) heading(word("saved_networks"), null, null);
                savedShown = true;
                mark(item(Icons.WIFI, name, on ? word("connected") : null, on, on ? null : () -> wifiTap(wifi, name, id)), best.get(name));
            }
            heading(word("other_networks"), word("refresh"), () -> wifi.startScan());
            boolean others = false;
            for (String name : names) {
                if (name.equals(current) || saved.containsKey(name)) continue;
                others = true;
                mark(item(Icons.WIFI, name, null, false, () -> wifiTap(wifi, name, null)), best.get(name));
            }
            if (!others) item(null, word("searching"), null, false, null);
        }

        /**
         * As Samsung marks its networks, both at once: a lock where a password is asked, and the Wi-Fi generation, 6
         * for Wi-Fi 6, 6E for it on 6 GHz, 7 for Wi-Fi 7. Enhanced Open (OWE) asks no password, so it has no lock.
         */
        private void mark(Row r, ScanResult s) {
            if (s == null) return;
            String caps = s.capabilities == null ? "" : s.capabilities;
            r.lock = caps.contains("WEP") || caps.contains("PSK") || caps.contains("SAE") || caps.contains("EAP");
            int standard = s.getWifiStandard();
            r.standard = standard == ScanResult.WIFI_STANDARD_11BE ? "7"
                    : standard == ScanResult.WIFI_STANDARD_11AX ? (s.frequency >= 5925 ? "6E" : "6") : null;
        }

        private String ssid(String raw) {
            if (raw == null || raw.equals("<unknown ssid>")) return "";
            return raw.length() > 1 && raw.startsWith("\"") && raw.endsWith("\"") ? raw.substring(1, raw.length() - 1) : raw;
        }

        // SystemUI's own network entry first, as the stock detail connects. A network that needs a password
        // opens Wi-Fi settings, because only Settings can ask for it.
        private void wifiTap(WifiManager wifi, String name, Integer id) {
            Object entry = null;
            try {
                Object tracker = XposedHelpers.getObjectField(
                        XposedHelpers.getObjectField(tile, "accessPointController"), "mWifiPickerTracker");
                for (Object e : (List<?>) XposedHelpers.callMethod(tracker, "getWifiEntries")) {
                    if (name.equals(XposedHelpers.callMethod(e, "getSsid"))) entry = e;
                }
            } catch (Throwable t) {
                Hook.log("wifi entries not read from SystemUI: " + t);
            }
            Hook.log("wifi connect " + (entry != null ? "via SystemUI" : "direct") + ", saved " + (id != null));
            if (entry != null) {
                boolean open = (int) XposedHelpers.callMethod(entry, "getSecurity") == 0;
                boolean ready = ((boolean) XposedHelpers.callMethod(entry, "isSaved") || open)
                        && !(boolean) XposedHelpers.callMethod(entry, "shouldEditBeforeConnect");
                if (ready && (boolean) XposedHelpers.callMethod(entry, "canConnect")) {
                    XposedHelpers.callMethod(entry, "connect", new Object[] {null});
                    return;
                }
            }
            if (id != null && (entry == null || (boolean) XposedHelpers.callMethod(entry, "isSaved"))) connectWifi(wifi, id);
            else openTileSettings();
        }

        private void connectWifi(WifiManager wifi, int networkId) {
            try {
                // SystemApi, held by SystemUI. A new network still needs its password, so only saved ones connect here.
                Class<?> listener = Class.forName("android.net.wifi.WifiManager$ActionListener");
                WifiManager.class.getMethod("connect", int.class, listener).invoke(wifi, networkId, null);
            } catch (Throwable t) {
                Hook.log("wifi not connected: " + t);
            }
        }

        /** Each SIM as ColorOS lists it: its slot on a green card, its name, the data used, and a radio for data. */
        private void listSims() {
            android.telephony.SubscriptionManager subs = getContext().getSystemService(android.telephony.SubscriptionManager.class);
            List<android.telephony.SubscriptionInfo> infos = subs.getActiveSubscriptionInfoList();
            if (infos == null || infos.isEmpty()) {
                item(null, word("no_sim"), null, false, null);
                return;
            }
            int data = android.telephony.SubscriptionManager.getDefaultDataSubscriptionId();
            for (android.telephony.SubscriptionInfo info : infos) {
                int id = info.getSubscriptionId();
                boolean picked = id == data;
                Runnable pick = picked ? null : () -> audioThread.execute(() -> {
                    try {
                        XposedHelpers.callMethod(subs, "setDefaultDataSubId", id);
                    } catch (Throwable t) {
                        Hook.log("data SIM not set: " + t);
                    }
                });
                Row r = item(null, String.valueOf(info.getDisplayName()), picked ? usage : null, false, pick);
                r.badge = String.valueOf(info.getSimSlotIndex() + 1);
                r.radio = picked;
            }
        }

        // shortcut: the whole phone's mobile data, not each SIM's; per SIM needs each one's subscriber id.
        private String readUsage() {
            try {
                android.app.usage.NetworkStatsManager stats = getContext().getSystemService(android.app.usage.NetworkStatsManager.class);
                java.util.Calendar c = java.util.Calendar.getInstance();
                long now = c.getTimeInMillis();
                c.set(java.util.Calendar.HOUR_OF_DAY, 0);
                c.set(java.util.Calendar.MINUTE, 0);
                c.set(java.util.Calendar.SECOND, 0);
                c.set(java.util.Calendar.MILLISECOND, 0);
                long today = c.getTimeInMillis();
                c.set(java.util.Calendar.DAY_OF_MONTH, 1);
                long month = c.getTimeInMillis();
                return word("data_used", android.text.format.Formatter.formatShortFileSize(getContext(), used(stats, today, now)),
                        android.text.format.Formatter.formatShortFileSize(getContext(), used(stats, month, now)));
            } catch (Throwable t) {
                Hook.log("data usage not read: " + t);
                return null;
            }
        }

        private long used(android.app.usage.NetworkStatsManager stats, long from, long to) throws Exception {
            android.app.usage.NetworkStats.Bucket b = stats.querySummaryForDevice(android.net.ConnectivityManager.TYPE_MOBILE, null, from, to);
            return b.getRxBytes() + b.getTxBytes();
        }

        /** As ColorOS's: the hotspot's name, its password, and how many devices use it. */
        private void listHotspot() {
            try {
                Object config = XposedHelpers.callMethod(getContext().getSystemService(WifiManager.class), "getSoftApConfiguration");
                item(null, String.valueOf(XposedHelpers.callMethod(config, "getSsid")), word("name"), false, null);
                // Not on the lock screen: anyone holding the phone could read it there.
                String password = keyguard.isKeyguardLocked() ? word("unlock_to_see") : (String) XposedHelpers.callMethod(config, "getPassphrase");
                if (password != null) item(null, password, word("password"), false, null);
            } catch (Throwable t) {
                Hook.log("hotspot details not read: " + t);
            }
            int n = hotspotDevices();
            if (n >= 0) item(null, n == 1 ? word("device_connected") : word("devices_connected", n), null, false, null);
        }

        private int hotspotDevices() {
            for (String field : new String[] {"mHotspotController", "hotspotController", "mController"}) {
                try {
                    return (int) XposedHelpers.callMethod(XposedHelpers.getObjectField(tile, field), "getNumConnectedDevices");
                } catch (Throwable t) {
                    // The next name.
                }
            }
            Hook.log("hotspot devices not read");
            return -1;
        }

        /** As ColorOS's: when it ends, and how long it stays on; while it is off, only a line saying so. */
        private void listDnd() {
            android.app.NotificationManager notes = getContext().getSystemService(android.app.NotificationManager.class);
            boolean on = (int) XposedHelpers.callMethod(notes, "getZenMode") != 0;
            listScroll.setVisibility(on ? VISIBLE : GONE);
            note.setVisibility(on ? GONE : VISIBLE);
            long end = on ? dndEnd(notes) : 0;
            sub.setVisibility(end > 0 ? VISIBLE : GONE);
            if (end > 0) sub.setText(word("off_at", DateFormat.getTimeFormat(getContext()).format(new java.util.Date(end))));
            if (!on) return;
            // A length set elsewhere is not one of these, so none is picked.
            int picked = end <= 0 ? 0 : dndHours > 0 ? dndHours : -1;
            for (int hours : new int[] {0, 1, 2, 8}) {
                item(null, hours == 0 ? word("dnd_until_off") : word("hours", hours), null, false,
                        () -> setDnd(notes, hours)).radio = hours == picked;
            }
        }

        private long dndEnd(android.app.NotificationManager notes) {
            try {
                Object rule = XposedHelpers.getObjectField(XposedHelpers.callMethod(notes, "getZenModeConfig"), "manualRule");
                Object id = rule == null ? null : XposedHelpers.getObjectField(rule, "conditionId");
                return id == null ? 0 : (long) XposedHelpers.callStaticMethod(
                        XposedHelpers.findClass("android.service.notification.ZenModeConfig", null), "tryParseCountdownConditionId", id);
            } catch (Throwable t) {
                Hook.log("do not disturb end not read: " + t);
                return 0;
            }
        }

        /** Do Not Disturb on for some hours, or until turned off, as the system's own dialog sets it. */
        private void setDnd(android.app.NotificationManager notes, int hours) {
            dndHours = hours;
            Object id = hours == 0 ? null : XposedHelpers.callStaticMethod(
                    XposedHelpers.findClass("android.service.notification.ZenModeConfig", null), "toCountdownConditionId",
                    System.currentTimeMillis() + hours * 3_600_000L);
            XposedHelpers.callMethod(notes, "setZenMode", new Class<?>[] {int.class, android.net.Uri.class, String.class},
                    1, id, "ColorCC");
        }

        private void addRow(Row r, boolean rule) {
            Context ctx = getContext();
            LinearLayout line = horizontal(ctx);
            line.setGravity(Gravity.CENTER_VERTICAL);
            if (r.header) {
                TextView name = label(ctx, 13, 0x99FFFFFF, 1);
                name.setText(r.name);
                line.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                if (r.side != null) {
                    TextView side = label(ctx, 13, Color.WHITE, 1);
                    side.setText(r.side);
                    side.setPadding(dp(12), dp(8), 0, dp(8));
                    side.setOnClickListener(v -> guard(r.sideAction));
                    line.addView(side);
                }
                list.addView(line, new LinearLayout.LayoutParams(-1, dp(40)));
                return;
            }
            boolean marked = r.icon != null || r.badge != null;
            if (r.badge != null) {
                TextView badge = label(ctx, 12, Color.WHITE, 1);
                badge.setText(r.badge);
                badge.setGravity(Gravity.CENTER);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                GradientDrawable green = new GradientDrawable();
                green.setColor(0xFF22B14C);
                green.setCornerRadius(dp(4));
                badge.setBackground(green);
                LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(20), dp(26));
                badgeParams.leftMargin = dp(2);
                badgeParams.rightMargin = dp(18);
                line.addView(badge, badgeParams);
            } else if (r.icon != null) {
                int tint = r.on ? theme(ACTIVE_BLUE_LIGHT) : Color.WHITE;
                ImageView icon = new ImageView(ctx);
                icon.setImageDrawable(Icons.of(r.icon));
                icon.setImageTintList(ColorStateList.valueOf(tint));
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(24), dp(24));
                iconParams.rightMargin = dp(16);
                View shown = icon;
                if (r.lock || r.standard != null) {
                    // On the icon's corners, as Samsung's: the lock at the bottom, the Wi-Fi generation at the top.
                    FrameLayout holder = new FrameLayout(ctx);
                    holder.setClipChildren(false);
                    holder.addView(icon, new FrameLayout.LayoutParams(-1, -1));
                    if (r.lock) {
                        ImageView lock = new ImageView(ctx);
                        lock.setImageDrawable(Icons.of(Icons.LOCK));
                        lock.setImageTintList(ColorStateList.valueOf(tint));
                        FrameLayout.LayoutParams lockParams = new FrameLayout.LayoutParams(dp(10), dp(10), Gravity.BOTTOM | Gravity.END);
                        lockParams.rightMargin = -dp(3);
                        lockParams.bottomMargin = -dp(1);
                        holder.addView(lock, lockParams);
                    }
                    if (r.standard != null) {
                        TextView standard = label(ctx, 9, tint, 1);
                        standard.setText(r.standard);
                        standard.setTypeface(Typeface.DEFAULT_BOLD);
                        standard.setIncludeFontPadding(false);
                        FrameLayout.LayoutParams standardParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
                        standardParams.rightMargin = -dp(6);
                        standardParams.topMargin = -dp(3);
                        holder.addView(standard, standardParams);
                    }
                    shown = holder;
                }
                line.addView(shown, iconParams);
            }
            LinearLayout texts = new LinearLayout(ctx);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = label(ctx, 16, Color.WHITE, 1);
            name.setText(r.name);
            texts.addView(name);
            if (r.status != null) {
                TextView status = label(ctx, 13, 0x99FFFFFF, 2);
                status.setText(r.status);
                texts.addView(status);
            }
            line.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            if (r.radio != null) {
                LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(dp(22), dp(22));
                radioParams.leftMargin = dp(12);
                line.addView(radio(ctx, r.radio), radioParams);
            }
            if (r.action != null) {
                // A ripple, so a tap shows it landed even while the change takes its time.
                GradientDrawable mask = new GradientDrawable();
                mask.setColor(Color.WHITE);
                mask.setCornerRadius(dp(12));
                line.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, mask));
                line.setOnClickListener(v -> {
                    Hook.log("menu row tapped: " + r.name);
                    guard(r.action);
                    // Changes take a moment; the broadcasts and the tile also refresh it when they land.
                    main.postDelayed(() -> guard(this::refreshList), 1200);
                });
            }
            list.addView(line, new LinearLayout.LayoutParams(-1, dp(r.status != null ? 62 : LIST_ROW)));
            if (rule) {
                View v = new View(ctx);
                v.setBackgroundColor(0x1FFFFFFF);
                LinearLayout.LayoutParams ruleParams = new LinearLayout.LayoutParams(-1, 1);
                ruleParams.leftMargin = marked ? dp(40) : 0;
                list.addView(v, ruleParams);
            }
        }

        /** ColorOS's radio: a grey ring, or a blue disc with a white dot when picked. */
        private View radio(Context ctx, boolean picked) {
            GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ImageView v = new ImageView(ctx);
            if (picked) {
                ring.setColor(theme(ACTIVE_BLUE));
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(Color.WHITE);
                v.setImageDrawable(dot);
                v.setPadding(dp(7), dp(7), dp(7), dp(7));
            } else {
                ring.setStroke(dp(1.5f), 0x80FFFFFF);
            }
            v.setBackground(ring);
            return v;
        }

        private boolean findTorch() {
            try {
                CameraManager cameras = getContext().getSystemService(CameraManager.class);
                for (String id : cameras.getCameraIdList()) {
                    CameraCharacteristics c = cameras.getCameraCharacteristics(id);
                    Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                    if (!Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                            || facing == null || facing != CameraCharacteristics.LENS_FACING_BACK) continue;
                    Integer max = c.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
                    torchCamera = id;
                    // A torch without levels is only on or off: the beam then goes all the way or not at all.
                    torchMax = max == null || max < 2 ? 1 : max;
                    torchLevel = -1;
                    torchStrength = torchMax < 2 ? 1f : cameras.getTorchStrengthLevel(id) / (float) torchMax;
                    return true;
                }
            } catch (Throwable t) {
                Hook.log("torch levels missing: " + t);
            }
            torchCamera = null;
            return false;
        }

        private void onTorch(float value) {
            SheetPopupMotion.onTorch(this, value);
        }

        private void openTileSettings() {
            if (outputOpen) {
                samsungOutput(outputPackage);
                return;
            }
            if (volumesOpen) {
                openSettings(Settings.ACTION_SOUND_SETTINGS);
                return;
            }
            if (brightnessOpen) {
                openSettings(Settings.ACTION_DISPLAY_SETTINGS);
                return;
            }
            Object intent = tile == null ? null : XposedHelpers.callMethod(tile, "getLongClickIntent");
            if (intent instanceof Intent) {
                startSettings(new Intent((Intent) intent));
                return;
            }
            // Samsung gives some tiles no page of their own: the system's page for it, so every device and network
            // the menu does not list can still be reached.
            String[] pages = {null, Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_BLUETOOTH_SETTINGS,
                    Settings.ACTION_DATA_USAGE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, null};
            if (pages[menu] != null) openSettings(pages[menu]);
        }
    }

    /** One line of a tile's menu: a section heading, or an item with an icon or SIM card, a second line and a radio. */
    private static final class Row {
        boolean header;
        String icon;
        /** Marks on the icon's corners, as Samsung's: a lock where a password is asked, the Wi-Fi generation as "6". */
        boolean lock;
        String standard;
        String badge;
        String name;
        String status;
        boolean on;
        /** Null for none, else whether it is the one picked. */
        Boolean radio;
        /** A heading's action at its right, as Refresh. */
        String side;
        Runnable action;
        Runnable sideAction;

        @Override public String toString() {
            return header + "|" + icon + "|" + lock + "|" + standard + "|" + badge + "|" + name + "|" + status + "|" + on + "|"
                    + radio + "|" + side;
        }
    }

    /**
     * ColorOS's torch menu: the torch at the bottom of a glass box, its beam above it up to a curved line the finger
     * drags. Higher is brighter; at the bottom it is off. A dotted curve marks the top. A tap turns it on or off.
     */
    private final class TorchBeam extends View {
        /** ColorOS's torch box is 415 of its video's pixels across: the torch and the line are measured in those. */
        private static final float BOX = 415f;
        /** The beam's picture runs this far past the light's edge either side, where its colours lie. */
        private static final float BEAM_EDGE = 1.15f;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint light = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint metal = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint led = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        /** ColorOS's torch below its lens ring: a flared head and a body, with the slot its switch slides in cut out. */
        private final android.graphics.Path torch = new android.graphics.Path();
        private final android.graphics.DashPathEffect dots;
        /**
         * Pictures drawn once on the CPU and stretched to each size: a soft round glow, and the beam. Drawn as
         * gradient ovals on the GPU, the beam showed a square flashing in and out as it was dragged on some phones.
         */
        private final Bitmap sprite = glowSprite();
        private final Bitmap beamSprite = beamSprite();
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private final Motion.Value level;
        private final Consumer<Float> listener;
        private boolean held;
        private boolean moved;
        private float downY;
        private float downLevel;

        TorchBeam(Context ctx, Consumer<Float> listener) {
            super(ctx);
            this.listener = listener;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setColor(Color.WHITE);
            dots = new android.graphics.DashPathEffect(new float[] {0.1f, dp(7)}, 0f);
            metal.setColor(0xFFF2F2F2);
            led.setColor(0xFFFF6A2B);
            torch.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            torch.moveTo(-18.5f, 11.5f);
            torch.quadTo(-18.5f, 9.5f, -16.5f, 9.5f);
            torch.lineTo(16.5f, 9.5f);
            torch.quadTo(18.5f, 9.5f, 18.5f, 11.5f);
            torch.cubicTo(18.5f, 17.5f, 12f, 21f, 10.3f, 26f);
            torch.lineTo(10.3f, 66f);
            torch.quadTo(10.3f, 70f, 6.3f, 70f);
            torch.lineTo(-6.3f, 70f);
            torch.quadTo(-10.3f, 70f, -10.3f, 66f);
            torch.lineTo(-10.3f, 26f);
            torch.cubicTo(-12f, 21f, -18.5f, 17.5f, -18.5f, 11.5f);
            torch.close();
            torch.addRoundRect(-5.85f, 26.5f, 5.85f, 49f, 5.85f, 5.85f, android.graphics.Path.Direction.CW);
            glow.setFilterBitmap(true);
            level = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> invalidate());
        }

        boolean held() { return held; }

        void set(float value, boolean animate) {
            if (animate) level.to(value);
            else level.snap(value);
        }

        /** Where the torch's head is, and how far up the beam reaches at full strength. */
        private float base() { return getHeight() - dp(100); }
        private float reach() { return base() - getHeight() * 0.2f; }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    held = true;
                    moved = false;
                    downY = e.getY();
                    downLevel = Logic.clamp(level.value());
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!moved && Math.abs(e.getY() - downY) < ViewConfiguration.get(getContext()).getScaledTouchSlop()) return true;
                    moved = true;
                    float v = Logic.clamp(downLevel + (downY - e.getY()) / reach());
                    level.snap(v);
                    listener.accept(v);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved) {
                        float to = level.value() > 0.03f ? 0f : Math.max(0.1f, sheet.torchStrength);
                        level.to(to);
                        listener.accept(to);
                    }
                    held = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    held = false;
                    return true;
                default:
                    return true;
            }
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), u = w / BOX, cx = w / 2f, base = base(), reach = reach(), top = base - reach;
            float wide = w * 0.37f;
            // The dotted curve: as far as the beam goes.
            line.setPathEffect(dots);
            line.setStrokeWidth(dp(2));
            line.setAlpha(110);
            curve(cx, top, wide, wide * 0.19f);
            c.drawPath(path, line);
            float v = Logic.clamp(level.value());
            // As ColorOS's: a short straight bar just over the torch's head when off, rising, widening and bending
            // with the beam.
            float y = base - 9f * u - (reach - 9f * u) * v, half = 30f * u + (wide - 30f * u) * v;
            if (v > 0.01f) {
                // The beam, from the lens up to the line, a little narrower than the line.
                float spread = half * 0.87f * BEAM_EDGE;
                oval.set(cx - spread, y - 4f * u, cx + spread, base + 2f * u);
                c.drawBitmap(beamSprite, null, oval, light);
                // The lens itself, lit.
                glowAt(c, cx, base, 14f * u, 8f * u, 0xFFFFFFFF);
            }
            line.setPathEffect(null);
            line.setStrokeWidth(6f * u);
            line.setAlpha(255);
            curve(cx, y, half, half * 0.18f * v);
            c.drawPath(path, line);
            int save = c.save();
            c.translate(cx, base);
            c.scale(u, u);
            c.drawRoundRect(-18.5f, 0f, 18.5f, 7.5f, 3f, 3f, metal);
            c.drawPath(torch, metal);
            // Its switch slides up as it comes on, a little orange light on it.
            float thumb = 33.3f - 4.6f * Logic.clamp(v * 8f);
            c.drawRoundRect(-3f, thumb, 3f, thumb + 12f, 3f, 3f, metal);
            c.drawCircle(0f, thumb + 4.6f, 1.3f, led);
            c.restoreToCount(save);
        }

        /** A soft oval of light, brightest in the middle and gone at its edge. */
        private void glowAt(Canvas c, float x, float y, float rx, float ry, int color) {
            if (rx < 1f || ry < 1f) return;
            glow.setColorFilter(new android.graphics.PorterDuffColorFilter(color | 0xFF000000, android.graphics.PorterDuff.Mode.SRC_IN));
            glow.setAlpha(color >>> 24);
            oval.set(x - rx, y - ry, x + rx, y + ry);
            c.drawBitmap(sprite, null, oval, glow);
        }

        /** White, fading out to nothing at its edge, half strength just past the middle. */
        private Bitmap glowSprite() {
            int n = 96;
            Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new android.graphics.RadialGradient(n / 2f, n / 2f, n / 2f, new int[] {0xFFFFFFFF, 0x80FFFFFF, 0x00FFFFFF},
                    new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            new Canvas(b).drawRect(0, 0, n, n, p);
            return b;
        }

        /** The beam, its lens at the bottom. */
        private Bitmap beamSprite() {
            int n = 160, m = 200;
            int[] px = new int[n * m];
            for (int j = 0; j < m; j++) {
                for (int i = 0; i < n; i++) px[(m - 1 - j) * n + i] = Logic.beam(((i + 0.5f) / n * 2f - 1f) * BEAM_EDGE, (j + 0.5f) / m);
            }
            return Bitmap.createBitmap(px, n, m, Bitmap.Config.ARGB_8888);
        }

        /** An arch with its middle at y and its ends that much lower. */
        private void curve(float cx, float y, float half, float sag) {
            path.reset();
            path.moveTo(cx - half, y + sag);
            path.quadTo(cx, y - sag, cx + half, y + sag);
        }
    }

    /**
     * A menu's or the player's close: its opening played backwards along the same curve, from where the opening got
     * to, or from the curve's overshoot once it settled, so it starts at rest. A spring back to 0 is a different move;
     * this is the way it came. It keeps the spring in step, so opening again mid-way grows from where it is.
     */
    private final class Rewind implements android.animation.ValueAnimator.AnimatorUpdateListener {
        private final Motion.Value show;
        private final Motion.Listener out;
        private android.animation.ValueAnimator run;
        private float reach = 1f;

        Rewind(Motion.Value show, Motion.Listener out) {
            this.show = show;
            this.out = out;
        }

        void start() {
            stop();
            float[] curve = Logic.Spring.MENU;
            float v = show.value(), peak = Logic.springPeak(curve), top = Logic.springAt(curve, peak);
            boolean rising = show.running() && show.velocity() > 0f && v < top;
            float from = rising ? Logic.springTimeOf(curve, v) : peak;
            reach = rising ? 1f : v / top;
            show.snap(v);
            run = android.animation.ValueAnimator.ofFloat(from, 0f);
            // The opening backwards, played faster: a close at the opening's own pace felt slower than it, as a way
            // out should be quicker than the way in.
            run.setDuration(Math.round(from * 1000f / CLOSE_PACE));
            run.setInterpolator(new android.view.animation.LinearInterpolator());
            run.addUpdateListener(this);
            run.start();
        }

        @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
            float t = (float) a.getAnimatedValue();
            float v = reach * Logic.springAt(Logic.Spring.MENU, t);
            show.track(v);
            guard(() -> out.onValue(v, -reach * Logic.springSpeed(Logic.Spring.MENU, t)));
        }

        void stop() {
            if (run == null) return;
            run.removeAllUpdateListeners();
            run.cancel();
            run = null;
        }
    }

    /** A ColorOS switch: a pill that turns blue, with a white knob that slides across. */
    private final class Toggle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Motion.Value on;

        Toggle(Context ctx) {
            super(ctx);
            setClickable(true);
            on = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> invalidate());
        }

        void set(boolean value, boolean animate) {
            if (animate) on.to(value ? 1f : 0f);
            else on.snap(value ? 1f : 0f);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), v = Logic.clamp(on.value());
            paint.setColor((int) argb.evaluate(v, 0x40FFFFFF, theme(ACTIVE_BLUE)));
            c.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
            float pad = h * 0.12f, r = h / 2f - pad;
            paint.setColor(Color.WHITE);
            c.drawCircle(pad + r + on.value() * (w - 2 * pad - 2 * r), h / 2f, r, paint);
        }
    }

    // ---- tiles ----

    private final class Bound {
        final Object tile;
        final Object callback;
        final Consumer<Object> apply;

        Bound(Object tile, Consumer<Object> apply) throws ClassNotFoundException {
            this.tile = tile;
            this.apply = apply;
            ClassLoader cl = tile.getClass().getClassLoader();
            Class<?> type = Class.forName("com.android.systemui.plugins.qs.QSTile$Callback", false, cl);
            callback = Proxy.newProxyInstance(cl, new Class<?>[] {type}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "ColorCC.Callback";
                    case "onStateChanged":
                        // Tiles report from background threads; views may only change on main.
                        main.post(() -> guard(() -> deliver(args[0])));
                        return null;
                    default: return null;
                }
            });
            XposedHelpers.callMethod(tile, "addCallback", callback);
            Object state = XposedHelpers.callMethod(tile, "getState");
            if (state != null) apply.accept(state);
        }

        /** The last state a tile reported while the shade closed, shown once the close ends or turns back. */
        Object held;

        /**
         * Not while the shade closes: tiles report as Samsung stops listening near the end of a close, and the Wi-Fi
         * and Bluetooth icons flickered between their colours as the panel went.
         */
        void deliver(Object state) {
            if (HeaderLayoutHelper.holdTileDuringOpen(this, state)) return;
            // Shut too: shown as the shade reported shut, the panel was still fading out and the fills drained in its
            // last frames. The next opening shows them.
            if (!open || closing) {
                held = state;
                heldStates++;
                return;
            }
            held = null;
            apply.accept(state);
        }

        void release() {
            Object state = held;
            held = null;
            if (state != null) apply.accept(state);
        }
    }

    /** Tile reports held back during closes since the last log, as evidence for the flicker. */
    private int heldStates;

    /** Every tile report held back during a close, shown now. */
    private void releaseHeld() {
        for (Bound b : bound) guard(b::release);
        if (sheet.watch != null) guard(sheet.watch::release);
        if (heldStates > 0) Hook.log("tile reports held during the close: " + heldStates);
        heldStates = 0;
    }

    /** Samsung's tiles. One UI 8 keeps Wi-Fi and Bluetooth in its top bar, out of the host's list: asked for there. */
    private static List<Object> hostTiles() {
        List<Object> all = new ArrayList<>((Collection<?>) XposedHelpers.callMethod(Hook.host, "getTiles"));
        if (!Hook.oneUi8) return all;
        for (String spec : new String[] {"Wifi", "Bluetooth"}) {
            boolean has = false;
            for (Object t : all) has |= Logic.kind((String) XposedHelpers.callMethod(t, "getTileSpec")) == Logic.kind(spec);
            if (has) continue;
            try {
                // The same shared instance Samsung's top bar uses; asking again only re-adds "Bar" to a set.
                Object t = XposedHelpers.callMethod(XposedHelpers.getObjectField(Hook.host, "interactor"), "getTileBySpecString", spec);
                if (t != null) all.add(t);
                else Hook.log("no top bar tile " + spec + " on One UI 8");
            } catch (Throwable e) {
                Hook.log("top bar tile " + spec + " not read: " + e);
            }
        }
        return all;
    }

    /** Returns true when the tile views were rebuilt. */
    private boolean syncTiles() {
        List<Object> now = new ArrayList<>();
        for (Object t : hostTiles()) {
            if ((boolean) XposedHelpers.callMethod(t, "isAvailable")) now.add(t);
        }
        // The rows chosen in the editor, in landscape too: capped there at what fit the screen's height, it was two rows
        // whatever was chosen. The two panes shrink together to fit instead, see arrange.
        int rowsNow = tileRows;
        if (now.equals(currentTiles) && rowsNow == pageRows) return false;

        unbindTiles();
        currentTiles = now;
        pageRows = rowsNow;
        // Invisible, not gone: a phone without one of these tiles keeps the same layout.
        wifiCard.setVisibility(INVISIBLE);
        bluetoothCard.setVisibility(INVISIBLE);
        simCard.setVisibility(INVISIBLE);

        List<Object> grid = new ArrayList<>();
        pinViews.clear();
        for (Object t : now) {
            String spec = (String) XposedHelpers.callMethod(t, "getTileSpec");
            int kind = Logic.kind(spec);
            if (kind == Logic.WIFI) wifiCard.bind(t);
            else if (kind == Logic.BLUETOOTH) bluetoothCard.bind(t);
            else if (kind == Logic.MOBILE_DATA) simCard.bind(t);
            else if (pins.containsKey(spec)) pinViews.put(spec, pinView(t));
            else grid.add(t);
        }
        // Only the rows the tiles fill: four rows for six tiles left two empty, and the column then scrolled into them
        // before a swipe up could close the shade.
        gridRowCount = Math.min(rowsNow, Logic.pages(grid.size(), TILES_PER_ROW));
        pager.setTiles(grid, gridRowCount * TILES_PER_ROW);
        arrange();
        blocks.arrange(layout);
        return true;
    }

    /** A tile put among the cards: only its disc, filling its cell, as a card one cell wide; made bigger, a card. */
    private View pinView(Object tile) {
        int[] size = Logic.pinSize(pins.get((String) XposedHelpers.callMethod(tile, "getTileSpec")));
        if (size[0] > 1 || size[1] > 1) {
            // As the Wi-Fi card: its disc and its name and state beside it, or under it two rows high.
            Card card = new Card(getContext());
            Body body = new Body(card, tileBase);
            body.pressable();
            tileBodies.add(body);
            card.body = body;
            card.bind(tile);
            return card;
        }
        Disc disc = new Disc(getContext(), dp(TILE_ICON));
        guard(() -> disc.style((String) XposedHelpers.callMethod(tile, "getTileSpec")));
        wireTile(disc, tile);
        Body body = new Body(disc, tileBase);
        body.pressable();
        tileBodies.add(body);
        int[] last = {-1};
        bindTile(tile, state -> {
            int s = stateOf(state);
            boolean toggled = last[0] != -1 && last[0] != s && interactive;
            last[0] = s;
            disc.render(state, toggled);
            if (toggled && !disc.ownAnimation) body.press.kick(TOGGLE_KICK);
            disc.setContentDescription(text(state, "label"));
            disc.setStateDescription(word(s == STATE_ACTIVE ? "on" : "off"));
        });
        return disc;
    }

    private void unbindTiles() {
        for (Bound b : bound) {
            guard(() -> XposedHelpers.callMethod(b.tile, "removeCallback", b.callback));
            if (open) guard(() -> XposedHelpers.callMethod(b.tile, "setListening", this, false));
        }
        bound.clear();
        tileBodies.clear();
        lateIcons.clear();
    }

    private void bindTile(Object tile, Consumer<Object> apply) {
        try {
            bound.add(new Bound(tile, apply));
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    void feel(View v) {
        if (v != null) v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    void clickTile(Object tile, View v) {
        guard(() -> XposedHelpers.callMethod(tile, "click", new Object[] {null}));
    }

    void longClickTile(Object tile, View v) {
        guard(() -> {
            if (TileLongPressHelper.handleLongPress(this, tile, v)) return;
            if (Logic.menu(String.valueOf(XposedHelpers.callMethod(tile, "getTileSpec"))) != Logic.MENU_NONE) {
                swell(v, () -> sheet.open(tile, v));
                return;
            }
            Object intent = XposedHelpers.callMethod(tile, "getLongClickIntent");
            if (intent instanceof Intent) startSettings(new Intent((Intent) intent));
        });
    }

    private void wireTile(View view, Object tile) {
        view.setOnClickListener(v -> clickTile(tile, v));
        // As ColorOS: tiles with a menu open it, the others open their settings.
        view.setOnLongClickListener(v -> {
            longClickTile(tile, v);
            return true;
        });
        WideTileTextPopup.bind(this, view, tile);
    }

    private static int stateOf(Object state) {
        return XposedHelpers.getIntField(state, "state");
    }

    private static CharSequence text(Object state, String field) {
        return (CharSequence) XposedHelpers.getObjectField(state, field);
    }

    /**
     * What a tile icon draws from: its animated or plain resource, or its drawable. Samsung's icon classes keep
     * these in mAnimatedResId, mResId, mId and mDrawable. Anything else is compared as itself.
     */
    private static Object iconSource(Object icon) {
        for (String field : new String[] {"mAnimatedResId", "mResId", "mId"}) {
            java.lang.reflect.Field f = XposedHelpers.findFieldIfExists(icon.getClass(), field);
            if (f == null) continue;
            try {
                return icon.getClass().getName() + "#" + f.getInt(icon);
            } catch (Throwable t) {
                return icon;
            }
        }
        java.lang.reflect.Field drawable = XposedHelpers.findFieldIfExists(icon.getClass(), "mDrawable");
        if (drawable != null) {
            try {
                Object d = drawable.get(icon);
                if (d != null) return d;
            } catch (Throwable ignored) {
                // Falls through to the icon itself.
            }
        }
        return icon;
    }

    /**
     * Samsung's AnimationIcon draws a frame-by-frame move from the previous state, and keeps the finished picture
     * as its plain resource: the sound mode tile pairs quick_panel_icon_sound with soundmode_on_00039, its last
     * frame. Drawing the animation showed its first frame, so Vibrate had the sound icon. Null for other icons.
     */
    private Drawable stillDrawable(Object icon) {
        if (XposedHelpers.findFieldIfExists(icon.getClass(), "mAnimatedResId") == null) return null;
        java.lang.reflect.Field still = XposedHelpers.findFieldIfExists(icon.getClass(), "mResId");
        try {
            int id = still == null ? 0 : still.getInt(icon);
            return id == 0 ? null : getContext().getDrawable(id);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object iconOf(Object state) {
        Object supplier = XposedHelpers.getObjectField(state, "iconSupplier");
        Object icon = supplier instanceof java.util.function.Supplier
                ? ((java.util.function.Supplier<?>) supplier).get() : null;
        return icon != null ? icon : XposedHelpers.getObjectField(state, "icon");
    }

    // ---- actions ----

    /**
     * Adaptive brightness (Settings.System screen_brightness_mode, 1 automatic) or extra brightness (Settings.Secure
     * screen_extra_brightness, 1 on), for the current user, read and written as Samsung's own brightness panel does.
     * Binder calls: off the main thread. -1 when it cannot be read.
     */
    /** Dark mode on or off, as One UI's dark mode tile sets it. Off the main thread. */
    private void writeDarkMode(boolean on) {
        try {
            android.app.UiModeManager modes = getContext().getSystemService(android.app.UiModeManager.class);
            // A system API, which SystemUI may call; the public one below is the fallback.
            if (!(boolean) XposedHelpers.callMethod(modes, "setNightModeActivated", on)) {
                modes.setNightMode(on ? android.app.UiModeManager.MODE_NIGHT_YES : android.app.UiModeManager.MODE_NIGHT_NO);
            }
        } catch (Throwable t) {
            Hook.log("dark mode not set: " + t);
        }
    }

    /** Samsung's keys, as its brightness menu reads and writes them: extra brightness is a secure setting. */
    private static final String EXTRA_BRIGHTNESS = "screen_extra_brightness", COLOUR_TONE = "ead_enabled";

    /** An on/off setting of the current user, from Settings.System or Settings.Secure. */
    private boolean readSetting(Class<?> table, String key) {
        try {
            return (int) XposedHelpers.callStaticMethod(table, "getIntForUser", getContext().getContentResolver(), key, 0, -2) == 1;
        } catch (Throwable t) {
            Hook.log("setting " + key + " not read: " + t);
            return false;
        }
    }

    private void writeSetting(Class<?> table, String key, boolean on) {
        try {
            XposedHelpers.callStaticMethod(table, "putIntForUser", getContext().getContentResolver(), key, on ? 1 : 0, -2);
        } catch (Throwable t) {
            Hook.log("setting " + key + " not written: " + t);
        }
    }

    /** One of Samsung's build switches in QpRune; true where it cannot be read, so nothing is hidden by mistake. */
    private boolean samsungRune(String name) {
        try {
            return XposedHelpers.getStaticBooleanField(XposedHelpers.findClass("com.android.systemui.QpRune", getContext().getClassLoader()), name);
        } catch (Throwable t) {
            return true;
        }
    }

    private void openEditor() {
        fitEditor();
        long start = SystemClock.uptimeMillis();
        // Evidence for a pencil that needs two taps: whether the first reached here, and the editor's state then.
        Hook.log("pencil tapped: editor " + (editor.active ? "already active" : "closed") + ", shown "
                + editor.getVisibility() + ", host " + (Hook.host != null));
        editor.open();
        Hook.log("editor built in " + (SystemClock.uptimeMillis() - start) + " ms");
        // Again once the panel stands still: measured while it still moved, the editor ended short and left a gap.
        postDelayed(() -> guard(this::fitEditor), EDITOR_SETTLE_MS);
        // Evidence for lists that cannot be scrolled to their end: where the editor and its lists end on screen.
        postDelayed(() -> guard(editor::logFit), 800);
    }

    /** Every notification card's glass drawn again, so a new glass choice or picture behind shows on them. */
    private void redrawNotifications() {
        View stack = noteStack();
        if (stack == null) return;
        if (noteBackground == null) {
            noteBackground = XposedHelpers.findClassIfExists(Hook.SUI + ".statusbar.notification.row.NotificationBackgroundView",
                    getContext().getClassLoader());
        }
        invalidateGlass(stack);
    }

    private Class<?> noteBackground;

    private String notesState() {
        View stack = noteStack();
        if (stack == null) return "notifications not found";
        int rows = stack instanceof ViewGroup ? ((ViewGroup) stack).getChildCount() : 0, shown = 0;
        for (int i = 0; i < rows; i++) if (((ViewGroup) stack).getChildAt(i).getVisibility() == VISIBLE) shown++;
        return String.format(Locale.ROOT, "notifications shown %b, alpha %.2f, at x %.0f, rows %d visible %d, views %d",
                stack.isShown(), seenAlpha(stack), stack.getTranslationX(), rows, shown, countViews(stack));
    }

    /** A view's alpha with its parents', as it is drawn. */
    private static float seenAlpha(View v) {
        float alpha = 1f;
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) alpha *= ((View) p).getAlpha();
        return alpha;
    }

    private View noteStack() {
        int id = getResources().getIdentifier("notification_stack_scroller", "id", "com.android.systemui");
        return id == 0 ? null : getRootView().findViewById(id);
    }

    /**
     * Only the glass: every view of every card invalidated drew all their text and pictures again at each new picture
     * behind the open shade, many times a second, and with hundreds of notifications a day that grew into lag over the
     * day (tester, One UI 8.5).
     */
    private void invalidateGlass(View v) {
        if (v.getVisibility() != VISIBLE) return;
        if (v.getBackground() instanceof Glass || noteBackground != null && noteBackground.isInstance(v)) v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateGlass(g.getChildAt(i));
        }
    }

    /** Whether the phone shows window blur at all now, and Samsung is not blocking its own. */
    boolean windowBlurUsable() {
        android.view.WindowManager wm = getContext().getSystemService(android.view.WindowManager.class);
        if (wm == null || Hook.windowBlurBlocked()) return false;
        if (wm.isCrossWindowBlurEnabled()) return true;
        // One UI 8 can blur the shade window with cross window blur reported off: it then makes no still picture, and
        // taken as no blur at all, nothing behind the glass was ever captured again. A still picture asked for says no.
        boolean own = Hook.oneUi8 && !Hook.stillAsked;
        if (own && !ownBlurLogged) {
            ownBlurLogged = true;
            Hook.log("One UI 8: cross window blur reported off, Samsung's shade blur taken as live until it asks for a still picture");
        }
        return own;
    }

    private boolean ownBlurLogged;

    /** Samsung's live blur ran here: kept, so the next start knows it from the first pull; see Hook.samsungLiveSeen. */
    void rememberSamsungLive() {
        if (Hook.samsungLiveSeen) return;
        Hook.samsungLiveSeen = true;
        guard(() -> prefs().edit().putBoolean("samsungLive", true).apply());
    }

    /** ColorCC's own resources, read from its package: its words in the phone's language. */
    private android.content.res.Resources words;
    private boolean wordsMissing;

    /**
     * One of ColorCC's words, by its name in res/values, in the phone's language where res/values-xx has it and in
     * English where not. It runs inside SystemUI, whose resources are not ColorCC's, so it reads its own package's.
     * shortcut: read in the language the phone had when the panel was made; a language change shows on the next
     * SystemUI start.
     */
    String word(String name, Object... args) {
        try {
            if (words == null) words = getContext().createPackageContext("dev.colorcc", 0).getResources();
            int id = words.getIdentifier(name, "string", "dev.colorcc");
            if (id != 0) return args.length == 0 ? words.getString(id) : words.getString(id, args);
        } catch (Throwable t) {
            if (!wordsMissing) {
                wordsMissing = true;
                Hook.log("words not read, names shown: " + t);
            }
        }
        return name;
    }

    /** Samsung's own media output dialog for an app, or the sound settings where it has none. */
    private void samsungOutput(String pkg) {
        Intent ask = new Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                .setPackage(Hook.SUI).putExtra("package_name", pkg);
        if (pkg != null && !getContext().getPackageManager().queryBroadcastReceivers(ask, 0).isEmpty()) {
            getContext().sendBroadcast(ask);
        } else {
            openSettings(Settings.ACTION_SOUND_SETTINGS);
        }
    }

    private void openSettings(String action) {
        startSettings(new Intent(action));
    }

    /**
     * Through SystemUI's own starter, as a tile's long press: on the lock screen it asks to unlock first, then opens.
     * Without it, settings never open behind the lock screen.
     */
    void startSettings(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        for (Bound b : bound) {
            try {
                XposedHelpers.callMethod(XposedHelpers.getObjectField(b.tile, "mActivityStarter"),
                        "postStartActivityDismissingKeyguard", intent, 0);
                return;
            } catch (Throwable ignored) {
                // Not every tile class has it; the next one may.
            }
        }
        if (keyguard.isKeyguardLocked()) return;
        getContext().startActivity(intent);
        XposedHelpers.callMethod(getContext().getSystemService("statusbar"), "collapsePanels");
    }

    /**
     * The playing app, at what plays: the screen its session names, which the app chose, else the app itself. Through
     * SystemUI's starter, which closes the shade and on the lock screen asks to unlock first.
     */
    private void openMediaApp() {
        MediaController c = controller;
        if (c == null) return;
        android.app.PendingIntent screen = c.getSessionActivity();
        if (screen != null) {
            for (Bound b : bound) {
                try {
                    XposedHelpers.callMethod(XposedHelpers.getObjectField(b.tile, "mActivityStarter"),
                            "postStartActivityDismissingKeyguard", screen);
                    return;
                } catch (Throwable ignored) {
                    // Not every tile class has it; the next one may.
                }
            }
            try {
                screen.send();
                XposedHelpers.callMethod(getContext().getSystemService("statusbar"), "collapsePanels");
                return;
            } catch (Throwable t) {
                Hook.log("playing app's screen not opened: " + t);
            }
        }
        Intent launch = getContext().getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (launch != null) startSettings(launch);
        else Hook.log("playing app not opened: no screen to open");
    }

    private void onBrightness(float slider, boolean finished) {
        // As on HyperOS: while the finger drags it, only the slider stays, over the screen as it really looks. Only
        // once it really moves: a hold, which opens the brightness menu, moves it a little first.
        if (finished) {
            peekFrom = -1f;
            peek.to(0f);
        } else {
            if (peekFrom < 0f) peekFrom = slider;
            if (Math.abs(slider - peekFrom) > 0.02f) peek.to(1f);
        }
        applyBrightness(slider, finished);
    }

    /** The screen's brightness from a slider, the panel's or the brightness menu's. */
    private void applyBrightness(float slider, boolean finished) {
        guard(() -> {
            // Temporary while dragging: the stored setting is written only once, on release.
            String method = finished ? "setBrightness" : "setTemporaryBrightness";
            XposedHelpers.callMethod(display, method, android.view.Display.DEFAULT_DISPLAY, Logic.toLinear(slider, brightMin, brightMax));
        });
    }

    private void onVolume(float value, boolean finished) {
        // Media volume, as ColorOS's slider: a ringtone slider did not change what the user hears.
        setVolume(PANEL_STREAM, value);
    }

    /**
     * Off the main thread, and only the latest value: a drag asks on every finger move, and the audio service can hold
     * the caller for up to a second (a ringtone at zero switches the ringer mode), which froze the whole shade.
     */
    private void setVolume(int stream, float value) {
        if (volumeWanted.put(stream, value) != null) return;
        audioThread.execute(() -> {
            try {
                float wanted = volumeWanted.remove(stream);
                int level = Math.round(wanted * audio.getStreamMaxVolume(stream));
                // Each step once: every call also wakes the system's volume panel and the volume broadcast.
                if (level == audio.getStreamVolume(stream)) return;
                // For the ringtone, zero switches to Vibrate and raising it back to Sound, as the system panel does.
                audio.setStreamVolume(stream, level, stream == AudioManager.STREAM_RING ? AudioManager.FLAG_ALLOW_RINGER_MODES : 0);
            } catch (Throwable t) {
                Hook.log("volume not set: " + t);
            }
        });
    }

    // Going from silent to sound makes the audio service unmute and restore every stream, which held the main
    // thread for about a second. The pill moves at once and the system catches up on its own thread.
    private void onRingerTap(int slot) {
        int mode = slot == RingerGlyph.SOUND ? RINGER_NORMAL : slot == RingerGlyph.VIBRATE ? RINGER_VIBRATE : RINGER_SILENT;
        showSlot(slot, true);
        audioThread.execute(() -> {
            try {
                // Through Samsung's own helper, as its sound mode tile does: the status bar's icons read the ringer from
                // it, and set past it, some phones lost the Wi-Fi icon or the vibrate icon until airplane mode.
                XposedHelpers.callMethod(XposedHelpers.callStaticMethod(XposedHelpers.findClass(
                        Hook.SUI + ".statusbar.phone.SecStatusBarAudioManagerHelper", getContext().getClassLoader()),
                        "getInstance", getContext()), "setRingerModeInternal", mode);
            } catch (Throwable samsung) {
                try {
                    XposedHelpers.callMethod(audio, "setRingerModeInternal", mode);
                } catch (Throwable t) {
                    Hook.log("ringer not set: " + t);
                }
            }
            main.post(() -> guard(this::refreshRing));
        });
    }

    /** Reads off the main thread, and once for a burst: one ringer change sends a broadcast per stream. */
    private void refreshRing() {
        if (ringRefreshQueued) return;
        ringRefreshQueued = true;
        audioThread.execute(() -> {
            try {
                int mode = (int) XposedHelpers.callMethod(audio, "getRingerModeInternal");
                int level = audio.getStreamVolume(PANEL_STREAM);
                int max = audio.getStreamMaxVolume(PANEL_STREAM);
                // The stream the volume menu's slider sets, read as it is now: a pick there reads it again.
                int stream = sheet.menuStream;
                int menuLevel = audio.getStreamVolume(stream);
                int menuMax = audio.getStreamMaxVolume(stream);
                // Each sound the volume menu's buttons pick, muted or at zero: its button shows it crossed out.
                boolean[] muted = new boolean[sheet.STREAMS.length];
                for (int i = 0; i < muted.length; i++) {
                    muted[i] = audio.isStreamMute(sheet.STREAMS[i]) || audio.getStreamVolume(sheet.STREAMS[i]) == 0;
                }
                main.post(() -> {
                    ringRefreshQueued = false;
                    guard(() -> {
                        showRing(mode, level, max, true);
                        sheet.showMuted(muted);
                        sheet.showRing(stream, menuMax == 0 ? 0f : menuLevel / (float) menuMax, mode == RINGER_SILENT, true);
                    });
                });
            } catch (Throwable t) {
                main.post(() -> ringRefreshQueued = false);
                Hook.log("ringer not read: " + t);
            }
        });
    }

    /** The ringer mode for the pill, and the media volume for the slider. */
    private void showRing(int mode, int level, int max, boolean animate) {
        volume.setValue(max == 0 ? 0f : level / (float) max);
        showSlot(Logic.thumb(mode), animate);
    }

    private void showSlot(int slot, boolean animate) {
        if (slot == shownRingerSlot) return;
        shownRingerSlot = slot;
        ringer.select(slot, animate);
    }

    /** Apps whose videos are not music: X's timeline videos took over the media card and player as they autoplayed. */
    private static final Set<String> NOT_MUSIC = new HashSet<>(java.util.Arrays.asList("com.twitter.android"));

    private void syncMedia(List<MediaController> all) {
        List<MediaController> list = new ArrayList<>();
        for (MediaController c : all) {
            if (!NOT_MUSIC.contains(c.getPackageName())) list.add(c);
        }
        MediaController pick = null;
        for (MediaController c : list) {
            PlaybackState s = c.getPlaybackState();
            if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
                pick = c;
                break;
            }
        }
        if (pick == null && !list.isEmpty()) pick = list.get(0);
        boolean same = pick == null ? controller == null
                : controller != null && pick.getSessionToken().equals(controller.getSessionToken());
        if (!same) {
            if (controller != null) controller.unregisterCallback(mediaCallback);
            controller = pick;
            if (pick != null) pick.registerCallback(mediaCallback, main);
        }
        renderMedia();
    }

    private void renderMedia() {
        MediaController c = controller;
        MediaMetadata meta = c == null ? null : c.getMetadata();
        CharSequence title = meta == null ? null : meta.getText(MediaMetadata.METADATA_KEY_TITLE);
        PlaybackState state = c == null ? null : c.getPlaybackState();
        Bitmap art = null;
        if (meta != null) {
            art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        }
        // Metadata updates arrive often, with the same artwork; its colours are read once.
        if (art != tonedArt) {
            tonedArt = art;
            mediaTones = art == null ? null : artTones(art);
        }
        CharSequence artist = meta == null ? null : meta.getText(MediaMetadata.METADATA_KEY_ARTIST);
        boolean isPlaying = state != null && state.getState() == PlaybackState.STATE_PLAYING;
        media.render(title, artist, art, isPlaying, c != null);
        if (player != null) {
            if (c == null) player.close();
            else player.render(title, artist, art, isPlaying);
        }
    }

    /** True when the point, in screen coordinates, is on a control that must keep its drag. */
    boolean isOverControl(float x, float y) {
        if (!interactive) return false;
        for (View v : touchControls) {
            if (v.isShown() && contains(v, x, y)) return true;
        }
        return false;
    }

    /**
     * Null while the stock panel decides. Otherwise whether a swipe up from this point may close the shade: the
     * hidden stock panel's own areas grew with its tile rows and blocked swipes over ColorCC's tiles.
     */
    Boolean collapsibleAt(float x, float y) {
        // Until scrolled to the bottom, a swipe up scrolls instead; beside the cards' pane in landscape it closes.
        return interactive ? !isOverControl(x, y) && (scroller.value() >= scrollMax - 1 || !overCards(x)) : null;
    }

    /**
     * True while ColorCC stands in for the stock tile grid, so that hidden grid's scrolling must not stop a swipe
     * up from closing. shortcut: read once per grid change, so unfolding mid-session keeps the old answer.
     */
    boolean coversNotifications() {
        return open && !dead && page && !twoPane && !slide.running && !Hook.isSliding() && replacesStockGrid();
    }

    int notificationClipTop(View view) {
        if (page || statusRow == null || !statusRow.isShown() || view.getWindowToken() != getWindowToken()) {
            return 0;
        }
        int[] loc = new int[2];
        statusRow.getLocationInWindow(loc);
        return Math.max(0, loc[1] + statusRow.getHeight());
    }

    boolean canStretchNotifications() {
        if (dead || open || locked()) {
            return false;
        }
        return !(Hook.splitEnabled() && page);
    }

    boolean replacesStockGrid() {
        return !dead && (!large() || foldable);
    }

    private static boolean contains(View v, float x, float y) {
        return LandscapeHelper.contains(v, x, y);
    }

    void reloadOptions() {
        guard(() -> {
            android.content.SharedPreferences p = prefs();
            int look = p.getInt("look", p.getBoolean("blur_only", false) ? Glass.FROSTED : Glass.LIQUID);
            Glass.look = Math.max(Glass.LIQUID, Math.min(Glass.PLAIN, look));
            int nextIconMode = Math.max(ICONS_COLOROS, Math.min(ICONS_CUSTOM, p.getInt("iconColours",
                    p.getBoolean("systemIcons", false) ? ICONS_SYSTEM : ICONS_COLOROS)));
            int nextCustomColour = p.getInt("customColour", ACTIVE_BLUE) | 0xFF000000;
            boolean nextTileNames = p.getBoolean("tileNames", true);
            if (nextIconMode != iconMode || nextCustomColour != customColour || nextTileNames != tileNames) {
                iconMode = nextIconMode;
                customColour = nextCustomColour;
                tileNames = nextTileNames;
                volume.setIconColor(theme(ACTIVE_BLUE));
                currentTiles = new ArrayList<>();
            }
            Glass.plainColour = Math.max(Glass.PLAIN_AUTO, Math.min(Glass.PLAIN_BLACK, p.getInt("plainColour", Glass.PLAIN_AUTO)));
            PageSwipe.moveRows = p.getBoolean("notifSwipe", false);
            float[][] tunes = Logic.tunes(p.getString("glassTune", null), 3, Glass.TUNES);
            if (p.contains("glassTune")) {
                for (int l = 0; l < 3; l++) {
                    for (int t = 0; t < Glass.TUNES; t++) {
                        Glass.tune[l][t] = Math.max(Glass.TUNE_RANGE[t][0], Math.min(Glass.TUNE_RANGE[t][1], tunes[l][t]));
                    }
                }
            }
            Slider.jelly = Math.max(0f, Math.min(Slider.JELLY_MAX, p.getFloat("jelly", 1f)));
            Hook.notifGlass = p.getBoolean("notifGlass", false);
            Hook.footerGlass = p.getBoolean("footerGlass", false);
            int nextBlur = Math.max(0, Math.min(BLUR_CUSTOM, p.getInt("blur", p.getBoolean("light_blur", false) ? 0 : 1)));
            float nextBlurCustom = Math.max(0f, Math.min(BLUR_CUSTOM_MAX, p.getFloat("blurCustom", 1f)));
            boolean blurChanged = nextBlur != blur || nextBlurCustom != blurCustom;
            blur = nextBlur;
            blurCustom = nextBlurCustom;
            GlassEffects.sync(p);
            LandscapeHelper.syncOrientationProfile(this);
            if (blurChanged) reblur();
            Hook.glazeFooter();
            redraw(this);
            redrawNotifications();
            if (currentTiles.isEmpty() && syncTiles() && open) setTilesListening();
        });
    }

    // ---- helpers ----

    // Read every frame, so the flow objects and their getter are looked up once, not by name each time.
    private Object flowValue(Object owner, String field) {
        Map<String, Object> mine = flows.get(owner);
        if (mine == null) {
            // A new adapter or scene, as after the panel is made again: the old ones' flows go.
            if (flows.size() > 4) flows.clear();
            mine = new HashMap<>();
            flows.put(owner, mine);
        }
        Object flow = mine.get(field);
        if (flow == null) {
            try {
                flow = XposedHelpers.getObjectField(owner, field);
            } catch (NoSuchFieldError e) {
                flow = NO_FLOW;
                Hook.log("no " + field + " in " + owner.getClass().getSimpleName() + " on this One UI, read as none");
            }
            if (flow == null) return null;
            mine.put(field, flow);
        }
        if (flow == NO_FLOW) return null;
        try {
            Method get = flowGetters.get(flow.getClass());
            if (get == null) {
                get = flow.getClass().getMethod("getValue");
                get.setAccessible(true);
                flowGetters.put(flow.getClass(), get);
            }
            return get.invoke(flow);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private float flowNumber(Object owner, String field) {
        Object value = flowValue(owner, field);
        return value instanceof Number ? ((Number) value).floatValue() : 0f;
    }

    private boolean flowTrue(Object owner, String field) {
        return Boolean.TRUE.equals(flowValue(owner, field));
    }

    /** One failed action (a tile, a media call) only logs. It must not take down the panel. */
    private void guard(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            Hook.log("action failed: " + t);
        }
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private static LinearLayout horizontal(Context ctx) {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setClipChildren(false);
        return l;
    }

    private static FrameLayout host(Context ctx, View child) {
        FrameLayout f = new FrameLayout(ctx);
        f.setClipChildren(false);
        f.addView(child, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    // Tiles report the same state many times as they start listening, right during the pull.
    private static void setTextIfChanged(TextView view, CharSequence text) {
        CharSequence value = text == null ? "" : text;
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    /** Scrolls the cards and tiles, which the glass follows, as its rims show what lies behind each spot. */
    private void scrollCards(float value) {
        int y = Math.round(Math.max(0f, Math.min(scrollMax, value)));
        if (column.getScrollY() == y) return;
        column.scrollTo(0, y);
        swapStatusRow();
        if (Glass.bending()) reglaze(column);
    }

    private TextView label(Context ctx, float sp, int color, int lines) {
        TextView t = new FitText(ctx);
        // Scales with the panel, and still follows the font size setting.
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * density * getResources().getConfiguration().fontScale);
        t.setTextColor(color);
        t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /**
     * Text that shrinks a little before it breaks a word or runs into its edge, so long names in any language keep
     * their margins. One line must fit whole; more lines wrap between words, so only the longest word must fit.
     */
    private static final class FitText extends TextView {
        /** The smallest it shrinks to, as a share of its size, before the end is cut off instead. */
        private static final float SMALLEST = 0.78f;
        private final Paint probe = new Paint();
        private float largest;

        FitText(Context ctx) {
            super(ctx);
        }

        @Override public void setTextSize(int unit, float size) {
            super.setTextSize(unit, size);
            largest = getTextSize();
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int room = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
            if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED && room > 0 && largest > 0f) {
                probe.set(getPaint());
                probe.setTextSize(largest);
                String text = getText().toString();
                float need = 0f;
                for (String word : getMaxLines() == 1 ? new String[] {text} : text.split("\\s+")) {
                    need = Math.max(need, probe.measureText(word));
                }
                float size = need <= room ? largest : Math.max(largest * SMALLEST, largest * room / need);
                // Only on a change: setting the size asks for a layout, which then finds it the same.
                if (size != getTextSize()) super.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    // ---- components ----

    /**
     * Draws a drawable scaled so its glyph fills the view as a cropped still mask does, and tinted as one, so a tile's
     * own animation lines up with its still picture; what moves past the glyph still shows. It passes the frames on.
     */
    private static final class Cropped extends Drawable implements Drawable.Callback {
        private final Drawable inner;
        private final int[] box;
        private final int size;
        private int tint = Color.WHITE;

        Cropped(Drawable inner, int[] box, int size) {
            this.inner = inner;
            this.box = box;
            this.size = size;
            inner.setBounds(0, 0, size, size);
            inner.setCallback(this);
        }

        @Override public int getIntrinsicWidth() { return box[2] - box[0]; }
        @Override public int getIntrinsicHeight() { return box[3] - box[1]; }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float sx = b.width() / (float) getIntrinsicWidth(), sy = b.height() / (float) getIntrinsicHeight();
            // Over the whole drawing, not only the glyph's box: what the animation moves past the box stays seen.
            float left = b.left - box[0] * sx, top = b.top - box[1] * sy;
            int layer = c.saveLayer(left, top, left + size * sx, top + size * sy, null);
            int save = c.save();
            c.translate(b.left, b.top);
            c.scale(sx, sy);
            c.translate(-box[0], -box[1]);
            inner.draw(c);
            c.restoreToCount(save);
            // Every drawn pixel in the one colour, as the still mask takes its tint. A colour filter on the frames
            // did nothing for Samsung's Wi-Fi, whose icons ignore tints, so its animation played white on white.
            c.drawColor(tint, android.graphics.PorterDuff.Mode.SRC_IN);
            c.restoreToCount(layer);
        }

        @Override public void setTintList(ColorStateList list) {
            tint = list == null ? Color.WHITE : list.getDefaultColor();
            invalidateSelf();
        }

        @Override public void setAlpha(int alpha) { inner.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { inner.setColorFilter(filter); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        @Override public void invalidateDrawable(Drawable who) { invalidateSelf(); }
        @Override public void scheduleDrawable(Drawable who, Runnable what, long when) { scheduleSelf(what, when); }
        @Override public void unscheduleDrawable(Drawable who, Runnable what) { unscheduleSelf(what); }
    }

    private final class Disc extends FrameLayout {
        final Glass glass;
        final ImageView icon;
        final Motion.Value level;
        private final int iconSize;
        private Object lastIcon;
        private int lastTint;
        /** What the icon does when its tile turns on, from {@link Logic#effect}. */
        int effect = Logic.FX_POP;
        /** The glyph's colour when on, from {@link Logic#accent}. */
        int accent = theme(ACTIVE_BLUE);
        private int shownState = -1;
        /** An icon that arrived while the panel was opening, still to be drawn. */
        private Object lateIcon;

        Disc(Context ctx, int iconSize) {
            super(ctx);
            this.iconSize = iconSize;
            glass = new Glass(-1, GLASS_IDLE, GLASS_DISC_ON, 0.5f, 0.5f);
            setBackground(glass);
            setClickable(true);
            // A tile's own animation can reach past the glyph's box, as waves spreading; cut there it looked boxed in.
            setClipChildren(false);
            icon = new ImageView(ctx);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(icon, new LayoutParams(iconSize, iconSize, Gravity.CENTER));
            level = motion.value(Logic.Spring.FLOOD, (v, velocity) -> {
                glass.setLevel(v);
                tint(v);
            });
        }

        /** A colour for the glyph when on, as the editor's preview shows a picked one. */
        void accent(int colour) {
            accent = colour;
            lastTint = 0;
            tint(level.value());
        }

        /** Animation and colour for the tile with this spec. */
        void style(String spec) {
            effect = Logic.effect(spec);
            // The system's own accent or the picked colour for every tile when chosen, as One UI's themed icons; else
            // ColorOS's per tile.
            accent = iconMode == ICONS_COLOROS ? Logic.accent(spec, ACTIVE_BLUE) : theme(ACTIVE_BLUE);
            lastTint = 0;
            tint(level.value());
        }

        /** The second half of the airplane's flight, kept so a quick second toggle can call it off. */
        private final Runnable land = this::land;

        private void land() {
            from(View.TRANSLATION_X, Logic.Spring.BOUNCY, -iconSize, 0f);
            from(View.TRANSLATION_Y, Logic.Spring.BOUNCY, iconSize, 0f);
            spring(icon, View.ALPHA, Logic.Spring.SNAPPY).to(1f);
        }

        /**
         * The glyph's own animation as its tile turns on or off: ColorOS plays one both ways. All springs, so a quick
         * second toggle carries on from wherever the glyph is, and every one settles by itself.
         */
        private void play(boolean on) {
            removeCallbacks(land);
            icon.setPivotX(icon.getWidth() / 2f);
            icon.setPivotY(icon.getHeight() / 2f);
            float d = iconSize;
            switch (effect) {
                case Logic.FX_SPIN:
                    // As ColorOS's auto rotate: the phone swings round past upright turning on, and wobbles turning off.
                    if (on) from(View.ROTATION, Logic.Spring.WOBBLE, -90f, 0f);
                    else push(View.ROTATION, Logic.Spring.WOBBLE, 700f);
                    break;
                case Logic.FX_TURN:
                    from(View.ROTATION, Logic.Spring.BOUNCY, on ? -360f : 360f, 0f);
                    break;
                case Logic.FX_GROW:
                    // Wi-Fi's waves grow up out of their point.
                    icon.setPivotY(icon.getHeight());
                    from(View.SCALE_X, Logic.Spring.BOUNCY, 0.4f, 1f);
                    from(View.SCALE_Y, Logic.Spring.BOUNCY, 0.4f, 1f);
                    break;
                case Logic.FX_FLIP:
                    from(View.ROTATION_Y, Logic.Spring.BOUNCY, on ? -360f : 360f, 0f);
                    break;
                case Logic.FX_BOB:
                    push(View.TRANSLATION_Y, Logic.Spring.WOBBLE, -5f * d);
                    break;
                case Logic.FX_FILL:
                    // Fills from the left, as a battery charges.
                    icon.setPivotX(0f);
                    from(View.SCALE_X, Logic.Spring.BOUNCY, 0.3f, 1f);
                    break;
                case Logic.FX_SHUTTER:
                    push(View.SCALE_X, Logic.Spring.BOUNCY, -11f);
                    push(View.SCALE_Y, Logic.Spring.BOUNCY, -11f);
                    break;
                case Logic.FX_SHAKE:
                    push(View.TRANSLATION_X, Logic.Spring.JITTER, 4.5f * d);
                    break;
                case Logic.FX_PULSE:
                    push(View.SCALE_X, Logic.Spring.BOUNCY, 10f);
                    push(View.SCALE_Y, Logic.Spring.BOUNCY, 10f);
                    break;
                case Logic.FX_JUMP:
                    push(View.TRANSLATION_Y, Logic.Spring.BOUNCY, -12f * d);
                    break;
                case Logic.FX_FLY:
                    // Off to the top right, then back in from the bottom left.
                    spring(icon, View.TRANSLATION_X, Logic.Spring.SNAPPY).to(d);
                    spring(icon, View.TRANSLATION_Y, Logic.Spring.SNAPPY).to(-d);
                    spring(icon, View.ALPHA, Logic.Spring.SNAPPY).to(0f);
                    postDelayed(land, 150);
                    break;
                case Logic.FX_DROP:
                    // A pin dropped onto the map, bouncing to rest.
                    from(View.TRANSLATION_Y, Logic.Spring.WOBBLE, -0.45f * d, 0f);
                    break;
                case Logic.FX_SWING:
                    push(View.ROTATION, Logic.Spring.SWING, 675f);
                    break;
                case Logic.FX_FLICKER:
                    // A torch catching as it switches: its own icon already draws the light.
                    from(View.ALPHA, Logic.Spring.WOBBLE, 0.25f, 1f);
                    break;
                default:
                    from(View.SCALE_X, Logic.Spring.BOUNCY, 0.6f, 1f);
                    from(View.SCALE_Y, Logic.Spring.BOUNCY, 0.6f, 1f);
                    break;
            }
        }

        /** Puts the still picture back once the tile's own animation has played. */
        private Runnable settleIcon;
        /** Whether the last toggle played the tile's own animation, so nothing else moves on top of it. */
        boolean ownAnimation;
        /** The still picture shown between animations, and one that arrived mid-animation, shown once it ends. */
        private Drawable stillShown;
        private Object[] pendingStill;

        /**
         * Plays the tile's own icon animation, as Samsung's panel does on a toggle: cut to its glyph as the still
         * picture is, so it fills the icon box the same, in the glyph's colour, then the still picture again. False
         * when the icon has no animation.
         */
        private boolean animateIcon(Object source) {
            return false;
        }

        /** Leaves an animated drawable on its last frame, the state it animates to, for a still picture drawn from it. */
        private void toLastFrame(Drawable d) {
            if (d instanceof android.graphics.drawable.AnimationDrawable) {
                // Frame by frame: stop leaves the first frame up, which is the previous state.
                android.graphics.drawable.AnimationDrawable frames = (android.graphics.drawable.AnimationDrawable) d;
                frames.selectDrawable(frames.getNumberOfFrames() - 1);
            } else if (d instanceof android.graphics.drawable.Animatable) {
                // Samsung's Lottie icons, such as rotation's "auto to portrait", are put straight on their end: start
                // then stop left their first frame, so Portrait showed the auto rotate picture and the other way round.
                try {
                    XposedHelpers.callMethod(d, "setProgress", 1f);
                    return;
                } catch (Throwable ignored) {
                    // Not a Lottie animation: the ways below.
                }
                // An animated vector moves on the render thread, which a picture drawn here never sees, so stopping
                // it left the first frame: Portrait showed the auto rotate icon and the other way round. Moved to
                // this thread, stopping it leaves the last frame.
                try {
                    XposedHelpers.callMethod(d, "forceAnimationOnUI");
                } catch (Throwable ignored) {
                    // Not an animated vector: it has nothing to move.
                }
                ((android.graphics.drawable.Animatable) d).start();
                ((android.graphics.drawable.Animatable) d).stop();
            }
        }

        /** Where a drawable's glyph lies when drawn at this size, as {left, top, right, bottom}, or null if empty. */
        private int[] glyphBox(Drawable d, int size) {
            Bitmap full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(full));
            Bitmap mask = full.extractAlpha();
            full.recycle();
            byte[] alpha = new byte[mask.getRowBytes() * mask.getHeight()];
            mask.copyPixelsToBuffer(ByteBuffer.wrap(alpha));
            int[] box = Logic.alphaBounds(alpha, mask.getRowBytes(), mask.getWidth(), mask.getHeight());
            mask.recycle();
            return box;
        }

        /** Sets the glyph's property to a start, then lets it spring to where it rests. */
        private void from(android.util.Property<View, Float> p, float[] params, float start, float rest) {
            Motion.Value s = spring(icon, p, params);
            s.snap(start);
            s.to(rest);
        }

        /** Pushes the glyph's property off its rest, and the spring brings it back. */
        private void push(android.util.Property<View, Float> p, float[] params, float speed) {
            spring(icon, p, params).kick(speed);
        }

        private void tint(float on) {
            // The white flood starts in the middle, under the glyph: the glyph takes its colour as soon as the flood
            // reaches it, and keeps it until the flood has drained from under it, so it is never white on white.
            int color = (int) argb.evaluate(Logic.clamp(on / ICON_COVERED), Color.WHITE, accent);
            if (color == lastTint) return;
            lastTint = color;
            icon.setImageTintList(ColorStateList.valueOf(color));
        }

        // Some Samsung tile icons, such as Wi-Fi, ignore setTint and stayed white on the white disc, so
        // this works from an alpha mask, which takes any tint. Samsung also draws its glyphs small inside
        // a lot of empty padding, so the mask is cropped to the glyph, which then fills the icon box.
        private Bitmap maskOf(Drawable d) {
            iconBuilds++;
            try {
                int size = iconSize * 2;
                Bitmap full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                d.setBounds(0, 0, size, size);
                d.draw(new Canvas(full));
                Bitmap mask = full.extractAlpha();
                full.recycle();
                byte[] alpha = new byte[mask.getRowBytes() * mask.getHeight()];
                mask.copyPixelsToBuffer(ByteBuffer.wrap(alpha));
                int[] box = Logic.alphaBounds(alpha, mask.getRowBytes(), mask.getWidth(), mask.getHeight());
                if (box != null) mask = Bitmap.createBitmap(mask, box[0], box[1], box[2] - box[0], box[3] - box[1]);
                return mask;
            } catch (Throwable t) {
                Hook.log("icon mask failed: " + t);
                return null;
            }
        }

        /** Floods the glass with the "on" colour when animated. The first bind snaps, unseen. */
        void render(Object state, boolean animate) {
            int s = stateOf(state);
            Object current = iconOf(state);
            // Samsung builds a new icon object on most refreshes, so every opening rebuilt about 17 icons. The same
            // resource gives the same picture, so the image is compared by what it is made from.
            Object made = current == null ? null : iconSource(current);
            // Sound to Vibrate leaves the sound mode tile on: only its picture changes, and that change plays too.
            boolean swapped = interactive && shownState != -1 && effect == Logic.FX_SHAKE && current != null
                    && lastIcon != null && !made.equals(lastIcon);
            if (current != null && !made.equals(lastIcon)) {
                // Tiles catch up as they start listening, right in the opening, and building their icons there cost
                // frames: about 18 each pull. The picture is nearly always the same, so it waits until all is still.
                if (!animate && lastIcon != null && settleWorkPending) {
                    if (lateIcon == null) lateIcons.add(this);
                    lateIcon = current;
                } else {
                    lateIcon = null;
                    showIcon(current, made);
                }
            }
            float on = s == STATE_ACTIVE ? 1f : 0f;
            if (animate) level.to(on);
            else level.snap(on);
            tint(level.value());
            ownAnimation = false;
            if (swapped || animate && shownState != -1 && (s == STATE_ACTIVE) != (shownState == STATE_ACTIVE)) {
                // The tile's own drawn animation where Samsung gives it one, as its stock panel plays; else the glyph moves.
                ownAnimation = current != null && animateIcon(current);
                if (!ownAnimation) play(s == STATE_ACTIVE);
            }
            shownState = s;
            // Not its alpha: a tile put among the cards is a disc of its own, whose fade in that is, and each report
            // as tiles start listening mid-pull showed it whole before the cards around it.
            setTransitionAlpha(s == STATE_UNAVAILABLE ? 0.45f : 1f);
        }

        void showLateIcon() {
            if (lateIcon == null) return;
            Object late = lateIcon;
            lateIcon = null;
            guard(() -> showIcon(late, iconSource(late)));
        }

        private void showIcon(Object current, Object made) {
            lastIcon = made;
            if (settleIcon != null) {
                pendingStill = new Object[] {current, made};
                return;
            }
            Drawable d = stillDrawable(current);
            if (d == null) d = (Drawable) XposedHelpers.callMethod(current, "getDrawable", getContext());
            // Samsung can hand back a new icon object on every refresh, so masks are reused by drawable, before
            // mutate gives it a state of its own. Building one draws and scans a bitmap on the main thread.
            // Not animated or state-switching ones: the sound mode icon is one drawable whose picture follows the
            // mode, and caching it showed the same picture for every mode.
            Drawable.ConstantState key = d == null || d instanceof android.graphics.drawable.Animatable
                    || d instanceof android.graphics.drawable.DrawableContainer ? null : d.getConstantState();
            Bitmap cached = key == null ? null : masks.get(key);
            if (cached != null) {
                icon.setImageDrawable(new BitmapDrawable(getResources(), cached));
                stillShown = icon.getDrawable();
            } else if (d != null) {
                d = d.mutate();
                // Some icons, like the sound mode one, animate from the previous state, and their first frame
                // showed that state: Sound drew Vibrate. The last frame is the state it shows, as stock does.
                toLastFrame(d);
                Bitmap mask = maskOf(d);
                if (mask != null && key != null) masks.put(key, mask);
                icon.setImageDrawable(mask != null ? new BitmapDrawable(getResources(), mask) : d);
                stillShown = icon.getDrawable();
            }
        }
    }

    private final class Card extends LinearLayout {
        final Glass glass;
        final Disc disc;
        final TextView title;
        final TextView sub;
        private final LinearLayout texts;
        private Body body;
        private int lastState = -1;

        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            WideTileTextPopup.recordTouch(this, e);
            return super.dispatchTouchEvent(e);
        }

        Card(Context ctx) {
            super(ctx);
            // Full pills, as on ColorOS. Its glass stays as it is when the tile turns on: only the disc lights up.
            glass = new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.18f, 0.5f);
            setBackground(glass);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            // More room at the round end than beside the icon, so text never runs into the curve, as on ColorOS.
            setPadding(dp(10), 0, dp(15), 0);
            setClickable(true);
            // 5% up from 22, as the tiles' (user).
            disc = new Disc(ctx, dp(23.1f));
            disc.setClickable(false);
            addView(disc, new LayoutParams(dp(42), dp(42)));
            texts = new LinearLayout(ctx);
            texts.setOrientation(VERTICAL);
            // ColorOS's card text is small for its card: two lines of name and a status fit, in any language.
            title = label(ctx, 12.5f, Color.WHITE, 2);
            sub = label(ctx, 10.5f, 0xB3FFFFFF, 1);
            // Font padding sits mostly above the text, which pushed the labels above the icon's centre.
            title.setIncludeFontPadding(false);
            sub.setIncludeFontPadding(false);
            sub.setVisibility(GONE);
            texts.addView(title);
            texts.addView(sub);
            LayoutParams p = new LayoutParams(0, -2, 1f);
            p.leftMargin = dp(9);
            addView(texts, p);
        }

        /**
         * Its size in cells. One cell wide is only the disc, filling the cell like a tile, as iOS shrinks a control to
         * its icon. Two rows high puts the name under the disc, as ColorOS's large cards, in a rounded square.
         */
        void shape(int wide, int tall) {
            boolean compact = wide == 1, big = !compact && tall > 1;
            texts.setVisibility(compact ? GONE : VISIBLE);
            setBackground(compact ? null : glass);
            setOrientation(big ? VERTICAL : HORIZONTAL);
            setGravity(big ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER_VERTICAL);
            setPadding(compact ? 0 : dp(big ? 16 : 10), 0, compact ? 0 : dp(big ? 16 : 15), 0);
            int size = compact ? LayoutParams.MATCH_PARENT : dp(42);
            disc.setLayoutParams(new LayoutParams(size, size));
            LayoutParams p = big ? new LayoutParams(-1, -2) : new LayoutParams(0, -2, 1f);
            if (big) p.topMargin = dp(10);
            else p.leftMargin = dp(9);
            texts.setLayoutParams(p);
        }

        void bind(Object tile) {
            setVisibility(VISIBLE);
            wireTile(this, tile);
            guard(() -> disc.style((String) XposedHelpers.callMethod(tile, "getTileSpec")));
            lastState = -1;
            bindTile(tile, state -> {
                int s = stateOf(state);
                boolean changed = lastState != -1 && lastState != s;
                lastState = s;
                setTextIfChanged(title, text(state, "label"));
                setTextIfChanged(sub, text(state, "secondaryLabel"));
                // An empty second line still took its height, so a title alone sat above the centre.
                sub.setVisibility(TextUtils.isEmpty(sub.getText()) ? GONE : VISIBLE);
                // Tiles catch up when they start listening during a pull, and that must not look like a toggle.
                boolean toggled = changed && interactive;
                disc.render(state, toggled);
                if (toggled) {
                    if (body == null) body = bodyOf(this);
                    // A glyph playing its own animation needs no bounce of the whole card on top.
                    if (body != null && !disc.ownAnimation) body.press.kick(TOGGLE_KICK);
                }
                setContentDescription(text(state, "label"));
                setStateDescription(word(s == STATE_ACTIVE ? "on" : "off"));
            });
        }
    }

    private Body bodyOf(View view) {
        for (Body b : staticBodies) {
            if (b.view == view) return b;
        }
        return null;
    }

    private final class RingerPill extends FrameLayout {
        private static final int SLOTS = 3;
        private final View thumb;
        private final RingerGlyph[] cells = new RingerGlyph[SLOTS];
        // All red, as ColorOS: sound, vibrate and silent alike.
        private final int[] activeColors = {ACTIVE_RED, ACTIVE_RED, ACTIVE_RED};
        private final Motion.Value position;
        /** Distance between two slot centres. */
        private float step;

        RingerPill(Context ctx) {
            super(ctx);
            setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f));
            thumb = new View(ctx);
            thumb.setBackground(new Glass(-1, GLASS_DISC_ON, GLASS_DISC_ON, 0.5f, 0.5f));
            addView(thumb);
            String[] names = {word("sound"), word("vibrate"), word("silent")};
            for (int i = 0; i < SLOTS; i++) {
                final int slot = i;
                RingerGlyph cell = new RingerGlyph(ctx, motion, i, dp(21));
                cell.setContentDescription(names[i]);
                cell.setOnClickListener(v -> guard(() -> onRingerTap(slot)));
                cells[i] = cell;
                // Placed by hand in onLayout, on the same centres as the thumb.
                addView(cell, new LayoutParams(0, 0));
            }
            position = motion.value(Logic.Spring.BOUNCY, (v, velocity) -> render(v, velocity));
            render(0f, 0f);
        }

        // The thumb stretches along its travel and thins out with speed, like a drop of liquid.
        private void render(float pos, float velocity) {
            float speed = Math.min(Math.abs(velocity) / 12f, 1f);
            thumb.setScaleX(1f + speed * 0.5f);
            thumb.setScaleY(1f - speed * 0.22f);
            thumb.setTranslationX(pos * step);
            for (int i = 0; i < SLOTS; i++) {
                float near = Logic.clamp(1f - Math.abs(pos - i));
                cells[i].setColor((int) argb.evaluate(near, RINGER_IDLE, activeColors[i]));
                cells[i].setSelected(near >= 0.5f);
            }
        }

        void select(int slot, boolean animate) {
            if (animate) {
                position.to(slot);
                cells[slot].play();
            } else {
                position.snap(slot);
            }
        }

        private float downX;
        private boolean sliding;
        private int under = -1;

        /** Where a finger at x puts the thumb, 0 sound to 2 silent, between the end positions. */
        private float slotAt(float x) {
            float half = thumb.getWidth() / 2f;
            return step <= 0f ? 0f : Math.max(0f, Math.min(SLOTS - 1, (x - dp(RINGER_INSET) - half) / step));
        }

        // A tap on a mode picks it, and so does sliding the thumb along: past the touch slop the pill takes the
        // drag from the glyph under the finger.
        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                sliding = false;
                // Not the shade's: sideways it changed the page, down it pulled.
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (action == MotionEvent.ACTION_MOVE && !sliding && Math.abs(e.getX() - downX) > touchSlop) {
                sliding = true;
                under = shownRingerSlot;
            }
            return sliding;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                return true;
            }
            if (!sliding) {
                if (action != MotionEvent.ACTION_MOVE || Math.abs(e.getX() - downX) <= touchSlop) return true;
                sliding = true;
                under = shownRingerSlot;
            }
            float at = slotAt(e.getX());
            if (action == MotionEvent.ACTION_MOVE) {
                // The thumb follows on its spring, so it stretches with the finger's speed like a drop.
                position.to(at);
                int near = Math.round(at);
                if (near != under) {
                    under = near;
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                sliding = false;
                int slot = Math.round(at);
                // Let go on a new mode, it is set as a tap sets it; on the same one, the thumb goes back home.
                if (slot != shownRingerSlot) guard(() -> onRingerTap(slot));
                else position.to(slot);
            }
            return true;
        }

        // Symmetric, as on ColorOS: the thumb sits the same distance from the top, bottom and end of the pill,
        // the end icons are centred where it rests at each end, and the middle one halfway between.
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            int w = r - l, h = b - t;
            int inset = dp(RINGER_INSET);
            int size = Math.max(0, h - 2 * inset);
            step = Math.max(0, w - 2 * inset - size) / (float) (SLOTS - 1);
            thumb.layout(inset, inset, inset + size, inset + size);
            for (int i = 0; i < SLOTS; i++) {
                float center = inset + size / 2f + i * step;
                int half = Math.round(Math.max(size, step) / 2f);
                cells[i].layout(Math.max(0, Math.round(center) - half), 0, Math.min(w, Math.round(center) + half), h);
            }
            render(position.value(), 0f);
        }
    }

    private final class MediaCard extends LinearLayout {
        private final ImageView art;
        private final TextView title;
        private final TextView artist;
        private final ImageView prev;
        private final ImageView play;
        private final ImageView next;
        private final Drawable playIcon = Icons.of(Icons.PLAY);
        private final Drawable pauseIcon = Icons.of(Icons.PAUSE);
        private final Drawable noteIcon = Icons.of(Icons.MUSIC);
        private final Motion.Value playPop;
        private final ArtTint tint = new ArtTint(dp(MEDIA_RADIUS));
        private boolean playing;
        private CharSequence shownTitle;

        MediaCard(Context ctx) {
            super(ctx);
            setOrientation(VERTICAL);
            Glass glass = new Glass(dp(MEDIA_RADIUS), GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f);
            // The artwork's colours sit under the glass, as on ColorOS, so the edge and its light stay on top.
            glass.setUnderlay(tint);
            setBackground(glass);
            // A tap on the card itself, outside its buttons, opens the larger player.
            setOnClickListener(v -> guard(() -> player.open()));
            setPadding(dp(14), dp(14), dp(14), dp(6));
            art = new ImageView(ctx);
            // No box of its own behind the note or the artwork: a second pane inside the card's glass looked muddy.
            art.setClipToOutline(true);
            art.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(10));
                }
            });
            ImageView output = new ImageView(ctx);
            output.setImageDrawable(Icons.of(Icons.OUTPUT));
            output.setScaleType(ImageView.ScaleType.FIT_CENTER);
            output.setPadding(dp(3), dp(3), dp(3), dp(3));
            output.setContentDescription(word("sound_output"));
            output.setOnClickListener(v -> guard(() -> sheet.openOutput(v, controller == null ? null : controller.getPackageName())));
            squish(output);
            LinearLayout top = horizontal(ctx);
            top.addView(art, new LinearLayout.LayoutParams(dp(42), dp(42)));
            top.addView(new Space(ctx), new LinearLayout.LayoutParams(0, 0, 1f));
            top.addView(output, new LinearLayout.LayoutParams(dp(28), dp(28)));
            addView(top, new LayoutParams(-1, dp(42)));
            addView(new Space(ctx), new LayoutParams(0, 0, 1f));
            title = label(ctx, 13, Color.WHITE, 1);
            artist = label(ctx, 10, 0xCCFFFFFF, 1);
            addView(title, new LayoutParams(-1, -2));
            addView(artist, new LayoutParams(-1, -2));

            LinearLayout controls = horizontal(ctx);
            prev = control(ctx, Icons.of(Icons.PREV), word("previous"));
            play = control(ctx, playIcon, word("play"));
            next = control(ctx, Icons.of(Icons.NEXT), word("next"));
            controls.addView(prev, new LinearLayout.LayoutParams(0, dp(36), 1f));
            controls.addView(play, new LinearLayout.LayoutParams(0, dp(36), 1f));
            controls.addView(next, new LinearLayout.LayoutParams(0, dp(36), 1f));
            addView(controls, new LayoutParams(-1, dp(36)));

            playPop = motion.value(Logic.Spring.BOUNCY, (v, velocity) -> {
                play.setScaleX(1f - 0.25f * v);
                play.setScaleY(1f - 0.25f * v);
            });
            prev.setOnClickListener(v -> {
                skipped(-1);
                transport(t -> t.skipToPrevious());
            });
            next.setOnClickListener(v -> {
                skipped(1);
                transport(t -> t.skipToNext());
            });
            play.setOnClickListener(v -> transport(t -> {
                if (playing) t.pause();
                else t.play();
            }));
        }

        private ImageView control(Context ctx, Drawable icon, String name) {
            ImageView v = new ImageView(ctx);
            v.setImageDrawable(icon);
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            v.setPadding(dp(8), dp(8), dp(8), dp(8));
            v.setContentDescription(name);
            // Play has its own pop as the music starts or stops, so it is not squished as well.
            if (icon != playIcon) squish(v);
            return v;
        }

        private void transport(Consumer<MediaController.TransportControls> action) {
            guard(() -> {
                if (controller != null) action.accept(controller.getTransportControls());
            });
        }

        void render(CharSequence titleText, CharSequence artistText, Bitmap bitmap, boolean isPlaying, boolean hasSession) {
            if (isPlaying != playing) playPop.kick(9f);
            playing = isPlaying;
            CharSequence shown = TextUtils.isEmpty(titleText) ? word("not_playing") : titleText;
            boolean newTrack = !TextUtils.equals(shown, shownTitle);
            shownTitle = shown;
            title.setText(shown);
            title.setTextColor(TextUtils.isEmpty(titleText) ? 0x99FFFFFF : Color.WHITE);
            artist.setText(artistText);
            artist.setVisibility(TextUtils.isEmpty(artistText) ? GONE : VISIBLE);
            if (bitmap == null) {
                art.setScaleType(ImageView.ScaleType.FIT_CENTER);
                art.setPadding(dp(10), dp(10), dp(10), dp(10));
                art.setImageDrawable(noteIcon);
                art.setImageTintList(ColorStateList.valueOf(0x99FFFFFF));
            } else {
                art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.setPadding(0, 0, 0, 0);
                art.setImageTintList(null);
                art.setImageBitmap(bitmap);
            }
            tint.show(mediaTones);
            if (newTrack && isShown()) {
                slideIn(title, artist);
                swellIn(art);
            }
            play.setImageDrawable(isPlaying ? pauseIcon : playIcon);
            play.setContentDescription(word(isPlaying ? "pause" : "play"));
            for (View v : new View[] {prev, play, next}) {
                v.setEnabled(hasSession);
                v.setAlpha(hasSession ? 1f : 0.4f);
            }
        }
    }

    /** The artwork's two colours rising from the bottom of the card, faded in and between tracks. */
    private final class ArtTint extends Drawable {
        private final float corner;
        /** The large player's: the same light tint all over, see draw. */
        private final boolean even;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private int[] from = {0, 0};
        private int[] to = {0, 0};
        private float mix = 1f;
        // No bounce: a colour that overshot would flash past the new one.
        private final Motion.Value fade = motion.value(Logic.Spring.FLOOD, (v, velocity) -> {
            mix = Logic.clamp(v);
            invalidateSelf();
        });

        ArtTint(float corner) {
            this(corner, false);
        }

        ArtTint(float corner, boolean even) {
            this.corner = corner;
            this.even = even;
        }

        void show(int[] tones) {
            int[] next = tones == null ? new int[] {0, 0}
                    : new int[] {MEDIA_TINT_ALPHA << 24 | tones[0] & 0xFFFFFF, MEDIA_TINT_ALPHA << 24 | tones[1] & 0xFFFFFF};
            if (java.util.Arrays.equals(next, to)) return;
            int[] now = current();
            for (int i = 0; i < 2; i++) {
                // Fading from or to nothing keeps the colour, so it does not pass through grey.
                if (now[i] >>> 24 == 0) now[i] = next[i] & 0xFFFFFF;
                if (next[i] >>> 24 == 0) next[i] = now[i] & 0xFFFFFF;
            }
            from = now;
            to = next;
            fade.snap(0f);
            fade.to(1f);
        }

        private int[] current() {
            return new int[] {(int) argb.evaluate(mix, from[0], to[0]), (int) argb.evaluate(mix, from[1], to[1])};
        }

        @Override public void draw(Canvas c) {
            int[] now = current();
            if (now[0] >>> 24 == 0 && now[1] >>> 24 == 0) return;
            box.set(getBounds());
            if (even) {
                // The large player: a light, even wash of the colours over all of its glass, foot and top alike, so the
                // background shows through everywhere. Rising to near solid at the foot, with white laid over it, the
                // lower half was an opaque grey slab, nothing like the glass above it.
                paint.setShader(new LinearGradient(0, box.top, 0, box.bottom, faded(now[0], PLAYER_TINT),
                        faded(now[1], PLAYER_TINT), Shader.TileMode.CLAMP));
                c.drawRoundRect(box, corner, corner, paint);
                return;
            }
            // The first colour comes in partway down, the second takes over below it, and the very bottom is lit.
            int[] ramp = {faded(now[0], 0f), faded(now[0], 0.3f), faded(now[1], 0.7f),
                    (int) argb.evaluate(MEDIA_EDGE_LIGHT, now[1], now[1] | 0xFFFFFF)};
            paint.setShader(new LinearGradient(0, box.top, 0, box.bottom, ramp, MEDIA_TINT_STOPS, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, corner, corner, paint);
        }

        private int faded(int color, float strength) {
            return Math.round((color >>> 24) * strength) << 24 | color & 0xFFFFFF;
        }

        @Override public void setAlpha(int alpha) {}

        @Override public void setColorFilter(android.graphics.ColorFilter filter) {}

        @Override public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private void mediaTransport(Consumer<MediaController.TransportControls> action) {
        guard(() -> {
            if (controller != null) action.accept(controller.getTransportControls());
        });
    }

    /** The two artwork colours for the media tint, read from a 16 x 16 copy. Null without artwork. */
    private static int[] artTones(Bitmap art) {
        try {
            // A hardware bitmap cannot be read pixel by pixel.
            Bitmap source = art.getConfig() == Bitmap.Config.HARDWARE ? art.copy(Bitmap.Config.ARGB_8888, false) : art;
            Bitmap small = Bitmap.createScaledBitmap(source, 16, 16, true);
            int[] pixels = new int[16 * 16];
            small.getPixels(pixels, 0, 16, 0, 0, 16, 16);
            return Logic.artTones(pixels, 16);
        } catch (Throwable t) {
            Hook.log("artwork colours not read: " + t);
            return null;
        }
    }

    /**
     * The media card opened up, as on ColorOS 17: the card grows out of its place in the panel into a large player,
     * the artwork across its top with the title on the artwork's foot, then the seek bar and the controls. The
     * panel blurs behind it, and it shrinks back into the card on close.
     */
    private final class Player extends FrameLayout {
        private final LinearLayout card;
        private final ImageView art;
        /** The last song's cover over the new one as it melts away, and the title the cover was last drawn for. */
        private final ImageView ghost;
        private CharSequence shownTitle;
        private final TextView title;
        private final TextView artist;
        private final TextView elapsed;
        private final TextView total;
        private final SeekLine seek;
        /** The playing app's volume, through its session, so a cast session sets the speaker it plays on. */
        private final SeekLine loudness;
        private int sentVolume = -1;
        private int volumeSteps;
        private final ImageView play;
        private final ImageView prev;
        private final ImageView next;
        private final ArtTint tint = new ArtTint(dp(MEDIA_RADIUS), true);
        private final Drawable playIcon = Icons.of(Icons.PLAY_ROUND);
        private final Drawable pauseIcon = Icons.of(Icons.PAUSE_ROUND);
        private final Drawable noteIcon = Icons.of(Icons.MUSIC);
        private final Drawable shade = scrim();
        private final Motion.Value show;
        private final Rewind back;
        private final Runnable tick = () -> guard(this::showProgress);
        private final int[] at = new int[2];
        private boolean opened;
        private boolean playing;
        /** The media card's place, relative to the player's own: where the growth starts and the shrink ends. */
        private float fromX;
        private float fromY;
        private float fromScale = 1f;
        /** The media card's height in the player's own units: the part of the player shown at the start. */
        private float fromHeight;
        private float grown = 1f;
        private final FrameLayout cover;
        /** The app's own buttons beside the controls, such as like and shuffle. */
        private final ImageView[] actions = new ImageView[2];

        Player(Context ctx) {
            super(ctx);
            // Hidden but laid out, so the first growth already knows where the card ends up.
            setVisibility(INVISIBLE);
            setBackground(shade);
            // A tap beside the card closes it, as with the tile menus.
            setOnClickListener(v -> close());
            card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setClickable(true);
            card.setPivotX(0f);
            card.setPivotY(0f);
            // Clear glass, as the player in the picture: what lies behind shows through below the artwork.
            Glass glass = new Glass(dp(MEDIA_RADIUS), GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f);
            glass.setUnderlay(tint);
            card.setBackground(glass);
            // Clipped to a rounded box that grows from the media card's shape to the whole player.
            card.setClipToOutline(true);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    float scale = fromScale + (1f - fromScale) * grown;
                    float height = fromHeight + (v.getHeight() - fromHeight) * grown;
                    o.setRoundRect(0, 0, v.getWidth(), Math.max(1, Math.round(height)), dp(MEDIA_RADIUS) / scale);
                }
            });

            // The artwork across the top, square and whole, as in ColorOS's player (user's picture): the title and
            // artist go under it, on the glass.
            cover = new FrameLayout(ctx);
            art = new ImageView(ctx);
            cover.addView(art, new FrameLayout.LayoutParams(-1, -1));
            ghost = new ImageView(ctx);
            ghost.setAlpha(0f);
            cover.addView(ghost, new FrameLayout.LayoutParams(-1, -1));
            title = label(ctx, 17, Color.WHITE, 1);
            artist = label(ctx, 13, 0x99FFFFFF, 1);
            // A pane of its own, inset in the glass with rounded corners and a light rim, so the glass shows all round
            // it: edge to edge, the artwork covered most of the glass the player is made of.
            cover.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(COVER_RADIUS));
                }
            });
            cover.setClipToOutline(true);
            // A tap on the artwork opens the app that plays, as on iOS; it gives a little under the finger.
            cover.setContentDescription(word("open_app"));
            cover.setOnClickListener(v -> guard(Panel.this::openMediaApp));
            cover.setOnTouchListener((v, e) -> {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) scaleTo(v, 0.97f, Logic.Spring.PRESS_IN);
                else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) scaleTo(v, 1f, Logic.Spring.PRESS_OUT);
                return false;
            });
            GradientDrawable rim = new GradientDrawable();
            rim.setCornerRadius(dp(COVER_RADIUS));
            rim.setStroke(Math.max(1, dp(1)), 0x4DFFFFFF);
            cover.setForeground(rim);
            LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(-1, dp(COVER_HEIGHT));
            coverParams.leftMargin = coverParams.rightMargin = coverParams.topMargin = dp(COVER_INSET);
            card.addView(cover, coverParams);

            LinearLayout body = new LinearLayout(ctx);
            body.setOrientation(LinearLayout.VERTICAL);
            // On the card's own glass: a pane of their own made the player look split in two, which testers disliked.
            body.setPadding(dp(COVER_INSET + 2), dp(12), dp(COVER_INSET + 2), dp(16));
            // The title and artist on the left, in line with the artwork, and where the sound goes on the right.
            LinearLayout texts = new LinearLayout(ctx);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(title, new LinearLayout.LayoutParams(-1, -2));
            texts.addView(artist, new LinearLayout.LayoutParams(-1, -2));
            ImageView output = button(ctx, Icons.bars(), word("media_output"), dp(8));
            output.setImageTintList(ColorStateList.valueOf(0x99FFFFFF));
            output.setOnClickListener(v -> guard(() -> sheet.openOutput(v, controller == null ? null : controller.getPackageName())));
            squish(output);
            LinearLayout heading = horizontal(ctx);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams outputParams = new LinearLayout.LayoutParams(dp(40), dp(40));
            outputParams.rightMargin = -dp(8);
            heading.addView(output, outputParams);
            body.addView(heading, new LinearLayout.LayoutParams(-1, -2));
            elapsed = label(ctx, 11, 0x99FFFFFF, 1);
            total = label(ctx, 11, 0x99FFFFFF, 1);
            seek = new SeekLine(ctx);
            seek.listener = (value, finished) -> guard(() -> {
                long duration = duration();
                if (duration <= 0) return;
                elapsed.setText(Logic.clock((long) (value * duration)));
                if (finished) mediaTransport(t -> t.seekTo((long) (value * duration)));
            });
            body.addView(seek, new LinearLayout.LayoutParams(-1, dp(28)));
            total.setGravity(Gravity.END);
            LinearLayout times = horizontal(ctx);
            times.addView(elapsed, new LinearLayout.LayoutParams(0, -2, 1f));
            times.addView(total, new LinearLayout.LayoutParams(0, -2, 1f));
            body.addView(times, new LinearLayout.LayoutParams(-1, -2));

            prev = button(ctx, Icons.of(Icons.REWIND), word("previous"), dp(12));
            next = button(ctx, Icons.of(Icons.FORWARD), word("next"), dp(12));
            // Little padding at the sides: four of them share what the play button leaves, a column some 38 units
            // wide, and 12 a side squeezed each icon to 14 units, far smaller than it was drawn to be.
            for (ImageView v : new ImageView[] {prev, next}) v.setPadding(dp(2), dp(11), dp(2), dp(11));
            // Bare on the glass and large, as in ColorOS's player: no disc behind it.
            play = button(ctx, playIcon, word("play"), dp(10));
            // The app's own buttons either side, such as like and shuffle, as its notification offers them.
            for (int i = 0; i < actions.length; i++) {
                actions[i] = button(ctx, null, null, dp(13));
                actions[i].setPadding(dp(2), dp(12), dp(2), dp(12));
                actions[i].setImageTintList(ColorStateList.valueOf(0xE6FFFFFF));
                actions[i].setVisibility(INVISIBLE);
                squish(actions[i]);
            }
            squish(prev);
            squish(next);
            squish(play);
            LinearLayout controls = horizontal(ctx);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            controls.addView(actions[0], new LinearLayout.LayoutParams(0, dp(48), 1f));
            controls.addView(prev, new LinearLayout.LayoutParams(0, dp(52), 1f));
            controls.addView(play, new LinearLayout.LayoutParams(dp(62), dp(62)));
            controls.addView(next, new LinearLayout.LayoutParams(0, dp(52), 1f));
            controls.addView(actions[1], new LinearLayout.LayoutParams(0, dp(48), 1f));
            LinearLayout.LayoutParams controlParams = new LinearLayout.LayoutParams(-1, dp(66));
            controlParams.topMargin = dp(6);
            body.addView(controls, controlParams);

            // Volume between a quiet and a loud speaker, as in the picture.
            LinearLayout volumeRow = horizontal(ctx);
            volumeRow.setGravity(Gravity.CENTER_VERTICAL);
            ImageView quiet = button(ctx, Icons.of(Icons.SPEAKER), null, 0);
            quiet.setImageTintList(ColorStateList.valueOf(0x99FFFFFF));
            volumeRow.addView(quiet, new LinearLayout.LayoutParams(dp(18), dp(18)));
            loudness = new SeekLine(ctx);
            loudness.setContentDescription(word("media_volume"));
            loudness.listener = (value, finished) -> guard(() -> setVolume(value));
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(0, dp(28), 1f);
            lineParams.leftMargin = dp(12);
            lineParams.rightMargin = dp(12);
            volumeRow.addView(loudness, lineParams);
            Drawable loudIcon = Icons.speaker();
            loudIcon.setLevel(10000);
            ImageView loud = button(ctx, loudIcon, null, 0);
            loud.setImageTintList(ColorStateList.valueOf(0x99FFFFFF));
            volumeRow.addView(loud, new LinearLayout.LayoutParams(dp(20), dp(20)));
            LinearLayout.LayoutParams volumeParams = new LinearLayout.LayoutParams(-1, -2);
            volumeParams.topMargin = dp(4);
            // The seek bar's light spills past the bar's ends.
            body.setClipChildren(false);
            body.addView(volumeRow, volumeParams);
            card.addView(body, new LinearLayout.LayoutParams(-1, -2));
            prev.setOnClickListener(v -> {
                skipped(-1);
                mediaTransport(t -> t.skipToPrevious());
            });
            next.setOnClickListener(v -> {
                skipped(1);
                mediaTransport(t -> t.skipToNext());
            });
            play.setOnClickListener(v -> mediaTransport(t -> {
                if (playing) t.pause();
                else t.play();
            }));

            // Narrower than the column: as wide as the cards it filled most of the screen.
            addView(card, new LayoutParams(dp(PLAYER_WIDTH), -2, Gravity.CENTER));
            // A little bounce as it lands, as ColorOS's player settles.
            show = motion.value(Logic.Spring.MENU, (v, velocity) -> applyShow(v, velocity));
            back = new Rewind(show, (v, velocity) -> applyShow(v, velocity));
        }

        private ImageView button(Context ctx, Drawable icon, String name, int padding) {
            ImageView v = new ImageView(ctx);
            v.setImageDrawable(icon);
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            v.setPadding(padding, padding, padding, padding);
            v.setContentDescription(name);
            return v;
        }

        // The shade must not take a drag on the player, such as on the seek bar, as a close.
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            FreeformLayoutHelper.recordEditorTouch(e);
            return super.dispatchTouchEvent(e);
        }

        // A short screen, as in landscape, gets a shorter cover, so the whole player still fits.
        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            int height = Math.max(dp(110), Math.min(dp(COVER_HEIGHT), h - dp(300)));
            if (cover.getLayoutParams().height == height) return;
            cover.getLayoutParams().height = height;
            post(cover::requestLayout);
        }

        void open() {
            // Nothing to control without a media session.
            if (controller == null || opened) return;
            sheet.close();
            opened = true;
            // The song it opens on is not a change of song.
            shownTitle = null;
            ghost.setAlpha(0f);
            renderMedia();
            back.stop();
            measureFrom();
            // In its starting place before it is drawn at all, so it never shows for a frame at full size.
            applyShow(show.value(), show.velocity());
            setVisibility(VISIBLE);
            show.to(1f);
            main.removeCallbacks(tick);
            main.post(tick);
        }

        void close() {
            if (!opened) return;
            opened = false;
            main.removeCallbacks(tick);
            measureFrom();
            // The opening backwards, into the media card along the way it came.
            back.start();
        }

        /** Where the media card is now, as seen, relative to where the player card is laid out. */
        private void measureFrom() {
            int width = card.getWidth();
            if (width == 0) {
                // Not laid out yet: the player grows where it stands.
                fromX = fromY = 0f;
                fromScale = 0.85f;
                fromHeight = card.getHeight();
                return;
            }
            getLocationOnScreen(at);
            float x = at[0] + card.getLeft(), y = at[1] + card.getTop();
            media.getLocationOnScreen(at);
            // The cards' pane is scaled to fit in landscape.
            fromScale = media.getWidth() * media.getScaleX() * column.getScaleX() / width;
            fromX = at[0] - x;
            fromY = at[1] - y;
            fromHeight = media.getHeight() * media.getScaleY() * column.getScaleY() / fromScale;
        }

        private void applyShow(float v, float velocity) {
            grown = Logic.clamp(v);
            // Not clamped: the overshoot is what makes the landing bounce.
            float scale = fromScale + (1f - fromScale) * v;
            card.setScaleX(scale);
            card.setScaleY(scale);
            card.setTranslationX(fromX * (1f - v));
            card.setTranslationY(fromY * (1f - v));
            card.invalidateOutline();
            // Cross-fades with the media card over the half of the way nearest it, where the two are about one size:
            // the media card shows under it from there. Swapped in the last 15%, the big cover sat cropped in the
            // card's shape and then the card popped in.
            float over = Logic.clamp((v - 0.05f) / 0.45f);
            card.setAlpha(over);
            media.setVisibility(v < 0.6f ? VISIBLE : INVISIBLE);
            shade.setAlpha(Math.round(255 * grown));
            playerBack = grown;
            backdrop();
            if (!opened && velocity == 0f && v <= 0f) setVisibility(INVISIBLE);
        }

        void render(CharSequence titleText, CharSequence artistText, Bitmap bitmap, boolean isPlaying) {
            if (!opened) return;
            playing = isPlaying;
            title.setText(TextUtils.isEmpty(titleText) ? word("not_playing") : titleText);
            artist.setText(artistText);
            artist.setVisibility(TextUtils.isEmpty(artistText) ? GONE : VISIBLE);
            // A new song while it shows: the old cover stays on top and melts away as the new one swells in under it.
            CharSequence nowTitle = TextUtils.isEmpty(titleText) ? "" : titleText;
            boolean newTrack = shownTitle != null && !TextUtils.equals(nowTitle, shownTitle) && show.value() >= 1f;
            shownTitle = nowTitle;
            if (newTrack && art.getDrawable() != null) {
                ghost.setScaleType(art.getScaleType());
                ghost.setPadding(art.getPaddingLeft(), art.getPaddingTop(), art.getPaddingRight(), art.getPaddingBottom());
                ghost.setImageTintList(art.getImageTintList());
                ghost.setImageDrawable(art.getDrawable());
                spring(ghost, View.ALPHA, Logic.Spring.REVEAL).snap(1f);
                spring(ghost, View.ALPHA, Logic.Spring.REVEAL).to(0f);
                spring(ghost, View.SCALE_X, Logic.Spring.REVEAL).snap(1f);
                spring(ghost, View.SCALE_Y, Logic.Spring.REVEAL).snap(1f);
                scaleTo(ghost, 0.94f, Logic.Spring.REVEAL);
            }
            if (bitmap == null) {
                // A note in the middle of the cover.
                art.setScaleType(ImageView.ScaleType.FIT_CENTER);
                art.setPadding(dp(72), dp(72), dp(72), dp(72));
                art.setImageDrawable(noteIcon);
                art.setImageTintList(ColorStateList.valueOf(0x99FFFFFF));
            } else {
                art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                art.setPadding(0, 0, 0, 0);
                art.setImageTintList(null);
                art.setImageBitmap(bitmap);
            }
            if (newTrack) {
                swellIn(art);
                slideIn(title, artist);
            }
            play.setImageDrawable(isPlaying ? pauseIcon : playIcon);
            play.setContentDescription(word(isPlaying ? "pause" : "play"));
            tint.show(mediaTones);
            showActions();
            readVolume();
            showProgress();
        }

        /** The app's own buttons, from what it offers its notification, such as like and shuffle: two at most. */
        private void showActions() {
            PlaybackState state = controller == null ? null : controller.getPlaybackState();
            List<PlaybackState.CustomAction> offered = state == null ? java.util.Collections.emptyList() : state.getCustomActions();
            Context app = null;
            try {
                app = getContext().createPackageContext(controller.getPackageName(), 0);
            } catch (Throwable t) {
                // No app to draw its icons from: its buttons stay hidden.
            }
            for (int i = 0; i < actions.length; i++) {
                PlaybackState.CustomAction action = i < offered.size() ? offered.get(i) : null;
                Drawable icon = null;
                try {
                    if (action != null && app != null) icon = app.getDrawable(action.getIcon());
                } catch (Throwable t) {
                    icon = null;
                }
                actions[i].setVisibility(icon == null ? INVISIBLE : VISIBLE);
                if (icon == null) continue;
                actions[i].setImageDrawable(icon);
                actions[i].setContentDescription(action.getName());
                actions[i].setOnClickListener(v -> mediaTransport(t -> t.sendCustomAction(action, null)));
            }
        }

        /** The system's own switcher for where the sound plays, as the stock player's device button opens it. */
        /** The session's volume as it is now, unless the line is under the finger. */
        void readVolume() {
            if (!opened || controller == null || loudness.dragging) return;
            MediaController.PlaybackInfo info = controller.getPlaybackInfo();
            if (info == null || info.getMaxVolume() <= 0) return;
            volumeSteps = info.getMaxVolume();
            sentVolume = info.getCurrentVolume();
            loudness.set(sentVolume / (float) volumeSteps);
        }

        private void setVolume(float value) {
            if (controller == null || volumeSteps <= 0) return;
            int level = Math.round(value * volumeSteps);
            // A drag moves through each step many times; the session hears each step once.
            if (level == sentVolume) return;
            sentVolume = level;
            controller.setVolumeTo(level, 0);
        }

        private long duration() {
            MediaMetadata meta = controller == null ? null : controller.getMetadata();
            return meta == null ? 0L : meta.getLong(MediaMetadata.METADATA_KEY_DURATION);
        }

        /** Where the track is now: the last reported position, moved on by the time since, while playing. */
        private void showProgress() {
            main.removeCallbacks(tick);
            if (!opened || controller == null) return;
            PlaybackState state = controller.getPlaybackState();
            long duration = duration();
            long position = 0L;
            if (state != null) {
                position = state.getPosition();
                if (state.getState() == PlaybackState.STATE_PLAYING) {
                    position += (long) ((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime()) * state.getPlaybackSpeed());
                }
            }
            position = duration > 0 ? Math.min(position, duration) : Math.max(0L, position);
            seek.setEnabled(duration > 0);
            if (!seek.dragging) {
                seek.set(duration > 0 ? position / (float) duration : 0f);
                elapsed.setText(Logic.clock(position));
            }
            total.setText(duration > 0 ? Logic.clock(duration) : "");
            seek.setStateDescription(Logic.clock(position) + " of " + Logic.clock(duration));
            main.postDelayed(tick, 500);
        }
    }

    /** A flat seek bar that thickens under the finger. Dragging shows the time; letting go seeks. */
    private final class SeekLine extends View {
        Slider.Listener listener;
        boolean dragging;
        private float value;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar = new RectF();
        /** The line's colour. */
        private int lit = Color.WHITE;

        SeekLine(Context ctx) {
            super(ctx);
            track.setColor(0x40FFFFFF);
            fill.setColor(Color.WHITE);
            setContentDescription(word("playback_position"));
        }

        /** The editor's name above the line, with what the line is at: from at its left to to at its right, in unit. */
        TextView readout;
        String name;
        float from, to;
        String unit = "%";

        void set(float v) {
            float next = Logic.clamp(v);
            showValue(next);
            if (next == value) return;
            value = next;
            invalidate();
        }

        private void showValue(float v) {
            if (readout != null) readout.setText(name + "  " + Math.round(from + v * (to - from)) + unit);
        }

        void light(int color) {
            if (color == lit) return;
            lit = color;
            fill.setColor(color);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float h = dp(dragging ? 8 : 5);
            float cy = getHeight() / 2f;
            bar.set(0, cy - h / 2f, getWidth(), cy + h / 2f);
            c.drawRoundRect(bar, h / 2f, h / 2f, track);
            bar.right = getWidth() * value;
            if (bar.right > h) c.drawRoundRect(bar, h / 2f, h / 2f, fill);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!isEnabled()) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    dragging = true;
                    follow(e, false);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    follow(e, false);
                    return true;
                case MotionEvent.ACTION_UP:
                    follow(e, true);
                    dragging = false;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    invalidate();
                    return true;
                default:
                    return false;
            }
        }

        private void follow(MotionEvent e, boolean finished) {
            value = Logic.clamp(e.getX() / Math.max(1, getWidth()));
            showValue(value);
            invalidate();
            if (listener != null) listener.onChange(value, finished);
        }
    }

    // ---- editor ----

    private static String specOf(Object o) {
        if (o instanceof String) return (String) o;
        try {
            return (String) XposedHelpers.callMethod(o, "getSpec");
        } catch (Throwable t) {
            return String.valueOf(o);
        }
    }

    /**
     * The editor, laid out as ColorOS 16's: one scrolling page with what is in the panel at the top, drawn as small
     * copies of the real cards, sliders and tiles, everything that can be added right below it, and the look last.
     * The old one hid what could be added behind a + sheet and drew the cards as blank glass with a name. Its parts
     * rise in one after another and drop away the same way, last first. The drag engine is TileGrid, unchanged.
     */
    private final class Editor extends FrameLayout {
        private static final String BADGE = "badge";
        private static final String HANDLE = "handle";
        /** A tile among the cards: its tag's letter, and the view tag key holding its spec. */
        private static final char PIN = Logic.PIN;
        private static final int PIN_SPEC = 0x7e000003;
        /** A custom accessibility action's id: any value apart from the framework's own. */
        private static final int RESIZE_ACTION = 0x7e000002;
        private final LinearLayout page;
        private final ScrollView scroll;
        private final TileGrid blockGrid;
        private final TileGrid hiddenGrid;
        private final TileGrid chosenGrid;
        private final TileGrid availableGrid;
        private final TextView cardsHint;
        private final TextView tilesHint;
        private final TextView allIn;
        /** Open, or opening; a closing editor still shows while its parts drop away. */
        private boolean active;
        private final Segmented lookChoice;
        private final Segmented blurChoice;
        private Segmented rowsChoice;
        private int draftRows = 3;
        private Segmented iconChoice;
        private int draftIconMode;
        /** The picked colour as hue, strength and lightness, its rows and their swatch, shown while Custom is chosen. */
        private final float[] draftHsv = {220f, 0.9f, 0.9f};
        private LinearLayout colourRows;
        private SeekLine hueLine, satLine, valLine;
        private View swatch;
        /** The glass's adjustments for the look chosen and the sliders' jelly, shown at once and put back on Cancel. */
        private final SeekLine[] tuneLines = new SeekLine[Glass.TUNES];
        private LinearLayout tuneBox;
        private float[][] tuneBefore;
        /** None's colour as it was when the editor opened, for Cancel. */
        private int plainBefore;
        private Segmented plainChoice;
        private View plainTitle;
        private float jellyBefore;
        private SeekLine jellyLine;
        /** Glass over what lies behind the shade, so an adjustment shows as it is made, off and on. */
        private Disc previewOff, previewOn;
        /** Notification glass and tile names, taken on Done. */
        private Segmented notifChoice, namesChoice, footerChoice;
        private boolean draftFooter;
        private boolean draftNames = true;
        private Segmented swipeChoice;
        private boolean draftSwipe = false;
        private boolean draftNotif;
        private int draftLook;
        private int lookBefore;
        private int blurBefore;
        private float blurCustomBefore;
        private LinearLayout blurBox;
        private SeekLine blurLine;
        private final List<Bound> bindings = new ArrayList<>();
        private final List<Object> created = new ArrayList<>();
        private final List<String> fixed = new ArrayList<>();
        private List<String> before = new ArrayList<>();
        /** The tiles Samsung runs, by spec, while the editor is open: the cards' copies show their real icons. */
        private Map<String, Object> live = new HashMap<>();
        /** 1 shown, 0 gone: the parts come in and go out one after another as it runs. */
        private final Motion.Value shown;
        /** What comes in one after another: the top bar, then each line of the page. */
        private final List<View> parts = new ArrayList<>();
        private boolean layered;
        /** The two tabs, layout and look, the look's own scrolling pane, and whether both show side by side. */
        private Segmented tabs;
        /** Where the panes are between the two tabs, 0 the layout and 1 the look. */
        private final Motion.Value tabAt;
        /** The top bar, the panes' row under it, and how far the bar has gone up out of the way, 1 gone. */
        private final View top;
        private final LinearLayout body;
        // Not final: the tabs' click, made before it, reaches it.
        private Motion.Value headerAway;
        private final ScrollView lookScroll;
        private boolean wide;
        private int tab;

        // The shade took a vertical drag in the list as a close before the list could scroll.
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            FreeformLayoutHelper.recordEditorTouch(e);
            return super.dispatchTouchEvent(e);
        }

        Editor(Context ctx) {
            super(ctx);
            setVisibility(GONE);
            setClickable(true);
            page = new LinearLayout(ctx) {
                // The lists reach past the page's foot by the top bar's room, so risen into it they still end at the
                // foot. A negative bottom margin did not do it: LinearLayout leaves negative margins out of its sums,
                // and the risen lists ended that far short of the screen's bottom, a big empty band.
                @Override protected void onMeasure(int widthSpec, int heightSpec) {
                    FreeformLayoutHelper.beforeEditorMeasure(Panel.this, Editor.this, widthSpec, heightSpec);
                    super.onMeasure(widthSpec, heightSpec);
                    if (body == null || body.getVisibility() == GONE) return;
                    int room = body.getTop() > top.getTop() ? body.getTop() - top.getTop() : dp(HEADER_ROOM);
                    body.measure(MeasureSpec.makeMeasureSpec(body.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(body.getMeasuredHeight() + room, MeasureSpec.EXACTLY));
                }
            };
            page.setOrientation(LinearLayout.VERTICAL);
            // Its padding is the screen margin; the list reaches into it, and clipping there cut the badges.
            page.setClipToPadding(false);
            // The panes slide to the screen's edges, not to lines a margin inside them; each still clips its own list,
            // so scrolled tiles do not draw over the top bar.
            page.setClipChildren(false);

            // Cancel on the left, the title in the middle, Done on the right.
            FrameLayout top = new FrameLayout(ctx);
            Disc cancel = new Disc(ctx, dp(14));
            cancel.icon.setImageDrawable(Icons.of(Icons.CLOSE));
            cancel.setContentDescription(word("cancel"));
            cancel.setOnClickListener(v -> guard(() -> close(false)));
            squish(cancel);
            top.addView(cancel, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.START | Gravity.CENTER_VERTICAL));
            TextView title = label(ctx, 17, Color.WHITE, 1);
            title.setText(word("edit"));
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setGravity(Gravity.CENTER);
            top.addView(title, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            TextView done = pill(ctx, word("done"), 14, true);
            done.setOnClickListener(v -> guard(() -> close(true)));
            top.addView(done, new FrameLayout.LayoutParams(dp(76), dp(34), Gravity.END | Gravity.CENTER_VERTICAL));
            page.addView(top, new LinearLayout.LayoutParams(-1, dp(48)));
            parts.add(top);

            // Two tabs, so the editor shows one thing at a time: what is in the panel, or how it looks. As one long page
            // it was too much at once for someone new to it.
            tabs = new Segmented(ctx, new String[] {word("layout"), word("look")}, i -> {
                tab = i;
                tabs.choose(i, true);
                showTab(i, true);
                // Each tab keeps its own scroll: the bar comes back for the other one, measured from where that one is.
                // From 0, the first scroll of a pane left scrolled read as a big move: the bar went again, a jump.
                headerAway.to(0f);
                lastSeen = (i == 0 ? Editor.this.scroll : Editor.this.lookScroll).getScrollY();
            });
            LinearLayout.LayoutParams tabsParams = new LinearLayout.LayoutParams(-1, dp(38));
            tabsParams.topMargin = dp(4);
            page.addView(tabs, tabsParams);
            parts.add(tabs);

            LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setClipChildren(false);
            TextView how = hint(ctx, word("edit_how"));
            how.setMaxLines(3);
            how.setGravity(Gravity.CENTER_HORIZONTAL);
            list.addView(how);
            list.addView(section(ctx, word("in_panel"), 10));
            // The cards and sliders where they sit in the panel, then the tiles, each a small copy of itself.
            blockGrid = new TileGrid(ctx, true, 4, dp(EDIT_ROW), dp(EDIT_GAP), true);
            list.addView(blockGrid, new LinearLayout.LayoutParams(-1, -2));
            chosenGrid = new TileGrid(ctx, true, TILES_PER_ROW, dp(TILE_ROW_HEIGHT), 0, false);
            LinearLayout.LayoutParams tilesParams = new LinearLayout.LayoutParams(-1, -2);
            tilesParams.topMargin = dp(16);
            list.addView(chosenGrid, tilesParams);

            // Everything that can be added, right below, so a tap shows where it goes.
            list.addView(section(ctx, word("tap_to_add"), 26));
            cardsHint = hint(ctx, word("cards_sliders"));
            list.addView(cardsHint);
            hiddenGrid = new TileGrid(ctx, false, 4, dp(EDIT_ROW), dp(EDIT_GAP), true);
            list.addView(hiddenGrid, new LinearLayout.LayoutParams(-1, -2));
            tilesHint = hint(ctx, word("tiles"));
            list.addView(tilesHint);
            availableGrid = new TileGrid(ctx, false, TILES_PER_ROW, dp(TILE_ROW_HEIGHT), 0, false);
            list.addView(availableGrid, new LinearLayout.LayoutParams(-1, -2));
            allIn = hint(ctx, word("all_in"));
            list.addView(allIn);

            // A way back from a layout gone wrong. Only the editor's copy changes: Done keeps it, Cancel undoes it.
            TextView reset = pill(ctx, word("reset"), 14, false);
            reset.setPadding(dp(20), 0, dp(20), 0);
            reset.setOnClickListener(v -> guard(() -> reset()));
            LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-2, dp(44));
            resetParams.gravity = Gravity.CENTER_HORIZONTAL;
            resetParams.topMargin = dp(26);
            list.addView(reset, resetParams);
            TextView resetHint = hint(ctx, word("reset_how"));
            resetHint.setGravity(Gravity.CENTER_HORIZONTAL);
            list.addView(resetHint);
            for (int i = 0; i < list.getChildCount(); i++) parts.add(list.getChildAt(i));

            // Liquid glass, frosted or solid, and how strongly the shade blurs, shown at once and kept on Done.
            LinearLayout looks = new LinearLayout(ctx);
            looks.setOrientation(LinearLayout.VERTICAL);
            looks.setClipChildren(false);
            looks.addView(section(ctx, word("appearance"), 10));
            LinearLayout look = new LinearLayout(ctx);
            look.setOrientation(LinearLayout.VERTICAL);
            look.setBackground(new Glass(dp(26), GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f));
            look.setPadding(dp(16), dp(12), dp(16), dp(16));
            look.addView(hint(ctx, word("glass")));
            lookChoice = new Segmented(ctx, new String[] {word("liquid"), word("frosted"), word("opaque"), word("none")}, this::setLook);
            look.addView(lookChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            // Everything about the chosen glass, each a slider: shown on glass over what lies behind the shade, so each
            // change shows as it is made. None has nothing to adjust.
            tuneBox = new LinearLayout(ctx);
            tuneBox.setOrientation(LinearLayout.VERTICAL);
            tuneBox.setClipChildren(false);
            tuneBox.addView(preview(ctx), new LinearLayout.LayoutParams(-1, dp(72)));
            String[] tuneNames = {word("glass_tint"), word("edge_shine"), word("rim_width"), word("rim_glow"), word("frost"),
                    word("colour_strength"), word("thickness")};
            for (int i = 0; i < Glass.TUNES; i++) {
                int which = i;
                // As a share of ColorCC's own: 100% is as it was before it could be adjusted.
                tuneLines[i] = tuneLine(ctx, tuneBox, tuneNames[i], Glass.TUNE_RANGE[i][0] * 100f, Glass.TUNE_RANGE[i][1] * 100f, (value, finished) -> {
                    if (Glass.look > Glass.OPAQUE) return;
                    float[] range = Glass.TUNE_RANGE[which];
                    Glass.tune[Glass.look][which] = range[0] + Logic.clamp(value) * (range[1] - range[0]);
                    redraw(this);
                });
            }
            look.addView(tuneBox, new LinearLayout.LayoutParams(-1, -2));
            // None's tiles white or black whatever the phone's mode, or by it: shown only with None chosen.
            plainTitle = hint(ctx, word("plain_colour"));
            look.addView(plainTitle);
            plainChoice = new Segmented(ctx, new String[] {word("plain_auto"), word("plain_white"), word("plain_black")}, i -> {
                plainChoice.choose(i, true);
                Glass.plainColour = i;
                redraw(this);
            });
            look.addView(plainChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            look.addView(hint(ctx, word("background_blur")));
            blurChoice = new Segmented(ctx, new String[] {word("light"), word("normal"), word("strong"), word("custom")}, this::setBlur);
            look.addView(blurChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            // Custom: any strength, as a share of ColorOS's. Applied as the finger lets go: each change has Samsung
            // blur the screen again.
            blurBox = new LinearLayout(ctx);
            blurBox.setOrientation(LinearLayout.VERTICAL);
            blurLine = tuneLine(ctx, blurBox, word("blur_strength"), 0f, BLUR_CUSTOM_MAX * 100f, (value, finished) -> {
                blurCustom = Logic.clamp(value) * BLUR_CUSTOM_MAX;
                if (finished) reblur();
            });
            look.addView(blurBox, new LinearLayout.LayoutParams(-1, -2));
            // Fewer tiles on a page for those who find twelve too many.
            look.addView(hint(ctx, word("tile_rows")));
            rowsChoice = new Segmented(ctx, new String[] {"1", "2", "3", "4"}, i -> {
                draftRows = i + 1;
                rowsChoice.choose(i, true);
            });
            look.addView(rowsChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            // ColorOS's colour per tile, the system's, or one picked here for the tiles, cards, switches and icons.
            look.addView(hint(ctx, word("icon_colours")));
            iconChoice = new Segmented(ctx, new String[] {"ColorOS", word("system"), word("custom")}, i -> {
                draftIconMode = i;
                iconChoice.choose(i, true);
                showColour();
            });
            look.addView(iconChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            colourRows = new LinearLayout(ctx);
            colourRows.setOrientation(LinearLayout.VERTICAL);
            swatch = new View(ctx);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setStroke(dp(1.5f), 0x80FFFFFF);
            swatch.setBackground(dot);
            LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(dp(30), dp(30));
            swatchParams.gravity = Gravity.CENTER_HORIZONTAL;
            swatchParams.topMargin = dp(10);
            colourRows.addView(swatch, swatchParams);
            hueLine = tuneLine(ctx, colourRows, word("hue"), 0f, 360f, (value, finished) -> pickColour(0, value * 360f));
            hueLine.unit = "°";
            satLine = tuneLine(ctx, colourRows, word("saturation"), 0f, 100f, (value, finished) -> pickColour(1, value));
            valLine = tuneLine(ctx, colourRows, word("lightness"), 25f, 100f, (value, finished) -> pickColour(2, 0.25f + 0.75f * value));
            look.addView(colourRows, new LinearLayout.LayoutParams(-1, -2));
            look.addView(hint(ctx, word("tile_names")));
            namesChoice = new Segmented(ctx, new String[] {word("show"), word("hide")}, i -> {
                draftNames = i == 0;
                namesChoice.choose(i, true);
            });
            look.addView(namesChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            // How much the sliders slosh and stretch past their ends, from none to half again ColorCC's.
            jellyLine = tuneLine(ctx, look, word("slider_jelly"), 0f, Slider.JELLY_MAX * 100f, (value, finished) -> Slider.jelly = Logic.clamp(value) * Slider.JELLY_MAX);
            // The notifications in the same glass as the panel, so the two pages do not look like two phones.
            look.addView(hint(ctx, word("notifications")));
            notifChoice = new Segmented(ctx, new String[] {word("notif_stock"), word("notif_match")}, i -> {
                draftNotif = i == 1;
                notifChoice.choose(i, true);
            });
            look.addView(notifChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            // The Notification settings, History and Clear buttons under them, in the same glass or Samsung's.
            look.addView(hint(ctx, word("notif_buttons")));
            footerChoice = new Segmented(ctx, new String[] {word("notif_stock"), word("notif_match")}, i -> {
                draftFooter = i == 1;
                footerChoice.choose(i, true);
            });
            look.addView(footerChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            look.addView(hint(ctx, word("notif_swipe")));
            swipeChoice = new Segmented(ctx, new String[] {word("on"), word("off")}, i -> {
                draftSwipe = i == 0;
                swipeChoice.choose(i, true);
            });
            look.addView(swipeChoice, new LinearLayout.LayoutParams(-1, dp(38)));
            looks.addView(look, new LinearLayout.LayoutParams(-1, -2));
            // The look alone back as it was, so a tuning gone wrong does not take the layout with it.
            TextView resetLook = pill(ctx, word("reset"), 14, false);
            resetLook.setPadding(dp(20), 0, dp(20), 0);
            resetLook.setOnClickListener(v -> guard(this::resetLook));
            LinearLayout.LayoutParams resetLookParams = new LinearLayout.LayoutParams(-2, dp(44));
            resetLookParams.gravity = Gravity.CENTER_HORIZONTAL;
            resetLookParams.topMargin = dp(20);
            looks.addView(resetLook, resetLookParams);
            TextView resetLookHint = hint(ctx, word("reset_look_how"));
            resetLookHint.setGravity(Gravity.CENTER_HORIZONTAL);
            looks.addView(resetLookHint);

            TextView credit = label(ctx, 10, 0x80FFFFFF, 1);
            credit.setText("Made by Guest");
            credit.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams creditParams = new LinearLayout.LayoutParams(-1, -2);
            creditParams.topMargin = dp(20);
            looks.addView(credit, creditParams);
            for (int i = 0; i < looks.getChildCount(); i++) parts.add(looks.getChildAt(i));

            // The layout and the look side by side, one of them shown at a time in portrait; see onMeasure.
            body = horizontal(ctx);
            // Each pane cut at its own edges, which slide with it: unclipped, a scrolled list drew over the top bar
            // and the tabs, since a scroll with no padding of its own does not clip what it scrolls.
            body.setClipChildren(true);
            scroll = scroller(ctx, list);
            lookScroll = scroller(ctx, looks);
            body.addView(scroll, paneParams());
            body.addView(lookScroll, paneParams());
            LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, 0, 1f);
            bodyParams.topMargin = dp(4);
            bodyParams.leftMargin = bodyParams.rightMargin = -dp(14);
            // Past the foot of the page by the top bar's height (page's onMeasure): as the bar goes up out of the way,
            // the lists rise into its room and the part below comes into view, with nothing to lay out again.
            page.addView(body, bodyParams);
            this.top = top;
            addView(page, new LayoutParams(dp(PANE_WIDTH), -1, Gravity.CENTER_HORIZONTAL));
            tabAt = motion.value(Logic.Spring.BOUNCY, (v, velocity) -> placeTabs(v));
            showTab(0, false);
            headerAway = motion.value(Logic.Spring.SNAPPY, (v, velocity) -> placeHeader(v));
            for (ScrollView s : new ScrollView[] {scroll, lookScroll}) {
                // Only the pane in view moves the bar. The hidden one scrolls by itself when the bar changes its foot
                // padding, and fed in it flipped the bar back and forth as the tabs changed: the page jumped.
                s.setOnScrollChangeListener((v, x, y, oldX, oldY) -> guard(() -> {
                    if (wide || v == (tab == 0 ? scroll : lookScroll)) followScroll(y, oldY);
                }));
            }

            shown = motion.value(Logic.Spring.REVEAL, this::applyShown);
        }

        /**
         * A scrolling pane of the page. Its top and bottom fade: cells scrolled under the top bar were cut off at a
         * hard line, which looked broken.
         */
        private ScrollView scroller(Context ctx, View list) {
            ScrollView s = new ScrollView(ctx);
            s.setVerticalScrollBarEnabled(false);
            // No overscroll, whose stretch showed an empty band at the top.
            s.setOverScrollMode(OVER_SCROLL_NEVER);
            s.setVerticalFadingEdgeEnabled(true);
            s.setFadingEdgeLength(dp(28));
            // The list is clipped at its own edges, which cut the badges over the corners of the outer cells and a
            // lifted card: it reaches into the margins, see the body's, and its padding keeps the cells where they
            // were. Padding on the scroll instead left the list's edges at the cells', and the left badges cut in half.
            // Room at the foot as tall as the top bar: the pane reaches that far past the screen while the bar shows,
            // and the last line can still be scrolled up into view.
            list.setPadding(dp(14), 0, dp(14), dp(HEADER_ROOM));
            s.addView(list, new FrameLayout.LayoutParams(-1, -2));
            // Cut at its own edges whatever holds it: left to the pane around it, the list drew over the top bar
            // whenever that stopped clipping, which showed as a flash of tiles over the tabs.
            s.setOutlineProvider(ViewOutlineProvider.BOUNDS);
            s.setClipToOutline(true);
            return s;
        }

        /**
         * Scrolling down the top bar goes up out of the way, and scrolling back up, or reaching the top, brings it
         * back: cells scrolled down to stood under the close button, title, Done and tabs. Not while a cell is held.
         */
        private void followScroll(int y, int oldY) {
            if (!active || edgeGrid != null) return;
            // The panel can move under the editor without a layout; its foot is checked as the lists move.
            fitEditor();
            // How far the lists' content has gone up on screen: the scroll plus the lists' rise as the bar goes. Under a
            // held finger the scroll undoes that rise, which read as a scroll back up: the bar came back, the lists went
            // down, the scroll followed, and the two chased each other for as long as the finger dragged.
            int seen = y + Math.round((body.getTop() - top.getTop()) * headerAway.value());
            if (seen <= dp(8) || seen < lastSeen - dp(6)) headerAway.to(0f);
            else if (seen > lastSeen + dp(6) && seen > dp(48)) headerAway.to(1f);
            if (Math.abs(seen - lastSeen) > dp(6) || seen <= dp(8)) lastSeen = seen;
        }

        /** Where the content was when the bar last decided, as followScroll measures it. */
        private int lastSeen;

        /** The top bar and tabs up and faded by v, 1 gone; the lists rise with them into their room. */
        private void placeHeader(float v) {
            int full = body.getTop() - top.getTop();
            float lift = -full * v;
            for (View bar : new View[] {top, tabs}) {
                bar.setTranslationY(lift);
                bar.setAlpha(1f - v);
            }
            body.setTranslationY(lift);
            // The lists hang below the screen by the bar's room and keep that much padding at their foot, so their end
            // can be reached while the bar shows. Risen, that padding showed as a big empty space under the end: it
            // shrinks as they rise, and scrolled to the end the last line stays at the foot of the screen.
            if (body.getHeight() > 0) {
                int room = Math.round(full * (1f - v));
                for (ScrollView s : new ScrollView[] {scroll, lookScroll}) {
                    View l = s.getChildAt(0);
                    if (l.getPaddingBottom() != room) l.setPadding(l.getPaddingLeft(), l.getPaddingTop(), l.getPaddingRight(), room);
                }
            }
            // Out of the way, it takes no touches meant for the status bar above it, nor for the lists risen under it.
            top.setVisibility(v > 0.99f ? INVISIBLE : VISIBLE);
            if (!wide) tabs.setVisibility(v > 0.99f ? INVISIBLE : VISIBLE);
        }

        private LinearLayout.LayoutParams paneParams() {
            return new LinearLayout.LayoutParams(0, -1, 1f);
        }

        /**
         * Wider than tall, as a phone on its side: the look beside the layout, both at once and no tabs. The page was
         * one narrow column in the middle of the screen, with the sides empty and little of it in view.
         */
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            boolean nowWide = w > MeasureSpec.getSize(heightSpec) || large();
            LinearLayout.LayoutParams layoutPane = (LinearLayout.LayoutParams) scroll.getLayoutParams();
            LinearLayout.LayoutParams lookPane = (LinearLayout.LayoutParams) lookScroll.getLayoutParams();
            if (nowWide) {
                // Sharing the width; the lists' padding meets in the middle, which this leaves PANE_GAP between.
                layoutPane.width = lookPane.width = 0;
                layoutPane.weight = lookPane.weight = 1f;
                lookPane.leftMargin = dp(PANE_GAP - 28);
            } else {
                // Each the body's whole width, the look past its right edge, out of view until its tab slides it in.
                layoutPane.width = lookPane.width = dp(PANE_WIDTH - 2 * MARGIN + 28);
                layoutPane.weight = lookPane.weight = 0f;
                lookPane.leftMargin = dp(PANE_GAP);
            }
            if (nowWide != wide) {
                wide = nowWide;
                tabs.setVisibility(wide ? GONE : VISIBLE);
                placeTabs(tabAt.value());
            }
            // On its side drawn at the panel's size, laid out that much larger so it still fills the screen: at full
            // size on a short screen it showed two rows of cells at a time.
            scale = wide ? paneScale : 1f;
            LayoutParams pageAt = (LayoutParams) page.getLayoutParams();
            pageAt.width = wide ? Math.min(Math.round(w / scale), dp(2 * PANE_WIDTH - 2 * MARGIN + PANE_GAP)) : dp(PANE_WIDTH);
            pageAt.height = scale < 1f ? Math.round(MeasureSpec.getSize(heightSpec) / scale) : LayoutParams.MATCH_PARENT;
            page.setPivotX(pageAt.width / 2f);
            page.setPivotY(0f);
            page.setScaleX(scale);
            page.setScaleY(scale);
            super.onMeasure(widthSpec, heightSpec);
        }

        void logFit() {
            if (!active) return;
            int[] me = new int[2], list = new int[2];
            getLocationOnScreen(me);
            scroll.getLocationOnScreen(list);
            View root = getRootView();
            Hook.log("editor fit: editor " + me[1] + " to " + (me[1] + getHeight()) + " of a " + root.getHeight()
                    + " px window, bottom margin " + ((LayoutParams) getLayoutParams()).bottomMargin + ", lists from "
                    + list[1] + " " + scroll.getHeight() + " px tall at scale " + scale + ", layout content "
                    + scroll.getChildAt(0).getHeight() + ", look content " + lookScroll.getChildAt(0).getHeight()
                    + ", panel translation " + Panel.this.getTranslationY() + ", panel height " + Panel.this.getHeight());
        }

        /**
         * How much smaller the page is drawn than laid out. Screen distances, as a finger's from a grid's corner, are
         * divided by it to get the grid's own: undivided, a held cell ran ahead of the finger.
         */
        float scale = 1f;

        /** To a tab: the two panes slide across together, as pages, on the spring the tab's thumb moves on. */
        private void showTab(int t, boolean animate) {
            if (animate) tabAt.to(t);
            else tabAt.snap(t);
            placeTabs(tabAt.value());
        }

        /**
         * The panes at a point between the tabs, 0 the layout and 1 the look. The one leaving fades and sinks back a
         * little as it goes, the one coming rises to full size, and the spring carries both a little past and back.
         */
        private void placeTabs(float v) {
            View[] panes = {scroll, lookScroll};
            int shift = Math.round(v * (((LinearLayout.LayoutParams) scroll.getLayoutParams()).width + dp(PANE_GAP)));
            for (int i = 0; i < panes.length; i++) {
                View pane = panes[i];
                float away = wide ? 0f : Math.min(1f, Math.abs(i - v));
                pane.setTranslationX(wide ? 0f : -shift);
                pane.setAlpha(1f - 0.7f * away);
                pane.setScaleX(1f - 0.06f * away);
                pane.setScaleY(1f - 0.06f * away);
                // A pane wholly out of view is not drawn.
                pane.setVisibility(away < 0.999f ? VISIBLE : INVISIBLE);
            }
        }

        /**
         * Each part has its turn: in from the top bar down, rising into place with a little overshoot; out from the
         * bottom up, lifting away. The panel behind fades the other way. While they move each part is drawn once
         * into a layer and only moved and faded.
         */
        private void applyShown(float v, float velocity) {
            float s = Logic.clamp(v);
            content.setAlpha(1f - s);
            int n = parts.size();
            float step = 0.45f / Math.max(1, n - 1);
            for (int i = 0; i < n; i++) {
                float p = Logic.clamp((v - (active ? i : n - 1 - i) * step) / 0.55f);
                View part = parts.get(i);
                part.setAlpha(p);
                float q = p - 1f;
                // Back easing: past its place and back, so each part lands instead of stopping.
                float landed = active ? 1f + 2.7f * q * q * q + 1.7f * q * q : p;
                part.setTranslationY((active ? dp(32) : -dp(20)) * (1f - landed));
                float size = 0.94f + 0.06f * p;
                part.setScaleX(size);
                part.setScaleY(size);
            }
            boolean moving = velocity != 0f;
            if (moving != layered) {
                layered = moving;
                for (View part : parts) part.setLayerType(moving ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
                content.setLayerType(moving && buttonsLift == 0f ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
            }
            // Hidden under a settled editor, the panel costs nothing to draw.
            content.setVisibility(active && !moving && s >= 1f ? INVISIBLE : VISIBLE);
            if (!active && !moving && v <= 0f) {
                setVisibility(GONE);
                chosenGrid.clear();
                availableGrid.clear();
                blockGrid.clear();
                hiddenGrid.clear();
            }
        }

        private TextView section(Context ctx, String text, int above) {
            TextView t = label(ctx, 14, Color.WHITE, 1);
            t.setText(text);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(dp(4), dp(above), 0, dp(10));
            return t;
        }

        private TextView hint(Context ctx, String text) {
            TextView t = label(ctx, 12, 0x99FFFFFF, 2);
            t.setText(text);
            t.setPadding(dp(4), dp(8), 0, dp(8));
            return t;
        }

        /**
         * A named slider on the look page, from 0 at its left to 1 at its right, its name showing where it is: from at
         * its left to to at its right, as a percentage unless a unit is given.
         */
        private SeekLine tuneLine(Context ctx, LinearLayout into, String name, float from, float to, Slider.Listener change) {
            SeekLine line = new SeekLine(ctx);
            line.readout = hint(ctx, name);
            line.name = name;
            line.from = from;
            line.to = to;
            into.addView(line.readout);
            line.setContentDescription(name);
            line.listener = (value, finished) -> guard(() -> change.onChange(value, finished));
            into.addView(line, new LinearLayout.LayoutParams(-1, dp(28)));
            return line;
        }

        /**
         * Glass shapes over what lies behind the shade, as on the panel: a tile off and one on, a card and a slider's
         * track. The rest of the editor shows no background, so the rim, frost and colour could not be seen there.
         */
        private View preview(Context ctx) {
            LinearLayout row = horizontal(ctx);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClipChildren(false);
            row.setPadding(0, dp(8), 0, dp(10));
            previewOff = new Disc(ctx, dp(22));
            previewOff.setClickable(false);
            previewOff.icon.setImageDrawable(Icons.of(Icons.WIFI));
            previewOn = new Disc(ctx, dp(22));
            previewOn.setClickable(false);
            previewOn.icon.setImageDrawable(Icons.of(Icons.BLUETOOTH));
            previewOn.level.snap(1f);
            LinearLayout.LayoutParams discParams = new LinearLayout.LayoutParams(dp(54), dp(54));
            discParams.rightMargin = dp(12);
            row.addView(previewOff, discParams);
            row.addView(previewOn, new LinearLayout.LayoutParams(discParams));
            View card = new View(ctx);
            card.setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f));
            row.addView(card, new LinearLayout.LayoutParams(0, dp(54), 1f));
            View track = new View(ctx);
            track.setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
            LinearLayout.LayoutParams trackParams = new LinearLayout.LayoutParams(dp(30), dp(54));
            trackParams.leftMargin = dp(12);
            row.addView(track, trackParams);
            Glass.previewRoot = row;
            return row;
        }

        /** The sliders at the chosen glass's adjustments; none for no glass. */
        private void showTunes() {
            boolean has = Glass.look <= Glass.OPAQUE;
            tuneBox.setVisibility(has ? VISIBLE : GONE);
            plainTitle.setVisibility(Glass.look == Glass.PLAIN ? VISIBLE : GONE);
            plainChoice.setVisibility(Glass.look == Glass.PLAIN ? VISIBLE : GONE);
            if (!has) return;
            for (int i = 0; i < Glass.TUNES; i++) {
                float[] range = Glass.TUNE_RANGE[i];
                tuneLines[i].set((Glass.tune[Glass.look][i] - range[0]) / (range[1] - range[0]));
            }
        }

        /** The picked colour's rows while Custom is chosen, the sliders where it is, and the preview's lit tile in it. */
        private void showColour() {
            colourRows.setVisibility(draftIconMode == ICONS_CUSTOM ? VISIBLE : GONE);
            int colour = Color.HSVToColor(draftHsv);
            ((GradientDrawable) swatch.getBackground()).setColor(colour);
            hueLine.set(draftHsv[0] / 360f);
            satLine.set(draftHsv[1]);
            valLine.set((draftHsv[2] - 0.25f) / 0.75f);
            for (SeekLine l : new SeekLine[] {hueLine, satLine, valLine}) l.light(colour);
            previewOn.accent(draftIconMode == ICONS_CUSTOM ? colour : draftIconMode == ICONS_SYSTEM
                    ? getContext().getColor(android.R.color.system_accent1_600) : ACTIVE_BLUE);
        }

        private void pickColour(int part, float value) {
            draftHsv[part] = value;
            showColour();
        }

        private TextView pill(Context ctx, String text, float sp, boolean lit) {
            TextView b = label(ctx, sp, Color.WHITE, 1);
            b.setText(text);
            b.setGravity(Gravity.CENTER);
            b.setIncludeFontPadding(false);
            b.setBackground(new Glass(-1, GLASS_CARD_ON, GLASS_DISC_ON, 0.5f, 0.5f));
            spring(b, litLevel, Logic.Spring.FLOOD).snap(lit ? 1f : 0f);
            squish(b);
            return b;
        }

        /** Shown at once on the editor itself; the panel takes it on Done. */
        private void setLook(int look) {
            draftLook = look;
            lookChoice.choose(look, true);
            Glass.look = look;
            showTunes();
            redraw(this);
        }

        /** Shown at once behind the editor, as the look is; kept on Done. */
        private void setBlur(int choice) {
            blurChoice.choose(choice, true);
            blurBox.setVisibility(choice == BLUR_CUSTOM ? VISIBLE : GONE);
            blurLine.set(blurCustom / BLUR_CUSTOM_MAX);
            if (choice == blur) return;
            blur = choice;
            reblur();
        }

        void open() {
            FreeformLayoutHelper.beforeEditorOpen(Panel.this);
            Object host = Hook.host;
            if (host == null || active) return;
            active = true;
            before = new ArrayList<>();
            for (Object o : (List<?>) XposedHelpers.callMethod(host, "getSpecs")) before.add(specOf(o));
            live = new HashMap<>();
            for (Object t : hostTiles()) {
                live.put((String) XposedHelpers.callMethod(t, "getTileSpec"), t);
            }
            fixed.clear();
            // Kept as they are and not shown: the cards' own tiles, and tiles that cannot show, which the panel
            // leaves out too.
            for (String spec : before) {
                if (Logic.kind(spec) != Logic.OTHER || !shows(spec)) fixed.add(spec);
            }
            fill(host, before, layout, places, pins);
            lookBefore = Glass.look;
            draftLook = Glass.look;
            lookChoice.choose(draftLook, false);
            blurBefore = blur;
            blurCustomBefore = blurCustom;
            blurChoice.choose(blur, false);
            blurBox.setVisibility(blur == BLUR_CUSTOM ? VISIBLE : GONE);
            blurLine.set(blurCustom / BLUR_CUSTOM_MAX);
            draftRows = tileRows;
            rowsChoice.choose(tileRows - 1, false);
            draftIconMode = iconMode;
            iconChoice.choose(iconMode, false);
            Color.colorToHSV(customColour, draftHsv);
            draftHsv[2] = Math.max(0.25f, draftHsv[2]);
            showColour();
            tuneBefore = new float[3][];
            for (int l = 0; l < 3; l++) tuneBefore[l] = Glass.tune[l].clone();
            plainBefore = Glass.plainColour;
            plainChoice.choose(plainBefore, false);
            showTunes();
            jellyBefore = Slider.jelly;
            jellyLine.set(Slider.jelly / Slider.JELLY_MAX);
            draftSwipe = PageSwipe.moveRows;
            swipeChoice.choose(draftSwipe ? 0 : 1, false);
            draftNames = tileNames;
            namesChoice.choose(tileNames ? 0 : 1, false);
            draftNotif = Hook.notifGlass;
            notifChoice.choose(draftNotif ? 1 : 0, false);
            draftFooter = Hook.footerGlass;
            footerChoice.choose(draftFooter ? 1 : 0, false);
            tab = 0;
            tabs.choose(0, false);
            showTab(0, false);
            headerAway.snap(0f);
            placeHeader(0f);
            lastSeen = 0;
            scroll.scrollTo(0, 0);
            lookScroll.scrollTo(0, 0);
            page.setPadding(dp(MARGIN), headerPadding, dp(MARGIN), dp(16));
            // Built first, then moved: building the cells takes a moment, which shows as a wait, never as a stutter.
            if (getVisibility() != VISIBLE) shown.snap(0f);
            setVisibility(VISIBLE);
            shown.to(1f);
            FreeformLayoutHelper.afterEditorOpen(Panel.this, this);
        }

        /**
         * The grids for a tile list and a layout of the cards: the panel's own as the editor opens, the defaults on a
         * reset. The card tiles in the list are left out; they stay as they are.
         */
        private void fill(Object host, List<String> specs, String order, String at, Map<String, int[]> among) {
            // A close still running has not emptied its grids yet.
            chosenGrid.clear();
            availableGrid.clear();
            blockGrid.clear();
            hiddenGrid.clear();
            Set<String> listed = new HashSet<>();
            List<String> pinned = new ArrayList<>();
            for (String spec : specs) {
                listed.add(spec);
                listed.add(samsungSpec(spec));
                if (Logic.kind(spec) != Logic.OTHER || !shows(spec)) continue;
                if (among.containsKey(spec)) pinned.add(spec);
                else addCell(chosenGrid, spec);
            }
            List<String> extra = new ArrayList<>();
            for (String spec : candidates(host)) {
                String samsung = samsungSpec(spec);
                boolean known = listed.contains(spec) || listed.contains(samsung);
                listed.add(spec);
                listed.add(samsung);
                if (!known) extra.add(spec);
            }
            // The tiles that can be added come in once the editor has moved in, a few a frame: Samsung making each one
            // it does not run was most of the wait after the pencil, and the opening stuttered under it.
            int fill = ++fills;
            tilesHint.setVisibility(GONE);
            allIn.setVisibility(GONE);
            Runnable more = new Runnable() {
                int next;
                @Override public void run() {
                    if (fill != fills || !active) return;
                    long start = SystemClock.uptimeMillis();
                    while (next < extra.size() && SystemClock.uptimeMillis() - start < 8) {
                        String spec = extra.get(next++);
                        if (usable(host, spec) && shows(spec)) addCell(availableGrid, spec);
                    }
                    if (next < extra.size()) postOnAnimation(() -> guard(this));
                    else showAddHints();
                }
            };
            postDelayed(() -> guard(more), EDITOR_SETTLE_MS);
            int[][] size = Logic.sizes(at, order);
            int[][] where = Logic.spots(at, order, 4);
            List<int[]> cardSpots = new ArrayList<>();
            List<Integer> cardRows = new ArrayList<>();
            int tilesWanted = Integer.MAX_VALUE;
            for (int i = 0; i < order.length(); i++) {
                // The tile pages are one bar here, a row high, at the row they go in at among the cards.
                if (order.charAt(i) == Logic.TILES) {
                    tilesWanted = where[i][1];
                    continue;
                }
                blockGrid.addCell(blockCell(order.charAt(i), size[0][i], size[1][i]), blockGrid.order.size());
                cardSpots.add(where[i]);
                cardRows.add(size[1][i]);
            }
            int cardCount = cardSpots.size();
            List<View> pinCells = new ArrayList<>();
            for (String spec : pinned) {
                View cell = pinCell(spec);
                if (cell == null) continue;
                pinCells.add(cell);
                cardSpots.add(among.get(spec));
                cardRows.add(Logic.pinSize(among.get(spec))[1]);
            }
            int[] tall = new int[cardRows.size()];
            for (int i = 0; i < tall.length; i++) tall[i] = cardRows.get(i);
            // Closed up with the tiles put among the cards, as the panel closes them: see Logic.liftWith.
            int[][] closed = Logic.liftWith(cardSpots.toArray(new int[0][]), tall, tilesWanted);
            int[][] lifted = java.util.Arrays.copyOf(closed, tall.length);
            int tilesAt = Logic.tilesRow(lifted, tall, closed[tall.length][1]);
            // Below the tile pages, a row further down for their bar.
            int[][] moved = Logic.below(lifted, tilesAt, 1);
            blockGrid.addCell(tilesCell(), blockGrid.order.size());
            int[][] placed = java.util.Arrays.copyOf(moved, cardCount + 1);
            placed[cardCount] = new int[] {0, tilesAt};
            blockGrid.spots = placed;
            for (int i = 0; i < pinCells.size(); i++) blockGrid.addCell(pinCells.get(i), 0, moved[cardCount + i]);
            for (char c : Logic.COMPONENTS.toCharArray()) {
                if (order.toLowerCase(Locale.ROOT).indexOf(c) >= 0) continue;
                View cell = blockCell(c, Logic.spanW(c), Logic.spanH(c));
                glyph(cell, false);
                hiddenGrid.addCell(cell, hiddenGrid.order.size());
            }
            cardsHint.setVisibility(hiddenGrid.order.isEmpty() ? GONE : VISIBLE);
        }

        /** Each fill of the grids, so tiles still coming in for an earlier one are dropped. */
        private int fills;

        /** Each kind of thing to add is named only while there is some; with nothing left, it says so. */
        private void showAddHints() {
            cardsHint.setVisibility(hiddenGrid.order.isEmpty() ? GONE : VISIBLE);
            tilesHint.setVisibility(availableGrid.order.isEmpty() ? GONE : VISIBLE);
            allIn.setVisibility(hiddenGrid.order.isEmpty() && availableGrid.order.isEmpty() ? VISIBLE : GONE);
        }

        /** What a tile pages' bar is tagged: its letter, four cells wide and one high. */
        private final String TILES_TAG = "" + Logic.TILES + "41";

        /**
         * The tile pages, as one bar across the cards' grid, so they can be dragged up or down among the cards. They are
         * always in the panel, so the bar has no badge, and its size is the tiles', so no resize either.
         */
        private View tilesCell() {
            Context ctx = getContext();
            FrameLayout cell = new FrameLayout(ctx);
            cell.setTag(TILES_TAG);
            cell.setContentDescription(word("tiles"));
            cell.setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f));
            LinearLayout inside = horizontal(ctx);
            inside.setGravity(Gravity.CENTER);
            // Four small discs, a row of tiles, and the name.
            for (int i = 0; i < 4; i++) {
                View d = new View(ctx);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(0x80FFFFFF);
                d.setBackground(g);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(12), dp(12));
                p.leftMargin = p.rightMargin = dp(3);
                inside.addView(d, p);
            }
            TextView name = label(ctx, 12, Color.WHITE, 1);
            name.setText(word("tiles"));
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-2, -2);
            nameParams.leftMargin = dp(10);
            inside.addView(name, nameParams);
            cell.addView(inside, new FrameLayout.LayoutParams(-1, -1));
            wire(cell);
            return cell;
        }

        private boolean isTiles(View cell) {
            return TILES_TAG.equals(cell.getTag());
        }

        /** The name of a card or slider, as the editor shows it. */
        private String nameOf(char c) {
            int at = Logic.COMPONENTS.indexOf(Character.toLowerCase(c));
            return word(new String[] {"wifi", "bluetooth", "media", "brightness", "volume", "sound_modes", "mobile_data"}[at]);
        }

        /**
         * A card or slider as a small copy of itself, at its size, with a badge on one corner and a resize arrow on
         * the other. Its tag is its letter, then its width and height in cells.
         */
        private View blockCell(char c, int wide, int tall) {
            Context ctx = getContext();
            FrameLayout cell = new FrameLayout(ctx);
            cell.setClipChildren(false);
            cell.setTag("" + c + wide + tall);
            cell.setContentDescription(nameOf(c));
            cell.addView(face(c), new FrameLayout.LayoutParams(-1, -1));
            // In the cell's corner, on the card's rounded corner: hanging out past the cell, the left column's badges
            // were cut in half whatever around them was set not to clip.
            cell.addView(badge(ctx, cell), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP | Gravity.START));
            addHandle(ctx, cell);
            wire(cell);
            return cell;
        }

        /** The resize arrow in a cell's corner, and the same resize for screen readers. */
        private void addHandle(Context ctx, FrameLayout cell) {
            // Only drawn: TileGrid takes a tap there as a resize, so holding the corner still drags, as anywhere else.
            View handle = new ResizeHandle(ctx);
            handle.setTag(HANDLE);
            handle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            // Inside the cell, as the badge: past its edge it could be cut off.
            cell.addView(handle, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.BOTTOM | Gravity.END));
            // The same resize for screen readers, which cannot aim at the corner.
            cell.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    if (host.getParent() == blockGrid) {
                        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(RESIZE_ACTION, word("resize")));
                    }
                }

                @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                    if (action != RESIZE_ACTION) return super.performAccessibilityAction(host, action, args);
                    guard(() -> resize(host));
                    return true;
                }
            });
        }

        /** A small copy of the card or slider, which fits itself to any size it is given. */
        private View face(char c) {
            Context ctx = getContext();
            char id = Character.toLowerCase(c);
            if (id == 'l' || id == 'v') return new SliderFace(ctx, id == 'l');
            if (id == 'm') return new MediaFace(ctx);
            Disc disc = new Disc(ctx, dp(16));
            disc.setClickable(false);
            if (id == 's') {
                // Sound modes shows the ring mode it is in, lit, as the panel's pill does.
                disc.icon.setImageDrawable(Icons.of(Icons.BELL_BODY + Icons.BELL_CLAPPER));
                disc.level.snap(1f);
            } else {
                int kind = id == 'w' ? Logic.WIFI : id == 'b' ? Logic.BLUETOOTH : Logic.MOBILE_DATA;
                for (Map.Entry<String, Object> e : live.entrySet()) {
                    if (Logic.kind(e.getKey()) != kind) continue;
                    disc.style(e.getKey());
                    try {
                        bindings.add(new Bound(e.getValue(), state -> disc.render(state, false)));
                    } catch (ClassNotFoundException ex) {
                        throw new IllegalStateException(ex);
                    }
                    break;
                }
            }
            return new CardFace(ctx, disc, nameOf(c));
        }

        /** A tap on the corner, or a screen reader's resize: the next size along; the others glide aside. */
        private void resize(View cell) {
            String tag = (String) cell.getTag();
            int[] next = Logic.nextSize(tag.charAt(0), tag.charAt(1) - '0', tag.charAt(2) - '0');
            setSize(cell, next[0], next[1]);
        }

        /**
         * Gives a card or slider a new size in cells; whatever it now covers moves aside. Its copy fits itself. It grows
         * or shrinks there from the size it was seen at, tapped or dragged by its corner.
         */
        void setSize(View cell, int wide, int tall) {
            String tag = (String) cell.getTag();
            boolean same = tag.charAt(1) - '0' == wide && tag.charAt(2) - '0' == tall;
            float seenW = cell.getWidth() * cell.getScaleX(), seenH = cell.getHeight() * cell.getScaleY();
            cell.setTag("" + tag.charAt(0) + wide + tall);
            if (!same) growFrom(cell, seenW, seenH);
            blockGrid.settle(cell);
        }

        /** Keys for a resize under way on a cell: its waiting layout listener, and which resize is the latest. */
        private static final int GROW_LISTENER = 0x7e000004;
        private static final int GROW_TURN = 0x7e000005;

        /**
         * From the size it was seen at to its new one once laid out there, from its kept top left corner, past and
         * back as a liquid does. Dragged by its corner it jumped to each new size: only a tap had this, and it was
         * set up where the drag never went. A new size while one is under way takes over from where it is seen.
         */
        private void growFrom(View cell, float seenW, float seenH) {
            Object waiting = cell.getTag(GROW_LISTENER);
            if (waiting instanceof View.OnLayoutChangeListener) cell.removeOnLayoutChangeListener((View.OnLayoutChangeListener) waiting);
            int oldW = cell.getWidth(), oldH = cell.getHeight();
            Object turn = new Object();
            cell.setTag(GROW_TURN, turn);
            View.OnLayoutChangeListener grow = new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    if (r - l == oldW && b - t == oldH) return;
                    v.removeOnLayoutChangeListener(this);
                    v.setTag(GROW_LISTENER, null);
                    v.setPivotX(0f);
                    v.setPivotY(0f);
                    spring(v, View.SCALE_X, Logic.Spring.BOUNCY).snap(seenW / Math.max(1, r - l));
                    spring(v, View.SCALE_Y, Logic.Spring.BOUNCY).snap(seenH / Math.max(1, b - t));
                    scaleTo(v, 1f, Logic.Spring.BOUNCY);
                    // Back to its middle once landed, where a lift or a press scales it from; not if resized again.
                    v.postDelayed(() -> {
                        if (v.getTag(GROW_TURN) != turn) return;
                        v.setPivotX(v.getWidth() / 2f);
                        v.setPivotY(v.getHeight() / 2f);
                    }, 600);
                }
            };
            cell.setTag(GROW_LISTENER, grow);
            cell.addOnLayoutChangeListener(grow);
        }

        /** The round − or + in an item's corner, as ColorOS marks what can be removed or added: grey or blue. */
        private TextView badge(Context ctx, View cell) {
            TextView b = label(ctx, 16, Color.WHITE, 1);
            b.setTag(BADGE);
            b.setText("−");
            b.setGravity(Gravity.CENTER);
            b.setIncludeFontPadding(false);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(BADGE_REMOVE);
            dot.setStroke(dp(1), 0x40FFFFFF);
            b.setBackground(dot);
            b.setContentDescription(word("remove"));
            b.setOnClickListener(v -> guard(() -> move(cell)));
            return b;
        }

        private void glyph(View cell, boolean inPanel) {
            TextView b = cell.findViewWithTag(BADGE);
            if (b == null) return;
            // Out of the panel all but its badge is faded: lit by its state, a tile not in it looked like one in it.
            for (View v = b; v != cell; v = (View) v.getParent()) {
                ViewGroup holder = (ViewGroup) v.getParent();
                for (int i = 0; i < holder.getChildCount(); i++) {
                    if (holder.getChildAt(i) != v) holder.getChildAt(i).setAlpha(inPanel ? 1f : 0.4f);
                }
            }
            b.setText(inPanel ? "−" : "+");
            b.setContentDescription(word(inPanel ? "remove" : "add"));
            ((GradientDrawable) b.getBackground()).setColor(inPanel ? BADGE_REMOVE : ACTIVE_BLUE);
            // Sizes are set in the panel; a removed card keeps its size for when it comes back.
            View handle = cell.findViewWithTag(HANDLE);
            if (handle != null) handle.setVisibility(inPanel ? VISIBLE : GONE);
        }

        private void wire(View cell) {
            cell.setOnClickListener(v -> guard(() -> {
                ViewParent parent = v.getParent();
                if (parent == hiddenGrid || parent == availableGrid) move(v);
            }));
            cell.setOnTouchListener((v, e) -> {
                ViewParent parent = v.getParent();
                return parent instanceof TileGrid && ((TileGrid) parent).drag(v, e);
            });
        }

        /**
         * Samsung's own default list, plus the stock list when this build has one: Samsung's, as its own editor reads
         * it. The AOSP one names the same tiles again under AOSP specs, "dnd" beside Samsung's "Dnd", "battery" beside
         * its "BatteryMode", and the editor showed two of each.
         */
        private List<String> candidates(Object host) {
            List<String> out = defaults(host);
            List<String> stock = specList("sec_quick_settings_tiles_stock");
            out.addAll(stock.isEmpty() ? specList("quick_settings_tiles_stock") : stock);
            out.addAll(appTiles());
            return out;
        }

        /**
         * Every app's own tile, as Samsung's editor finds them: each service offering a quick settings tile, bound only
         * by the system, and not one for DeX alone. NFC, Dolby Atmos and others are such tiles, and were missing.
         */
        private List<String> appTiles() {
            List<String> out = new ArrayList<>();
            guard(() -> {
                for (android.content.pm.ResolveInfo r : getContext().getPackageManager().queryIntentServices(
                        new Intent("android.service.quicksettings.action.QS_TILE"), android.content.pm.PackageManager.GET_META_DATA)) {
                    android.content.pm.ServiceInfo s = r.serviceInfo;
                    if (!"android.permission.BIND_QUICK_SETTINGS_TILE".equals(s.permission)) continue;
                    if (s.metaData != null && s.metaData.getBoolean("android.service.quicksettings.SEM_DEFAULT_TILE_DEXMODE_ONLY")) continue;
                    out.add("custom(" + new android.content.ComponentName(s.packageName, s.name).flattenToShortString() + ")");
                }
            });
            return out;
        }

        /**
         * A tile's spec as Samsung keeps it: its own names for some app tiles, as BatteryMode for the battery app's, are
         * that app's service. Compared this way, the same tile listed under both names shows once.
         */
        private String samsungSpec(String spec) {
            Object converted = quiet(() -> XposedHelpers.callStaticMethod(XposedHelpers.findClass(
                    Hook.SUI + ".qs.pipeline.data.repository.TileNameConverter", getContext().getClassLoader()),
                    "toTileSpec", getResources(), spec));
            return converted instanceof String ? (String) converted : spec;
        }

        /** Samsung's default tiles, as a fresh phone has them: from Samsung, or else from where Samsung reads them. */
        private List<String> defaults(Object host) {
            List<String> out = new ArrayList<>();
            guard(() -> {
                for (Object o : (List<?>) XposedHelpers.callMethod(host, "getDefaultTileList")) out.add(specOf(o));
            });
            if (out.isEmpty()) out.addAll(specList("sec_quick_settings_tiles_default"));
            return out;
        }

        /** A list of tile specs SystemUI keeps as one string, empty if this build has none by that name. */
        private List<String> specList(String name) {
            List<String> out = new ArrayList<>();
            int id = getResources().getIdentifier(name, "string", "com.android.systemui");
            if (id != 0) {
                for (String s : getResources().getString(id).split(",")) out.add(s.trim());
            }
            return out;
        }

        /**
         * A tile that can show: Samsung's tile says it is available, and another app's tile, custom(package/service),
         * still has its service, as Samsung's own editor checks. Samsung's lists name its apps' tiles whether or not
         * the phone has them, and those came up as blank circles named by their spec.
         */
        private boolean shows(String spec) {
            if (spec.startsWith("custom(") && spec.endsWith(")")) {
                android.content.ComponentName c = android.content.ComponentName.unflattenFromString(spec.substring(7, spec.length() - 1));
                if (c == null) return false;
                try {
                    // Without MATCH_DISABLED_COMPONENTS a turned-off service counts as missing too.
                    getContext().getPackageManager().getServiceInfo(c, 0);
                } catch (Exception e) {
                    return false;
                }
                if (Boolean.FALSE.equals(quiet(() -> XposedHelpers.callMethod(Hook.host, "isAvailableCustomTile", spec)))) return false;
            }
            Object tile = tileFor(spec);
            return tile != null && !Boolean.FALSE.equals(quiet(() -> XposedHelpers.callMethod(tile, "isAvailable")));
        }

        /** A tile this phone can show: not unsupported here, nor hidden by Knox. */
        private boolean usable(Object host, String spec) {
            return !spec.isEmpty() && Logic.kind(spec) == Logic.OTHER
                    && !Boolean.TRUE.equals(quiet(() -> XposedHelpers.callMethod(host, "isUnsupportedTile", spec)))
                    && !Boolean.TRUE.equals(quiet(() -> XposedHelpers.callMethod(host, "shouldBeHiddenByKnox", spec)));
        }

        /**
         * Everything back as it first was, in the editor only: the cards, sliders and tiles in their default places,
         * Samsung's default tiles and nothing added since, and the look, blur, rows and icon colours. Done keeps it and
         * Cancel undoes it.
         */
        private void reset() {
            Object host = Hook.host;
            if (host == null || !active) return;
            List<String> specs = new ArrayList<>(fixed);
            for (String spec : defaults(host)) {
                if (!specs.contains(spec) && usable(host, spec)) specs.add(spec);
            }
            // No default list from Samsung: the tiles stay as they are, not all taken out.
            if (specs.size() == fixed.size()) specs = before;
            String[] fresh = Logic.withTiles(Logic.COMPONENTS, null);
            fill(host, specs, fresh[0], fresh[1], new HashMap<>());
            resetLook();
            scroll.smoothScrollTo(0, 0);
        }

        /** The Look tab's choices back as they first were, the layout and tiles left as they are. Done keeps it. */
        private void resetLook() {
            if (!active) return;
            // The same defaults a first start reads when nothing is saved.
            setLook(Glass.LIQUID);
            blurCustom = 1f;
            setBlur(1);
            draftRows = 3;
            rowsChoice.choose(2, true);
            draftIconMode = ICONS_COLOROS;
            iconChoice.choose(0, true);
            showColour();
            draftNames = true;
            namesChoice.choose(0, true);
            draftSwipe = false;
            swipeChoice.choose(0, true);
            for (float[] row : Glass.tune) java.util.Arrays.fill(row, 1f);
            Glass.plainColour = Glass.PLAIN_AUTO;
            plainChoice.choose(Glass.PLAIN_AUTO, true);
            showTunes();
            Slider.jelly = 1f;
            jellyLine.set(1f / Slider.JELLY_MAX);
            draftNotif = false;
            notifChoice.choose(0, true);
            draftFooter = false;
            footerChoice.choose(0, true);
            redraw(this);
            lookScroll.smoothScrollTo(0, 0);
        }

        private Object quiet(java.util.concurrent.Callable<Object> call) {
            try {
                return call.call();
            } catch (Throwable t) {
                return null;
            }
        }

        private void addCell(TileGrid grid, String spec) {
            addCell(grid, spec, grid.order.size());
        }

        /** Samsung's tile for a spec: the running one, or one made for the editor and destroyed as it closes. */
        private Object tileFor(String spec) {
            Object tile = live.get(spec);
            if (tile == null) {
                tile = quiet(() -> XposedHelpers.callMethod(Hook.host, "createTile", spec));
                if (tile == null) return null;
                created.add(tile);
                Object made = tile;
                guard(() -> XposedHelpers.callMethod(made, "refreshState"));
            }
            return tile;
        }

        private void addCell(TileGrid grid, String spec, int index) {
            Object tile = tileFor(spec);
            if (tile == null) return;
            Context ctx = getContext();
            FrameLayout cell = new FrameLayout(ctx);
            cell.setClipChildren(false);
            cell.setTag(spec);
            LinearLayout inner = new LinearLayout(ctx);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setGravity(Gravity.CENTER_HORIZONTAL);
            inner.setClipChildren(false);
            FrameLayout discFrame = new FrameLayout(ctx);
            discFrame.setClipChildren(false);
            Disc disc = new Disc(ctx, dp(TILE_ICON));
            disc.setClickable(false);
            disc.style(spec);
            discFrame.addView(disc, new FrameLayout.LayoutParams(-1, -1));
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP | Gravity.START);
            badgeParams.leftMargin = -dp(3);
            badgeParams.topMargin = -dp(3);
            discFrame.addView(badge(ctx, cell), badgeParams);
            inner.addView(discFrame, new LinearLayout.LayoutParams(dp(TILE_DISC), dp(TILE_DISC)));
            // Set as the panel's tile names are: larger and further down, two lines ran past the row and were cut in
            // half by the next row's discs.
            TextView name = label(ctx, 10f, Color.WHITE, 2);
            name.setGravity(Gravity.CENTER_HORIZONTAL);
            name.setIncludeFontPadding(false);
            name.setText(spec);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(3);
            inner.addView(name, p);
            cell.addView(inner, new FrameLayout.LayoutParams(-1, -1));
            try {
                bindings.add(new Bound(tile, state -> {
                    disc.render(state, false);
                    CharSequence label = text(state, "label");
                    if (!TextUtils.isEmpty(label)) setTextIfChanged(name, label);
                }));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            wire(cell);
            glyph(cell, grid.reorder);
            grid.addCell(cell, index);
        }

        /** A tile among the cards: its disc in one cell, as on the panel. Its tag reads as a card's, one by one. */
        private View pinCell(String spec) {
            Object tile = tileFor(spec);
            if (tile == null) return null;
            Context ctx = getContext();
            FrameLayout cell = new FrameLayout(ctx);
            cell.setClipChildren(false);
            int[] size = Logic.pinSize(pins.get(spec));
            cell.setTag("" + PIN + size[0] + size[1]);
            cell.setTag(PIN_SPEC, spec);
            Disc disc = new Disc(ctx, dp(16));
            disc.setClickable(false);
            disc.style(spec);
            CardFace face = new CardFace(ctx, disc, "");
            face.setBackground(null);
            face.fill = true;
            cell.addView(face, new FrameLayout.LayoutParams(-1, -1));
            cell.addView(badge(ctx, cell), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP | Gravity.START));
            // Any tile among the cards can be made bigger, as a card: two wide, two high and so on.
            addHandle(ctx, cell);
            try {
                bindings.add(new Bound(tile, state -> {
                    disc.render(state, false);
                    cell.setContentDescription(text(state, "label"));
                    CharSequence label = text(state, "label");
                    if (!TextUtils.isEmpty(label)) setTextIfChanged(face.name, label);
                }));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            wire(cell);
            return cell;
        }

        private boolean isPin(View cell) {
            return cell.getTag(PIN_SPEC) != null;
        }

        /**
         * Over the cards, where a tile is put among them. A row below them counted too, but the tiles' list starts 16
         * units under the cards, so a tile moved within its first row was put among the cards: they then looked like
         * extra rows of tiles that no choice of rows took away.
         */
        boolean overBlocks(float rawY) {
            int[] at = new int[2];
            blockGrid.getLocationOnScreen(at);
            return FreeformLayoutHelper.filterOverBlocks(rawY < at[1] + blockGrid.getHeight() * scale, this);
        }

        /**
         * A held cell let go of somewhere else on the page: a tile over the cards goes among them, one among them
         * let go of lower goes back to the tiles or out, and anything over the other part goes in or out. Done once
         * the touch has ended, since taking the cell out of its grid during it would cancel it. False if it stays.
         */
        boolean drop(TileGrid from, View cell, float rawX, float rawY) {
            // The tile pages stay in the panel, wherever they are let go.
            if (isTiles(cell)) return false;
            float[] finger = {rawX, rawY};
            Runnable work = null;
            if ((from == chosenGrid || from == availableGrid) && overBlocks(rawY)) {
                work = () -> pin(cell, finger);
            } else if (from == blockGrid && isPin(cell)) {
                if (!overBlocks(rawY)) work = () -> unpin(cell, across(from, rawY) ? availableGrid : chosenGrid, finger);
            } else if (across(from, rawY)) {
                work = () -> move(cell, finger);
            }
            if (work == null) return false;
            Runnable run = work;
            post(() -> guard(run));
            return true;
        }

        /** A tile from the list into the cards' grid, at the free cell nearest the finger. */
        private void pin(View cell, float[] finger) {
            if (!(cell.getParent() instanceof TileGrid)) return;
            View pinned = pinCell((String) cell.getTag());
            if (pinned == null) return;
            ((TileGrid) cell.getParent()).removeCell(cell);
            glyph(pinned, true);
            int[] spot = blockGrid.cellAt(finger[0], finger[1]);
            blockGrid.addCell(pinned, 0, spot);
            // Exactly where it was let go, the cards there moving down: the nearest free cell put it elsewhere, so two
            // tiles could not go above the media card or the sliders.
            blockGrid.placeAt(pinned, spot);
            showAddHints();
            popIn(pinned);
        }

        /** A tile from among the cards back to the list, where the finger let go, or out of the panel. */
        private void unpin(View cell, TileGrid to, float[] finger) {
            if (!(cell.getParent() instanceof TileGrid)) return;
            String spec = (String) cell.getTag(PIN_SPEC);
            blockGrid.removeCell(cell);
            int[] spot = finger == null || !to.reorder ? null : to.cellAt(finger[0], finger[1]);
            int index = Math.min(to.order.size(), spot == null ? to.order.size() : spot[1] * to.columns + spot[0]);
            addCell(to, spec, index);
            showAddHints();
            if (index < to.order.size()) popIn(to.order.get(index));
        }

        private void popIn(View cell) {
            spring(cell, View.SCALE_X, Logic.Spring.BOUNCY).snap(0.7f);
            spring(cell, View.SCALE_Y, Logic.Spring.BOUNCY).snap(0.7f);
            scaleTo(cell, 1f, Logic.Spring.BOUNCY);
        }

        private void move(View cell) {
            move(cell, null);
        }

        /**
         * Between the panel and what can be added, for tiles, cards and sliders alike: a tap on its badge puts it at the
         * end, and one let go of over the other part goes where the finger let go. It flies from where it was to its
         * new place, so it is clear where it went, and lands with a pop.
         */
        void move(View cell, float[] finger) {
            // The editor may have closed and emptied its grids before a drop came through.
            if (!(cell.getParent() instanceof TileGrid) || isTiles(cell)) return;
            if (isPin(cell)) {
                unpin(cell, availableGrid, null);
                return;
            }
            TileGrid from = (TileGrid) cell.getParent();
            TileGrid to = from == chosenGrid ? availableGrid : from == availableGrid ? chosenGrid
                    : from == blockGrid ? hiddenGrid : blockGrid;
            // Its centre as seen, which its scale, held up or pressed, does not move.
            int[] was = new int[2];
            cell.getLocationOnScreen(was);
            float wasX = was[0] + cell.getWidth() * cell.getScaleX() / 2f, wasY = was[1] + cell.getHeight() * cell.getScaleY() / 2f;
            from.removeCell(cell);
            int[] spot = finger == null ? null : to.cellAt(finger[0], finger[1]);
            to.addCell(cell, spot != null ? spot[1] * to.columns + spot[0] : to.reorder ? to.order.size() : 0, spot);
            glyph(cell, to.reorder);
            showAddHints();
            // Over the other lines of the page while it flies.
            from.setTranslationZ(0f);
            to.setTranslationZ(dp(1));
            cell.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    // addCell first lays it out empty, so it cannot glide in from its spot in the other grid.
                    if (r - l == 0) return;
                    v.removeOnLayoutChangeListener(this);
                    int[] now = new int[2];
                    v.getLocationOnScreen(now);
                    float nowX = now[0] + v.getWidth() * v.getScaleX() / 2f, nowY = now[1] + v.getHeight() * v.getScaleY() / 2f;
                    Motion.Value x = spring(v, View.TRANSLATION_X, Logic.Spring.REVEAL);
                    Motion.Value y = spring(v, View.TRANSLATION_Y, Logic.Spring.REVEAL);
                    // Screen distances, in the page's own size.
                    x.snap((wasX - nowX) / scale + v.getTranslationX());
                    y.snap((wasY - nowY) / scale + v.getTranslationY());
                    x.to(0f);
                    y.to(0f);
                }
            });
            spring(cell, View.SCALE_X, Logic.Spring.BOUNCY).snap(0.7f);
            spring(cell, View.SCALE_Y, Logic.Spring.BOUNCY).snap(0.7f);
            scaleTo(cell, 1f, Logic.Spring.BOUNCY);
        }

        /**
         * Whether a point on screen is over the other part of the page from this grid: the panel's part, which ends
         * under its tiles, or what can be added, below it.
         */
        boolean across(TileGrid grid, float rawY) {
            int[] at = new int[2];
            chosenGrid.getLocationOnScreen(at);
            boolean below = rawY > at[1] + (chosenGrid.getHeight() + dp(12)) * scale;
            return (grid == blockGrid || grid == chosenGrid) == below;
        }

        private TileGrid edgeGrid;
        private View edgeCell;
        private float edgeX;
        private float edgeY;
        private final Runnable edgeStep = () -> guard(this::stepEdge);

        /** Follows a held cell's finger, null when let go: the page scrolls while it is near the page's top or bottom. */
        void edgeScroll(TileGrid grid, View cell, float rawX, float rawY) {
            edgeGrid = grid;
            edgeCell = cell;
            edgeX = rawX;
            edgeY = rawY;
            removeCallbacks(edgeStep);
            if (grid != null) postOnAnimation(edgeStep);
        }

        /** One frame of it: quicker the nearer the edge, and the held cell stays under the finger as the page moves. */
        private void stepEdge() {
            if (edgeGrid == null) return;
            int[] at = new int[2];
            scroll.getLocationOnScreen(at);
            float zone = dp(72), above = edgeY - at[1], below = at[1] + scroll.getHeight() * scale - edgeY;
            float speed = above < zone ? -(1f - above / zone) : below < zone ? 1f - below / zone : 0f;
            int before = scroll.getScrollY();
            scroll.scrollBy(0, Math.round(Math.max(-1.5f, Math.min(1.5f, speed)) * dp(14)));
            if (scroll.getScrollY() == before) return;
            edgeGrid.follow(edgeCell, edgeX, edgeY);
            postOnAnimation(edgeStep);
        }

        void close(boolean apply) {
            FreeformLayoutHelper.beforeEditorClose(apply);
            if (!active) return;
            active = false;
            edgeScroll(null, null, 0f, 0f);
            try {
                if (apply) {
                    // The choices first: saved after the cards, a failure placing them lost a new number of rows too.
                    if (draftLook != lookBefore) guard(() -> prefs().edit().putInt("look", draftLook).apply());
                    if (draftRows != tileRows) {
                        tileRows = draftRows;
                        guard(() -> prefs().edit().putInt("tileRows", tileRows).apply());
                        // The pages are made again with the new number of rows.
                        currentTiles = new ArrayList<>();
                    }
                    if (draftSwipe != PageSwipe.moveRows) {
                        PageSwipe.moveRows = draftSwipe;
                        guard(() -> prefs().edit().putBoolean("notifSwipe", draftSwipe).apply());
                    }
                    if (draftNames != tileNames) {
                        tileNames = draftNames;
                        guard(() -> prefs().edit().putBoolean("tileNames", tileNames).apply());
                        // The pages are made again, with or without names and at their new height.
                        currentTiles = new ArrayList<>();
                    }
                    int picked = Color.HSVToColor(draftHsv);
                    if (draftIconMode != iconMode || (draftIconMode == ICONS_CUSTOM && picked != customColour)) {
                        iconMode = draftIconMode;
                        if (iconMode == ICONS_CUSTOM) customColour = picked;
                        guard(() -> prefs().edit().putInt("iconColours", iconMode).putInt("customColour", customColour).apply());
                        volume.setIconColor(theme(ACTIVE_BLUE));
                        // The tiles and cards are made again in the new colours.
                        currentTiles = new ArrayList<>();
                    }
                    if (blur != blurBefore || blurCustom != blurCustomBefore) {
                        guard(() -> prefs().edit().putInt("blur", blur).putFloat("blurCustom", blurCustom).apply());
                    }
                    if (Glass.plainColour != plainBefore) guard(() -> prefs().edit().putInt("plainColour", Glass.plainColour).apply());
                    if (!java.util.Arrays.deepEquals(Glass.tune, tuneBefore) || Slider.jelly != jellyBefore) {
                        guard(() -> prefs().edit().putString("glassTune", Logic.encodeTunes(Glass.tune))
                                .putFloat("jelly", Slider.jelly).apply());
                    }
                    if (draftNotif != Hook.notifGlass) {
                        Hook.notifGlass = draftNotif;
                        guard(() -> prefs().edit().putBoolean("notifGlass", draftNotif).apply());
                    }
                    if (draftFooter != Hook.footerGlass) {
                        Hook.footerGlass = draftFooter;
                        guard(() -> prefs().edit().putBoolean("footerGlass", draftFooter).apply());
                    }
                    // The notifications take the new glass, or Samsung's cards again, the next time they draw; the
                    // footer's buttons at once, with the look now chosen.
                    redrawNotifications();
                    Glass.look = draftLook;
                    guard(Hook::glazeFooter);
                    // The cards' order and places, and apart from them the tiles put among them.
                    StringBuilder placed = new StringBuilder();
                    List<int[]> at = new ArrayList<>();
                    List<int[]> size = new ArrayList<>();
                    Map<String, int[]> nextPins = new java.util.LinkedHashMap<>();
                    blockGrid.size();
                    // The tile pages' bar, and every place below it a row up: on the panel the pages take their own rows.
                    int tilesAt = Integer.MAX_VALUE;
                    for (int i = 0; i < blockGrid.order.size(); i++) {
                        if (isTiles(blockGrid.order.get(i))) tilesAt = blockGrid.spots[i][1];
                    }
                    for (int i = 0; i < blockGrid.order.size(); i++) {
                        View v = blockGrid.order.get(i);
                        if (isTiles(v)) continue;
                        int[] seen = blockGrid.spots[i];
                        int[] spot = seen[1] > tilesAt ? new int[] {seen[0], seen[1] - 1} : seen;
                        if (isPin(v)) {
                            int w = blockGrid.sizes[0][i], h = blockGrid.sizes[1][i];
                            nextPins.put((String) v.getTag(PIN_SPEC), w == 1 && h == 1 ? spot : new int[] {spot[0], spot[1], w, h});
                            continue;
                        }
                        placed.append(((String) v.getTag()).charAt(0));
                        at.add(spot);
                        size.add(new int[] {blockGrid.sizes[0][i], blockGrid.sizes[1][i]});
                    }
                    int[][] sizes = new int[2][size.size()];
                    for (int i = 0; i < size.size(); i++) {
                        sizes[0][i] = size.get(i)[0];
                        sizes[1][i] = size.get(i)[1];
                    }
                    // The tile pages at the row they were put at, or after all of it should there be no bar.
                    int below = Logic.rows(at.toArray(new int[0][]), sizes[1]);
                    for (int[] p : nextPins.values()) below = Math.max(below, p[1] + Logic.pinSize(p)[1]);
                    placed.append(Logic.TILES);
                    at.add(new int[] {0, Math.min(tilesAt, below)});
                    sizes = new int[][] {java.util.Arrays.copyOf(sizes[0], sizes[0].length + 1), java.util.Arrays.copyOf(sizes[1], sizes[1].length + 1)};
                    sizes[0][sizes[0].length - 1] = Logic.spanW(Logic.TILES);
                    sizes[1][sizes[1].length - 1] = Logic.spanH(Logic.TILES);
                    String next = Logic.layout(placed.toString());
                    String nextPlaces = Logic.encode(at.toArray(new int[0][]), sizes);
                    String pinsNow = Logic.encodePins(pins), pinsNext = Logic.encodePins(nextPins);
                    // Evidence for moves that do not stay: what the editor showed and what is saved from it.
                    Hook.log("editor done: cards " + layout + " " + places + " now " + next + " " + nextPlaces
                            + ", tile bar at row " + tilesAt);
                    if (!next.equals(layout) || !nextPlaces.equals(places) || !pinsNext.equals(pinsNow)) {
                        layout = next;
                        places = nextPlaces;
                        pins.clear();
                        pins.putAll(nextPins);
                        FreeformLayoutHelper.saveEditorProfile(Panel.this, Editor.this, pinsNext);
                        // Tiles moved between the pages and the cards need their views made again.
                        if (!pinsNext.equals(pinsNow)) currentTiles = new ArrayList<>();
                        blocks.arrange(layout);
                    }
                } else {
                    if (blur != blurBefore || blurCustom != blurCustomBefore) {
                        blur = blurBefore;
                        blurCustom = blurCustomBefore;
                        reblur();
                    }
                    for (int l = 0; l < 3; l++) System.arraycopy(tuneBefore[l], 0, Glass.tune[l], 0, Glass.TUNES);
                    Glass.plainColour = plainBefore;
                    Slider.jelly = jellyBefore;
                }
                Glass.look = apply ? draftLook : lookBefore;
                redraw(Panel.this);
                if (apply && Hook.host != null) {
                    List<String> after = new ArrayList<>(fixed);
                    for (View v : chosenGrid.order) after.add((String) v.getTag());
                    // Samsung still runs the tiles put among the cards, after the others.
                    for (View v : blockGrid.order) {
                        if (isPin(v)) after.add((String) v.getTag(PIN_SPEC));
                    }
                    // New rows, colours or tiles moved to or from the cards: the pages are made again now, whatever
                    // Samsung's tile list does; a new list from it is picked up after.
                    if (currentTiles.isEmpty() && syncTiles() && open) setTilesListening();
                    if (!after.equals(before)) {
                        XposedHelpers.callMethod(Hook.host, "changeTilesByUser", new ArrayList<>(before), after);
                        Hook.log("editor done: " + before.size() + " tiles now " + after.size());
                        // Samsung rebuilds its tiles on its own thread, sometimes over a second later: checked once at
                        // half a second, an addition missed it and never showed.
                        followTiles(0);
                    }
                }
            } catch (Throwable t) {
                Hook.log("editor not saved: " + t);
            }
            for (Bound b : bindings) guard(() -> XposedHelpers.callMethod(b.tile, "removeCallback", b.callback));
            bindings.clear();
            for (Object t : created) guard(() -> XposedHelpers.callMethod(t, "destroy"));
            created.clear();
            live = new HashMap<>();
            // Its parts drop away; applyShown empties the grids once they are gone.
            shown.to(0f);
            FreeformLayoutHelper.afterEditorClose(Panel.this, this);
        }
    }

    /** Picks up Samsung's new tile list once it has it: every 200 ms, for up to four seconds. */
    private void followTiles(int tries) {
        main.postDelayed(() -> guard(() -> {
            if (syncTiles()) {
                if (open) setTilesListening();
                Hook.log("tiles followed after " + (tries + 1) * 200 + " ms");
            } else if (tries < 20) {
                followTiles(tries + 1);
            } else {
                Hook.log("tiles not changed by Samsung");
            }
        }), 200);
    }

    /** A card's copy in the editor: its disc, and its name beside it where there is room, as on the panel. */
    private final class CardFace extends ViewGroup {
        boolean fill;
        private final Disc disc;
        private final TextView name;
        private final Glass back = new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f);

        CardFace(Context ctx, Disc disc, String text) {
            super(ctx);
            setBackground(back);
            this.disc = disc;
            addView(disc);
            name = label(ctx, 12, Color.WHITE, 1);
            name.setText(text);
            addView(name);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec), pad = dp(5);
            // A tile among the cards fills its cell, as on the panel; a card's disc stays card-sized.
            boolean whole = fill && w < h * 1.5f;
            if (fill) setBackground(whole ? null : back);
            int d = whole ? Math.min(w, h) : Math.max(0, Math.min(Math.min(w, h) - 2 * pad, dp(38)));
            disc.measure(MeasureSpec.makeMeasureSpec(d, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(d, MeasureSpec.EXACTLY));
            int room = w - d - 3 * pad - dp(4);
            name.setVisibility(room >= dp(36) ? VISIBLE : GONE);
            if (room >= dp(36)) name.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
            setMeasuredDimension(w, h);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l, h = b - t, pad = dp(5), d = disc.getMeasuredWidth();
            boolean beside = name.getVisibility() == VISIBLE;
            int x = beside ? pad : (w - d) / 2;
            disc.layout(x, (h - d) / 2, x + d, (h + d) / 2);
            if (!beside) return;
            int nx = x + d + pad + dp(2), nh = name.getMeasuredHeight();
            name.layout(nx, (h - nh) / 2, nx + name.getMeasuredWidth(), (h + nh) / 2);
        }
    }

    /** A slider's copy in the editor: half filled white, its glyph in the fill, upright or lying as its shape. */
    private final class SliderFace extends View {
        private final Drawable glyph;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path pill = new android.graphics.Path();
        private final RectF box = new RectF();

        SliderFace(Context ctx, boolean light) {
            super(ctx);
            setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
            glyph = light ? Icons.of(Icons.SUN) : Icons.speaker();
            glyph.setLevel(10000);
            glyph.setTint(light ? 0xFF202028 : theme(ACTIVE_BLUE));
            fill.setColor(0xF2FFFFFF);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Glass.pillRadius(w, h);
            box.set(0f, 0f, w, h);
            pill.rewind();
            pill.addRoundRect(box, r, r, android.graphics.Path.Direction.CW);
            boolean upright = h >= w;
            c.save();
            c.clipPath(pill);
            if (upright) c.drawRect(0f, h * 0.5f, w, h, fill);
            else c.drawRect(0f, 0f, w * 0.5f, h, fill);
            c.restore();
            int s = Math.round(Math.min(dp(22), Math.min(w, h) * 0.42f));
            int cx = Math.round(upright ? w / 2f : w * 0.25f), cy = Math.round(upright ? h * 0.75f : h / 2f);
            glyph.setBounds(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
            glyph.draw(c);
        }
    }

    /** The media card's copy in the editor: a note, its name, and the three buttons along the bottom. */
    private final class MediaFace extends FrameLayout {
        MediaFace(Context ctx) {
            super(ctx);
            setBackground(new Glass(dp(18), GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f));
            setClipChildren(false);
            ImageView note = glyph(ctx, Icons.MUSIC, 0xB3FFFFFF);
            FrameLayout.LayoutParams noteParams = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP | Gravity.START);
            noteParams.leftMargin = noteParams.topMargin = dp(10);
            addView(note, noteParams);
            TextView name = label(ctx, 12, Color.WHITE, 1);
            name.setText(word("media"));
            name.setTypeface(Typeface.DEFAULT_BOLD);
            FrameLayout.LayoutParams nameParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            nameParams.leftMargin = dp(10);
            nameParams.topMargin = dp(32);
            addView(name, nameParams);
            LinearLayout buttons = horizontal(ctx);
            buttons.setGravity(Gravity.CENTER);
            for (String icon : new String[] {Icons.PREV, Icons.PLAY, Icons.NEXT}) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(14), dp(14));
                p.leftMargin = p.rightMargin = dp(8);
                buttons.addView(glyph(ctx, icon, Color.WHITE), p);
            }
            FrameLayout.LayoutParams buttonsParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            buttonsParams.bottomMargin = dp(10);
            addView(buttons, buttonsParams);
        }

        private ImageView glyph(Context ctx, String path, int color) {
            ImageView v = new ImageView(ctx);
            v.setImageDrawable(Icons.of(path));
            v.setImageTintList(ColorStateList.valueOf(color));
            return v;
        }
    }

    /**
     * A row of choices on one recessed glass track, with a white thumb that slides to the chosen one and stretches
     * as it goes, as ColorOS's tabs. Each name turns dark as the thumb comes under it.
     */
    private final class Segmented extends FrameLayout {
        private final TextView[] options;
        private final View thumb;
        private final Motion.Value at;

        Segmented(Context ctx, String[] names, java.util.function.IntConsumer pick) {
            super(ctx);
            setBackground(new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f).recessed());
            thumb = new View(ctx);
            thumb.setBackground(new Glass(-1, GLASS_DISC_ON, GLASS_DISC_ON, 0.5f, 0.5f));
            addView(thumb);
            LinearLayout row = horizontal(ctx);
            options = new TextView[names.length];
            for (int i = 0; i < names.length; i++) {
                int choice = i;
                TextView t = label(ctx, 13, Color.WHITE, 1);
                t.setText(names[i]);
                t.setGravity(Gravity.CENTER);
                t.setIncludeFontPadding(false);
                t.setOnClickListener(v -> guard(() -> pick.accept(choice)));
                options[i] = t;
                row.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
            }
            addView(row, new LayoutParams(-1, -1));
            at = motion.value(Logic.Spring.BOUNCY, this::place);
        }

        void choose(int i, boolean animate) {
            if (animate) at.to(i);
            else at.snap(i);
            place(at.value(), at.velocity());
        }

        private void place(float v, float velocity) {
            int inset = dp(3), w = (getWidth() - 2 * inset) / options.length;
            if (w <= 0) return;
            thumb.setTranslationX(inset + v * w);
            // Speed draws it out, as a drop of liquid.
            float stretch = Math.min(0.3f, Math.abs(velocity) * 0.05f);
            thumb.setScaleX(1f + stretch);
            thumb.setScaleY(1f - stretch * 0.3f);
            for (int i = 0; i < options.length; i++) {
                options[i].setTextColor((int) argb.evaluate(Logic.clamp(1f - Math.abs(v - i)), Color.WHITE, 0xFF202028));
            }
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            int inset = dp(3), w = (r - l - 2 * inset) / options.length;
            thumb.layout(0, inset, w, b - t - inset);
            place(at.value(), 0f);
        }
    }

    /** iOS's resize handle: a quarter of a ring hugging an item's corner. */
    private final class ResizeHandle extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ring = new RectF();

        ResizeHandle(Context ctx) {
            super(ctx);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp(2.6f));
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setColor(Color.WHITE);
        }

        @Override protected void onDraw(Canvas c) {
            float r = getWidth() - dp(7);
            ring.set(-r, -r, r, r);
            c.drawArc(ring, 8f, 74f, false, line);
        }
    }

    /** Redraws only the glass below, after what its rims bend changed: the rest keeps its recorded drawing. */
    private static void reglaze(View v) {
        if (v.getBackground() instanceof Glass) v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) reglaze(g.getChildAt(i));
        }
    }

    /** Redraws every view below, after the glass look changed. */
    private static void redraw(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) redraw(g.getChildAt(i));
        }
    }

    /**
     * A grid of cells. Tiles take one cell each; cards and sliders take the room they take on the panel. Moved cells
     * glide to their new place on springs, and a held cell follows the finger and takes the place of what it is over.
     */
    private final class TileGrid extends ViewGroup {
        final boolean reorder;
        private final int columns;
        private final int cellHeight;
        private final int gap;
        /** Cells are cards and sliders, sized by their letter; otherwise every cell is one by one. */
        private final boolean spans;
        /** Cards and sliders stay where they are put, each on its own, gaps and all; tiles flow in order. */
        private final boolean free;
        /** Layout order, kept apart from child order: removing a child mid-drag would end the drag. */
        final List<View> order = new ArrayList<>();
        private final int[] at = new int[2];
        /** Where each cell in order is. Kept as it is when free, worked out from the order otherwise. */
        int[][] spots = new int[0][];
        /** The places as a drag began, so whatever the held card pushed aside comes back once it moves on. */
        private int[][] home;
        private int[][] sizes = new int[2][0];
        private View dragged;
        /** The card whose corner the finger holds, sizing it, and whether the size changed yet. */
        private View sizing;
        private boolean sized;
        private float fingerX;
        private float fingerY;
        private float grabX;
        private float grabY;
        private float downX;
        private float downY;
        private Runnable hold;

        TileGrid(Context ctx, boolean reorder, int columns, int cellHeight, int gap, boolean spans) {
            super(ctx);
            this.reorder = reorder;
            this.columns = columns;
            this.cellHeight = cellHeight;
            this.gap = gap;
            this.spans = spans;
            free = spans && reorder;
            setClipChildren(false);
        }

        void addCell(View cell, int index) {
            addCell(cell, index, null);
        }

        /** Adds a cell at an index, or for free cards at the free place nearest a cell, the top left if none. */
        void addCell(View cell, int index, int[] near) {
            // Unplaced, so it does not glide in from its spot in the other grid.
            cell.layout(0, 0, 0, 0);
            spring(cell, View.TRANSLATION_X, Logic.Spring.SNAPPY).snap(0f);
            spring(cell, View.TRANSLATION_Y, Logic.Spring.SNAPPY).snap(0f);
            // Free cells are placed by their spot, not their order, so they always go last in it.
            order.add(free ? order.size() : Math.min(index, order.size()), cell);
            addView(cell);
            if (free) {
                size();
                int last = order.size() - 1;
                spots = java.util.Arrays.copyOf(spots, order.size());
                spots[last] = Logic.nearest(sizes[0], sizes[1], spots, last, near != null ? near : new int[] {0, 0}, columns);
            }
        }

        /** The cell under a point on screen, as {column, row}, kept inside the grid's columns and below its top. */
        int[] cellAt(float rawX, float rawY) {
            getLocationOnScreen(at);
            float k = editor.scale;
            int col = (int) Math.floor((rawX - at[0]) / k / (cellWidth(getWidth()) + gap));
            int row = (int) Math.floor((rawY - at[1]) / k / (float) (cellHeight + gap));
            return new int[] {Math.max(0, Math.min(columns - 1, col)), Math.max(0, row)};
        }

        void removeCell(View cell) {
            int i = order.indexOf(cell);
            order.remove(i);
            removeView(cell);
            if (free) {
                List<int[]> left = new ArrayList<>(java.util.Arrays.asList(spots));
                left.remove(i);
                size();
                spots = Logic.lift(left.toArray(new int[0][]), sizes[1]);
            }
        }

        void clear() {
            order.clear();
            spots = new int[0][];
            removeAllViews();
        }

        private void size() {
            sizes = new int[2][order.size()];
            for (int i = 0; i < order.size(); i++) {
                // A card's tag is its letter, then its width and height in cells; a tile is one cell.
                String tag = spans ? (String) order.get(i).getTag() : null;
                sizes[0][i] = tag == null ? 1 : tag.charAt(1) - '0';
                sizes[1][i] = tag == null ? 1 : tag.charAt(2) - '0';
            }
            FreeformLayoutHelper.applyChosenGridSizes(this);
        }

        /** Places every cell, in order unless free, and returns how many rows they fill. */
        private int place() {
            size();
            if (!free) spots = Logic.place(sizes[0], sizes[1], columns);
            return Logic.rows(spots, sizes[1]);
        }

        /** After a cell changed size: it keeps its corner, inside the grid, and whatever it now covers moves aside. */
        /** Puts a cell at a cell, pushing what is there aside, as a card held there would. */
        void placeAt(View cell, int[] spot) {
            size();
            int i = order.indexOf(cell);
            if (i < 0 || spot == null) return;
            int col = Math.max(0, Math.min(spot[0], columns - sizes[0][i]));
            spots = Logic.lift(Logic.shove(sizes[0], sizes[1], spots, i, col, spot[1], columns), sizes[1]);
            requestLayout();
        }

        void settle(View cell) {
            size();
            int i = order.indexOf(cell);
            int col = Math.max(0, Math.min(spots[i][0], columns - sizes[0][i]));
            if (sizes[0][i] == 2) col -= col % 2;
            spots = Logic.lift(Logic.shove(sizes[0], sizes[1], spots, i, col, spots[i][1], columns), sizes[1]);
            requestLayout();
        }

        private int cellWidth(int width) {
            return (width - (columns - 1) * gap) / columns;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int rows = place();
            int cw = cellWidth(width);
            for (int i = 0; i < order.size(); i++) {
                order.get(i).measure(MeasureSpec.makeMeasureSpec(sizes[0][i] * cw + (sizes[0][i] - 1) * gap, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(sizes[1][i] * cellHeight + (sizes[1][i] - 1) * gap, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, rows == 0 ? 0 : rows * cellHeight + (rows - 1) * gap);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            place();
            int cw = cellWidth(r - l);
            for (int i = 0; i < order.size(); i++) {
                View c = order.get(i);
                int x = spots[i][0] * (cw + gap), y = spots[i][1] * (cellHeight + gap);
                boolean placed = c.getRight() > 0 || c.getBottom() > 0;
                int oldX = c.getLeft(), oldY = c.getTop();
                c.layout(x, y, x + sizes[0][i] * cw + (sizes[0][i] - 1) * gap, y + sizes[1][i] * cellHeight + (sizes[1][i] - 1) * gap);
                if (c == dragged) {
                    c.setTranslationX(fingerX - grabX - x);
                    c.setTranslationY(fingerY - grabY - y);
                } else if (placed && (oldX != x || oldY != y)) {
                    // Stays where it was on screen, then springs to its new place, keeping any speed it had.
                    Motion.Value gx = spring(c, View.TRANSLATION_X, Logic.Spring.SNAPPY);
                    Motion.Value gy = spring(c, View.TRANSLATION_Y, Logic.Spring.SNAPPY);
                    gx.shift(oldX - x);
                    gy.shift(oldY - y);
                    gx.to(0f);
                    gy.to(0f);
                }
            }
        }

        void startDrag(View cell) {
            dragged = cell;
            home = spots;
            // Above the grids after this one too, such as the tiles under the cards.
            setTranslationZ(dp(2));
            grabX = fingerX - cell.getLeft();
            grabY = fingerY - cell.getTop();
            // The cell saw the down and would still take the lift as a tap.
            cell.cancelLongPress();
            cell.setPressed(false);
            getParent().requestDisallowInterceptTouchEvent(true);
            cell.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            // The finger moves it from here, so a glide still running stops where it is.
            spring(cell, View.TRANSLATION_X, Logic.Spring.SNAPPY).snap(cell.getTranslationX());
            spring(cell, View.TRANSLATION_Y, Logic.Spring.SNAPPY).snap(cell.getTranslationY());
            spring(cell, View.TRANSLATION_Z, Logic.Spring.SNAPPY).to(dp(8));
            scaleTo(cell, spans ? 1.05f : 1.12f, Logic.Spring.BOUNCY);
        }

        /** Places the cells again without a layout pass, which would run over the whole shade window. */
        private void reflow() {
            onLayout(false, getLeft(), getTop(), getRight(), getBottom());
        }

        /**
         * The held cell under the finger, from its place on screen, and the others making room for it. Also after the
         * page scrolled under a still finger. Over the other part of the page, they keep their places.
         */
        void follow(View cell, float rawX, float rawY) {
            getLocationOnScreen(at);
            float x = (rawX - at[0]) / editor.scale, y = (rawY - at[1]) / editor.scale;
            fingerX = x;
            fingerY = y;
            cell.setTranslationX(x - grabX - cell.getLeft());
            cell.setTranslationY(y - grabY - cell.getTop());
            if (!reorder || editor.across(this, rawY)) return;
            // Held over the cards, a tile is on its way among them; held below them, a card or tile on its way out.
            if (this == editor.chosenGrid && editor.overBlocks(rawY)) return;
            if (this == editor.blockGrid && !editor.overBlocks(rawY)) return;
            int from = order.indexOf(cell);
            int rows = Logic.rows(spots, sizes[1]);
            if (free) {
                // Its top left corner, in cells, down to one row below all the others.
                int below = 0;
                for (int j = 0; j < home.length; j++) {
                    if (j != from) below = Math.max(below, home[j][1] + sizes[1][j]);
                }
                int col = Logic.snap((x - grabX) / (cellWidth(getWidth()) + gap), spots[from][0],
                        columns - sizes[0][from], sizes[0][from] == 2 ? 2 : 1);
                int row = Logic.snap((y - grabY) / (cellHeight + gap), spots[from][1], below, 1);
                if (col == spots[from][0] && row == spots[from][1]) return;
                spots = Logic.shove(sizes[0], sizes[1], home, from, col, row, columns);
            } else {
                // Its centre, in cells: the order follows where it is held.
                float heldCol = (x - grabX + cell.getWidth() / 2f + gap / 2f) / (cellWidth(getWidth()) + gap);
                float heldRow = (y - grabY + cell.getHeight() / 2f + gap / 2f) / (cellHeight + gap);
                int to = Logic.dropIndex(order.size(), from, heldCol, heldRow, columns);
                if (to == from) return;
                order.remove(cell);
                order.add(to, cell);
            }
            reflow();
            // A new number of rows needs the grid measured again, or the cells spill over what follows it.
            if (Logic.rows(spots, sizes[1]) != rows) requestLayout();
        }

        boolean drag(View cell, MotionEvent e) {
            getLocationOnScreen(at);
            float x = (e.getRawX() - at[0]) / editor.scale, y = (e.getRawY() - at[1]) / editor.scale;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    fingerX = downX = x;
                    fingerY = downY = y;
                    // The arrow in a card's corner sizes it: it follows the finger, cell by cell, as on One UI.
                    if (spans && reorder && cell.findViewWithTag(Editor.HANDLE) != null
                            && x > cell.getRight() - dp(30) && y > cell.getBottom() - dp(30)) {
                        sizing = cell;
                        sized = false;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        scaleTo(cell, 1.03f, Logic.Spring.PRESS);
                        return true;
                    }
                    // Shrinks at once: the cell's own pressed state waits 100 ms inside a scrolling list.
                    scaleTo(cell, 0.92f, Logic.Spring.PRESS);
                    // Everything can be held and dragged, also what can be added, so it can be put where it goes.
                    hold = () -> startDrag(cell);
                    postDelayed(hold, HOLD_MS);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    fingerX = x;
                    fingerY = y;
                    if (sizing == cell) {
                        // The size whose bottom right corner is nearest the finger, within what the card allows.
                        String tag = (String) cell.getTag();
                        int[] want = Logic.fit(tag.charAt(0),
                                Math.round((x - cell.getLeft() + gap) / (cellWidth(getWidth()) + gap)),
                                Math.round((y - cell.getTop() + gap) / (float) (cellHeight + gap)));
                        if (want[0] != tag.charAt(1) - '0' || want[1] != tag.charAt(2) - '0') {
                            sized = true;
                            editor.setSize(cell, want[0], want[1]);
                            cell.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        }
                        return true;
                    }
                    if (dragged != cell) {
                        // Moving before the hold ends is a scroll.
                        if (Math.hypot(x - downX, y - downY) > touchSlop) release(cell);
                        return false;
                    }
                    follow(cell, e.getRawX(), e.getRawY());
                    // Near the top or bottom of the page the page scrolls, so it can be taken anywhere on it.
                    editor.edgeScroll(this, cell, e.getRawX(), e.getRawY());
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (sizing == cell) {
                        sizing = null;
                        // The cell never sees this lift, so its own press state is ended here.
                        cell.cancelLongPress();
                        cell.setPressed(false);
                        boolean tap = !sized && e.getActionMasked() == MotionEvent.ACTION_UP
                                && Math.hypot(x - downX, y - downY) <= touchSlop;
                        // A tap on the corner without dragging steps to the next size.
                        if (tap) editor.resize(cell);
                        else scaleTo(cell, 1f, Logic.Spring.BOUNCY);
                        int had = Logic.rows(spots, sizes[1]);
                        spots = Logic.lift(spots, sizes[1]);
                        reflow();
                        if (Logic.rows(spots, sizes[1]) != had) requestLayout();
                        return true;
                    }
                    if (dragged != cell) {
                        release(cell);
                        return false;
                    }
                    dragged = null;
                    editor.edgeScroll(null, null, 0f, 0f);
                    // Let go over the other part of the page: it goes there, into the panel or out of it. Once this
                    // touch has ended, since taking the cell out of its grid now would cancel it.
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && editor.drop(this, cell, e.getRawX(), e.getRawY())) {
                        spring(cell, View.TRANSLATION_Z, Logic.Spring.SNAPPY).to(0f);
                        if (free) {
                            // What it pushed aside goes back.
                            spots = home;
                            reflow();
                        }
                        return true;
                    }
                    if (free) {
                        int had = Logic.rows(spots, sizes[1]);
                        spots = Logic.lift(spots, sizes[1]);
                        reflow();
                        if (Logic.rows(spots, sizes[1]) != had) requestLayout();
                    }
                    setTranslationZ(0f);
                    spring(cell, View.TRANSLATION_X, Logic.Spring.SNAPPY).to(0f);
                    spring(cell, View.TRANSLATION_Y, Logic.Spring.SNAPPY).to(0f);
                    spring(cell, View.TRANSLATION_Z, Logic.Spring.SNAPPY).to(0f);
                    scaleTo(cell, 1f, Logic.Spring.BOUNCY);
                    return true;
                default:
                    return dragged == cell;
            }
        }

        /** Ends a press that did not become a drag: no hold, and the cell springs back. */
        private void release(View cell) {
            if (hold != null) removeCallbacks(hold);
            hold = null;
            scaleTo(cell, 1f, Logic.Spring.BOUNCY);
        }
    }

    private final class Pager extends HorizontalScrollView {
        private final LinearLayout content;
        private final Motion.Value snap;
        int pageCount = 1;
        private boolean flung;

        Pager(Context ctx) {
            super(ctx);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setFillViewport(true);
            setClipChildren(false);
            content = horizontal(ctx);
            addView(content, new LayoutParams(-2, -1));
            snap = motion.value(Logic.Spring.PAGE, (v, velocity) -> scrollTo(Math.round(v), 0));
            // Each page moves as one cached picture: tiles trailing inside a cached page redrew all its glass every
            // frame, which made the swipe lag.
            setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
                if (getWidth() > 0) {
                    dots.set(pageCount, x / (float) getWidth());
                    applyPageDepth(x);
                }
                // Scrolling, the pages are drawn once into layers and only moved, as the panel's elements are.
                layerPages(true);
                removeCallbacks(flatten);
                postDelayed(flatten, 120);
            });
        }

        private final Runnable flatten = () -> {
            layerPages(false);
            checkPages();
        };
        private boolean pagesChecked;

        /**
         * Evidence, once a run: at rest only one page may show, at a page's edge. A tester's video showed two pages'
         * tiles drawn over each other after swipes, cause unknown.
         */
        private void checkPages() {
            if (pagesChecked || getWidth() == 0) return;
            int shown = 0;
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < content.getChildCount(); i++) {
                View p = content.getChildAt(i);
                if (p.getVisibility() == VISIBLE && p.getAlpha() > 0.5f) shown++;
                int moved = 0;
                if (p instanceof ViewGroup) {
                    for (int r = 0; r < ((ViewGroup) p).getChildCount(); r++) {
                        View row = ((ViewGroup) p).getChildAt(r);
                        if (!(row instanceof ViewGroup)) continue;
                        for (int c = 0; c < ((ViewGroup) row).getChildCount(); c++) {
                            if (Math.abs(((ViewGroup) row).getChildAt(c).getTranslationX()) > 1f) moved++;
                        }
                    }
                }
                b.append(" [").append(i).append(p.getVisibility() == VISIBLE ? " shown" : " hidden").append(" alpha ")
                        .append(p.getAlpha()).append(" scale ").append(p.getScaleX()).append(" at ").append(p.getLeft())
                        .append(" moved ").append(p.getTranslationX()).append(" layer ").append(p.getLayerType())
                        .append(" tiles off place ").append(moved).append(']');
            }
            if (shown <= 1 && content.getChildCount() == pageCount && getScrollX() % getWidth() == 0) return;
            pagesChecked = true;
            Hook.log("tile pages wrong at rest: scroll " + getScrollX() + " of " + getWidth() + ", " + content.getChildCount()
                    + " pages for " + pageCount + ", pager in " + getParent().getClass().getSimpleName() + ":" + b);
        }
        private boolean pagesLayered;

        private void layerPages(boolean on) {
            if (on == pagesLayered) return;
            pagesLayered = on;
            for (int i = 0; i < content.getChildCount(); i++) {
                content.getChildAt(i).setLayerType(on ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
            }
        }

        // Pages shrink and fade as they leave the centre.
        private void applyPageDepth(int x) {
            int width = getWidth();
            for (int i = 0; i < content.getChildCount(); i++) {
                View page = content.getChildAt(i);
                float away = Logic.clamp(Math.abs(i - x / (float) width));
                // A settle that stops a pixel short must still hide the page it left.
                if (away > 0.99f) away = 1f;
                float scale = 1f - away * 0.14f;
                page.setScaleX(scale);
                page.setScaleY(scale);
                page.setAlpha(1f - away * 0.6f);
                page.setVisibility(away < 1f ? VISIBLE : INVISIBLE);
            }
        }

        // Only sideways: in landscape the pane next to it must stay clear, while tiles still fly in from above.
        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            setClipBounds(new Rect(0, -h * 4, w, h * 5));
        }

        void setTiles(List<Object> tiles, int perPage) {
            FreeformLayoutHelper.rememberPagerArgs(tiles, perPage);
            Context ctx = getContext();
            content.removeAllViews();
            pagesLayered = false;
            pageCount = Logic.pages(tiles.size(), perPage);
            getLayoutParams().height = perPage / TILES_PER_ROW * dp(tileRow());
            requestLayout();
            for (int page = 0; page < pageCount; page++) {
                LinearLayout grid = new LinearLayout(ctx);
                grid.setOrientation(LinearLayout.VERTICAL);
                grid.setClipChildren(false);
                // Clipping to the padding cut sliding tiles along a line 27 units in from the screen edge.
                grid.setClipToPadding(false);
                grid.setPadding(dp(PAGE_PADDING), 0, dp(PAGE_PADDING), 0);
                // Pages off screen would still render a cached layer for every tile on each pull.
                grid.setVisibility(page == 0 ? VISIBLE : INVISIBLE);
                grid.forceHasOverlappingRendering(false);
                for (int r = 0; r < perPage / TILES_PER_ROW; r++) {
                    LinearLayout row = horizontal(ctx);
                    for (int c = 0; c < TILES_PER_ROW; c++) {
                        int index = page * perPage + r * TILES_PER_ROW + c;
                        // Order restarts each page and runs top-left to bottom-right, after the upper rows.
                        View cell = index < tiles.size()
                                ? tileView(ctx, tiles.get(index), tileBase + r * 3 + c) : new Space(ctx);
                        // Earlier tiles over later ones where they cross on the way in, as the cards.
                        cell.setTranslationZ(-c);
                        row.addView(cell, new LinearLayout.LayoutParams(0, dp(tileRow()), 1f));
                    }
                    row.setTranslationZ(-r);
                    grid.addView(row);
                }
                content.addView(grid, new LinearLayout.LayoutParams(-1, -1));
            }
            snap.snap(0f);
            dots.set(pageCount, 0f);
            FreeformLayoutHelper.rebuildPagerIfCustom(Panel.this, this);
        }

        private View tileView(Context ctx, Object tile, int order) {
            LinearLayout v = new LinearLayout(ctx);
            v.setOrientation(LinearLayout.VERTICAL);
            v.setGravity(Gravity.CENTER_HORIZONTAL);
            v.setClickable(true);
            Disc disc = new Disc(ctx, dp(TILE_ICON));
            disc.setClickable(false);
            guard(() -> disc.style((String) XposedHelpers.callMethod(tile, "getTileSpec")));
            v.addView(disc, new LinearLayout.LayoutParams(dp(TILE_DISC), dp(TILE_DISC)));
            TextView name = label(ctx, 10f, Color.WHITE, 2);
            name.setGravity(Gravity.CENTER_HORIZONTAL);
            if (!tileNames) name.setVisibility(GONE);
            // Two lines with the font's padding ran past the row into the disc below: "Flight mode" sat on Portrait.
            name.setIncludeFontPadding(false);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(3);
            v.addView(name, p);
            wireTile(v, tile);
            Body body = new Body(v, order);
            body.pressable();
            tileBodies.add(body);
            int[] last = {-1};
            bindTile(tile, state -> {
                int s = stateOf(state);
                boolean changed = last[0] != -1 && last[0] != s;
                last[0] = s;
                setTextIfChanged(name, text(state, "label"));
                // Tiles catch up when they start listening during a pull, and that must not look like a toggle.
                boolean toggled = changed && interactive;
                disc.render(state, toggled);
                // A glyph playing its own animation needs no bounce of the whole tile on top.
                if (toggled && !disc.ownAnimation) body.press.kick(TOGGLE_KICK);
                v.setContentDescription(text(state, "label"));
                v.setStateDescription(word(s == STATE_ACTIVE ? "on" : "off"));
            });
            return v;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            for (int i = 0; i < content.getChildCount(); i++) {
                content.getChildAt(i).getLayoutParams().width = width;
            }
            super.onMeasure(widthSpec, heightSpec);
        }

        /** Each pull starts on the first page, wherever the last one was left. */
        void home() {
            if (getScrollX() == 0) return;
            snap.snap(0f);
            scrollTo(0, 0);
            // Aimed from the page left behind, the tiles came in from past the row's edge, cut by it (user).
            for (Body b : tileBodies) b.aim();
        }

        private void snapTo(int page) {
            snap.snap(getScrollX());
            snap.to(Math.max(0, Math.min(pageCount - 1, page)) * getWidth());
        }

        @Override public void fling(int velocityX) {
            if (getWidth() == 0) return;
            flung = true;
            snapTo(Logic.pageAfterFling(getScrollX(), getWidth(), velocityX, pageCount));
            // Carries the finger speed into the spring, so the release has no visible jolt.
            float limit = 4f * getWidth();
            snap.kick(Math.max(-limit, Math.min(limit, velocityX)));
        }

        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            // Holds the swipe until its direction is known. Vertical swipes go back to the shade.
            if (action == MotionEvent.ACTION_DOWN && swipeOwner == Logic.OWNER_UNDECIDED) {
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (action == MotionEvent.ACTION_MOVE && swipeOwner == Logic.OWNER_SHADE) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            // Here and not in onTouchEvent, because a tile usually takes the down and a tap never scrolls.
            if (action == MotionEvent.ACTION_DOWN && pageCount > 1) {
                flung = false;
                snap.snap(getScrollX());
            }
            boolean handled = super.dispatchTouchEvent(e);
            // A slow drag or a tap during a settle ends with no fling, so settle on the nearest page here.
            if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                    && pageCount > 1 && !flung && getWidth() > 0) {
                snapTo(Math.round(getScrollX() / (float) getWidth()));
            }
            return handled;
        }

        // One page, or a swipe past the last page, stays free for switching panels.
        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            return pageCount > 1 && swipeOwner != Logic.OWNER_SHADE && super.onInterceptTouchEvent(e);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            return pageCount > 1 && super.onTouchEvent(e);
        }
    }

    /** Page dots with an indicator that stretches between dots as the pages scroll. */
    private final class Dots extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pill = new RectF();
        /** A small glass pill behind the dots, as on ColorOS; it takes the Glass or Blur look like every surface. */
        private final Glass back = new Glass(-1, GLASS_IDLE, GLASS_IDLE, 0.5f, 0.5f);
        private int count = 1;
        private float position;

        Dots(Context ctx) {
            super(ctx);
            // Drawn by hand, so the glass must be told its view: without it, it never found where it sits and showed
            // no background, so the frosted look left it plain.
            back.setCallback(this);
        }

        void set(int total, float page) {
            if (total == count && page == position) return;
            count = total;
            position = page;
            setStateDescription("Page " + (Math.round(page) + 1) + " of " + total);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            if (count < 2) return;
            float r = dp(3);
            float step = dp(12);
            float y = getHeight() / 2f;
            float x = getWidth() / 2f - (count - 1) * step / 2f;
            int pad = dp(8);
            back.setBounds(Math.round(x - r - pad), 0, Math.round(x + (count - 1) * step + r + pad), getHeight());
            back.draw(c);
            paint.setColor(0x66FFFFFF);
            for (int i = 0; i < count; i++) c.drawCircle(x + i * step, y, r, paint);
            float at = Math.max(0f, Math.min(count - 1f, position));
            int from = (int) at;
            float t = at - from;
            float head = x + (from + Math.min(t * 2f, 1f)) * step;
            float tail = x + (from + Math.max(t * 2f - 1f, 0f)) * step;
            pill.set(tail - r, y - r, head + r, y + r);
            paint.setColor(Color.WHITE);
            c.drawRoundRect(pill, r, r, paint);
        }
    }
}
