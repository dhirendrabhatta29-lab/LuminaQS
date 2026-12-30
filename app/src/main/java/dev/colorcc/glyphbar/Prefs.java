package dev.colorcc.glyphbar;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import dev.colorcc.unified.Control;

public class Prefs {
    private static volatile long version = 1L;
    private long seenVersion = -1L;

    public Prefs(String pkg, String group) {
        this.seenVersion = version;
    }

    public static void bumpVersion() {
        version++;
    }

    private static String mapKey(String key) {
        switch (key) {
            case "style_signal": return "gb_style_signal";
            case "style_wifi": return "gb_style_wifi";
            case "style_5g": return "gb_style_5g";
            case "style_4g": return "gb_style_4g";
            case "style_status": return "gb_style_status";
            case "size_signal": return "gb_size_signal";
            case "size_wifi": return "gb_size_wifi";
            case "size_5g": return "gb_size_5g";
            case "size_4g": return "gb_size_4g";
            case "size_status": return "gb_size_status";
            case "percent_in_icon": return "gb_battery_percent_inside";
            default: return key;
        }
    }

    private static SharedPreferences sp() {
        try {
            Application app = (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (app != null) {
                return Control.prefs(app);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public boolean hasFileChanged() {
        return version != seenVersion;
    }

    public void reload() {
        seenVersion = version;
    }

    public int getInt(String key, int def) {
        SharedPreferences p = sp();
        if (p == null) return def;
        return p.getInt(mapKey(key), def);
    }

    public boolean getBoolean(String key, boolean def) {
        SharedPreferences p = sp();
        if (p == null) return def;
        return p.getBoolean(mapKey(key), def);
    }

    public static boolean isEnabled() {
        SharedPreferences p = sp();
        return p == null || p.getBoolean("gb_enabled", true);
    }

    public static boolean isBatteryEnabled() {
        SharedPreferences p = sp();
        return p != null && p.getBoolean("gb_battery_enabled", false);
    }

    public static boolean isChargingChipEnabled() {
        SharedPreferences p = sp();
        return p != null && p.getBoolean("gb_charging_chip", false);
    }

    public static boolean isChargingRippleEnabled() {
        SharedPreferences p = sp();
        return p != null && p.getBoolean("gb_charging_ripple", false);
    }

    public static Context appContext() {
        try {
            return (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
