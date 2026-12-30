package dev.colorcc.unified;

import android.graphics.drawable.Drawable;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class NotificationBounds {
    private static Method alignedRight;
    private static Field bgWidth;
    private static boolean searched;

    private NotificationBounds() {
    }

    public static void set(Drawable drawable, Object obj, int i, int i2, int i3) {
        int width;
        int i4;
        Method method;
        Field field;
        int i5;
        int i6;
        try {
            if (obj instanceof View) {
                View view = (View) obj;
                if (!searched) {
                    searched = true;
                    Class<?> superclass = view.getClass();
                    while (superclass != null && bgWidth == null) {
                        try {
                            Field declaredField = superclass.getDeclaredField("mBgWidth");
                            bgWidth = declaredField;
                            declaredField.setAccessible(true);
                        } catch (NoSuchFieldException unused) {
                            superclass = superclass.getSuperclass();
                        }
                    }
                    try {
                        alignedRight = view.getClass().getMethod("isAlignedToRight");
                    } catch (Throwable unused2) {
                        alignedRight = null;
                    }
                }
                width = view.getWidth();
                i4 = i2 - i;
                method = alignedRight;
                if (method != null && ((Boolean) method.invoke(view)).booleanValue()) {
                    i = width - i4;
                    i2 = width;
                }
                field = bgWidth;
                if (field != null && (i5 = field.getInt(view)) != 0 && (i6 = width - i5) > 0) {
                    int i7 = i6 / 2;
                    i += i7;
                    i2 -= i7;
                }
            }
        } catch (Throwable unused3) {
        }
        drawable.setBounds(i, 0, i2, i3);
    }
}
