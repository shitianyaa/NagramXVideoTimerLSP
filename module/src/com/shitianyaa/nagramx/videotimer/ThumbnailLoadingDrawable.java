package com.shitianyaa.nagramx.videotimer;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import java.lang.reflect.Method;

/** Drawn by the thumbnail receiver until an image is available. */
final class ThumbnailLoadingDrawable extends Drawable {
    private static final long ROTATION_MS = 900L;
    // The receiver can keep a placeholder after a failed download or decode.
    private static final long MAX_ANIMATION_MS = 5_000L;

    private final View thumbnail;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int sizePx;
    private final float strokePx;
    private final int colorAlpha;
    private final HostProgress nativeProgress;
    private int alpha = 255;
    private long loadingStartedAt = -1;

    ThumbnailLoadingDrawable(View thumbnail, int color, int diameterDp, HostBridge bridge) {
        this.thumbnail = thumbnail;
        float density = thumbnail.getResources().getDisplayMetrics().density;
        sizePx = Math.round(diameterDp * density);
        strokePx = 2f * density;
        colorAlpha = color >>> 24;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(strokePx);
        nativeProgress = new HostProgress(bridge, sizePx / 2, color);
    }

    void setLoading(boolean loading) {
        loadingStartedAt = loading && ValueAnimator.areAnimatorsEnabled() ? SystemClock.elapsedRealtime() : -1;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float radius = (Math.min(sizePx, Math.min(bounds.width(), bounds.height())) - strokePx) / 2f;
        if (radius <= 0f || alpha == 0) return;
        float x = bounds.exactCenterX();
        float y = bounds.exactCenterY();
        int opacity = Math.round(colorAlpha * alpha / 255f);
        paint.setAlpha(Math.round(opacity * 0.45f));
        canvas.drawCircle(x, y, radius, paint);

        if (loadingStartedAt < 0) return;
        long elapsed = SystemClock.elapsedRealtime() - loadingStartedAt;
        if (elapsed >= MAX_ANIMATION_MS || !thumbnail.isAttachedToWindow()
                || thumbnail.getWindowVisibility() != View.VISIBLE || !thumbnail.isShown()) return;
        if (nativeProgress.draw(canvas, x, y, radius / (sizePx / 2))) {
            thumbnail.postInvalidateOnAnimation();
            return;
        }
        paint.setAlpha(opacity);
        float startAngle = (elapsed % ROTATION_MS) * 360f / ROTATION_MS - 90f;
        canvas.drawArc(x - radius, y - radius, x + radius, y + radius, startAngle, 105f, false, paint);
        // The host receiver draws this placeholder without setting a Drawable.Callback.
        thumbnail.postInvalidateOnAnimation();
    }

    @Override public int getIntrinsicWidth() { return sizePx; }
    @Override public int getIntrinsicHeight() { return sizePx; }
    @Override public void setAlpha(int alpha) {
        this.alpha = alpha;
        nativeProgress.setAlpha(alpha / 255f);
    }
    @Override public int getAlpha() { return alpha; }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    /** Optional host renderer. Method lookup happens once, outside the animation loop. */
    static final class HostProgress {
        private final HostBridge bridge;
        private final Method draw;
        private final Method setAlpha;
        private Object progress;

        HostProgress(HostBridge bridge, int radius, int color) {
            this.bridge = bridge;
            Class<?> type = bridge.loadClass("org.telegram.ui.Components.InfiniteProgress");
            draw = bridge.findMethod(type, "draw", 4, method -> {
                Class<?>[] types = method.getParameterTypes();
                return method.getReturnType() == void.class && types[0] == Canvas.class
                        && types[1] == float.class && types[2] == float.class && types[3] == float.class;
            });
            setAlpha = bridge.findMethod(type, "setAlpha", 1,
                    method -> method.getParameterTypes()[0] == float.class);
            Method setColor = bridge.findMethod(type, "setColor", 1,
                    method -> method.getParameterTypes()[0] == int.class);
            if (draw != null && setAlpha != null && setColor != null) {
                progress = bridge.newInstance(type, radius);
                if (progress != null && !bridge.invokeVoid(progress, setColor, color)) progress = null;
            }
        }

        boolean draw(Canvas canvas, float x, float y, float scale) {
            if (progress == null) return false;
            if (bridge.invokeVoid(progress, draw, canvas, x, y, scale)) return true;
            progress = null;
            return false;
        }

        void setAlpha(float alpha) {
            if (progress != null && !bridge.invokeVoid(progress, setAlpha, alpha)) progress = null;
        }
    }
}
