package dev.colorcc.compat;

import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Member;
import java.util.HashMap;
import java.util.Map;

public abstract class XC_MethodHook {
    protected void afterHookedMethod(MethodHookParam methodHookParam) throws Throwable {
    }

    protected void beforeHookedMethod(MethodHookParam methodHookParam) throws Throwable {
    }

    public static final class MethodHookParam {
        public Object[] args;
        private Map<String, Object> extra;
        public Member method;
        Object result;
        boolean returnEarly;
        public Object thisObject;
        Throwable throwable;

        public Object getResult() {
            return this.result;
        }

        public void setResult(Object obj) {
            this.result = obj;
            this.throwable = null;
            this.returnEarly = true;
        }

        public Throwable getThrowable() {
            return this.throwable;
        }

        public boolean hasThrowable() {
            return this.throwable != null;
        }

        public void setThrowable(Throwable th) {
            this.throwable = th;
            this.result = null;
            this.returnEarly = true;
        }

        public Object getResultOrThrowable() throws Throwable {
            Throwable th = this.throwable;
            if (th != null) {
                throw th;
            }
            return this.result;
        }

        public synchronized Object getObjectExtra(String str) {
            Map<String, Object> map;
            map = this.extra;
            return map == null ? null : map.get(str);
        }

        public synchronized void setObjectExtra(String str, Object obj) {
            if (this.extra == null) {
                this.extra = new HashMap();
            }
            this.extra.put(str, obj);
        }
    }

    public final class Unhook {
        private final XposedInterface.HookHandle handle;

        Unhook(XposedInterface.HookHandle hookHandle) {
            this.handle = hookHandle;
        }

        public Member getHookedMethod() {
            XposedInterface.HookHandle hookHandle = this.handle;
            if (hookHandle == null) {
                return null;
            }
            return hookHandle.getExecutable();
        }

        public XC_MethodHook getCallback() {
            return XC_MethodHook.this;
        }

        public void unhook() {
            XposedInterface.HookHandle hookHandle = this.handle;
            if (hookHandle != null) {
                hookHandle.unhook();
            }
        }
    }
}
