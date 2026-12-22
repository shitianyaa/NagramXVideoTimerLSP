package com.shitianyaa.nagramx.videotimer;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

final class ListenVideoAgent {
    private static final int MENU_ID = 0x4E585656;

    private final HostProfile host;
    private final HostBridge bridge;
    private final MediaControllerAgent media;
    private final VideoBackgroundSession session;
    private final HostStrings strings;
    private final HostTheme theme;
    private final PhotoViewerAgent photo;
    private final PlayerUiAgent playerUi;
    private final HostBridge.Logger logger;
    private final TreeMap<Integer, Object> videos = new TreeMap<>();
    private final Set<Integer> failedVideos = new HashSet<>();
    private List<Object> queueSnapshot = Collections.emptyList();
    private boolean queueDirty = true;
    private List<?> observedHostPlaylist;
    private int observedHostPlaylistSize;
    private final SharedVideoMedia sharedMedia;
    private final Method nativeActive;
    private final Method getSpeed;
    private final Method setSpeed;
    private Object origin;
    private Object closingViewer;
    private long topic;
    private final PageCursor olderMedia = new PageCursor(false);
    private final PageCursor newerMedia = new PageCursor(true);
    private long mediaGeneration;
    private boolean loadingMedia;
    private final List<Consumer<Boolean>> mediaCallbacks = new ArrayList<>();
    private final List<Runnable> queueChangedListeners = new ArrayList<>();
    private ListenVideoPage page;

    ListenVideoAgent(HostProfile host, MediaControllerAgent media, VideoBackgroundSession session,
                     HostTheme theme, HostStrings strings, PhotoViewerAgent photo, PlayerUiAgent playerUi,
                     HostBridge.Logger logger) {
        this.host = host;
        this.bridge = host.bridge;
        this.media = media;
        this.session = session;
        this.theme = theme;
        this.strings = strings;
        this.photo = photo;
        this.playerUi = playerUi;
        this.logger = logger;
        sharedMedia = new SharedVideoMedia(bridge);
        Class<?> controller = host.mediaControllerClass;
        nativeActive = bridge.findMethod(controller, "isVideoBackgroundPlayback", 0);
        getSpeed = bridge.findMethod(controller, "getPlaybackSpeed", 1,
                m -> m.getParameterTypes()[0] == boolean.class && m.getReturnType() == float.class);
        setSpeed = bridge.findMethod(controller, "setPlaybackSpeed", 2, m -> {
            Class<?>[] p = m.getParameterTypes();
            return (p[0] == boolean.class && p[1] == float.class)
                    || (p[0] == float.class && p[1] == boolean.class);
        });
    }

    void checkBindings(StartupChecks checks) {
        checks.record("SharedVideoMedia 分页", sharedMedia.available());
        checks.record("MediaController 播放倍速", canSetSpeed());
        HostListenControls.checkSeekBar(checks, bridge);
    }

    View addMenuItem(Object viewer, Activity activity, Object menu) {
        String label = strings.get(activity, "ListenVideo");
        Object item = bridge.invoke(menu, host.photo.addVideoMenuItem, MENU_ID, 0, label);
        if (!(item instanceof View)) {
            logger.log("PhotoViewer 听视频菜单添加失败", null);
            return null;
        }
        View view = (View) item;
        HostListenControls.applyMenuIcon(bridge, view, label,
                ListenVideoIcons.listen(activity, 0xFFFAFAFA),
                () -> activity.getResources().getIdentifier("msg_media", "drawable", activity.getPackageName()));
        bridge.invokeNamed(view, "setColors", 0xFFFAFAFA, 0xFFFAFAFA);
        bridge.invokeNamed(view, "setSelectorColor", 0x0FFFFFFF);
        view.setOnClickListener(v -> {
            bridge.invokeNamed(menu, "closeSubMenu");
            if (!start(viewer, activity)) photo.toast(activity, strings.get(activity, "ListenVideoFailed"));
        });
        return view;
    }

    private boolean start(Object viewer, Activity activity) {
        Object target = host.messageOf(viewer);
        if (!eligible(target) || host.playerOf(viewer) == null) return false;

        List<Object> shared = photo.videoPlaylistOf(viewer, target);
        if (host.hasCompleteNativeTimerUi()) {
            Object playing = bridge.invoke(host.playerOf(viewer), host.player.isPlaying);
            if (!Boolean.TRUE.equals(bridge.invoke(viewer, host.photo.nativeBackgroundStart, 0, 0))) return false;
            session.markBackgroundActive(true);
            if (Boolean.FALSE.equals(playing)) media.pausePlayback();
        } else {
            if (!photo.preservePlayerOnClose(viewer, shared) || !sameMessage(target, media.playingMessage()) ||
                    host.playerOf(viewer) != null) return false;
        }
        origin = null;
        videoLoadingReset(viewer);
        origin = target;
        videos.clear();
        failedVideos.clear();
        merge(shared);
        videos.put(host.messageIdOf(target), target);
        queueDirty = true;
        List<Object> initialQueue = queue();
        seedMediaCursors();
        if (host.canManagePlaylist()) {
            media.applyPlaylist(media.controller(), initialQueue, target);
        }
        notifyQueueChanged();
        logger.log("听视频初始队列：size=" + initialQueue.size() + ", cursor=" + olderMedia.offset
                + ", target=" + host.messageIdOf(target), null);
        if (open(activity, () -> closeSourceViewer(viewer, target))) return true;
        closeSourceViewer(viewer, target);
        return false;
    }

    private void closeSourceViewer(Object viewer, Object target) {
        if (!sameMessage(target, host.messageOf(viewer))) return;
        closingViewer = viewer;
        try {
            bridge.invoke(viewer, host.photo.closePhoto, false, true);
        } finally {
            closingViewer = null;
        }
    }

    private void videoLoadingReset(Object viewer) {
        mediaGeneration++;
        sharedMedia.clear();
        Object value = bridge.getField(viewer, "topicId");
        topic = value instanceof Number ? ((Number) value).longValue() : 0L;
        olderMedia.reset(0);
        newerMedia.reset(0);
        observedHostPlaylist = null;
        queueDirty = true;
        finishMediaLoad(false);
    }

    void endSession() {
        origin = null;
        videos.clear();
        failedVideos.clear();
        videoLoadingReset(null);
    }

    boolean isClosingViewer(Object viewer) { return closingViewer == viewer; }

    boolean owns(Object message) {
        return origin != null && sameConversation(origin, message) && videos.containsKey(host.messageIdOf(message));
    }

    boolean openFromMiniPlayer(Object view) {
        if (!(view instanceof View) || current() == null ||
                Boolean.TRUE.equals(bridge.getField(view, host.playerUi.isLocationField))) return false;
        Object style = bridge.getField(view, host.playerUi.currentStyleField);
        if (!(style instanceof Number) || ((Number) style).intValue() != host.playerUi.styleAudioPlayer) return false;
        Context context = ((View) view).getContext();
        while (context instanceof ContextWrapper && !(context instanceof Activity)) {
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) break;
            context = base;
        }
        return context instanceof Activity && open((Activity) context, null);
    }

    private boolean open(Activity activity, Runnable closeSource) {
        if (activity.isFinishing() || activity.isDestroyed() || current() == null) return false;
        if (page != null && page.isShowing()) return true;
        try {
            page = new ListenVideoPage(activity, this, host, theme, strings, logger);
            page.show(closeSource);
            return page.isShowing();
        } catch (RuntimeException e) {
            page = null;
            logger.log("打开听视频页面失败", e);
            return false;
        }
    }

    Object current() {
        Object current = media.playingMessage();
        boolean active = nativeActive == null ? session.isBackgroundActive()
                : Boolean.TRUE.equals(bridge.invoke(media.controller(), nativeActive));
        // During an uncached start the controller may report downloading before it owns a player.
        boolean downloading = media.isDownloading();
        return (active || downloading) && origin != null && sameConversation(origin, current)
                && host.isVideoMessage(current) ? current : null;
    }

    void pageClosed(ListenVideoPage closed) {
        if (page == closed) page = null;
    }

    void addQueueChangedListener(Runnable listener) {
        if (listener != null && !queueChangedListeners.contains(listener)) {
            queueChangedListeners.add(listener);
        }
    }

    void removeQueueChangedListener(Runnable listener) {
        queueChangedListeners.remove(listener);
    }

    private void notifyQueueChanged() {
        for (Runnable listener : new ArrayList<>(queueChangedListeners)) {
            try {
                listener.run();
            } catch (Throwable error) {
                logger.log("队列变更监听失败", error);
            }
        }
    }

    private void mergeHostPlaylist() {
        if (origin == null) return;
        Object value = bridge.getField(media.controller(), host.media.playlistField);
        if (!(value instanceof List)) {
            observedHostPlaylist = null;
            return;
        }
        List<?> playlist = (List<?>) value;
        int size = playlist.size();
        if (playlist == observedHostPlaylist && size == observedHostPlaylistSize) return;
        merge(playlist);
        observedHostPlaylist = playlist;
        observedHostPlaylistSize = size;
    }

    void onHostPlaylistChanged() {
        if (origin == null) return;
        observedHostPlaylist = null;
        mergeHostPlaylist();
        if (queueDirty) notifyQueueChanged();
    }

    List<Object> queue() {
        mergeHostPlaylist();
        if (queueDirty) {
            queueSnapshot = Collections.unmodifiableList(new ArrayList<>(videos.descendingMap().values()));
            queueDirty = false;
        }
        return queueSnapshot;
    }

    private void merge(List<?> items) {
        for (Object item : items) {
            if (sameConversation(origin, item) && eligible(item)) {
                int id = host.messageIdOf(item);
                if (id != 0 && videos.putIfAbsent(id, item) == null) queueDirty = true;
            }
        }
    }

    private boolean eligible(Object item) {
        if (!host.isVideoMessage(item)
                || Boolean.TRUE.equals(bridge.invoke(item, host.message.isHiddenSensitive))
                || Boolean.TRUE.equals(bridge.invoke(item, host.message.isSecretMedia))) return false;
        Object owner = bridge.getField(item, host.message.messageOwnerField);
        Object messageMedia = bridge.getField(owner, "media");
        Object ttl = bridge.getField(messageMedia, "ttl_seconds");
        Object messageTtl = bridge.getField(owner, "ttl");
        return (!(ttl instanceof Number) || ((Number) ttl).intValue() <= 0)
                && (!(messageTtl instanceof Number) || ((Number) messageTtl).intValue() <= 0);
    }

    /** The viewer can seed a sparse list, so check both sides of its oldest server message. */
    void seedMediaCursors() {
        Integer oldest = videos.ceilingKey(1);
        int anchor = oldest == null ? 0 : oldest;
        olderMedia.reset(anchor);
        newerMedia.reset(anchor);
    }

    boolean canLoadMore() {
        return origin != null && (!olderMedia.end || !newerMedia.end) && sharedMedia.available();
    }

    boolean isLoadingMedia() { return loadingMedia; }

    void loadMore(Consumer<Boolean> completed) {
        if (!canLoadMore() || current() == null) {
            if (completed != null) completed.accept(false);
            return;
        }
        Object account = bridge.getField(origin, host.message.currentAccountField);
        if (!(account instanceof Number)) {
            if (completed != null) completed.accept(false);
            return;
        }
        if (completed != null) mediaCallbacks.add(completed);
        if (loadingMedia) return;
        loadingMedia = true;
        long generation = mediaGeneration;
        int accountSlot = ((Number) account).intValue();
        long dialog = host.dialogIdOf(origin);
        logger.log("听视频加载更多：older=" + olderMedia.offset + ", newer=" + newerMedia.offset
                + ", queue=" + videos.size(), null);
        if (olderMedia.end) {
            requestPage(generation, accountSlot, dialog, newerMedia, false, this::finishMediaLoad);
            return;
        }
        requestPage(generation, accountSlot, dialog, olderMedia, false, olderLoaded -> {
            if (newerMedia.end) {
                finishMediaLoad(olderLoaded);
                return;
            }
            requestPage(generation, accountSlot, dialog, newerMedia, false,
                    newerLoaded -> finishMediaLoad(olderLoaded && newerLoaded));
        });
    }

    private void requestPage(long generation, int account, long dialog, PageCursor page, boolean retry,
                             Consumer<Boolean> completed) {
        int offset = page.offset;
        int maxId = page.newer ? 0 : offset;
        int minId = page.newer ? offset : 0;
        boolean started = sharedMedia.load(account, dialog, topic, maxId, minId, retry, (items, end) -> {
            if (!ownsMediaLoad(generation)) return;
            if (items == null) {
                completed.accept(false);
                return;
            }
            int cursor = offset;
            // Host pagination is over raw messages, not only videos we may show in the queue.
            for (Object item : items) {
                cursor = page.advance(cursor, host.messageIdOf(item));
            }
            page.offset = cursor;
            page.end = end;
            merge(items);
            logger.log("听视频分页结果：newer=" + page.newer + ", items=" + items.size() + ", end=" + end
                    + ", cursor=" + cursor + ", queue=" + videos.size(), null);
            Object playing = current();
            if (playing != null && host.canManagePlaylist()) media.applyPlaylist(media.controller(), queue(), playing);
            notifyQueueChanged();
            if (!ownsMediaLoad(generation)) return;
            if (end || cursor != offset) {
                completed.accept(true);
            } else if (!retry) {
                // Cached results can overlap or be empty. Try once without the cache lookup.
                requestPage(generation, account, dialog, page, true, completed);
            } else {
                // Leave the cursor and load-more control intact for a later manual retry.
                completed.accept(false);
            }
        });
        if (!started && ownsMediaLoad(generation)) completed.accept(false);
    }

    private static final class PageCursor {
        final boolean newer;
        int offset;
        boolean end;

        PageCursor(boolean newer) {
            this.newer = newer;
            reset(0);
        }

        void reset(int anchor) {
            offset = anchor;
            end = newer && anchor == 0;
        }

        int advance(int cursor, int id) {
            if (id <= 0) return cursor;
            if (newer) return Math.max(cursor, id);
            return cursor == 0 ? id : Math.min(cursor, id);
        }
    }

    private boolean ownsMediaLoad(long generation) {
        return loadingMedia && generation == mediaGeneration;
    }

    private void finishMediaLoad(boolean success) {
        loadingMedia = false;
        List<Consumer<Boolean>> callbacks = new ArrayList<>(mediaCallbacks);
        mediaCallbacks.clear();
        for (Consumer<Boolean> callback : callbacks) callback.accept(success);
    }

    int messageId(Object message) {
        return host.messageIdOf(message);
    }

    boolean sameMessage(Object a, Object b) {
        return a != null && (a == b || (sameConversation(a, b) && host.messageIdOf(a) == host.messageIdOf(b)));
    }

    private boolean sameConversation(Object a, Object b) {
        if (a == null || b == null) return false;
        if (a == b) return true;
        long dialog = host.dialogIdOf(a);
        Object account = bridge.getField(a, host.message.currentAccountField);
        return dialog != 0 && dialog == host.dialogIdOf(b) && account != null &&
                account.equals(bridge.getField(b, host.message.currentAccountField));
    }

    boolean select(Object target) {
        Object current = current();
        if (!sameConversation(current, target) || !eligible(target)) return false;
        if (sameMessage(current, target)) return true;
        long position = media.positionMs();
        boolean paused = media.isPaused();
        boolean accepted = media.play(target);
        if (accepted && sameMessage(target, current()) && media.hasSession()) {
            failedVideos.remove(host.messageIdOf(target));
            notifyQueueChanged();
            return true;
        }

        failedVideos.add(host.messageIdOf(target));
        Object playing = media.playingMessage();
        logger.log("听视频切换未建立播放会话：target=" + host.messageIdOf(target)
                + ", playing=" + host.messageIdOf(playing) + ", accepted=" + accepted, null);
        if (origin != null && session.isActive() && sameMessage(playing, current) && media.hasSession()) {
            session.markBackgroundActive(true);
        } else if (origin != null && session.isActive() && (playing == null || sameMessage(playing, target))) {
            media.seedProgress(current, position);
            if (media.play(current) && sameMessage(current, current())) {
                if (paused) media.pausePlayback();
            } else {
                logger.log("听视频恢复原视频失败：message=" + host.messageIdOf(current), null);
            }
        }
        notifyQueueChanged();
        return false;
    }

    boolean canSkip(boolean next) {
        return adjacent(current(), next) != null;
    }

    Object adjacent(Object current, boolean next) {
        if (current == null) return null;
        int id = host.messageIdOf(current);
        Map.Entry<Integer, Object> entry = next ? videos.higherEntry(id) : videos.lowerEntry(id);
        while (entry != null && failedVideos.contains(entry.getKey())) {
            int failed = entry.getKey();
            entry = next ? videos.higherEntry(failed) : videos.lowerEntry(failed);
        }
        return entry == null ? null : entry.getValue();
    }

    boolean skip(boolean next) {
        Object target = adjacent(current(), next);
        return target != null && select(target);
    }

    boolean paused() {
        return media.isPaused();
    }

    boolean isDownloading() {
        return media.isDownloading();
    }

    void toggle() {
        Object current = current();
        if (current == null || isDownloading()) return;
        if (paused()) media.play(current);
        else media.pausePlayback();
    }

    long position() { return media.positionMs(); }
    long duration() { return media.durationMs(); }

    Object seekPlayer() { return media.activePlayer(); }

    boolean canReadSeek(Object message, Object expectedPlayer, long expectedDuration) {
        return sameMessage(message, current()) && !isDownloading()
                && media.hasSeekTimeline(expectedPlayer, expectedDuration);
    }

    long readSeekHead(Object expectedPlayer) { return media.readSeekPlaybackHead(expectedPlayer); }

    boolean isSeekPlayerReady(Object expectedPlayer) {
        return expectedPlayer != null && seekPlayer() == expectedPlayer
                && host.playbackStateOf(expectedPlayer) == MediaControllerAgent.EXO_STATE_READY;
    }

    boolean seekPlaybackHead(Object message, Object expectedPlayer, long duration, long targetMs) {
        return canReadSeek(message, expectedPlayer, duration)
                && media.seekPlaybackHead(expectedPlayer, duration, targetMs);
    }

    boolean seek(Object message, float fraction) {
        return sameMessage(message, current()) && !isDownloading() && media.seek(message, fraction);
    }

    boolean canSetSpeed() { return getSpeed != null && setSpeed != null; }

    float speed() {
        Object value = bridge.invoke(media.controller(), getSpeed, false);
        return value instanceof Number ? ((Number) value).floatValue() : 1f;
    }

    void setSpeed(float speed) {
        if (current() == null || setSpeed == null) return;
        if (setSpeed.getParameterTypes()[0] == float.class) {
            bridge.invoke(media.controller(), setSpeed, speed, false);
        } else {
            bridge.invoke(media.controller(), setSpeed, false, speed);
        }
    }

    String timerStatus(Context context) {
        if (!host.hasCompleteNativeTimerUi()) {
            if (session.getMode() == VideoBackgroundSession.MODE_AFTER_CURRENT) {
                return strings.get(context, "ListenVideoTimerAfterCurrent");
            }
            return session.getFormattedRemainingTime();
        }
        Object controller = media.controller();
        Object mode = bridge.invokeNamed(controller, "getVideoSleepTimerMode");
        if (Integer.valueOf(host.media.timerAfterCurrentMode).equals(mode)) {
            return strings.get(context, "ListenVideoTimerAfterCurrent");
        }
        if (!Integer.valueOf(host.media.timerDurationMode).equals(mode)) return "";
        Object remaining = bridge.invokeNamed(controller, "getVideoSleepTimerRemainingMs");
        if (!(remaining instanceof Number)) return "";
        return ListenVideoPage.time(Math.max(0L, ((Number) remaining).longValue() + 999L));
    }

    void openTimer(Activity activity) {
        Object current = current();
        if (current == null) return;
        Object controller = media.controller();
        boolean nativeTimer = host.hasCompleteNativeTimerUi();
        TimerState state = session.snapshot();
        if (nativeTimer) {
            Object mode = bridge.invokeNamed(controller, "getVideoSleepTimerMode");
            Object ms = bridge.invokeNamed(controller, "getVideoSleepTimerRemainingMs");
            int currentMode = mode instanceof Number ? ((Number) mode).intValue() : 0;
            int remaining = ms instanceof Number ? (int) ((((Number) ms).longValue() + 59_999L) / 60_000L) : 0;
            state = new TimerState(currentMode != 0, currentMode, remaining, remaining);
        }
        new VideoSleepTimerSheet(host, theme, strings, logger).show(activity, state, (mode, minutes) -> {
            Object playing = current();
            if (playing == null) return;
            if (nativeTimer) {
                bridge.invokeNamed(controller, "setVideoSleepTimerInternal", mode, minutes * 60_000L, playing);
            } else {
                session.arm(mode, minutes, host.messageIdOf(playing));
            }
        }, () -> {
            if (nativeTimer) bridge.invokeNamed(controller, "clearVideoSleepTimer");
            else session.disarm();
        });
    }

    void watch(Object expected, Consumer<Boolean> onFinished) {
        if (!sameMessage(expected, current()) || !playerUi.openInFullscreen(expected, onFinished)) {
            onFinished.accept(false);
        }
    }
}
