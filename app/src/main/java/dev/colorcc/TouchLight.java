package dev.colorcc;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.MotionEvent;
import java.util.WeakHashMap;

final class TouchLight extends Drawable {
    private static final float CONE_ASPECT = 0.6666667f;
    private static final String CONE_SHADER = "layout(color) uniform half4 tint;half4 main(float2 p) {  float width = 0.6666667 * mix(0.055, 1.0, pow(max(0., p.x), 0.8));  float crossFade = 1. - smoothstep(0.05, 1., abs(p.y) / width);  float lengthFade = smoothstep(0., 0.2, p.x) * (1. - smoothstep(0.2, 1., p.x));  half alpha = half(crossFade * lengthFade);  return half4(tint.rgb * alpha, alpha);}";
    private static final float FLASH_ALPHA = 0.34f;
    private static TouchLight active;
    private static float activeDx;
    private static float activeDy;
    private static View activeSource;
    private boolean brisa;
    private final Path clip;
    private float clipCorner;
    private int clipH;
    private int clipW;
    private Rect coneBounds;
    private Paint conePaint;
    private RuntimeShader coneShader;
    private int coneTone;
    private long frameAt;
    private float gain;
    private Paint glitterPaint;
    private View host;
    private boolean lit;
    private boolean litLight;
    private final Matrix matrix;
    private final Paint paint;
    private float reach;
    private long releasedAt;
    private final boolean slider;
    private long startedAt;
    private int tone;
    private final Logic.Spring x;
    private final Logic.Spring y;
    private static final WeakHashMap<View, TouchLight> FLASHES = new WeakHashMap<>();
    private static final float[] FOLLOW = Logic.Spring.of(0.35f, 0.15f);

    @Override
    public int getOpacity() {
        return -3;
    }

    @Override
    public void setAlpha(int i) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    TouchLight() {
        this(false);
    }

    TouchLight(boolean z) {
        this.paint = new Paint(1);
        this.matrix = new Matrix();
        this.clip = new Path();
        this.coneTone = -1;
        float[] fArr = FOLLOW;
        this.x = new Logic.Spring(fArr);
        this.y = new Logic.Spring(fArr);
        this.releasedAt = -1L;
        this.clipW = -1;
        this.clipH = -1;
        this.clipCorner = -1.0f;
        this.tone = -1;
        this.gain = 1.0f;
        this.slider = z;
    }

    static boolean allowed() {
        return LivingFlow.shown(LivingFlow.enabled, ValueAnimator.areAnimatorsEnabled());
    }

    private void retone() {
        int i = Glass.look;
        int i2 = Glass.plainColour;
        boolean z = Glass.dark;
        this.gain = LivingFlow.gain(i, i2, z, this.litLight);
        int neVar = LivingFlow.tone(i, i2, z, this.litLight);
        if (neVar == this.tone) {
            return;
        }
        this.tone = neVar;
        int[] iArr = new int[17];
        for (int i3 = 0; i3 < 17; i3++) {
            iArr[i3] = (Math.round(LivingFlow.falloff(i3 / 16.0f, this.slider) * 255.0f) << 24) | neVar;
        }
        this.paint.setShader(new RadialGradient(0.0f, 0.0f, 1.0f, iArr, (float[]) null, Shader.TileMode.CLAMP));
    }

    void spot(Canvas canvas, float f, float f2, float f3, float f4) {
        if (f4 <= 0.004f || f3 <= 0.0f) {
            return;
        }
        retone();
        int iPaintAlpha = LivingFlow.paintAlpha(f4, this.gain);
        if (iPaintAlpha == 0) {
            return;
        }
        this.matrix.setScale(f3, f3);
        this.matrix.postTranslate(f, f2);
        this.paint.getShader().setLocalMatrix(this.matrix);
        this.paint.setAlpha(iPaintAlpha);
        canvas.drawCircle(f, f2, f3, this.paint);
    }

    static void press(View view, float f, float f2) {
        aimFromTouch(view, f, f2);
    }

    static void follow(View view, float f, float f2) {
        aimFromTouch(view, f, f2);
    }

    static void release(View view) {
        // Keep the last finger-directed reflection in place after release. This
        // avoids snapping back to a second, sensor-driven light source.
    }

    private static void aimFromTouch(View view, float x, float y) {
        if (view == null) return;
        View surface = glassAt(view, x, y);
        if (surface == null) return;
        float left = surface == view ? 0.0f : surface.getLeft();
        float top = surface == view ? 0.0f : surface.getTop();
        int[] fingerAt = new int[2];
        int[] rootAt = new int[2];
        surface.getLocationOnScreen(fingerAt);
        View root = surface.getRootView();
        root.getLocationOnScreen(rootAt);
        setScreenLight(root, rootAt[0], rootAt[1], fingerAt[0] + x - left, fingerAt[1] + y - top);
    }

    static void shadeTouch(MotionEvent event, Panel panel) {
        if (event == null || panel == null) return;
        int action = event.getActionMasked();
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE) return;
        View root = panel.getRootView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;
        int[] rootAt = new int[2];
        root.getLocationOnScreen(rootAt);
        setScreenLight(root, rootAt[0], rootAt[1], event.getRawX(), event.getRawY());
    }

    private static void setScreenLight(View root, int rootX, int rootY, float screenX, float screenY) {
        float dx = screenX - rootX - root.getWidth() * 0.5f;
        float dy = screenY - rootY - root.getHeight() * 0.5f;
        if (Math.hypot(dx, dy) < 1.0) dy = -1.0f;
        if (Glass.setLight(dx, dy)) root.invalidate();
    }

    private void moveTo(float f, float f2) {
        followPoint(Math.max(0.0f, Math.min(getBounds().width(), f)), Math.max(0.0f, Math.min(getBounds().height(), f2)));
        invalidateSelf();
    }

    private void letGo() {
        if (!this.lit || this.releasedAt >= 0) {
            return;
        }
        finish();
        invalidateSelf();
    }

    private static View glassAt(View view, float f, float f2) {
        if (view.getBackground() instanceof Glass) {
            return view;
        }
        View view2 = null;
        if (!(view instanceof ViewGroup)) {
            return null;
        }
        ViewGroup viewGroup = (ViewGroup) view;
        int childCount = viewGroup.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View childAt = viewGroup.getChildAt(i);
            if (childAt.getVisibility() == 0 && (childAt.getBackground() instanceof Glass)) {
                if (f >= childAt.getLeft() && f < childAt.getRight() && f2 >= childAt.getTop() && f2 < childAt.getBottom()) {
                    return childAt;
                }
                if (view2 == null) {
                    view2 = childAt;
                }
            }
        }
        return view2;
    }

    private boolean start(View view, float f, float f2) {
        int width = view.getWidth();
        int height = view.getHeight();
        boolean z = false;
        if (width <= 0 || height <= 0) {
            return false;
        }
        View view2 = this.host;
        if (view2 != view) {
            if (view2 != null) {
                view2.getOverlay().remove(this);
            }
            this.host = view;
            view.getOverlay().add(this);
        }
        setBounds(0, 0, width, height);
        if ((view.getBackground() instanceof Glass) && ((Glass) view.getBackground()).litLight()) {
            z = true;
        }
        this.litLight = z;
        this.reach = Math.max(width, height) * 0.72f;
        begin(Math.max(0.0f, Math.min(width, f)), Math.max(0.0f, Math.min(height, f2)));
        invalidateSelf();
        return true;
    }

    void beginSlider(float f, float f2, boolean z, boolean z2) {
        begin(f, f2);
        boolean z3 = z2 && ValueAnimator.areAnimatorsEnabled();
        this.lit = z3;
        this.brisa = z;
        if (z3 && z && this.glitterPaint == null) {
            this.glitterPaint = new Paint(1);
            this.coneBounds = new Rect();
            try {
                this.coneShader = new RuntimeShader(CONE_SHADER);
                Paint paint = new Paint(1);
                this.conePaint = paint;
                paint.setShader(this.coneShader);
            } catch (IllegalArgumentException e) {
                this.coneShader = null;
                Log.w("GlassUI-TouchLight", "slider cone unavailable", e);
            }
        }
    }

    void begin(float f, float f2) {
        Logic.Spring spring = this.x;
        spring.target = f;
        spring.value = f;
        Logic.Spring spring2 = this.y;
        spring2.target = f2;
        spring2.value = f2;
        Logic.Spring spring3 = this.x;
        this.y.velocity = 0.0f;
        spring3.velocity = 0.0f;
        long jUptimeMillis = SystemClock.uptimeMillis();
        this.frameAt = jUptimeMillis;
        this.startedAt = jUptimeMillis;
        this.releasedAt = -1L;
        this.lit = allowed();
    }

    void followPoint(float f, float f2) {
        this.x.target = f;
        this.y.target = f2;
    }

    void finish() {
        if (!this.lit || this.releasedAt >= 0) {
            return;
        }
        this.releasedAt = SystemClock.uptimeMillis();
    }

    boolean drawMotion(Canvas canvas, float f, float f2) {
        return drawMotion(canvas, f, f2, false);
    }

    boolean isLit() {
        return this.lit;
    }

    boolean drawMotion(Canvas canvas, float f, float f2, boolean z) {
        return drawMotion(canvas, f, f2, z, 1.0f, 0.0f, 0.0f);
    }

    boolean drawMotion(Canvas canvas, float f, float f2, boolean z, float f3, float f4, float f5) {
        if (!this.lit || !ValueAnimator.areAnimatorsEnabled() || (!this.slider && !allowed())) {
            this.lit = false;
            return false;
        }
        long jUptimeMillis = SystemClock.uptimeMillis();
        float fFade = LivingFlow.fade(this.startedAt, this.releasedAt, jUptimeMillis);
        if (fFade <= 0.0f) {
            this.lit = false;
            return false;
        }
        float fMax = Math.max(0.0f, (jUptimeMillis - this.frameAt) / 1000.0f);
        this.frameAt = jUptimeMillis;
        boolean z2 = (!this.x.step(fMax)) | (!this.y.step(fMax));
        float fGrow = LivingFlow.grow(jUptimeMillis - this.startedAt);
        float f6 = (this.x.value * f3) + f4;
        float f7 = this.y.value + f5;
        spot(canvas, f6, f7, f * LivingFlow.radiusScale(fGrow, fFade, this.slider), f2 * fGrow * fFade);
        if (this.brisa) {
            drawCone(canvas, f6, f7, f, z, fGrow, fFade * Math.min(1.0f, f2 / 0.25f), jUptimeMillis);
        }
        if (!z2 && (!this.brisa || this.releasedAt >= 0)) {
            jUptimeMillis = jUptimeMillis;
            jUptimeMillis = jUptimeMillis;
            if (!LivingFlow.animating(this.startedAt, this.releasedAt, jUptimeMillis)) {
                return false;
            }
        }
        jUptimeMillis = jUptimeMillis;
        jUptimeMillis = jUptimeMillis;
        return true;
    }

    private void drawCone(Canvas canvas, float f, float f2, float f3, boolean z, float f4, float f5, long j) {
        if (f4 <= 0.0f || f3 <= 0.0f || !canvas.getClipBounds(this.coneBounds)) {
            return;
        }
        Rect rect = this.coneBounds;
        float f6 = z ? f - rect.left : rect.bottom - f2;
        Rect rect2 = this.coneBounds;
        float fBeamDirection = LivingFlow.beamDirection(f6, z ? rect2.right - f : f2 - rect2.top, f3);
        float f7 = 3.0f * f3;
        if (this.coneShader != null && canvas.isHardwareAccelerated()) {
            int i = this.coneTone;
            int i2 = this.tone;
            if (i != i2) {
                this.coneTone = i2;
                this.coneShader.setColorUniform("tint", i2 | 0xFF000000);
            }
            int iSave = canvas.save();
            canvas.translate(f, f2);
            canvas.rotate((z ? 180.0f : 90.0f) + (fBeamDirection < 0.0f ? 180.0f : 0.0f));
            canvas.scale(f7, f7 * f4);
            this.conePaint.setAlpha(LivingFlow.paintAlpha(0.22f * f4 * f5, this.gain));
            canvas.drawRect(0.0f, -0.6666667f, 1.0f, CONE_ASPECT, this.conePaint);
            canvas.restoreToCount(iSave);
        }
        float f8 = (j - this.startedAt) % 1000;
        for (int i3 = 0; i3 < 12; i3++) {
            float f9 = ((i3 * 83.333336f) + f8) % 1000.0f;
            float f10 = f9 / 1000.0f;
            float f11 = fBeamDirection * f7 * f10;
            float f12 = (((i3 * 7) % 11) - 5) * f3 * 0.085f * f10;
            this.glitterPaint.setColor((Math.round((((LivingFlow.glitterAlpha(f9) * 160.0f) * (1.0f - f10)) * f4) * f5) << 24) | 0x00FFFFFF);
            float f13 = (z ? -f11 : f12) + f;
            if (z) {
                f11 = f12;
            }
            canvas.drawCircle(f13, f11 + f2, Math.max(0.65f, 0.015f * f3), this.glitterPaint);
        }
    }

    @Override
    public void draw(Canvas canvas) {
        if (!this.lit || this.host == null) {
            return;
        }
        int iSave = canvas.save();
        canvas.clipPath(shape());
        boolean zDrawMotion = drawMotion(canvas, this.reach, FLASH_ALPHA);
        canvas.restoreToCount(iSave);
        if (zDrawMotion) {
            invalidateSelf();
        }
    }

    private Path shape() {
        int iWidth = getBounds().width();
        int iHeight = getBounds().height();
        float fCornerFor = this.host.getBackground() instanceof Glass ? ((Glass) this.host.getBackground()).cornerFor(iWidth, iHeight) : Glass.pillRadius(iWidth, iHeight);
        if (iWidth != this.clipW || iHeight != this.clipH || fCornerFor != this.clipCorner) {
            this.clipW = iWidth;
            this.clipH = iHeight;
            this.clipCorner = fCornerFor;
            this.clip.reset();
            this.clip.addRoundRect(0.0f, 0.0f, iWidth, iHeight, fCornerFor, fCornerFor, Path.Direction.CW);
        }
        return this.clip;
    }
}
