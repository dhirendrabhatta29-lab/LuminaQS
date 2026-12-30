package dev.colorcc.compat;

import android.util.Log;
import dev.colorcc.compat.XC_MethodHook.Unhook;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public final class XposedBridge {
    private static final String TAG = "ColorCC";
    private static volatile XposedInterface module;

    private XposedBridge() {
    }

    public static void init(XposedInterface xposedInterface) {
        module = xposedInterface;
    }

    public static void log(String str) {
        XposedInterface xposedInterface = module;
        if (xposedInterface != null) {
            xposedInterface.log(4, TAG, str);
        } else {
            Log.i(TAG, str);
        }
    }

    public static void log(Throwable th) {
        XposedInterface xposedInterface = module;
        if (xposedInterface != null) {
            xposedInterface.log(6, TAG, String.valueOf(th), th);
        } else {
            Log.e(TAG, String.valueOf(th), th);
        }
    }

    public static Object invokeOriginalMethod(Member member, Object obj, Object[] objArr) throws Throwable {
        XposedInterface xposedInterface = module;
        if (xposedInterface == null) {
            throw new IllegalStateException("ColorCC compat bridge not initialised");
        }
        try {
            if (member instanceof Method) {
                XposedInterface.Invoker type = xposedInterface.getInvoker((Method) member).setType(XposedInterface.Invoker.Type.ORIGIN);
                if (objArr == null) {
                    objArr = new Object[0];
                }
                return type.invoke(obj, objArr);
            }
            if (member instanceof Constructor) {
                var type2 = xposedInterface.getInvoker((Constructor<?>) member).setType(XposedInterface.Invoker.Type.ORIGIN);
                if (objArr == null) {
                    objArr = new Object[0];
                }
                return type2.invoke(obj, objArr);
            }
            throw new IllegalArgumentException("Not a method or constructor: " + String.valueOf(member));
        } catch (InvocationTargetException e) {
            if (e.getCause() != null) {
                throw e.getCause();
            }
            throw e;
        }
    }

    public static XC_MethodHook.Unhook hookMethod(Member member, final XC_MethodHook xC_MethodHook) {
        XposedInterface xposedInterface = module;
        if (xposedInterface == null) {
            throw new IllegalStateException("ColorCC compat bridge not initialised");
        }
        if (!(member instanceof Executable)) {
            throw new IllegalArgumentException("Only methods and constructors can be hooked: " + String.valueOf(member));
        }
        if (Modifier.isAbstract(member.getModifiers())) {
            throw new IllegalArgumentException("Cannot hook abstract method: " + String.valueOf(member));
        }
        XposedInterface.HookHandle hookHandleIntercept = xposedInterface.hook((Executable) member).intercept(new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                return XposedBridge.intercept(chain, xC_MethodHook);
            }
        });
        Objects.requireNonNull(xC_MethodHook);
        return xC_MethodHook.new Unhook(hookHandleIntercept);
    }

    public static Object intercept(XposedInterface.Chain chain, XC_MethodHook xC_MethodHook) throws Throwable {
        XC_MethodHook.MethodHookParam methodHookParam = new XC_MethodHook.MethodHookParam();
        methodHookParam.method = chain.getExecutable();
        methodHookParam.thisObject = chain.getThisObject();
        methodHookParam.args = chain.getArgs().toArray(new Object[0]);
        try {
            xC_MethodHook.beforeHookedMethod(methodHookParam);
        } catch (Throwable th) {
            log(th);
            methodHookParam.result = null;
            methodHookParam.throwable = null;
            methodHookParam.returnEarly = false;
        }
        if (!methodHookParam.returnEarly) {
            try {
                methodHookParam.result = chain.proceed(methodHookParam.args);
                methodHookParam.throwable = null;
            } catch (Throwable th2) {
                methodHookParam.result = null;
                methodHookParam.throwable = th2;
            }
        }
        Object obj = methodHookParam.result;
        Throwable th3 = methodHookParam.throwable;
        try {
            xC_MethodHook.afterHookedMethod(methodHookParam);
        } catch (Throwable th4) {
            log(th4);
            methodHookParam.result = obj;
            methodHookParam.throwable = th3;
        }
        if (methodHookParam.throwable != null) {
            throw methodHookParam.throwable;
        }
        return methodHookParam.result;
    }

    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> cls, String str, XC_MethodHook xC_MethodHook) {
        HashSet hashSet = new HashSet();
        for (Method method : cls.getDeclaredMethods()) {
            if (method.getName().equals(str) && !Modifier.isAbstract(method.getModifiers())) {
                hashSet.add(hookMethod(method, xC_MethodHook));
            }
        }
        return hashSet;
    }

    public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> cls, XC_MethodHook xC_MethodHook) {
        HashSet hashSet = new HashSet();
        for (Constructor<?> constructor : cls.getDeclaredConstructors()) {
            hashSet.add(hookMethod(constructor, xC_MethodHook));
        }
        return hashSet;
    }
}
