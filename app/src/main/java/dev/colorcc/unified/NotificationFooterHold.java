package dev.colorcc.unified;

import android.graphics.Matrix;
import android.view.View;
import android.view.ViewTreeObserver;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

final class NotificationFooterHold {
    private static final String[] HELD = {"com.android.systemui.statusbar.NotificationShelf", "com.android.systemui.statusbar.notification.footer.ui.view.FooterView"};

    private NotificationFooterHold() {
    }

    static void install(XposedInterface xposedInterface, ClassLoader classLoader) {
        try {
            final ArrayList arrayList = new ArrayList();
            int i = 0;
            for (String str : HELD) {
                try {
                    Class<?> cls = Class.forName(str, false, classLoader);
                    arrayList.add(cls);
                    for (Constructor<?> constructor : cls.getDeclaredConstructors()) {
                        xposedInterface.hook(constructor).intercept(new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                                return NotificationFooterHold.lambda$install$0(chain);
                            }
                        });
                        i++;
                    }
                } catch (Throwable unused) {
                }
            }
            final Predicate predicate = new Predicate() {
                @Override
                public final boolean test(Object obj) {
                    return NotificationFooterHold.lambda$install$1(arrayList, obj);
                }
            };
            xposedInterface.hook(View.class.getDeclaredMethod("setAnimationMatrix", Matrix.class)).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    return NotificationFooterHold.lambda$install$2(predicate, chain);
                }
            });
            xposedInterface.log(4, "ColorCC", "notification footer held during slides (" + i + " constructors)");
        } catch (Throwable th) {
            xposedInterface.log(6, "ColorCC", "notification footer not held", th);
        }
    }

    static Object lambda$install$0(XposedInterface.Chain chain) throws Throwable {
        Object objProceed = chain.proceed();
        try {
            hold((View) chain.getThisObject());
        } catch (Throwable unused) {
        }
        return objProceed;
    }

    static boolean lambda$install$1(List list, Object obj) {
        Iterator it = list.iterator();
        while (it.hasNext()) {
            if (((Class) it.next()).isInstance(obj)) {
                return true;
            }
        }
        return false;
    }

    static Object lambda$install$2(Predicate predicate, XposedInterface.Chain chain) throws Throwable {
        if (chain.getArg(0) == null || !predicate.test(chain.getThisObject())) {
            return chain.proceed();
        }
        return null;
    }

    private static void hold(final View view) {
        final ViewTreeObserver.OnPreDrawListener onPreDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public final boolean onPreDraw() {
                return NotificationFooterHold.lambda$hold$3(view);
            }
        };
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view2) {
                view2.getViewTreeObserver().addOnPreDrawListener(onPreDrawListener);
            }

            @Override
            public void onViewDetachedFromWindow(View view2) {
                view2.getViewTreeObserver().removeOnPreDrawListener(onPreDrawListener);
            }
        });
        if (view.isAttachedToWindow()) {
            view.getViewTreeObserver().addOnPreDrawListener(onPreDrawListener);
        }
    }

    static boolean lambda$hold$3(View view) {
        if (view.getAnimationMatrix() == null) {
            return true;
        }
        view.setAnimationMatrix(null);
        return true;
    }
}
