package dev.colorcc.unified;

import android.view.View;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

public final class NotificationBlurFix {
    private static final String ROW = "com.android.systemui.statusbar.notification.row.ActivatableNotificationView";
    private static final String BG_VIEW = "com.android.systemui.statusbar.notification.row.NotificationBackgroundView";
    private static final WeakHashMap<View, Boolean> CLEARED = new WeakHashMap<>();

    private static Class<?> bgViewClass;
    private static Field backgroundNormal;
    private static Field notifGlass;
    private static Method setBlurInfo;
    private static Method getBlurInfo;

    private NotificationBlurFix() {
    }

    static void install(XposedInterface xposedInterface, ClassLoader classLoader) {
        try {
            Class<?> cls = Class.forName(ROW, false, classLoader);
            try {
                bgViewClass = Class.forName(BG_VIEW, false, classLoader);
            } catch (Throwable ignored) {
            }
            Field declaredField = cls.getDeclaredField("mBackgroundNormal");
            backgroundNormal = declaredField;
            declaredField.setAccessible(true);

            Class<?> blurInfoCls = Class.forName("android.view.SemBlurInfo");
            setBlurInfo = View.class.getMethod("semSetBlurInfo", blurInfoCls);
            try {
                getBlurInfo = View.class.getMethod("semGetBlurInfo");
            } catch (Throwable ignored) {
            }

            Field declaredField2 = Class.forName("dev.colorcc.Hook").getDeclaredField("notifGlass");
            notifGlass = declaredField2;
            declaredField2.setAccessible(true);

            xposedInterface.hook(cls.getDeclaredMethod("isBlurBackground", (Class<?>[]) null)).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    return NotificationBlurFix.lambda$install$0(chain);
                }
            });

            xposedInterface.hook(setBlurInfo).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    return NotificationBlurFix.lambda$hookSetBlur$1(chain);
                }
            });

            xposedInterface.log(4, "ColorCC", "notification card blur handled by Glass UI (loop-free)");
        } catch (Throwable th) {
            xposedInterface.log(6, "ColorCC", "notification card blur not hooked", th);
        }
    }

    static Object lambda$install$0(XposedInterface.Chain chain) {
        if (!glassOn()) {
            try {
                return chain.proceed();
            } catch (Throwable th) {
                if (th instanceof RuntimeException r) throw r;
                if (th instanceof Error e) throw e;
                throw new RuntimeException(th);
            }
        }
        clearBlurOnce(chain.getThisObject());
        return Boolean.FALSE;
    }

    static Object lambda$hookSetBlur$1(XposedInterface.Chain chain) {
        Object target = chain.getThisObject();
        try {
            if (bgViewClass == null || !bgViewClass.isInstance(target)) {
                return chain.proceed();
            }
            View v = (View) target;
            if (!glassOn()) {
                synchronized (CLEARED) {
                    CLEARED.remove(v);
                }
                return chain.proceed();
            }
            Object arg = chain.getArg(0);
            if (isAlreadyCleared(v)) {
                // Already cleared: drop both redundant null resets and Samsung blur attempts
                // with zero view invalidations and zero logcat spam.
                return null;
            }
            synchronized (CLEARED) {
                CLEARED.put(v, Boolean.TRUE);
            }
            if (arg != null) {
                return chain.proceed(new Object[]{null});
            }
            return chain.proceed();
        } catch (Throwable th) {
            if (th instanceof RuntimeException r) throw r;
            if (th instanceof Error e) throw e;
            throw new RuntimeException(th);
        }
    }

    private static boolean isAlreadyCleared(View v) {
        synchronized (CLEARED) {
            if (CLEARED.containsKey(v)) {
                return true;
            }
        }
        if (getBlurInfo != null) {
            try {
                if (getBlurInfo.invoke(v) == null) {
                    synchronized (CLEARED) {
                        CLEARED.put(v, Boolean.TRUE);
                    }
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static boolean glassOn() {
        try {
            return notifGlass != null && notifGlass.getBoolean(null);
        } catch (Throwable unused) {
            return false;
        }
    }

    private static void clearBlurOnce(Object row) {
        try {
            Object obj2 = backgroundNormal.get(row);
            if (!(obj2 instanceof View v)) {
                return;
            }
            if (isAlreadyCleared(v)) {
                return;
            }
            synchronized (CLEARED) {
                CLEARED.put(v, Boolean.TRUE);
            }
            setBlurInfo.invoke(v, (Object) null);
        } catch (Throwable ignored) {
        }
    }
}
