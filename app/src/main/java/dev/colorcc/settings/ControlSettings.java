package dev.colorcc.settings;

import dev.colorcc.Palette;
import java.util.List;

public final class ControlSettings {
    public static final String KEY_PLAIN = "plainColour";
    public static final String KEY_TUNE = "glassTune";
    public static final String ACTION_SPLASH = "actionSplash";
    public static final List<BooleanSetting> BOOLEAN_SETTINGS;
    public static final List<IntSetting> INT_SETTINGS;
    public static final String LAYERED_OVERSCROLL = "layeredOverscroll";
    public static final String PIN_PRESS_LIGHT = "pinPressLight";
    public static final String PRISMA_BRISA = "prismaBrisa";
    public static final String RICH_HAPTICS = "richHaptics";
    public static final String WIDE_BLUETOOTH = "wideBluetooth";
    public static final String WIDE_MOBILE_DATA = "wideMobileData";
    public static final String WIDE_WIFI = "wideWifi";
    public static final String LANDSCAPE_SCALE = "landscapeScale";
    public static final String LANDSCAPE_TOP = "landscapeTop";

    // Separate Landscape QS profile (QuickStar-style)
    public static final String LAND_SEPARATE = "landSeparate";
    public static final String LAND_TILE_NAMES = "landTileNames";
    public static final String LAND_WIDE_WIFI = "landWideWifi";
    public static final String LAND_WIDE_BLUETOOTH = "landWideBluetooth";
    public static final String LAND_WIDE_MOBILE_DATA = "landWideMobileData";
    public static final String LAND_DENSITY = "landDensity";
    public static final String LAND_TILE_ROWS = "landTileRows";

    // Animation, status bar transition, haptic, and shader fine-tune keys
    public static final String SHADE_OPEN_ANIM = "shadeOpenAnim";
    public static final String SHADE_ANIM_STYLE = "shadeAnimStyle"; // 0=Cascade, 1=Genie, 2=Zoom, 3=Curtain, 4=Pop
    public static final String STATUS_BAR_MODE = "statusBarMode";   // 0=Classic, 1=Balanced, 2=Pinned
    public static final String PANEL_SWIPE_ANIM = "panelSwipeAnim";
    public static final String DISABLE_PANEL_SWIPE = "disablePanelSwipe";
    public static final String SWIPE_HAPTICS = "swipeHaptics";
    public static final String NOTIF_SWIPE_HAPTICS = "notifSwipeHaptics";
    public static final String SHADE_OPEN_BOUNCE = "shadeOpenBounce";
    public static final String SHADE_OPEN_DURATION = "shadeOpenDuration";
    public static final String PANEL_SWIPE_BOUNCE = "panelSwipeBounce";
    public static final String PANEL_SWIPE_SPEED = "panelSwipeSpeed";
    public static final String SWIPE_HAPTIC_STYLE = "swipeHapticStyle";
    public static final String SWIPE_HAPTIC_STRENGTH = "swipeHapticStrength";
    public static final String GLASS_REFRACTION = "glassRefraction";
    public static final String GLASS_STROKE = "glassStroke";
    public static final String GLASS_LIFT = "glassLift";
    public static final String OUTLINE_BORDER_ALPHA = "outlineBorderAlpha";
    public static final String OUTLINE_FILL_ALPHA = "outlineFillAlpha";
    public static final String NOTIF_CLOCK_GAP = "notifClockGap";

    // Independent Notification Glass profile
    public static final String NOTIF_GLASS_SEPARATE = "notifGlassSeparate";
    public static final String NOW_BAR_MEDIA_GLASS = "nowBarMediaGlass";
    public static final String SMOOTH_POPUP_ANIM = "smoothPopupAnim";
    public static final String NOTIF_GLASS_LOOK = "notifGlassLook";
    public static final String NOTIF_GLASS_PLAIN = "notifGlassPlain";
    public static final String NOTIF_GLASS_TINT = "notifGlassTint";
    public static final String NOTIF_GLASS_SHINE = "notifGlassShine";
    public static final String NOTIF_GLASS_FROST = "notifGlassFrost";
    public static final String NOTIF_GLASS_REFRACTION = "notifGlassRefraction";
    public static final String NOTIF_GLASS_STROKE = "notifGlassStroke";
    public static final String NOTIF_GLASS_LIFT = "notifGlassLift";

    // Glyphbar status bar icon customization
    public static final String GB_ENABLED = "gb_enabled";
    public static final String GB_BATTERY_ENABLED = "gb_battery_enabled";
    public static final String GB_CHARGING_CHIP = "gb_charging_chip";
    public static final String GB_CHARGING_RIPPLE = "gb_charging_ripple";
    public static final String GB_BATTERY_PERCENT_INSIDE = "gb_battery_percent_inside";
    public static final String GB_STYLE_SIGNAL = "gb_style_signal";
    public static final String GB_STYLE_WIFI = "gb_style_wifi";
    public static final String GB_STYLE_5G = "gb_style_5g";
    public static final String GB_STYLE_4G = "gb_style_4g";
    public static final String GB_STYLE_STATUS = "gb_style_status";
    public static final String GB_SIZE_SIGNAL = "gb_size_signal";
    public static final String GB_SIZE_WIFI = "gb_size_wifi";
    public static final String GB_SIZE_5G = "gb_size_5g";
    public static final String GB_SIZE_4G = "gb_size_4g";
    public static final String GB_SIZE_STATUS = "gb_size_status";

    public static final List<FloatSetting> FLOAT_SETTINGS = List.of(
            new FloatSetting("blurCustom", 1.0f, 0.0f, 2.5f),
            new FloatSetting("jelly", 1.0f, 0.0f, 1.5f),
            new FloatSetting(LANDSCAPE_SCALE, 0.0f, 0.0f, 1.2f),
            new FloatSetting(LANDSCAPE_TOP, 0.0f, 0.0f, 64.0f),
            new FloatSetting(GLASS_REFRACTION, 1.0f, 0.0f, 2.0f),
            new FloatSetting(GLASS_STROKE, 1.0f, 0.3f, 2.5f),
            new FloatSetting(GLASS_LIFT, 1.0f, 0.0f, 2.0f),
            new FloatSetting(OUTLINE_BORDER_ALPHA, 0.36f, 0.05f, 0.90f),
            new FloatSetting(OUTLINE_FILL_ALPHA, 0.22f, 0.00f, 0.60f),
            new FloatSetting(NOTIF_GLASS_TINT, 1.0f, 0.0f, 2.5f),
            new FloatSetting(NOTIF_GLASS_SHINE, 1.0f, 0.0f, 2.0f),
            new FloatSetting(NOTIF_GLASS_FROST, 1.0f, 0.0f, 1.6f),
            new FloatSetting(NOTIF_GLASS_REFRACTION, 1.0f, 0.0f, 2.0f),
            new FloatSetting(NOTIF_GLASS_STROKE, 1.0f, 0.3f, 2.5f),
            new FloatSetting(NOTIF_GLASS_LIFT, 1.0f, 0.0f, 2.0f));
    public static final List<String> STRING_SETTINGS = List.of(
            KEY_TUNE, "layout", "places", "pins", "pager_sizes",
            "land_layout", "land_places", "land_pins", "land_pager_sizes");

    static {
        boolean t = true;
        boolean f = false;
        BOOLEAN_SETTINGS = List.of(
                new BooleanSetting("notifGlass", t),
                new BooleanSetting("systemIcons", f),
                new BooleanSetting("tileNames", t),
                new BooleanSetting("notifSwipe", t),
                new BooleanSetting("footerGlass", t),
                new BooleanSetting("livingFlow", t),
                new BooleanSetting(PRISMA_BRISA, t),
                new BooleanSetting("mediaCoverColors", t),
                new BooleanSetting("arrivalStroke", t),
                new BooleanSetting(PIN_PRESS_LIGHT, f),
                new BooleanSetting(ACTION_SPLASH, f),
                new BooleanSetting(RICH_HAPTICS, f),
                new BooleanSetting(LAYERED_OVERSCROLL, t),
                new BooleanSetting(WIDE_WIFI, f),
                new BooleanSetting(WIDE_BLUETOOTH, f),
                new BooleanSetting(WIDE_MOBILE_DATA, f),
                new BooleanSetting(LAND_SEPARATE, t),
                new BooleanSetting(LAND_TILE_NAMES, t),
                new BooleanSetting(LAND_WIDE_WIFI, f),
                new BooleanSetting(LAND_WIDE_BLUETOOTH, f),
                new BooleanSetting(LAND_WIDE_MOBILE_DATA, f),
                new BooleanSetting(SHADE_OPEN_ANIM, f),
                new BooleanSetting(PANEL_SWIPE_ANIM, t),
                new BooleanSetting(DISABLE_PANEL_SWIPE, f),
                new BooleanSetting(SWIPE_HAPTICS, t),
                new BooleanSetting(NOTIF_SWIPE_HAPTICS, t),
                new BooleanSetting(NOTIF_GLASS_SEPARATE, f),
                new BooleanSetting(NOW_BAR_MEDIA_GLASS, t),
                new BooleanSetting(SMOOTH_POPUP_ANIM, t),
                new BooleanSetting(GB_ENABLED, t),
                new BooleanSetting(GB_BATTERY_ENABLED, f),
                new BooleanSetting(GB_CHARGING_CHIP, f),
                new BooleanSetting(GB_CHARGING_RIPPLE, f),
                new BooleanSetting(GB_BATTERY_PERCENT_INSIDE, t));
        INT_SETTINGS = List.of(
                new IntSetting("look", 0, 0, 4),
                new IntSetting("glassTint", 1, 0, 2),
                new IntSetting("edgeShine", 1, 0, 2),
                new IntSetting("blur", 1, 0, 3),
                new IntSetting("tileRows", 3, 1, 4),
                new IntSetting("notifRadius", 34, 0, 48),
                new IntSetting(KEY_PLAIN, 0, 0, 2),
                new IntSetting("iconColours", 0, 0, 2),
                new IntSetting("customColour", Palette.BLUE, Integer.MIN_VALUE, Integer.MAX_VALUE),
                new IntSetting("pullSplit", 50, 20, 80),
                new IntSetting(LAND_DENSITY, 1, 0, 2),
                new IntSetting(LAND_TILE_ROWS, 3, 1, 4),
                new IntSetting(SHADE_ANIM_STYLE, 0, 0, 1),
                new IntSetting(STATUS_BAR_MODE, 1, 0, 2),
                new IntSetting(SHADE_OPEN_BOUNCE, 50, 0, 100),
                new IntSetting(SHADE_OPEN_DURATION, 340, 140, 650),
                new IntSetting(PANEL_SWIPE_BOUNCE, 45, 0, 100),
                new IntSetting(PANEL_SWIPE_SPEED, 320, 120, 600),
                new IntSetting(SWIPE_HAPTIC_STYLE, 1, 0, 3),
                new IntSetting(SWIPE_HAPTIC_STRENGTH, 65, 10, 100),
                new IntSetting(NOTIF_GLASS_LOOK, 0, 0, 4),
                new IntSetting(NOTIF_GLASS_PLAIN, 0, 0, 2),
                new IntSetting(NOTIF_CLOCK_GAP, 10, 4, 32),
                new IntSetting(GB_STYLE_SIGNAL, 0, 0, 52),
                new IntSetting(GB_STYLE_WIFI, 0, 0, 35),
                new IntSetting(GB_STYLE_5G, 0, 0, 69),
                new IntSetting(GB_STYLE_4G, 0, 0, 69),
                new IntSetting(GB_STYLE_STATUS, 0, 0, 1),
                new IntSetting(GB_SIZE_SIGNAL, 100, 70, 130),
                new IntSetting(GB_SIZE_WIFI, 100, 70, 130),
                new IntSetting(GB_SIZE_5G, 100, 70, 130),
                new IntSetting(GB_SIZE_4G, 100, 70, 130),
                new IntSetting(GB_SIZE_STATUS, 100, 70, 130));
    }

    private ControlSettings() {
    }

    public static final class BooleanSetting {
        public final boolean defaultValue;
        public final String key;
        private BooleanSetting(String str, boolean z) { this.key = str; this.defaultValue = z; }
    }

    public static final class IntSetting {
        public final int defaultValue;
        public final String key;
        public final int max;
        public final int min;
        private IntSetting(String str, int i, int i2, int i3) { this.key = str; this.defaultValue = i; this.min = i2; this.max = i3; }
        public int clamp(int i) { return Math.max(this.min, Math.min(this.max, i)); }
    }

    public static final class FloatSetting {
        public final float defaultValue;
        public final String key;
        public final float max;
        public final float min;
        private FloatSetting(String str, float f, float f2, float f3) { this.key = str; this.defaultValue = f; this.min = f2; this.max = f3; }
        public float clamp(float f) { return Float.isNaN(f) ? this.defaultValue : Math.max(this.min, Math.min(this.max, f)); }
    }

    public static String[] booleanKeys() {
        String[] arr = new String[BOOLEAN_SETTINGS.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = BOOLEAN_SETTINGS.get(i).key;
        return arr;
    }

    public static boolean[] booleanDefaults() {
        boolean[] arr = new boolean[BOOLEAN_SETTINGS.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = BOOLEAN_SETTINGS.get(i).defaultValue;
        return arr;
    }

    public static String[] intKeys() {
        String[] arr = new String[INT_SETTINGS.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = INT_SETTINGS.get(i).key;
        return arr;
    }

    public static int[] intDefaults() {
        int[] arr = new int[INT_SETTINGS.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = INT_SETTINGS.get(i).defaultValue;
        return arr;
    }

    public static int[] intMin() {
        int[] arr = new int[INT_SETTINGS.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = INT_SETTINGS.get(i).min;
        return arr;
    }

    public static int[] intMax() {
        int[] arr = new int[INT_SETTINGS.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = INT_SETTINGS.get(i).max;
        return arr;
    }
}
