package dev.colorcc.app;

import android.content.SharedPreferences;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import java.util.HashSet;
import java.util.Set;

final class Framework {
    static final String SUI = "com.android.systemui";
    private static boolean listening;
    private static Runnable onBind;
    private static volatile XposedService service;

    private Framework() {
    }

    static synchronized void listen(Runnable runnable) {
        onBind = runnable;
        if (listening) {
            return;
        }
        listening = true;
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService xposedService) {
                Framework.service = xposedService;
                Runnable runnable2 = Framework.onBind;
                if (runnable2 != null) {
                    runnable2.run();
                }
            }

            @Override
            public void onServiceDied(XposedService xposedService) {
                Framework.service = null;
            }
        });
    }

    static synchronized void forget(Runnable runnable) {
        if (onBind == runnable) {
            onBind = null;
        }
    }

    static SharedPreferences.Editor remote(String str) {
        XposedService xposedService = service;
        if (xposedService == null) {
            return null;
        }
        try {
            return xposedService.getRemotePreferences(str).edit();
        } catch (Throwable unused) {
            return null;
        }
    }

    static void write(SharedPreferences.Editor editor, String str, Object obj) {
        if (obj == null) {
            editor.remove(str);
            return;
        }
        if (obj instanceof Boolean) {
            editor.putBoolean(str, ((Boolean) obj).booleanValue());
            return;
        }
        if (obj instanceof Integer) {
            editor.putInt(str, ((Integer) obj).intValue());
            return;
        }
        if (obj instanceof Long) {
            editor.putLong(str, ((Long) obj).longValue());
            return;
        }
        if (obj instanceof Float) {
            editor.putFloat(str, ((Float) obj).floatValue());
        } else if (obj instanceof String) {
            editor.putString(str, (String) obj);
        } else if (obj instanceof Set) {
            editor.putStringSet(str, new HashSet((Set) obj));
        }
    }

    static boolean root(String str) {
        try {
            return Runtime.getRuntime().exec(new String[]{"su", "-c", str}).waitFor() == 0;
        } catch (Throwable unused) {
            return false;
        }
    }

    static boolean restartSystemUi() {
        return root("killall com.android.systemui:edgelighting 2>/dev/null; killall com.android.systemui");
    }
}
