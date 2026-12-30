package dev.luminaqs;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import java.util.Map;

public final class PrefsProvider extends ContentProvider {
    private static final String[] ALLOWED = {"com.android.systemui"};
    private static final String PREFS_GROUP = "colorcc_qs_store";
    static final String METHOD_GET_ALL = "getAll";

    @Override
    public int delete(Uri uri, String str, String[] strArr) {
        return 0;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues contentValues) {
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] strArr, String str, String[] strArr2, String str2) {
        return null;
    }

    @Override
    public int update(Uri uri, ContentValues contentValues, String str, String[] strArr) {
        return 0;
    }

    private boolean callerAllowed() {
        try {
            int callingUid = Binder.getCallingUid();
            if (callingUid == Process.myUid()) {
                return true;
            }
            Context context = getContext();
            String[] packagesForUid = context == null ? null : context.getPackageManager().getPackagesForUid(callingUid);
            if (packagesForUid == null) {
                return false;
            }
            for (String str : packagesForUid) {
                for (String str2 : ALLOWED) {
                    if (str2.equals(str)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @Override
    public Bundle call(String str, String str2, Bundle bundle) {
        Context context;
        if (callerAllowed() && METHOD_GET_ALL.equals(str) && (context = getContext()) != null) {
            try {
                Bundle out = new Bundle();
                for (Map.Entry<String, ?> entry : context.getSharedPreferences(PREFS_GROUP, 0).getAll().entrySet()) {
                    String key = entry.getKey();
                    Object value = entry.getValue();
                    if (value instanceof Boolean b) {
                        out.putBoolean(key, b);
                    } else if (value instanceof Float f) {
                        out.putFloat(key, f);
                    } else if (value instanceof Integer i) {
                        out.putInt(key, i);
                    } else if (value instanceof Long l) {
                        out.putLong(key, l);
                    } else if (value instanceof String s) {
                        out.putString(key, s);
                    }
                }
                out.putBoolean("__ok", true);
                return out;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
