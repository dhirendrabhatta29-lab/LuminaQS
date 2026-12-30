package dev.colorcc;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.util.Log;

final class EdgeGlow {
    private static final String SOURCE = "uniform float3 dims;uniform float bend;uniform float barAlpha, glowAlpha, falloff, chroma;const float FAR = 1e6;float sdParabola(float2 pos, float wi, float he) { pos.x = abs(pos.x); float ik = wi * wi / he; float p = ik * (he - pos.y - .5 * ik) / 3.; float q = pos.x * ik * ik * .25; float h = q * q - p * p * p; float r = sqrt(abs(h)); float x = (h > 0.) ? pow(q + r, 1. / 3.) - pow(abs(q - r), 1. / 3.) * sign(r - q)  : 2. * cos(atan(r / max(q, 1e-6)) / 3.) * sqrt(max(p, 0.)); x = min(x, wi); return length(pos - float2(x, he - x * x / ik)) * sign(ik * (pos.y - he) + pos.x * pos.x);}float udSegment(float2 p, float2 a, float2 b) { float2 ba = b - a; float2 pa = p - a; float h = clamp(dot(pa, ba) / dot(ba, ba), 0., 1.); return length(pa - h * ba);}float lineDist(float2 pos, float wi, float he) { if (abs(he) > .001) return abs(sdParabola(pos, wi, he)); return udSegment(pos, float2(-wi, 0.), float2(wi, 0.));}float glow(float2 pos, float wi, float he) { float d = lineDist(pos, wi, he); return min(1., exp(-max(d - dims.z * 2., 0.) / falloff));}half4 main(float2 frag) { float wi = dims.x; float he = -(dims.y + bend); if (abs(he) < .5) he = 0.; float d = lineDist(frag, wi, he) - dims.z * 2.; float bar = (1. - smoothstep(-1., 1., d)) * barAlpha; float centre = glow(frag, wi, he); float up = glow(frag + float2(0., chroma), wi, he); float down = glow(frag - float2(0., chroma), wi, he); float3 red = float3(.6, .05, .05); float3 blue = float3(.05, .15, .6); float3 rgb = up * red + down * blue + centre * (float3(1.) - red - blue); float a = centre * glowAlpha; float3 premul = rgb * glowAlpha * a + float3(bar); float alpha = clamp(a * a + bar, 0., 1.); return half4(half3(min(premul, float3(alpha))), half(alpha));}";
    private RuntimeShader shader;
    private boolean unsupported;
    private final Paint paint = new Paint(1);
    private final Matrix matrix = new Matrix();
    private final float[] values = new float[9];

    EdgeGlow() {
    }

    static float intensity(float f) {
        if (f <= 0.0f) {
            return 0.0f;
        }
        return Math.min(1.0f, f * 1.6f);
    }

    static float bendDp(float f) {
        return Math.max(0.0f, Math.min(1.0f, f)) * 12.0f;
    }

    static float glowAlpha(float f) {
        return Math.min(1.0f, Math.max(0.0f, f) * 1.4f);
    }

    static float barAlpha(float f) {
        float fMax = Math.max(0.0f, Math.min(1.0f, (f - 0.08f) / 0.5f));
        return fMax * fMax * (3.0f - (fMax * 2.0f));
    }

    void place(float f, float f2, boolean z, boolean z2) {
        float f3 = z2 ? 1.0f : -1.0f;
        if (z) {
            float[] fArr = this.values;
            fArr[0] = 1.0f;
            fArr[1] = 0.0f;
            fArr[2] = f;
            fArr[3] = 0.0f;
            fArr[4] = f3;
            fArr[5] = f2;
        } else {
            float[] fArr2 = this.values;
            fArr2[0] = 0.0f;
            fArr2[1] = f3;
            fArr2[2] = f;
            fArr2[3] = 1.0f;
            fArr2[4] = 0.0f;
            fArr2[5] = f2;
        }
        float[] fArr3 = this.values;
        fArr3[6] = 0.0f;
        fArr3[7] = 0.0f;
        fArr3[8] = 1.0f;
        this.matrix.setValues(fArr3);
    }

    boolean draw(Canvas canvas, float f, float f2, float f3, float f4) {
        if (!canvas.isHardwareAccelerated() || this.unsupported || f4 <= 0.002f || f <= 4.0f) {
            return false;
        }
        if (this.shader == null) {
            try {
                RuntimeShader runtimeShader = new RuntimeShader(SOURCE);
                this.shader = runtimeShader;
                this.paint.setShader(runtimeShader);
            } catch (IllegalArgumentException e) {
                this.unsupported = true;
                Log.w("GlassUI-EdgeGlow", "edge glow shader unavailable", e);
                return false;
            }
        }
        float f5 = f * 0.5f;
        this.shader.setFloatUniform("dims", 0.78f * f5, 0.0f, 0.6f * f3);
        this.shader.setFloatUniform("bend", bendDp(f4) * f3);
        this.shader.setFloatUniform("barAlpha", barAlpha(f4));
        this.shader.setFloatUniform("glowAlpha", glowAlpha(f4));
        this.shader.setFloatUniform("falloff", 7.0f * f3);
        this.shader.setFloatUniform("chroma", ((Math.min(1.0f, f4) * 1.6f) + 1.2f) * f3);
        int iSave = canvas.save();
        canvas.concat(this.matrix);
        canvas.drawRect(-f5, -f2, f5, f3 * 6.0f, this.paint);
        canvas.restoreToCount(iSave);
        return true;
    }
}
