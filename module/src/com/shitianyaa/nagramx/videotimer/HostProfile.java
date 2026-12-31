package com.shitianyaa.nagramx.videotimer;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 宿主 PhotoViewer 成员。
 */
final class PhotoViewerMembers {
    final Method getInstance;
    final Method hasInstance;
    final Method setParentActivity;
    final Method getParentActivity;
    final Field parentActivityField;
    final Method closePhoto;
    final Method isVisible;
    final Method playVideoOrWeb;
    final Method pauseVideoOrWeb;
    final Method getVideoPlayer;
    final Method getCurrentMessageObject;
    final Method injectToMediaController;
    final Method openPhoto;
    final Method openPhotoList;
    final Method setImageIndex;
    final Method onActionClick;
    final Method chooseSpeed;
    final Method playOrStopAnimatedStickers;
    final Method seekAnimatedStickersTo;

    final Field videoItemField;
    final Method addVideoMenuItem;
    final Field loopItemField;
    final Field videoPlayerField;
    final Field currentMessageField;
    final Field imagesArrField;
    final Field playerLoopingField;
    final Field manuallyPausedField;
    final Field isPlayingField;
    final Field playerInjectedField;
    final Field activityContextField;
    final Field isVisibleField;

    final Method nativeBackgroundStart;
    final Method nativeTimerSheet;
    final Field nativeTimerItemField;
    final Method updatePlayerState;
    private final Class<?> emptyProviderInterface;
    private final Map<Method, Object> providerDefaults;

    PhotoViewerMembers(HostBridge bridge, Class<?> type) {
        this(bridge, type, null);
    }

    PhotoViewerMembers(HostBridge bridge, Class<?> type, NagramDexProfile dexProfile) {
        emptyProviderInterface = dexProfile != null && dexProfile.classes.containsKey(NagramDexProfile.KEY_PV_PROVIDER_INTERFACE)
                ? dexProfile.classOf(bridge, NagramDexProfile.KEY_PV_PROVIDER_INTERFACE) : null;
        providerDefaults = dexProfile != null ? dexProfile.photoProviderDefaults(bridge) : Collections.emptyMap();
        getInstance = bridge.findMethodOrShape(type, "getInstance", 0,
                m -> Modifier.isStatic(m.getModifiers()) && m.getReturnType() == type && !m.isSynthetic());
        hasInstance = bridge.findMethod(type, "hasInstance", 0, m -> Modifier.isStatic(m.getModifiers()));
        setParentActivity = bridge.findMethodOrShape(type, "setParentActivity", 3, m ->
                m.getParameterTypes().length > 0 && m.getParameterTypes()[0] == Activity.class);
        getParentActivity = bridge.findMethodOrShape(type, "getParentActivity", 0, m ->
                m.getParameterCount() == 0 && Activity.class.isAssignableFrom(m.getReturnType()));
        parentActivityField = bridge.findField(type, "parentActivity");
        closePhoto = bridge.findMethodOrShape(type, "closePhoto", 2, m -> {
            Class<?>[] p = m.getParameterTypes();
            return p.length == 2 && p[0] == boolean.class && p[1] == boolean.class;
        });
        isVisible = bridge.findMethod(type, "isVisible", 0);
        playVideoOrWeb = bridge.findMethodOrShape(type, "playVideoOrWeb", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == void.class);
        pauseVideoOrWeb = bridge.findMethodOrShape(type, "pauseVideoOrWeb", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == void.class);
        getVideoPlayer = bridge.findMethodOrShape(type, "getVideoPlayer", 0,
                m -> m.getParameterTypes().length == 0 && !m.getReturnType().isPrimitive());
        getCurrentMessageObject = bridge.findMethod(type, "getCurrentMessageObject", 0);
        injectToMediaController = bridge.findMethodOrShape(type, "injectVideoPlayerToMediaController", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == void.class);
        openPhoto = bridge.findMethodOrShape(type, "openPhoto", 6, m -> {
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 6 || !HostProfile.isMessageObjectType(bridge, p[0])) return false;
            return p[1] == long.class || HostProfile.isChatActivityType(bridge, p[1]);
        });
        openPhotoList = bridge.findMethodOrShape(type, "openPhoto", 6, m -> {
            Class<?>[] p = m.getParameterTypes();
            return p.length == 6 && p[0] == ArrayList.class && p[1] == int.class;
        });
        setImageIndex = bridge.findMethodOrShape(type, "setImageIndex", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == int.class);
        onActionClick = bridge.findMethodOrShape(type, "onActionClick", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == boolean.class);
        chooseSpeed = bridge.findMethod(type, "chooseSpeed", 3, method -> {
            Class<?>[] params = method.getParameterTypes();
            return !Modifier.isStatic(method.getModifiers()) && method.getReturnType() == void.class
                    && params[1] == boolean.class && ((params[0] == float.class && params[2] == boolean.class)
                    || (params[0] == boolean.class && params[2] == float.class));
        });

        playOrStopAnimatedStickers = bridge.findMethodOrShape(type, "playOrStopAnimatedStickers", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == boolean.class);
        seekAnimatedStickersTo = bridge.findMethodOrShape(type, "seekAnimatedStickersTo", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == long.class);

        videoItemField = bridge.findField(type, "videoItem");
        addVideoMenuItem = videoItemField == null ? null
                : bridge.findMethod(videoItemField.getType(), "addSubItem", 3, m -> {
                    Class<?>[] p = m.getParameterTypes();
                    return !Modifier.isStatic(m.getModifiers()) && View.class.isAssignableFrom(m.getReturnType())
                            && p[0] == int.class && p[1] == int.class
                            && (p[2] == String.class || p[2] == CharSequence.class);
                });
        loopItemField = bridge.findField(type, "loopItem");
        videoPlayerField = bridge.findField(type, "videoPlayer");
        currentMessageField = bridge.findField(type, "currentMessageObject");
        imagesArrField = bridge.findField(type, "imagesArr");
        playerLoopingField = bridge.findField(type, "playerLooping");
        manuallyPausedField = bridge.findField(type, "manuallyPaused");
        isPlayingField = bridge.findField(type, "isPlaying");
        playerInjectedField = bridge.findField(type, "playerInjected");
        activityContextField = bridge.findField(type, "activityContext");
        isVisibleField = bridge.findField(type, "isVisible");

        nativeBackgroundStart = bridge.findMethod(type, "startVideoBackgroundPlayback", 2, m -> {
            Class<?>[] p = m.getParameterTypes();
            return m.getReturnType() == boolean.class && p.length == 2 && p[0] == int.class && p[1] == int.class;
        });
        nativeTimerSheet = bridge.findMethod(type, "showVideoSleepTimerSheet", 0);
        nativeTimerItemField = bridge.findField(type, "videoSleepTimerItem");
        updatePlayerState = bridge.findMethodOrShape(type, "updatePlayerState", 2, m -> {
            Class<?>[] p = m.getParameterTypes();
            if (m.getReturnType() != void.class || p.length != 2) return false;
            return (p[0] == boolean.class && p[1] == int.class) || (p[0] == int.class && p[1] == boolean.class);
        });
    }

    Object newOpenProvider(HostBridge bridge, Method opener) {
        if (opener == null) {
            return null;
        }
        Class<?>[] params = opener.getParameterTypes();
        Class<?> providerType = params[params.length - 1] == boolean.class
                ? params[params.length - 2] : params[params.length - 1];
        Object nativeProvider = bridge.newInstance(NagramDexProfile.KEY_PV_PROVIDER);
        if (providerType.isInstance(nativeProvider)) {
            return nativeProvider;
        }
        if (providerType != emptyProviderInterface || !providerType.isInterface()) {
            return null;
        }
        try {
            return Proxy.newProxyInstance(providerType.getClassLoader(), new Class<?>[]{providerType},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            switch (method.getName()) {
                                case "equals": return proxy == args[0];
                                case "hashCode": return System.identityHashCode(proxy);
                                case "toString": return "PhotoViewer empty provider";
                                default: throw new UnsupportedOperationException(method.toString());
                            }
                        }
                        Object value = providerDefaults.get(method);
                        if (value != null) {
                            return value;
                        }
                        Class<?> result = method.getReturnType();
                        return result.isPrimitive() && result != void.class ? Array.get(Array.newInstance(result, 1), 0) : null;
                    });
        } catch (IllegalArgumentException | IllegalStateException | LinkageError e) {
            bridge.report("创建全屏预览 provider 失败", e);
            return null;
        }
    }
}

/**
 * 宿主 MediaController 成员。
 */
final class MediaControllerMembers {
    final Method getInstance;
    final Method injectVideoPlayer;
    final Method cleanupPlayer4;
    final Method cleanupPlayer2;
    final Method playMessage;
    final Method pauseMessage;
    final Method getPlayingMessageObject;
    final Method getPlaylist;
    final Method isMessagePaused;
    final Method playNextMessage;
    final Method playPreviousMessage;
    final Method playNextMessageWithoutOrder;
    final Method clearPlaylist;
    final Method sortPlaylist;
    final Method buildShuffledPlayList;
    final Method updateVideoState;
    final Method canStartMusicPlayerService;
    final Method setCurrentVideoVisible;
    final Method showRoundPip;
    final Method closeOverlay;
    final List<Method> setTextureView;
    final Method getProgressMs;
    final Method seekToProgress;
    final Method seekToProgressMs;
    final Method isSamePlayingMessage;
    final Method resetGoingToShowMessageObject;
    final Method requestAudioFocus;
    final Method updateVolume;
    final Method startProgressTimer;

    final Field videoPlayerField;
    final Field audioPlayerField;
    final Field isPausedField;
    final Field downloadingCurrentMessageField;
    final Field playingMessageField;
    final Field playlistField;
    final Field playlistMapField;
    final Field shuffledPlaylistField;
    final Field currentPlaylistNumField;
    final Field forceLoopCurrentPlaylistField;
    final Field currentTextureViewField;
    final Field currentAspectRatioFrameLayoutField;
    final Field currentTextureViewContainerField;
    final Field currentAspectRatioReadyField;
    final Field pipRoundVideoViewField;
    final Field pipSwitchingStateField;
    final Field baseActivityField;
    final Field playerNumField;
    final Field playerWasReadyField;
    final Field goingToShowMessageField;
    final Class<?> mcVideoPlayerDelegateClass;

    final int timerDurationMode;
    final int timerAfterCurrentMode;

    MediaControllerMembers(HostBridge bridge, Class<?> type) {
        getInstance = bridge.findMethodOrShape(type, "getInstance", 0,
                m -> Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 0 && m.getReturnType() == type);
        injectVideoPlayer = bridge.findMethod(type, "injectVideoPlayer", 2, m ->
                !Modifier.isStatic(m.getModifiers()) &&
                        HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[1]));
        cleanupPlayer4 = bridge.findMethod(type, "cleanupPlayer", 4, m -> {
            for (Class<?> p : m.getParameterTypes()) {
                if (p != boolean.class) return false;
            }
            return true;
        });
        cleanupPlayer2 = bridge.findMethod(type, "cleanupPlayer", 2, m -> {
            for (Class<?> p : m.getParameterTypes()) {
                if (p != boolean.class) return false;
            }
            return true;
        });
        Method pm2 = bridge.findMethod(type, "playMessage", 2, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]) &&
                        m.getParameterTypes()[1] == boolean.class);
        playMessage = pm2 != null ? pm2 : bridge.findMethod(type, "playMessage", 1, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]));
        Method pause1 = bridge.findMethod(type, "pauseMessage", 1, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]));
        pauseMessage = pause1 != null ? pause1 : bridge.findMethod(type, "pauseMessage", 2, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]) &&
                        m.getParameterTypes()[1] == boolean.class);
        getPlayingMessageObject = bridge.findMethod(type, "getPlayingMessageObject", 0);
        getPlaylist = bridge.findMethod(type, "getPlaylist", 0);
        isMessagePaused = bridge.findMethod(type, "isMessagePaused", 0);
        Method pnm0 = bridge.findMethod(type, "playNextMessage", 0);
        playNextMessage = pnm0 != null ? pnm0 : bridge.findMethod(type, "playNextMessage", 1, m ->
                m.getParameterTypes()[0] == boolean.class);
        playPreviousMessage = bridge.findMethod(type, "playPreviousMessage", 0);
        playNextMessageWithoutOrder = bridge.findMethod(type, "playNextMessageWithoutOrder", 1, m ->
                m.getParameterTypes()[0] == boolean.class);
        clearPlaylist = bridge.findMethod(type, "clearPlaylist", 0);
        sortPlaylist = bridge.findMethod(type, "sortPlaylist", 0);
        buildShuffledPlayList = bridge.findMethod(type, "buildShuffledPlayList", 0);
        Method uvs5 = bridge.findMethod(type, "updateVideoState", 5, m -> {
            Class<?>[] p = m.getParameterTypes();
            return HostProfile.isMessageObjectType(bridge, p[0]) &&
                    p[1] == int[].class &&
                    p[2] == boolean.class &&
                    p[3] == boolean.class &&
                    p[4] == int.class;
        });
        updateVideoState = uvs5 != null ? uvs5 : bridge.findMethod(type, "updateVideoState", 6, m -> {
            Class<?>[] p = m.getParameterTypes();
            return Modifier.isStatic(m.getModifiers()) &&
                    p[0] == type &&
                    HostProfile.isMessageObjectType(bridge, p[1]) &&
                    p[2] == int[].class &&
                    p[3] == boolean.class &&
                    p[4] == boolean.class &&
                    p[5] == int.class;
        });
        canStartMusicPlayerService = bridge.findMethod(type, "canStartMusicPlayerService", 0, m ->
                m.getReturnType() == boolean.class);
        setCurrentVideoVisible = bridge.findMethod(type, "setCurrentVideoVisible", 1, m ->
                m.getParameterTypes()[0] == boolean.class);

        List<Method> tvList = new ArrayList<>();
        Method tv4 = bridge.findMethod(type, "setTextureView", 4, m ->
                TextureView.class.isAssignableFrom(m.getParameterTypes()[0]));
        if (tv4 != null) tvList.add(tv4);
        Method tv5 = bridge.findMethod(type, "setTextureView", 5, m ->
                TextureView.class.isAssignableFrom(m.getParameterTypes()[0]));
        if (tv5 != null) tvList.add(tv5);
        setTextureView = Collections.unmodifiableList(tvList);

        getProgressMs = bridge.findMethod(type, "getProgressMs", 1, m ->
                m.getReturnType() == long.class && HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]));
        seekToProgress = bridge.findMethod(type, "seekToProgress", 2, m ->
                m.getParameterTypes()[1] == float.class);
        seekToProgressMs = bridge.findMethod(type, "seekToProgressMs", 2, m ->
                m.getParameterTypes()[1] == long.class);
        isSamePlayingMessage = bridge.findMethod(type, "isSamePlayingMessage", 1);
        resetGoingToShowMessageObject = bridge.findMethod(type, "resetGoingToShowMessageObject", 0);
        requestAudioFocus = bridge.findMethod(type, "requestAudioFocus", 1, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]));
        updateVolume = bridge.findMethod(type, "updateVolume", 0);
        Method timer0 = bridge.findMethod(type, "startProgressTimer", 0);
        startProgressTimer = timer0 != null ? timer0 : bridge.findMethod(type, "startProgressTimer", 1, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]));

        videoPlayerField = bridge.findField(type, "videoPlayer");
        audioPlayerField = bridge.findField(type, "audioPlayer");
        isPausedField = bridge.findField(type, "isPaused");
        downloadingCurrentMessageField = bridge.findField(type, "downloadingCurrentMessage");
        playingMessageField = bridge.findField(type, "playingMessageObject");
        playlistField = bridge.findField(type, "playlist");
        playlistMapField = bridge.findField(type, "playlistMap");
        shuffledPlaylistField = bridge.findField(type, "shuffledPlaylist");
        currentPlaylistNumField = bridge.findField(type, "currentPlaylistNum");
        forceLoopCurrentPlaylistField = bridge.findField(type, "forceLoopCurrentPlaylist");
        currentTextureViewField = bridge.findField(type, "currentTextureView");
        currentAspectRatioFrameLayoutField = bridge.findField(type, "currentAspectRatioFrameLayout");
        currentTextureViewContainerField = bridge.findField(type, "currentTextureViewContainer");
        currentAspectRatioReadyField = bridge.findField(type, "currentAspectRatioFrameLayoutReady");
        showRoundPip = bridge.findMethod(type, "showRoundPip", 1, m ->
                m.getParameterTypes()[0] == android.graphics.Bitmap.class && m.getReturnType() == void.class);
        pipRoundVideoViewField = bridge.findField(type, "pipRoundVideoView");
        closeOverlay = pipRoundVideoViewField == null ? null : bridge.findMethod(
                pipRoundVideoViewField.getType(), "close", showRoundPip == null ? 1 : 0,
                m -> m.getReturnType() == void.class && (m.getParameterCount() == 0
                        || m.getParameterTypes()[0] == boolean.class));
        pipSwitchingStateField = bridge.findField(type, "pipSwitchingState");
        baseActivityField = bridge.findField(type, "baseActivity");
        playerNumField = bridge.findField(type, "playerNum");
        playerWasReadyField = bridge.findField(type, "playerWasReady");
        goingToShowMessageField = bridge.findField(type, "goingToShowMessageObject");
        mcVideoPlayerDelegateClass = bridge.loadClass("org.telegram.messenger.MCVideoPlayerDelegate");

        Object dMode = bridge.getStaticField(type, "VIDEO_SLEEP_TIMER_DURATION");
        timerDurationMode = (dMode instanceof Number) ? ((Number) dMode).intValue() : VideoBackgroundSession.MODE_DURATION;
        Object aMode = bridge.getStaticField(type, "VIDEO_SLEEP_TIMER_AFTER_CURRENT");
        timerAfterCurrentMode = (aMode instanceof Number) ? ((Number) aMode).intValue() : VideoBackgroundSession.MODE_AFTER_CURRENT;
    }
}

/**
 * 宿主 VideoPlayer 成员。
 */
final class VideoPlayerMembers {
    final Method setDelegate;
    final Method setTextureView;
    final Method setSurfaceView;
    final Method setStreamType;
    final Method setLooping;
    final Method isLooping;
    final Method isPlaying;
    final Method getPlayWhenReady;
    final Method getPlaybackState;
    final Method getDuration;
    final Method getCurrentPosition;
    final Method getPlaybackSpeed;
    final Method setPlaybackSpeed;
    final Method play;
    final Method pause;
    final Method seekTo;

    final Field playbackStateField;
    final Field playWhenReadyField;
    final Field delegateField;
    final Field exoPlayerField;
    final Field textureViewField;
    final Field surfaceViewField;
    final Field loopingField;
    final Class<?> delegateType;
    final Method exoGetPlaybackState;
    final Method exoGetPlayWhenReady;
    final Method exoGetPlaybackParameters;

    VideoPlayerMembers(HostBridge bridge, Class<?> type) {
        delegateField = bridge.findField(type, "delegate");
        delegateType = delegateField != null ? delegateField.getType()
                : bridge.loadClass("org.telegram.ui.Components.VideoPlayer$VideoPlayerDelegate");
        setDelegate = delegateType != null && delegateType.isInterface()
                ? bridge.findMethodOrShape(type, "setDelegate", 1,
                        m -> m.getParameterCount() == 1 && m.getParameterTypes()[0] == delegateType
                                && m.getReturnType() == void.class && !Modifier.isStatic(m.getModifiers()))
                : null;
        setTextureView = bridge.findMethodOrShape(type, "setTextureView", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == TextureView.class);
        setSurfaceView = bridge.findMethodOrShape(type, "setSurfaceView", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == SurfaceView.class);
        setStreamType = bridge.findMethodOrShape(type, "setStreamType", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == int.class && m.getReturnType() == void.class);
        setLooping = bridge.findMethodOrShape(type, "setLooping", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == boolean.class && m.getReturnType() == void.class);
        isLooping = bridge.findMethodOrShape(type, "isLooping", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == boolean.class);
        isPlaying = bridge.findMethodOrShape(type, "isPlaying", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == boolean.class);
        getPlayWhenReady = bridge.findMethod(type, "getPlayWhenReady", 0);
        getPlaybackState = bridge.findMethod(type, "getPlaybackState", 0);
        getDuration = bridge.findMethodOrShape(type, "getDuration", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == long.class);
        getCurrentPosition = bridge.findMethodOrShape(type, "getCurrentPosition", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == long.class);
        getPlaybackSpeed = bridge.findMethod(type, "getPlaybackSpeed", 0, m -> m.getReturnType() == float.class);
        setPlaybackSpeed = bridge.findMethod(type, "setPlaybackSpeed", 1, m -> m.getParameterTypes()[0] == float.class);
        play = bridge.findMethodOrShape(type, "play", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == void.class);
        pause = bridge.findMethodOrShape(type, "pause", 0,
                m -> m.getParameterTypes().length == 0 && m.getReturnType() == void.class);
        seekTo = bridge.findMethodOrShape(type, "seekTo", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == long.class);

        playbackStateField = bridge.findField(type, "lastReportedPlaybackState");
        playWhenReadyField = bridge.findField(type, "lastReportedPlayWhenReady");
        exoPlayerField = bridge.findField(type, "exoPlayer");
        textureViewField = bridge.findField(type, "textureView");
        surfaceViewField = bridge.findField(type, "surfaceView");
        loopingField = bridge.findField(type, "looping");
        Class<?> exoClass = exoPlayerField != null
                ? exoPlayerField.getType()
                : bridge.loadClass("androidx.media3.exoplayer.ExoPlayerImpl");
        exoGetPlaybackState = bridge.findMethod(exoClass, "getPlaybackState", 0);
        exoGetPlayWhenReady = bridge.findMethod(exoClass, "getPlayWhenReady", 0);
        exoGetPlaybackParameters = bridge.findMethod(exoClass, "getPlaybackParameters", 0);
    }
}

/**
 * 宿主 MessageObject 成员。
 */
final class MessageObjectMembers {
    final Method isVideo;
    final Method isVideoMessageStatic;
    final Method isMusic;
    final Method isRoundVideo;
    final Method isLivePhoto;
    final Method getId;
    final Method getDialogId;
    final Method getDocument;
    final Method getDialogIdFromOwner;
    final Method isHiddenSensitive;
    final Method isSecretMedia;
    final Method getDuration;
    final Method getMusicTitle;
    final Method getMusicTitle0;
    final Method getMusicTitle1;
    final Method getMusicAuthor;
    final Method getMusicAuthor0;
    final Method getMusicAuthor1;
    final Field captionField;

    final Field audioProgressField;
    final Field audioProgressMsField;
    final Field audioProgressSecField;
    final Field currentAccountField;
    final Field messageOwnerField;

    final Method isOutOwner;
    final Method getSenderId;

    MessageObjectMembers(HostBridge bridge, Class<?> type) {
        isVideo = bridge.findMethod(type, "isVideo", 0);
        isVideoMessageStatic = bridge.findMethod(type, "isVideoMessage", 1, m ->
                Modifier.isStatic(m.getModifiers()) && m.getParameterTypes()[0].getName().endsWith("$Message"));
        isMusic = bridge.findMethod(type, "isMusic", 0);
        isRoundVideo = bridge.findMethod(type, "isRoundVideo", 0);
        isLivePhoto = bridge.findMethod(type, "isLivePhoto", 0);
        getId = bridge.findMethod(type, "getId", 0);
        getDialogId = bridge.findMethod(type, "getDialogId", 0);
        getDialogIdFromOwner = bridge.findMethod(type, "getDialogIdFromOwner", 1);
        isHiddenSensitive = bridge.findMethod(type, "isHiddenSensitive", 0);
        isSecretMedia = bridge.findMethod(type, "isSecretMedia", 0);
        getDocument = bridge.findMethod(type, "getDocument", 0);
        getDuration = bridge.findMethod(type, "getDuration", 0);
        getMusicTitle0 = bridge.findMethod(type, "getMusicTitle", 0);
        getMusicTitle1 = bridge.findMethod(type, "getMusicTitle", 1, m -> m.getParameterTypes()[0] == boolean.class);
        getMusicTitle = getMusicTitle1 != null ? getMusicTitle1 : getMusicTitle0;

        getMusicAuthor0 = bridge.findMethod(type, "getMusicAuthor", 0);
        getMusicAuthor1 = bridge.findMethod(type, "getMusicAuthor", 1, m -> m.getParameterTypes()[0] == boolean.class);
        getMusicAuthor = getMusicAuthor1 != null ? getMusicAuthor1 : getMusicAuthor0;

        captionField = bridge.findField(type, "caption");

        audioProgressField = bridge.findField(type, "audioProgress");
        audioProgressMsField = bridge.findField(type, "audioProgressMs");
        audioProgressSecField = bridge.findField(type, "audioProgressSec");
        currentAccountField = bridge.findField(type, "currentAccount");
        messageOwnerField = bridge.findField(type, "messageOwner");

        isOutOwner = bridge.findMethod(type, "isOutOwner", 0);
        getSenderId = bridge.findMethod(type, "getSenderId", 0);
    }
}

/**
 * TLRPC 成员。
 */
final class TlMembers {
    final Field messageText;
    final Field fwdFrom;
    final Field fromId;
    final Field peerId;
    final Field fwdFromName;
    final Field fwdFromId;

    TlMembers(HostBridge bridge) {
        Class<?> messageClass = bridge.loadClass("org.telegram.tgnet.TLRPC$Message");

        messageText = bridge.findField(messageClass, "message");
        fwdFrom = bridge.findField(messageClass, "fwd_from");
        fromId = bridge.findField(messageClass, "from_id");
        peerId = bridge.findField(messageClass, "peer_id");

        Class<?> fwdHeaderClass = fwdFrom != null ? fwdFrom.getType()
                : bridge.loadClass("org.telegram.tgnet.TLRPC$MessageFwdHeader");
        fwdFromName = bridge.findField(fwdHeaderClass, "from_name");
        fwdFromId = bridge.findField(fwdHeaderClass, "from_id");
    }
}

/**
 * 宿主 MusicPlayerService 成员。
 */
final class MusicServiceMembers {
    final Method createNotification;
    final Method updatePlaybackState;
    final Method onStartCommand;
    final Method onDestroy;
    final Class<?> sessionCallbackClass;
    final Method onSkipToNext;
    final Method onSkipToPrevious;

    MusicServiceMembers(HostBridge bridge, Class<?> type) {
        createNotification = bridge.findMethod(type, "createNotification", 2, m ->
                HostProfile.isMessageObjectType(bridge, m.getParameterTypes()[0]) &&
                        m.getParameterTypes()[1] == boolean.class);
        updatePlaybackState = bridge.findMethod(type, "updatePlaybackState", 1, m ->
                m.getParameterTypes()[0] == long.class);
        onStartCommand = bridge.findMethod(type, "onStartCommand", 3);
        onDestroy = bridge.findMethod(type, "onDestroy", 0);

        Class<?> callback = bridge.loadClass("org.telegram.messenger.MusicPlayerService$SessionCallback");
        if (callback == null && type != null) {
            Class<?> callbackBase = bridge.loadClass("android.support.v4.media.session.MediaSessionCompat$Callback");
            if (callbackBase != null) {
                for (int i = 1; i <= 12; i++) {
                    Class<?> candidate = bridge.loadClass(type.getName() + "$" + i);
                    if (candidate != null && callbackBase.isAssignableFrom(candidate)) {
                        callback = candidate;
                        break;
                    }
                }
            }
        }
        sessionCallbackClass = callback;
        onSkipToNext = bridge.findMethod(sessionCallbackClass, "onSkipToNext", 0);
        onSkipToPrevious = bridge.findMethod(sessionCallbackClass, "onSkipToPrevious", 0);
    }
}

/**
 * 宿主播放器 UI 成员（FragmentContextView、AudioPlayerAlert、ChatActivity）。
 */
final class PlayerUiMembers {
    final Class<?> contextViewClass;
    final Class<?> alertClass;
    final Class<?> chatActivityClass;

    final Method checkPlayer;
    final Method contextViewUpdatePlaybackButton;
    final Field contextViewIsMusicField;
    final Field contextViewSpeedOwnerField;
    final List<Method> contextViewSpeedCallbacks;
    final Field subtitleTextViewField;
    final Field titleTextViewField;
    final Method miniPlayerSetText;
    final Field contextViewMessageField;
    final Field currentStyleField;
    final Field isSideMenuedField;
    final Field isLocationField;
    final int styleAudioPlayer;
    final List<Method> contextViewClickLambdas;
    final List<Constructor<?>> contextViewConstructors;

    final Constructor<?> alertConstructor;
    final Method alertDidReceivedNotification;
    final Method alertUpdateTitle;
    final List<Method> alertUpdateProgress;
    final Method cellDidPressedButton;
    final Method cellSetMessageObject;
    final Field cellRadialProgressField;
    final Method cellGetMessageObject;

    final Field launchActivityInstanceField;
    final Field alertInstanceField;

    final Method onRemoveFromParent;
    final Method openPhotoViewerForMessage;
    final Method updateTextureViewPosition;
    final Method updateMessagesVisiblePart;

    PlayerUiMembers(HostBridge bridge, Class<?> contextView, Class<?> alert) {
        contextViewClass = contextView;
        alertClass = alert;
        chatActivityClass = bridge.loadClass("org.telegram.ui.ChatActivity");

        checkPlayer = bridge.findMethodOrShape(contextView, "checkPlayer", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == boolean.class && m.getReturnType() == void.class);
        contextViewUpdatePlaybackButton = bridge.findMethodOrShape(contextView, "updatePlaybackButton", 1,
                m -> m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == boolean.class && m.getReturnType() == void.class);
        contextViewIsMusicField = bridge.findField(contextView, "isMusic");
        List<Method> speedCallbacks = new ArrayList<>();
        speedCallbacks.add(bridge.findMethod(contextView, "updateColors", 0));
        speedCallbacks.addAll(bridge.findMethodsByShape(contextView,
                m -> m.getName().startsWith("lambda$createPlaybackSpeedButton$")));
        Class<?> speedHelper = bridge.loadClass("org.telegram.ui.Components.FragmentContextView$SpeedHelper");
        contextViewSpeedOwnerField = bridge.findField(speedHelper, "contextView");
        if (speedHelper != null) {
            speedCallbacks.add(bridge.findMethod(speedHelper, "onItemClick", 1));
        }
        speedCallbacks.removeIf(m -> m == null);
        contextViewSpeedCallbacks = Collections.unmodifiableList(speedCallbacks);
        subtitleTextViewField = bridge.findField(contextView, "subtitleTextView");
        titleTextViewField = bridge.findField(contextView, "titleTextView");
        miniPlayerSetText = subtitleTextViewField == null ? null : bridge.findMethod(
                subtitleTextViewField.getType(), "setText", CharSequence.class, boolean.class);
        contextViewMessageField = bridge.findField(contextView, "lastMessageObject");
        currentStyleField = bridge.findField(contextView, "currentStyle");
        isSideMenuedField = bridge.findField(contextView, "isSideMenued");
        isLocationField = bridge.findField(contextView, "isLocation");

        Object style = bridge.getStaticField(contextView, "STYLE_AUDIO_PLAYER");
        styleAudioPlayer = (style instanceof Number) ? ((Number) style).intValue() : 0;

        List<Method> lambdas = new ArrayList<>();
        Class<?> clickHelper = bridge.loadClass("org.telegram.ui.Components.FragmentContextView$OnClickHelper");
        if (clickHelper != null) {
            Method clickMethod = bridge.findMethod(clickHelper, "onClick", 1,
                    m -> View.class.equals(m.getParameterTypes()[0]));
            if (clickMethod != null) lambdas.add(clickMethod);
        }
        if (contextView != null) {
            try {
                for (Method m : contextView.getDeclaredMethods()) {
                    if ((m.isSynthetic() || m.getName().startsWith("lambda$")) &&
                            m.getReturnType() == void.class &&
                            m.getParameterTypes().length == 1 &&
                            m.getParameterTypes()[0].getName().equals("android.view.View")) {
                        m.setAccessible(true);
                        lambdas.add(m);
                    }
                }
            } catch (Throwable failure) {
                bridge.report("枚举迷你播放器点击回调失败", failure);
            }
        }
        contextViewClickLambdas = Collections.unmodifiableList(lambdas);

        List<Constructor<?>> cvCtors = new ArrayList<>();
        if (contextView != null) {
            try {
                for (Constructor<?> c : contextView.getDeclaredConstructors()) {
                    c.setAccessible(true);
                    cvCtors.add(c);
                }
            } catch (Throwable failure) {
                bridge.report("枚举迷你播放器构造方法失败", failure);
            }
        }
        contextViewConstructors = Collections.unmodifiableList(cvCtors);

        Constructor<?> alertCtor = null;
        if (alert != null) {
            try {
                for (Constructor<?> c : alert.getDeclaredConstructors()) {
                    Class<?>[] params = c.getParameterTypes();
                    if (params.length == 2 && Context.class.isAssignableFrom(params[0])) {
                        c.setAccessible(true);
                        alertCtor = c;
                        break;
                    }
                }
            } catch (Throwable failure) {
                bridge.report("枚举音频播放器构造方法失败", failure);
            }
        }
        alertConstructor = alertCtor;

        alertDidReceivedNotification = bridge.findMethod(alert, "didReceivedNotification", 3);
        alertUpdateTitle = bridge.findMethod(alert, "updateTitle", 1, m -> m.getParameterTypes()[0] == boolean.class);

        List<Method> progressMethods = new ArrayList<>();
        Method p1 = bridge.findMethod(alert, "updateProgress", 1);
        if (p1 != null) progressMethods.add(p1);
        Method p2 = bridge.findMethod(alert, "updateProgress", 2);
        if (p2 != null) progressMethods.add(p2);
        alertUpdateProgress = Collections.unmodifiableList(progressMethods);

        Class<?> cellClass = bridge.loadClass("org.telegram.ui.Cells.AudioPlayerCell");
        cellDidPressedButton = bridge.findMethod(cellClass, "didPressedButton", 0);
        cellSetMessageObject = bridge.findMethod(cellClass, "setMessageObject", 1);
        cellRadialProgressField = bridge.findField(cellClass, "radialProgress");
        cellGetMessageObject = bridge.findMethod(cellClass, "getMessageObject", 0);

        Class<?> launchActivity = bridge.loadClass("org.telegram.ui.LaunchActivity");
        launchActivityInstanceField = bridge.findField(launchActivity, "instance");
        alertInstanceField = bridge.findField(alert, "lastInstance");

        onRemoveFromParent = bridge.findMethod(chatActivityClass, "onRemoveFromParent", 0);
        openPhotoViewerForMessage = bridge.findMethod(chatActivityClass, "openPhotoViewerForMessage", 2);
        Method texturePosition = bridge.findMethod(chatActivityClass, "updateTextureViewPosition",
                boolean.class, boolean.class);
        updateTextureViewPosition = texturePosition != null ? texturePosition
                : bridge.findMethod(chatActivityClass, "updateTextureViewPosition", 0);
        Method visibleWithFlag = bridge.findMethod(chatActivityClass, "updateMessagesVisiblePart", boolean.class);
        updateMessagesVisiblePart = visibleWithFlag != null
                ? visibleWithFlag
                : bridge.findMethod(chatActivityClass, "updateMessagesVisiblePart", 0);
    }
}

/**
 * 宿主探测环境与元数据映射。
 */
final class HostProfile {

    /** 原版 NagramX。 */
    static final String PACKAGE_NAGRAMX = "nu.gpu.nagram";
    /** 官网 Nagram。 */
    static final String PACKAGE_NAGRAM = "xyz.nextalone.nagram";

    /** 原版 Telegram（Play 商店）。 */
    static final String PACKAGE_TELEGRAM = "org.telegram.messenger";
    /** 官网原版 Telegram。 */
    static final String PACKAGE_TELEGRAM_WEB = "org.telegram.messenger.web";

    /** 受支持宿主，顺序即状态页展示顺序。 */
    static final List<String> SUPPORTED_PACKAGES = Collections.unmodifiableList(
            Arrays.asList(PACKAGE_NAGRAMX, PACKAGE_NAGRAM, PACKAGE_TELEGRAM, PACKAGE_TELEGRAM_WEB));

    static boolean isSupportedPackage(String packageName) {
        return packageName != null && SUPPORTED_PACKAGES.contains(packageName);
    }

    static boolean usesDexKit(String packageName) {
        return PACKAGE_NAGRAM.equals(packageName)
                || PACKAGE_TELEGRAM.equals(packageName)
                || PACKAGE_TELEGRAM_WEB.equals(packageName);
    }

    static String hostDisplayName(String packageName) {
        if (PACKAGE_NAGRAMX.equals(packageName)) return "NagramX";
        if (PACKAGE_NAGRAM.equals(packageName)) return "Nagram";
        if (PACKAGE_TELEGRAM.equals(packageName) || PACKAGE_TELEGRAM_WEB.equals(packageName)) return "Telegram";
        return packageName != null ? packageName : "unknown";
    }

    static boolean isMessageObjectType(HostBridge bridge, Class<?> type) {
        if (type == null) return false;
        return type.getName().endsWith(".MessageObject")
                || type.getName().equals(bridge.resolveClassName("org.telegram.messenger.MessageObject"));
    }

    static boolean isChatActivityType(HostBridge bridge, Class<?> type) {
        if (type == null) return false;
        return type.getName().endsWith(".ChatActivity")
                || type.getName().equals(bridge.resolveClassName("org.telegram.ui.ChatActivity"));
    }

    final HostBridge bridge;
    final int versionCode;
    final String versionName;

    final Class<?> photoViewerClass;
    final Class<?> mediaControllerClass;
    final Class<?> messageObjectClass;
    final Class<?> videoPlayerClass;
    final Class<?> musicPlayerServiceClass;
    final Class<?> pipRoundVideoViewClass;
    final Class<?> fileLoaderClass;

    final PhotoViewerMembers photo;
    final MediaControllerMembers media;
    final VideoPlayerMembers player;
    final MessageObjectMembers message;
    final MusicServiceMembers musicService;
    final PlayerUiMembers playerUi;

    final Class<?> messagesControllerClass;
    final Method messagesControllerGetInstance;
    final Method getPeerName;

    private final Class<?> dialogObjectClass;
    private final Method getPeerDialogId;

    final TlMembers tl;

    private final Class<?> userConfigClass;
    private final Method userConfigGetInstance;
    private final Method getClientUserId;

    private final Field applicationContextField;
    private final Context processApplication;
    final Method fileLoaderGetInstance;
    final Method cancelLoadFileByDocument;
    final Method setLoadingVideoForPlayer;
    final Method fileLoaderGetClosestPhotoSize;

    private HostProfile(
            HostBridge bridge,
            int versionCode,
            String versionName,
            Class<?> photoViewerClass,
            Class<?> mediaControllerClass,
            Class<?> messageObjectClass,
            Class<?> videoPlayerClass,
            Class<?> musicPlayerServiceClass,
            Class<?> pipRoundVideoViewClass,
            Class<?> fileLoaderClass,
            PhotoViewerMembers photo,
            MediaControllerMembers media,
            VideoPlayerMembers player,
            MessageObjectMembers message,
            MusicServiceMembers musicService,
            PlayerUiMembers playerUi
    ) {
        this.bridge = bridge;
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.photoViewerClass = photoViewerClass;
        this.mediaControllerClass = mediaControllerClass;
        this.messageObjectClass = messageObjectClass;
        this.videoPlayerClass = videoPlayerClass;
        this.musicPlayerServiceClass = musicPlayerServiceClass;
        this.pipRoundVideoViewClass = pipRoundVideoViewClass;
        this.fileLoaderClass = fileLoaderClass;

        this.photo = photo;
        this.media = media;
        this.player = player;
        this.message = message;
        this.musicService = musicService;
        this.playerUi = playerUi;

        this.messagesControllerClass = bridge.loadClass("org.telegram.messenger.MessagesController");
        this.messagesControllerGetInstance = bridge.findMethod(messagesControllerClass, "getInstance", 1, m ->
                Modifier.isStatic(m.getModifiers()) && m.getParameterTypes()[0] == int.class);
        this.getPeerName = bridge.findMethod(messagesControllerClass, "getPeerName", 1, m ->
                m.getParameterTypes()[0] == long.class);

        this.tl = new TlMembers(bridge);
        Class<?> peerClass = tl.peerId != null ? tl.peerId.getType() : null;
        this.dialogObjectClass = bridge.loadClass("org.telegram.messenger.DialogObject");
        this.getPeerDialogId = bridge.findMethod(dialogObjectClass, "getPeerDialogId", 1, m ->
                Modifier.isStatic(m.getModifiers()) && m.getReturnType() == long.class
                        && (peerClass != null
                        ? m.getParameterTypes()[0] == peerClass
                        : m.getParameterTypes()[0].getName().endsWith("$Peer")));

        this.userConfigClass = bridge.loadClass("org.telegram.messenger.UserConfig");
        this.userConfigGetInstance = bridge.findMethod(userConfigClass, "getInstance", 1, m ->
                Modifier.isStatic(m.getModifiers()) && m.getParameterTypes()[0] == int.class);
        this.getClientUserId = bridge.findMethod(userConfigClass, "getClientUserId", 0);

        this.applicationContextField = bridge.findField(bridge.loadClass(NagramDexProfile.KEY_AL), "applicationContext");
        this.processApplication = currentApplication();
        this.fileLoaderGetInstance = bridge.findMethod(fileLoaderClass, "getInstance", 1, m ->
                Modifier.isStatic(m.getModifiers()) && m.getParameterTypes()[0] == int.class);
        this.cancelLoadFileByDocument = bridge.findMethod(fileLoaderClass, "cancelLoadFile", 1, m ->
                m.getParameterTypes()[0].getName().endsWith("$Document"));
        this.setLoadingVideoForPlayer = bridge.findMethod(fileLoaderClass, "setLoadingVideoForPlayer", 2, m -> {
            Class<?>[] p = m.getParameterTypes();
            return p[0].getName().endsWith("$Document") && p[1] == boolean.class;
        });
        this.fileLoaderGetClosestPhotoSize = bridge.findMethod(fileLoaderClass, "getClosestPhotoSizeWithSize", 2);
    }

    static HostProfile discover(String packageName, ClassLoader classLoader, NagramDexProfile nagramDex,
                                HostBridge.Logger logger) {
        HostBridge bridge = new HostBridge(classLoader, logger);
        if (usesDexKit(packageName)) {
            if (nagramDex == null || !NagramDexProfile.hasMinimumCore(nagramDex)) {
                logger.log("DexKit 核心类解析失败，停止安装 Hook", null);
                return null;
            }
            bridge.bindClasses(nagramDex.classes);
            bridge.bindMemberAliases(NagramNames.build(nagramDex));
        }

        Class<?> buildConfig = bridge.loadClass("org.telegram.messenger.BuildConfig");
        Class<?> photoViewer = bridge.loadClass("org.telegram.ui.PhotoViewer");
        Class<?> mediaController = bridge.loadClass("org.telegram.messenger.MediaController");

        if (photoViewer == null || mediaController == null || (buildConfig == null && nagramDex == null)) {
            logger.log("宿主必需类不存在，停止安装 Hook", null);
            return null;
        }

        int code = -1;
        String name = null;
        if (buildConfig != null) {
            for (String field : new String[]{"VERSION_CODE", "OFFICIAL_VERSION_CODE"}) {
                Object val = bridge.getStaticField(buildConfig, field);
                if (val instanceof Number) {
                    code = ((Number) val).intValue();
                    break;
                }
            }
            for (String field : new String[]{"VERSION_NAME", "OFFICIAL_VERSION_NAME"}) {
                Object val = bridge.getStaticField(buildConfig, field);
                if (val instanceof String) {
                    name = (String) val;
                    break;
                }
            }
        }
        if (code < 0 || name == null) {
            PackageInfo pkgInfo = readPackageInfoQuietly(packageName);
            if (pkgInfo != null) {
                if (code < 0) code = readPackageVersionCode(pkgInfo);
                if (name == null) name = pkgInfo.versionName;
            }
        }
        if (code < 0) code = 0;
        if (name == null) name = nagramDex != null ? "R8" : "unknown";

        Class<?> messageObject = bridge.loadClass("org.telegram.messenger.MessageObject");
        PhotoViewerMembers photoMembers = new PhotoViewerMembers(bridge, photoViewer, nagramDex);
        Class<?> videoPlayer = photoMembers.videoPlayerField != null
                ? photoMembers.videoPlayerField.getType()
                : bridge.loadClass("org.telegram.ui.Components.VideoPlayer");

        MediaControllerMembers media = new MediaControllerMembers(bridge, mediaController);
        if (media.getInstance == null) {
            logger.log("找不到 MediaController.getInstance()，停止安装 Hook", null);
            return null;
        }

        Class<?> musicPlayerService = bridge.loadClass("org.telegram.messenger.MusicPlayerService");
        Class<?> pipRoundVideoView = bridge.loadClass("org.telegram.ui.Components.PipRoundVideoView");
        Class<?> fileLoader = bridge.loadClass("org.telegram.messenger.FileLoader");
        Class<?> contextView = bridge.loadClass("org.telegram.ui.Components.FragmentContextView");
        Class<?> audioPlayerAlert = bridge.loadClass("org.telegram.ui.Components.AudioPlayerAlert");

        return new HostProfile(
                bridge,
                code,
                name,
                photoViewer,
                mediaController,
                messageObject,
                videoPlayer,
                musicPlayerService,
                pipRoundVideoView,
                fileLoader,
                photoMembers,
                media,
                new VideoPlayerMembers(bridge, videoPlayer),
                new MessageObjectMembers(bridge, messageObject),
                new MusicServiceMembers(bridge, musicPlayerService),
                new PlayerUiMembers(bridge, contextView, audioPlayerAlert)
        );
    }

    private static Context currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            return app instanceof Context ? (Context) app : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static PackageInfo readPackageInfoQuietly(String packageName) {
        Context app = currentApplication();
        if (app == null || packageName == null) return null;
        try {
            return app.getPackageManager().getPackageInfo(packageName, 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static int readPackageVersionCode(PackageInfo info) {
        return info.versionCode;
    }

    int getSelectedAccount() {
        Object val = bridge.getStaticField(userConfigClass, "selectedAccount");
        return (val instanceof Number) ? ((Number) val).intValue() : 0;
    }

    long clientUserId(int account) {
        Object config = bridge.invoke(null, userConfigGetInstance, account);
        if (config == null) return 0L;
        Object val = bridge.invoke(config, getClientUserId);
        return (val instanceof Number) ? ((Number) val).longValue() : 0L;
    }

    Context getAppContext() {
        Object val = bridge.getStaticField(applicationContextField);
        return val instanceof Context ? (Context) val : processApplication;
    }

    boolean hasCompleteNativeTimerUi() {
        return photo.nativeBackgroundStart != null && photo.nativeTimerItemField != null;
    }

    boolean canInjectTimerMenu() {
        return photo.setParentActivity != null && (photo.getParentActivity != null || photo.parentActivityField != null)
                && photo.addVideoMenuItem != null;
    }

    boolean canManualInjectVideoPlayer() {
        return media.mcVideoPlayerDelegateClass != null
                && media.playingMessageField != null
                && media.videoPlayerField != null
                && media.playerNumField != null;
    }

    boolean canStartBackgroundPlayback() {
        return media.getInstance != null
                && (media.injectVideoPlayer != null || canManualInjectVideoPlayer())
                && photo.closePhoto != null
                && photo.videoPlayerField != null
                && (player.setDelegate != null || player.delegateField != null)
                && musicPlayerServiceClass != null;
    }

    boolean canManagePlaylist() {
        return media.playlistField != null && media.playlistMapField != null && media.currentPlaylistNumField != null;
    }

    boolean canDressNotification() {
        return message.isMusic != null && musicService.createNotification != null;
    }

    boolean setVideoPlayerDelegate(Object videoPlayer, Object delegate) {
        if (videoPlayer == null) return false;
        if (player.setDelegate != null) {
            return bridge.invokeVoid(videoPlayer, player.setDelegate, delegate);
        }
        return player.delegateField != null && bridge.setField(videoPlayer, player.delegateField, delegate);
    }

    Object getVideoPlayerDelegate(Object videoPlayer) {
        return bridge.getField(videoPlayer, player.delegateField);
    }

    void resetGoingToShowMessage(Object controller) {
        if (controller == null) return;
        if (media.resetGoingToShowMessageObject != null) {
            bridge.invoke(controller, media.resetGoingToShowMessageObject);
        } else if (media.goingToShowMessageField != null) {
            bridge.setField(controller, media.goingToShowMessageField, null);
        }
    }

    String peerName(int account, long peerId) {
        if (peerId == 0L) return null;
        Object controller = bridge.invoke(null, messagesControllerGetInstance, account);
        if (controller == null) return null;
        Object val = bridge.invoke(controller, getPeerName, peerId);
        if (val instanceof String && !((String) val).trim().isEmpty()) {
            return (String) val;
        }
        return null;
    }

    String peerNameOf(int account, Object peer) {
        if (peer == null) return null;
        Object val = bridge.invoke(null, getPeerDialogId, peer);
        if (!(val instanceof Number)) return null;
        return peerName(account, ((Number) val).longValue());
    }

    Object mediaController() {
        return bridge.invoke(null, media.getInstance);
    }

    Object playerOf(Object photoViewer) {
        if (photoViewer == null) return null;
        Object p = bridge.invoke(photoViewer, photo.getVideoPlayer);
        if (p != null) return p;
        return bridge.getField(photoViewer, photo.videoPlayerField);
    }

    Object messageOf(Object photoViewer) {
        if (photoViewer == null) return null;
        Object m = bridge.invoke(photoViewer, photo.getCurrentMessageObject);
        if (m != null) return m;
        return bridge.getField(photoViewer, photo.currentMessageField);
    }

    boolean isPhotoVisible(Object photoViewer) {
        if (photoViewer == null) return false;
        Object val = bridge.invoke(photoViewer, photo.isVisible);
        if (val instanceof Boolean) return (Boolean) val;
        Object field = bridge.getField(photoViewer, photo.isVisibleField);
        return Boolean.TRUE.equals(field);
    }

    int playbackStateOf(Object videoPlayer) {
        if (videoPlayer == null) return -1;
        Object val = bridge.invoke(videoPlayer, player.getPlaybackState);
        if (val instanceof Number) return ((Number) val).intValue();
        Object exo = bridge.getField(videoPlayer, player.exoPlayerField);
        if (exo != null && player.exoGetPlaybackState != null) {
            Object exoVal = bridge.invoke(exo, player.exoGetPlaybackState);
            if (exoVal instanceof Number) return ((Number) exoVal).intValue();
        }
        Object fallback = bridge.getField(videoPlayer, player.playbackStateField);
        return (fallback instanceof Number) ? ((Number) fallback).intValue() : -1;
    }

    float playbackSpeedOf(Object videoPlayer) {
        Object speed = bridge.invoke(videoPlayer, player.getPlaybackSpeed);
        if (!(speed instanceof Float)) {
            Object exo = bridge.getField(videoPlayer, player.exoPlayerField);
            Object parameters = bridge.invoke(exo, player.exoGetPlaybackParameters);
            speed = bridge.getField(parameters, "speed");
        }
        float value = speed instanceof Float ? (Float) speed : Float.NaN;
        return value > 0 && Float.isFinite(value) ? value : Float.NaN;
    }

    boolean playWhenReadyOf(Object videoPlayer) {
        if (videoPlayer == null) return false;
        Object val = bridge.invoke(videoPlayer, player.getPlayWhenReady);
        if (val instanceof Boolean) return (Boolean) val;
        Object exo = bridge.getField(videoPlayer, player.exoPlayerField);
        if (exo != null && player.exoGetPlayWhenReady != null) {
            Object exoVal = bridge.invoke(exo, player.exoGetPlayWhenReady);
            if (exoVal instanceof Boolean) return (Boolean) exoVal;
        }
        Object fallback = bridge.getField(videoPlayer, player.playWhenReadyField);
        return Boolean.TRUE.equals(fallback);
    }

    long dialogIdOf(Object messageObject) {
        if (messageObject == null) return 0L;
        Object val = bridge.invoke(messageObject, message.getDialogId);
        if (!(val instanceof Number) && message.getDialogIdFromOwner != null) {
            val = bridge.invoke(null, message.getDialogIdFromOwner, bridge.getField(messageObject, message.messageOwnerField));
        }
        return (val instanceof Number) ? ((Number) val).longValue() : 0L;
    }

    int messageIdOf(Object messageObject) {
        if (messageObject == null) return 0;
        Object val = bridge.invoke(messageObject, message.getId);
        return (val instanceof Number) ? ((Number) val).intValue() : 0;
    }

    boolean isVideoMessage(Object messageObject) {
        if (messageObject == null) return false;
        if (!isVideoIgnoringMask(messageObject)) return false;
        Object isLive = bridge.invoke(messageObject, message.isLivePhoto);
        if (Boolean.TRUE.equals(isLive)) return false;
        Object isRound = bridge.invoke(messageObject, message.isRoundVideo);
        return !Boolean.TRUE.equals(isRound);
    }

    private boolean isVideoIgnoringMask(Object messageObject) {
        Object owner = bridge.getField(messageObject, message.messageOwnerField);
        if (owner != null) {
            // The playback bar masks the raw owner only after identifying it as a video.
            if (Boolean.FALSE.equals(MessageIdentityMask.resolve(owner, MessageIdentityMask.Kind.VIDEO))) {
                return true;
            }
            Object val = bridge.invoke(null, message.isVideoMessageStatic, owner);
            if (val instanceof Boolean) return (Boolean) val;
        }
        Object val = bridge.invoke(messageObject, message.isVideo);
        return Boolean.TRUE.equals(val);
    }

    StartupChecks bindingChecks() {
        StartupChecks checks = new StartupChecks();
        checks.record("ApplicationLoader.applicationContext", applicationContextField != null
                && Modifier.isStatic(applicationContextField.getModifiers())
                && Context.class.isAssignableFrom(applicationContextField.getType()));
        checks.record("PhotoViewer.getInstance", photo.getInstance != null);
        checks.record("PhotoViewer.setParentActivity", photo.setParentActivity != null);
        checks.record("PhotoViewer.parentActivity", photo.getParentActivity != null || photo.parentActivityField != null);
        checks.record("PhotoViewer.isVisible", photo.isVisible != null || photo.isVisibleField != null);
        checks.record("PhotoViewer.currentMessage", photo.getCurrentMessageObject != null || photo.currentMessageField != null);
        checks.record("PhotoViewer.videoItem", photo.videoItemField != null);
        checks.record("ActionBarMenuItem.addSubItem", photo.addVideoMenuItem != null);
        checks.record("PhotoViewer.videoPlayer", photo.videoPlayerField != null);
        checks.record("PhotoViewer.closePhoto", photo.closePhoto != null);
        checks.record("PhotoViewer.imagesArr", photo.imagesArrField != null);
        checks.record("MediaController.injectVideoPlayer", media.injectVideoPlayer != null || canManualInjectVideoPlayer());
        checks.record("MediaController.cleanupPlayer/4", media.cleanupPlayer4 != null);
        checks.record("MediaController.playMessage", media.playMessage != null);
        checks.record("MediaController.playNextMessage", media.playNextMessage != null);
        checks.record("MediaController.playPreviousMessage", media.playPreviousMessage != null);
        checks.record("MediaController.pauseMessage", media.pauseMessage != null);
        checks.record("MediaController.playingMessage", media.getPlayingMessageObject != null || media.playingMessageField != null);
        checks.record("MediaController.videoPlayer", media.videoPlayerField != null);
        checks.record("MediaController.audioPlayer", media.audioPlayerField != null);
        checks.record("MediaController.isPaused", media.isPausedField != null);
        checks.record("MediaController.getProgressMs", media.getProgressMs != null);
        checks.record("MediaController.seekToProgress", media.seekToProgress != null);
        checks.record("MediaController.updateVideoState", media.updateVideoState != null);
        checks.record("MediaController.canStartMusicPlayerService", media.canStartMusicPlayerService != null);
        checks.record("MediaController.playlist", media.playlistField != null);
        checks.record("MediaController.playlistMap", media.playlistMapField != null);
        checks.record("MediaController.currentPlaylistNum", media.currentPlaylistNumField != null);
        checks.record("MediaController.pipRoundVideoView", media.pipRoundVideoViewField != null);
        checks.record("roundPip.close", media.closeOverlay != null);
        checks.record("VideoPlayer.setStreamType", player.setStreamType != null);
        checks.record("VideoPlayer.isPlaying", player.isPlaying != null);
        checks.record("VideoPlayer.pause", player.pause != null);
        checks.record("VideoPlayer.getPlaybackState", player.getPlaybackState != null || player.playbackStateField != null
                || (player.exoPlayerField != null && player.exoGetPlaybackState != null));
        checks.record("VideoPlayer.getDuration", player.getDuration != null);
        checks.record("VideoPlayer.getCurrentPosition", player.getCurrentPosition != null);
        checks.record("VideoPlayer.seekTo", player.seekTo != null);
        checks.record("FragmentContextView.subtitle.setText", playerUi.miniPlayerSetText != null);
        checks.record("LaunchActivity.instance", playerUi.launchActivityInstanceField != null);
        checks.record("VideoPlayer.setDelegate", player.setDelegate != null || player.delegateField != null);
        checks.record("PipRoundVideoView", pipRoundVideoViewClass != null);
        checks.record("MusicPlayerService", musicPlayerServiceClass != null);
        checks.record("MessageObject.isMusic", message.isMusic != null);
        checks.record("MessageObject.isVideo", message.isVideo != null);
        checks.record("MessageObject.isRoundVideo", message.isRoundVideo != null);
        checks.record("MessageObject.getDocument", message.getDocument != null);
        checks.record("MessageObject.currentAccount", message.currentAccountField != null);
        checks.record("MessageObject.getId", message.getId != null);
        checks.record("MessageObject.getDialogId", message.getDialogId != null
                || (message.messageOwnerField != null && message.getDialogIdFromOwner != null));
        checks.record("MusicPlayerService.createNotification", musicService.createNotification != null);
        checks.record("MusicPlayerService.updatePlaybackState", musicService.updatePlaybackState != null);
        checks.record("MessagesController.getPeerName", getPeerName != null);
        checks.record("MessageObject.isVideoMessage(static)", message.isVideoMessageStatic != null);
        checks.record("DialogObject.getPeerDialogId", getPeerDialogId != null);
        checks.record("TLRPC.Message.fwd_from", tl.fwdFrom != null);

        return checks;
    }

}
