package dev.colorcc.unified;

import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

final class ShadeBlurFix {
    private static final String CURVE = "com.android.systemui.blur.QSColorCurve";

    private ShadeBlurFix() {
    }

    static void install(XposedInterface xposedInterface, ClassLoader classLoader) {
        try {
            Class<?> cls = Class.forName(CURVE, false, classLoader);
            final Method declaredMethod = cls.getDeclaredMethod("setFraction", Float.TYPE);
            final Field declaredField = cls.getDeclaredField("fraction");
            final Field declaredField2 = cls.getDeclaredField("radius");
            declaredField.setAccessible(true);
            declaredField2.setAccessible(true);
            xposedInterface.hook(declaredMethod).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    return ShadeBlurFix.lambda$install$0(declaredField2, declaredField, chain);
                }
            });
            for (Constructor<?> constructor : cls.getDeclaredConstructors()) {
                xposedInterface.hook(constructor).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        return ShadeBlurFix.lambda$install$1(declaredMethod, chain);
                    }
                });
            }
            xposedInterface.log(4, "ColorCC", "shade blur colour unified");
        } catch (Throwable th) {
            xposedInterface.log(6, "ColorCC", "shade blur colour not unified", th);
        }
    }

    static Object lambda$install$0(Field field, Field field2, XposedInterface.Chain chain) throws Throwable {
        float fFloatValue = ((Float) chain.getArg(0)).floatValue();
        if (fFloatValue >= 1.0f) {
            return chain.proceed();
        }
        Object objProceed = chain.proceed(new Object[]{Float.valueOf(1.0f)});
        Object thisObject = chain.getThisObject();
        try {
            field.setFloat(thisObject, field.getFloat(thisObject) * Math.max(0.0f, fFloatValue));
            field2.setFloat(thisObject, fFloatValue);
        } catch (Throwable unused) {
        }
        return objProceed;
    }

    static Object lambda$install$1(Method method, XposedInterface.Chain chain) throws Throwable {
        Object objProceed = chain.proceed();
        try {
            method.invoke(chain.getThisObject(), Float.valueOf(0.0f));
        } catch (Throwable unused) {
        }
        return objProceed;
    }
}
