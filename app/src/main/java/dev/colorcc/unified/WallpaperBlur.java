package dev.colorcc.unified;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import dev.colorcc.GpuBlur;

/** Wallpaper-sampled blur used by launcher widgets; it never samples screen content. */
final class WallpaperBlur extends Drawable {
    private Bitmap blurred;
    private BitmapShader shader;
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final Matrix shaderMatrix = new Matrix();
    private float cornerRadius;

    WallpaperBlur(float cornerRadius, boolean dark) {
        setMaterial(cornerRadius, dark);
    }

    void setMaterial(float cornerRadius, boolean dark) {
        int color = dark ? 0x47000000 : 0x26000000;
        if (this.cornerRadius == cornerRadius && tint.getColor() == color) return;
        this.cornerRadius = Math.max(0.0f, cornerRadius);
        tint.setColor(color);
        invalidateSelf();
    }

    void setBitmap(Bitmap bitmap) {
        if (blurred == bitmap) return;
        blurred = bitmap;
        shader = bitmap == null ? null : new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        updateShader();
        invalidateSelf();
    }

    boolean hasBitmap() { return blurred != null && !blurred.isRecycled(); }

    @Override public int getOpacity() { return -3; }

    @Override protected void onBoundsChange(Rect rect) {
        bounds.set(rect);
        updateShader();
    }

    private void updateShader() {
        if (!hasBitmap() || bounds.isEmpty()) {
            image.setShader(null);
            return;
        }
        shaderMatrix.setScale(bounds.width() / blurred.getWidth(), bounds.height() / blurred.getHeight());
        shaderMatrix.postTranslate(bounds.left, bounds.top);
        shader.setLocalMatrix(shaderMatrix);
        image.setShader(shader);
    }

    @Override public void draw(Canvas canvas) {
        if (bounds.isEmpty()) return;
        float radius = Math.min(cornerRadius, Math.min(bounds.width(), bounds.height()) * 0.5f);
        if (hasBitmap() && image.getShader() != null) canvas.drawRoundRect(bounds, radius, radius, image);
        canvas.drawRoundRect(bounds, radius, radius, tint);
    }

    @Override public void setAlpha(int alpha) {
        image.setAlpha(alpha);
        tint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        image.setColorFilter(filter);
        invalidateSelf();
    }

    /** Crop, downsample, and render a wallpaper patch with a bounded GPU blur. */
    static Bitmap soften(Bitmap wallpaper, int left, int top, int cropWidth, int cropHeight, int downsample) {
        if (wallpaper == null || wallpaper.isRecycled() || cropWidth <= 0 || cropHeight <= 0) return null;
        int x = Math.max(0, Math.min(left, wallpaper.getWidth() - 1));
        int y = Math.max(0, Math.min(top, wallpaper.getHeight() - 1));
        int width = Math.min(cropWidth, wallpaper.getWidth() - x);
        int height = Math.min(cropHeight, wallpaper.getHeight() - y);
        int scale = Math.max(1, downsample);
        int outWidth = Math.max(2, width / scale);
        int outHeight = Math.max(2, height / scale);
        Bitmap sampled = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sampled);
        Paint samplePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        canvas.drawBitmap(wallpaper, new Rect(x, y, x + width, y + height),
                new Rect(0, 0, outWidth, outHeight), samplePaint);

        GpuBlur engine = null;
        try {
            engine = new GpuBlur(outWidth, outHeight);
            float radius = Math.max(4.0f, Math.min(outWidth, outHeight) * 0.045f);
            Bitmap blurred = engine.draw(sampled, radius, null);
            if (blurred == null) return sampled;
            Bitmap software = blurred.getConfig() == Bitmap.Config.HARDWARE
                    ? blurred.copy(Bitmap.Config.ARGB_8888, false)
                    : blurred.copy(Bitmap.Config.ARGB_8888, false);
            if (software == null) return sampled;
            if (!sampled.isRecycled()) sampled.recycle();
            return software;
        } catch (Throwable ignored) {
            return sampled;
        } finally {
            if (engine != null) engine.release();
        }
    }
}
