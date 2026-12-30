package dev.colorcc;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.HardwareRenderer;
import android.media.Image;
import android.media.ImageReader;
import java.util.ArrayDeque;
import java.util.Iterator;

/** Reusable offscreen backdrop blur renderer with a bounded CPU fallback. */
public final class GpuBlur {
    private static final int MAX_HELD_FRAMES = 2;
    public final int width;
    public final int height;

    private final ArrayDeque<Image> heldFrames = new ArrayDeque<>();
    private final Rect outputBounds;
    private final Paint sourcePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private ImageReader reader;
    private HardwareRenderer renderer;
    private RenderNode root;
    private boolean released;
    private float lastRadius = -1.0f;

    public GpuBlur(int width, int height) {
        if (width < 1 || height < 1) throw new IllegalArgumentException("Blur dimensions must be positive");
        this.width = width;
        this.height = height;
        this.outputBounds = new Rect(0, 0, width, height);
        try {
            openRenderer();
        } catch (Throwable ignored) {
            closeRenderer();
        }
    }

    private void openRenderer() {
        ImageReader imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3, 768L);
        this.reader = imageReader;
        HardwareRenderer hardwareRenderer = new HardwareRenderer();
        this.renderer = hardwareRenderer;
        RenderNode renderNode = new RenderNode("ColorGlass backdrop blur");
        this.root = renderNode;
        renderNode.setPosition(0, 0, width, height);
        hardwareRenderer.setContentRoot(renderNode);
        hardwareRenderer.setSurface(imageReader.getSurface());
    }

    public synchronized Bitmap draw(Bitmap source, float radiusPx, ColorFilter colorFilter) {
        if (released) throw new IllegalStateException("Blur renderer has been released");
        if (source == null || source.isRecycled()) return null;
        float radius = Float.isFinite(radiusPx) ? Math.max(0.0f, Math.min(96.0f, radiusPx)) : 0.0f;
        sourcePaint.setColorFilter(colorFilter);

        if (renderer != null && root != null && reader != null) {
            try {
                if (Math.abs(radius - lastRadius) > 0.15f) {
                    lastRadius = radius;
                    if (radius > 0.25f) {
                        RenderEffect blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
                        if (radius > 18.0f) {
                            ColorMatrix cm = new ColorMatrix();
                            cm.setSaturation(1.12f);
                            blur = RenderEffect.createChainEffect(
                                    RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm)),
                                    blur
                            );
                        }
                        root.setRenderEffect(blur);
                    } else {
                        root.setRenderEffect(null);
                    }
                }
                Canvas recording = root.beginRecording();
                recording.drawBitmap(source, null, outputBounds, sourcePaint);
                root.endRecording();
                renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();
                Image image = reader.acquireLatestImage();
                if (image != null) {
                    Bitmap result = Bitmap.wrapHardwareBuffer(image.getHardwareBuffer(), null);
                    if (result != null) {
                        heldFrames.addLast(image);
                        while (heldFrames.size() > MAX_HELD_FRAMES) heldFrames.removeFirst().close();
                        return result;
                    }
                    image.close();
                }
            } catch (Throwable ignored) {
                closeRenderer();
            }
        }
        return blurOnCpu(source, radius, colorFilter);
    }

    private Bitmap blurOnCpu(Bitmap source, float radius, ColorFilter filter) {
        Bitmap input = source;
        if (source.getConfig() == Bitmap.Config.HARDWARE) {
            try {
                input = source.copy(Bitmap.Config.ARGB_8888, false);
            } catch (Throwable ignored) {
                return null;
            }
        }
        if (input == null || input.isRecycled()) return null;
        Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        sourcePaint.setColorFilter(filter);
        canvas.drawBitmap(input, null, outputBounds, sourcePaint);
        sourcePaint.setColorFilter(null);
        if (input != source && !input.isRecycled()) input.recycle();

        int blurRadius = Math.max(1, Math.min(32, Math.round(radius * 0.55f)));
        int count = width * height;
        int[] pixels = new int[count];
        int[] work = new int[count];
        output.getPixels(pixels, 0, width, 0, 0, width, height);
        for (int pass = 0; pass < 2; pass++) {
            boxAxis(pixels, work, width, height, blurRadius, true);
            boxAxis(work, pixels, width, height, blurRadius, false);
        }
        output.setPixels(pixels, 0, width, 0, 0, width, height);
        return output;
    }

    private static void boxAxis(int[] source, int[] target, int width, int height, int radius, boolean horizontal) {
        int lines = horizontal ? height : width;
        int length = horizontal ? width : height;
        int divisor = radius * 2 + 1;
        for (int line = 0; line < lines; line++) {
            int a = 0, r = 0, g = 0, b = 0;
            for (int offset = -radius; offset <= radius; offset++) {
                int pos = Math.max(0, Math.min(length - 1, offset));
                int c = source[horizontal ? line * width + pos : pos * width + line];
                a += c >>> 24; r += (c >>> 16) & 255; g += (c >>> 8) & 255; b += c & 255;
            }
            for (int pos = 0; pos < length; pos++) {
                int index = horizontal ? line * width + pos : pos * width + line;
                target[index] = ((a / divisor) << 24) | ((r / divisor) << 16) | ((g / divisor) << 8) | (b / divisor);
                int remove = Math.max(0, Math.min(length - 1, pos - radius));
                int add = Math.max(0, Math.min(length - 1, pos + radius + 1));
                int old = source[horizontal ? line * width + remove : remove * width + line];
                int next = source[horizontal ? line * width + add : add * width + line];
                a += (next >>> 24) - (old >>> 24);
                r += ((next >>> 16) & 255) - ((old >>> 16) & 255);
                g += ((next >>> 8) & 255) - ((old >>> 8) & 255);
                b += (next & 255) - (old & 255);
            }
        }
    }

    public synchronized void release() {
        if (released) return;
        released = true;
        closeRenderer();
    }

    private void closeRenderer() {
        if (renderer != null) {
            try { renderer.destroy(); } catch (Throwable ignored) { }
            renderer = null;
        }
        Iterator<Image> iterator = heldFrames.iterator();
        while (iterator.hasNext()) {
            try { iterator.next().close(); } catch (Throwable ignored) { }
            iterator.remove();
        }
        if (reader != null) {
            try { reader.close(); } catch (Throwable ignored) { }
            reader = null;
        }
        root = null;
    }
}
