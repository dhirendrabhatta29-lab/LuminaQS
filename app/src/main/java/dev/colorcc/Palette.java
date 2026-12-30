package dev.colorcc;

import android.R;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import dev.colorcc.settings.ControlSettings;
import java.util.Locale;

public final class Palette {
    public static final int AMBER = -936946;
    private static final float BASE_OPACITY = 0.3f;
    public static final int BLUE = -15374872;
    public static final int BLUE_LIGHT = -10773505;
    public static final int FILL = -83886081;
    public static final int GLASS_DARK = 452984831;
    public static final int GLASS_LIGHT = -1711276033;
    public static final int GREEN = -14700715;
    public static final int ICON_DARK = -350084566;
    public static final int ICON_DARK_OPAQUE = -14540246;
    public static final int ORANGE = -101120;
    public static final int PURPLE = -11651332;
    public static final int RED = -2286833;
    private static volatile Application application;
    private static volatile Tuning cachedTuning;
    private static volatile SharedPreferences prefs;

    private static final class Tuning {
        final String encoded;
        final float[][] levels;

        Tuning(String str) {
            this.encoded = str;
            this.levels = Logic.tunes(str, 3, 7);
        }
    }

    private Palette() {
    }

    private static Context app() {
        Application application2 = application;
        if (application2 != null) {
            return application2;
        }
        try {
            Application application3 = (Application) Class.forName("android.app.ActivityThread").getMethod("currentApplication", null).invoke(null, null);
            if (application3 != null) {
                application = application3;
            }
            return application3;
        } catch (Throwable unused) {
            return null;
        }
    }

    private static SharedPreferences prefs(Context context) {
        SharedPreferences sharedPreferences = prefs;
        if (sharedPreferences != null || context == null) {
            return sharedPreferences;
        }
        try {
            sharedPreferences = context.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
            prefs = sharedPreferences;
            return sharedPreferences;
        } catch (Throwable unused) {
            return sharedPreferences;
        }
    }

    public static boolean systemAccent(Context context) {
        if (context == null) {
            context = app();
        }
        SharedPreferences sharedPreferencesPrefs = prefs(context);
        return sharedPreferencesPrefs != null && sharedPreferencesPrefs.getBoolean("systemIcons", false);
    }

    private static SharedPreferences prefs() {
        SharedPreferences sharedPreferences = prefs;
        return sharedPreferences != null ? sharedPreferences : prefs(app());
    }

    public static int accent(Context context, String str) {
        if (context == null) {
            context = app();
        }
        if (context != null && systemAccent(context)) {
            try {
                return context.getColor(R.color.system_accent1_600);
            } catch (Throwable unused) {
            }
        }
        return roleAccent(str);
    }

    public static int accent(String str) {
        return accent(null, str);
    }

    public static int roleAccent(String str) {
        if (str == null) {
            return BLUE;
        }
        String lowerCase = str.toLowerCase(Locale.ROOT);
        if (has(lowerCase, "data", "cell")) {
            return GREEN;
        }
        if (has(lowerCase, "flashlight", "torch", "dnd", "disturb", "zen", "sleep", "bedtime")) {
            return PURPLE;
        }
        if (has(lowerCase, "airplane", "aeroplane", "flight")) {
            return ORANGE;
        }
        if (has(lowerCase, "rotat", "sound", "vibrat", "mute", "record", "ringer")) {
            return RED;
        }
        return has(lowerCase, "power", "battery", "saver", "eye", "bluelight") ? AMBER : BLUE;
    }

    private static boolean has(String str, String... strArr) {
        for (String str2 : strArr) {
            if (str.contains(str2)) {
                return true;
            }
        }
        return false;
    }

    public static int wash(boolean z, float f) {
        return GlassTokens.flatWash(GlassTokens.scaleAlpha(GlassTokens.inkFlat(z), Math.max(0.0f, f) / 0.3f), look(), plainColour(), z, true, tuning(0));
    }

    public static int look(SharedPreferences sharedPreferences) {
        if (sharedPreferences == null) {
            return 0;
        }
        return clamp(sharedPreferences.getInt("look", sharedPreferences.getBoolean("blur_only", false) ? 1 : 0), 4);
    }

    public static int plainColour(SharedPreferences sharedPreferences) {
        if (sharedPreferences == null) {
            return 0;
        }
        return clamp(sharedPreferences.getInt(ControlSettings.KEY_PLAIN, 0), 2);
    }

    public static int look() {
        return look(prefs());
    }

    private static int plainColour() {
        return plainColour(prefs());
    }

    public static int materialKey() {
        return (((((look() * 31) + plainColour()) * 31) + Float.floatToIntBits(tuning(0))) * 31) + Float.floatToIntBits(tuning(1));
    }

    private static int clamp(int i, int i2) {
        return Math.max(0, Math.min(i2, i));
    }

    public static float tuning(String str, int i, int i2, int i3) {
        if (i < 0 || i >= 3) {
            return 1.0f;
        }
        float f = Glass.OLD_STEPS[clamp(i3, 2)];
        if (str != null && !str.isEmpty()) {
            Tuning tuning = cachedTuning;
            if (tuning == null || !tuning.encoded.equals(str)) {
                tuning = new Tuning(str);
                cachedTuning = tuning;
            }
            f = tuning.levels[i][i2];
        }
        if (Float.isFinite(f)) {
            return Math.max(Glass.TUNE_RANGE[i2][0], Math.min(Glass.TUNE_RANGE[i2][1], f));
        }
        return 1.0f;
    }

    private static float tuning(int i) {
        SharedPreferences sharedPreferencesPrefs = prefs();
        if (sharedPreferencesPrefs == null) {
            return 1.0f;
        }
        return tuning(sharedPreferencesPrefs.getString(ControlSettings.KEY_TUNE, null), look(sharedPreferencesPrefs), i, clamp(sharedPreferencesPrefs.getInt(i == 0 ? "glassTint" : "edgeShine", 1), 2));
    }

    public static int styled(int i) {
        return GlassTokens.flatWash(i, look(), plainColour(), night(), true, tuning(0));
    }

    public static int rim(int i) {
        return GlassTokens.scaleAlpha(i, look() == 3 ? 0.0f : tuning(1));
    }

    public static boolean night() {
        Context contextApp = app();
        return contextApp == null || (contextApp.getResources().getConfiguration().uiMode & 48) == 32;
    }

    public static int track(int i) {
        return styled(i);
    }

    public static int idleIcon() {
        return GlassTokens.icon(true);
    }

    public static int label() {
        return GlassTokens.textPrimary(true);
    }

    public static int sheen(int i) {
        return GlassTokens.scaleAlpha(i, GlassTokens.usesBackdrop(look()) ? tuning(1) : 0.0f);
    }

    public static float rimLevel(float f) {
        if (look() == 3) {
            return 0.0f;
        }
        return Math.min(1.0f, f * tuning(1));
    }

    public static float sheenLevel(float f) {
        if (GlassTokens.usesBackdrop(look())) {
            return Math.min(1.0f, f * tuning(1));
        }
        return 0.0f;
    }

    public static int button(float f) {
        return wash(night(), f);
    }
}
