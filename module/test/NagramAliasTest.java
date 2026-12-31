package com.shitianyaa.nagramx.videotimer;

import android.app.Activity;
import android.view.View;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 官网 Nagram（R8 混淆宿主）的 DexKit 模型、成员别名、签名自适应与回退路径回归测试。
 */
final class NagramAliasTest {

    interface FakeResourcesProvider {
        int getColor(int key);
    }

    interface FakeVideoPlayerDelegate {
        void onStateChanged(boolean playWhenReady, int playbackState);
    }

    interface FakeNotificationObserver {
        void didReceivedNotification(int id, int account, Object... args);
    }

    static final class FakeDarkProvider implements FakeResourcesProvider {
        @Override
        public int getColor(int key) {
            return key == 42 ? 0xFF123456 : 0;
        }
    }

    static final class FakeThemeColors {
        static int getIntKey(String name) {
            if ("windowBackgroundWhite".equals(name)) return 42;
            return -1;
        }
    }

    static final class FakeTheme {
        static int getColorFromProvider(int key, FakeResourcesProvider provider) {
            return provider == null ? (key == 42 ? 0xFF654321 : 0) : provider.getColor(key);
        }
    }

    static final class FakeLocaleController {
        static String lookupPluralTemplate(int count, String key) {
            if (!"Minutes".equals(key) || count == 45) {
                return "LOC_ERR:" + key;
            }
            if (count == 15) {
                return "%2$d 分钟";
            }
            if (count == 25) {
                return String.format("%d 分钟", count);
            }
            return "%1$d 分钟";
        }
    }

    static final class FakeFileLoader {
        static FakeFileLoader instance = new FakeFileLoader();
        Object loadedDoc;
        boolean loadedForPlayer;

        static FakeFileLoader xGetInst(int account) {
            return instance;
        }

        void xSetLoading(Document doc, boolean val) {
            loadedDoc = doc;
            loadedForPlayer = val;
        }

        static Object xClosest(int maxWidth, ArrayList<?> thumbs) {
            return thumbs != null && !thumbs.isEmpty() ? maxWidth + ":" + thumbs.get(0) : null;
        }

        String p4(String a, int b, int c, int d) {
            return "load4:" + a + ":" + b;
        }

        String o5(String a, int b, int c, int d, String e) {
            return "load5:" + a + ":" + e;
        }
    }

    static final class FakePhotoViewer {
        FakeVideoPlayer vp;
        FakeMessageObject currentMessageObject;
        FakeVideoMenu videoItem;
        Activity parentActivity;
        boolean isPlaying = true;
        boolean playerInjected;

        void setParentActivity(Activity activity, Object fragment, Object provider) {
            parentActivity = activity;
        }

        String X1(FakeMessageObject msg, FakeChatActivity chat, long a, long b, long c, Object provider) {
            return "single";
        }

        String a2(ArrayList<?> list, int idx, long a, long b, long c, Object provider) {
            return "list:" + idx;
        }

        void xClose(boolean a, boolean b) {
        }
    }

    static final class FakeVideoMenu {
        View xAddItem(int id, int icon, String label) {
            return null;
        }
    }

    static final class LegacyVideoMenu {
        View addSubItem(int id, int icon, CharSequence label) {
            return null;
        }
    }

    static final class LegacyPhotoViewer {
        LegacyVideoMenu videoItem;
    }

    static final class FakeChatActivity {
    }

    static class FakeBaseSheet {
        String customField = "init";
    }

    static final class FakeSubAlert extends FakeBaseSheet {
    }

    static final class FakeSubItem {
        final CharSequence marker;
        final FakeResourcesProvider provider;
        final boolean a;
        final boolean b;
        int lastC1;
        int lastC2;
        int lastC3;
        boolean lastEnabled;

        FakeSubItem(CharSequence marker, FakeResourcesProvider provider, boolean a, boolean b) {
            this.marker = marker;
            this.provider = provider;
            this.a = a;
            this.b = b;
        }

        void xColor4(int c1, int c2, int c3, boolean enabled) {
            lastC1 = c1;
            lastC2 = c2;
            lastC3 = c3;
            lastEnabled = enabled;
        }

        String xLayer(int color, String layer) {
            return layer + "@" + color;
        }
    }

    static final class Document {
    }

    static final class FakeMessageObject {
        int currentAccount = 2;
        float audioProgress;
        int audioProgressMs;
        int audioProgressSec;
        int rejectedDelegateInstantiations;
        final Document doc = new Document();

        int xGetId() {
            return 777;
        }

        double xGetDuration() {
            return 12.0;
        }

        boolean xIsVideo() {
            return true;
        }

        Document xGetDoc() {
            return doc;
        }
    }

    static final class FakeExoPlayer {
        int xState() {
            return 3;
        }

        boolean xReady() {
            return true;
        }

        FakePlaybackParameters xParams() {
            return new FakePlaybackParameters();
        }
    }

    static final class FakePlaybackParameters {
        final float a = 1.5f;
        final float b = 0.98f;
    }

    static final class FakeVideoPlayer {
        FakeVideoPlayerDelegate delegate;
        final FakeExoPlayer exo = new FakeExoPlayer();
        android.view.TextureView tex;
        android.view.SurfaceView surf;
        boolean looping = true;

        void setLooping(boolean enabled) {
            looping = enabled;
        }

        void xSetTracks(List<?> tracks) {
            throw new AssertionError("Playlist method used to set the player delegate");
        }
    }

    static final class RejectedMcDelegate {
        RejectedMcDelegate(FakeMediaController controller, int tag, FakeMessageObject message,
                           int[] playCount, boolean destroyAtEnd) {
            message.rejectedDelegateInstantiations++;
        }
    }

    static final class FakeMcDelegate implements FakeVideoPlayerDelegate {
        final FakeMediaController controller;
        final int tag;
        final FakeMessageObject message;
        final int[] playCount;
        final boolean destroyAtEnd;

        FakeMcDelegate(FakeMediaController controller, int tag, FakeMessageObject message,
                       int[] playCount, boolean destroyAtEnd) {
            this.controller = controller;
            this.tag = tag;
            this.message = message;
            this.playCount = playCount;
            this.destroyAtEnd = destroyAtEnd;
        }

        @Override
        public void onStateChanged(boolean playWhenReady, int playbackState) {
        }
    }

    static final class FakeNotificationCenter {
        static final FakeNotificationCenter inst = new FakeNotificationCenter();
        static final int evtStart = 91;
        static final int evtState = 92;
        static final int evtMedia = 93;
        int lastPostedId;
        Object[] lastPostedArgs;

        static FakeNotificationCenter xGetInst(int account) {
            return inst;
        }

        void xAdd(FakeNotificationObserver obs, int id) {
        }

        void xRemove(FakeNotificationObserver obs, int id) {
        }

        void xPost(int id, Object... args) {
            lastPostedId = id;
            lastPostedArgs = args;
        }
    }

    static final class FakeConnectionsManager {
        static final FakeConnectionsManager inst = new FakeConnectionsManager();

        static FakeConnectionsManager getInstance(int account) {
            return inst;
        }

        static int generateClassGuid() {
            return 55;
        }

        void cancelRequestsForGuid(int guid) {
        }
    }

    static final class FakeMediaDataController {
        static final FakeMediaDataController inst = new FakeMediaDataController();
        long calledDialog;
        int calledType;
        String calledHash;
        int calledParamCount;

        static FakeMediaDataController xGetInst(int account) {
            return inst;
        }

        void O0(long dialog, int count, int offset, int maxId, int type, long topic,
                int fromCache, int guid, int flags, Object callback, String hash) {
            calledDialog = dialog;
            calledType = type;
            calledHash = hash;
            calledParamCount = 11;
        }
    }

    static final class FakeMediaController {
        static final FakeMediaController inst = new FakeMediaController();
        FakeVideoPlayer videoPlayer;
        FakeVideoPlayer audioPlayer;
        FakeMessageObject playingMessage;
        FakeMessageObject goingToShow = new FakeMessageObject();
        boolean isPaused = true;
        boolean playerWasReady = true;
        boolean currentAspectRatioReady = true;
        int playerNum = 4;
        boolean audioFocusRequested;
        boolean volumeUpdated;
        boolean progressTimerStarted;
        boolean clearedPlaylist;
        float lastSpeedValue;
        boolean lastSpeedUser;

        static FakeMediaController xGetInst() {
            return inst;
        }

        void xClearPlaylist() {
            clearedPlaylist = true;
        }

        void xAudioFocus(FakeMessageObject msg) {
            audioFocusRequested = true;
        }

        void xUpdateVol() {
            volumeUpdated = true;
        }

        void xStartTimer() {
            progressTimerStarted = true;
        }

        boolean xSetSpeed(String unrelated, boolean notify) {
            return false;
        }

        boolean xSetSpeed(float speed, boolean notify) {
            lastSpeedValue = speed;
            lastSpeedUser = notify;
            return true;
        }
    }

    static NagramDexProfile.MethodSpec methodSpec(Class<?> type, String name, List<String> params) {
        for (Method method : type.getDeclaredMethods()) {
            if (!name.equals(method.getName())) continue;
            List<String> actual = new ArrayList<>();
            for (Class<?> parameter : method.getParameterTypes()) actual.add(parameter.getName());
            if (params.equals(actual) && !method.isBridge()) {
                return new NagramDexProfile.MethodSpec(type.getName(), name, params, method.getReturnType().getName());
            }
        }
        throw new AssertionError("Missing fixture: " + type.getName() + "." + name + params);
    }

    private static NagramDexProfile buildSampleProfile() {
        Map<String, String> cls = new HashMap<>();
        for (String key : NagramDexProfile.CORE_CLASS_KEYS) {
            cls.put(key, FakeMessageObject.class.getName());
        }
        cls.put(NagramDexProfile.KEY_PV, FakePhotoViewer.class.getName());
        cls.put(NagramDexProfile.KEY_ABMI, FakeVideoMenu.class.getName());
        cls.put(NagramDexProfile.KEY_MC, FakeMediaController.class.getName());
        cls.put(NagramDexProfile.KEY_VP, FakeVideoPlayer.class.getName());
        cls.put(NagramDexProfile.KEY_VPD, FakeVideoPlayerDelegate.class.getName());
        cls.put(NagramDexProfile.KEY_MC_VPD, FakeMcDelegate.class.getName());
        cls.put(NagramDexProfile.KEY_MO, FakeMessageObject.class.getName());
        cls.put(NagramDexProfile.KEY_EXO, FakeExoPlayer.class.getName());
        cls.put(NagramDexProfile.KEY_FL, FakeFileLoader.class.getName());
        cls.put(NagramDexProfile.KEY_MDC, FakeMediaDataController.class.getName());
        cls.put(NagramDexProfile.KEY_CM, FakeConnectionsManager.class.getName());
        cls.put(NagramDexProfile.KEY_NC, FakeNotificationCenter.class.getName());
        cls.put(NagramDexProfile.KEY_LC, FakeLocaleController.class.getName());
        cls.put(NagramDexProfile.KEY_THEME, FakeTheme.class.getName());
        cls.put(NagramDexProfile.KEY_RP, FakeResourcesProvider.class.getName());
        cls.put(NagramDexProfile.KEY_TC, FakeThemeColors.class.getName());
        cls.put(NagramDexProfile.KEY_DTP, FakeDarkProvider.class.getName());
        cls.put(NagramDexProfile.KEY_BS, FakeBaseSheet.class.getName());
        cls.put(NagramDexProfile.KEY_ABMSI, FakeSubItem.class.getName());
        cls.put(NagramDexProfile.KEY_CA, FakeChatActivity.class.getName());
        cls.put(NagramDexProfile.KEY_MPS, FakeMediaController.class.getName());
        cls.put(NagramDexProfile.KEY_PRVV, FakeBaseSheet.class.getName());
        cls.put(NagramDexProfile.KEY_APA, FakeBaseSheet.class.getName());
        cls.put(NagramDexProfile.KEY_IO, FakeBaseSheet.class.getName());
        cls.put(NagramDexProfile.KEY_NP, FakeBaseSheet.class.getName());

        Map<String, NagramDexProfile.MethodSpec> meth = new HashMap<>();
        for (String key : NagramDexProfile.CORE_METHOD_KEYS) {
            meth.put(key, methodSpec(FakeMessageObject.class, "xGetId", Collections.emptyList()));
        }
        meth.put("fl.loadFile4", methodSpec(FakeFileLoader.class, "p4",
                Arrays.asList("java.lang.String", "int", "int", "int")));
        meth.put("fl.loadFile5", methodSpec(FakeFileLoader.class, "o5",
                Arrays.asList("java.lang.String", "int", "int", "int", "java.lang.String")));
        meth.put("fl.getInstance", methodSpec(FakeFileLoader.class, "xGetInst", Collections.singletonList("int")));
        meth.put("fl.setLoadingVideoForPlayer", methodSpec(FakeFileLoader.class, "xSetLoading",
                Arrays.asList(Document.class.getName(), "boolean")));
        meth.put("fl.getClosestPhotoSizeWithSize", methodSpec(FakeFileLoader.class, "xClosest",
                Arrays.asList("int", ArrayList.class.getName())));

        meth.put("pv.openPhoto", methodSpec(FakePhotoViewer.class, "X1",
                Arrays.asList(FakeMessageObject.class.getName(), FakeChatActivity.class.getName(),
                        "long", "long", "long", Object.class.getName())));
        meth.put("pv.openPhotoList", methodSpec(FakePhotoViewer.class, "a2",
                Arrays.asList(ArrayList.class.getName(), "int", "long", "long", "long", Object.class.getName())));
        meth.put("pv.closePhoto", methodSpec(FakePhotoViewer.class, "xClose",
                Arrays.asList("boolean", "boolean")));
        meth.put("abmi.addSubItem", methodSpec(FakeVideoMenu.class, "xAddItem",
                Arrays.asList("int", "int", String.class.getName())));
        meth.put("mo.isVideo", methodSpec(FakeMessageObject.class, "xIsVideo", Collections.emptyList()));

        meth.put("abmsi.setEnabledByColor4", methodSpec(FakeSubItem.class, "xColor4",
                Arrays.asList("int", "int", "int", "boolean")));
        meth.put("rliv.setLayerColor", methodSpec(FakeSubItem.class, "xLayer",
                Arrays.asList("int", "java.lang.String")));
        meth.put("lc.formatPluralString", methodSpec(FakeLocaleController.class, "lookupPluralTemplate",
                Arrays.asList("int", "java.lang.String")));
        meth.put("tc.getIntKey", methodSpec(FakeThemeColors.class, "getIntKey", Collections.singletonList("java.lang.String")));
        meth.put("theme.getColorRp", methodSpec(FakeTheme.class, "getColorFromProvider", Arrays.asList("int", FakeResourcesProvider.class.getName())));
        meth.put("dtp.getColor", methodSpec(FakeDarkProvider.class, "getColor", Collections.singletonList("int")));

        meth.put("mc.getInstance", methodSpec(FakeMediaController.class, "xGetInst", Collections.emptyList()));
        meth.put("mc.clearPlaylist", methodSpec(FakeMediaController.class, "xClearPlaylist", Collections.emptyList()));
        meth.put("mc.requestAudioFocus", methodSpec(FakeMediaController.class, "xAudioFocus",
                Collections.singletonList(FakeMessageObject.class.getName())));
        meth.put("mc.updateVolume", methodSpec(FakeMediaController.class, "xUpdateVol", Collections.emptyList()));
        meth.put("mc.startProgressTimer", methodSpec(FakeMediaController.class, "xStartTimer", Collections.emptyList()));
        meth.put("mc.setPlaybackSpeed", methodSpec(FakeMediaController.class, "xSetSpeed",
                Arrays.asList("float", "boolean")));

        meth.put("mo.getId", methodSpec(FakeMessageObject.class, "xGetId", Collections.emptyList()));
        meth.put("mo.getDuration", methodSpec(FakeMessageObject.class, "xGetDuration", Collections.emptyList()));
        meth.put("mo.getDocument", methodSpec(FakeMessageObject.class, "xGetDoc", Collections.emptyList()));

        meth.put("exo.getPlaybackState", methodSpec(FakeExoPlayer.class, "xState", Collections.emptyList()));
        meth.put("exo.getPlayWhenReady", methodSpec(FakeExoPlayer.class, "xReady", Collections.emptyList()));
        meth.put("exo.getPlaybackParameters", methodSpec(FakeExoPlayer.class, "xParams", Collections.emptyList()));

        meth.put("nc.getInstance", methodSpec(FakeNotificationCenter.class, "xGetInst", Collections.singletonList("int")));
        meth.put("nc.addObserver", methodSpec(FakeNotificationCenter.class, "xAdd",
                Arrays.asList(FakeNotificationObserver.class.getName(), "int")));
        meth.put("nc.removeObserver", methodSpec(FakeNotificationCenter.class, "xRemove",
                Arrays.asList(FakeNotificationObserver.class.getName(), "int")));
        meth.put("nc.postNotificationName", methodSpec(FakeNotificationCenter.class, "xPost",
                Arrays.asList("int", Object[].class.getName())));

        meth.put("mdc.getInstance", methodSpec(FakeMediaDataController.class, "xGetInst", Collections.singletonList("int")));
        meth.put("mdc.loadMedia", methodSpec(FakeMediaDataController.class, "O0",
                Arrays.asList("long", "int", "int", "int", "int", "long", "int", "int", "int",
                        Object.class.getName(), "java.lang.String")));

        Map<String, NagramDexProfile.FieldSpec> fld = new HashMap<>();
        fld.put("mo.messageOwner", new NagramDexProfile.FieldSpec(
                FakeMessageObject.class.getName(), "currentAccount", "int"));
        fld.put("mo.currentAccount", new NagramDexProfile.FieldSpec(
                FakeMessageObject.class.getName(), "currentAccount", "int"));
        fld.put("mo.audioProgress", new NagramDexProfile.FieldSpec(
                FakeMessageObject.class.getName(), "audioProgress", "float"));
        fld.put("mo.audioProgressMs", new NagramDexProfile.FieldSpec(
                FakeMessageObject.class.getName(), "audioProgressMs", "int"));
        fld.put("mo.audioProgressSec", new NagramDexProfile.FieldSpec(
                FakeMessageObject.class.getName(), "audioProgressSec", "int"));
        fld.put("bs.customView", new NagramDexProfile.FieldSpec(
                FakeBaseSheet.class.getName(), "customField", "java.lang.String"));
        fld.put("pv.videoPlayer", new NagramDexProfile.FieldSpec(
                FakePhotoViewer.class.getName(), "vp", FakeVideoPlayer.class.getName()));
        fld.put("vp.delegate", new NagramDexProfile.FieldSpec(
                FakeVideoPlayer.class.getName(), "delegate", FakeVideoPlayerDelegate.class.getName()));
        fld.put("vp.exoPlayer", new NagramDexProfile.FieldSpec(
                FakeVideoPlayer.class.getName(), "exo", FakeExoPlayer.class.getName()));
        fld.put("vp.speed", new NagramDexProfile.FieldSpec(
                FakePlaybackParameters.class.getName(), "a", "float"));
        fld.put("vp.textureView", new NagramDexProfile.FieldSpec(
                FakeVideoPlayer.class.getName(), "tex", android.view.TextureView.class.getName()));
        fld.put("vp.surfaceView", new NagramDexProfile.FieldSpec(
                FakeVideoPlayer.class.getName(), "surf", android.view.SurfaceView.class.getName()));
        fld.put("mc.videoPlayer", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "videoPlayer", FakeVideoPlayer.class.getName()));
        fld.put("mc.playingMessage", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "playingMessage", FakeMessageObject.class.getName()));
        fld.put("mc.goingToShowMessage", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "goingToShow", FakeMessageObject.class.getName()));
        fld.put("mc.isPaused", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "isPaused", "boolean"));
        fld.put("mc.playerWasReady", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "playerWasReady", "boolean"));
        fld.put("mc.currentAspectRatioReady", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "currentAspectRatioReady", "boolean"));
        fld.put("mc.playerNum", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "playerNum", "int"));
        fld.put("mc.audioPlayer", new NagramDexProfile.FieldSpec(
                FakeMediaController.class.getName(), "audioPlayer", FakeVideoPlayer.class.getName()));
        fld.put("nc.messagePlayingDidStart", new NagramDexProfile.FieldSpec(
                FakeNotificationCenter.class.getName(), "evtStart", "int"));
        fld.put("nc.messagePlayingPlayStateChanged", new NagramDexProfile.FieldSpec(
                FakeNotificationCenter.class.getName(), "evtState", "int"));
        fld.put("nc.mediaDidLoad", new NagramDexProfile.FieldSpec(
                FakeNotificationCenter.class.getName(), "evtMedia", "int"));

        return new NagramDexProfile(cls, meth, fld);
    }

    static final class Peer {}
    static final class InputPeer {}
    static final class ObfuscatedFwdHeader {
        String from_name;
        Peer from_id;
    }
    static final class FakeMessage {
        String message;
        ObfuscatedFwdHeader fwd_from;
        Peer from_id;
        Peer peer_id;
    }

    static final class FakeDialogObject {
        static long a(Peer peer) { return -42L; }
        static long a(InputPeer peer) { throw new AssertionError("Wrong peer overload"); }
    }

    private static void testPeerDialogId() {
        NagramDexProfile profile = new NagramDexProfile(
                Collections.singletonMap(NagramDexProfile.KEY_DLGO, FakeDialogObject.class.getName()),
                Collections.singletonMap("dlgo.getPeerDialogId", methodSpec(FakeDialogObject.class,
                        "a", Collections.singletonList(Peer.class.getName()))), Collections.emptyMap());
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        for (NagramDexProfile source : Arrays.asList(profile, NagramDexProfile.fromProperties(profile.toProperties()))) {
            bridge.bindClasses(source.classes);
            bridge.bindMemberAliases(NagramNames.build(source));
            Class<?> owner = bridge.loadClass(NagramDexProfile.KEY_DLGO);
            Method method = bridge.findMethod(owner, "getPeerDialogId", 1);
            String path = source == profile ? "首次解析" : "缓存恢复";
            TestMain.check(path + "绑定 Peer 方法并保留负会话 ID",
                    Long.valueOf(-42L).equals(bridge.invoke(null, method, new Peer())));
            TestMain.check(path + "不混用 InputPeer 重载",
                    bridge.findMethod(owner, "getPeerDialogId", InputPeer.class) == null);
        }
        HostBridge tlBridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        tlBridge.bindClasses(Collections.singletonMap("org.telegram.tgnet.TLRPC$Message", FakeMessage.class.getName()));
        TlMembers tl = new TlMembers(tlBridge);
        TestMain.check("TlMembers 从 fwd_from 字段推导混淆后的转发头类型",
                tl.peerId != null && tl.fwdFrom != null && tl.fwdFromName != null && tl.fwdFromId != null);
    }

    static final class PlaybackControls {
        float value;
        boolean animated;
        void setValue(float value, boolean animated) { this.value = value; this.animated = animated; }
        void setProgress(boolean animated, float value) { setValue(value, animated); }
        void setProgress(float value) { setValue(value, false); }
    }

    private static void testPlaybackControls() {
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        class ModernSheet {
            int color;
            void fixNavigationBar(int value) { color = value; }
        }
        class LegacySheet {
            boolean fixed;
            void fixNavigationBar() { fixed = true; }
        }
        ModernSheet modern = new ModernSheet();
        LegacySheet legacy = new LegacySheet();
        VideoSleepTimerSheet.fixNavigationBar(bridge, modern, 0xff223344);
        VideoSleepTimerSheet.fixNavigationBar(bridge, legacy, 0xff223344);
        TestMain.check("新版底栏应用背景色，旧版兼容无参入口", modern.color == 0xff223344 && legacy.fixed);
        PlaybackControls controls = new PlaybackControls();
        HostListenControls.applyAnimatedValue(bridge, controls,
                HostListenControls.animatedSetter(bridge, PlaybackControls.class, "setValue"), 1.5f, true);
        TestMain.check("普通倍速控件按值和动画标记传参", controls.value == 1.5f && controls.animated);
        HostListenControls.applyAnimatedValue(bridge, controls,
                HostListenControls.animatedSetter(bridge, PlaybackControls.class, "setProgress"), 0.3f, false);
        TestMain.check("Telegram 进度控件兼容动画标记在前", controls.value == 0.3f && !controls.animated);
        HostListenControls.applyAnimatedValue(bridge, controls,
                bridge.findMethod(PlaybackControls.class, "setProgress", float.class), 0.8f, true);
        TestMain.check("单参进度控件直接设置值", controls.value == 0.8f && !controls.animated);
    }

    static void run() {
        testPlaybackControls();
        testPeerDialogId();
        List<String> wrappers = Arrays.asList("other", "viewer");
        List<String> single = Collections.singletonList("viewer");
        TestMain.check("同签名菜单方法按视频查看器调用消歧",
                single.equals(NagramDexResolver.menuItemCandidates(wrappers, "viewer"::equals)));
        TestMain.check("唯一菜单方法无需额外调用证据",
                single.equals(NagramDexResolver.menuItemCandidates(single, name -> false)));
        TestMain.check("菜单方法无证据或仍有歧义时不猜测",
                NagramDexResolver.menuItemCandidates(wrappers, name -> false).isEmpty()
                && NagramDexResolver.menuItemCandidates(wrappers, name -> true).size() > 1);
        System.out.println("\n[NagramAliasTest] R8 别名、DexKit 缓存、自适应调用与手动转交");
        testPackageConstants();
        testDexProfileCacheAndFingerprint();
        testLoadableProfile();
        testExactMethodAliases();
        testAccountEvidence();
        testCovariantReturnDescriptors();
        testDocumentGetterEvidence();
        testMemberAliasesAndAdaptiveCalls();
        testThemeColorsAndLocalePluralFallback();
        testManualInjectAndSharedMedia11Arg();
    }

    private static void testPackageConstants() {
        TestMain.check("原版 Telegram 主进程使用混淆绑定",
                HostProfile.isSupportedPackage("org.telegram.messenger")
                        && HostProfile.usesDexKit("org.telegram.messenger")
                        && "Telegram".equals(HostProfile.hostDisplayName("org.telegram.messenger"))
                        && HostProfile.isSupportedPackage("org.telegram.messenger.web")
                        && HostProfile.usesDexKit("org.telegram.messenger.web")
                        && "Telegram".equals(HostProfile.hostDisplayName("org.telegram.messenger.web")));
        TestMain.check("排除 Telegram 子进程及其他包名",
                !HostProfile.isSupportedPackage("org.telegram.messenger:push")
                        && !HostProfile.isSupportedPackage("org.telegram.messenger.web:push")
                        && !HostProfile.usesDexKit("top.nkbe.niagram"));
        TestMain.check("保留 Nagram 混淆绑定和 NagramX 原名绑定",
                HostProfile.usesDexKit(HostProfile.PACKAGE_NAGRAM)
                        && !HostProfile.usesDexKit(HostProfile.PACKAGE_NAGRAMX));
        TestMain.check("支持官方 Nagram 包名",
                HostProfile.isSupportedPackage(HostProfile.PACKAGE_NAGRAMX)
                        && HostProfile.isSupportedPackage(HostProfile.PACKAGE_NAGRAM)
                        && !HostProfile.isSupportedPackage("top.nkbe.niagram"));
        TestMain.check("宿主显示名称映射 NagramX 与 Nagram",
                "NagramX".equals(HostProfile.hostDisplayName(HostProfile.PACKAGE_NAGRAMX))
                        && "Nagram".equals(HostProfile.hostDisplayName(HostProfile.PACKAGE_NAGRAM)));
    }

    private static void testDexProfileCacheAndFingerprint() {
        NagramDexProfile profile = buildSampleProfile();
        TestMain.check("核心规则满足 hasMinimumCore", NagramDexProfile.hasMinimumCore(profile));
        TestMain.check("数组类型转换与 Class.getName 一致",
                "[Ljava.lang.Object;".equals(NagramDexProfile.toJavaTypeName("java.lang.Object[]"))
                        && "[[I".equals(NagramDexProfile.toJavaTypeName("int[][]"))
                        && "int".equals(NagramDexProfile.toJavaTypeName("int")));

        try {
            File dir = Files.createTempDirectory("nagram-dex-test").toFile();
            dir.deleteOnExit();
            File fakeApk = new File(dir, "base.apk");
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(fakeApk))) {
                zos.putNextEntry(new ZipEntry("classes.dex"));
                zos.write(new byte[]{1, 2, 3, 4});
                zos.closeEntry();
                zos.putNextEntry(new ZipEntry("classes2.dex"));
                zos.write(new byte[]{5, 6, 7});
                zos.closeEntry();
                zos.putNextEntry(new ZipEntry("assets/ignored.txt"));
                zos.write(new byte[]{9});
                zos.closeEntry();
            }
            fakeApk.deleteOnExit();

            String fp = NagramDexProfile.dexFingerprint(Collections.singletonList(fakeApk));
            TestMain.check("DEX 指纹包含 classes.dex 与 classes2.dex",
                    fp.contains("classes.dex:4:") && fp.contains("classes2.dex:3:") && !fp.contains("ignored.txt"));

            File cache = new File(dir, "cache/nagram-dex.properties");
            NagramDexProfile.writeCache(cache, fp, profile);
            NagramDexProfile loaded = NagramDexProfile.readCache(cache, fp);
            TestMain.check("同指纹命中 DexKit 缓存并完整反序列化",
                    loaded != null
                            && FakePhotoViewer.class.getName().equals(loaded.classes.get(NagramDexProfile.KEY_PV))
                            && "O0".equals(loaded.methods.get("mdc.loadMedia").methodName)
                            && "O0".length() == 2);
            TestMain.check("APK 指纹变化后缓存失效", NagramDexProfile.readCache(cache, fp + "diff") == null);

            File split = new File(dir, "split_config.arm64_v8a.apk");
            split.deleteOnExit();
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(split))) {
                out.putNextEntry(new ZipEntry("lib/arm64-v8a/libtest.so"));
                out.write(new byte[]{1, 2});
                out.closeEntry();
            }
            String bundle = NagramDexProfile.dexFingerprint(Arrays.asList(fakeApk, split));
            TestMain.check("Telegram 无 DEX 配置分包保留主包指纹并区分安装组合",
                    bundle.startsWith(fp + "|" + split.getName() + "#")
                            && NagramDexProfile.readCache(cache, bundle) == null);
            NagramDexProfile.writeCache(cache, bundle, profile);
            TestMain.check("分包组合不变时命中缓存", NagramDexProfile.readCache(cache, bundle) != null);
            NagramDexProfile.writeCache(cache, fp, profile);
            Properties stale = new Properties();
            try (FileInputStream in = new FileInputStream(cache)) {
                stale.load(in);
            }
            stale.setProperty("rules", "0");
            try (FileOutputStream out = new FileOutputStream(cache)) {
                stale.store(out, "same APK and complete bindings; only rules changed");
            }
            TestMain.check("仅规则版本不同也拒绝原本有效的缓存", NagramDexProfile.readCache(cache, fp) == null);
        } catch (Exception e) {
            throw new AssertionError("DEX fingerprint/cache test failed", e);
        }
    }

    private static void testLoadableProfile() {
        NagramDexProfile base = buildSampleProfile();
        HostBridge.Logger logger = (message, failure) -> {};
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), logger);
        Map<String, String> classes = new HashMap<>(base.classes);
        Map<String, NagramDexProfile.MethodSpec> methods = new HashMap<>(base.methods);
        Map<String, NagramDexProfile.FieldSpec> fields = new HashMap<>(base.fields);
        classes.put(NagramDexProfile.KEY_MSC, FakeMessageObject.class.getName());
        classes.put(NagramDexProfile.KEY_MMC_BLD, FakeMessageObject.class.getName());
        methods.put("mps.createNotification", methods.get("mo.getId"));
        methods.put("mps.updatePlaybackState", methods.get("mo.getId"));
        fields.put("mps.mediaSession", fields.get("mo.currentAccount"));
        NagramDexProfile complete = NagramDexProfile.loadableProfile(
                new NagramDexProfile(classes, methods, fields), bridge, logger);
        TestMain.check("有效通知绑定可用", complete != null && complete.hasNotificationSupport());

        String missingClass = "fixture.Absent";
        NagramDexProfile.MethodSpec missingMethod = new NagramDexProfile.MethodSpec(
                FakeMessageObject.class.getName(), "absent", Collections.emptyList(), "void");
        NagramDexProfile.FieldSpec missingField = new NagramDexProfile.FieldSpec(
                FakeMessageObject.class.getName(), "currentAccount", "long");
        classes.put(NagramDexProfile.KEY_TC, missingClass);
        methods.put("mps.createNotification", missingMethod);
        fields.put("mo.audioProgress", missingField);
        NagramDexProfile degraded = NagramDexProfile.loadableProfile(
                new NagramDexProfile(classes, methods, fields), bridge, logger);
        TestMain.check("可选反射失败只移除对应绑定，必需核心及独立绑定仍可用",
                NagramDexProfile.hasMinimumCore(degraded) && !degraded.hasNotificationSupport()
                        && !degraded.classes.containsKey(NagramDexProfile.KEY_TC)
                        && !degraded.methods.containsKey("mps.createNotification")
                        && !degraded.fields.containsKey("mo.audioProgress")
                        && degraded.methods.containsKey("fl.loadFile4"));
        for (String kind : Arrays.asList("class", "method", "field")) {
            Map<String, String> badClasses = new HashMap<>(classes);
            Map<String, NagramDexProfile.MethodSpec> badMethods = new HashMap<>(methods);
            Map<String, NagramDexProfile.FieldSpec> badFields = new HashMap<>(fields);
            if ("class".equals(kind)) badClasses.put(NagramDexProfile.KEY_PV, missingClass);
            if ("method".equals(kind)) badMethods.put("mo.getId", missingMethod);
            if ("field".equals(kind)) badFields.put("mo.currentAccount", missingField);
            TestMain.check("必需绑定反射失败仍拒绝整个 profile: " + kind, NagramDexProfile.loadableProfile(
                    new NagramDexProfile(badClasses, badMethods, badFields), bridge, logger) == null);
        }
    }

    private static void testAccountEvidence() {
        List<String> noCallback = Collections.emptyList();
        List<String> account = Collections.singletonList("account");
        List<String> other = Collections.singletonList("progressSeconds");
        TestMain.check("没有可选视频回调也能从暂停和定位锁定账号", "account".equals(
                NagramDexResolver.selectAccountField(account, account, noCallback)));
        TestMain.check("音频两条独立证据一致，不由异常或模糊的视频证据否决", "account".equals(
                NagramDexResolver.selectAccountField(account, account, other)) && "account".equals(
                NagramDexResolver.selectAccountField(account, account, Arrays.asList("a", "b"))));
        TestMain.check("账号字段不能靠单个方法的 int 猜测",
                NagramDexResolver.selectAccountField(account, noCallback, noCallback) == null);
        TestMain.check("不同音频路径读取的字段冲突时拒绝绑定",
                NagramDexResolver.selectAccountField(account, other, account) == null);
        TestMain.check("多候选不按读取顺序猜账号",
                NagramDexResolver.selectAccountField(Arrays.asList("progressSeconds", "account"),
                        noCallback, account) == null);
        TestMain.check("定位路径不可用时可由暂停和视频共同确认", "account".equals(
                NagramDexResolver.selectAccountField(account, noCallback, account)));
    }

    private static void testDocumentGetterEvidence() {
        List<String> both = Arrays.asList("fast", "full");
        List<String> none = Collections.emptyList();
        List<String> full = Collections.singletonList("full");
        TestMain.check("两个文档 getter 且没有可选视频回调时，采用实际播放方法唯一调用的 getter",
                full.equals(NagramDexResolver.documentGetterCandidates(both, full::contains, none::contains)));
        TestMain.check("视频路径不可否决播放方法选定的文档 getter",
                full.equals(NagramDexResolver.documentGetterCandidates(both, full::contains, "fast"::equals)));
        TestMain.check("两个文档 getter 都被播放方法调用时不按顺序选择",
                NagramDexResolver.documentGetterCandidates(both, both::contains, full::contains).size() != 1);
        TestMain.check("播放方法没有直接证据时保留视频 getter 的独立消歧",
                full.equals(NagramDexResolver.documentGetterCandidates(both, none::contains, full::contains)));
    }

    interface GenericValue<T> {
        T get();
    }

    static final class TextValue implements GenericValue<String> {
        public String get() { return "value"; }
    }

    private static void testCovariantReturnDescriptors() {
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (message, cause) -> {});
        String name = TextValue.class.getName() + "#get|";
        NagramDexProfile.MethodSpec text = NagramDexProfile.MethodSpec.decode(name + "|java.lang.String");
        NagramDexProfile.MethodSpec erased = NagramDexProfile.MethodSpec.decode(name + "|java.lang.Object");
        NagramDexProfile.MethodSpec wrong = NagramDexProfile.MethodSpec.decode(name + "|int");
        Method real = text == null ? null : text.resolve(bridge, new HashMap<>());
        Method synthetic = erased == null ? null : erased.resolve(bridge, new HashMap<>());
        TestMain.check("精确返回类型区分协变实现与编译器桥接方法",
                real != null && !real.isBridge() && real.getReturnType() == String.class
                        && synthetic != null && synthetic.isBridge() && synthetic.getReturnType() == Object.class);
        TestMain.check("错误返回类型和旧的无返回类型描述均不可绑定",
                wrong != null && wrong.resolve(bridge, new HashMap<>()) == null
                        && NagramDexProfile.MethodSpec.decode(name) == null);
    }

    private static void testExactMethodAliases() {
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        bridge.bindMemberAliases(NagramNames.build(buildSampleProfile()));
        Method bound = bridge.findMethod(FakeMediaController.class, "setPlaybackSpeed", 2);
        TestMain.check("同一短名同参数个数只接受 DexKit 记录的参数类型",
                bound != null && bound.getParameterTypes()[0] == float.class
                        && bridge.findMethods(FakeMediaController.class, "setPlaybackSpeed", 2, null).size() == 1
                        && bridge.findMethod(FakeMediaController.class, "setPlaybackSpeed", String.class, boolean.class) == null
                        && bridge.invokeNamed(FakeMediaController.inst, "setPlaybackSpeed", "x", true) == null);
        TestMain.check("多个有效同参数个数绑定须由谓词或实参消歧，不取反射第一项",
                bridge.findMethod(FakePhotoViewer.class, "openPhoto", 6) == null
                        && bridge.findMethods(FakePhotoViewer.class, "openPhoto", 6, null).size() == 2);
    }

    private static void testMemberAliasesAndAdaptiveCalls() {
        NagramDexProfile profile = buildSampleProfile();
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        bridge.bindClasses(profile.classes);
        bridge.bindMemberAliases(NagramNames.build(profile));

        // fl.loadFile4 与 fl.loadFile5 同名不同参按 arity 精确路由
        TestMain.check("FileLoader.loadFile(4) 路由到 p4",
                "load4:doc:1".equals(bridge.invokeNamed(FakeFileLoader.instance, "loadFile", "doc", 1, 2, 3)));
        TestMain.check("FileLoader.loadFile(5) 路由到 o5",
                "load5:doc:mp4".equals(bridge.invokeNamed(FakeFileLoader.instance, "loadFile", "doc", 1, 2, 3, "mp4")));

        // PhotoViewer.openPhoto 与 openPhotoList 同为 6 参也能共存命中各自签名
        FakePhotoViewer pv = new FakePhotoViewer();
        TestMain.check("PhotoViewer.openPhoto 6 参单消息重载命中 X1",
                "single".equals(bridge.invokeNamed(pv, "openPhoto", new FakeMessageObject(),
                        new FakeChatActivity(), 1L, 0L, 0L, null)));
        TestMain.check("PhotoViewer.openPhotoList 6 参列表重载命中 a2",
                "list:2".equals(bridge.invokeNamed(pv, "openPhoto", new ArrayList<>(),
                        2, 1L, 0L, 0L, null)));

        // 继承字段别名：bs.customView 声明在 FakeBaseSheet，从子类 FakeSubAlert 查询也能命中
        FakeSubAlert subAlert = new FakeSubAlert();
        TestMain.check("子类读取父类别名字段 bs.customView",
                bridge.setField(subAlert, "customView", "ok-view")
                        && "ok-view".equals(bridge.getField(subAlert, "customView")));

        // 参数重排构造与调用（含 null 槽位）
        Object subItemNull = bridge.newInstanceAdaptive(
                "org.telegram.ui.ActionBar.ActionBarMenuSubItem",
                "timer", false, true, null);
        Object subItemWithRp = bridge.newInstanceAdaptive(
                "org.telegram.ui.ActionBar.ActionBarMenuSubItem",
                "timer", true, false, new FakeDarkProvider());
        TestMain.check("ActionBarMenuSubItem 参数重排构造（null 与非 null Provider）",
                subItemNull instanceof FakeSubItem && subItemWithRp instanceof FakeSubItem
                        && ((FakeSubItem) subItemWithRp).provider instanceof FakeDarkProvider
                        && ((FakeSubItem) subItemWithRp).a && !((FakeSubItem) subItemWithRp).b);

        FakeSubItem item = (FakeSubItem) subItemWithRp;
        bridge.invokeAdaptive(item, "setEnabledByColor", true, 10, 20, 30);
        TestMain.check("setEnabledByColor(Z,I,I,I) 适配为 (I,I,I,Z) 且保持 int 相对顺序",
                item.lastC1 == 10 && item.lastC2 == 20 && item.lastC3 == 30 && item.lastEnabled);

        Object layerOut = bridge.invokeAdaptive(item, "setLayerColor", "Triangle 3", 0xFF00FF);
        TestMain.check("RLottieImageView.setLayerColor(String,int) 适配为 (int,String)",
                ("Triangle 3@" + 0xFF00FF).equals(layerOut));

        ArrayList<String> thumbs = new ArrayList<>();
        thumbs.add("thumb90");
        Object closest = bridge.invokeStaticAdaptive(FakeFileLoader.class, "getClosestPhotoSizeWithSize", thumbs, 90);
        TestMain.check("FileLoader.getClosestPhotoSizeWithSize 参数逆序适配",
                "90:thumb90".equals(closest));
    }

    private static void testThemeColorsAndLocalePluralFallback() {
        NagramDexProfile profile = buildSampleProfile();
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        bridge.bindClasses(profile.classes);
        bridge.bindMemberAliases(NagramNames.build(profile));

        HostTheme theme = new HostTheme(bridge, (m, t) -> {});
        TestMain.check("HostTheme 通过 ThemeColors.getIntKey 查得有效键并经 DarkProvider 取色",
                theme.color("windowBackgroundWhite") == 0xFF123456);
        TestMain.check("没有一参 getColor 时通过混淆的宿主双参方法读取当前主题",
                theme.activeColor("windowBackgroundWhite") == 0xFF654321
                        && theme.color("windowBackgroundWhite", 0) == 0xFF654321);
        TestMain.check("ThemeColors 返回 -1 的键回退默认值而不误查 getColor",
                theme.color("nonExistentKey") != 0xFF123456 && theme.color("nonExistentKey") != 0xFF654321);

        HostStrings strings = new HostStrings(bridge, (m, t) -> {});
        for (int count : new int[]{0, 1, 30, 59}) {
            TestMain.check("R8 分钟滚轮格式化宿主模板 " + count,
                    String.format("%d 分钟", count).equals(strings.minutes(count)));
        }
        String localMinutes = "zh".equals(Locale.getDefault().getLanguage()) ? "%d 分钟" : "%d min";
        TestMain.check("宿主分钟模板格式无效时回退内置文案",
                String.format(localMinutes, 15).equals(strings.minutes(15)));
        TestMain.check("宿主找不到分钟翻译时回退内置文案",
                String.format(localMinutes, 45).equals(strings.minutes(45)));
        TestMain.check("宿主已返回完整分钟文案时保留文案",
                String.format("%d 分钟", 25).equals(strings.minutes(25)));
    }

    private static void testManualInjectAndSharedMedia11Arg() {
        NagramDexProfile profile = buildSampleProfile();
        HostBridge bridge = new HostBridge(NagramAliasTest.class.getClassLoader(), (m, t) -> {});
        bridge.bindClasses(profile.classes);
        bridge.bindMemberAliases(NagramNames.build(profile));

        try {
            Constructor<?> ctor = HostProfile.class.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            HostProfile host = (HostProfile) ctor.newInstance(
                    bridge, 1261, "13.2.2",
                    FakePhotoViewer.class, FakeMediaController.class, FakeMessageObject.class, FakeVideoPlayer.class,
                    FakeMediaController.class, FakeBaseSheet.class, FakeFileLoader.class,
                    new PhotoViewerMembers(bridge, FakePhotoViewer.class),
                    new MediaControllerMembers(bridge, FakeMediaController.class),
                    new VideoPlayerMembers(bridge, FakeVideoPlayer.class),
                    new MessageObjectMembers(bridge, FakeMessageObject.class),
                    new MusicServiceMembers(bridge, null),
                    new PlayerUiMembers(bridge, null, null));

            FakeVideoPlayer vp = new FakeVideoPlayer();
            FakeMessageObject msg = new FakeMessageObject();
            TestMain.check("R8 宿主缺少 injectVideoPlayer/setDelegate 时仍具备后台播放能力",
                    host.canStartBackgroundPlayback() && host.canManualInjectVideoPlayer());
            TestMain.check("VideoPlayer 状态回退读取 ExoPlayer.getPlaybackState/getPlayWhenReady",
                    host.playbackStateOf(vp) == 3 && host.playWhenReadyOf(vp));
            TestMain.check("R8 内联 VideoPlayer 倍速查询后读取 ExoPlayer 实际倍速",
                    host.playbackSpeedOf(vp) == 1.5f);
            TestMain.check("启动时确认 R8 String 签名可创建原生视频菜单项",
                    host.canInjectTimerMenu() && host.photo.addVideoMenuItem.getName().equals("xAddItem"));
            Method legacyMenu = new PhotoViewerMembers(bridge, LegacyPhotoViewer.class).addVideoMenuItem;
            TestMain.check("启动检查兼容旧宿主的 CharSequence 菜单签名",
                    legacyMenu != null && legacyMenu.getParameterTypes()[2] == CharSequence.class);
            Field menuMethod = PhotoViewerMembers.class.getDeclaredField("addVideoMenuItem");
            menuMethod.setAccessible(true);
            Method resolvedMenu = host.photo.addVideoMenuItem;
            try {
                menuMethod.set(host.photo, null);
                TestMain.check("仅找到视频菜单字段时仍判定视频功能不可用", !host.canInjectTimerMenu());
            } finally {
                menuMethod.set(host.photo, resolvedMenu);
            }

            VideoBackgroundSession session = new VideoBackgroundSession((m, t) -> {});
            MediaControllerAgent media = new MediaControllerAgent(host, session, (m, t) -> {});
            FakeMediaController mc = FakeMediaController.inst;
            mc.videoPlayer = null;
            mc.playingMessage = null;
            mc.playerNum = 4;
            mc.playerWasReady = true;
            mc.isPaused = true;
            mc.clearedPlaylist = false;
            mc.audioFocusRequested = false;
            mc.volumeUpdated = false;
            mc.progressTimerStarted = false;
            FakeNotificationCenter.inst.lastPostedId = 0;

            FakePhotoViewer viewer = new FakePhotoViewer();
            viewer.vp = vp;
            viewer.currentMessageObject = msg;
            FakeVideoPlayerDelegate originalDelegate = (ready, state) -> {};
            vp.delegate = originalDelegate;
            msg.audioProgressMs = 1250;
            PhotoViewerAgent photo = new PhotoViewerAgent(host, media, session,
                    new HostStrings(bridge, (m, t) -> {}), null, (m, t) -> {});
            Field delegateType = MediaControllerMembers.class.getDeclaredField("mcVideoPlayerDelegateClass");
            delegateType.setAccessible(true);
            try {
                delegateType.set(host.media, RejectedMcDelegate.class);
                TestMain.check("回调绑定失败时全屏保留播放器、原回调、循环和进度",
                        !photo.preservePlayerOnClose(viewer, Collections.singletonList(msg))
                                && viewer.vp == vp && viewer.isPlaying && !viewer.playerInjected
                                && vp.delegate == originalDelegate && vp.looping && msg.audioProgressMs == 1250);
                TestMain.check("回调绑定失败不残留后台所有权、通知或播放列表改动",
                        mc.videoPlayer == null && mc.playingMessage == null && mc.playerNum == 4
                                && mc.isPaused && mc.playerWasReady && !mc.clearedPlaylist && !mc.progressTimerStarted
                                && FakeNotificationCenter.inst.lastPostedId == 0
                                && !session.isActive() && !session.isBackgroundActive()
                                && photo.getTransferredPlayer() == null);
                mc.videoPlayer = vp;
                TestMain.check("已有同一播放器握手引用时绑定失败也保留全屏所有权",
                        !photo.preservePlayerOnClose(viewer, Collections.singletonList(msg))
                                && viewer.vp == vp && mc.videoPlayer == vp && mc.playingMessage == null
                                && vp.delegate == originalDelegate && !session.isBackgroundActive()
                                && msg.rejectedDelegateInstantiations == 2);
            } finally {
                mc.videoPlayer = null;
                delegateType.set(host.media, FakeMcDelegate.class);
            }

            boolean injected = media.manualInjectVideoPlayer(vp, msg);
            TestMain.check("manualInjectVideoPlayer 完成播放器绑定、delegate 注入与通知广播",
                    injected
                            && mc.videoPlayer == vp
                            && mc.playingMessage == msg
                            && mc.playerNum == 5
                            && !mc.playerWasReady
                            && !mc.isPaused
                            && mc.clearedPlaylist
                            && mc.audioFocusRequested
                            && mc.volumeUpdated
                            && mc.progressTimerStarted
                            && vp.delegate instanceof FakeMcDelegate
                            && ((FakeMcDelegate) vp.delegate).tag == 5
                            && FakeFileLoader.instance.loadedDoc == msg.doc
                            && FakeFileLoader.instance.loadedForPlayer
                            && FakeNotificationCenter.inst.lastPostedId == FakeNotificationCenter.evtStart);

            host.resetGoingToShowMessage(mc);
            TestMain.check("resetGoingToShowMessage 在方法内联时清零 goingToShowMessageObject 字段",
                    mc.goingToShow == null);

            SharedVideoMedia shared = new SharedVideoMedia(bridge);
            FakeMediaDataController.inst.calledParamCount = 0;
            boolean loaded = shared.load(2, -100123L, 0L, 0, (msgs, end) -> {});
            shared.clear();
            TestMain.check("SharedVideoMedia 支持 11 参 MediaDataController.loadMedia",
                    loaded
                            && FakeMediaDataController.inst.calledParamCount == 11
                            && FakeMediaDataController.inst.calledDialog == -100123L
                            && FakeMediaDataController.inst.calledType == 7);

            Method setSpeed = bridge.findMethod(FakeMediaController.class, "setPlaybackSpeed", 2);
            TestMain.check("MediaController.setPlaybackSpeed(float,boolean) 别名与签名定位成功",
                    setSpeed != null && setSpeed.getParameterTypes()[0] == float.class);
        } catch (Exception e) {
            throw new AssertionError("Manual inject & shared media test failed", e);
        }
    }
}
