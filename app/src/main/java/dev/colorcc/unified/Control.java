package dev.colorcc.unified;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import dev.colorcc.GlassEffects;
import dev.colorcc.settings.ControlSettings;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

public final class Control {
    public static final String ACTION_GET = "dev.luminaqs.action.GET";
    public static final String ACTION_SET = "dev.luminaqs.action.SET";
    public static final String ACTION_STATE = "dev.luminaqs.action.STATE";
    public static final String APP_PACKAGE = "dev.luminaqs";
    public static final String PERMISSION = "dev.luminaqs.permission.CONTROL";
    private static int attempts;
    private static XposedInterface module;
    private static boolean registered;
    private static boolean remoteSynced;
    private static SharedPreferences.OnSharedPreferenceChangeListener remoteListener;
    public static final String[] BOOLEANS = ControlSettings.booleanKeys();
    public static final boolean[] BOOLEAN_DEFAULTS = ControlSettings.booleanDefaults();
    public static final String[] INTS = ControlSettings.intKeys();
    public static final int[] INT_DEFAULTS = ControlSettings.intDefaults();
    public static final int[] INT_MIN = ControlSettings.intMin();
    public static final int[] INT_MAX = ControlSettings.intMax();
    public static final List<ControlSettings.FloatSetting> FLOATS = ControlSettings.FLOAT_SETTINGS;
    public static final List<String> STRINGS = ControlSettings.STRING_SETTINGS;

    private Control() {
    }

    static void install(XposedInterface xposedInterface) {
        module = xposedInterface;
        preSyncFromModule(xposedInterface);
        installHapticGuard(xposedInterface);
        tryRegister();
        if (!registered) {
            new Handler(Looper.getMainLooper()).post(Control::tryRegister);
        }
    }

    static void preSyncFromModule(XposedInterface xposedInterface) {
        if (xposedInterface == null) {
            return;
        }
        try {
            Class<?> atCls = Class.forName("android.app.ActivityThread");
            Object at = atCls.getMethod("currentActivityThread").invoke(null);
            Context sysCtx = at != null ? (Context) atCls.getMethod("getSystemContext").invoke(at) : null;
            if (sysCtx != null) {
                SharedPreferences remote = xposedInterface.getRemotePreferences("colorcc");
                if (remote != null) {
                    SharedPreferences local = sysCtx.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
                    Map<String, ?> all = remote.getAll();
                    if (all != null && !all.isEmpty()) {
                        SharedPreferences.Editor ed = local.edit();
                        copyMap(all, ed);
                        ed.commit();
                    }
                    GlassEffects.sync(local);
                    FluidMotion.refreshSideSlide();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void installHapticGuard(XposedInterface xposedInterface) {
        if (xposedInterface == null) {
            return;
        }
        try {
            XposedInterface.Hooker viewGuard = chain -> {
                if (dev.colorcc.GlassEffects.shouldSuppressViewHaptic(chain.getThisObject())) {
                    return Boolean.FALSE;
                }
                return chain.proceed();
            };
            for (Method m : View.class.getDeclaredMethods()) {
                String n = m.getName();
                if ("performHapticFeedback".equals(n) || "semPerformHapticFeedback".equals(n)) {
                    try {
                        xposedInterface.hook(m).intercept(viewGuard);
                    } catch (Throwable ignored) {
                    }
                }
            }
            for (Method m : android.os.Vibrator.class.getDeclaredMethods()) {
                String n = m.getName();
                if (("vibrate".equals(n) || "semVibrate".equals(n)) && m.getParameterCount() > 0) {
                    final boolean isVoid = m.getReturnType() == Void.TYPE;
                    try {
                        xposedInterface.hook(m).intercept(chain -> {
                            if (dev.colorcc.GlassEffects.shouldSuppressVibrator(chain.getArg(0))) {
                                return isVoid ? null : Boolean.FALSE;
                            }
                            return chain.proceed();
                        });
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void log(String str, Throwable th) {
        XposedInterface xposedInterface = module;
        if (xposedInterface != null) {
            if (th == null) {
                xposedInterface.log(4, "ColorCC", str);
            } else {
                xposedInterface.log(6, "ColorCC", str, th);
            }
        }
    }

    private static Application app() {
        try {
            return (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication", (Class<?>[]) null)
                    .invoke(null, (Object[]) null);
        } catch (Throwable unused) {
            return null;
        }
    }

    private static void syncRemoteIntoLocal(Context context) {
        if (remoteSynced || module == null || context == null) {
            return;
        }
        remoteSynced = true;
        try {
            SharedPreferences remote = module.getRemotePreferences("colorcc");
            if (remote == null) {
                return;
            }
            final Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            SharedPreferences local = appCtx.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
            Map<String, ?> all = remote.getAll();
            if (all != null && !all.isEmpty()) {
                SharedPreferences.Editor ed = local.edit();
                copyMap(all, ed);
                ed.commit();
                GlassEffects.sync(local);
                FluidMotion.refreshSideSlide();
                applyLive();
            }
            remoteListener = (sp, key) -> {
                try {
                    Map<String, ?> updated = sp.getAll();
                    if (updated != null) {
                        SharedPreferences localSp = appCtx.createDeviceProtectedStorageContext()
                                .getSharedPreferences("colorcc", 0);
                        SharedPreferences.Editor ed = localSp.edit();
                        copyMap(updated, ed);
                        ed.commit();
                        GlassEffects.sync(localSp);
                        FluidMotion.refreshSideSlide();
                        applyLive();
                    }
                } catch (Throwable th) {
                    log("remote prefs sync failed", th);
                }
            };
            remote.registerOnSharedPreferenceChangeListener(remoteListener);
        } catch (Throwable th) {
            log("remote prefs unavailable", th);
        }
    }

    private static void copyMap(Map<String, ?> src, SharedPreferences.Editor ed) {
        for (Map.Entry<String, ?> entry : src.entrySet()) {
            String k = entry.getKey();
            if (isLayoutProfileKey(k)) {
                continue;
            }
            Object v = entry.getValue();
            if (v instanceof Boolean b) {
                ed.putBoolean(k, b);
            } else if (v instanceof Integer i) {
                ed.putInt(k, i);
            } else if (v instanceof Float f) {
                ed.putFloat(k, f);
            } else if (v instanceof String s) {
                ed.putString(k, s);
            }
        }
    }

    public static void tryRegister() {
        if (registered) {
            return;
        }
        Application applicationApp = app();
        if (applicationApp == null) {
            int i = attempts;
            attempts = i + 1;
            if (i < 600) {
                new Handler(Looper.getMainLooper()).postDelayed(Control::tryRegister, 25L);
                return;
            }
            return;
        }
        syncRemoteIntoLocal(applicationApp);
        try {
            IntentFilter intentFilter = new IntentFilter();
            intentFilter.addAction(ACTION_SET);
            intentFilter.addAction(ACTION_GET);
            applicationApp.registerReceiver(new Receiver(), intentFilter, PERMISSION, null, 2);
            registered = true;
            Report.attach(applicationApp);
            try {
                IntentFilter intentFilter2 = new IntentFilter("android.intent.action.SCREEN_OFF");
                intentFilter2.addAction("android.intent.action.SCREEN_ON");
                applicationApp.registerReceiver(PanelFixes.screenOff(), intentFilter2, 4);
            } catch (Throwable th) {
                log("screen-off status row reset not registered", th);
            }
            GlassEffects.ensureLoaded(applicationApp);
            FluidMotion.prepare(applicationApp);
            FluidMotion.refreshSideSlide();
            log("suite control ready", null);
        } catch (Throwable th2) {
            log("suite control not registered", th2);
        }
    }

    public static SharedPreferences prefs(Context context) {
        syncRemoteIntoLocal(context);
        return context.createDeviceProtectedStorageContext().getSharedPreferences("colorcc", 0);
    }

    public static Bundle state(SharedPreferences sharedPreferences) {
        Bundle bundle = new Bundle();
        int i = 0;
        int i2 = 0;
        while (true) {
            String[] strArr = BOOLEANS;
            if (i2 >= strArr.length) {
                break;
            }
            String str = strArr[i2];
            bundle.putBoolean(str, sharedPreferences.getBoolean(str, BOOLEAN_DEFAULTS[i2]));
            i2++;
        }
        while (true) {
            String[] strArr2 = INTS;
            if (i >= strArr2.length) {
                break;
            }
            String str2 = strArr2[i];
            bundle.putInt(str2, sharedPreferences.getInt(str2, INT_DEFAULTS[i]));
            i++;
        }
        for (ControlSettings.FloatSetting floatSetting : FLOATS) {
            bundle.putFloat(floatSetting.key, sharedPreferences.getFloat(floatSetting.key, floatSetting.defaultValue));
        }
        for (String str3 : STRINGS) {
            bundle.putString(str3, sharedPreferences.getString(str3, ""));
        }
        bundle.putBoolean("running", true);
        return bundle;
    }

    private static final class Receiver extends BroadcastReceiver {
        private Receiver() {
        }

        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                SharedPreferences sharedPreferencesPrefs = Control.prefs(context);
                if (Control.ACTION_SET.equals(intent.getAction())) {
                    SharedPreferences.Editor editorEdit = sharedPreferencesPrefs.edit();
                    for (int i = 0; i < Control.BOOLEANS.length; i++) {
                        if (intent.hasExtra(Control.BOOLEANS[i])) {
                            editorEdit.putBoolean(Control.BOOLEANS[i], intent.getBooleanExtra(Control.BOOLEANS[i], Control.BOOLEAN_DEFAULTS[i]));
                        }
                    }
                    for (int i2 = 0; i2 < Control.INTS.length; i2++) {
                        if (intent.hasExtra(Control.INTS[i2])) {
                            editorEdit.putInt(Control.INTS[i2], Math.max(Control.INT_MIN[i2], Math.min(Control.INT_MAX[i2], intent.getIntExtra(Control.INTS[i2], Control.INT_DEFAULTS[i2]))));
                        }
                    }
                    for (ControlSettings.FloatSetting floatSetting : Control.FLOATS) {
                        if (intent.hasExtra(floatSetting.key)) {
                            editorEdit.putFloat(floatSetting.key, floatSetting.clamp(intent.getFloatExtra(floatSetting.key, floatSetting.defaultValue)));
                        }
                    }
                    for (String str : Control.STRINGS) {
                        if (isLayoutProfileKey(str)) {
                            continue;
                        }
                        if (intent.hasExtra(str)) {
                            String stringExtra = intent.getStringExtra(str);
                            if (stringExtra == null || stringExtra.isEmpty()) {
                                editorEdit.remove(str);
                            } else if (stringExtra.length() <= 4096) {
                                editorEdit.putString(str, stringExtra);
                            }
                        }
                    }
                    editorEdit.commit();
                    GlassEffects.sync(sharedPreferencesPrefs);
                    FluidMotion.refreshSideSlide();
                    Control.applyLive();
                }
                if (Control.ACTION_GET.equals(intent.getAction())) {
                    Report.publishNow();
                }
                context.sendBroadcast(new Intent(Control.ACTION_STATE).setPackage(APP_PACKAGE).putExtras(Control.state(sharedPreferencesPrefs)));
            } catch (Throwable th) {
                Control.log("suite control request failed", th);
            }
        }
    }

    public static void applyLive() {
        dev.colorcc.glyphbar.Prefs.bumpVersion();
        dev.colorcc.glyphbar.IconStyle.reload();
        try {
            Field declaredField = Class.forName("dev.colorcc.Hook").getDeclaredField("panel");
            declaredField.setAccessible(true);
            Object obj = declaredField.get(null);
            if (obj instanceof View) {
                final View view = (View) obj;
                view.post(() -> Control.lambda$applyLive$0(view));
            }
        } catch (Throwable th) {
            log("live apply skipped", th);
        }
    }

    private static boolean isLayoutProfileKey(String key) {
        return "layout".equals(key)
                || "places".equals(key)
                || "pins".equals(key)
                || "pager_sizes".equals(key)
                || "land_layout".equals(key)
                || "land_places".equals(key)
                || "land_pins".equals(key)
                || "land_pager_sizes".equals(key);
    }

    static void lambda$applyLive$0(View view) {
        try {
            Class<?> cls = view.getClass();
            Method declaredMethod = cls.getDeclaredMethod("reloadOptions", (Class<?>[]) null);
            declaredMethod.setAccessible(true);
            declaredMethod.invoke(view, (Object[]) null);
            Method declaredMethod2 = cls.getDeclaredMethod("reglaze", View.class);
            declaredMethod2.setAccessible(true);
            declaredMethod2.invoke(null, view);
            Method declaredMethod3 = cls.getDeclaredMethod("redrawNotifications", (Class<?>[]) null);
            declaredMethod3.setAccessible(true);
            declaredMethod3.invoke(view, (Object[]) null);
            if (view instanceof android.view.ViewGroup vg) {
                dev.colorcc.FreeformLayoutHelper.reapplyCurrentProfile(vg);
                dev.colorcc.LandscapeHelper.adjustLandscapeLayout(vg);
            }
        } catch (Throwable th) {
            log("live apply incomplete (applies on next panel open)", th);
        }
    }
}
