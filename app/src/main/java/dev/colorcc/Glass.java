package dev.colorcc;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.HorizontalScrollView;
import java.util.Collections;
import java.util.Set;

final class Glass extends Drawable implements Drawable.Callback {
    static final int COLOUR = 5;
    private static final int DARK_EXTRA = 12;
    static final int DEPTH = 6;
    private static final long FADE_MS = 90;
    private static final int FLOOD_LIGHT = -1;
    private static final int FLOOD_SHADE = -1315342;
    private static final int FROST = 8;
    static final int FROSTED = 1;
    private static final int FROST_ALONE = 32;
    static final int GLOW = 3;
    private static final String LENS = "uniform shader backdrop;\nuniform shader soft;\nuniform shader before;\nuniform shader beforeSoft;\nuniform float beforeScale;\nuniform float softScale;\nuniform float beforeSoftScale;\nuniform float blend;\nuniform float4 box;\nuniform float radius;\nuniform float2 origin;\nuniform float scale;\nuniform float zoom;\nuniform float seen;\nuniform float widen;\nuniform float band;\nuniform float stroke;\nuniform float4 look;\nuniform float4 depth;\nuniform float2 light;\nuniform float vivid;\nuniform float thick;\nlayout(color) uniform half4 wash;\nhalf3 softAt(float2 q) {\n  return (soft.eval(q + float2(-0.5, -0.5)).rgb + soft.eval(q + float2(0.5, -0.5)).rgb + soft.eval(q + float2(-0.5, 0.5)).rgb + soft.eval(q + float2(0.5, 0.5)).rgb) * 0.25;\n}\nhalf4 main(float2 xy) {\n  float2 h = box.zw * 0.5;\n  float2 p = xy - box.xy - h;\n  float r = min(radius, min(h.x, h.y));\n  float2 q = abs(p) - h + r;\n  float d = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;\n  half cover = half(clamp(0.5 - d, 0.0, 1.0));\n  if (cover <= 0.0) { return half4(0.0); }\n  float2 n = (q.x > 0.0 && q.y > 0.0) ? normalize(q) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));\n  n *= float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);\n  half3 env = half3(1.0);\n  if (seen > 0.0) {\n    float2 base = origin + (box.xy + h + p * widen) * zoom;\n    float2 at = base * scale;\n    env = backdrop.eval(at).rgb;\n    if (depth.z > 0.0) { env = mix(env, softAt(at * softScale), half(depth.z)); }\n    if (blend < 1.0) {\n      float2 bt = base * beforeScale;\n      half3 old = before.eval(bt).rgb;\n      if (depth.z > 0.0) { old = mix(old, beforeSoft.eval(bt * beforeSoftScale).rgb, half(depth.z)); }\n      env = mix(old, env, half(blend));\n    }\n    half l = dot(env, half3(0.299, 0.587, 0.114));\n    env = clamp(mix(half3(l), env, half(vivid)), 0.0, 1.0);\n    env = env + (1.0 - env) * half(look.w);\n    env = mix(half3(1.0), env, half(seen));\n  }\n  half4 w = half4(wash.rgb * wash.a, wash.a);\n  half f = half(look.x * seen);\n  half3 c = w.rgb + env * f * (1.0 - w.a);\n  half a = w.a + f * (1.0 - w.a);\n  float t = clamp(1.0 + d / band, 0.0, 1.0);\n  half g = half(look.y * t * t * mix(0.3, 1.0, seen));\n  c = (env + (1.0 - env) * half(depth.w)) * g + c * (1.0 - g);\n  a = g + a * (1.0 - g);\n  float lit = dot(n, light);\n  float top = clamp((1.0 - dot(p / h, light)) / 1.1, 0.0, 1.0);\n  half sheen = half(depth.x * (1.0 - top) * (1.0 - top));\n  c = half3(sheen) + c * (1.0 - sheen);\n  a = sheen + a * (1.0 - sheen);\n  float inner = clamp(1.0 + d / (stroke * 5.0), 0.0, 1.0);\n  half shade = half(abs(depth.y) * inner * inner * max(depth.y > 0.0 ? lit : -lit, 0.0));\n  c = c * (1.0 - shade);\n  a = shade + a * (1.0 - shade);\n  half th = half(thick * clamp(dot(p / h, light), -1.0, 1.0));\n  c = th > 0.0 ? c + (a - c) * th : c * (1.0 + th);\n  float3 n3 = fract(floor(xy).xyx * 0.1031);\n  n3 += float3(dot(n3, n3.yzx + 33.33));\n  half dither = half((fract((n3.x + n3.y) * n3.z) - 0.5) / 255.0);\n  float s = max(stroke * 0.5, 0.8);\n  half line = half(clamp(1.0 - abs(d + s) / (s + 0.5), 0.0, 1.0) * look.z * (0.4 + 0.6 * abs(lit)));\n  c = mix(env, half3(1.0), 0.55) * line + c * (1.0 - line);\n  a = line + a * (1.0 - line);\n  return half4(clamp(c + dither * a, 0.0, a), a) * cover;\n}\n";
    static final int LIQUID = 0;
    private static final float LIQUID_WASH = 0.4f;
    static final int OPAQUE = 2;
    static final int OUTLINE = 4;
    private static final int OPAQUE_BASE = 12;
    private static final float PILL_MAX = 34.0f;
    static final int PLAIN = 3;
    static final int PLAIN_AUTO = 0;
    static final int PLAIN_BLACK = 2;
    private static final int PLAIN_EDGE = 1308622847;
    static final int PLAIN_WHITE = 1;
    static final int RIM = 2;
    static final float ROUND = -2.0f;
    static final int SCATTER = 4;
    private static final float SHADE_SATURATION = 1.8f;
    static final int SHINE = 1;
    static final int SOFT_OF_SCREEN = 12;
    private static final int SOFT_PASSES = 32;
    private static final long STREAM_GAP_MS = 500;
    static final int TINT = 0;
    private static final float WELL = 0.3f;
    private static Shader backdrop;
    private static long backdropRevealAt;
    private static float backdropScale;
    private static Shader before;
    private static float beforeScale;
    private static Shader beforeSoft;
    static View bendRoot;
    private static long changedAt;
    static View chromeRoot;
    private static Bitmap copied;
    private static Bitmap copiedFrom;
    static boolean dark;
    private static RuntimeShader lens;
    private static boolean lensBroken;
    static int look;
    static View menuRoot;
    static View noteRoot;
    private static Bitmap picture;
    static volatile int plainColour;
    static View previewRoot;
    static View slideRoot;
    private static Shader soft;
    private static boolean stale;
    private final int active;
    private int alpha;
    private final float[] at;
    private final Paint body;
    private final float centerX;
    private final float centerY;
    private final Paint edge;
    private final Paint flood;
    private final Paint glass;
    private final int idle;
    private final boolean ink;
    private final RectF inset;
    private float level;
    private boolean notes;
    private final Paint pictureFill;
    private Bitmap pictureOf;
    private Shader pictureShader;
    private final Matrix place;
    private final float radius;
    private boolean recessed;
    private final RectF rect;
    private final Path shape;
    private boolean steady;
    private Drawable underlay;
    private final float density;
    private final float unit;
    private static final float RAISED = 0.16f;
    private static final float[][] LOOK = {new float[]{0.0f, 0.75f, 1.0f, 0.04f}, new float[]{1.0f, 0.15f, 0.9f, RAISED}, new float[]{0.0f, 0.4f, 1.0f, 0.1f}};
    private static final float[] BAND = {5.0f, 3.0f, 3.0f};
    private static final float[] GLOW_LIFT = {0.12f, 0.3f, 0.3f};
    static final float[][] TUNE_RANGE = {new float[]{0.0f, 2.5f}, new float[]{0.0f, 2.0f}, new float[]{0.4f, 2.2f}, new float[]{0.0f, 2.0f}, new float[]{0.0f, 1.6f}, new float[]{0.3f, 1.7f}, new float[]{0.0f, 2.5f}};
    static final int TUNES = 7;
    static final float[][] tune = Logic.tunes(null, 3, TUNES);
    static final float[] OLD_STEPS = {0.5f, 1.0f, 1.6f};
    private static int unseenLogs = 5;
    private static final float[] SHEEN = {0.1f, 0.12f, 0.14f};
    private static final float[] THICK = {0.0f, 0.07f, 0.06f};
    private static final float[] DIFFUSE = {0.6f, 1.0f, 0.8f};
    private static final float[] VIVID = {1.15f, 1.3f, 1.4f};
    private static final float[] WIDEN = {1.3f, 1.1f, 1.2f};
    private static final Shader NOTHING = new BitmapShader(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    private static float pictureScale = 1.0f;
    private static float softScale = 1.0f;
    private static float beforeSoftScale = 1.0f;
    static Set<View> moving = Collections.EMPTY_SET;
    static final ColorFilter SHADE_COLOURS = shadeColours();
    static final ColorFilter LIVE_COLOURS = liveColours();
    private static final float CURVED_SATURATION = 1.1999999f;
    static final ColorFilter SHADE_FROM_SCREEN = fromScreen(CURVED_SATURATION, 0.744f);
    static final ColorFilter LIVE_FROM_SCREEN = fromScreen(1.0f, 0.6f);
    private static float lightX = 0.0f;
    private static float lightY = -1.0f;

    @Override
    public int getOpacity() {
        return -3;
    }

    private int activeLook() {
        return (this.notes && GlassEffects.notifGlassSeparate) ? GlassEffects.notifGlassLook : look;
    }

    private int activePlainColour() {
        return (this.notes && GlassEffects.notifGlassSeparate) ? GlassEffects.notifGlassPlain : plainColour;
    }

    private float activeTune(int i) {
        if (this.notes && GlassEffects.notifGlassSeparate) {
            if (i == 0) return GlassEffects.notifGlassTint;
            if (i == 1) return GlassEffects.notifGlassShine;
            if (i == 4) return 1.0f;
        }
        int cur = activeLook();
        if (cur < 0 || cur > 2) return 1.0f;
        if (i == 2 || i == 4) return 1.0f;
        return tune[cur][i];
    }

    private float activeRefraction() {
        return (this.notes && GlassEffects.notifGlassSeparate) ? GlassEffects.notifGlassRefraction : GlassEffects.refractionScale;
    }

    private float activeStroke() {
        return (this.notes && GlassEffects.notifGlassSeparate) ? GlassEffects.notifGlassStroke : GlassEffects.strokeScale;
    }

    private float activeLift() {
        return (this.notes && GlassEffects.notifGlassSeparate) ? GlassEffects.notifGlassLift : GlassEffects.liftScale;
    }

    private static float tuned(int i) {
        int i2 = look;
        if (i2 < 0 || i2 > 2) {
            return 1.0f;
        }
        return tune[i2][i];
    }

    Glass steady() {
        this.steady = true;
        return this;
    }

    Glass forNotes() {
        this.notes = true;
        return this;
    }

    Glass(float f, int i, int i2, float f2, float f3) {
        this.ink = GlassTokens.isInkIdle(i);
        Paint paint = new Paint(1);
        this.body = paint;
        this.flood = new Paint(1);
        Paint paint2 = new Paint(1);
        this.edge = paint2;
        this.glass = new Paint();
        this.rect = new RectF();
        this.inset = new RectF();
        this.shape = new Path();
        this.at = new float[]{0.0f, 0.0f, 1.0f};
        this.alpha = 255;
        this.place = new Matrix();
        this.pictureFill = new Paint(3);
        this.radius = f;
        this.idle = i;
        this.active = i2;
        this.centerX = f2;
        this.centerY = f3;
        DisplayMetrics displayMetrics = Resources.getSystem().getDisplayMetrics();
        this.density = displayMetrics.density;
        float fMin = Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels) / 360.0f;
        this.unit = fMin;
        paint2.setStyle(Paint.Style.STROKE);
        paint2.setStrokeWidth(fMin * 0.6f);
        paint2.setColor(PLAIN_EDGE);
        paint.setColor(i);
    }

    static void prepare() {
        lens();
    }

    private static RuntimeShader lens() {
        if (lens == null && !lensBroken) {
            try {
                lens = new RuntimeShader(LENS);
            } catch (Throwable th) {
                lensBroken = true;
                Hook.log("glass shader not compiled, plain glass instead: " + String.valueOf(th));
            }
        }
        return lens;
    }

    private static ColorFilter shadeColours() {
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setSaturation(CURVED_SATURATION);
        colorMatrix.postConcat(new ColorMatrix(new float[]{1.24f, 0.0f, 0.0f, 0.0f, -46.0f, 0.0f, 1.24f, 0.0f, 0.0f, -46.0f, 0.0f, 0.0f, 1.24f, 0.0f, -46.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f}));
        return new ColorMatrixColorFilter(colorMatrix);
    }

    private static ColorFilter liveColours() {
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setSaturation(1.0f);
        colorMatrix.postConcat(new ColorMatrix(new float[]{1.0f, 0.0f, 0.0f, 0.0f, -37.0f, 0.0f, 1.0f, 0.0f, 0.0f, -37.0f, 0.0f, 0.0f, 1.0f, 0.0f, -37.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f}));
        return new ColorMatrixColorFilter(colorMatrix);
    }

    private static ColorFilter fromScreen(float f, float f2) {
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setSaturation(f);
        colorMatrix.postConcat(new ColorMatrix(new float[]{f2, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, f2, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, f2, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f}));
        return new ColorMatrixColorFilter(colorMatrix);
    }

    private boolean darkWash() {
        return dark || this.ink;
    }

    static boolean blending() {
        if (before == null) {
            return false;
        }
        if (SystemClock.uptimeMillis() - changedAt < FADE_MS) {
            return true;
        }
        beforeSoft = null;
        before = null;
        return false;
    }

    static boolean needsBackdrop() {
        return (look < 3) || (GlassEffects.notifGlassSeparate && GlassEffects.notifGlassLook < 3);
    }

    static boolean setBackdrop(Bitmap bitmap, Bitmap bitmap2, float f) {
        boolean z = false;
        if (bitmap == null && backdrop == null) {
            return false;
        }
        if (bitmap != null && !needsBackdrop()) {
            return false;
        }
        boolean z2 = stale;
        stale = false;
        if (bitmap == null) {
            backdrop = null;
            backdropRevealAt = 0L;
            soft = null;
            picture = null;
            beforeSoft = null;
            before = null;
            return true;
        }
        long jUptimeMillis = SystemClock.uptimeMillis();
        if (backdrop == null || z2) {
            backdropRevealAt = jUptimeMillis;
        }
        if (!z2 && jUptimeMillis - changedAt > 500) {
            z = true;
        }
        before = z ? backdrop : null;
        beforeSoft = z ? soft : null;
        beforeScale = backdropScale;
        beforeSoftScale = softScale;
        changedAt = jUptimeMillis;
        BitmapShader bitmapShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        bitmapShader.setFilterMode(2);
        BitmapShader bitmapShader2 = new BitmapShader(bitmap2, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        bitmapShader2.setFilterMode(2);
        backdrop = bitmapShader;
        soft = bitmapShader2;
        backdropScale = f;
        picture = bitmap;
        pictureScale = f;
        softScale = bitmap2.getWidth() / bitmap.getWidth();
        return true;
    }

    static Bitmap soften(Bitmap bitmap, int i) {
        int iMax = Math.max(1, Math.min(bitmap.getWidth(), (bitmap.getWidth() * i) / 12));
        int iMax2 = Math.max(1, Math.min(bitmap.getHeight(), (bitmap.getHeight() * i) / 12));
        while (bitmap.getWidth() / 2 >= iMax && bitmap.getHeight() / 2 >= iMax2) {
            bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.getWidth() / 2, bitmap.getHeight() / 2, true);
        }
        int[] iArr = new int[iMax * iMax2];
        Bitmap.createScaledBitmap(bitmap, iMax, iMax2, true).getPixels(iArr, 0, iMax, 0, 0, iMax, iMax2);
        for (int i2 = 0; i2 < 32; i2++) {
            Logic.smooth(iArr, iMax, iMax2);
        }
        return Bitmap.createBitmap(iArr, iMax, iMax2, Bitmap.Config.ARGB_8888);
    }

    static boolean bending() {
        return backdrop != null;
    }

    private static float backdropReveal() {
        if (backdrop == null || backdropRevealAt <= 0L) {
            return 0.0f;
        }
        float t = Logic.clamp((SystemClock.uptimeMillis() - backdropRevealAt) / 180.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    static void staleBackdrop() {
        stale = backdrop != null;
    }

    static boolean setLight(float f, float f2) {
        float fHypot = (float) Math.hypot(f, f2);
        if (fHypot < 0.001f) {
            return false;
        }
        float f3 = f / fHypot;
        float f4 = f2 / fHypot;
        if ((lightX * f3) + (lightY * f4) > 0.9994f) {
            return false;
        }
        lightX = f3;
        lightY = f4;
        return true;
    }

    Glass recessed() {
        this.recessed = true;
        return this;
    }

    void setUnderlay(Drawable drawable) {
        this.underlay = drawable;
        drawable.setCallback(this);
        drawable.setBounds(getBounds());
    }

    float level() {
        return this.level;
    }

    void setLevel(float f) {
        float fClamp = Logic.clamp(f);
        if (fClamp == this.level) {
            return;
        }
        this.level = fClamp;
        invalidateSelf();
    }

    private float cornerRadius() {
        return cornerFor(this.rect.width(), this.rect.height());
    }

    float cornerFor(float f, float f2) {
        float fMin = Math.min(f, f2) / 2.0f;
        float f3 = this.radius;
        if (f3 == ROUND) {
            return fMin;
        }
        return f3 < 0.0f ? pillRadius(f, f2) : Math.min(f3, fMin);
    }

    static float pillRadius(float f, float f2) {
        DisplayMetrics displayMetrics = Resources.getSystem().getDisplayMetrics();
        return Math.min(Math.min(f, f2) / 2.0f, (Math.min(displayMetrics.widthPixels, displayMetrics.heightPixels) * PILL_MAX) / 360.0f);
    }

    @Override
    protected void onBoundsChange(Rect rect) {
        this.rect.set(rect);
        float fCornerRadius = cornerRadius();
        this.shape.reset();
        this.shape.addRoundRect(this.rect, fCornerRadius, fCornerRadius, Path.Direction.CW);
        this.flood.setShader(new LinearGradient(this.rect.left, this.rect.top, this.rect.right, this.rect.bottom, -1, FLOOD_SHADE, Shader.TileMode.CLAMP));
        Drawable drawable = this.underlay;
        if (drawable != null) {
            drawable.setBounds(rect);
        }
    }

    @Override
    public void draw(Canvas canvas) {
        Glass glass;
        Canvas canvas2;
        int i;
        if (this.rect.isEmpty() || this.alpha == 0) {
            return;
        }
        float fCornerRadius = cornerRadius();
        this.flood.setAlpha(scaled(this.active));
        int curLook = activeLook(); RuntimeShader runtimeShaderLens = (curLook == 3 || curLook == 4 || !canvas.isHardwareAccelerated()) ? null : lens();
        boolean z = false;
        boolean z2 = (runtimeShaderLens == null || backdrop == null || (stale && !this.notes) || (!restPosition(this.at) && !this.notes)) ? false : true;
        if (this.notes && curLook != 3 && runtimeShaderLens == null && (i = unseenLogs) > 0) {
            unseenLogs = i - 1;
            Hook.log("notification glass drawn without the background: hardware " + canvas.isHardwareAccelerated());
        }
        if (!lit()) {
            int iIdle = this.idle;
            if ((iIdle >>> 24) < 240) {
                int i2 = curLook;
                if (i2 == 3) {
                    if (this.notes) {
                        iIdle = GlassTokens.idle(dark);
                    }
                    int iPlain = GlassTokens.plain(iIdle, activePlainColour(), dark, darkWash());
                    this.body.setColor(iPlain);
                    this.body.setAlpha(scaled(iPlain));
                    canvas.drawRoundRect(this.rect, fCornerRadius, fCornerRadius, this.body);
                    Drawable drawable = this.underlay;
                    if (drawable != null) {
                        drawable.draw(canvas);
                    }
                    drawLevel(canvas);
                    return;
                }
                if (i2 == 4) {
                    int fillA = Math.max(0, Math.min(255, Math.round(GlassEffects.outlineFillAlpha * this.alpha)));
                    int fillRgb = dark ? 0x001A1C18 : 0x00FFFFFF;
                    this.body.setColor((fillA << 24) | fillRgb);
                    canvas.drawRoundRect(this.rect, fCornerRadius, fCornerRadius, this.body);
                    int borderA = Math.max(0, Math.min(255, Math.round(GlassEffects.outlineBorderAlpha * this.alpha)));
                    float strokePx = 1.2f * this.density;
                    float halfStroke = strokePx * 0.5f;
                    this.edge.setStyle(Paint.Style.STROKE);
                    this.edge.setStrokeWidth(strokePx);
                    this.edge.setColor((borderA << 24) | 0x00FFFFFF);
                    this.inset.set(this.rect.left + halfStroke, this.rect.top + halfStroke, this.rect.right - halfStroke, this.rect.bottom - halfStroke);
                    float rInset = Math.max(0.0f, fCornerRadius - halfStroke);
                    canvas.drawRoundRect(this.inset, rInset, rInset, this.edge);
                    Drawable drawable = this.underlay;
                    if (drawable != null) {
                        drawable.draw(canvas);
                    }
                    drawLevel(canvas);
                    return;
                }
                float[] fArr = LOOK[i2];
                if (runtimeShaderLens == null) {
                    if (this.notes && picture != null && drawPicture(canvas, fCornerRadius)) {
                        z = true;
                    }
                    drawPlain(canvas, fCornerRadius, z);
                    glass = this;
                    canvas2 = canvas;
                } else {
                    glass = this;
                    canvas2 = canvas;
                    float reveal = z2 ? backdropReveal() : 0.0f;
                    glass.drawLens(canvas2, runtimeShaderLens, fCornerRadius, reveal, fArr[0], activeTune(3) * fArr[1], fArr[2], fArr[3], activeTune(5) * VIVID[i2], washColour(reveal), true);
                }
                Drawable drawable2 = glass.underlay;
                if (drawable2 != null) {
                    drawable2.draw(canvas2);
                }
                glass.drawLevel(canvas2);
                return;
            }
        }
        canvas.drawRoundRect(this.rect, fCornerRadius, fCornerRadius, this.flood);
    }

    private void drawLevel(Canvas canvas) {
        if (this.level > 0.001f) {
            int iSave = canvas.save();
            canvas.clipPath(this.shape);
            canvas.drawCircle(this.rect.left + (this.rect.width() * this.centerX), this.rect.top + (this.rect.height() * this.centerY), ((float) Math.hypot(this.rect.width(), this.rect.height())) * this.level * 1.1f, this.flood);
            canvas.restoreToCount(iSave);
        }
    }

    private void drawLens(Canvas canvas, RuntimeShader runtimeShader, float f, float seen, float f2, float f3, float f4, float f5, float f6, int i, boolean z2) {
        float fTuned;
        boolean hasSeen = seen > 0.0f;
        float fMin = Math.min(this.rect.width(), this.rect.height());
        runtimeShader.setFloatUniform("box", this.rect.left, this.rect.top, this.rect.width(), this.rect.height());
        runtimeShader.setFloatUniform("radius", f);
        float[] fArr = this.at;
        boolean z3 = false;
        runtimeShader.setFloatUniform("origin", fArr[0], fArr[1]);
        runtimeShader.setFloatUniform("scale", backdropScale);
        runtimeShader.setFloatUniform("zoom", this.at[2]);
        float fTuned2 = 0.0f;
        runtimeShader.setFloatUniform("seen", seen);
        int curLook = Math.max(0, Math.min(2, activeLook())); runtimeShader.setFloatUniform("widen", Math.max(1.0f, 1.0f + ((WIDEN[curLook] - 1.0f) * activeRefraction())));
        runtimeShader.setFloatUniform("band", Math.max(1.0f, Math.min(fMin / 2.0f, this.unit * BAND[curLook] * activeTune(2))));
        runtimeShader.setFloatUniform("stroke", this.unit * 0.6f * activeStroke());
        float fLift = Math.max(0.0f, Math.min(0.65f, f5 * activeLift())); runtimeShader.setFloatUniform("look", f2, f3, Math.min(1.0f, activeTune(1) * f4), darkWash() ? 0.25f * fLift : fLift);
        float fTuned3 = (!z2 || this.recessed) ? 0.0f : SHEEN[curLook] * activeTune(1);
        if (z2) {
            fTuned = (this.recessed ? 0.3f : -0.16f) * activeTune(6);
        } else {
            fTuned = 0.0f;
        }
        runtimeShader.setFloatUniform("depth", fTuned3, fTuned, hasSeen ? Math.min(1.0f, DIFFUSE[curLook] * activeTune(4)) : 0.0f, Math.max(0.0f, Math.min(0.85f, GLOW_LIFT[curLook] * activeLift())));
        runtimeShader.setInputShader("soft", hasSeen ? soft : NOTHING);
        if (hasSeen && before != null && !GlassEffects.closingShade) {
            z3 = true;
        }
        runtimeShader.setInputShader("before", z3 ? before : NOTHING);
        runtimeShader.setInputShader("beforeSoft", z3 ? beforeSoft : NOTHING);
        runtimeShader.setFloatUniform("beforeScale", beforeScale);
        runtimeShader.setFloatUniform("softScale", softScale);
        runtimeShader.setFloatUniform("beforeSoftScale", beforeSoftScale);
        runtimeShader.setFloatUniform("blend", z3 ? Logic.clamp((SystemClock.uptimeMillis() - changedAt) / 90.0f) : 1.0f);
        runtimeShader.setFloatUniform("light", lightX, lightY);
        runtimeShader.setFloatUniform("vivid", f6);
        if (z2) {
            fTuned2 = (this.recessed ? -THICK[curLook] : THICK[curLook]) * activeTune(6);
        }
        runtimeShader.setFloatUniform("thick", fTuned2);
        runtimeShader.setColorUniform("wash", i);
        runtimeShader.setInputShader("backdrop", hasSeen ? backdrop : NOTHING);
        this.glass.setShader(runtimeShader);
        this.glass.setAlpha(this.alpha);
        canvas.drawRect(this.rect, this.glass);
    }

    private boolean lit() {
        return this.level >= 0.999f && (this.active >>> 24) >= 240;
    }

    boolean litLight() {
        if (!lit()) {
            return false;
        }
        int i = this.active;
        return (((i >> 16) & 255) + ((i >> 8) & 255)) + (i & 255) >= 600;
    }

    private int washColour(float seen) {
        int iRound;
        int iIdle = this.notes ? GlassTokens.idle(dark) : this.idle;
        int i = activeLook();
        if (i == 2) {
            return GlassTokens.opaque(iIdle, darkWash());
        }
        if (i == 1) {
            iRound = Math.min(255, (iIdle >>> 24) + 8 + Math.round((1.0f - seen) * 32.0f));
        } else if (i == 0 && !this.steady) {
            iRound = iIdle >>> 24;
            if (iRound < 240) {
                iRound = Math.round(iRound * (1.0f - (0.6f * seen)));
            }
        } else {
            iRound = iIdle >>> 24;
        }
        if (!this.steady && iRound < 240) {
            iRound = Math.min(239, Math.round(iRound * activeTune(0)));
        }
        return (!darkWash() || iRound >= 240) ? (16777215 & iIdle) | (iRound << 24) : Math.min(255, iRound + 12) << 24;
    }

    private boolean drawPicture(Canvas canvas, float f) {
        Bitmap bitmap = readable();
        if (bitmap == null) {
            return false;
        }
        if (this.pictureShader == null || this.pictureOf != bitmap) {
            this.pictureShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            this.pictureOf = bitmap;
        }
        restPosition(this.at);
        Matrix matrix = this.place;
        float[] fArr = this.at;
        matrix.setTranslate(fArr[0], fArr[1]);
        Matrix matrix2 = this.place;
        float f2 = pictureScale;
        matrix2.postScale(f2, f2);
        Matrix matrix3 = this.place;
        matrix3.invert(matrix3);
        this.pictureShader.setLocalMatrix(this.place);
        this.pictureFill.setShader(this.pictureShader);
        this.pictureFill.setAlpha(this.alpha);
        canvas.drawRoundRect(this.rect, f, f, this.pictureFill);
        return true;
    }

    private static Bitmap readable() {
        Bitmap bitmap = picture;
        if (bitmap == null || bitmap.isRecycled()) {
            return null;
        }
        if (bitmap.getConfig() != Bitmap.Config.HARDWARE) {
            return bitmap;
        }
        if (copiedFrom != bitmap) {
            copiedFrom = bitmap;
            try {
                copied = bitmap.copy(Bitmap.Config.ARGB_8888, false);
            } catch (Throwable unused) {
                copied = null;
            }
        }
        return copied;
    }

    private void drawPlain(Canvas canvas, float f) {
        drawPlain(canvas, f, false);
    }

    private void drawPlain(Canvas canvas, float f, boolean z) {
        int iWashColour = washColour(z ? 1.0f : 0.0f);
        this.body.setColor(iWashColour);
        this.body.setAlpha(scaled(iWashColour));
        canvas.drawRoundRect(this.rect, f, f, this.body);
        float strokeWidth = this.edge.getStrokeWidth() / 2.0f;
        this.inset.set(this.rect.left + strokeWidth, this.rect.top + strokeWidth, this.rect.right - strokeWidth, this.rect.bottom - strokeWidth);
        float fMax = Math.max(0.0f, f - strokeWidth);
        this.edge.setAlpha(scaled(PLAIN_EDGE));
        canvas.drawRoundRect(this.inset, fMax, fMax, this.edge);
    }

    private boolean restPosition(float[] fArr) {
        Object callback = getCallback();
        while (callback instanceof Drawable) {
            callback = ((Drawable) callback).getCallback();
        }
        View view = callback instanceof View ? (View) callback : null;
        float left = 0.0f;
        View view2 = view;
        boolean z = false;
        boolean z2 = false;
        float scaleX = 1.0f;
        float top = 0.0f;
        while (view2 != null) {
            Object parent = view2.getParent();
            if (view2 == slideRoot) {
                z2 = true;
            }
            boolean z3 = z2 || moving.contains(view2);
            if (view2 != view && !z3) {
                left = ((left - view2.getPivotX()) * view2.getScaleX()) + view2.getPivotX();
                top = ((top - view2.getPivotY()) * view2.getScaleY()) + view2.getPivotY();
                scaleX *= view2.getScaleX();
            }
            boolean z4 = parent instanceof View;
            if (!z4 || !(((View) parent).getParent() instanceof HorizontalScrollView)) {
                left += view2.getLeft();
            }
            if (!z3) {
                left += view2.getTranslationX();
                top += view2.getTranslationY();
            }
            top += view2.getTop() - ((!z4 || z2) ? 0 : ((View) parent).getScrollY());
            if (view2 == bendRoot || view2 == menuRoot || view2 == noteRoot || view2 == previewRoot || view2 == chromeRoot) {
                z = true;
            }
            view2 = z4 ? (View) parent : null;
        }
        fArr[0] = left;
        fArr[1] = top;
        fArr[2] = scaleX;
        return z;
    }

    private int scaled(int i) {
        return Math.round(((i >>> 24) * this.alpha) / 255.0f);
    }

    @Override
    public void setAlpha(int i) {
        this.alpha = i;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        this.body.setColorFilter(colorFilter);
        this.flood.setColorFilter(colorFilter);
        this.edge.setColorFilter(colorFilter);
        this.glass.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public void invalidateDrawable(Drawable drawable) {
        invalidateSelf();
    }

    @Override
    public void scheduleDrawable(Drawable drawable, Runnable runnable, long j) {
        scheduleSelf(runnable, j);
    }

    @Override
    public void unscheduleDrawable(Drawable drawable, Runnable runnable) {
        unscheduleSelf(runnable);
    }
}
