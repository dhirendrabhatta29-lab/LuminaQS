package dev.colorcc.unified;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import dev.colorcc.report.ReportBook;
import io.github.libxposed.api.XposedInterface;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;

public final class Report {
    public static final String CRASH_SETTING = "glassui_last_crash";
    private static final long PUBLISH_EVERY_MS = 15000;
    public static final String SETTING = "glassui_report";
    private static final String SUI = "com.android.systemui";
    private static volatile boolean began;
    private static volatile Context context;
    private static Handler handler;
    private static long lastPublish;
    private static volatile XposedInterface module;
    private static volatile String previousCrash;
    private static final File CRASH_FILE = new File("/data/user_de/0/com.android.systemui/files/glassui_last_crash.txt");
    static final int SETTING_MAX_CHARS = 32000;
    private static final ReportBook BOOK = new ReportBook(260, 320, 12, SETTING_MAX_CHARS);

    private Report() {
    }

    public static XposedInterface wrap(final XposedInterface xposedInterface) {
        if (xposedInterface == null || Proxy.isProxyClass(xposedInterface.getClass())) {
            return xposedInterface;
        }
        return (XposedInterface) Proxy.newProxyInstance(XposedInterface.class.getClassLoader(), new Class[]{XposedInterface.class}, new InvocationHandler() {
            @Override
            public Object invoke(Object obj, Method method, Object[] objArr) throws Throwable {
                return Report.lambda$wrap$0(xposedInterface, obj, method, objArr);
            }
        });
    }

    static Object lambda$wrap$0(XposedInterface xposedInterface, Object obj, Method method, Object[] objArr) throws Throwable {
        if ("log".equals(method.getName()) && objArr != null && objArr.length >= 3) {
            String strValueOf = String.valueOf(objArr[1]);
            String strValueOf2 = String.valueOf(objArr[2]);
            if (objArr.length >= 4) {
                Object obj2 = objArr[3];
                if (obj2 instanceof Throwable) {
                    error(strValueOf, strValueOf2, (Throwable) obj2);
                } else {
                    line(strValueOf, strValueOf2);
                }
            } else {
                line(strValueOf, strValueOf2);
            }
        }
        try {
            return method.invoke(xposedInterface, objArr);
        } catch (InvocationTargetException e) {
            if (e.getCause() != null) {
                throw e.getCause();
            }
            throw e;
        }
    }

    public static void line(String str, String str2) {
        BOOK.line(System.currentTimeMillis(), str, str2);
    }

    public static void error(String str, String str2, Throwable th) {
        String str3;
        ReportBook reportBook = BOOK;
        long jCurrentTimeMillis = System.currentTimeMillis();
        if (th == null) {
            str3 = "";
        } else {
            str3 = "\n" + stack(th);
        }
        reportBook.error(jCurrentTimeMillis, str, str2 + str3);
    }

    public static synchronized void begin(XposedInterface xposedInterface, String str) {
        if (began) {
            return;
        }
        began = true;
        module = xposedInterface;
        ReportBook reportBook = BOOK;
        reportBook.fact("process", str);
        reportBook.fact("device", Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")");
        reportBook.fact("android", Build.VERSION.RELEASE + " sdk " + Build.VERSION.SDK_INT + " patch " + Build.VERSION.SECURITY_PATCH);
        reportBook.fact("one ui", ReportBook.oneUi(property("ro.build.version.oneui")));
        reportBook.fact("build", Build.DISPLAY);
        reportBook.fact("fingerprint", Build.FINGERPRINT);
        try {
            reportBook.fact("framework", xposedInterface.getFrameworkName() + " " + xposedInterface.getFrameworkVersion() + " (" + xposedInterface.getFrameworkVersionCode() + "), api " + xposedInterface.getApiVersion());
        } catch (Throwable th) {
            BOOK.fact("framework", "unknown: " + String.valueOf(th));
        }
        try {
            File file = CRASH_FILE;
            if (file.exists()) {
                previousCrash = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            }
        } catch (Throwable unused) {
        }
        final Thread.UncaughtExceptionHandler defaultUncaughtExceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public final void uncaughtException(Thread thread, Throwable th2) {
                Report.lambda$begin$1(defaultUncaughtExceptionHandler, thread, th2);
            }
        });
    }

    static void lambda$begin$1(Thread.UncaughtExceptionHandler uncaughtExceptionHandler, Thread thread, Throwable th) {
        try {
            recordCrash(thread, th);
        } catch (Throwable unused) {
        }
        if (uncaughtExceptionHandler != null) {
            uncaughtExceptionHandler.uncaughtException(thread, th);
        }
    }

    private static void recordCrash(Thread thread, Throwable th) {
        String strStack = stack(th);
        boolean z = strStack.contains("dev.colorcc.") || strStack.contains("dev.luminaqs.");
        String str = String.format("%tF %<tT", Long.valueOf(System.currentTimeMillis()));
        String name = thread.getName();
        long jUptimeMillis = SystemClock.uptimeMillis() / 1000;
        if (strStack.length() > 8000) {
            strStack = strStack.substring(0, 8000) + "\n...";
        }
        String str2 = str + " thread " + name + " uptime " + jUptimeMillis + "s glass-ui-involved=" + z + "\n" + strStack;
        try {
            File file = CRASH_FILE;
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), str2.getBytes(StandardCharsets.UTF_8), new OpenOption[0]);
        } catch (Throwable unused) {
        }
        BOOK.error(System.currentTimeMillis(), "crash", str2);
        Context contextCurrentApplication = context != null ? context : currentApplication();
        if (contextCurrentApplication != null) {
            Settings.Global.putString(contextCurrentApplication.getContentResolver(), CRASH_SETTING, str2);
            Settings.Global.putString(contextCurrentApplication.getContentResolver(), SETTING, render(contextCurrentApplication));
        }
    }

    public static synchronized void attach(final Context context2) {
        if (context == null && context2 != null) {
            context = context2;
            try {
                XposedInterface xposedInterface = module;
                PackageInfo packageArchiveInfo = null;
                ApplicationInfo moduleApplicationInfo = xposedInterface == null ? null : xposedInterface.getModuleApplicationInfo();
                if (moduleApplicationInfo != null) {
                    packageArchiveInfo = context2.getPackageManager().getPackageArchiveInfo(moduleApplicationInfo.sourceDir, 0);
                }
                if (packageArchiveInfo != null) {
                    BOOK.fact("glass ui", packageArchiveInfo.versionName + " (" + packageArchiveInfo.getLongVersionCode() + ")");
                    try {
                        PackageInfo packageInfo = context2.getPackageManager().getPackageInfo(SUI, 0);
                        BOOK.fact("system ui", packageInfo.versionName + " (" + packageInfo.getLongVersionCode() + ")");
                    } catch (Throwable th) {
                        BOOK.fact("system ui", "unknown: " + String.valueOf(th));
                    }
                    if (previousCrash != null) {
                        final String str = previousCrash;
                        new Thread(new Runnable() {
                            @Override
                            public final void run() {
                                Settings.Global.putString(context2.getContentResolver(), Report.CRASH_SETTING, str);
                            }
                        }, "glassui-report-crash").start();
                    }
                    Handler handler2 = new Handler(Looper.getMainLooper());
                    handler = handler2;
                    handler2.postDelayed(Report::tick, 3000L);
                    return;
                }
                PackageInfo packageInfo2 = context2.getPackageManager().getPackageInfo(SUI, 0);
                BOOK.fact("system ui", packageInfo2.versionName + " (" + packageInfo2.getLongVersionCode() + ")");
                if (previousCrash != null) {
                    final String str2 = previousCrash;
                    new Thread(new Runnable() {
                        @Override
                        public final void run() {
                            Settings.Global.putString(context2.getContentResolver(), Report.CRASH_SETTING, str2);
                        }
                    }, "glassui-report-crash").start();
                }
                Handler handler3 = new Handler(Looper.getMainLooper());
                handler = handler3;
                handler3.postDelayed(Report::tick, 3000L);
                return;
            } catch (Throwable th2) {
                BOOK.fact("luminaqs", "unknown: " + String.valueOf(th2));
            }
        }
    }

    public static void tick() {
        try {
            if (BOOK.dirty() && SystemClock.uptimeMillis() - lastPublish >= 14900) {
                publishNow();
            }
        } finally {
            handler.postDelayed(Report::tick, PUBLISH_EVERY_MS);
        }
    }

    public static void publishNow() {
        final Context context2 = context;
        if (context2 == null) {
            return;
        }
        lastPublish = SystemClock.uptimeMillis();
        BOOK.clean();
        new Thread(new Runnable() {
            @Override
            public final void run() {
                Context context3 = context2;
                Settings.Global.putString(context3.getContentResolver(), Report.SETTING, Report.render(context3));
            }
        }, "glassui-report").start();
    }

    private static String render(Context context2) {
        ArrayList arrayList = new ArrayList();
        if (previousCrash != null) {
            arrayList.add(new String[]{"previous System UI crash", previousCrash});
        }
        arrayList.add(new String[]{"control centre settings", settings(context2)});
        return BOOK.render("LuminaQS full report " + String.format("%tF %<tT", Long.valueOf(System.currentTimeMillis())) + " uptime " + (SystemClock.elapsedRealtime() / 1000) + "s", arrayList);
    }

    private static String settings(Context context2) {
        try {
            SharedPreferences sharedPreferencesPrefs = Control.prefs(context2);
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, ?> entry : new TreeMap<String, Object>(sharedPreferencesPrefs.getAll()).entrySet()) {
                sb.append(entry.getKey());
                sb.append('=');
                sb.append(entry.getValue());
                sb.append(' ');
            }
            return sb.length() == 0 ? "defaults" : sb.toString().trim();
        } catch (Throwable th) {
            return "unavailable: " + String.valueOf(th);
        }
    }

    public static String read(Context context2, String str) {
        try {
            return Settings.Global.getString(context2.getContentResolver(), str);
        } catch (Throwable unused) {
            return null;
        }
    }

    private static String stack(Throwable th) {
        StringWriter stringWriter = new StringWriter();
        th.printStackTrace(new PrintWriter(stringWriter));
        return stringWriter.toString().trim();
    }

    private static String property(String str) {
        try {
            return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, str);
        } catch (Throwable unused) {
            return null;
        }
    }

    private static Context currentApplication() {
        try {
            return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication", null).invoke(null, null);
        } catch (Throwable unused) {
            return null;
        }
    }
}
