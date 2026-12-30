package dev.colorcc.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public final class XposedHelpers {
    private static final Field NO_FIELD;
    private static final Method NO_METHOD;
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap();
    private static final Map<String, Executable> EXECUTABLES = new ConcurrentHashMap();
    private static final Map<Object, HashMap<String, Object>> EXTRA = new WeakHashMap();

    static {
        try {
            NO_FIELD = XposedHelpers.class.getDeclaredField("FIELDS");
            NO_METHOD = XposedHelpers.class.getDeclaredMethod("wrap", Class.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private XposedHelpers() {
    }

    public static final class ClassNotFoundError extends Error {
        public ClassNotFoundError(Throwable th) {
            super(th);
        }

        public ClassNotFoundError(String str, Throwable th) {
            super(str, th);
        }
    }

    public static final class InvocationTargetError extends Error {
        public InvocationTargetError(Throwable th) {
            super(th);
        }
    }

    public static Class<?> findClass(String str, ClassLoader classLoader) {
        try {
            if (classLoader == null) {
                classLoader = XposedHelpers.class.getClassLoader();
            }
            return Class.forName(str, false, classLoader);
        } catch (ClassNotFoundException e) {
            throw new ClassNotFoundError(str, e);
        }
    }

    public static Class<?> findClassIfExists(String str, ClassLoader classLoader) {
        try {
            return findClass(str, classLoader);
        } catch (ClassNotFoundError unused) {
            return null;
        }
    }

    public static Field findField(Class<?> cls, String str) {
        String str2 = cls.getName() + "#" + str;
        Field field = FIELDS.get(str2);
        if (field != null) {
            if (field != NO_FIELD) {
                return field;
            }
            throw new NoSuchFieldError(str2);
        }
        while (cls != null) {
            try {
                Field declaredField = cls.getDeclaredField(str);
                declaredField.setAccessible(true);
                FIELDS.put(str2, declaredField);
                return declaredField;
            } catch (NoSuchFieldException unused) {
                cls = cls.getSuperclass();
            }
        }
        FIELDS.put(str2, NO_FIELD);
        throw new NoSuchFieldError(str2);
    }

    public static Field findFieldIfExists(Class<?> cls, String str) {
        try {
            return findField(cls, str);
        } catch (NoSuchFieldError unused) {
            return null;
        }
    }

    private static Field field(Object obj, String str) {
        return findField(obj.getClass(), str);
    }

    public static Object getObjectField(Object obj, String str) {
        try {
            return field(obj, str).get(obj);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static float getFloatField(Object obj, String str) {
        try {
            return field(obj, str).getFloat(obj);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static int getIntField(Object obj, String str) {
        try {
            return field(obj, str).getInt(obj);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static boolean getBooleanField(Object obj, String str) {
        try {
            return field(obj, str).getBoolean(obj);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static boolean getStaticBooleanField(Class<?> cls, String str) {
        try {
            return findField(cls, str).getBoolean(null);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static long getStaticLongField(Class<?> cls, String str) {
        try {
            return findField(cls, str).getLong(null);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static void setFloatField(Object obj, String str, float f) {
        try {
            field(obj, str).setFloat(obj, f);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static void setObjectField(Object obj, String str, Object obj2) {
        try {
            field(obj, str).set(obj, obj2);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        }
    }

    public static Object setAdditionalInstanceField(Object obj, String str, Object obj2) {
        Object objPut;
        if (obj == null) {
            throw new NullPointerException("object must not be null");
        }
        Map<Object, HashMap<String, Object>> map = EXTRA;
        synchronized (map) {
            HashMap<String, Object> map2 = map.get(obj);
            if (map2 == null) {
                map2 = new HashMap<>();
                map.put(obj, map2);
            }
            objPut = map2.put(str, obj2);
        }
        return objPut;
    }

    public static Object getAdditionalInstanceField(Object obj, String str) {
        Object obj2;
        if (obj == null) {
            throw new NullPointerException("object must not be null");
        }
        Map<Object, HashMap<String, Object>> map = EXTRA;
        synchronized (map) {
            HashMap<String, Object> map2 = map.get(obj);
            obj2 = map2 == null ? null : map2.get(str);
        }
        return obj2;
    }

    public static Object removeAdditionalInstanceField(Object obj, String str) {
        Object objRemove;
        if (obj == null) {
            throw new NullPointerException("object must not be null");
        }
        Map<Object, HashMap<String, Object>> map = EXTRA;
        synchronized (map) {
            HashMap<String, Object> map2 = map.get(obj);
            objRemove = map2 == null ? null : map2.remove(str);
        }
        return objRemove;
    }

    private static Class<?>[] typesOf(Object[] objArr) {
        Class<?>[] clsArr = new Class[objArr.length];
        for (int i = 0; i < objArr.length; i++) {
            Object obj = objArr[i];
            clsArr[i] = obj == null ? null : obj.getClass();
        }
        return clsArr;
    }

    private static Class<?> wrap(Class<?> cls) {
        if (!cls.isPrimitive()) {
            return cls;
        }
        if (cls == Integer.TYPE) {
            return Integer.class;
        }
        if (cls == Float.TYPE) {
            return Float.class;
        }
        if (cls == Boolean.TYPE) {
            return Boolean.class;
        }
        if (cls == Long.TYPE) {
            return Long.class;
        }
        if (cls == Double.TYPE) {
            return Double.class;
        }
        if (cls == Byte.TYPE) {
            return Byte.class;
        }
        if (cls == Short.TYPE) {
            return Short.class;
        }
        return cls == Character.TYPE ? Character.class : Void.class;
    }

    private static boolean widens(Class<?> cls, Class<?> cls2) {
        if (cls == cls2) {
            return true;
        }
        if (cls == Byte.class) {
            return cls2 == Short.class || cls2 == Integer.class || cls2 == Long.class || cls2 == Float.class || cls2 == Double.class;
        }
        if (cls == Short.class || cls == Character.class) {
            return cls2 == Integer.class || cls2 == Long.class || cls2 == Float.class || cls2 == Double.class;
        }
        if (cls == Integer.class) {
            return cls2 == Long.class || cls2 == Float.class || cls2 == Double.class;
        }
        if (cls == Long.class) {
            return cls2 == Float.class || cls2 == Double.class;
        }
        return cls == Float.class && cls2 == Double.class;
    }

    private static int cost(Class<?>[] clsArr, Class<?>[] clsArr2) {
        if (clsArr.length != clsArr2.length) {
            return -1;
        }
        int i = 0;
        for (int i2 = 0; i2 < clsArr2.length; i2++) {
            Class<?> cls = clsArr2[i2];
            Class<?> cls2 = clsArr[i2];
            if (cls2 == null) {
                if (cls.isPrimitive()) {
                    return -1;
                }
                i++;
            } else if (cls.isPrimitive()) {
                Class<?> clsWrap = wrap(cls);
                Class<?> clsWrap2 = wrap(cls2);
                if (clsWrap2 == clsWrap) {
                    continue;
                } else {
                    if (!widens(clsWrap2, clsWrap)) {
                        return -1;
                    }
                    i += 2;
                }
            } else if (cls == cls2) {
                continue;
            } else {
                if (!cls.isAssignableFrom(wrap(cls2))) {
                    return -1;
                }
                int i3 = 1;
                for (Class<?> superclass = wrap(cls2).getSuperclass(); superclass != null && superclass != cls; superclass = superclass.getSuperclass()) {
                    i3++;
                }
                if (cls.isInterface()) {
                    i3++;
                }
                i += i3;
            }
        }
        return i;
    }

    private static String key(Class<?> cls, String str, Class<?>[] clsArr, boolean z) {
        StringBuilder sb = new StringBuilder(cls.getName());
        sb.append('#');
        sb.append(str);
        sb.append(z ? "=(" : "(");
        int length = clsArr.length;
        for (int i = 0; i < length; i++) {
            Class<?> cls2 = clsArr[i];
            sb.append(cls2 == null ? "null" : cls2.getName());
            sb.append(',');
        }
        sb.append(')');
        return sb.toString();
    }

    public static Method findMethodBestMatch(Class<?> cls, String str, Class<?>... clsArr) {
        int iCost;
        int iCost2;
        String strKey = key(cls, str, clsArr, false);
        Executable executable = EXECUTABLES.get(strKey);
        if (executable == NO_METHOD) {
            throw new NoSuchMethodError(strKey);
        }
        if (executable instanceof Method) {
            return (Method) executable;
        }
        Method method = null;
        int i = Integer.MAX_VALUE;
        for (Class<?> superclass = cls; superclass != null; superclass = superclass.getSuperclass()) {
            for (Method method2 : superclass.getDeclaredMethods()) {
                if (method2.getName().equals(str) && (iCost2 = cost(clsArr, method2.getParameterTypes())) >= 0 && iCost2 < i) {
                    method = method2;
                    i = iCost2;
                }
            }
        }
        if (method == null) {
            for (Method method3 : cls.getMethods()) {
                if (method3.getName().equals(str) && (iCost = cost(clsArr, method3.getParameterTypes())) >= 0 && iCost < i) {
                    method = method3;
                    i = iCost;
                }
            }
        }
        if (method == null) {
            EXECUTABLES.put(strKey, NO_METHOD);
            throw new NoSuchMethodError(strKey);
        }
        method.setAccessible(true);
        EXECUTABLES.put(strKey, method);
        return method;
    }

    public static Method findMethodExact(Class<?> cls, String str, Class<?>... clsArr) {
        String strKey = key(cls, str, clsArr, true);
        Map<String, Executable> map = EXECUTABLES;
        Executable executable = map.get(strKey);
        if (executable == NO_METHOD) {
            throw new NoSuchMethodError(strKey);
        }
        if (executable instanceof Method) {
            return (Method) executable;
        }
        try {
            Method declaredMethod = cls.getDeclaredMethod(str, clsArr);
            declaredMethod.setAccessible(true);
            map.put(strKey, declaredMethod);
            return declaredMethod;
        } catch (NoSuchMethodException unused) {
            map.put(strKey, NO_METHOD);
            throw new NoSuchMethodError(strKey);
        }
    }

    public static Constructor<?> findConstructorBestMatch(Class<?> cls, Class<?>... clsArr) {
        String strKey = key(cls, "<init>", clsArr, false);
        Executable executable = EXECUTABLES.get(strKey);
        if (executable instanceof Constructor) {
            return (Constructor) executable;
        }
        Constructor<?> constructor = null;
        int i = Integer.MAX_VALUE;
        for (Constructor<?> constructor2 : cls.getDeclaredConstructors()) {
            int iCost = cost(clsArr, constructor2.getParameterTypes());
            if (iCost >= 0 && iCost < i) {
                constructor = constructor2;
                i = iCost;
            }
        }
        if (constructor == null) {
            throw new NoSuchMethodError(strKey);
        }
        constructor.setAccessible(true);
        EXECUTABLES.put(strKey, constructor);
        return constructor;
    }

    private static Object invoke(Method method, Object obj, Object[] objArr) {
        try {
            return method.invoke(obj, objArr);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        } catch (InvocationTargetException e2) {
            throw new InvocationTargetError(e2.getCause());
        }
    }

    public static Object callMethod(Object obj, String str, Object... objArr) {
        return invoke(findMethodBestMatch(obj.getClass(), str, typesOf(objArr)), obj, objArr);
    }

    public static Object callMethod(Object obj, String str, Class<?>[] clsArr, Object... objArr) {
        return invoke(findMethodBestMatch(obj.getClass(), str, clsArr), obj, objArr);
    }

    public static Object callStaticMethod(Class<?> cls, String str, Object... objArr) {
        return invoke(findMethodBestMatch(cls, str, typesOf(objArr)), null, objArr);
    }

    public static Object newInstance(Class<?> cls, Object... objArr) {
        try {
            return findConstructorBestMatch(cls, typesOf(objArr)).newInstance(objArr);
        } catch (IllegalAccessException e) {
            throw new IllegalAccessError(e.getMessage());
        } catch (InstantiationException e2) {
            throw new InstantiationError(e2.getMessage());
        } catch (InvocationTargetException e3) {
            throw new InvocationTargetError(e3.getCause());
        }
    }

    private static Class<?>[] parameterTypes(ClassLoader classLoader, Object[] objArr, int i) {
        Class<?>[] clsArr = new Class[i];
        for (int i2 = 0; i2 < i; i2++) {
            Object obj = objArr[i2];
            if (obj instanceof Class) {
                clsArr[i2] = (Class) obj;
            } else if (obj instanceof String) {
                clsArr[i2] = findClass((String) obj, classLoader);
            } else {
                throw new IllegalArgumentException("parameter type must be Class or String: " + String.valueOf(obj));
            }
        }
        return clsArr;
    }

    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> cls, String str, Object... objArr) {
        if (objArr.length == 0 || !(objArr[objArr.length - 1] instanceof XC_MethodHook)) {
            throw new IllegalArgumentException("no callback defined");
        }
        return XposedBridge.hookMethod(findMethodExact(cls, str, parameterTypes(cls.getClassLoader(), objArr, objArr.length - 1)), (XC_MethodHook) objArr[objArr.length - 1]);
    }

    public static XC_MethodHook.Unhook findAndHookMethod(String str, ClassLoader classLoader, String str2, Object... objArr) {
        return findAndHookMethod(findClass(str, classLoader), str2, objArr);
    }
}
