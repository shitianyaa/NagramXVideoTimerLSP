package com.shitianyaa.nagramx.videotimer;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 顶部迷你播放器与播放列表弹层。
 */
final class PlayerUiAgent {

    private static final long REOPEN_DELAY_MS = 200L;
    private static final int FULLSCREEN_HANDOFF_CHECKS = 10;
    private static final long HANDOFF_DURATION_TOLERANCE_MS = 500L;
    private static final long HANDOFF_POSITION_TOLERANCE_MS = 500L;

    private enum HandoffResult { ADOPTED, FAILED, CANCELLED }

    private final HostProfile host;
    private final VideoBackgroundSession session;
    private final HostStrings strings;
    private final HostBridge.Logger logger;
    private final HostBridge bridge;
    private final PlayerUiMembers ui;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Class<?> androidUtilitiesClass;

    private final Map<Object, Boolean> contextViews = Collections.synchronizedMap(new WeakHashMap<>());
    private int lastCountdownSecond = -1;
    private int lastCountdownMode = -1;
    private Object lastSubtitleMessage = null;

    private Object lastProbedMessage = null;
    private boolean lastProbedIsVideo = false;
    private List<Object> fullscreenPlaylist = Collections.emptyList();
    private boolean openingFullscreen;
    private Object closingFailedViewer;

    PlayerUiAgent(
            HostProfile host,
            VideoBackgroundSession session,
            HostStrings strings,
            HostBridge.Logger logger
    ) {
        this.host = host;
        this.session = session;
        this.strings = strings;
        this.logger = logger != null ? logger : (msg, t) -> {};
        this.bridge = host.bridge;
        this.ui = host.playerUi;
        this.androidUtilitiesClass = bridge.loadClass("org.telegram.messenger.AndroidUtilities");
    }

    private Object backgroundVideo() {
        if (!session.isBackgroundActive() && !session.isArmed()) return null;
        Object controller = host.mediaController();
        if (controller == null) return null;
        Object playing = host.media.getPlayingMessageObject == null
                ? bridge.getField(controller, host.media.playingMessageField)
                : bridge.invoke(controller, host.media.getPlayingMessageObject);
        if (playing == null) return null;
        return host.isVideoMessage(playing) ? playing : null;
    }

    private <T> T asMusicHidingVideo(MessageIdentityMask.Action<T> body) {
        Object current = backgroundVideo();
        return MessageIdentityMask.around(MessageIdentityMask.Spec.asMusicHidingVideo(current, null), body);
    }

    @SuppressWarnings("unchecked")
    private <T> T asMusicForPlaylist(MessageIdentityMask.Action<T> body) {
        Object current = backgroundVideo();
        if (current == null) {
            try {
                return body.run();
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        }
        Object playlistObj = host.media.getPlaylist != null
                ? bridge.invoke(host.mediaController(), host.media.getPlaylist)
                : bridge.getField(host.mediaController(), host.media.playlistField);
        List<Object> targets = new ArrayList<>();
        targets.add(current);
        if (playlistObj instanceof List) {
            for (Object item : (List<?>) playlistObj) {
                if (item != null && item != current && host.isVideoMessage(item)) {
                    targets.add(item);
                }
            }
        }
        return MessageIdentityMask.around(
                MessageIdentityMask.Spec.asMusic(targets.toArray()),
                body
        );
    }

    <T> T wrapContextView(MessageIdentityMask.Action<T> body) {
        return asMusicHidingVideo(body);
    }

    <T> T wrapPlaybackBarCheck(Object view, MessageIdentityMask.Action<T> body) {
        Object current = Boolean.TRUE.equals(bridge.getField(view, ui.isLocationField)) ? null : backgroundVideo();
        Object owner = bridge.getField(current, host.message.messageOwnerField);
        return MessageIdentityMask.around(MessageIdentityMask.Spec.asMusicHidingVideo(current, owner), body);
    }

    private boolean isAudioContextView(Object view) {
        if (view == null || Boolean.TRUE.equals(bridge.getField(view, ui.isLocationField))) return false;
        Object style = bridge.getField(view, ui.currentStyleField);
        return style instanceof Number && ((Number) style).intValue() == ui.styleAudioPlayer;
    }

    boolean openCurrentVideo(Object view) {
        return isAudioContextView(view) && openInFullscreen(backgroundVideo());
    }

    <T> T withVideoSpeed(Object view, MessageIdentityMask.Action<T> action) throws Throwable {
        if (!Boolean.TRUE.equals(bridge.getField(view, ui.contextViewIsMusicField))
                || !session.isBackgroundActive() || !isAudioContextView(view) || backgroundVideo() == null
                || !bridge.setField(view, ui.contextViewIsMusicField, false)) {
            return action.run();
        }
        // Keep the host's audio style outside speed callbacks.
        try {
            return action.run();
        } finally {
            bridge.setField(view, ui.contextViewIsMusicField, true);
        }
    }

    List<Object> playlistFor(Object current) {
        for (Object item : fullscreenPlaylist) {
            if (sameMessage(item, current)) {
                return new ArrayList<>(fullscreenPlaylist);
            }
        }
        return Collections.singletonList(current);
    }

    <T> T wrapPlaylist(MessageIdentityMask.Action<T> body) {
        return asMusicForPlaylist(body);
    }

    <T> T wrapChatScroll(MessageIdentityMask.Action<T> body) {
        Object current = backgroundVideo();
        return MessageIdentityMask.around(MessageIdentityMask.Spec.hidingVideo(current, null), body);
    }

    void rememberContextView(Object view) {
        if (view == null) return;
        // The same host class also renders live locations; never turn that bar into a player.
        if (Boolean.TRUE.equals(bridge.getField(view, ui.isLocationField))) return;
        synchronized (contextViews) {
            if (!contextViews.containsKey(view)) {
                contextViews.put(view, Boolean.FALSE);
            }
        }
    }

    void refreshCountdown() {
        refreshCountdown(false);
    }

    void refreshCountdown(boolean relayout) {
        if (ui.miniPlayerSetText != null) {
            mainHandler.post(() -> renderCountdown(relayout));
        }
    }

    private void renderCountdown(boolean relayout) {
        Context context = host.getAppContext();
        if (context == null) return;
        Object message = session.isBackgroundActive() ? backgroundVideo() : null;
        String text = null;
        int mode = -1;
        if (message != null) {
            mode = session.getMode();
            if (mode == VideoBackgroundSession.MODE_AFTER_CURRENT) {
                lastCountdownSecond = -1;
                text = strings.get(context, "VideoSleepTimerAfterCurrent");
            } else if (mode == VideoBackgroundSession.MODE_DURATION) {
                int seconds = session.getRemainingSeconds();
                if (seconds == lastCountdownSecond && !relayout) return;
                lastCountdownSecond = seconds;
                text = strings.get(context, "VideoSleepTimer") + " · " + shortDuration(seconds);
            } else {
                lastCountdownSecond = -1;
                text = strings.get(context, "AttachVideo");
            }
        }
        if (text == null) {
            lastCountdownSecond = -1;
        }
        boolean modeOrTrackChanged = mode != lastCountdownMode || message != lastSubtitleMessage;
        lastCountdownMode = mode;
        lastSubtitleMessage = message;

        List<Object> views;
        synchronized (contextViews) {
            views = new ArrayList<>(contextViews.keySet());
        }
        for (Object view : views) {
            applySubtitle(view, message, text, relayout, modeOrTrackChanged);
        }
    }

    private String shortDuration(int seconds) {
        Object val = bridge.invokeStatic(androidUtilitiesClass, "formatShortDuration", seconds);
        if (val instanceof CharSequence) {
            return val.toString();
        }
        int minutes = seconds / 60;
        int remSec = seconds % 60;
        if (minutes >= 60) {
            return String.format("%d:%02d:%02d", minutes / 60, minutes % 60, remSec);
        } else {
            return String.format("%d:%02d", minutes, remSec);
        }
    }

    private void applySubtitle(Object view, Object message, String text, boolean relayout, boolean modeOrTrackChanged) {
        boolean twoLine = text != null;
        boolean wasTwoLine;
        synchronized (contextViews) {
            Boolean b = contextViews.get(view);
            wasTwoLine = b != null && b;
        }
        if (!twoLine && !wasTwoLine) return;
        if (!(view instanceof View) || !isAudioContextView(view)) {
            if (wasTwoLine) {
                contextViews.replace(view, Boolean.FALSE);
            }
            return;
        }

        Object subObj = bridge.getField(view, ui.subtitleTextViewField);
        if (!(subObj instanceof View)) return;
        View subtitle = (View) subObj;

        Object titleObj = bridge.getField(view, ui.titleTextViewField);
        View title = (titleObj instanceof View) ? (View) titleObj : null;

        try {
            Context context = ((View) view).getContext();
            boolean sideMenued = Boolean.TRUE.equals(bridge.getField(view, ui.isSideMenuedField));
            int rightMargin = 36 + (sideMenued ? 64 : 0);
            if (twoLine) {
                boolean layoutChanged = relayout || !wasTwoLine;
                if (layoutChanged) {
                    if (title != null) {
                        frame(context, title, 20, 37, 0, rightMargin);
                    }
                    frame(context, subtitle, 18, 37, 18, rightMargin);
                }
                subtitle.animate().cancel();
                bridge.invoke(subtitle, ui.miniPlayerSetText, text, wasTwoLine && modeOrTrackChanged);
                if (!wasTwoLine || subtitle.getVisibility() != View.VISIBLE) {
                    subtitle.setAlpha(0f);
                    subtitle.setVisibility(View.VISIBLE);
                    subtitle.animate().alpha(1f).setDuration(180L).setInterpolator(HostTheme.easeOutQuint()).start();
                } else {
                    subtitle.setAlpha(1f);
                }
            } else {
                if (title != null) {
                    frame(context, title, 36, 37, 0, rightMargin);
                }
                subtitle.animate().cancel();
                if (subtitle.getVisibility() == View.VISIBLE) {
                    subtitle.animate()
                            .alpha(0f)
                            .setDuration(140L)
                            .setInterpolator(HostTheme.easeOutQuint())
                            .withEndAction(() -> {
                                if (!Boolean.TRUE.equals(contextViews.get(view))) {
                                    subtitle.setVisibility(View.GONE);
                                    subtitle.setAlpha(1f);
                                }
                            })
                            .start();
                } else {
                    subtitle.setVisibility(View.GONE);
                }
            }
            contextViews.replace(view, twoLine);
        } catch (RuntimeException e) {
            logger.log("刷新迷你播放器标题和倒计时失败", e);
        }
    }

    @SuppressLint("RtlHardcoded")
    private void frame(Context context, View view, int height, int left, int top, int right) {
        float density = context.getResources().getDisplayMetrics().density;
        int h = (int) Math.ceil(density * height);
        int l = (int) Math.ceil(density * left);
        int t = (int) Math.ceil(density * top);
        int r = (int) Math.ceil(density * right);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                h,
                Gravity.LEFT | Gravity.TOP
        );
        params.setMargins(l, t, r, 0);
        view.setLayoutParams(params);
    }

    void onSessionEnded() {
        lastCountdownSecond = -1;
        refreshCountdown(true);
    }

    void notifyPlaybackStarted() {
        Runnable task = () -> {
            List<Object> views;
            synchronized (contextViews) {
                views = new ArrayList<>(contextViews.keySet());
            }
            for (Object view : views) {
                bridge.invoke(view, ui.checkPlayer, true);
            }
            refreshCountdown(true);
        };
        mainHandler.post(task);
        mainHandler.postDelayed(task, 250L);
    }

    boolean openInFullscreen(Object cellOrTarget) {
        return openInFullscreen(cellOrTarget, null);
    }

    boolean openInFullscreen(Object cellOrTarget, Consumer<Boolean> onFinished) {
        if (cellOrTarget == null || openingFullscreen) return false;
        Object target = cellOrTarget;
        if (ui.cellGetMessageObject != null && ui.cellGetMessageObject.getDeclaringClass().isInstance(cellOrTarget)) {
            Object fromCell = bridge.invoke(cellOrTarget, ui.cellGetMessageObject);
            if (fromCell != null) target = fromCell;
        }
        if (!session.isBackgroundActive() || !host.isVideoMessage(target)) return false;

        Object controller = host.mediaController();
        if (controller == null) return false;
        Object activityObj = bridge.getStaticField(ui.launchActivityInstanceField);
        if (!(activityObj instanceof Activity)) {
            logger.log("没有可用的 LaunchActivity，无法回到全屏", null);
            return false;
        }
        Activity activity = (Activity) activityObj;

        Object photoViewer = bridge.invoke(null, host.photo.getInstance);
        if (photoViewer == null || host.isPhotoVisible(photoViewer)) return false;
        Method opener = host.photo.openPhotoList;
        Object provider = host.photo.newOpenProvider(bridge, opener);
        if (provider == null) {
            opener = host.photo.openPhoto;
            provider = host.photo.newOpenProvider(bridge, opener);
        }
        if (provider == null || host.photo.setParentActivity == null || host.media.cleanupPlayer4 == null) {
            logger.log("全屏转交所需的宿主接口不完整", null);
            return false;
        }

        Object alert = bridge.getStaticField(ui.alertInstanceField);
        if (onFinished == null && alert != null) {
            bridge.invokeNamed(alert, "dismiss");
        }

        MediaControllerAgent playback = new MediaControllerAgent(host, session, logger);
        Object sourceMessage = playback.playingMessage();
        Object sourcePlayer = playback.activePlayer();
        HandoffMedia expectedSource = captureHandoffMedia(sourceMessage);
        HandoffMedia expectedTarget = captureHandoffMedia(target);
        if (expectedSource == null || expectedTarget == null
                || (onFinished != null && !expectedTarget.matches(sourceMessage))) return false;
        openingFullscreen = true;
        Consumer<Boolean> finish = opened -> {
            openingFullscreen = false;
            if (onFinished != null) {
                onFinished.accept(opened);
            }
        };
        final Object finalTarget = target;
        final Method finalOpener = opener;
        final Object finalProvider = provider;
        Runnable reopen = () -> {
            if (!session.isBackgroundActive() || !expectedSource.matches(playback.playingMessage())
                    || (sourcePlayer != null && playback.activePlayer() != sourcePlayer) || host.isPhotoVisible(photoViewer)
                    || !bridge.invokeVoid(photoViewer, host.photo.setParentActivity, activity, null, null)) {
                finish.accept(false);
                return;
            }
            Object playlistObj = bridge.getField(controller, host.media.playlistField);
            List<Object> playlist = playlistObj instanceof List
                    ? new ArrayList<>((List<?>) playlistObj) : Collections.singletonList(finalTarget);
            fullscreenPlaylist = playlist;
            if (!expectedTarget.matches(playback.playingMessage())) {
                // PhotoViewer handles loading a different video before the old player is released.
                session.markBackgroundActive(false);
                boolean opened = openPhoto(photoViewer, finalTarget, finalOpener, finalProvider);
                if (opened) {
                    bridge.invoke(controller, host.media.cleanupPlayer4, true, true, false, false);
                    host.resetGoingToShowMessage(controller);
                } else {
                    session.markBackgroundActive(true);
                    logger.log("所选视频打开失败，保留原后台播放器", null);
                }
                finish.accept(opened);
                return;
            }
            Object player = bridge.getField(controller, host.media.videoPlayerField);
            if (player == null) {
                logger.log("所选视频播放器尚未就绪，保留后台播放", null);
                finish.accept(false);
                return;
            }
            boolean paused = playback.isPaused();
            long duration = readPlayerTime(player, host.player.getDuration);
            long position = readPlayerTime(player, host.player.getCurrentPosition);
            if (position < 0L || duration <= 0L || position > duration) {
                finish.accept(false);
                return;
            }
            float speed = host.playbackSpeedOf(player);
            HandoffTimeline timeline = new HandoffTimeline(duration, position, paused, speed);
            // Register before notifying the host; cleanup can synchronously dispatch a stop.
            Runnable stopHandoff = () -> stopHandoffPlayer(photoViewer, player, expectedTarget, duration, playback);
            if (!session.beginFullscreenHandoff(stopHandoff)) {
                finish.accept(false);
                return;
            }
            boolean transferred = bridge.invokeVoid(controller, host.media.cleanupPlayer4, true, true, false, true);
            // Some hosts clear their player reference during transfer, others retain it until adoption.
            boolean retained = playback.activePlayer() == player;
            BooleanSupplier ownsController = () -> session.ownsFullscreenHandoff(stopHandoff)
                    && ownsHandoffController(playback, player, expectedTarget, retained);
            boolean opened = transferred && ownsController.getAsBoolean()
                    && openPhoto(photoViewer, finalTarget, finalOpener, finalProvider);
            if (!session.ownsFullscreenHandoff(stopHandoff)) {
                // A stop inside a native call can run before the host publishes the injection slot.
                stopUnadoptedPlayer(photoViewer, player, playback);
                finish.accept(false);
                return;
            }
            Consumer<HandoffResult> finishHandoff = result -> {
                boolean adopted = result == HandoffResult.ADOPTED && ownsController.getAsBoolean();
                try {
                    if (adopted) {
                        if (bridge.getField(controller, host.media.videoPlayerField) == player) {
                            bridge.setField(controller, host.media.videoPlayerField, null);
                        }
                        session.markBackgroundActive(false);
                        restoreViewerPlayback(photoViewer, player, paused, speed);
                        host.resetGoingToShowMessage(controller);
                    } else if (result == HandoffResult.FAILED && ownsController.getAsBoolean()
                            && (playback.activePlayer() == player
                            || bridge.getField(photoViewer, "injectingVideoPlayer") == player
                            || host.playerOf(photoViewer) == player)) {
                        restoreBackgroundPlayback(photoViewer, player, finalTarget, expectedTarget, playlist,
                                position, duration, paused, speed, playback, ownsController);
                    } else if (session.ownsFullscreenHandoff(stopHandoff)
                            && host.playerOf(photoViewer) != player) {
                        clearPendingPlayer(photoViewer, player);
                    }
                } finally {
                    session.completeFullscreenHandoff(stopHandoff);
                    finish.accept(adopted);
                }
            };
            awaitViewerPlayer(photoViewer, player, expectedTarget, ownsController, timeline, false,
                    opened ? FULLSCREEN_HANDOFF_CHECKS : 0, finishHandoff);
        };
        if (onFinished == null) {
            if (!mainHandler.postDelayed(reopen, REOPEN_DELAY_MS)) {
                openingFullscreen = false;
                return false;
            }
        } else {
            reopen.run();
        }
        return true;
    }

    private boolean sameMessage(Object a, Object b) {
        return a != null && b != null && host.dialogIdOf(a) == host.dialogIdOf(b)
                && host.messageIdOf(a) == host.messageIdOf(b)
                && Objects.equals(bridge.getField(a, host.message.currentAccountField),
                        bridge.getField(b, host.message.currentAccountField));
    }

    private HandoffMedia captureHandoffMedia(Object message) {
        if (message == null) return null;
        long dialog = host.dialogIdOf(message);
        int messageId = host.messageIdOf(message);
        Object account = bridge.getField(message, host.message.currentAccountField);
        Object document = bridge.invoke(message, host.message.getDocument);
        if (dialog == 0L || messageId == 0 || !(account instanceof Number) || document == null) return null;
        return new HandoffMedia(((Number) account).intValue(), dialog, messageId, document, documentId(document));
    }

    private long documentId(Object document) {
        Object id = bridge.getField(document, "id");
        return id instanceof Number ? ((Number) id).longValue() : 0L;
    }

    /** Snapshot values before calling the host: even the same Java wrapper can change its media. */
    private final class HandoffMedia {
        final int account;
        final long dialog;
        final int messageId;
        final Object document;
        final long documentId;

        HandoffMedia(int account, long dialog, int messageId, Object document, long documentId) {
            this.account = account;
            this.dialog = dialog;
            this.messageId = messageId;
            this.document = document;
            this.documentId = documentId;
        }

        boolean matches(Object message) {
            if (message == null || host.messageIdOf(message) != messageId || host.dialogIdOf(message) != dialog) return false;
            Object candidateAccount = bridge.getField(message, host.message.currentAccountField);
            if (!(candidateAccount instanceof Number) || ((Number) candidateAccount).intValue() != account) return false;
            Object candidateDocument = bridge.invoke(message, host.message.getDocument);
            return candidateDocument != null && (documentId != 0L
                    ? documentId(candidateDocument) == documentId : candidateDocument == document);
        }
    }

    private long readPlayerTime(Object player, Method getter) {
        Object value = bridge.invoke(player, getter);
        return value instanceof Number ? ((Number) value).longValue() : -1L;
    }

    private boolean sameTimeline(Object player, long expectedDuration) {
        long duration = readPlayerTime(player, host.player.getDuration);
        return duration > 0L && !hasDifferentTimeline(duration, expectedDuration);
    }

    private static boolean hasDifferentTimeline(long duration, long expectedDuration) {
        return duration > 0L && Math.abs(duration - expectedDuration) > HANDOFF_DURATION_TOLERANCE_MS;
    }

    private boolean ownsHandoffController(MediaControllerAgent playback, Object player, HandoffMedia target, boolean retained) {
        if (!session.isActive() || (session.isBackgroundActive() && playback.hasSession())
                || bridge.getField(playback.controller(), host.media.audioPlayerField) != null) return false;
        Object currentPlayer = playback.activePlayer();
        Object currentMessage = playback.playingMessage();
        return (currentPlayer == player || (!retained && currentPlayer == null))
                && (currentMessage == null || target.matches(currentMessage));
    }

    private static final class HandoffTimeline {
        final long duration;
        final long position;
        private final boolean paused;
        private final float speed;
        private long measuredAt = SystemClock.elapsedRealtime();
        boolean seekIssued;

        HandoffTimeline(long duration, long position, boolean paused, float speed) {
            this.duration = duration;
            this.position = position;
            this.paused = paused;
            this.speed = Float.isFinite(speed) && speed > 0f ? speed : 1f;
        }

        boolean hasExpectedPosition(long actual) {
            if (actual < 0L) return false;
            long elapsed = paused ? 0L : Math.max(0L, SystemClock.elapsedRealtime() - measuredAt);
            long change = actual - position;
            return change >= -HANDOFF_POSITION_TOLERANCE_MS
                    && change <= HANDOFF_POSITION_TOLERANCE_MS + (long) (elapsed * speed);
        }

        void beginCorrection() {
            seekIssued = true;
            measuredAt = SystemClock.elapsedRealtime();
        }
    }

    private void awaitViewerPlayer(Object viewer, Object player, HandoffMedia target, BooleanSupplier ownsController,
                                   HandoffTimeline timeline, boolean wasVisible, int remaining,
                                   Consumer<HandoffResult> finish) {
        boolean visible = host.isPhotoVisible(viewer);
        Object current = host.messageOf(viewer);
        Object viewerPlayer = host.playerOf(viewer);
        if (!ownsController.getAsBoolean() || (wasVisible && !visible)
                || (visible && ((current != null && !target.matches(current))
                        || (viewerPlayer != null && viewerPlayer != player)))) {
            finish.accept(HandoffResult.CANCELLED);
            return;
        }

        boolean adopted = visible && target.matches(current) && viewerPlayer == player;
        if (adopted) {
            long actualDuration = readPlayerTime(player, host.player.getDuration);
            if (hasDifferentTimeline(actualDuration, timeline.duration)) {
                finish.accept(HandoffResult.CANCELLED);
                return;
            }
            if (actualDuration > 0L) {
                long actualPosition = readPlayerTime(player, host.player.getCurrentPosition);
                if (timeline.hasExpectedPosition(actualPosition)) {
                    finish.accept(HandoffResult.ADOPTED);
                    return;
                }
                if (!timeline.seekIssued && actualPosition >= 0L && timeline.position < actualDuration
                        && host.playbackStateOf(player) == MediaControllerAgent.EXO_STATE_READY
                        && host.player.seekTo != null && ownsController.getAsBoolean()) {
                    timeline.beginCorrection();
                    if (!bridge.invokeVoid(player, host.player.seekTo, timeline.position)) {
                        finish.accept(HandoffResult.CANCELLED);
                        return;
                    }
                }
            }
        }

        if (remaining <= 0 || !mainHandler.postDelayed(() -> awaitViewerPlayer(viewer, player, target,
                ownsController, timeline, visible, remaining - 1, finish), REOPEN_DELAY_MS)) {
            // A visible but unverified native session is not ours to roll back.
            finish.accept(adopted || (visible && current == null) ? HandoffResult.CANCELLED : HandoffResult.FAILED);
        }
    }

    private boolean clearPendingPlayer(Object viewer, Object player) {
        return bridge.getField(viewer, "injectingVideoPlayer") == player
                && bridge.setField(viewer, "injectingVideoPlayer", null);
    }

    private void stopHandoffPlayer(Object viewer, Object player, HandoffMedia target, long duration,
                                   MediaControllerAgent playback) {
        if (host.playerOf(viewer) != player) {
            stopUnadoptedPlayer(viewer, player, playback);
            return;
        }
        // The host can consume the slot before our poll. Confirm both the player and its message.
        if (!target.matches(host.messageOf(viewer))
                || hasDifferentTimeline(readPlayerTime(player, host.player.getDuration), duration)) return;
        clearPendingPlayer(viewer, player);
        bridge.setField(viewer, host.photo.manuallyPausedField, true);
        bridge.invoke(player, host.player.pause);
    }

    private void stopUnadoptedPlayer(Object viewer, Object player, MediaControllerAgent playback) {
        if (clearPendingPlayer(viewer, player) && playback.activePlayer() != player && host.playerOf(viewer) != player) {
            // If the controller already dropped the reference, host cleanup cannot stop this player.
            bridge.invoke(player, host.player.pause);
        }
    }

    private void restoreBackgroundPlayback(Object viewer, Object player, Object target, HandoffMedia expectedTarget,
                                           List<Object> playlist, long position, long duration, boolean paused,
                                           float speed, MediaControllerAgent playback, BooleanSupplier ownsController) {
        Object viewerPlayer = host.playerOf(viewer);
        if (!ownsController.getAsBoolean() || !sameTimeline(player, duration)
                || (host.isPhotoVisible(viewer) && (!expectedTarget.matches(host.messageOf(viewer))
                || (viewerPlayer != null && viewerPlayer != player)))) return;
        logger.log("全屏播放器交接失败，尝试恢复后台播放", null);
        clearPendingPlayer(viewer, player);
        if (host.playerOf(viewer) == player) {
            bridge.setField(viewer, host.photo.videoPlayerField, null);
        }
        if (host.isPhotoVisible(viewer) && expectedTarget.matches(host.messageOf(viewer))) {
            closingFailedViewer = viewer;
            try {
                bridge.invoke(viewer, host.photo.closePhoto, false, true);
            } finally {
                closingFailedViewer = null;
            }
        }
        // Closing the viewer can synchronously start another host session.
        if (!ownsController.getAsBoolean()) return;
        if (Float.isFinite(speed)) bridge.invoke(player, host.player.setPlaybackSpeed, speed);
        host.resetGoingToShowMessage(playback.controller());
        if (playback.startBackgroundPlayback(player, target, playlist, position, playback::injectVideoPlayer)) {
            if (paused) playback.pausePlayback();
            playback.postPlayStateChanged();
            notifyPlaybackStarted();
        }
    }

    boolean isClosingFailedViewer(Object viewer) {
        return closingFailedViewer == viewer;
    }

    private void restoreViewerPlayback(Object viewer, Object player, boolean paused, float speed) {
        bridge.setField(viewer, host.photo.manuallyPausedField, paused);
        if (paused) bridge.invoke(player, host.player.pause);
        if (Float.isFinite(speed)) {
            Method chooseSpeed = host.photo.chooseSpeed;
            boolean applied = chooseSpeed != null && (chooseSpeed.getParameterTypes()[0] == float.class
                    ? bridge.invokeVoid(viewer, chooseSpeed, speed, true, false)
                    : bridge.invokeVoid(viewer, chooseSpeed, true, false, speed));
            if (!applied) {
                bridge.invoke(player, host.player.setPlaybackSpeed, speed);
            }
        }
        Method updateState = host.photo.updatePlayerState;
        int state = host.playbackStateOf(player);
        if (updateState != null && state >= 0) {
            if (updateState.getParameterTypes()[0] == int.class) bridge.invoke(viewer, updateState, state, !paused);
            else bridge.invoke(viewer, updateState, !paused, state);
        }
        bridge.setField(viewer, host.photo.manuallyPausedField, paused);
        Object container = bridge.getField(viewer, "containerView");
        if (container instanceof android.view.View) ((android.view.View) container).invalidate();
    }

    boolean jumpToMessageObject(Object messageObject) {
        if (messageObject == null) return false;
        long dialogId = host.dialogIdOf(messageObject);
        int messageId = host.messageIdOf(messageObject);
        if (dialogId == 0L || messageId == 0) return false;

        Object activityObj = bridge.getStaticField(ui.launchActivityInstanceField);
        if (!(activityObj instanceof Activity)) {
            logger.log("没有可用的 LaunchActivity，无法跳转消息", null);
            return false;
        }
        Activity activity = (Activity) activityObj;

        Object alert = bridge.getStaticField(ui.alertInstanceField);
        if (alert != null) {
            bridge.invokeNamed(alert, "dismiss");
        }

        mainHandler.postDelayed(() -> {
            try {
                Intent intent = NotificationDresser.createJumpIntent(host, activity, activity.getClass(), messageObject);
                if (intent == null) throw new IllegalStateException("Missing message destination");
                activity.startActivity(intent);
            } catch (Throwable t) {
                logger.log("跳转群组消息位置失败", t);
            }
        }, REOPEN_DELAY_MS);
        return true;
    }

    boolean jumpToMessage(Object cell) {
        Object target = bridge.invoke(cell, ui.cellGetMessageObject);
        return jumpToMessageObject(target);
    }

    private boolean openPhoto(Object photoViewer, Object message, Method opener, Object provider) {
        long dialogId = host.dialogIdOf(message);
        if (opener == host.photo.openPhotoList) {
            List<Object> items = playlistFor(message);
            HandoffMedia target = captureHandoffMedia(message);
            if (target == null) return false;
            int matched = -1;
            boolean ambiguous = false;
            for (int index = 0; index < items.size(); index++) {
                Object item = items.get(index);
                if (item == message) {
                    matched = index;
                    ambiguous = false;
                    break;
                }
                if (target.matches(item)) {
                    ambiguous |= matched >= 0;
                    matched = index;
                }
            }
            return matched >= 0 && !ambiguous
                    && invokePhotoOpener(photoViewer, opener, new ArrayList<>(items), matched, dialogId, 0L, 0L, provider);
        }
        Class<?>[] params = opener.getParameterTypes();
        Object[] openArgs = HostProfile.isChatActivityType(bridge, params[1])
                ? new Object[]{message, null, dialogId, 0L, 0L, provider}
                : new Object[]{message, dialogId, 0L, 0L, provider, Boolean.TRUE};
        return invokePhotoOpener(photoViewer, opener, openArgs);
    }

    private boolean invokePhotoOpener(Object viewer, Method opener, Object... args) {
        return opener.getReturnType() == void.class ? bridge.invokeVoid(viewer, opener, args)
                : Boolean.TRUE.equals(bridge.invoke(viewer, opener, args));
    }
}
