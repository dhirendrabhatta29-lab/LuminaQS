package dev.colorcc.app;

import android.R;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import dev.colorcc.Palette;
import dev.colorcc.settings.ControlSettings;
import dev.colorcc.unified.Control;
import java.util.Iterator;
import java.util.Map;

final class CcStore {
    private static final String PREFS_NAME = "colorcc_qs_store";
    static volatile int currentAccent = -15374872;
    private final Runnable changed;
    private final Context context;
    private final SharedPreferences local;
    private boolean running;
    private Bundle values;
    private final BroadcastReceiver state = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Bundle extras = intent.getExtras();
            if (extras == null) {
                return;
            }
            CcStore.this.running = extras.getBoolean("running", false);
            if (CcStore.this.local.getAll().isEmpty()) {
                CcStore.this.values = extras;
                CcStore.this.saveAllToLocal(extras);
                CcStore.this.mirrorSliderOptions();
                CcStore.this.mirrorLook();
                CcStore.this.changed.run();
            }
        }
    };

    CcStore(Context context, Runnable runnable) {
        this.context = context;
        this.changed = runnable;
        this.local = context.getSharedPreferences(PREFS_NAME, 0);
        Bundle b = defaults();
        loadFromLocal(b);
        importLayoutPrefsFromDp(b);
        this.values = b;
    }

    private static Bundle defaults() {
        Bundle bundle = new Bundle();
        for (int i = 0; i < Control.BOOLEANS.length; i++) {
            bundle.putBoolean(Control.BOOLEANS[i], Control.BOOLEAN_DEFAULTS[i]);
        }
        for (int i2 = 0; i2 < Control.INTS.length; i2++) {
            bundle.putInt(Control.INTS[i2], Control.INT_DEFAULTS[i2]);
        }
        for (ControlSettings.FloatSetting floatSetting : Control.FLOATS) {
            bundle.putFloat(floatSetting.key, floatSetting.defaultValue);
        }
        Iterator<String> it = Control.STRINGS.iterator();
        while (it.hasNext()) {
            bundle.putString(it.next(), "");
        }
        return bundle;
    }

    private void loadFromLocal(Bundle target) {
        Map<String, ?> all = this.local.getAll();
        if (all == null || all.isEmpty()) {
            return;
        }
        for (String key : Control.BOOLEANS) {
            Object v = all.get(key);
            if (v instanceof Boolean b) {
                target.putBoolean(key, b);
            }
        }
        for (String key : Control.INTS) {
            Object v = all.get(key);
            if (v instanceof Integer n) {
                target.putInt(key, n);
            }
        }
        for (ControlSettings.FloatSetting fs : Control.FLOATS) {
            Object v = all.get(fs.key);
            if (v instanceof Float f) {
                target.putFloat(fs.key, fs.clamp(f));
            }
        }
        for (String key : Control.STRINGS) {
            Object v = all.get(key);
            if (v instanceof String s) {
                target.putString(key, s);
            }
        }
    }

    void saveAllToLocal(Bundle b) {
        SharedPreferences.Editor ed = this.local.edit();
        for (String key : Control.BOOLEANS) {
            if (b.containsKey(key)) {
                ed.putBoolean(key, b.getBoolean(key));
            }
        }
        for (String key : Control.INTS) {
            if (b.containsKey(key)) {
                ed.putInt(key, b.getInt(key));
            }
        }
        for (ControlSettings.FloatSetting fs : Control.FLOATS) {
            if (b.containsKey(fs.key)) {
                ed.putFloat(fs.key, b.getFloat(fs.key));
            }
        }
        for (String key : Control.STRINGS) {
            if (b.containsKey(key)) {
                ed.putString(key, b.getString(key, ""));
            }
        }
        ed.apply();
    }

    void push() {
        if (this.local.getAll().isEmpty()) {
            return;
        }
        SharedPreferences.Editor remote = Framework.remote("colorcc");
        if (remote != null) {
            for (Map.Entry<String, ?> entry : this.local.getAll().entrySet()) {
                Framework.write(remote, entry.getKey(), entry.getValue());
            }
            remote.apply();
        }
        Intent intent = new Intent(Control.ACTION_SET);
        for (String key : Control.BOOLEANS) {
            if (this.values.containsKey(key)) {
                intent.putExtra(key, this.values.getBoolean(key));
            }
        }
        for (String key : Control.INTS) {
            if (this.values.containsKey(key)) {
                intent.putExtra(key, this.values.getInt(key));
            }
        }
        for (ControlSettings.FloatSetting fs : Control.FLOATS) {
            if (this.values.containsKey(fs.key)) {
                intent.putExtra(fs.key, this.values.getFloat(fs.key));
            }
        }
        for (String key : Control.STRINGS) {
            if (this.values.containsKey(key)) {
                intent.putExtra(key, this.values.getString(key, ""));
            }
        }
        pushAllLayoutPrefsToDp();
        send(intent);
    }

    void resume() {
        this.context.registerReceiver(this.state, new IntentFilter(Control.ACTION_STATE), 2);
        this.running = false;
        request();
        push();
    }

    void pause() {
        try {
            this.context.unregisterReceiver(this.state);
        } catch (IllegalArgumentException unused) {
        }
    }

    void request() {
        send(new Intent(Control.ACTION_GET));
    }

    boolean running() {
        return this.running;
    }

    boolean flag(String str) {
        return this.values.getBoolean(str);
    }

    int number(String str) {
        return this.values.getInt(str);
    }

    float decimal(String str, float f) {
        return this.values.getFloat(str, f);
    }

    String text(String str) {
        String string = this.values.getString(str);
        return string == null ? "" : string;
    }

    int accent() {
        int iNumber;
        int iNumber2 = number("iconColours");
        if (iNumber2 == 1) {
            iNumber = this.context.getColor(R.color.system_accent1_600);
        } else {
            iNumber = iNumber2 == 2 ? number("customColour") | 0xFF000000 : Palette.BLUE;
        }
        currentAccent = iNumber;
        return iNumber;
    }

    private void writeRemote(String key, Object val) {
        SharedPreferences.Editor remote = Framework.remote("colorcc");
        if (remote != null) {
            Framework.write(remote, key, val);
            remote.apply();
        }
    }

    void put(String str, boolean z) {
        this.values.putBoolean(str, z);
        this.local.edit().putBoolean(str, z).apply();
        syncLayoutKeyToDp(str, Boolean.valueOf(z));
        writeRemote(str, Boolean.valueOf(z));
        if ("livingFlow".equals(str) || ControlSettings.PRISMA_BRISA.equals(str)) {
            mirrorSliderOptions();
        }
        send(new Intent(Control.ACTION_SET).putExtra(str, z));
        mirrorLook();
        this.changed.run();
    }

    void put(String str, int i) {
        this.values.putInt(str, i);
        this.local.edit().putInt(str, i).apply();
        writeRemote(str, Integer.valueOf(i));
        send(new Intent(Control.ACTION_SET).putExtra(str, i));
        mirrorLook();
        this.changed.run();
    }

    void put(String str, float f) {
        this.values.putFloat(str, f);
        this.local.edit().putFloat(str, f).apply();
        writeRemote(str, Float.valueOf(f));
        send(new Intent(Control.ACTION_SET).putExtra(str, f));
        this.changed.run();
    }

    void put(String str, String str2) {
        this.values.putString(str, str2);
        String safeStr = str2 == null ? "" : str2;
        this.local.edit().putString(str, safeStr).apply();
        syncLayoutKeyToDp(str, safeStr);
        writeRemote(str, str2 == null ? "" : str2);
        send(new Intent(Control.ACTION_SET).putExtra(str, str2));
        mirrorLook();
        this.changed.run();
    }

    private void send(Intent intent) {
        intent.setPackage("com.android.systemui");
        this.context.sendBroadcast(intent);
    }

// --- colorcc device-protected layout sync ---
    // --- colorcc device-protected layout sync ---
    private SharedPreferences dpColorccPrefs() {
        return this.context.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
    }

    private void importLayoutPrefsFromDp(Bundle target) {
        try {
            SharedPreferences dp = dpColorccPrefs();
            if (dp.contains(ControlSettings.LAND_SEPARATE)) {
                boolean sep = dp.getBoolean(ControlSettings.LAND_SEPARATE, true);
                target.putBoolean(ControlSettings.LAND_SEPARATE, sep);
                this.local.edit().putBoolean(ControlSettings.LAND_SEPARATE, sep).apply();
            }
            String[] strKeys = {
                "layout", "places", "pins", "pager_sizes",
                "land_layout", "land_places", "land_pins", "land_pager_sizes"
            };
            SharedPreferences.Editor locEd = this.local.edit();
            boolean changedLoc = false;
            for (String k : strKeys) {
                if (dp.contains(k)) {
                    String v = dp.getString(k, "");
                    if (v != null && !v.isEmpty()) {
                        target.putString(k, v);
                        locEd.putString(k, v);
                        changedLoc = true;
                    }
                }
            }
            if (changedLoc) locEd.apply();
        } catch (Throwable ignored) {
        }
    }

    private void syncLayoutKeyToDp(String key, Object val) {
        try {
            if (!ControlSettings.LAND_SEPARATE.equals(key)
                    && !"layout".equals(key) && !"places".equals(key)
                    && !"pins".equals(key) && !"pager_sizes".equals(key)
                    && !"land_layout".equals(key) && !"land_places".equals(key)
                    && !"land_pins".equals(key) && !"land_pager_sizes".equals(key)) {
                return;
            }
            SharedPreferences.Editor ed = dpColorccPrefs().edit();
            if (val instanceof Boolean b) ed.putBoolean(key, b);
            else if (val instanceof String s) ed.putString(key, s);
            ed.apply();
        } catch (Throwable ignored) {
        }
    }

    private void pushAllLayoutPrefsToDp() {
        try {
            SharedPreferences.Editor ed = dpColorccPrefs().edit();
            if (this.values.containsKey(ControlSettings.LAND_SEPARATE)) {
                ed.putBoolean(ControlSettings.LAND_SEPARATE, this.values.getBoolean(ControlSettings.LAND_SEPARATE, true));
            }
            String[] strKeys = {
                "layout", "places", "pins", "pager_sizes",
                "land_layout", "land_places", "land_pins", "land_pager_sizes"
            };
            for (String k : strKeys) {
                if (this.values.containsKey(k)) {
                    String v = this.values.getString(k, "");
                    if (v != null && !v.isEmpty()) {
                        ed.putString(k, v);
                    }
                }
            }
            ed.apply();
        } catch (Throwable ignored) {
        }
    }

    public void mirrorSliderOptions() {
        if (this.values.containsKey("livingFlow") && this.values.containsKey(ControlSettings.PRISMA_BRISA)) {
            this.context.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0).edit()
                    .putBoolean("livingFlow", flag("livingFlow"))
                    .putBoolean(ControlSettings.PRISMA_BRISA, flag(ControlSettings.PRISMA_BRISA))
                    .apply();
        }
    }

    void mirrorLook() {
        SharedPreferences.Editor editorRemote = Framework.remote("colorcc");
        if (editorRemote == null) {
            return;
        }
        String[] lookKeys = {"look", "glassTint", "edgeShine"};
        for (String key : lookKeys) {
            if (this.values.containsKey(key)) {
                editorRemote.putInt(key, this.values.getInt(key));
            }
        }
        editorRemote.putString(ControlSettings.KEY_TUNE, text(ControlSettings.KEY_TUNE));
        if (this.values.containsKey(ControlSettings.KEY_PLAIN)) {
            editorRemote.putInt(ControlSettings.KEY_PLAIN, this.values.getInt(ControlSettings.KEY_PLAIN));
        }
        editorRemote.apply();
    }
}
