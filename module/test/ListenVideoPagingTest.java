package com.shitianyaa.nagramx.videotimer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Host notification → shared-media callback → playlist, without a live host or UI. */
final class ListenVideoPagingTest {
    private static final long DIALOG = 10L;
    private static final long TOPIC = 53L;
    private static final int ACCOUNT = 2;
    private static final int VIDEO_MEDIA_TYPE = 7;
    private static final HostBridge.Logger LOGGER = (message, error) -> {};

    static void run() {
        PlaybackController previous = PlaybackController.instance;
        try {
            emptyAndFilteredPages();
            initialCursorUsesOldestLoadedVideo();
            fillsBothSidesOfSparseInitialQueue();
            loadsAllVideosBeyondInitialTwenty();
            queueListenersAreIndependent();
            syncsHostPlaylistOnlyWhenChanged();
            overlappingPages();
            stalledPagesAreRetryable();
            cancelledCallbackCannotAffectNewSession();
            validatesPageNotification();
            picksActualHostSignature();
            failedStartIsRetryable();
            synchronousCompletionIsNotReportedAsStartFailure();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("听视频分页夹具无法初始化", e);
        } finally {
            PlaybackController.instance = previous;
        }
    }

    private static void emptyAndFilteredPages() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        List<Boolean> completions = new ArrayList<>();
        fixture.agent.loadMore(completions::add);
        fixture.lastRequest().deliver(Collections.emptyList(), false);
        TestMain.check("听视频空非末页保持加载并原位重试", fixture.requests.size() == 2
                && fixture.lastRequest().offset == 0 && fixture.lastRequest().cacheMode == 0
                && fixture.agent.isLoadingMedia() && completions.isEmpty());

        MessageObject hidden = video(50);
        hidden.hiddenSensitive = true;
        fixture.lastRequest().deliver(Collections.singletonList(hidden), false);
        TestMain.check("完全被过滤的非末页不见于队列，也不算到头",
                fixture.agent.queue().isEmpty() && fixture.agent.canLoadMore()
                        && completions.equals(Collections.singletonList(true)));
        fixture.agent.loadMore(completions::add);
        TestMain.check("下一页用过滤前的最小正数 ID 请求", fixture.lastRequest().offset == 50);
        fixture.lastRequest().deliver(Collections.emptyList(), true);
        TestMain.check("即使真正末页为空也结束且不再派发", !fixture.agent.canLoadMore()
                && !fixture.agent.isLoadingMedia() && completions.equals(Arrays.asList(true, true)));
        int sent = fixture.requests.size();
        fixture.agent.loadMore(completions::add);
        TestMain.check("末页后手动加载不会再请求宿主",
                fixture.requests.size() == sent && completions.equals(Arrays.asList(true, true, false)));
    }

    private static void initialCursorUsesOldestLoadedVideo() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        fixture.seedQueue(video(80), video(60), video(40), video(-1));
        fixture.agent.loadMore(null);
        TestMain.check("首次加载更多从最老的服务端消息继续，忽略临时负 ID",
                fixture.requests.size() == 1 && fixture.lastRequest().offset == 40 && fixture.lastRequest().minId == 0);
    }

    private static void fillsBothSidesOfSparseInitialQueue() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        MessageObject selected = fixture.controller.playingMessageObject;
        MessageObject anchor = video(60);
        MessageObject older = video(40);
        MessageObject missingBetween = video(80);
        MessageObject newer = video(120);
        MessageObject hidden = video(140);
        hidden.hiddenSensitive = true;
        fixture.seedQueue(selected, anchor);

        List<Boolean> completions = new ArrayList<>();
        fixture.agent.loadMore(completions::add);
        fixture.lastRequest().deliver(Collections.singletonList(older), true);
        Request forward = fixture.lastRequest();
        TestMain.check("向旧翻到末页后仍从原始锚点补查较新区间",
                fixture.requests.size() == 2 && forward.offset == 0 && forward.minId == 60
                        && fixture.agent.isLoadingMedia() && fixture.agent.canLoadMore() && completions.isEmpty());
        forward.observer.didReceive(Center.mediaDidLoad, ACCOUNT, DIALOG, 0, Collections.emptyList(),
                forward.guid, VIDEO_MEDIA_TYPE, true, false, forward.index);
        TestMain.check("向旧通知不能误结束向新的请求",
                fixture.agent.isLoadingMedia() && fixture.center.active == forward.observer);
        fixture.agent.loadMore(completions::add);
        forward.deliver(Arrays.asList(hidden, newer, video(100), missingBetween, video(60)), false);
        TestMain.check("合并旧页、新页和初始队列，保留已有消息实例且一次通知每个等待者",
                fixture.agent.queue().equals(Arrays.asList(newer, selected, missingBetween, anchor, older))
                        && completions.equals(Arrays.asList(true, true)) && fixture.agent.canLoadMore());

        fixture.agent.loadMore(completions::add);
        TestMain.check("较新游标取过滤前的最大正 ID，已结束的旧方向不再请求",
                fixture.requests.size() == 3 && fixture.lastRequest().offset == 0 && fixture.lastRequest().minId == 140);
        MessageObject latest = video(160);
        fixture.lastRequest().deliver(Collections.singletonList(latest), true);
        TestMain.check("两个方向都结束后队列覆盖初始列表前后及内部缺口",
                !fixture.agent.canLoadMore() && completions.equals(Arrays.asList(true, true, true))
                        && fixture.agent.queue().equals(Arrays.asList(latest, newer, selected, missingBetween, anchor, older)));
    }

    private static void loadsAllVideosBeyondInitialTwenty() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        MessageObject[] firstPage = new MessageObject[20];
        for (int i = 0; i < firstPage.length; i++) firstPage[i] = video(33 + i);
        fixture.seedQueue(firstPage);
        List<Boolean> completions = new ArrayList<>();
        fixture.agent.loadMore(completions::add);
        fixture.lastRequest().deliver(videosBetween(1, 32), true);
        fixture.lastRequest().deliver(videosBetween(34, 72), true);
        List<Object> queue = fixture.agent.queue();
        List<Integer> ids = new ArrayList<>();
        for (Object message : queue) ids.add(fixture.agent.messageId(message));
        List<Integer> expected = new ArrayList<>();
        for (int id = 72; id >= 1; id--) expected.add(id);
        TestMain.check("初始20条可继续分页为72条，重叠视频去重并保持顺序",
                ids.equals(expected));
        TestMain.check("72条视频的双向分页结束后关闭加载入口",
                !fixture.agent.canLoadMore() && completions.equals(Collections.singletonList(true)));
    }

    private static List<MessageObject> videosBetween(int first, int last) {
        List<MessageObject> messages = new ArrayList<>();
        for (int id = last; id >= first; id--) messages.add(video(id));
        return messages;
    }

    private static void queueListenersAreIndependent() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        int[] calls = new int[2];
        Runnable first = () -> calls[0]++;
        Runnable second = () -> calls[1]++;
        fixture.agent.addQueueChangedListener(first);
        fixture.agent.addQueueChangedListener(second);
        Method notify = ListenVideoAgent.class.getDeclaredMethod("notifyQueueChanged");
        notify.setAccessible(true);
        notify.invoke(fixture.agent);
        fixture.agent.removeQueueChangedListener(first);
        notify.invoke(fixture.agent);
        TestMain.check("多个队列监听器可并存且可独立移除", calls[0] == 1 && calls[1] == 2);
    }

    private static void syncsHostPlaylistOnlyWhenChanged() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        CountingPlaylist playlist = new CountingPlaylist();
        fixture.controller.playlist = playlist;
        MessageObject first = video(80);
        playlist.add(first);
        List<Object> snapshot = fixture.agent.queue();
        TestMain.check("宿主列表未变化时复用快照和合并结果",
                snapshot.equals(Collections.singletonList(first)) && fixture.agent.queue() == snapshot
                        && fixture.agent.queue() == snapshot && playlist.scans == 1);

        MessageObject second = video(60);
        playlist.add(second);
        TestMain.check("轮询发现宿主列表长度变化后合并新消息",
                fixture.agent.queue().equals(Arrays.asList(first, second)) && playlist.scans == 2);

        MessageObject replacement = video(90);
        playlist.set(0, replacement);
        int[] notified = new int[1];
        fixture.agent.addQueueChangedListener(() -> notified[0]++);
        fixture.agent.onHostPlaylistChanged();
        TestMain.check("宿主换轨事件同步原地等长替换并通知监听者",
                fixture.agent.queue().equals(Arrays.asList(replacement, first, second))
                        && playlist.scans == 3 && notified[0] == 1);
    }

    private static void overlappingPages() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        List<Boolean> completions = new ArrayList<>();
        MessageObject first = video(80);
        MessageObject second = video(60);
        MessageObject third = video(40);
        fixture.agent.loadMore(completions::add);
        fixture.agent.loadMore(completions::add);
        TestMain.check("同一页的并发调用共用一次请求", fixture.requests.size() == 1);
        fixture.lastRequest().deliver(Arrays.asList(first, second), false);
        fixture.agent.loadMore(completions::add);
        TestMain.check("重叠页以前页最小 ID 为游标", fixture.lastRequest().offset == 60);
        fixture.lastRequest().deliver(Arrays.asList(video(80), video(60), third), false);
        TestMain.check("重叠页去重并保留已有对象，正常推进不多请求",
                fixture.requests.size() == 2 && fixture.agent.queue().equals(Arrays.asList(first, second, third))
                        && completions.equals(Arrays.asList(true, true, true)));
    }

    private static void stalledPagesAreRetryable() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        List<Boolean> completions = new ArrayList<>();
        MessageObject first = video(70);
        fixture.agent.loadMore(completions::add);
        fixture.lastRequest().deliver(Collections.singletonList(first), false);
        fixture.agent.loadMore(completions::add);
        fixture.lastRequest().deliver(Arrays.asList(video(70), video(-1)), false);
        TestMain.check("游标不推进仅在原游标重试一次，不用临时负数 ID 推进",
                fixture.requests.size() == 3 && fixture.lastRequest().offset == 70
                        && fixture.lastRequest().cacheMode == 0);
        fixture.lastRequest().deliver(Collections.singletonList(video(70)), false);
        TestMain.check("重复非末页不死循环、不误判末页，失败后保留原队列",
                fixture.requests.size() == 3 && !fixture.agent.isLoadingMedia() && fixture.agent.canLoadMore()
                        && fixture.agent.queue().contains(first) && completions.equals(Arrays.asList(true, false)));
        fixture.agent.loadMore(completions::add);
        TestMain.check("停止自动重试以后可以手动重试同一游标",
                fixture.requests.size() == 4 && fixture.lastRequest().offset == 70 && fixture.lastRequest().cacheMode == 1);
        fixture.lastRequest().deliver(Collections.singletonList(video(30)), true);
        TestMain.check("手动重试后正常并入后续页并结束", !fixture.agent.canLoadMore()
                && fixture.agent.queue().contains(first) && completions.equals(Arrays.asList(true, false, true)));
    }

    private static void cancelledCallbackCannotAffectNewSession() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        List<Boolean> oldCompletion = new ArrayList<>();
        List<Boolean> newCompletion = new ArrayList<>();
        fixture.agent.loadMore(oldCompletion::add);
        Request old = fixture.lastRequest();
        fixture.agent.endSession();
        fixture.openSession();
        fixture.agent.loadMore(newCompletion::add);
        Request next = fixture.lastRequest();
        // Simulate a host dispatch that already captured the removed observer.
        old.deliver(Collections.singletonList(video(20)), true);
        TestMain.check("旧会话迟到通知不合并、不停止或完成新的同会话请求",
                fixture.agent.isLoadingMedia() && fixture.agent.canLoadMore() && fixture.agent.queue().isEmpty()
                        && oldCompletion.equals(Collections.singletonList(false)) && newCompletion.isEmpty()
                        && fixture.center.active == next.observer);
        MessageObject recent = video(75);
        next.deliver(Collections.singletonList(recent), true);
        TestMain.check("当前请求在忽略迟到通知后仍能正常完成",
                fixture.agent.queue().equals(Collections.singletonList(recent))
                        && newCompletion.equals(Collections.singletonList(true)));
    }

    private static void validatesPageNotification() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        List<Boolean> completions = new ArrayList<>();
        fixture.agent.loadMore(completions::add);
        Request page = fixture.lastRequest();
        List<MessageObject> videos = Collections.singletonList(video(36));
        page.observer.didReceive(Center.mediaDidLoad, ACCOUNT + 1, DIALOG, 0, videos, page.guid,
                VIDEO_MEDIA_TYPE, true, false, page.index);
        page.observer.didReceive(Center.mediaDidLoad, ACCOUNT, DIALOG + 1, 0, videos, page.guid,
                VIDEO_MEDIA_TYPE, true, false, page.index);
        page.observer.didReceive(Center.mediaDidLoad, ACCOUNT, DIALOG, 0, videos, page.guid + 1000,
                VIDEO_MEDIA_TYPE, true, false, page.index);
        page.observer.didReceive(Center.mediaDidLoad, ACCOUNT, DIALOG, 0, videos, page.guid,
                VIDEO_MEDIA_TYPE - 1, true, false, page.index);
        page.observer.didReceive(Center.mediaDidLoad, ACCOUNT, DIALOG, 0, videos, page.guid,
                VIDEO_MEDIA_TYPE, true, false, page.index + 1);
        TestMain.check("账号、会话、请求或媒体类型不匹配的通知均不会结束当前页",
                fixture.agent.isLoadingMedia() && fixture.agent.queue().isEmpty() && completions.isEmpty());
        page.deliver(videos, true);
        TestMain.check("有效通知保持账号与话题请求参数、并完成一次", page.account == ACCOUNT
                && page.dialog == DIALOG && page.topic == TOPIC && completions.equals(Collections.singletonList(true)));
    }

    private static void picksActualHostSignature() throws ReflectiveOperationException {
        Fixture original = new Fixture(LoaderWithDecoy.class);
        original.agent.loadMore(null);
        TestMain.check("假 12 参重载不会遮蔽真正的 11 参宿主方法",
                original.requests.size() == 1 && !original.lastRequest().skipPhotos);
        Fixture native12 = new Fixture(LoaderWith12.class);
        native12.agent.loadMore(null);
        TestMain.check("两种有效签名同时存在时原生 12 参传 skipPhotos=true",
                native12.requests.size() == 1 && native12.lastRequest().skipPhotos);
    }

    private static void failedStartIsRetryable() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        List<Boolean> completions = new ArrayList<>();
        fixture.loader.failRequest = true;
        fixture.agent.loadMore(completions::add);
        TestMain.check("宿主调用抛错时立即释放观察器和加载状态，用户可重试",
                !fixture.agent.isLoadingMedia() && fixture.agent.canLoadMore()
                        && fixture.center.active == null && completions.equals(Collections.singletonList(false)));
        TestMain.check("真正的分页启动失败记录请求序号",
                fixture.logs.contains("SharedVideoMedia 启动失败：index=1"));
        fixture.loader.failRequest = false;
        fixture.agent.loadMore(completions::add);
        if (!fixture.requests.isEmpty()) fixture.lastRequest().deliver(Collections.emptyList(), true);
        TestMain.check("反射调用失败之后下一次请求仍可成功",
                completions.equals(Arrays.asList(false, true)) && !fixture.agent.canLoadMore());
        TestMain.check("分页诊断可按请求序号关联且不输出会话和话题 ID",
                fixture.logs.stream().anyMatch(line -> line.startsWith("SharedVideoMedia 请求：index=2"))
                        && fixture.logs.stream().anyMatch(line -> line.startsWith("SharedVideoMedia 完成：index=2"))
                        && fixture.logs.stream().filter(line -> line.startsWith("SharedVideoMedia "))
                        .noneMatch(line -> line.contains("dialog=") || line.contains(", topic=")));
    }

    private static void synchronousCompletionIsNotReportedAsStartFailure() throws ReflectiveOperationException {
        Fixture fixture = new Fixture();
        fixture.loader.completeBeforeThrowing = true;
        List<Boolean> completions = new ArrayList<>();
        fixture.agent.loadMore(completions::add);
        TestMain.check("同步完成的分页只完成一次，且不记录启动失败",
                completions.equals(Collections.singletonList(true)) && !fixture.agent.isLoadingMedia()
                        && fixture.logs.stream().noneMatch(line -> line.startsWith("SharedVideoMedia 启动失败")));
    }

    private static MessageObject video(int id) {
        MessageObject message = new MessageObject(id);
        message.currentAccount = ACCOUNT;
        message.dialogId = DIALOG;
        return message;
    }

    private static final class Fixture {
        final ListenVideoAgent agent;
        final PlaybackController controller = new PlaybackController();
        final VideoBackgroundSession session = new VideoBackgroundSession(LOGGER);
        final Center center = new Center();
        final List<Request> requests = new ArrayList<>();
        final List<String> logs = new ArrayList<>();
        final Loader loader;

        Fixture() throws ReflectiveOperationException {
            this(Loader.class);
        }

        Fixture(Class<? extends Loader> loaderType) throws ReflectiveOperationException {
            loader = loaderType.getDeclaredConstructor().newInstance();
            loader.fixture = this;
            Loader.instance = loader;
            Center.instance = center;
            PlaybackController.instance = controller;
            HostBridge bridge = new HostBridge(getClass().getClassLoader(), (message, error) -> logs.add(message));
            Map<String, String> classes = new HashMap<>();
            classes.put(NagramDexProfile.KEY_CM, Connections.class.getName());
            classes.put(NagramDexProfile.KEY_MDC, loaderType.getName());
            classes.put(NagramDexProfile.KEY_NC, Center.class.getName());
            bridge.bindClasses(classes);
            Constructor<?> ctor = HostProfile.class.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            HostProfile host = (HostProfile) ctor.newInstance(bridge, 1260, "paging fixture",
                    PhotoViewer.class, PlaybackController.class, MessageObject.class, VideoPlayer.class, null, null,
                    FileLoader.class, new PhotoViewerMembers(bridge, PhotoViewer.class),
                    new MediaControllerMembers(bridge, PlaybackController.class), new VideoPlayerMembers(bridge, VideoPlayer.class),
                    new MessageObjectMembers(bridge, MessageObject.class), new MusicServiceMembers(bridge, null),
                    new PlayerUiMembers(bridge, null, null));
            agent = new ListenVideoAgent(host, new MediaControllerAgent(host, session, LOGGER), session,
                    null, null, null, null, LOGGER);
            openSession();
        }

        void openSession() throws ReflectiveOperationException {
            // Enter directly after the host has accepted background playback; no Android UI in this test.
            controller.playingMessageObject = video(100);
            session.markBackgroundActive(true);
            Field origin = ListenVideoAgent.class.getDeclaredField("origin");
            origin.setAccessible(true);
            origin.set(agent, controller.playingMessageObject);
            Field topic = ListenVideoAgent.class.getDeclaredField("topic");
            topic.setAccessible(true);
            topic.setLong(agent, TOPIC);
        }

        @SuppressWarnings("unchecked")
        void seedQueue(MessageObject... messages) throws ReflectiveOperationException {
            Field field = ListenVideoAgent.class.getDeclaredField("videos");
            field.setAccessible(true);
            Map<Integer, Object> videos = (Map<Integer, Object>) field.get(agent);
            for (MessageObject message : messages) videos.put(message.getId(), message);
            agent.seedMediaCursors();
        }

        Request lastRequest() {
            return requests.get(requests.size() - 1);
        }
    }

    // The paging fixture exposes the host list without the members required to rewrite it.
    static final class PlaybackController {
        static PlaybackController instance;
        MessageObject playingMessageObject;
        List<MessageObject> playlist = Collections.emptyList();

        static PlaybackController getInstance() {
            return instance;
        }

        MessageObject getPlayingMessageObject() {
            return playingMessageObject;
        }
    }

    private static final class CountingPlaylist extends ArrayList<MessageObject> {
        private static final long serialVersionUID = 1L;
        int scans;

        @Override public Iterator<MessageObject> iterator() {
            scans++;
            return super.iterator();
        }
    }

    interface Observer {
        void didReceive(int event, int account, Object... payload);
    }

    static final class Center {
        static final int mediaDidLoad = 95;
        static Center instance;
        Observer active;

        static Center getInstance(int account) {
            return instance;
        }

        void addObserver(Observer observer, int event) {
            active = observer;
        }

        void removeObserver(Observer observer, int event) {
            if (active == observer) active = null;
        }
    }

    static final class Connections {
        private static final Connections INSTANCE = new Connections();
        private static int nextGuid;

        static int generateClassGuid() {
            return ++nextGuid;
        }

        static Connections getInstance(int account) {
            return INSTANCE;
        }

        void cancelRequestsForGuid(int guid) {
            // The tests can still deliver an in-flight callback.
        }
    }

    static class Loader {
        static Loader instance;
        Fixture fixture;
        int account;
        boolean failRequest;
        boolean completeBeforeThrowing;

        static Loader getInstance(int account) {
            instance.account = account;
            return instance;
        }

        void loadMedia(long dialog, int count, int offset, int minId, int type, long topic, int cacheMode,
                       int guid, int index, Object reaction, String query) {
            capture(dialog, offset, minId, topic, cacheMode, guid, index, false);
        }

        void capture(long dialog, int offset, int minId, long topic, int cacheMode, int guid, int index,
                     boolean skipPhotos) {
            if (failRequest) throw new IllegalStateException("test host cannot start loading");
            Request request = new Request(account, dialog, topic, offset, minId, cacheMode, guid, index,
                    fixture.center.active, skipPhotos);
            fixture.requests.add(request);
            if (completeBeforeThrowing) {
                request.deliver(Collections.emptyList(), true);
                throw new IllegalStateException("test host threw after notifying observers");
            }
        }
    }

    static final class LoaderWithDecoy extends Loader {
        void loadMedia(long dialog, String count, int offset, int min, int type, long topic, int cacheMode,
                       int guid, int index, Object reaction, String query, boolean skipPhotos) {
            throw new AssertionError("must not bind wrong argument types");
        }
    }

    static final class LoaderWith12 extends Loader {
        void loadMedia(long dialog, int count, int offset, int minId, int type, long topic, int cacheMode,
                       int guid, int index, Object reaction, String query, boolean skipPhotos) {
            capture(dialog, offset, minId, topic, cacheMode, guid, index, skipPhotos);
        }
    }

    private static final class Request {
        final int account;
        final long dialog;
        final long topic;
        final int offset;
        final int minId;
        final int cacheMode;
        final int guid;
        final int index;
        final Observer observer;
        final boolean skipPhotos;

        Request(int account, long dialog, long topic, int offset, int minId, int cacheMode, int guid, int index,
                Observer observer, boolean skipPhotos) {
            this.account = account;
            this.dialog = dialog;
            this.topic = topic;
            this.offset = offset;
            this.minId = minId;
            this.cacheMode = cacheMode;
            this.guid = guid;
            this.index = index;
            this.observer = observer;
            this.skipPhotos = skipPhotos;
        }

        void deliver(List<MessageObject> messages, boolean end) {
            observer.didReceive(Center.mediaDidLoad, account, dialog, 0, messages, guid,
                    VIDEO_MEDIA_TYPE, end, minId != 0, index);
        }
    }
}
