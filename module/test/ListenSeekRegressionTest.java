package com.shitianyaa.nagramx.videotimer;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;

/** A seek consumes an actual playback head, not the requested UI fraction. */
final class ListenSeekRegressionTest {
    private static final class ScheduledChecks extends Handler {
        private final ArrayDeque<Runnable> tasks = new ArrayDeque<>();

        ScheduledChecks() {
            super(Looper.getMainLooper());
        }

        @Override public boolean postDelayed(Runnable task, long delayMs) {
            tasks.addLast(task);
            return true;
        }

        @Override public void removeCallbacks(Runnable task) {
            tasks.removeFirstOccurrence(task);
        }

        void runChecks() {
            int remaining = 10;
            while (!tasks.isEmpty() && remaining-- > 0) tasks.removeFirst().run();
            TestMain.check("后台进度回读有界", tasks.isEmpty());
        }
    }

    private static final class ProbePlayer extends VideoPlayer {
        int directSeeks;

        void movePlaybackHead(long position) {
            directSeeks++;
            this.position = position;
        }
    }

    private static final class Fixture {
        final ScheduledChecks checks = new ScheduledChecks();
        final ListenVideoPage page;
        final MediaController controller;
        final MessageObject target = new MessageObject(915);
        final ProbePlayer playback = new ProbePlayer();

        Fixture() throws ReflectiveOperationException {
            Constructor<HookRegressionTest> constructor = HookRegressionTest.class
                    .getDeclaredConstructor(boolean.class, boolean.class);
            constructor.setAccessible(true);
            HookRegressionTest setup = constructor.newInstance(false, true);
            controller = (MediaController) field(HookRegressionTest.class, "controller").get(setup);
            HostProfile host = (HostProfile) field(HookRegressionTest.class, "host").get(setup);
            Method fallback = ProbePlayer.class.getDeclaredMethod("movePlaybackHead", long.class);
            field(VideoPlayerMembers.class, "seekTo").set(host.player, fallback);
            VideoBackgroundSession session =
                    (VideoBackgroundSession) field(HookRegressionTest.class, "session").get(setup);
            session.markBackgroundActive(true);
            controller.playingMessageObject = target;
            controller.videoPlayer = playback;
            controller.isPaused = true;
            playback.playing = false;
            playback.position = 15_000L;

            NagramXHooks hooks = (NagramXHooks) field(HookRegressionTest.class, "hooks").get(setup);
            ListenVideoAgent agent = (ListenVideoAgent) field(NagramXHooks.class, "listen").get(hooks);
            field(ListenVideoAgent.class, "origin").set(agent, target);

            Method allocate = HookRegressionTest.class.getDeclaredMethod("allocate", Class.class);
            allocate.setAccessible(true);
            page = (ListenVideoPage) allocate.invoke(null, ListenVideoPage.class);
            field(ListenVideoPage.class, "player").set(page, agent);
            field(ListenVideoPage.class, "main").set(page, checks);
        }

        void drag(float fraction) {
            page.onSeekPressed(true);
            page.onSeekDrag(true, fraction);
            page.onSeekPressed(false);
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    static void run() {
        try {
            Fixture silent = new Fixture();
            silent.drag(0.5f);
            TestMain.check("宿主 void 跳转无异常但实际播放头未动的夹具成立",
                    silent.controller.lastSeekFraction == 0.5f && silent.playback.position == 15_000L);
            silent.checks.runChecks();
            TestMain.check("同一播放器无反馈时仅回退一次，实际跳到中间并保持暂停",
                    silent.playback.position == 60_000L && silent.playback.directSeeks == 1
                            && silent.controller.isPaused && !silent.playback.playing);

            Fixture buffered = new Fixture();
            buffered.playback.state = 2;
            buffered.drag(0.75f);
            if (!buffered.checks.tasks.isEmpty()) buffered.checks.tasks.removeFirst().run();
            TestMain.check("播放器仍在缓冲时不发出另一条跳转", buffered.playback.directSeeks == 0);
            buffered.playback.state = 3;
            buffered.playback.position = 90_100L;
            buffered.checks.runChecks();
            TestMain.check("缓冲后宿主自行跳到目标附近，不重复改实际播放头",
                    buffered.playback.position == 90_100L && buffered.playback.directSeeks == 0);

            Fixture resumed = new Fixture();
            resumed.controller.isPaused = false;
            resumed.playback.playing = true;
            resumed.drag(0.25f);
            resumed.playback.position = 30_120L;
            resumed.checks.runChecks();
            TestMain.check("恢复后播放中的跳转已到位时，保留实际位置和播放状态",
                    resumed.playback.position == 30_120L && resumed.playback.directSeeks == 0
                            && resumed.playback.playing && !resumed.controller.isPaused);

            Fixture switched = new Fixture();
            switched.page.onSeekPressed(true);
            switched.controller.playingMessageObject = new MessageObject(916);
            ProbePlayer newer = new ProbePlayer();
            newer.position = 3_000L;
            switched.controller.videoPlayer = newer;
            // Some delegates report release before the final drag callback.
            switched.page.onSeekPressed(false);
            switched.page.onSeekDrag(true, 0.9f);
            switched.checks.runChecks();
            TestMain.check("先松手再收到旧视频的拖动回调，不能请求跳转新视频",
                    switched.controller.lastSeekFraction == 0f && newer.position == 3_000L && newer.directSeeks == 0);

            Fixture cancelled = new Fixture();
            cancelled.page.onSeekPressed(true);
            boolean handled = cancelled.page.dispatchSeekCancel(() -> {
                cancelled.page.onSeekDrag(true, 0.9f);
                return true;
            });
            TestMain.check("取消事件分发期间即使宿主发送最终位置也不会跳转",
                    handled && cancelled.controller.lastSeekFraction == 0f);
            cancelled.page.onSeekPressed(true);
            cancelled.page.dispatchSeekCancel(() -> false);
            cancelled.page.onSeekDrag(true, 0.5f);
            TestMain.check("拖动取消后无障碍跳转无需新触摸即可生效",
                    cancelled.controller.lastSeekFraction == 0.5f);

            Fixture unknown = new Fixture();
            unknown.drag(0.5f);
            unknown.playback.position = MediaControllerAgent.TIME_UNSET;
            unknown.checks.runChecks();
            TestMain.check("位置尚未可读，不能把未知时间轴当作静默拒绝并强行回退",
                    unknown.playback.position == MediaControllerAgent.TIME_UNSET && unknown.playback.directSeeks == 0);

            Fixture replaced = new Fixture();
            replaced.drag(0.75f);
            ProbePlayer replacement = new ProbePlayer();
            replacement.position = 7_000L;
            replaced.controller.videoPlayer = replacement;
            replaced.checks.runChecks();
            TestMain.check("同一消息更换播放器实例后，旧回读不重试或修改任何播放器",
                    replaced.playback.directSeeks == 0 && replacement.directSeeks == 0
                            && replacement.position == 7_000L);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("后台进度回读测试夹具未就绪", e);
        }
    }
}
