package com.shitianyaa.nagramx.videotimer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.ColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ListenVideoCoverTest {
    static void run() {
        try {
            verifyThumbnailBindings();
            verifyHostProgress();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("无法初始化封面回归测试", failure);
        }
    }

    private static void verifyThumbnailBindings() throws ReflectiveOperationException {
        Constructor<HookRegressionTest> fixtureConstructor = HookRegressionTest.class.getDeclaredConstructor();
        fixtureConstructor.setAccessible(true);
        Field hostField = HookRegressionTest.class.getDeclaredField("host");
        hostField.setAccessible(true);
        HostProfile host = (HostProfile) hostField.get(fixtureConstructor.newInstance());
        host.bridge.bindClasses(Map.of(
                NagramDexProfile.KEY_BIV, Thumbnail.class.getName(),
                NagramDexProfile.KEY_IMLOC, Location.class.getName()));
        HostBridge.Logger logger = (message, failure) -> {};
        VideoThumbnailLoader loader = new VideoThumbnailLoader(host, logger);

        Marker coverPlaceholder = allocate(Marker.class);
        Marker previous = allocate(Marker.class);
        Marker decodedDarkImage = allocate(Marker.class);
        Thumbnail cover = fakeThumbnail(previous);
        MessageObject target = video(42);
        MessageObject unavailable = new MessageObject(43);
        boolean requested = loader.bindAtSize(cover, target, true, coverPlaceholder, 640);
        TestMain.check("封面换视频时取消旧接收任务，并在新图未到时保留占位图",
                requested && cover.reset && cover.visible == coverPlaceholder
                        && cover.requested.document == target.document && cover.parent == target
                        && "640_360".equals(cover.filter));

        // A valid decode, including an intentionally dark image, replaces the neutral placeholder.
        cover.complete(decodedDarkImage);
        TestMain.check("正常解码的封面不因颜色被替换", cover.visible == decodedDarkImage);

        cover.reset = false;
        requested = loader.bindAtSize(cover, unavailable, true, coverPlaceholder, 640);
        TestMain.check("主封面切到无缩略图的视频时用传入的占位图清除旧封面",
                !requested && cover.reset && cover.visible == coverPlaceholder && cover.requested == null);
        requested = loader.bindAtSize(cover, target, true, coverPlaceholder, 640);
        cover.complete(decodedDarkImage);
        TestMain.check("从缺图视频快速切回时重新显示当前视频的封面",
                requested && cover.visible == decodedDarkImage && cover.parent == target);

        Thumbnail row = fakeThumbnail(previous);
        Marker rowPlaceholder = allocate(Marker.class);
        requested = loader.bindAtSize(row, target, false, rowPlaceholder, 288);
        TestMain.check("列表项请求缩略图时显示行占位图",
                requested && row.reset && row.visible == rowPlaceholder && row.requested.document == target.document
                        && row.parent == target && "96_64".equals(row.filter));
        row.complete(decodedDarkImage);
        TestMain.check("加载完成的列表缩略图替换行占位图", row.visible == decodedDarkImage);

        row.reset = false;
        requested = loader.bindAtSize(row, unavailable, false, rowPlaceholder, 288);
        TestMain.check("列表项复用到无缩略图的视频时清除旧图并保持静止占位",
                !requested && row.reset && row.requested == null && row.visible == rowPlaceholder);

        verifySourceSelection(loader, row, rowPlaceholder, previous, decodedDarkImage);
        verifyNativeOverloads(loader, rowPlaceholder);
        TestMain.check("布局前按屏幕密度计算列表源图目标像素",
                VideoThumbnailLoader.sourceSide(0, 0, 3f, false) == 288);
        TestMain.check("布局完成后按实际显示像素选择源图",
                VideoThumbnailLoader.sourceSide(420, 280, 3f, false) == 420);
    }

    private static void verifyNativeOverloads(VideoThumbnailLoader loader, Drawable placeholder)
            throws ReflectiveOperationException {
        VideoMessage video = new VideoMessage(45);
        video.document.thumbs.addAll(List.of(new TL_photoStrippedSize(), new PhotoSize(320, 213)));
        NativeThumbnail bitmap = allocate(NativeThumbnail.class);
        loader.bindAtSize(bitmap, video, false, placeholder, 288);
        TestMain.check("原生九参 Bitmap 重载同时加载正式图和预览", bitmap.nativeCalled
                && bitmap.requested.photoSize instanceof PhotoSize && bitmap.preview != null);
        CachedThumbnail cached = allocate(CachedThumbnail.class);
        loader.bindAtSize(cached, video, false, placeholder, 288);
        TestMain.check("原生九参缓存重载传入正确的大小和缓存参数", cached.nativeCalled
                && cached.size == 0L && cached.cacheType == 0 && cached.preview != null);
        SimpleThumbnail simple = allocate(SimpleThumbnail.class);
        loader.bindAtSize(simple, video, false, placeholder, 288);
        TestMain.check("只有五参接口时仍优先请求清晰图", simple.requested.photoSize instanceof PhotoSize);
    }

    private static void verifyHostProgress() {
        HostBridge bridge = new HostBridge(ListenVideoCoverTest.class.getClassLoader(), (message, failure) -> {});
        bridge.bindClasses(Map.of("org.telegram.ui.Components.InfiniteProgress", NativeProgress.class.getName()));
        ThumbnailLoadingDrawable.HostProgress renderer = new ThumbnailLoadingDrawable.HostProgress(bridge, 11, 0xff778899);
        renderer.setAlpha(0.5f);
        boolean drawn = renderer.draw(null, 10f, 20f, 0.9f);
        TestMain.check("加载圆环复用宿主绘制器并保留尺寸颜色和透明度", drawn
                && NativeProgress.latest.radius == 11 && NativeProgress.latest.color == 0xff778899
                && NativeProgress.latest.alpha == 0.5f && NativeProgress.latest.x == 10f
                && NativeProgress.latest.y == 20f && NativeProgress.latest.scale == 0.9f);
        bridge.bindClasses(Map.of("org.telegram.ui.Components.InfiniteProgress", String.class.getName()));
        renderer = new ThumbnailLoadingDrawable.HostProgress(bridge, 11, 0xff778899);
        TestMain.check("宿主没有原生圆环接口时保留兼容回退", !renderer.draw(null, 0f, 0f, 1f));
    }

    private static void verifySourceSelection(VideoThumbnailLoader loader, Thumbnail row, Drawable placeholder,
                                              Drawable previewImage, Drawable clearImage) {
        VideoMessage video = new VideoMessage(44);
        Object tiny = new TL_photoStrippedSize();
        PhotoSize small = new PhotoSize(90, 60);
        PhotoSize medium = new PhotoSize(320, 213);
        PhotoSize large = new PhotoSize(1280, 720);
        video.document.thumbs.addAll(List.of(tiny, large, small, medium));
        loader.bindAtSize(row, video, false, placeholder, 288);
        TestMain.check("高密度列表选足够显示的正常缩略图，极小预览走独立通道",
                row.requested.photoSize == medium && row.preview.photoSize == tiny
                        && "96_64_b".equals(row.previewFilter));
        row.completePreview(previewImage);
        TestMain.check("清晰图未到时允许先显示低清预览", row.visible == previewImage);
        row.complete(clearImage);
        TestMain.check("清晰缩略图到达后替换低清预览", row.visible == clearImage);
        loader.bindAtSize(row, video, false, placeholder, 80);
        TestMain.check("低密度列表选择足够的较小缩略图", row.requested.photoSize == small);
        loader.bindAtSize(row, video, true, placeholder, 640);
        TestMain.check("主封面选择更大的正常缩略图", row.requested.photoSize == large);
        loader.bindAtSize(row, video, true, placeholder, 2000);
        TestMain.check("全部源图不足时选最大正常缩略图", row.requested.photoSize == large);

        video.cover = new Photo();
        PhotoSize coverSize = new PhotoSize(640, 360);
        video.cover.sizes.add(coverSize);
        loader.bindAtSize(row, video, false, placeholder, 288);
        TestMain.check("独立视频封面优先于文档缩略图", row.requested.owner == video.cover
                && row.requested.photoSize == coverSize);
        video.mediaThumb = new Location(large, video.document);
        video.mediaSmallThumb = new Location(tiny, video.document);
        loader.bindAtSize(row, video, false, placeholder, 288);
        TestMain.check("独立封面不被宿主缓存的文档预览覆盖", row.requested.owner == video.cover);
        video.cover = null;
        loader.bindAtSize(row, video, false, placeholder, 288);
        TestMain.check("复用宿主已准备好的正式封面与小预览", row.requested == video.mediaThumb
                && row.preview == video.mediaSmallThumb);

        video.mediaThumb = new Location(medium, video.document);
        loader.bindAtSize(row, video, true, placeholder, 640);
        TestMain.check("宿主缓存小列表图时主封面仍升级到足够大的源图", row.requested.photoSize == large);

        video.mediaThumb = video.mediaSmallThumb;
        loader.bindAtSize(row, video, false, placeholder, 288);
        TestMain.check("宿主缓存极小图时仍从文档请求清晰缩略图", row.requested.photoSize == medium);

        video.mediaThumb = null;
        video.mediaSmallThumb = null;
        video.cover = null;
        video.document.thumbs.clear();
        video.document.thumbs.add(tiny);
        loader.bindAtSize(row, video, false, placeholder, 288);
        TestMain.check("只有极小预览时不把它误判为正式缩略图", row.requested == null
                && row.preview.photoSize == tiny);
        row.completePreview(previewImage);
        TestMain.check("缺少正式缩略图仍能显示已有预览", row.visible == previewImage);
    }

    private static MessageObject video(int id) {
        MessageObject target = new MessageObject(id);
        target.document.thumbs.add(new PhotoSize(640, 360));
        return target;
    }

    private static Thumbnail fakeThumbnail(Marker previous) throws ReflectiveOperationException {
        Thumbnail view = allocate(Thumbnail.class);
        view.visible = previous;
        return view;
    }

    // The JVM harness uses the Android SDK stub jar, so constructors are not runnable.
    private static <T> T allocate(Class<T> type) throws ReflectiveOperationException {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafe.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return type.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), type));
    }

    static final class Location {
        final OriginalTl.Document document;
        final Object photoSize;
        final Object owner;

        Location(Object photoSize, Object owner) {
            this.photoSize = photoSize;
            this.owner = owner;
            this.document = owner instanceof OriginalTl.Document ? (OriginalTl.Document) owner : null;
        }

        static Location getForDocument(Object thumb, OriginalTl.Document document) {
            return thumb == null ? null : new Location(thumb, document);
        }

        static Location getForObject(Object thumb, Object owner) {
            return thumb == null ? null : new Location(thumb, owner);
        }
    }

    static final class PhotoSize {
        final int w;
        final int h;

        PhotoSize(int w, int h) { this.w = w; this.h = h; }
    }

    static final class Photo {
        final ArrayList<Object> sizes = new ArrayList<>();
    }

    static final class VideoMessage extends MessageObject {
        Location mediaThumb;
        Location mediaSmallThumb;
        Photo cover;

        VideoMessage(int id) { super(id); }
        Photo getVideoCover() { return cover; }
    }

    private static final class Marker extends Drawable {
        @Override public void draw(Canvas canvas) {}
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static class Thumbnail extends View {
        Drawable visible;
        Location requested;
        Location preview;
        Object parent;
        String filter;
        String previewFilter;
        boolean reset;

        Thumbnail(Context context) { super(context); }


        public void setImageDrawable(Drawable drawable) {
            reset = true;
            requested = null;
            preview = null;
            visible = drawable;
        }

        public void setImage(Location location, String filter, Location thumbnail, String thumbFilter,
                             Drawable fallback, String extension, int size, Object message) {
            requested = location;
            preview = thumbnail;
            previewFilter = thumbFilter;
            parent = message;
            this.filter = filter;
            if (fallback != null) visible = fallback;
        }

        void complete(Drawable result) {
            if (requested != null) visible = result;
        }

        void completePreview(Drawable result) {
            if (preview != null) visible = result;
        }
    }

    static final class NativeThumbnail extends Thumbnail {
        boolean nativeCalled;

        NativeThumbnail(Context context) { super(context); }

        public void setImage(Location image, String filter, Location preview, String previewFilter,
                             Drawable placeholder, Bitmap bitmap, String extension, int size, Object message) {
            nativeCalled = true;
            super.setImage(image, filter, preview, previewFilter, placeholder, extension, size, message);
        }
    }

    static final class CachedThumbnail extends Thumbnail {
        boolean nativeCalled;
        long size;
        int cacheType;

        CachedThumbnail(Context context) { super(context); }

        public void setImage(Location image, String filter, Location preview, String previewFilter,
                             Drawable placeholder, String extension, long size, int cacheType, Object message) {
            nativeCalled = true;
            this.size = size;
            this.cacheType = cacheType;
            super.setImage(image, filter, preview, previewFilter, placeholder, extension, 0, message);
        }
    }

    static final class SimpleThumbnail extends View {
        Location requested;

        SimpleThumbnail(Context context) { super(context); }
        public void setImageDrawable(Drawable drawable) { requested = null; }
        public void setImage(Location image, String filter, Drawable placeholder, int size, Object message) {
            requested = image;
        }
    }

    static final class NativeProgress {
        static NativeProgress latest;
        final int radius;
        int color;
        float alpha, x, y, scale;

        NativeProgress(int radius) { this.radius = radius; latest = this; }
        public void setColor(int color) { this.color = color; }
        public void setAlpha(float alpha) { this.alpha = alpha; }
        public void draw(Canvas canvas, float x, float y, float scale) {
            this.x = x;
            this.y = y;
            this.scale = scale;
        }
    }
}
