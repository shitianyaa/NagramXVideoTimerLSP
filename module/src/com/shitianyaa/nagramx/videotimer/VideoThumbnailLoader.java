package com.shitianyaa.nagramx.videotimer;

import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.reflect.Method;

/** Keeps a small preview separate from the full thumbnail requested by the host receiver. */
final class VideoThumbnailLoader {
    private final HostProfile host;
    private final HostBridge bridge;
    private final HostBridge.Logger logger;
    private final Class<?> locationClass;

    VideoThumbnailLoader(HostProfile host, HostBridge.Logger logger) {
        this.host = host;
        this.bridge = host.bridge;
        this.logger = logger;
        locationClass = bridge.loadClass("org.telegram.messenger.ImageLocation");
    }

    boolean bind(View thumbnail, Object message, boolean cover, Drawable fallback) {
        return bindAtSize(thumbnail, message, cover, fallback, sourceSide(thumbnail, cover));
    }

    boolean bindAtSize(View thumbnail, Object message, boolean cover, Drawable fallback, int side) {
        // Reset the previous request before reusing a row or the main cover.
        bridge.invokeNamed(thumbnail, "setImageDrawable", fallback);
        Source source = resolve(message, side);
        if (source.image == null && source.preview == null) {
            logger.log("视频封面无可用缩略图：message=" + host.messageIdOf(message) + ", cover=" + cover, null);
            return false;
        }
        if (source.image == null) {
            logger.log("视频封面仅有低清预览：message=" + host.messageIdOf(message) + ", cover=" + cover, null);
        }
        String filter = cover ? "640_360" : "96_64";
        if (requestWithPreview(thumbnail, source, filter, fallback, message)) return true;

        Object single = source.image != null ? source.image : source.preview;
        Method simple = bridge.findMethod(thumbnail.getClass(), "setImage", 5, candidate -> {
            Class<?>[] types = candidate.getParameterTypes();
            return candidate.getReturnType() == void.class && accepts(types[0], single)
                    && types[1] == String.class && types[2] == Drawable.class
                    && types[3] == int.class && accepts(types[4], message);
        });
        boolean requested = bridge.invokeVoid(thumbnail, simple, single, filter, fallback, 0, message);
        if (!requested) {
            logger.log("视频封面绑定失败：message=" + host.messageIdOf(message) + ", cover=" + cover
                    + ", simple=" + (simple != null), null);
        }
        return requested;
    }

    static int sourceSide(View thumbnail, boolean cover) {
        float density = thumbnail.getResources().getDisplayMetrics().density;
        return sourceSide(thumbnail.getWidth(), thumbnail.getHeight(), density, cover);
    }

    static int sourceSide(int width, int height, float density, boolean cover) {
        int measured = Math.max(width, height);
        if (measured > 0) return measured;
        return Math.max(1, Math.round((cover ? 640 : 96) * density));
    }

    private boolean requestWithPreview(View thumbnail, Source source, String filter,
                                       Drawable fallback, Object message) {
        for (int arity : new int[]{9, 8}) {
            for (Method method : bridge.findMethods(thumbnail.getClass(), "setImage", arity, candidate -> {
                Class<?>[] types = candidate.getParameterTypes();
                if (candidate.getReturnType() != void.class || !accepts(types[0], source.image)
                        || types[1] != String.class || !accepts(types[2], source.preview)
                        || types[3] != String.class || types[4] != Drawable.class
                        || !accepts(types[arity - 1], message)) return false;
                if (arity == 8) return types[5] == String.class
                        && (types[6] == int.class || types[6] == long.class);
                return types[7] == int.class && (types[5] == Bitmap.class && types[6] == String.class
                        || types[5] == String.class && types[6] == long.class);
            })) {
                Object[] args;
                if (arity == 8) {
                    args = new Object[]{source.image, filter, source.preview, filter + "_b", fallback, null, 0, message};
                } else if (method.getParameterTypes()[5] == Bitmap.class) {
                    args = new Object[]{source.image, filter, source.preview, filter + "_b", fallback, null, null, 0, message};
                } else {
                    args = new Object[]{source.image, filter, source.preview, filter + "_b", fallback, null, 0L, 0, message};
                }
                if (bridge.invokeVoid(thumbnail, method, args)) return true;
            }
        }
        return false;
    }

    Source resolve(Object message, int side) {
        Object photo = bridge.invokeNamed(message, "getVideoCover");
        if (photo != null) {
            Source cover = fromSizes(bridge.getField(photo, "sizes"), photo, false, side);
            if (cover.image != null || cover.preview != null) return cover;
        }
        Object image = bridge.getField(message, "mediaThumb");
        Object preview = bridge.getField(message, "mediaSmallThumb");
        Object document = bridge.invoke(message, host.message.getDocument);
        Object sizes = bridge.getField(document, "thumbs");
        Source source = fromSizes(sizes, document, true, side);
        // A prepared 320px list thumbnail must not cap the resolution of the large cover.
        if (image != null && !isInline(bridge.getField(image, "photoSize"))
                && (source.image == null || preparedSide(image, sizes) >= Math.min(side, source.imageSide))) {
            return new Source(image, image == preview ? null : preview);
        }
        if (source.preview == null) {
            source = new Source(source.image, preview != null ? preview : image, source.imageSide);
        }
        return source;
    }

    private int preparedSide(Object image, Object sizes) {
        Object photoSize = bridge.getField(image, "photoSize");
        if (photoSize != null) return pixelSide(photoSize);
        Object type = bridge.getField(image, "thumbSize");
        if (type instanceof String && sizes instanceof Iterable<?>) {
            for (Object size : (Iterable<?>) sizes) {
                if (type.equals(bridge.getField(size, "type"))) return pixelSide(size);
            }
        }
        return 0;
    }

    private Source fromSizes(Object sizes, Object owner, boolean document, int side) {
        Object quality = chooseQuality(sizes, side);
        Object small = bridge.invokeStaticAdaptive(host.fileLoaderClass,
                "getClosestPhotoSizeWithSize", sizes, 50);
        Object image = location(quality, owner, document);
        Object preview = small == quality ? null : location(small, owner, document);
        return new Source(image, preview, pixelSide(quality));
    }

    private Object chooseQuality(Object sizes, int target) {
        if (!(sizes instanceof Iterable<?>)) return null;
        Object best = null;
        int bestSide = 0;
        for (Object size : (Iterable<?>) sizes) {
            if (size == null || isInline(size)) continue;
            int side = pixelSide(size);
            if (side <= 0) continue;
            // Prefer the smallest image large enough, otherwise the largest available image.
            if (best == null || (bestSide < target ? side > bestSide : side >= target && side < bestSide)) {
                best = size;
                bestSide = side;
            }
        }
        return best;
    }

    private int pixelSide(Object size) {
        Object width = bridge.getField(size, "w");
        Object height = bridge.getField(size, "h");
        return width instanceof Number && height instanceof Number
                ? Math.max(((Number) width).intValue(), ((Number) height).intValue()) : 0;
    }

    private boolean isInline(Object size) {
        if (size == null) return false;
        String name = size.getClass().getSimpleName();
        return "TL_photoStrippedSize".equals(name) || "TL_photoPathSize".equals(name)
                || "TL_photoSizeEmpty".equals(name);
    }

    private Object location(Object size, Object owner, boolean document) {
        if (size == null || owner == null) return null;
        return bridge.invokeStatic(locationClass, document ? "getForDocument" : "getForObject", size, owner);
    }

    private static boolean accepts(Class<?> type, Object value) {
        return value == null ? !type.isPrimitive() : type.isInstance(value);
    }

    static final class Source {
        final Object image;
        final Object preview;
        final int imageSide;

        Source(Object image, Object preview) {
            this(image, preview, 0);
        }

        Source(Object image, Object preview, int imageSide) {
            this.image = image;
            this.preview = preview;
            this.imageSide = imageSide;
        }
    }
}
