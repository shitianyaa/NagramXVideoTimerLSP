package com.shitianyaa.nagramx.videotimer;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * MediaController 侧操作与 Hook。
 */
final class MediaControllerAgent {

    public static final int EXO_STATE_READY = 3;
    public static final int EXO_STATE_ENDED = 4;
    public static final long TIME_UNSET = Long.MIN_VALUE + 1;

    public interface PlayerTransfer {
        boolean transfer(Object videoPlayer, Object message);
    }

    private final HostProfile host;
    private final VideoBackgroundSession session;
    private final HostBridge.Logger logger;
    private final HostBridge bridge;
    private final MediaControllerMembers media;
    private final VideoPlayerMembers player;

    MediaControllerAgent(HostProfile host, VideoBackgroundSession session, HostBridge.Logger logger) {
        this.host = host;
        this.session = session;
        this.logger = logger != null ? logger : (msg, t) -> {};
        this.bridge = host.bridge;
        this.media = host.media;
        this.player = host.player;
    }

    Object controller() {
        return host.mediaController();
    }

    Object playingMessage() {
        Object controller = controller();
        return media.getPlayingMessageObject == null ? bridge.getField(controller, media.playingMessageField)
                : bridge.invoke(controller, media.getPlayingMessageObject);
    }

    Object activePlayer() {
        return bridge.getField(controller(), media.videoPlayerField);
    }

    boolean hasSession() {
        return playingMessage() != null && (activePlayer() != null || isDownloading());
    }

    boolean isDownloading() {
        return Boolean.TRUE.equals(bridge.getField(controller(), media.downloadingCurrentMessageField));
    }

    boolean isPaused() {
        Object val = bridge.getField(controller(), media.isPausedField);
        return (val instanceof Boolean) ? (Boolean) val : true;
    }

    boolean isActuallyPlaying() {
        if (isPaused()) return false;
        Object current = activePlayer();
        if (current == null) return false;
        Object playing = bridge.invoke(current, player.isPlaying);
        if (!Boolean.TRUE.equals(playing)) return false;
        int state = host.playbackStateOf(current);
        return state < 0 || state == EXO_STATE_READY;
    }

    boolean hasReachedEnd() {
        Object current = activePlayer();
        if (current == null) return false;
        return host.playbackStateOf(current) == EXO_STATE_ENDED;
    }

    long durationMs() {
        long duration = playerDurationMs(activePlayer());
        if (duration > 0L) {
            return duration;
        }
        Object message = playingMessage();
        if (message == null) return 0L;
        Object seconds = bridge.invoke(message, host.message.getDuration);
        if (seconds instanceof Number) {
            return (long) (((Number) seconds).doubleValue() * 1000.0);
        }
        return 0L;
    }

    private long playerDurationMs(Object videoPlayer) {
        Object duration = videoPlayer == null ? null : bridge.invoke(videoPlayer, player.getDuration);
        return duration instanceof Number ? Math.max(0L, ((Number) duration).longValue()) : 0L;
    }

    long positionMs() {
        Object current = activePlayer();
        if (current == null) return 0L;
        Object pos = bridge.invoke(current, player.getCurrentPosition);
        if (pos instanceof Number) {
            long p = ((Number) pos).longValue();
            return (p < 0L || p == TIME_UNSET) ? 0L : p;
        }
        return 0L;
    }

    boolean pausePlayback() {
        Object c = controller();
        if (c == null || media.pauseMessage == null) return false;
        Object message = playingMessage();
        if (message == null) return false;
        Object[] args = media.pauseMessage.getParameterCount() == 2
                ? new Object[]{message, true} : new Object[]{message};
        return media.pauseMessage.getReturnType() == void.class
                ? bridge.invokeVoid(c, media.pauseMessage, args)
                : Boolean.TRUE.equals(bridge.invoke(c, media.pauseMessage, args));
    }

    void pauseForTimer(String source, Object target) {
        boolean accepted = pausePlayback();
        Object paused = bridge.getField(controller(), media.isPausedField);
        Object playing = target == null ? null : bridge.invoke(target, player.isPlaying);
        logger.log(source + "定时到期：暂停请求成功=" + accepted + "，宿主暂停=" + paused
                + "，播放器播放中=" + playing, null);
    }

    boolean play(Object message) {
        Object controller = controller();
        if (controller == null || media.playMessage == null) {
            logger.log("视频播放请求不可用：message=" + host.messageIdOf(message)
                    + ", controller=" + (controller != null) + ", method=" + (media.playMessage != null), null);
            return false;
        }
        Object res = media.playMessage.getParameterCount() == 1
                ? bridge.invoke(controller, media.playMessage, message)
                : bridge.invoke(controller, media.playMessage, message, false);
        boolean accepted = Boolean.TRUE.equals(res);
        if (!accepted) {
            logger.log("视频播放请求未建立会话：message=" + host.messageIdOf(message)
                    + ", downloading=" + isDownloading() + ", activePlayer=" + (activePlayer() != null), null);
        }
        return accepted;
    }

    boolean seek(Object message, float fraction) {
        Object controller = controller();
        Method seek = media.seekToProgress;
        if (controller == null || seek == null || message == null
                || playerDurationMs(bridge.getField(controller, media.videoPlayerField)) <= 0L) {
            return false;
        }
        if (seek.getReturnType() == void.class) {
            return bridge.invokeVoid(controller, seek, message, fraction);
        }
        return Boolean.TRUE.equals(bridge.invoke(controller, seek, message, fraction));
    }

    boolean hasSeekTimeline(Object expectedPlayer, long expectedDuration) {
        if (expectedPlayer == null || activePlayer() != expectedPlayer || expectedDuration <= 0L) return false;
        long duration = playerDurationMs(expectedPlayer);
        return duration > 0L && Math.abs(duration - expectedDuration) <= 1_000L;
    }

    long readSeekPlaybackHead(Object expectedPlayer) {
        if (expectedPlayer == null || activePlayer() != expectedPlayer) return TIME_UNSET;
        Object position = bridge.invoke(expectedPlayer, player.getCurrentPosition);
        return position instanceof Number ? ((Number) position).longValue() : TIME_UNSET;
    }

    boolean seekPlaybackHead(Object expectedPlayer, long expectedDuration, long targetMs) {
        Method direct = player.seekTo;
        if (direct == null || !hasSeekTimeline(expectedPlayer, expectedDuration)
                || host.playbackStateOf(expectedPlayer) != EXO_STATE_READY
                || targetMs < 0L || targetMs > playerDurationMs(expectedPlayer)) return false;
        if (direct.getReturnType() == void.class) {
            return bridge.invokeVoid(expectedPlayer, direct, targetMs);
        }
        return direct.getReturnType() == boolean.class
                && Boolean.TRUE.equals(bridge.invoke(expectedPlayer, direct, targetMs));
    }

    boolean startBackgroundPlayback(
            Object videoPlayer,
            Object message,
            List<Object> playlist,
            long positionMs,
            PlayerTransfer transfer
    ) {
        Object c = controller();
        if (c == null || videoPlayer == null || message == null || transfer == null) return false;
        Object originalDelegate = host.getVideoPlayerDelegate(videoPlayer);
        Object originalTexture = bridge.getField(videoPlayer, player.textureViewField);
        Object originalSurface = bridge.getField(videoPlayer, player.surfaceViewField);
        Object existingVideo = bridge.getField(c, media.videoPlayerField);
        Object existingAudio = bridge.getField(c, media.audioPlayerField);
        boolean wasActive = session.isActive();
        boolean wasBackgroundActive = session.isBackgroundActive();
        boolean accepted = false;
        try {
            if (!host.setVideoPlayerDelegate(videoPlayer, null)) return false;
            if (player.setSurfaceView != null && !bridge.invokeVoid(videoPlayer, player.setSurfaceView, (Object) null)) {
                return false;
            }
            if (player.setTextureView != null && !bridge.invokeVoid(videoPlayer, player.setTextureView, (Object) null)) {
                return false;
            }
            if (existingAudio != null || (existingVideo != null && existingVideo != videoPlayer)) {
                cleanupPlayer(c, false, false);
            }

            session.markBackgroundActive(true);
            if (!transfer.transfer(videoPlayer, message)) {
                logger.log("播放器转交失败，后台播放启动失败", null);
                return false;
            }
            if (bridge.getField(c, media.videoPlayerField) != videoPlayer) {
                logger.log("MediaController 未接受注入的播放器，后台播放启动失败", null);
                return false;
            }
            accepted = true;
            bridge.setField(c, media.currentTextureViewField, null);
            bridge.setField(c, media.currentAspectRatioFrameLayoutField, null);
            bridge.setField(c, media.currentTextureViewContainerField, null);
            bridge.setField(c, media.currentAspectRatioReadyField, false);
            closeRoundVideoOverlay(c);
            seedProgress(message, positionMs);
            bridge.invoke(videoPlayer, player.setStreamType, AudioManager.STREAM_MUSIC);
            bridge.setField(c, media.isPausedField, false);
            applyPlaylist(c, playlist, message);

            startMusicPlayerService();
            return true;
        } finally {
            if (!accepted) {
                host.setVideoPlayerDelegate(videoPlayer, originalDelegate);
                bridge.invoke(videoPlayer, player.setSurfaceView, originalSurface);
                bridge.invoke(videoPlayer, player.setTextureView, originalTexture);
                boolean retainedBackground = wasBackgroundActive
                        && bridge.getField(c, media.videoPlayerField) == existingVideo;
                session.setPlaybackState(wasActive, retainedBackground);
            }
        }
    }

    void stopBackgroundPlayback() {
        Object c = controller();
        if (c == null) return;
        cleanupPlayer(c, true, true);
    }

    private void cleanupPlayer(Object controller, boolean notify, boolean stopService) {
        if (media.cleanupPlayer2 != null) {
            bridge.invoke(controller, media.cleanupPlayer2, notify, stopService);
        } else if (media.cleanupPlayer4 != null) {
            bridge.invoke(controller, media.cleanupPlayer4, notify, stopService, false, false);
        }
    }

    boolean injectVideoPlayer(Object videoPlayer, Object message) {
        return injectVideoPlayer(null, videoPlayer, message);
    }

    boolean injectVideoPlayer(Object viewer, Object videoPlayer, Object message) {
        if (videoPlayer == null || message == null) return false;
        Method viewerInject = viewer != null ? host.photo.injectToMediaController : null;
        if (media.injectVideoPlayer == null && viewerInject == null) {
            return manualInjectVideoPlayer(videoPlayer, message);
        }
        Object controller = controller();
        if (controller == null) return false;

        Object oldPlayer = bridge.getField(controller, media.videoPlayerField);
        Object oldMessage = bridge.getField(controller, media.playingMessageField);
        Object oldTag = bridge.getField(controller, media.playerNumField);
        Object oldReady = bridge.getField(controller, media.playerWasReadyField);
        Object oldPaused = bridge.getField(controller, media.isPausedField);
        boolean invoked = media.injectVideoPlayer != null
                ? bridge.invokeVoid(controller, media.injectVideoPlayer, videoPlayer, message)
                : bridge.invokeVoid(viewer, viewerInject);
        if (invoked && bridge.getField(controller, media.videoPlayerField) == videoPlayer
                && playingMessage() == message) {
            return true;
        }

        restoreControllerPlayer(controller, oldPlayer, oldMessage, oldTag);
        if (oldReady != null) bridge.setField(controller, media.playerWasReadyField, oldReady);
        if (oldPaused != null) bridge.setField(controller, media.isPausedField, oldPaused);
        return false;
    }

    /** R8 内联 MediaController.injectVideoPlayer 时，按原流程手工接管播放器。 */
    boolean manualInjectVideoPlayer(Object videoPlayer, Object message) {
        Object controller = controller();
        if (controller == null || videoPlayer == null || message == null || !host.canManualInjectVideoPlayer()) {
            return false;
        }
        Object oldTag = bridge.getField(controller, media.playerNumField);
        if (!(oldTag instanceof Number)) return false;
        int tag = ((Number) oldTag).intValue() + 1;
        Object delegate = createMcVideoPlayerDelegate(controller, tag, message);
        if (delegate == null) return false;

        Object oldMessage = bridge.getField(controller, media.playingMessageField);
        Object oldPlayer = bridge.getField(controller, media.videoPlayerField);
        Object oldDelegate = host.getVideoPlayerDelegate(videoPlayer);
        boolean bound = false;
        try {
            bound = bridge.setField(controller, media.videoPlayerField, videoPlayer)
                    && bridge.setField(controller, media.playingMessageField, message)
                    && bridge.setField(controller, media.playerNumField, tag)
                    && host.setVideoPlayerDelegate(videoPlayer, delegate);
        } finally {
            if (!bound) {
                restoreControllerPlayer(controller, oldPlayer, oldMessage, oldTag);
                host.setVideoPlayerDelegate(videoPlayer, oldDelegate);
            }
        }
        if (!bound) return false;

        markLoadingVideoForPlayer(message);
        bridge.setField(controller, media.playerWasReadyField, false);
        bridge.invoke(controller, media.clearPlaylist);
        bridge.setField(controller, media.currentAspectRatioReadyField, false);
        if (media.requestAudioFocus != null) {
            bridge.invoke(controller, media.requestAudioFocus, message);
        }
        if (media.updateVolume != null) {
            bridge.invoke(controller, media.updateVolume);
        }
        bridge.setField(controller, media.isPausedField, false);
        startProgressTimer(controller, message);
        postNotification(message, "messagePlayingDidStart", new Object[]{message, oldMessage});
        return true;
    }

    private void restoreControllerPlayer(Object controller, Object videoPlayer, Object message, Object tag) {
        bridge.setField(controller, media.videoPlayerField, videoPlayer);
        bridge.setField(controller, media.playingMessageField, message);
        if (tag != null) bridge.setField(controller, media.playerNumField, tag);
    }

    private void markLoadingVideoForPlayer(Object message) {
        if (host.fileLoaderGetInstance == null || host.setLoadingVideoForPlayer == null) return;
        Object accVal = bridge.getField(message, host.message.currentAccountField);
        int account = (accVal instanceof Number) ? ((Number) accVal).intValue() : host.getSelectedAccount();
        Object fl = bridge.invoke(null, host.fileLoaderGetInstance, account);
        Object document = bridge.invoke(message, host.message.getDocument);
        if (fl != null && document != null) {
            bridge.invoke(fl, host.setLoadingVideoForPlayer, document, true);
        }
    }

    private void startProgressTimer(Object controller, Object message) {
        Method timer = media.startProgressTimer;
        if (timer == null) return;
        if (timer.getParameterCount() == 0) {
            bridge.invoke(controller, timer);
        } else {
            bridge.invoke(controller, timer, message);
        }
    }

    private Object createMcVideoPlayerDelegate(Object controller, int tag, Object message) {
        Class<?> delegateClass = media.mcVideoPlayerDelegateClass;
        if (delegateClass == null) return null;
        try {
            for (Constructor<?> ctor : delegateClass.getDeclaredConstructors()) {
                Class<?>[] p = ctor.getParameterTypes();
                if ((p.length == 5 || (p.length == 6 && !p[5].isPrimitive()))
                        && p[0].isInstance(controller)
                        && p[1] == int.class
                        && p[2].isInstance(message)
                        && p[3] == int[].class
                        && p[4] == boolean.class) {
                    ctor.setAccessible(true);
                    return p.length == 5
                            ? ctor.newInstance(controller, tag, message, null, true)
                            : ctor.newInstance(controller, tag, message, null, true, null);
                }
            }
        } catch (Throwable t) {
            logger.log("构造 MCVideoPlayerDelegate 失败", t);
        }
        return null;
    }

    void seedProgress(Object message, long positionMs) {
        Object durationObj = bridge.invoke(message, host.message.getDuration);
        double durationSeconds = (durationObj instanceof Number) ? ((Number) durationObj).doubleValue() : 0.0;
        long durationMs = (long) (durationSeconds * 1000.0);
        long bounded = positionMs;
        if (positionMs <= 0L) {
            bounded = 0L;
        } else if (durationMs > 0L) {
            bounded = Math.min(positionMs, Math.max(0L, durationMs - 1L));
        }
        int boundedInt = (int) Math.min((long) Integer.MAX_VALUE, bounded);

        bridge.setField(message, host.message.audioProgressMsField, boundedInt);
        float progress = (durationMs > 0L) ? ((float) bounded / durationMs) : 0f;
        bridge.setField(message, host.message.audioProgressField, progress);
        bridge.setField(message, host.message.audioProgressSecField, (int) (bounded / 1000L));
    }

    @SuppressWarnings("unchecked")
    void applyPlaylist(Object controller, List<Object> playlist, Object current) {
        if (!host.canManagePlaylist()) return;

        Object listObj = bridge.getField(controller, media.playlistField);
        if (!(listObj instanceof List)) return;
        List<Object> list = (List<Object>) listObj;

        Object mapObj = bridge.getField(controller, media.playlistMapField);
        if (!(mapObj instanceof Map)) return;
        Map<Integer, Object> map = (Map<Integer, Object>) mapObj;

        list.clear();
        map.clear();
        Object shuffled = bridge.getField(controller, media.shuffledPlaylistField);
        if (shuffled instanceof List) {
            ((List<?>) shuffled).clear();
        }

        List<Object> ordered = new ArrayList<>();
        if (playlist != null) {
            for (Object candidate : playlist) {
                if (host.isVideoMessage(candidate) && !containsRef(ordered, candidate)) {
                    ordered.add(candidate);
                }
            }
        }
        if (!containsRef(ordered, current)) {
            ordered.add(current);
        }

        for (Object item : ordered) {
            list.add(item);
            Object idVal = bridge.invoke(item, host.message.getId);
            if (idVal instanceof Number) {
                map.put(((Number) idVal).intValue(), item);
            }
        }

        bridge.setField(controller, media.forceLoopCurrentPlaylistField, false);
        bridge.invoke(controller, media.sortPlaylist);
        bridge.setField(controller, media.currentPlaylistNumField, indexOfRef(list, current));
        if (isShuffleEnabled()) {
            bridge.invoke(controller, media.buildShuffledPlayList);
        }
    }

    private boolean containsRef(List<Object> list, Object target) {
        for (Object item : list) {
            if (item == target) return true;
        }
        return false;
    }

    private int indexOfRef(List<Object> list, Object target) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == target) return i;
        }
        return 0;
    }

    private boolean isShuffleEnabled() {
        Class<?> sharedConfig = bridge.loadClass("org.telegram.messenger.SharedConfig");
        Object val = bridge.getStaticField(sharedConfig, "shuffleMusic");
        return (val instanceof Boolean) ? (Boolean) val : false;
    }

    boolean skipVideoChronologically(boolean next) {
        if (isShuffleEnabled()) return false;
        Object c = controller();
        Object current = playingMessage();
        Object listObj = bridge.getField(c, media.playlistField);
        if (!(listObj instanceof List) || current == null) return false;
        List<Object> videos = new ArrayList<>();
        for (Object item : (List<?>) listObj) {
            if (host.dialogIdOf(item) == host.dialogIdOf(current) && host.isVideoMessage(item)) videos.add(item);
        }
        // The host's chat history orders messages by ID. Music's default next
        // traverses it backwards; video next follows newer messages instead.
        videos.sort((a, b) -> Integer.compare(host.messageIdOf(a), host.messageIdOf(b)));
        for (int index = 0; index < videos.size(); index++) {
            if (host.messageIdOf(videos.get(index)) != host.messageIdOf(current)) continue;
            if (videos.size() < 2) return true;
            Object target = videos.get((index + (next ? 1 : videos.size() - 1)) % videos.size());
            if (!play(target)) {
                logger.log("通知切换视频失败：message=" + host.messageIdOf(target), null);
            }
            return true;
        }
        return false;
    }

    void closeRoundVideoOverlay(Object controller) {
        if (controller == null) return;
        Object overlay = bridge.getField(controller, media.pipRoundVideoViewField);
        if (overlay != null) {
            boolean closed = media.showRoundPip != null
                    ? bridge.invokeVoid(overlay, media.closeOverlay)
                    : bridge.invokeVoid(overlay, media.closeOverlay, false);
            if (!closed) {
                logger.log("圆窗关闭调用失败，保留引用", null);
                return;
            }
            Object current = bridge.getField(controller, media.pipRoundVideoViewField);
            if (current != null && current != overlay) {
                logger.log("圆窗关闭后已有新实例，保留新窗口状态", null);
                return;
            }
            if (current == overlay && !bridge.setField(controller, media.pipRoundVideoViewField, null)) {
                logger.log("圆窗关闭后清理引用失败", null);
                return;
            }
            logger.log("圆窗关闭调用完成，引用已清理", null);
        }
        bridge.setField(controller, media.pipSwitchingStateField, 0);
    }

    void startMusicPlayerService() {
        Class<?> serviceClass = host.musicPlayerServiceClass;
        if (serviceClass == null) {
            logger.log("无法启动视频通知：缺少 MusicPlayerService", null);
            return;
        }
        Context ctx = host.getAppContext();
        if (!(ctx instanceof Context)) {
            logger.log("无法启动视频通知：应用 Context 不可用", null);
            return;
        }
        try {
            android.content.ComponentName started = ((Context) ctx).startService(new Intent((Context) ctx, serviceClass));
            logger.log("启动视频通知服务：" + (started != null ? started.getClassName() : "系统未返回服务组件"), null);
        } catch (Throwable t) {
            logger.log("启动 MusicPlayerService 失败", t);
        }
    }

    void postPlayStateChanged() {
        Object message = playingMessage();
        if (message == null) return;
        Object idVal = bridge.invoke(message, host.message.getId);
        if (!(idVal instanceof Number)) return;
        int id = ((Number) idVal).intValue();
        postNotification(message, "messagePlayingPlayStateChanged", new Object[]{id});
    }

    private void postNotification(Object message, String eventFieldName, Object[] args) {
        if (message == null) return;
        Object accountVal = bridge.getField(message, host.message.currentAccountField);
        if (!(accountVal instanceof Number)) return;
        int account = ((Number) accountVal).intValue();

        Class<?> nc = bridge.loadClass("org.telegram.messenger.NotificationCenter");
        Object instance = bridge.invokeStatic(nc, "getInstance", account);
        if (instance == null) return;
        Object eventVal = bridge.getStaticField(nc, eventFieldName);
        if (!(eventVal instanceof Number)) return;
        int event = ((Number) eventVal).intValue();

        bridge.invokeNamed(instance, "postNotificationName", event, args);
    }
}
