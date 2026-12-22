package com.shitianyaa.nagramx.videotimer;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;

import com.shitianyaa.nagramx.videotimer.core.Xp;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.HookBuilder;
import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedInterface.Hooker;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.*;
import java.util.*;

/** Executes production Hookers against the original host's cleanup/playlist contract.
 * This verifies module decisions, not ART interception or Android UI rendering. */
final class HookRegressionTest {
    static HookRegressionTest current;
    private final Map<Executable, Hooker> registered = new HashMap<>();
    private final Set<Executable> proceeding = new HashSet<>();
    private final NagramXHooks hooks;
    private final NagramXHooks.InstallResult installResult;
    private final VideoBackgroundSession session;
    private final HostProfile host;
    private final MediaController controller = new MediaController();

    private HookRegressionTest() throws Exception {
        this(false);
    }

    private HookRegressionTest(boolean installAllHooks) throws Exception {
        this(installAllHooks, false);
    }

    private HookRegressionTest(boolean installAllHooks, boolean r8Host) throws Exception {
        this(installAllHooks, r8Host, null);
    }

    private HookRegressionTest(boolean installAllHooks, boolean r8Host, String rejectedHook) throws Exception {
        this(installAllHooks, r8Host, rejectedHook, true);
    }

    private HookRegressionTest(boolean installAllHooks, boolean r8Host, String rejectedHook, boolean bindClose) throws Exception {
        current = this;
        MediaController.instance = controller;
        PhotoViewer.instance = new PhotoViewer();
        HostBridge bridge = new HostBridge(getClass().getClassLoader(), (m, t) -> {});
        Map<String, String> classes = new HashMap<>();
        classes.put(NagramDexProfile.KEY_CA, ChatActivity.class.getName());
        if (installAllHooks) {
            classes.put(NagramDexProfile.KEY_PMC, PlatformMediaCallback.class.getName());
        }
        Map<String, NagramDexProfile.MethodSpec> methods = new HashMap<>();
        Map<String, NagramDexProfile.FieldSpec> fields = new HashMap<>();
        Class<?> barClass = r8Host ? R8PlaybackBar.class : ContextView.class;
        classes.put(NagramDexProfile.KEY_APC, ThumbnailCell.class.getName());
        classes.put(NagramDexProfile.KEY_IL, (r8Host ? R8ThumbnailLoader.class : ThumbnailLoader.class).getName());
        if (r8Host) {
            classes.put(NagramDexProfile.KEY_AL, ObfuscatedApplication.class.getName());
            fields.put("al.context", new NagramDexProfile.FieldSpec(
                    ObfuscatedApplication.class.getName(), "b", android.content.Context.class.getName()));
            methods.put("mc.getProgressMs", methodSpec(MediaController.class, "B", MessageObject.class.getName()));
            classes.put(NagramDexProfile.KEY_PRVV, ModernPip.class.getName());
            methods.put("mc.showRoundPip", methodSpec(MediaController.class, "w0", Bitmap.class.getName()));
            if (bindClose) methods.put("prvv.close", methodSpec(ModernPip.class, "b"));
            fields.put("mc.pipRoundVideoView", new NagramDexProfile.FieldSpec(
                    MediaController.class.getName(), "I0", ModernPip.class.getName()));
            classes.put(NagramDexProfile.KEY_FCV, barClass.getName());
            classes.put(NagramDexProfile.KEY_FCV_CLICK, R8PlaybackBar.Click.class.getName());
            classes.put(NagramDexProfile.KEY_FCV_SPEED, R8PlaybackBar.Speed.class.getName());
            classes.put(NagramDexProfile.KEY_PV_PROVIDER_INTERFACE, R8PhotoProvider.class.getName());
            methods.put("fcv.checkPlayer", methodSpec(barClass, "g", "boolean"));
            methods.put("il.getStrippedPhotoBitmap", methodSpec(R8ThumbnailLoader.class, "loadStripped",
                    String.class.getName(), byte[].class.getName()));
            methods.put("fcvSpeed.onItemClick", methodSpec(R8PlaybackBar.Speed.class, "i", "int"));
            methods.put("pv.chooseSpeed", methodSpec(PhotoViewer.class, "w", "boolean", "boolean", "float"));
            methods.put("mc.seekToProgress", methodSpec(MediaController.class, "k0", MessageObject.class.getName(), "float"));
            methods.put(NagramDexProfile.PROVIDER_TRUE_PREFIX + "0", methodSpec(R8PhotoProvider.class, "J"));
            methods.put(NagramDexProfile.PROVIDER_MINUS_ONE_PREFIX + "1", methodSpec(R8PhotoProvider.class, "y"));
            fields.put("fcv.currentStyle", new NagramDexProfile.FieldSpec(barClass.getName(), "U", "int"));
            fields.put("fcv.isLocation", new NagramDexProfile.FieldSpec(barClass.getName(), "o0", "boolean"));
            fields.put("fcv.isMusic", new NagramDexProfile.FieldSpec(barClass.getName(), "W", "boolean"));
            fields.put("fcvSpeed.contextView", new NagramDexProfile.FieldSpec(
                    R8PlaybackBar.Speed.class.getName(), "a", barClass.getName()));
        }
        methods.put("ca.updateTextureViewPosition", methodSpec(ChatActivity.class, "Xd", "boolean", "boolean"));
        NagramDexProfile dexProfile = new NagramDexProfile(classes, methods, fields);
        bridge.bindClasses(classes);
        bridge.bindMemberAliases(NagramNames.build(dexProfile));
        Class<?> musicService = installAllHooks ? PlatformMusicService.class : null;
        Constructor<?> ctor = HostProfile.class.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        host = (HostProfile) ctor.newInstance(bridge, 1260, "12.9.2-4335a2e",
                PhotoViewer.class, MediaController.class, MessageObject.class, VideoPlayer.class,
                musicService, null, FileLoader.class, new PhotoViewerMembers(bridge, PhotoViewer.class, r8Host ? dexProfile : null),
                new MediaControllerMembers(bridge, MediaController.class),
                new VideoPlayerMembers(bridge, VideoPlayer.class),
                new MessageObjectMembers(bridge, MessageObject.class),
                new MusicServiceMembers(bridge, musicService), new PlayerUiMembers(bridge, barClass, null));
        XposedModule module = new XposedModule() {};
        module.attachFramework((XposedInterface) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{XposedInterface.class}, (p, m, a) -> {
                    if (m.getName().equals("hook")) {
                        Executable target = (Executable) a[0];
                        return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{HookBuilder.class},
                                (builder, op, args) -> {
                                    if (op.getName().equals("intercept")) {
                                        if (target.getName().equals(rejectedHook)) return null;
                                        Hooker hooker = (Hooker) args[0];
                                        registered.put(target, hooker);
                                        return Proxy.newProxyInstance(getClass().getClassLoader(),
                                                new Class<?>[]{HookHandle.class}, (handle, action, parameters) -> {
                                                    if (action.getName().equals("unhook")) registered.remove(target, hooker);
                                                    return null;
                                                });
                                    }
                                    return builder;
                                });
                    }
                    return null;
                }), () -> {});
        Xp.bind(module);
        hooks = new NagramXHooks(module, host);
        Field field = NagramXHooks.class.getDeclaredField("session");
        field.setAccessible(true);
        session = (VideoBackgroundSession) field.get(hooks);
        if (installAllHooks) {
            installResult = hooks.install();
            if (rejectedHook == null) {
                TestMain.check("正常启动可以安装视频 Hook", installResult != NagramXHooks.InstallResult.FAILED);
            }
            return;
        }
        installResult = null;
        for (String name : new String[]{"hookPhotoViewerClose", "hookPhotoViewerState", "hookPlaylistPreservation", "hookSessionTeardown", "hookDownloadCancel", "hookChatActivityGuards"}) {
            Method installer = NagramXHooks.class.getDeclaredMethod(name);
            installer.setAccessible(true);
            installer.invoke(hooks);
        }
    }

    Object call(Object instance, String name, Class<?>[] types, Object... args) throws Throwable {
        return call(instance.getClass().getDeclaredMethod(name, types), instance, args);
    }

    private static NagramDexProfile.MethodSpec methodSpec(Class<?> type, String name, String... params) {
        return NagramAliasTest.methodSpec(type, name, Arrays.asList(params));
    }

    Object callStatic(Class<?> owner, String name, Class<?>[] types, Object... args) throws Throwable {
        return call(owner.getDeclaredMethod(name, types), null, args);
    }

    private Object call(Method method, Object instance, Object... args) throws Throwable {
        method.setAccessible(true);
        Hooker hook = registered.get(method);
        if (hook == null) return proceed(method, instance, args);
        Chain chain = (Chain) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Chain.class},
                (p, m, a) -> {
                    switch (m.getName()) {
                        case "getExecutable": return method;
                        case "getThisObject": return instance;
                        case "getArgs": return Arrays.asList(args);
                        case "getArg": return args[(Integer) a[0]];
                        case "proceed": return proceed(method, instance, a == null ? args : (Object[]) a[0]);
                        default: throw new UnsupportedOperationException(m.getName());
                    }
                });
        return hook.intercept(chain);
    }

    private Object proceed(Method method, Object instance, Object[] args) throws Throwable {
        proceeding.add(method);
        try { return method.invoke(instance, args); }
        catch (InvocationTargetException e) { throw e.getCause(); }
        finally { proceeding.remove(method); }
    }

    boolean isProceeding(String name, int count) {
        for (Executable method : proceeding) {
            if (method.getName().equals(name) && method.getParameterCount() == count) return true;
        }
        return false;
    }

    private void start(MessageObject first, MessageObject second) {
        controller.videoPlayer = new VideoPlayer();
        controller.playingMessageObject = first;
        controller.playlist.add(first);
        controller.playlist.add(second);
        controller.playlistMap.put(first.getId(), first);
        controller.playlistMap.put(second.getId(), second);
        session.markBackgroundActive(true);
        session.arm(VideoBackgroundSession.MODE_DURATION, 10, first.getId());
    }

    private void verifyR8PlaybackBarAndReturn() throws Throwable {
        MessageObject first = new MessageObject(21);
        MessageObject second = new MessageObject(22);
        start(first, second);
        R8PlaybackBar chatBar = allocate(R8PlaybackBar.class);
        R8PlaybackBar dialogsBar = allocate(R8PlaybackBar.class);
        R8PlaybackBar locationBar = allocate(R8PlaybackBar.class);
        locationBar.o0 = true;
        Class<?>[] createFlag = {boolean.class};
        call(chatBar, "g", createFlag, false);
        call(dialogsBar, "g", createFlag, true);
        call(locationBar, "g", createFlag, true);
        TestMain.check("R8 聊天与会话列表在重新检查时保留后台视频横栏",
                chatBar.playerShown && dialogsBar.playerShown && !locationBar.playerShown);
        TestMain.check("静态视频判断在播放条之外仍返回真",
                Boolean.TRUE.equals(callStatic(MessageObject.class, "isVideoMessage",
                        new Class<?>[]{OriginalTl.Message.class}, first.messageOwner)));

        chatBar.W = true;
        call(new R8PlaybackBar.Speed(chatBar), "i", new Class<?>[]{int.class}, 2);
        TestMain.check("R8 顶栏调速从持有 View 的监听器接管",
                chatBar.W && controller.videoSpeed == 1.5f && controller.musicSpeed == 1f);

        attachLaunchActivity();
        R8PlaybackBar.Click listener = new R8PlaybackBar.Click(chatBar);
        call(listener, "onClick", new Class<?>[]{View.class}, allocate(View.class));
        TestMain.check("子控件点击继续交给原生监听器", listener.hostClicks == 1);
        call(listener, "onClick", new Class<?>[]{View.class}, chatBar);
        TestMain.check("独立监听器使用实际被点击的横栏", listener.hostClicks == 1);
        android.os.Handler.runReopen();
        TestMain.check("R8 列表重载用接口 provider 打开当前视频并保留队列",
                PhotoViewer.instance.currentMessageObject == first && PhotoViewer.instance.imagesArr.size() == 2);
        TestMain.check("R8 全屏接管恢复当前速度并同步原生倍速菜单",
                PhotoViewer.instance.videoPlayer.speed == 1.5f && PhotoViewer.instance.shownVideoSpeed == 1.5f);
    }

    private void attachLaunchActivity() throws ReflectiveOperationException {
        ActivityHolder.instance = allocate(android.app.Activity.class);
        Field activity = PlayerUiMembers.class.getDeclaredField("launchActivityInstanceField");
        activity.setAccessible(true);
        activity.set(host.playerUi, ActivityHolder.class.getDeclaredField("instance"));
    }

    private static <T> T allocate(Class<T> type) throws ReflectiveOperationException {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeClass.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return type.cast(unsafeClass.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), type));
    }

    private void verifyListenQueue() throws Throwable {
        MessageObject currentVideo = new MessageObject(15);
        MessageObject olderVideo = new MessageObject(8);
        MessageObject newerVideo = new MessageObject(22);
        MessageObject anotherChat = new MessageObject(24);
        anotherChat.dialogId = 12;
        MessageObject anotherAccount = new MessageObject(26);
        anotherAccount.currentAccount = 1;
        MessageObject hidden = new MessageObject(18);
        hidden.hiddenSensitive = true;
        start(currentVideo, olderVideo);

        Field listenField = NagramXHooks.class.getDeclaredField("listen");
        listenField.setAccessible(true);
        ListenVideoAgent listen = (ListenVideoAgent) listenField.get(hooks);
        Field origin = ListenVideoAgent.class.getDeclaredField("origin");
        origin.setAccessible(true);
        origin.set(listen, currentVideo);
        Method merge = ListenVideoAgent.class.getDeclaredMethod("merge", List.class);
        merge.setAccessible(true);
        merge.invoke(listen, Arrays.asList(anotherChat, anotherAccount, hidden, newerVideo,
                olderVideo, currentVideo, new MessageObject(8)));

        TestMain.check("听视频队列按消息排序且只收录当前账号和会话的可播放视频",
                listen.queue().equals(Arrays.asList(newerVideo, currentVideo, olderVideo)));
        TestMain.check("拒绝切换到其他账号、聊天或隐藏视频",
                !listen.select(anotherAccount) && !listen.select(anotherChat) && !listen.select(hidden));
        listen.skip(true);
        TestMain.check("听视频下一条切换到更新的视频", controller.playingMessageObject == newerVideo);
        listen.skip(true);
        TestMain.check("同一会话最后一条不跳到其他视频", controller.playingMessageObject == newerVideo);
        listen.skip(false);
        TestMain.check("听视频上一条回到原视频", controller.playingMessageObject == currentVideo);
        MessageObject failedVideo = new MessageObject(17);
        failedVideo.startWithoutPlayer = true;
        merge.invoke(listen, Collections.singletonList(failedVideo));
        controller.videoPlayer.position = 18_000;
        controller.isPaused = true;
        TestMain.check("宿主接受换条但没有留下播放会话时反馈失败", !listen.skip(true));
        TestMain.check("换条失败恢复原视频、进度和暂停",
                listen.current() == currentVideo && controller.videoPlayer.position == 18_000 && controller.isPaused);
        VideoPlayer oldTrack = controller.videoPlayer;
        controller.cleanupOnTrackNotification = true;
        TestMain.check("再次点击下一条可以越过本次启动失败的条目",
                listen.skip(true) && listen.current() == newerVideo);
        TestMain.check("换条仍释放旧播放器，聊天页同步通知不释放新播放器",
                oldTrack.released && controller.videoPlayer != null && !controller.videoPlayer.released);
        olderVideo.waitForDownload = true;
        listen.skip(false);
        TestMain.check("未下载完的视频换条成功并等待宿主下载",
                listen.skip(false) && listen.current() == olderVideo && listen.isDownloading()
                        && controller.videoPlayer == null && session.isBackgroundActive() && session.isArmed());
        olderVideo.waitForDownload = false;
        call(controller, "playMessage", new Class<?>[]{MessageObject.class, boolean.class}, olderVideo, false);
        TestMain.check("宿主下载完成重入播放后保留视频队列",
                listen.current() == olderVideo && !listen.isDownloading()
                        && controller.videoPlayer != null && listen.canSkip(true));
        controller.cleanupOnTrackNotification = false;
        listen.skip(true);
        TestMain.check("听视频页显示已设置的定时剩余时间", "10:00".equals(listen.timerStatus(null)));
        session.disarm();
        TestMain.check("取消定时后听视频页清空倒计时", listen.timerStatus(null).isEmpty());

        Method miniPlayerInstaller = NagramXHooks.class.getDeclaredMethod("hookMiniPlayer");
        miniPlayerInstaller.setAccessible(true);
        miniPlayerInstaller.invoke(hooks);
        ContextView mini = new ContextView(false);
        call(mini, "lambda$createPlaybackSpeedButton$0", new Class<?>[]{float.class}, 1.5f);
        TestMain.check("顶部迷你栏调速同步到详情与后台播放器",
                listen.speed() == 1.5f && controller.videoPlayer.speed == 1.5f);
        TestMain.check("后台视频调速保留音乐倍速和宿主栏样式", controller.musicSpeed == 1f && mini.isMusic);
        listen.setSpeed(2f);
        call(mini, "updatePlaybackButton", new Class<?>[]{boolean.class}, false);
        TestMain.check("详情调速后顶部迷你栏同步", mini.shownSpeed == 2f);
        listen.setSpeed(1f);
        currentVideo.music = true;
        call(mini, "lambda$createPlaybackSpeedButton$0", new Class<?>[]{float.class}, 2f);
        TestMain.check("普通音乐使用自己的倍速设置", controller.musicSpeed == 2f && listen.speed() == 1f);
        currentVideo.music = false;
        List<Boolean> pageResults = new ArrayList<>();
        listen.loadMore(pageResults::add);
        TestMain.check("共享媒体接口不可用时反馈加载失败，允许列表恢复重试",
                pageResults.equals(Collections.singletonList(false)) && !listen.isLoadingMedia());
    }

    private void verifyListenSeek(boolean voidSeek) throws Throwable {
        MessageObject first = new MessageObject(15);
        MessageObject second = new MessageObject(16);
        start(first, second);
        Field listenField = NagramXHooks.class.getDeclaredField("listen");
        listenField.setAccessible(true);
        ListenVideoAgent listen = (ListenVideoAgent) listenField.get(hooks);
        Field origin = ListenVideoAgent.class.getDeclaredField("origin");
        origin.setAccessible(true);
        origin.set(listen, first);

        TestMain.check("绑定对应宿主的后台跳转返回类型",
                host.media.seekToProgress.getReturnType() == (voidSeek ? void.class : boolean.class));
        controller.isPaused = true;
        boolean accepted = listen.seek(first, 0.50123f);
        TestMain.check("暂停时可跳转，保留原始进度精度与暂停状态",
                accepted && controller.lastSeekFraction == 0.50123f && controller.isPaused);
        controller.rejectSeek = true;
        TestMain.check("识别宿主拒绝或调用抛出异常", !listen.seek(first, 0.9f));
        controller.rejectSeek = false;
        controller.videoPlayer.duration = MediaControllerAgent.TIME_UNSET;
        TestMain.check("播放器时间轴尚未就绪时保留显示时长并拒绝跳转",
                listen.duration() == 120_000L && !listen.seek(first, 0.9f));
        controller.videoPlayer.duration = 3_581_000L;
        controller.downloadingCurrentMessage = true;
        TestMain.check("下载期间拒绝跳转", !listen.seek(first, 0.9f));
        controller.downloadingCurrentMessage = false;
        if (!voidSeek) {
            return;
        }

        ListenVideoPage page = allocate(ListenVideoPage.class);
        Field player = ListenVideoPage.class.getDeclaredField("player");
        player.setAccessible(true);
        player.set(page, listen);
        Field handler = ListenVideoPage.class.getDeclaredField("main");
        handler.setAccessible(true);
        handler.set(page, new android.os.Handler(android.os.Looper.getMainLooper()));
        Field seeking = ListenVideoPage.class.getDeclaredField("seeking");
        seeking.setAccessible(true);
        Field deadline = ListenVideoPage.class.getDeclaredField("seekLockUntilMs");
        deadline.setAccessible(true);

        page.onSeekPressed(true);
        TestMain.check("按住进度条时绑定当前视频", seeking.get(page) == first);
        page.onSeekPressed(false);
        TestMain.check("取消拖动后释放进度条且未提交跳转",
                seeking.get(page) == null && controller.lastSeekFraction == 0.50123f);
        page.onSeekPressed(true);
        controller.playingMessageObject = second;
        page.onSeekPressed(true);
        page.onSeekDrag(true, 0.9f);
        TestMain.check("切换视频后旧手势松手不会跳转新视频", controller.lastSeekFraction == 0.50123f);
        page.onSeekPressed(false);
        page.onSeekDrag(true, 0.50321f);
        long duration = listen.duration();
        long target = Math.round(duration * (double) 0.50321f);
        Class<?>[] progressArgs = {Object.class, long.class, long.class};
        deadline.setLong(page, Long.MAX_VALUE);
        TestMain.check("长视频在旧进度滞后 20 秒时保留请求位置",
                controller.lastSeekFraction == 0.50321f
                        && Long.valueOf(target).equals(call(page, "resolveSeekAwarePosition", progressArgs,
                                second, duration, target - 20_000L)));
        TestMain.check("实际进度到达目标附近后恢复正常更新",
                Long.valueOf(target + 100L).equals(call(page, "resolveSeekAwarePosition", progressArgs,
                        second, duration, target + 100L)));

        page.onSeekDrag(true, 0.7f);
        deadline.setLong(page, 0L);
        TestMain.check("跳转等待超时后恢复实际进度",
                Long.valueOf(target).equals(call(page, "resolveSeekAwarePosition", progressArgs,
                        second, duration, target)));
    }

    private void verifyPlatformMediaSkip() throws Throwable {
        MessageObject first = new MessageObject(15);
        MessageObject older = new MessageObject(8);
        MessageObject newer = new MessageObject(22);
        start(first, older);
        Field listenField = NagramXHooks.class.getDeclaredField("listen");
        listenField.setAccessible(true);
        ListenVideoAgent listen = (ListenVideoAgent) listenField.get(hooks);
        Field origin = ListenVideoAgent.class.getDeclaredField("origin");
        origin.setAccessible(true);
        origin.set(listen, first);
        Method merge = ListenVideoAgent.class.getDeclaredMethod("merge", List.class);
        merge.setAccessible(true);
        merge.invoke(listen, Arrays.asList(older, first, newer));
        TestMain.check("正常启动注册系统媒体状态 Hook",
                registered.containsKey(MediaSession.class.getDeclaredMethod("setPlaybackState", PlaybackState.class)));
        PlatformMediaCallback shared = new PlatformMediaCallback();
        PlatformMediaCallback service = new PlatformMediaCallback();
        ListenVideoMediaActions actions = new ListenVideoMediaActions(listen);
        long play = PlaybackState.ACTION_PLAY;
        long previous = PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        long next = PlaybackState.ACTION_SKIP_TO_NEXT;
        TestMain.check("系统媒体状态补齐两个切换方向并保留播放操作",
                actions.queueActions(play) == (play | previous | next));
        TestMain.check("补齐操作只适用于两个播放会话",
                ListenVideoMediaActions.isPlaybackSession("TelegramMediaSession")
                        && ListenVideoMediaActions.isPlaybackSession("telegramAudioPlayer")
                        && !ListenVideoMediaActions.isPlaybackSession("unrelated"));
        call(shared, "onSkipToNext", new Class<?>[]{});
        TestMain.check("系统共享会话下一条使用听视频队列", controller.playingMessageObject == newer);
        TestMain.check("列表末端的系统媒体状态仅提供上一条",
                actions.queueActions(play | next) == (play | previous));
        call(service, "onSkipToPrevious", new Class<?>[]{});
        TestMain.check("系统服务会话上一条使用同一队列", controller.playingMessageObject == first);
        TestMain.check("系统切换不重复执行宿主音乐分支", shared.next == 0 && service.previous == 0);
        TestMain.check("系统切换保留当前定时", session.isArmed() && "10:00".equals(listen.timerStatus(null)));
        call(service, "onSkipToPrevious", new Class<?>[]{});
        call(service, "onSkipToPrevious", new Class<?>[]{});
        TestMain.check("系统上一条在队列边界停止且不交给音乐分支",
                controller.playingMessageObject == older && service.previous == 0);
        TestMain.check("列表开头的系统媒体状态仅提供下一条",
                actions.queueActions(play | previous) == (play | next));
        older.music = true;
        call(shared, "onSkipToNext", new Class<?>[]{});
        TestMain.check("普通音乐的系统切换透传给宿主", shared.next == 1 && controller.playingMessageObject == older);
        TestMain.check("普通音乐的系统媒体状态保留宿主操作",
                actions.queueActions(play | previous) == (play | previous));
        older.music = false;
        session.end();
        call(service, "onSkipToPrevious", new Class<?>[]{});
        TestMain.check("听视频会话外系统事件透传", service.previous == 1);
        Method leave = NagramXHooks.class.getDeclaredMethod("leaveGuard", ThreadLocal.class);
        leave.setAccessible(true);
        for (String name : new String[]{"changingTrack", "suppressCleanup"}) {
            Field field = NagramXHooks.class.getDeclaredField(name);
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            ThreadLocal<Integer> guard = (ThreadLocal<Integer>) field.get(hooks);
            try {
                guard.set(2);
                leave.invoke(null, guard);
                TestMain.check("嵌套退出保留外层保护：" + name, Integer.valueOf(1).equals(guard.get()));
                leave.invoke(null, guard);
                TestMain.check("最外层退出移除保护状态：" + name, guard.get() == null);
            } finally {
                guard.remove();
            }
        }
    }

    private List<Boolean> beginPendingHandoff(MessageObject first, MessageObject second) throws Exception {
        start(first, second);
        attachLaunchActivity();
        VideoPlayer original = controller.videoPlayer;
        PhotoViewer.instance.deferAdoption = true;
        PlayerUiAgent ui = new PlayerUiAgent(host, session, new HostStrings(host.bridge, (m, t) -> {}), (m, t) -> {});
        List<Boolean> results = new ArrayList<>();
        TestMain.check("转交开始时等待宿主接管", ui.openInFullscreen(first, results::add) && results.isEmpty()
                && PhotoViewer.instance.injectingVideoPlayer == original);
        return results;
    }

    private Object[] beginLongVideoHandoff(MessageObject selected, MessageObject adjacent) throws Exception {
        start(selected, adjacent);
        attachLaunchActivity();
        VideoPlayer player = controller.videoPlayer;
        player.position = 4_481_000L;
        player.duration = 5_434_000L;
        player.speed = 1.5f;
        player.playing = false;
        controller.isPaused = true;
        PhotoViewer.instance.deferAdoption = true;
        PlayerUiAgent ui = new PlayerUiAgent(host, session, new HostStrings(host.bridge, (m, t) -> {}), (m, t) -> {});
        List<Boolean> results = new ArrayList<>();
        TestMain.check("长视频转交开启且等待原生接管",
                ui.openInFullscreen(selected, results::add) && results.isEmpty()
                        && PhotoViewer.instance.injectingVideoPlayer == player);
        return new Object[]{player, results};
    }

    private static void verifyReturnToVideoTimeline() throws Throwable {
        MessageObject selected = new MessageObject(151);
        MessageObject shortClip = new MessageObject(152);

        HookRegressionTest reset = new HookRegressionTest();
        Object[] data = reset.beginLongVideoHandoff(selected, shortClip);
        VideoPlayer player = (VideoPlayer) data[0];
        PhotoViewer viewer = PhotoViewer.instance;
        viewer.adoptPendingPlayer();
        player.position = 12_000L;
        android.os.Handler.runPendingReopens();
        TestMain.check("同一长视频在原生接管重置进度后恢复 1:14:41",
                data[1].equals(Collections.singletonList(true)) && viewer.videoPlayer == player
                        && viewer.currentMessageObject == selected && player.position == 4_481_000L
                        && player.lastSeek == 4_481_000L && viewer.manuallyPaused && !player.playing
                        && player.speed == 1.5f);

        HookRegressionTest jumpedAhead = new HookRegressionTest();
        data = jumpedAhead.beginLongVideoHandoff(selected, shortClip);
        player = (VideoPlayer) data[0];
        viewer = PhotoViewer.instance;
        viewer.adoptPendingPlayer();
        player.position = 4_920_000L;
        android.os.Handler.runPendingReopens();
        TestMain.check("原生接管错误前跳后按实际播放头恢复，不把时间轴上的任意更大值当成功",
                data[1].equals(Collections.singletonList(true)) && viewer.videoPlayer == player
                        && player.position == 4_481_000L && player.lastSeek == 4_481_000L
                        && viewer.manuallyPaused && !player.playing);

        HookRegressionTest reused = new HookRegressionTest();
        data = reused.beginLongVideoHandoff(selected, shortClip);
        player = (VideoPlayer) data[0];
        viewer = PhotoViewer.instance;
        viewer.adoptPendingPlayer();
        player.duration = 12_000L;
        player.position = 12_000L;
        player.playing = true;
        android.os.Handler.runPendingReopens();
        TestMain.check("同一播放器已变成 12 秒时间线时拒绝接管且不改它的播放状态",
                data[1].equals(Collections.singletonList(false)) && viewer.videoPlayer == player
                        && viewer.visible && player.position == 12_000L && player.lastSeek == -1L
                        && player.playing && player.pauseCalls == 0 && viewer.closeCount == 0);

        HookRegressionTest replaced = new HookRegressionTest();
        data = replaced.beginLongVideoHandoff(selected, shortClip);
        viewer = PhotoViewer.instance;
        VideoPlayer shortPlayer = new VideoPlayer();
        shortPlayer.duration = 12_000L;
        shortPlayer.position = 12_000L;
        viewer.currentMessageObject = shortClip;
        viewer.videoPlayer = shortPlayer;
        android.os.Handler.runPendingReopens();
        TestMain.check("短视频已经由宿主打开时不接受回调、不关闭页面也不跳转短视频",
                data[1].equals(Collections.singletonList(false)) && viewer.currentMessageObject == shortClip
                        && viewer.videoPlayer == shortPlayer && viewer.visible && shortPlayer.lastSeek == -1L
                        && shortPlayer.pauseCalls == 0 && viewer.closeCount == 0);
    }

    private static void verifyCancelledHandoffs() throws Throwable {
        MessageObject first = new MessageObject(51);
        MessageObject second = new MessageObject(52);
        HookRegressionTest changed = new HookRegressionTest();
        List<Boolean> results = changed.beginPendingHandoff(first, second);
        PhotoViewer viewer = PhotoViewer.instance;
        viewer.imagesArr.clear();
        viewer.imagesArr.add(first);
        viewer.imagesArr.add(second);
        viewer.setImageIndex(1);
        VideoPlayer next = viewer.videoPlayer;
        android.os.Handler.runPendingReopens();
        TestMain.check("全屏切换视频不会被旧转交回调抢回后台", results.equals(Collections.singletonList(false))
                && viewer.currentMessageObject == second && viewer.videoPlayer == next && viewer.visible
                && viewer.injectingVideoPlayer == null && changed.controller.playingMessageObject == null
                && !changed.session.isBackgroundActive());

        HookRegressionTest stopped = new HookRegressionTest();
        results = stopped.beginPendingHandoff(first, second);
        VideoPlayer old = stopped.controller.videoPlayer;
        stopped.controller.cleanupPlayer(true, true);
        android.os.Handler.runPendingReopens();
        TestMain.check("停止后不重新注入已释放的旧播放器", results.equals(Collections.singletonList(false))
                && old.released && stopped.controller.videoPlayer == null && stopped.controller.playingMessageObject == null
                && PhotoViewer.instance.injectingVideoPlayer == null && !stopped.session.isBackgroundActive());

        HookRegressionTest cleared = new HookRegressionTest();
        cleared.controller.dropPlayerOnFullscreen = true;
        results = cleared.beginPendingHandoff(first, second);
        VideoPlayer pending = PhotoViewer.instance.injectingVideoPlayer;
        TestMain.check("原版宿主转交时已清空控制器引用",
                pending != null && cleared.controller.videoPlayer == null && cleared.controller.playingMessageObject == null);
        cleared.session.arm(VideoBackgroundSession.MODE_DURATION, 5, first.getId());
        cleared.controller.cleanupPlayer(true, true);
        TestMain.check("停止立刻撤销宿主尚未接管的播放器和旧定时",
                PhotoViewer.instance.injectingVideoPlayer == null && pending != null && !pending.playing
                        && !cleared.session.isArmed());
        android.os.Handler.runPendingReopens();
        TestMain.check("清空控制器引用后停止不会复活旧视频",
                results.equals(Collections.singletonList(false)) && cleared.controller.videoPlayer == null
                        && !cleared.session.isActive() && !cleared.session.isBackgroundActive());

        HookRegressionTest adopted = new HookRegressionTest();
        adopted.controller.dropPlayerOnFullscreen = true;
        results = adopted.beginPendingHandoff(first, second);
        VideoPlayer returning = PhotoViewer.instance.injectingVideoPlayer;
        PhotoViewer.instance.adoptPendingPlayer();
        android.os.Handler.runPendingReopens();
        TestMain.check("原版清空控制器引用后仍可正常完成全屏接管，播放不中断",
                results.equals(Collections.singletonList(true)) && PhotoViewer.instance.videoPlayer == returning
                        && returning != null && returning.playing && returning.pauseCalls == 0
                        && adopted.controller.videoPlayer == null && !adopted.session.isBackgroundActive());

        HookRegressionTest music = new HookRegressionTest();
        results = music.beginPendingHandoff(first, second);
        MessageObject song = new MessageObject(53);
        song.music = true;
        music.controller.playMessage(song, false);
        VideoPlayer activeSong = music.controller.videoPlayer;
        android.os.Handler.runPendingReopens();
        TestMain.check("切换到歌曲后保留新播放器，不关闭新会话", results.equals(Collections.singletonList(false))
                && music.controller.playingMessageObject == song && music.controller.videoPlayer == activeSong
                && activeSong != null && !activeSong.released && !music.session.isBackgroundActive());
    }

    private static void verifyStopAfterViewerAdoption(boolean r8Host) throws Throwable {
        String hostName = r8Host ? "R8：" : "原版：";
        MessageObject first = new MessageObject(54);
        MessageObject next = new MessageObject(55);

        HookRegressionTest stopped = new HookRegressionTest(false, r8Host);
        stopped.controller.dropPlayerOnFullscreen = true;
        List<Boolean> results = stopped.beginPendingHandoff(first, next);
        PhotoViewer viewer = PhotoViewer.instance;
        VideoPlayer old = viewer.injectingVideoPlayer;
        viewer.adoptPendingPlayer();
        stopped.session.arm(VideoBackgroundSession.MODE_DURATION, 5, first.getId());
        TestMain.check(hostName + "停止回归进入宿主已接管、控制器已清空、模块尚待确认的窗口",
                old != null && old.playing && viewer.videoPlayer == old && viewer.currentMessageObject == first
                        && viewer.injectingVideoPlayer == null && stopped.controller.videoPlayer == null
                        && stopped.controller.playingMessageObject == null && results.isEmpty()
                        && stopped.session.hasPendingFullscreenHandoff() && stopped.session.isArmed());
        stopped.controller.cleanupPlayer(true, true);
        TestMain.check(hostName + "停止立即暂停同一旧视频并撤销交接与旧定时",
                !old.playing && viewer.manuallyPaused && old.pauseCalls == 1
                        && !stopped.session.hasPendingFullscreenHandoff() && !stopped.session.isArmed());

        MessageObject song = new MessageObject(56);
        song.music = true;
        stopped.controller.playMessage(song, false);
        VideoPlayer songPlayer = stopped.controller.videoPlayer;
        TestMain.check(hostName + "停止后新歌已开始播放，旧回调尚未执行",
                songPlayer != null && songPlayer.playing && results.isEmpty());
        android.os.Handler.runPendingReopens();
        TestMain.check(hostName + "旧回调只报告一次取消，不复活旧视频也不停止新歌",
                results.equals(Collections.singletonList(false)) && !old.playing && old.pauseCalls == 1
                        && stopped.controller.playingMessageObject == song && stopped.controller.videoPlayer == songPlayer
                        && songPlayer != null && songPlayer.playing && !songPlayer.released);

        HookRegressionTest buffering = new HookRegressionTest(false, r8Host);
        buffering.controller.dropPlayerOnFullscreen = true;
        results = buffering.beginPendingHandoff(first, next);
        viewer = PhotoViewer.instance;
        viewer.adoptPendingPlayer();
        VideoPlayer transitioning = viewer.videoPlayer;
        transitioning.duration = MediaControllerAgent.TIME_UNSET;
        buffering.controller.cleanupPlayer(true, true);
        android.os.Handler.runPendingReopens();
        TestMain.check(hostName + "原视频交接后时长暂不可读也能立即停止",
                results.equals(Collections.singletonList(false))
                        && !transitioning.playing && transitioning.pauseCalls == 1 && viewer.manuallyPaused);

        HookRegressionTest replaced = new HookRegressionTest(false, r8Host);
        replaced.controller.dropPlayerOnFullscreen = true;
        results = replaced.beginPendingHandoff(first, next);
        viewer = PhotoViewer.instance;
        viewer.adoptPendingPlayer();
        viewer.imagesArr.clear();
        viewer.imagesArr.add(first);
        viewer.imagesArr.add(next);
        viewer.setImageIndex(1);
        VideoPlayer nextPlayer = viewer.videoPlayer;
        TestMain.check(hostName + "替换场景在等待旧确认时已播放新的全屏视频",
                nextPlayer != null && nextPlayer.playing && viewer.currentMessageObject == next
                        && replaced.session.hasPendingFullscreenHandoff());
        replaced.controller.cleanupPlayer(true, true);
        android.os.Handler.runPendingReopens();
        TestMain.check(hostName + "停止及旧回调不触碰后来接管的另一全屏播放器",
                results.equals(Collections.singletonList(false)) && viewer.videoPlayer == nextPlayer
                        && nextPlayer != null && nextPlayer.playing && nextPlayer.pauseCalls == 0
                        && !viewer.manuallyPaused);

        HookRegressionTest reused = new HookRegressionTest(false, r8Host);
        reused.controller.dropPlayerOnFullscreen = true;
        results = reused.beginPendingHandoff(first, next);
        viewer = PhotoViewer.instance;
        VideoPlayer reusedPlayer = viewer.injectingVideoPlayer;
        viewer.adoptPendingPlayer();
        // A host can reuse a player instance. Same message ID in a different account is not the old item.
        MessageObject differentAccount = new MessageObject(first.getId());
        differentAccount.currentAccount = first.currentAccount + 1;
        viewer.currentMessageObject = differentAccount;
        reused.controller.cleanupPlayer(true, true);
        android.os.Handler.runPendingReopens();
        TestMain.check(hostName + "复用播放器但账号已变时不暂停新视频",
                results.equals(Collections.singletonList(false)) && viewer.videoPlayer == reusedPlayer
                        && viewer.currentMessageObject == differentAccount && reusedPlayer != null
                        && reusedPlayer.playing && reusedPlayer.pauseCalls == 0 && !viewer.manuallyPaused);
    }

    private static void verifyRequiredVideoHooks() throws Exception {
        HookRegressionTest rejectedStop = new HookRegressionTest(true, false, "cleanupPlayer");
        TestMain.check("停止 Hook 注册失败不启用自建视频功能",
                rejectedStop.installResult == NagramXHooks.InstallResult.FAILED
                        && !rejectedStop.registered.containsKey(rejectedStop.host.photo.setParentActivity)
                        && !rejectedStop.registered.containsKey(rejectedStop.host.photo.closePhoto));
        HookRegressionTest rejectedClose = new HookRegressionTest(true, false, "closePhoto");
        TestMain.check("关闭 Hook 注册失败撤销已装的菜单与停止 Hook",
                rejectedClose.installResult == NagramXHooks.InstallResult.FAILED
                        && !rejectedClose.registered.containsKey(rejectedClose.host.photo.setParentActivity)
                        && !rejectedClose.registered.containsKey(rejectedClose.host.media.cleanupPlayer4));
    }

    private static void verifyPlaylistThumbnails(boolean r8Host) throws Throwable {
        HookRegressionTest fixture = new HookRegressionTest(true, r8Host);
        MessageObject first = new MessageObject(61);
        fixture.start(first, new MessageObject(62));
        ThumbnailCell cell = new ThumbnailCell();
        Bitmap stripped = allocate(Bitmap.class);
        ThumbnailLoader.result = stripped;
        R8ThumbnailLoader.result = stripped;
        first.document.thumbs.add(new TL_photoStrippedSize());
        fixture.call(cell, "setMessageObject", new Class<?>[]{MessageObject.class}, first);
        TestMain.check((r8Host ? "R8 String 优先" : "原版 bytes 优先") + "的内嵌缩略图进入播放列表",
                cell.radialProgress.overlay == stripped);
        Bitmap ordinary = allocate(Bitmap.class);
        BitmapFactory.nextDecoded = ordinary;
        first.document.thumbs.clear();
        first.document.thumbs.add(new ThumbnailBytes());
        fixture.call(cell, "setMessageObject", new Class<?>[]{MessageObject.class}, first);
        TestMain.check("普通缩略图继续走 BitmapFactory", cell.radialProgress.overlay == ordinary);
        BitmapFactory.nextDecoded = null;
    }

    static final class ObfuscatedApplication {
        static volatile android.content.Context b;
    }

    private static void verifyStartupBindings() throws Exception {
        HookRegressionTest missing = new HookRegressionTest();
        List<String> gaps = missing.hooks.checks.failures;
        TestMain.check("应用上下文与通知进度缺失会列入启动提示",
                gaps.contains("ApplicationLoader.applicationContext") && gaps.contains("MediaController.getProgressMs"));
        TestMain.check("原名播放状态和可用的暂停入口不误报",
                !gaps.contains("VideoPlayer.getPlaybackState") && !gaps.contains("MediaController.pauseMessage"));
        HookRegressionTest bound = new HookRegressionTest(false, true);
        try {
            ObfuscatedApplication.b = allocate(android.content.ContextWrapper.class);
            TestMain.check("混淆应用上下文支持初始化完成后读取",
                    bound.host.getAppContext() == ObfuscatedApplication.b
                            && !bound.hooks.checks.failures.contains("ApplicationLoader.applicationContext"));
        } finally {
            ObfuscatedApplication.b = null;
        }
        MessageObject video = new MessageObject(1);
        bound.start(video, new MessageObject(2));
        bound.controller.videoPlayer.position = 12345L;
        TestMain.check("通知读取当前进度而非总时长",
                Long.valueOf(12345L).equals(bound.host.bridge.invoke(bound.controller, bound.host.media.getProgressMs, video))
                        && !bound.hooks.checks.failures.contains("MediaController.getProgressMs"));
        List<String> logs = new ArrayList<>();
        MediaControllerAgent media = new MediaControllerAgent(bound.host, bound.session, (m, t) -> logs.add(m));
        media.pauseForTimer("后台视频", bound.controller.videoPlayer);
        TestMain.check("到期日志回读暂停标记和播放器实际状态",
                logs.stream().anyMatch(m -> m.contains("宿主暂停=true") && m.contains("播放器播放中=false")));
        ModernPip replacement = new ModernPip();
        bound.controller.I0 = new ModernPip() {
            @Override void b() { bound.controller.I0 = replacement; }
        };
        media.closeRoundVideoOverlay(bound.controller);
        TestMain.check("关窗回调替换实例时不清理新窗口", bound.controller.I0 == replacement && !replacement.closed);
    }

    private static void verifyLateMenuInjection() throws Exception {
        List<Runnable> tasks = new ArrayList<>();
        android.os.Handler.onPost = tasks::add;
        try {
            new HookRegressionTest(true, true);
            PhotoViewer.instance2 = new PhotoViewer();
            PhotoViewer.instance2.visible = true;
            PhotoViewer.instance2.videoItem = new PhotoViewer.VideoMenu();
            tasks.forEach(Runnable::run);
            TestMain.check("异步安装后补查已打开的第二个播放器菜单，跳过隐藏实例",
                    PhotoViewer.instance2.parentLookups == 1 && PhotoViewer.instance.parentLookups == 0);
        } finally {
            android.os.Handler.onPost = null;
            PhotoViewer.instance2 = null;
            android.os.Handler.runPendingReopens();
        }
    }

    private void verifyPartialRoundOverlay() throws Throwable {
        start(new MessageObject(1), new MessageObject(2));
        call(controller, "w0", new Class<?>[]{Bitmap.class}, (Object) null);
        TestMain.check("新版圆窗缺少关闭方法时保留宿主显示逻辑",
                host.media.showRoundPip != null && host.media.closeOverlay == null && controller.I0 != null);
    }

    static final class SeekView extends View {
        interface Delegate { void onSeekBarDrag(boolean stop, float progress); }
        Delegate delegate;
        float progress;
        boolean animated;
        SeekView(android.content.Context context) { super(context); }
        void setDelegate(Delegate delegate) { this.delegate = delegate; }
        void setProgress(boolean animated, float progress) { this.animated = animated; this.progress = progress; }
        void setProgress(float progress) { this.progress = progress; }
    }

    private void verifySeekView() throws Exception {
        HostListenControls controls = new HostListenControls(null, host, new HostTheme(host.bridge, null),
                new HostStrings(host.bridge, null), 0, 0);
        SeekView view = allocate(SeekView.class);
        View bound = controls.seekBar(allocate(ListenVideoPage.class), view);
        controls.updateProgress(bound, 0.35f, true);
        TestMain.check("Telegram 进度条完成委托绑定并优先使用动画参数在前的双参方法",
                bound == view && view.delegate != null && view.progress == 0.35f && view.animated);
        controls.updateProgress(bound, 0.75f, false);
        TestMain.check("进度条连续更新时传递最新进度和动画开关", view.progress == 0.75f && !view.animated);
    }

    private void verifyRoundOverlay(boolean modern) throws Throwable {
        start(new MessageObject(1), new MessageObject(2));
        Method expire = NagramXHooks.class.getDeclaredMethod("onTimerExpired");
        expire.setAccessible(true);
        if (modern) {
            call(controller, "w0", new Class<?>[]{Bitmap.class}, (Object) null);
            TestMain.check("后台听视频阻止新版圆窗", controller.I0 == null);
            controller.showBeforeMessage = true;
            call(controller, "playMessage", new Class<?>[]{MessageObject.class, boolean.class},
                    new MessageObject(4), false);
            TestMain.check("切换视频尚未写入当前消息时也阻止圆窗", controller.I0 == null);
            ModernPip pip = controller.I0 = new ModernPip();
            pip.fail = true;
            expire.invoke(hooks);
            TestMain.check("关窗失败保留引用", controller.I0 == pip);
            pip.fail = false;
            expire.invoke(hooks);
            TestMain.check("到期关闭新版圆窗", pip.closed && controller.I0 == null);
            controller.playingMessageObject = new MessageObject(3) {
                @Override boolean isRoundVideo() { return true; }
            };
            call(controller, "w0", new Class<?>[]{Bitmap.class}, (Object) null);
            TestMain.check("放行圆形视频消息", controller.I0 != null);
        } else {
            MediaController.LegacyPip pip = controller.pipRoundVideoView = new MediaController.LegacyPip();
            expire.invoke(hooks);
            TestMain.check("到期直接关闭旧版圆窗", pip.closed && controller.pipRoundVideoView == null);
        }
    }

    static void run() {
        try {
            verifyStartupBindings();
            verifyLateMenuInjection();
            new HookRegressionTest(true, true, null, false).verifyPartialRoundOverlay();
            new HookRegressionTest().verifySeekView();
            new HookRegressionTest(true, true).verifyRoundOverlay(true);
            new HookRegressionTest(true).verifyRoundOverlay(false);
            verifyCancelledHandoffs();
            verifyReturnToVideoTimeline();
            verifyStopAfterViewerAdoption(false);
            verifyStopAfterViewerAdoption(true);
            verifyRequiredVideoHooks();
            verifyPlaylistThumbnails(false);
            verifyPlaylistThumbnails(true);
            new HookRegressionTest().verifyListenQueue();
            new HookRegressionTest().verifyListenSeek(false);
            new HookRegressionTest(false, true).verifyListenSeek(true);
            new HookRegressionTest(true).verifyPlatformMediaSkip();
            HookRegressionTest pausedUi = new HookRegressionTest();
            Method sharedInstaller = NagramXHooks.class.getDeclaredMethod("hookTelegramMediaSession", Class.class, Class.class);
            sharedInstaller.setAccessible(true);
            sharedInstaller.invoke(pausedUi.hooks, SharedMediaHolder.class, SharedMediaCallback.class);
            MessageObject mediaVideo = new MessageObject(10);
            pausedUi.start(mediaVideo, new MessageObject(11));
            SharedMediaCallback sharedCallback = new SharedMediaCallback();
            pausedUi.call(sharedCallback, "onSkipToNext", new Class<?>[]{});
            pausedUi.call(sharedCallback, "onSkipToPrevious", new Class<?>[]{});
            TestMain.check("第二套媒体会话允许视频上一条下一条", sharedCallback.next == 1 && sharedCallback.previous == 1);
            TestMain.check("第二套媒体会话控制保留定时", pausedUi.session.isArmed());
            TestMain.check("媒体身份作用域在回调后恢复", MessageIdentityMask.resolve(mediaVideo, MessageIdentityMask.Kind.MUSIC) == null);
            TestMain.check("第二套媒体会话发布视频切换能力", ((Number) pausedUi.call(new SharedMediaHolder(), "getAvailableActions", new Class<?>[]{})).longValue() == 48L);
            MessageObject channelVideo = new MessageObject(42);
            channelVideo.dialogId = -1000000000123L;
            channelVideo.currentAccount = 2;
            android.content.Intent jump = NotificationDresser.createJumpIntent(pausedUi.host, null, PhotoViewer.class, channelVideo);
            TestMain.check("通知定位带上视频账号", jump.getIntExtra("currentAccount", -1) == 2);
            TestMain.check("通知定位保留完整频道 ID 与消息 ID", jump.getLongExtra("chatId", 0) == 1000000000123L && jump.getIntExtra("message_id", 0) == 42);
            channelVideo.currentAccount = 1;
            android.content.Intent otherAccount = NotificationDresser.createJumpIntent(pausedUi.host, null, PhotoViewer.class, channelVideo);
            TestMain.check("不同账号通知不复用同一跳转身份", !jump.getAction().equals(otherAccount.getAction()));
            channelVideo.dialogId = 123;
            android.content.Intent userJump = NotificationDresser.createJumpIntent(pausedUi.host, null, PhotoViewer.class, channelVideo);
            TestMain.check("私聊通知使用宿主 userId 入口", userJump.getLongExtra("userId", 0) == 123 && userJump.getAction().startsWith("com.tmessages.openchat"));
            pausedUi.session.markBackgroundActive(true);
            PhotoViewer pausedViewer = PhotoViewer.instance;
            pausedViewer.currentMessageObject = new MessageObject(9);
            pausedViewer.videoPlayer = new VideoPlayer();
            pausedViewer.videoPlayer.playing = false;
            // checkProgress's queued file check runs after updatePlayerState.
            pausedViewer.photoProgressViews[0].backgroundState = -1;
            pausedUi.call(pausedViewer, "drawProgress", new Class<?>[]{Object.class, float.class, float.class, float.class, float.class}, null, 0f, 1f, 0f, 1f);
            TestMain.check("异步文件检查后暂停视频仍有播放按钮", pausedViewer.drawnState == 3);
            pausedViewer.videoPlayer.state = 2;
            pausedViewer.photoProgressViews[0].backgroundState = 2;
            pausedUi.call(pausedViewer, "drawProgress", new Class<?>[]{Object.class, float.class, float.class, float.class, float.class}, null, 0f, 1f, 0f, 1f);
            TestMain.check("缓冲中仍保留原生加载按钮", pausedViewer.drawnState == 2);
            pausedViewer.playerInjected = true;
            pausedViewer.firstFrameRendered = false;
            pausedUi.call(pausedViewer.videoPlayer, "onRenderedFirstFrame", new Class<?>[]{});
            TestMain.check("通知换轨的播放器回全屏后首帧解除黑屏遮罩",
                    pausedViewer.firstFrameRendered && pausedViewer.textureUploaded);
            pausedViewer.firstFrameRendered = false;
            pausedUi.call(new VideoPlayer(), "onRenderedFirstFrame", new Class<?>[]{});
            TestMain.check("旧播放器首帧不改变当前视频画面状态", !pausedViewer.firstFrameRendered);
            pausedUi.call(pausedViewer.videoPlayer, "onRenderedFirstFrame", new Class<?>[]{Object.class, Object.class, long.class}, null, null, 0L);
            TestMain.check("分析事件首帧入口同样解除转交后的黑屏遮罩", pausedViewer.firstFrameRendered);
            pausedViewer.firstFrameRendered = false;
            pausedViewer.textureUploaded = false;
            pausedUi.call(pausedViewer.videoPlayer, "onRenderedFirstFrame", new Class<?>[]{Object.class}, (Object) null);
            TestMain.check("R8 精简的首帧入口同样恢复全屏画面",
                    pausedViewer.firstFrameRendered && pausedViewer.textureUploaded);
            HookRegressionTest bars = new HookRegressionTest();
            Field uiField = NagramXHooks.class.getDeclaredField("playerUi");
            uiField.setAccessible(true);
            PlayerUiAgent barAgent = (PlayerUiAgent) uiField.get(bars.hooks);
            ContextView playerBar = new ContextView(false), locationBar = new ContextView(true);
            barAgent.rememberContextView(playerBar);
            barAgent.rememberContextView(locationBar);
            Field viewsField = PlayerUiAgent.class.getDeclaredField("contextViews");
            viewsField.setAccessible(true);
            Map<?, ?> trackedBars = (Map<?, ?>) viewsField.get(barAgent);
            TestMain.check("后台刷新登记播放器栏", trackedBars.containsKey(playerBar));
            TestMain.check("后台刷新不把实时位置栏变为第二播放器", !trackedBars.containsKey(locationBar));
            bars.host.bridge.invoke(playerBar.subtitleTextView, bars.host.playerUi.miniPlayerSetText, "名字", false);
            TestMain.check("原版迷你栏仍解析原始文案方法", "名字".contentEquals(playerBar.subtitleTextView.text));
            MessageObject captionedVideo = new MessageObject(9);
            captionedVideo.caption = "  视频标题\n视频描述  ";
            TestMain.check("迷你栏和通知共用视频说明首行", "视频标题".equals(NotificationDresser.captionFirstLine(bars.host, captionedVideo)));

            HookRegressionTest confirming = new HookRegressionTest();
            PhotoViewer currentViewer = PhotoViewer.instance;
            currentViewer.currentMessageObject = new MessageObject(7);
            VideoPlayer currentPlayer = new VideoPlayer();
            currentPlayer.playing = false;
            currentViewer.videoPlayer = currentPlayer;
            confirming.session.arm(VideoBackgroundSession.MODE_AFTER_CURRENT, 0, 7);
            confirming.call(currentViewer, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("确认定时后手动返回才转入后台", confirming.session.isBackgroundActive()
                    && confirming.controller.videoPlayer == currentPlayer);
            TestMain.check("手动返回时保留定时器和暂停状态", confirming.session.isArmed()
                    && confirming.controller.isPaused);

            HookRegressionTest preparedQueue = new HookRegressionTest();
            PhotoViewer preparedViewer = PhotoViewer.instance;
            MessageObject preparedCurrent = new MessageObject(70);
            MessageObject preparedNext = new MessageObject(71);
            preparedViewer.currentMessageObject = preparedCurrent;
            preparedViewer.videoPlayer = new VideoPlayer();
            preparedViewer.videoPlayer.playing = false;
            preparedViewer.videoPlayer.position = 25000;
            preparedViewer.imagesArr.add(preparedCurrent);
            Field preparedPhotoField = NagramXHooks.class.getDeclaredField("photo");
            preparedPhotoField.setAccessible(true);
            PhotoViewerAgent photoAgent = (PhotoViewerAgent) preparedPhotoField.get(preparedQueue.hooks);
            photoAgent.preservePlayerOnClose(preparedViewer, Arrays.asList(preparedCurrent, preparedNext));
            TestMain.check("进入听视频复用预先收集的完整列表", preparedQueue.controller.playlist.size() == 2
                    && preparedQueue.controller.playlist.contains(preparedNext));
            TestMain.check("复用列表的播放器交接保留暂停和进度", preparedQueue.controller.isPaused
                    && preparedCurrent.audioProgressMs == 25000 && preparedViewer.videoPlayer == null);

            HookRegressionTest ordinary = new HookRegressionTest();
            PhotoViewer viewer = new PhotoViewer();
            viewer.videoPlayer = new VideoPlayer();
            viewer.currentMessageObject = new MessageObject(1);
            ordinary.call(viewer, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("普通视频关闭不自动开启后台播放", ordinary.controller.videoPlayer == null);
            HookRegressionTest returningTrack = new HookRegressionTest();
            returningTrack.session.arm(VideoBackgroundSession.MODE_DURATION, 10, 13);
            PhotoViewer.instance.currentMessageObject = new MessageObject(13);
            PhotoViewer.instance.videoPlayer = new VideoPlayer();
            returningTrack.controller.cleanupOnVideoStart = true;
            returningTrack.call(PhotoViewer.instance, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("回后台广播不触发聊天页清理当前视频", returningTrack.controller.videoPlayer != null);
            TestMain.check("回后台广播保留常驻会话和定时", returningTrack.session.isActive() && returningTrack.session.isArmed());
            HookRegressionTest chronological = new HookRegressionTest();
            MessageObject olderVideo = new MessageObject(20), newerVideo = new MessageObject(21);
            chronological.start(olderVideo, newerVideo);
            chronological.call(chronological.controller, "playNextMessage", new Class<?>[]{});
            TestMain.check("通知下一条切换到更新消息", chronological.controller.playingMessageObject == newerVideo);
            chronological.call(chronological.controller, "playPreviousMessage", new Class<?>[]{});
            TestMain.check("通知上一条切换到更早消息", chronological.controller.playingMessageObject == olderVideo);
            TestMain.check("通知方向调整保留定时", chronological.session.isArmed());

            HookRegressionTest switching = new HookRegressionTest();
            MessageObject first = new MessageObject(1), second = new MessageObject(2);
            switching.start(first, second);
            VideoPlayer oldPlayer = switching.controller.videoPlayer;
            switching.call(switching.controller, "playMessage", new Class<?>[]{MessageObject.class, boolean.class}, second, false);
            TestMain.check("换视频时释放旧播放器", oldPlayer.released);
            TestMain.check("换视频后倒计时继续", switching.session.isArmed() && switching.session.isBackgroundActive());
            TestMain.check("换视频后恢复完整播放列表", switching.controller.playlist.size() == 2);
            TestMain.check("换视频后恢复播放列表索引表", switching.controller.playlistMap.get(2) == second);
            TestMain.check("换视频后当前索引指向新视频", switching.controller.currentPlaylistNum == 1);
            MessageObject otherChat = new MessageObject(3);
            otherChat.dialogId = 20L;
            switching.call(switching.controller, "playMessage", new Class<?>[]{MessageObject.class, boolean.class}, otherChat, false);
            TestMain.check("跨聊天视频继承定时器", switching.session.isArmed());
            TestMain.check("跨聊天视频不继承旧聊天列表", !switching.controller.playlist.contains(first));

            HookRegressionTest messageOpen = new HookRegressionTest();
            messageOpen.start(first, second);
            VideoPlayer previousMessagePlayer = messageOpen.controller.videoPlayer;
            messageOpen.call(new ChatActivity(), "openPhotoViewerForMessage", new Class<?>[]{Object.class, MessageObject.class}, new Object(), second);
            TestMain.check("从消息页打开另一视频释放旧播放器", previousMessagePlayer.released);
            TestMain.check("从消息页打开另一视频保留定时会话", messageOpen.session.isArmed() && messageOpen.session.isActive());
            messageOpen.call(PhotoViewer.instance, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("消息页另一视频返回后继承后台定时", messageOpen.controller.playingMessageObject == second
                    && messageOpen.session.isBackgroundActive() && messageOpen.session.isArmed());

            // Rebind the framework/controller identities after the independent fixture.
            switching = new HookRegressionTest();
            switching.start(first, second);

            VideoPlayer scrollingPlayer = switching.controller.videoPlayer;
            switching.call(new ChatActivity(), "updateMessagesVisiblePart", new Class<?>[]{boolean.class}, false);
            TestMain.check("滚出原视频时保留后台播放器", switching.controller.videoPlayer == scrollingPlayer && !scrollingPlayer.released);
            TestMain.check("滚动后继续后台定时", switching.session.isBackgroundActive() && switching.session.isArmed());

            switching.call(switching.controller, "cleanupPlayer", new Class<?>[]{boolean.class, boolean.class, boolean.class, boolean.class}, true, true, false, false);
            TestMain.check("用户停止播放时取消倒计时", !switching.session.isArmed());
            TestMain.check("用户停止播放时结束后台会话", !switching.session.isBackgroundActive());
            TestMain.check("用户停止播放时移除常驻会话", !switching.session.isActive());

            HookRegressionTest fullscreen = new HookRegressionTest();
            fullscreen.start(first, second);
            fullscreen.call(fullscreen.controller, "cleanupPlayer", new Class<?>[]{boolean.class, boolean.class, boolean.class, boolean.class}, true, true, false, true);
            TestMain.check("转回全屏时保留倒计时", fullscreen.session.isArmed());
            TestMain.check("转回全屏时退出后台状态", !fullscreen.session.isBackgroundActive());

            HookRegressionTest streaming = new HookRegressionTest();
            streaming.start(first, second);
            FileLoader loader = new FileLoader();
            streaming.call(loader, "cancelLoadFile", new Class<?>[]{OriginalTl.Document.class}, first.getDocument());
            TestMain.check("转后台后保留当前视频的流式下载", loader.cancelled == 0);
            loader.cancelled = 0;
            streaming.call(loader, "cancelLoadFile", new Class<?>[]{OriginalTl.Document.class}, second.getDocument());
            TestMain.check("其他文件的取消下载不受影响", loader.cancelled == 1);
            streaming.controller.videoPlayer = null;
            streaming.controller.downloadingCurrentMessage = true;
            Method probe = NagramXHooks.class.getDeclaredMethod("probePlayback");
            probe.setAccessible(true);
            VideoBackgroundSession.ProbeResult waiting = (VideoBackgroundSession.ProbeResult) probe.invoke(streaming.hooks);
            TestMain.check("等待视频下载时保留播放会话", waiting.sessionAlive);
            TestMain.check("等待视频下载时不消耗倒计时", !waiting.isPlaying);
            HookRegressionTest fullBuffer = new HookRegressionTest();
            PhotoViewer.instance.visible = true;
            PhotoViewer.instance.currentMessageObject = first;
            PhotoViewer.instance.videoPlayer = new VideoPlayer();
            PhotoViewer.instance.videoPlayer.state = 2;
            VideoBackgroundSession.ProbeResult buffering = (VideoBackgroundSession.ProbeResult) probe.invoke(fullBuffer.hooks);
            TestMain.check("全屏视频缓冲时不消耗倒计时", !buffering.isPlaying);
            PhotoViewer.instance.videoPlayer.state = 4;
            PhotoViewer.instance.videoPlayer.playing = false;
            VideoBackgroundSession.ProbeResult ended = (VideoBackgroundSession.ProbeResult) probe.invoke(fullBuffer.hooks);
            TestMain.check("全屏视频停止播放后仍能识别结尾", ended.reachedEnd);
            fullBuffer.controller.videoPlayer = new VideoPlayer();
            fullBuffer.controller.playingMessageObject = first;
            PhotoViewer.instance.currentMessageObject = second;
            PhotoViewer.instance.videoPlayer = null;
            VideoBackgroundSession.ProbeResult visibleLoading = (VideoBackgroundSession.ProbeResult) probe.invoke(fullBuffer.hooks);
            TestMain.check("全屏新视频加载时不沿用旧后台视频计时", visibleLoading.sessionAlive
                    && visibleLoading.messageId == second.getId() && !visibleLoading.isPlaying && !visibleLoading.reachedEnd);

            HookRegressionTest retainedReference = new HookRegressionTest();
            retainedReference.start(first, second);
            PhotoViewer.instance.currentMessageObject = first;
            PhotoViewer.instance.videoPlayer = retainedReference.controller.videoPlayer;
            retainedReference.controller.playingMessageObject = null;
            List<String> serviceAttempts = new ArrayList<>();
            Field mediaField = PhotoViewerAgent.class.getDeclaredField("media");
            mediaField.setAccessible(true);
            Field photoField = NagramXHooks.class.getDeclaredField("photo");
            photoField.setAccessible(true);
            mediaField.set(photoField.get(retainedReference.hooks), new MediaControllerAgent(retainedReference.host,
                    retainedReference.session, (m, t) -> serviceAttempts.add(m)));
            retainedReference.call(PhotoViewer.instance, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("全屏握手引用转回后台时恢复当前消息", retainedReference.controller.playingMessageObject == first);
            TestMain.check("复用播放器返回后台仍尝试启动通知服务", serviceAttempts.contains("无法启动视频通知：缺少 MusicPlayerService"));
            HookRegressionTest loadingClose = new HookRegressionTest();
            MessageObject downloadingVideo = new MessageObject(9);
            downloadingVideo.waitForDownload = true;
            PhotoViewer.instance.currentMessageObject = downloadingVideo;
            loadingClose.session.arm(VideoBackgroundSession.MODE_DURATION, 5, downloadingVideo.getId());
            loadingClose.call(PhotoViewer.instance, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("加载中视频返回后保留后台当前项", loadingClose.controller.playingMessageObject == downloadingVideo
                    && loadingClose.controller.downloadingCurrentMessage && loadingClose.session.isBackgroundActive());
            TestMain.check("加载中视频返回后保留定时器", loadingClose.session.isArmed());

            HookRegressionTest failedTransfer = new HookRegressionTest();
            MediaControllerAgent media = new MediaControllerAgent(failedTransfer.host, failedTransfer.session, (m, t) -> {});
            VideoPlayer rejected = new VideoPlayer();
            Object delegate = rejected.delegate;
            TextureView texture = allocate(TextureView.class);
            SurfaceView surface = allocate(SurfaceView.class);
            rejected.setTextureView(texture);
            rejected.setSurfaceView(surface);
            boolean[] attemptedWithoutOutput = {false};
            boolean transferred = media.startBackgroundPlayback(rejected, first,
                    Collections.singletonList(first), 0L, (p, m) -> {
                        VideoPlayer player = (VideoPlayer) p;
                        attemptedWithoutOutput[0] = player.textureView == null && player.surfaceView == null;
                        return false;
                    });
            TestMain.check("尝试接管时两个画面输出已经拆除", attemptedWithoutOutput[0]);
            TestMain.check("转交失败向调用方报告失败", !transferred);
            TestMain.check("转交失败不遗留后台激活状态", !failedTransfer.session.isBackgroundActive());
            TestMain.check("转交失败恢复原视频回调", rejected.delegate == delegate);
            TestMain.check("转交失败恢复两个原画面输出",
                    rejected.textureView == texture && rejected.surfaceView == surface);

            PhotoViewer.instance.videoPlayer = rejected;
            PhotoViewer.instance.currentMessageObject = first;
            PhotoViewer.instance.isPlaying = true;
            failedTransfer.controller.failNativeInject = true;
            PhotoViewerAgent nativeTransferPhoto = new PhotoViewerAgent(failedTransfer.host, media,
                    failedTransfer.session, new HostStrings(failedTransfer.host.bridge, (m, t) -> {}),
                    null, (m, t) -> {});
            TestMain.check("原生接管写入控制器后抛异常时恢复全屏与后台所有权",
                    !nativeTransferPhoto.preservePlayerOnClose(PhotoViewer.instance)
                            && PhotoViewer.instance.videoPlayer == rejected && PhotoViewer.instance.isPlaying
                            && failedTransfer.controller.videoPlayer == null
                            && failedTransfer.controller.playingMessageObject == null
                            && rejected.delegate == delegate && !failedTransfer.session.isActive());
            TestMain.check("原生接管抛异常前拆除、抛异常后恢复两个画面输出",
                    failedTransfer.controller.failedInjectSawDetachedOutput
                            && rejected.textureView == texture && rejected.surfaceView == surface);

            HookRegressionTest reopen = new HookRegressionTest();
            reopen.start(first, second);
            reopen.attachLaunchActivity();
            PlayerUiAgent ui = new PlayerUiAgent(reopen.host, reopen.session,
                    new HostStrings(reopen.host.bridge, (m, t) -> {}), (m, t) -> {});
            second.waitForDownload = true;
            TestMain.check("列表中的另一视频可申请打开全屏", ui.openInFullscreen(second));
            android.os.Handler.runReopen();
            TestMain.check("列表换视频回全屏不丢失倒计时", reopen.session.isArmed());
            TestMain.check("列表换视频回全屏接入所选视频", PhotoViewer.instance.currentMessageObject == second);
            TestMain.check("全屏接入有效播放器", PhotoViewer.instance.videoPlayer != null);
            TestMain.check("未下载视频由 PhotoViewer 加载而非先创建后台播放器", !reopen.controller.downloadingCurrentMessage);
            TestMain.check("全屏接管播放器后控制器不再持有同一播放器", reopen.controller.videoPlayer == null);
            reopen.call(PhotoViewer.instance, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("全屏往返后仍有后台播放器和定时器", reopen.controller.videoPlayer != null
                    && reopen.session.isBackgroundActive() && reopen.session.isArmed());
            reopen.controller.isPaused = true;
            reopen.controller.videoPlayer.position = 37000L;
            reopen.controller.setPlaybackSpeed(false, 1.5f);
            PhotoViewer.instance.deferAdoption = true;
            int[] reopenCallbacks = {0};
            ui.openInFullscreen(second, success -> {
                if (success && PhotoViewer.instance.videoPlayer != null && PhotoViewer.instance.manuallyPaused) reopenCallbacks[0]++;
            });
            TestMain.check("待接管的播放器不会关闭听视频面板", reopenCallbacks[0] == 0
                    && PhotoViewer.instance.injectingVideoPlayer == reopen.controller.videoPlayer);
            PhotoViewer.instance.adoptPendingPlayer();
            android.os.Handler.runReopen();
            TestMain.check("返回画面在宿主接管后通知听视频面板退出", reopenCallbacks[0] == 1);
            TestMain.check("后台暂停时返回画面保留宿主手动暂停状态",
                    PhotoViewer.instance.manuallyPaused && !PhotoViewer.instance.videoPlayer.playing);
            TestMain.check("同一视频返回画面保留播放倍速", PhotoViewer.instance.videoPlayer.speed == 1.5f);
            TestMain.check("同一视频返回画面保留当前位置和定时",
                    PhotoViewer.instance.videoPlayer.position == 37000L && reopen.session.isArmed());
            reopen.session.disarm();
            reopen.call(PhotoViewer.instance, "closePhoto", new Class<?>[]{boolean.class, boolean.class}, false, true);
            TestMain.check("定时到期后再次全屏返回仍保留播放器", reopen.controller.videoPlayer != null
                    && reopen.session.isBackgroundActive() && reopen.session.isActive());
            second.waitForDownload = false;

            HookRegressionTest rejectedOpen = new HookRegressionTest();
            rejectedOpen.start(first, second);
            rejectedOpen.attachLaunchActivity();
            PhotoViewer.instance.rejectOpen = true;
            VideoPlayer held = rejectedOpen.controller.videoPlayer;
            PlayerUiAgent rejectedUi = new PlayerUiAgent(rejectedOpen.host, rejectedOpen.session,
                    new HostStrings(rejectedOpen.host.bridge, (m, t) -> {}), (m, t) -> {});
            List<Boolean> openResults = new ArrayList<>();
            rejectedUi.openInFullscreen(first, openResults::add);
            TestMain.check("返回画面失败时听视频面板收到一次失败", openResults.equals(Collections.singletonList(false)));
            TestMain.check("全屏打开失败恢复后台状态", rejectedOpen.session.isBackgroundActive());
            TestMain.check("全屏打开失败保留定时器", rejectedOpen.session.isArmed());
            TestMain.check("全屏打开失败恢复原播放器与消息", rejectedOpen.controller.videoPlayer == held && rejectedOpen.controller.playingMessageObject == first);
            TestMain.check("全屏打开失败恢复播放列表", rejectedOpen.controller.playlistMap.size() == 2);
            PhotoViewer.instance.rejectOpen = false;
            PhotoViewer.instance.deferAdoption = true;
            openResults.clear();
            rejectedUi.openInFullscreen(first, openResults::add);
            android.os.Handler.runPendingReopens();
            TestMain.check("全屏接管超时撤回未接管播放器并反馈一次失败",
                    openResults.equals(Collections.singletonList(false)) && PhotoViewer.instance.injectingVideoPlayer == null
                            && !PhotoViewer.instance.visible && rejectedOpen.controller.videoPlayer == held
                            && rejectedOpen.session.isBackgroundActive());

            new HookRegressionTest(true, true).verifyR8PlaybackBarAndReturn();
        } catch (Throwable t) {
            throw new AssertionError("Hook regression harness failed", t);
        }
    }
}

// Host fixtures omit fork-only fields. playMessage reproduces the original host's
// cleanup(false) -> clearPlaylist -> create video player sequence (4335a2e).
class ModernPip {
    boolean closed, fail;
    void b() {
        if (fail) throw new IllegalStateException();
        closed = true;
    }
}

class MediaController {
    long B(MessageObject message) { return playingMessageObject == message ? videoPlayer.position : -1L; }
    boolean showBeforeMessage;
    ModernPip I0;
    void w0(Bitmap bitmap) { I0 = new ModernPip(); }
    LegacyPip pipRoundVideoView;
    static class LegacyPip {
        boolean closed;
        void close(boolean animated) { closed = !animated; }
    }
    static MediaController instance;
    VideoPlayer videoPlayer;
    Object audioPlayer;
    MessageObject playingMessageObject;
    boolean isPaused, forceLoopCurrentPlaylist, downloadingCurrentMessage;
    boolean cleanupOnVideoStart, cleanupOnTrackNotification, failNativeInject;
    boolean dropPlayerOnFullscreen, failedInjectSawDetachedOutput;
    boolean rejectSeek;
    float lastSeekFraction;
    float musicSpeed = 1f, videoSpeed = 1f;
    int currentPlaylistNum;
    final List<Object> playlist = new ArrayList<>(), shuffledPlaylist = new ArrayList<>();
    final Map<Integer, Object> playlistMap = new HashMap<>();
    static MediaController getInstance() { return instance; }
    MessageObject getPlayingMessageObject() { return playingMessageObject; }
    float getPlaybackSpeed(boolean music) { return music ? musicSpeed : videoSpeed; }
    void setPlaybackSpeed(boolean music, float speed) {
        if (music) musicSpeed = speed;
        else videoSpeed = speed;
        if (videoPlayer != null) videoPlayer.speed = speed;
    }
    List<Object> getPlaylist() { return playlist; }
    void injectVideoPlayer(VideoPlayer player, MessageObject message) throws Throwable {
        videoPlayer = player; playingMessageObject = message;
        if (failNativeInject) {
            failedInjectSawDetachedOutput = player.textureView == null && player.surfaceView == null;
            throw new IllegalStateException("Player delegate binding failed");
        }
        // Models a synchronous chat listener reacting to the native start broadcast.
        if (cleanupOnVideoStart && message.isVideo()) cleanupPlayer(true, true);
    }
    void cleanupPlayer(boolean notify, boolean stopService) throws Throwable {
        HookRegressionTest.current.call(this, "cleanupPlayer", new Class<?>[]{boolean.class, boolean.class, boolean.class, boolean.class}, notify, stopService, false, false);
    }
    void cleanupPlayer(boolean notify, boolean stopService, boolean ended, boolean fullscreen) throws Throwable {
        if (!HookRegressionTest.current.isProceeding("cleanupPlayer", 4)) {
            HookRegressionTest.current.call(this, "cleanupPlayer", new Class<?>[]{boolean.class, boolean.class, boolean.class, boolean.class}, notify, stopService, ended, fullscreen);
            return;
        }
        if (fullscreen) PhotoViewer.instance.injectingVideoPlayer = videoPlayer;
        if (videoPlayer != null && !fullscreen) videoPlayer.released = true;
        if (!fullscreen || dropPlayerOnFullscreen) videoPlayer = null;
        playingMessageObject = null;
        downloadingCurrentMessage = false;
    }
    boolean playMessage(MessageObject message, boolean silent) throws Throwable {
        if (!HookRegressionTest.current.isProceeding("playMessage", 2)) {
            return (Boolean) HookRegressionTest.current.call(this, "playMessage", new Class<?>[]{MessageObject.class, boolean.class}, message, silent);
        }
        cleanupPlayer(false, false);
        playlist.clear(); playlistMap.clear(); shuffledPlaylist.clear();
        if (message.startWithoutPlayer) return true;
        if (message.waitForDownload) {
            downloadingCurrentMessage = true;
        } else {
            videoPlayer = new VideoPlayer();
            videoPlayer.position = message.audioProgressMs;
        }
        if (showBeforeMessage) HookRegressionTest.current.call(this, "w0", new Class<?>[]{Bitmap.class}, (Object) null);
        playingMessageObject = message;
        isPaused = false;
        if (cleanupOnTrackNotification) {
            new ChatActivity().didReceivedNotification();
        }
        return true;
    }
    void pauseMessage(MessageObject message) {
        if (playingMessageObject == message && videoPlayer != null) {
            isPaused = true;
            videoPlayer.pause();
        }
    }
    boolean seekToProgress(MessageObject message, float fraction) {
        if (rejectSeek || playingMessageObject != message || videoPlayer == null) {
            return false;
        }
        lastSeekFraction = fraction;
        return true;
    }
    void k0(MessageObject message, float fraction) {
        if (!seekToProgress(message, fraction)) {
            throw new IllegalStateException("Host rejected the seek");
        }
    }
    void sortPlaylist() {}
    void playNextMessage() {}
    void playPreviousMessage() {}
}
class MessageObject {
    final int id;
    CharSequence caption;
    int currentAccount, audioProgressMs, audioProgressSec;
    float audioProgress;
    long dialogId = 10L;
    boolean waitForDownload, hiddenSensitive, music, startWithoutPlayer;
    final OriginalTl.Document document = new OriginalTl.Document();
    final OriginalTl.Message messageOwner = new OriginalTl.Message(this);
    MessageObject(int id) { this.id = id; }
    int getId() { return id; }
    double getDuration() { return 120; }
    long getDialogId() { return dialogId; }
    OriginalTl.Document getDocument() { return document; }
    boolean isVideo() { Boolean masked = MessageIdentityMask.resolve(this, MessageIdentityMask.Kind.VIDEO); return masked == null ? !music : masked; }
    static boolean isVideoMessage(OriginalTl.Message owner) { return !owner.message.music; }
    boolean isMusic() { return music; }
    boolean isRoundVideo() { return false; }
    boolean isLivePhoto() { return false; }
    boolean isHiddenSensitive() { return hiddenSensitive; }
}
class OriginalTl {
    static class Document { final ArrayList<Object> thumbs = new ArrayList<>(); }

    static final class Message {
        final MessageObject message;
        Message(MessageObject message) { this.message = message; }
    }
}
class FileLoader {
    int cancelled;
    void cancelLoadFile(OriginalTl.Document document) { cancelled++; }
    static Object getClosestPhotoSizeWithSize(ArrayList<?> thumbs, int size) {
        return thumbs.isEmpty() ? null : thumbs.get(0);
    }
}
class ThumbnailBytes { final byte[] bytes = {1, 2, 3}; }
class TL_photoStrippedSize extends ThumbnailBytes {}
class ThumbnailCell {
    final ThumbnailOverlay radialProgress = new ThumbnailOverlay();
    void setMessageObject(MessageObject message) {}
}
class ThumbnailOverlay {
    Bitmap overlay;
    void setImageOverlay(Bitmap bitmap) { overlay = bitmap; }
}
class ThumbnailLoader {
    static Bitmap result;
    static Bitmap getStrippedPhotoBitmap(byte[] bytes, String filter) { return result; }
}
class R8ThumbnailLoader {
    static Bitmap result;
    static Bitmap loadStripped(String filter, byte[] bytes) { return result; }
}
class VideoPlayer {
    boolean released;
    boolean playing = true;
    float speed = 1f;
    long position;
    long duration = 120_000L;
    int state = 3;
    Object delegate = new Object();
    TextureView textureView;
    SurfaceView surfaceView;
    boolean isPlaying() { return playing; }
    int pauseCalls;
    void pause() { playing = false; pauseCalls++; }
    int getPlaybackState() { return state; }
    long getDuration() { return duration; }
    long getCurrentPosition() { return position; }
    long lastSeek = -1L;
    void seekTo(long timeMs) { lastSeek = timeMs; position = timeMs; }
    float getPlaybackSpeed() { return speed; }
    void setPlaybackSpeed(float speed) { this.speed = speed; }
    void setDelegate(Object delegate) { this.delegate = delegate; }
    void setTextureView(TextureView texture) { textureView = texture; }
    void setSurfaceView(SurfaceView surface) { surfaceView = surface; }
    void setLooping(boolean looping) {}
    void setStreamType(int type) {}
    void onRenderedFirstFrame() {}
    void onRenderedFirstFrame(Object event) {}
    void onRenderedFirstFrame(Object event, Object output, long time) {}
}
class PhotoViewer {
    static PhotoViewer instance;
    static PhotoViewer instance2;
    int parentLookups;
    android.app.Activity getParentActivity() { parentLookups++; return parentActivity; }
    static PhotoViewer getInstance() { return instance; }
    android.app.Activity parentActivity;
    VideoMenu videoItem;
    VideoPlayer videoPlayer;
    VideoPlayer injectingVideoPlayer;
    MessageObject currentMessageObject;
    final ArrayList<Object> imagesArr = new ArrayList<>();
    int closeCount;
    int loadRequests;
    boolean isPlaying, playerInjected, rejectOpen, visible, firstFrameRendered, textureUploaded, manuallyPaused, deferAdoption;
    final ProgressView[] photoProgressViews = {new ProgressView()};
    int drawnState;
    float shownVideoSpeed = 1f;
    void drawProgress(Object canvas, float x, float scale, float y, float alpha) { drawnState = photoProgressViews[0].backgroundState; }
    void updatePlayerState(boolean playWhenReady, int state) {}
    boolean isVisible() { return visible; }
    void setParentActivity(android.app.Activity activity, Object fragment, Object provider) {}
    boolean openPhoto(MessageObject message, long dialogId, long mergeId, long topicId,
            org.telegram.ui.PhotoViewer.PhotoViewerProvider provider, boolean fullscreen) {
        if (rejectOpen) return false;
        currentMessageObject = message;
        visible = true;
        if (injectingVideoPlayer == null) {
            videoPlayer = new VideoPlayer();
        } else if (!deferAdoption) {
            adoptPendingPlayer();
        }
        return true;
    }
    boolean o1(ArrayList<Object> list, int index, long dialogId, long mergeId, long topicId, R8PhotoProvider provider) {
        if (!provider.J() || provider.y() != -1 || provider.A() || provider.a() != 0L) return false;
        imagesArr.clear();
        imagesArr.addAll(list);
        return openPhoto((MessageObject) list.get(index), dialogId, mergeId, topicId, null, true);
    }
    void adoptPendingPlayer() {
        videoPlayer = injectingVideoPlayer;
        injectingVideoPlayer = null;
        videoPlayer.speed = shownVideoSpeed;
    }
    void w(boolean isFinal, boolean closeMenu, float speed) {
        if (isFinal && !closeMenu) {
            shownVideoSpeed = speed;
            videoPlayer.setPlaybackSpeed(speed);
        }
    }
    void setImageIndex(int index) {
        currentMessageObject = (MessageObject) imagesArr.get(index);
        videoPlayer = currentMessageObject.waitForDownload ? null : new VideoPlayer();
    }
    void onActionClick(boolean download) { loadRequests++; videoPlayer = new VideoPlayer(); }
    void playVideoOrWeb() { if (videoPlayer != null) videoPlayer.playing = true; }
    void closePhoto(boolean animated, boolean edit) { closeCount++; videoPlayer = null; visible = false; }

    static final class VideoMenu {
        android.view.View addSubItem(int id, int icon, String label) { return null; }
    }
}
interface R8PhotoProvider {
    boolean J();
    int y();
    boolean A();
    long a();
}
class ProgressView {
    int backgroundState;
    void setBackgroundState(int state, boolean animated, boolean animateIcon) { backgroundState = state; }
    void setIndexedAlpha(int index, float alpha, boolean animated) {}
}
class PlatformMediaCallback {
    int next, previous;
    void onSkipToNext() { next++; }
    void onSkipToPrevious() { previous++; }
}
class PlatformMusicService {}
class SharedMediaCallback {
    int next, previous;
    void onSkipToNext() { if (Boolean.TRUE.equals(MessageIdentityMask.resolve(MediaController.instance.playingMessageObject, MessageIdentityMask.Kind.MUSIC))) next++; }
    void onSkipToPrevious() { if (Boolean.TRUE.equals(MessageIdentityMask.resolve(MediaController.instance.playingMessageObject, MessageIdentityMask.Kind.MUSIC))) previous++; }
}
class SharedMediaHolder {
    long getAvailableActions() { return Boolean.TRUE.equals(MessageIdentityMask.resolve(MediaController.instance.playingMessageObject, MessageIdentityMask.Kind.MUSIC)) ? 48L : 0L; }
}
class ActivityHolder { static android.app.Activity instance; }
class R8PlaybackBar extends View {
    int U;
    boolean o0, W, playerShown;

    R8PlaybackBar(android.content.Context context) { super(context); }

    void g(boolean create) throws Throwable {
        MessageObject playing = MediaController.instance.playingMessageObject;
        playerShown = playing != null && Boolean.FALSE.equals(HookRegressionTest.current.callStatic(
                MessageObject.class, "isVideoMessage", new Class<?>[]{OriginalTl.Message.class}, playing.messageOwner));
    }

    static final class Click implements View.OnClickListener {
        final R8PlaybackBar b;
        int hostClicks;
        Click(R8PlaybackBar view) { b = view; }
        @Override
        public void onClick(View view) { hostClicks++; }
    }

    static final class Speed {
        final R8PlaybackBar a;
        Speed(R8PlaybackBar view) { a = view; }
        void i(int index) { MediaController.instance.setPlaybackSpeed(a.W, 1.5f); }
    }
}
class ContextView {
    final boolean isLocation;
    final int currentStyle = 0;
    final Label subtitleTextView = new Label();
    boolean isMusic = true;
    float shownSpeed;
    ContextView(boolean location) { isLocation = location; }
    void checkPlayer(boolean create) {}
    void updatePlaybackButton(boolean animated) { shownSpeed = MediaController.instance.getPlaybackSpeed(isMusic); }
    void lambda$createPlaybackSpeedButton$0(float speed) { MediaController.instance.setPlaybackSpeed(isMusic, speed); }

    static class Label {
        CharSequence text = "";
        void setText(CharSequence text, boolean animated) { this.text = text; }
        void f(CharSequence text, boolean animated) { this.text = text; }
    }
}
class ChatActivity {
    void didReceivedNotification() throws Throwable {
        HookRegressionTest.current.call(this, "Xd", new Class<?>[]{boolean.class, boolean.class}, true, false);
    }

    void Xd(boolean update, boolean scroll) throws Throwable {
        MediaController.instance.cleanupPlayer(true, true, false, false);
    }

    void updateMessagesVisiblePart(boolean inLayout) throws Throwable {
        MediaController.instance.cleanupPlayer(true, true, false, false);
    }

    void openPhotoViewerForMessage(Object cell, MessageObject target) throws Throwable {
        // Original host clears the old player before calling PhotoViewer.openPhoto.
        MediaController.instance.cleanupPlayer(true, true, false, false);
        PhotoViewer.instance.currentMessageObject = target;
        PhotoViewer.instance.videoPlayer = new VideoPlayer();
        PhotoViewer.instance.visible = true;
    }
}
