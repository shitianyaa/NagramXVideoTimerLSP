package com.shitianyaa.nagramx.videotimer;

import android.content.pm.ApplicationInfo;

import org.luckypray.dexkit.DexKitBridge;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Nagram 和 Telegram的 DexKit 结构解析模型与轻量 DEX CRC 缓存。
 *
 * <p>采用“最小核心 + 分能力域”机制：只要核心媒体类与播放器识别通过，
 * 即允许可用功能（音频定时、视频后台、听视频页、通知修饰）独立启用，
 * 不因单一辅助 UI/回调缺失而整体拒载。</p>
 */
final class NagramDexProfile {
    static final String RULE_VERSION = "18";
    private static final String CACHE_PATH = "cache/nagramx-video-timer/nagram-dex.properties";
    private static final String CLASS_PREFIX = "c.";
    private static final String METHOD_PREFIX = "m.";
    private static final String FIELD_PREFIX = "f.";

    static final String KEY_PV = "org.telegram.ui.PhotoViewer";
    static final String KEY_MC = "org.telegram.messenger.MediaController";
    static final String KEY_MPS = "org.telegram.messenger.MusicPlayerService";
    static final String KEY_PRVV = "org.telegram.ui.Components.PipRoundVideoView";
    static final String KEY_RP2 = "org.telegram.ui.Components.RadialProgress2";
    static final String KEY_IR = "org.telegram.messenger.ImageReceiver";
    static final String KEY_FCV = "org.telegram.ui.Components.FragmentContextView";
    static final String KEY_AL = "org.telegram.messenger.ApplicationLoader";
    static final String KEY_LA = "org.telegram.ui.LaunchActivity";
    static final String KEY_CM = "org.telegram.tgnet.ConnectionsManager";
    static final String KEY_BC = "org.telegram.messenger.BaseController";
    static final String KEY_FL = "org.telegram.messenger.FileLoader";
    static final String KEY_MDC = "org.telegram.messenger.MediaDataController";
    static final String KEY_MS = "org.telegram.messenger.MessagesStorage";
    static final String KEY_MC_CTRL = "org.telegram.messenger.MessagesController";
    static final String KEY_UC = "org.telegram.messenger.UserConfig";
    static final String KEY_NC = "org.telegram.messenger.NotificationCenter";
    static final String KEY_VPD = "org.telegram.ui.Components.VideoPlayer$VideoPlayerDelegate";
    static final String KEY_VP = "org.telegram.ui.Components.VideoPlayer";
    static final String KEY_VP_PV_SUB = "org.telegram.ui.PhotoViewer$VideoPlayerSubclass";
    static final String KEY_MC_VPD = "org.telegram.messenger.MCVideoPlayerDelegate";
    static final String KEY_MO = "org.telegram.messenger.MessageObject";
    static final String KEY_SC = "org.telegram.messenger.SharedConfig";
    static final String KEY_AU = "org.telegram.messenger.AndroidUtilities";
    static final String KEY_LC = "org.telegram.messenger.LocaleController";
    static final String KEY_IL = "org.telegram.messenger.ImageLoader";
    static final String KEY_IMLOC = "org.telegram.messenger.ImageLocation";
    static final String KEY_DLGO = "org.telegram.messenger.DialogObject";
    static final String KEY_TMS = "org.telegram.messenger.TelegramMediaSession";
    static final String KEY_SCB = "org.telegram.messenger.TelegramMediaSession$SessionCallback";
    static final String KEY_MSCB = "org.telegram.messenger.MusicPlayerService$SessionCallback";
    static final String KEY_PMC =
            "android.support.v4.media.session.MediaSessionCompat$Callback$MediaSessionCallbackApi21";
    static final String KEY_MSC = "android.support.v4.media.session.MediaSessionCompat";
    static final String KEY_MS_IMPL = "android.support.v4.media.session.MediaSessionCompat$ImplApi21";
    static final String KEY_MMC_BLD = "android.support.v4.media.MediaMetadataCompat$Builder";
    static final String KEY_EXO = "androidx.media3.exoplayer.ExoPlayerImpl";
    static final String KEY_CA = "org.telegram.ui.ChatActivity";
    static final String KEY_BF = "org.telegram.ui.ActionBar.BaseFragment";
    static final String KEY_AB = "org.telegram.ui.ActionBar.ActionBar";
    static final String KEY_RP = "org.telegram.ui.ActionBar.Theme$ResourcesProvider";
    static final String KEY_TC = "org.telegram.ui.ActionBar.ThemeColors";
    static final String KEY_DTP = "org.telegram.ui.Stories.DarkThemeResourceProvider";
    static final String KEY_THEME = "org.telegram.ui.ActionBar.Theme";
    static final String KEY_ABPW = "org.telegram.ui.ActionBar.ActionBarPopupWindow";
    static final String KEY_ABMI = "org.telegram.ui.ActionBar.ActionBarMenuItem";
    static final String KEY_ABM = "org.telegram.ui.ActionBar.ActionBarMenu";
    static final String KEY_RLIV = "org.telegram.ui.Components.RLottieImageView";
    static final String KEY_ABMSI = "org.telegram.ui.ActionBar.ActionBarMenuSubItem";
    static final String KEY_APC = "org.telegram.ui.Cells.AudioPlayerCell";
    static final String KEY_APA = "org.telegram.ui.Components.AudioPlayerAlert";
    static final String KEY_BS = "org.telegram.ui.ActionBar.BottomSheet";
    static final String KEY_NP = "org.telegram.ui.Components.NumberPicker";
    static final String KEY_SBV = "org.telegram.ui.Components.SeekBarView";
    static final String KEY_SBVD = "org.telegram.ui.Components.SeekBarView$SeekBarViewDelegate";
    static final String KEY_BIV = "org.telegram.ui.Components.BackupImageView";
    static final String KEY_SID = "org.telegram.ui.Components.SpeedIconDrawable";
    static final String KEY_ATD = "org.telegram.ui.Components.AnimatedTextDrawable";
    static final String KEY_PPD = "org.telegram.ui.Components.PlayPauseDrawable";
    static final String KEY_IO = "org.telegram.ui.Components.ItemOptions";
    static final String KEY_PPV = "org.telegram.ui.PhotoViewer$PhotoProgressView";
    static final String KEY_PV_PROVIDER = "org.telegram.ui.PhotoViewer$EmptyPhotoViewerProvider";
    static final String KEY_PV_PROVIDER_INTERFACE = "org.telegram.ui.PhotoViewer$PhotoViewerProvider";
    static final String PROVIDER_TRUE_PREFIX = "photoProvider.true.";
    static final String PROVIDER_MINUS_ONE_PREFIX = "photoProvider.minusOne.";
    static final String KEY_PV_DRAWER = "org.telegram.ui.PhotoViewer$FrameLayoutDrawer";
    static final String KEY_TVS = "org.telegram.ui.Components.TextViewSwitcher";
    static final String KEY_FCV_CLICK = "org.telegram.ui.Components.FragmentContextView$OnClickHelper";
    static final String KEY_FCV_SPEED = "org.telegram.ui.Components.FragmentContextView$SpeedHelper";

    static final List<String> CORE_CLASS_KEYS = Collections.unmodifiableList(Arrays.asList(
            KEY_PV, KEY_MC, KEY_MO, KEY_VP, KEY_VPD, KEY_EXO,
            KEY_FL, KEY_UC, KEY_MC_CTRL, KEY_DLGO, KEY_AU, KEY_LC, KEY_NC
    ));

    static final List<String> CORE_METHOD_KEYS = Collections.unmodifiableList(Arrays.asList(
            "pv.getInstance", "mc.getInstance", "mc.playMessage", "mc.pauseMessage",
            "mo.isVideo", "mo.isMusic", "mo.getId", "mo.getDialogIdStatic",
            "mo.getDocument", "mo.getDuration", "vp.isPlaying", "vp.pause"
    ));

    static final List<String> CORE_FIELD_KEYS = Collections.unmodifiableList(Arrays.asList(
            "vp.delegate", "mo.messageOwner", "mo.currentAccount"
    ));

    /**
     * 运行期反射查找的方法描述。
     */
    static final class MethodSpec {
        final String className;
        final String methodName;
        final List<String> paramTypes;
        final String returnType;

        MethodSpec(String className, String methodName, List<String> paramTypes, String returnType) {
            this.className = className;
            this.methodName = methodName;
            this.paramTypes = Collections.unmodifiableList(new ArrayList<>(paramTypes));
            this.returnType = returnType;
        }

        String encode() {
            StringBuilder sb = new StringBuilder(className).append('#').append(methodName).append('|');
            for (int i = 0; i < paramTypes.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(paramTypes.get(i));
            }
            return sb.append('|').append(returnType).toString();
        }

        static MethodSpec decode(String raw) {
            if (raw == null) return null;
            int hash = raw.indexOf('#');
            int bar = raw.indexOf('|');
            int resultBar = raw.lastIndexOf('|');
            if (hash <= 0 || bar <= hash + 1 || resultBar <= bar || resultBar == raw.length() - 1) return null;
            String owner = raw.substring(0, hash);
            String name = raw.substring(hash + 1, bar);
            String paramsRaw = raw.substring(bar + 1, resultBar);
            List<String> params = paramsRaw.isEmpty()
                    ? Collections.emptyList()
                    : Arrays.asList(paramsRaw.split(","));
            return new MethodSpec(owner, name, params, raw.substring(resultBar + 1));
        }

        Method resolve(HostBridge bridge, Map<String, Class<?>> classCache) {
            Class<?> owner = loadOwner(bridge, classCache, className);
            return bridge.findDeclaredMethod(owner, methodName, paramTypes, returnType);
        }
    }

    /**
     * 运行期反射查找的字段描述（含类型消歧义）。
     */
    static final class FieldSpec {
        final String className;
        final String fieldName;
        final String fieldTypeName;

        FieldSpec(String className, String fieldName, String fieldTypeName) {
            this.className = className;
            this.fieldName = fieldName;
            this.fieldTypeName = fieldTypeName;
        }

        String encode() {
            return className + '#' + fieldName + '|' + fieldTypeName;
        }

        static FieldSpec decode(String raw) {
            if (raw == null) return null;
            int hash = raw.indexOf('#');
            int bar = raw.indexOf('|');
            if (hash <= 0 || bar <= hash + 1 || bar + 1 >= raw.length()) return null;
            return new FieldSpec(
                    raw.substring(0, hash),
                    raw.substring(hash + 1, bar),
                    raw.substring(bar + 1)
            );
        }

        Field resolve(HostBridge bridge, Map<String, Class<?>> classCache) {
            Class<?> owner = loadOwner(bridge, classCache, className);
            return bridge.findField(owner, fieldName, fieldTypeName);
        }
    }

    final Map<String, String> classes;
    final Map<String, MethodSpec> methods;
    final Map<String, FieldSpec> fields;

    NagramDexProfile(
            Map<String, String> classes,
            Map<String, MethodSpec> methods,
            Map<String, FieldSpec> fields
    ) {
        this.classes = Collections.unmodifiableMap(new HashMap<>(classes));
        this.methods = Collections.unmodifiableMap(new HashMap<>(methods));
        this.fields = Collections.unmodifiableMap(new HashMap<>(fields));
    }

    Class<?> classOf(HostBridge bridge, String key) {
        return bridge.loadClass(classes.getOrDefault(key, key));
    }

    Method method(HostBridge bridge, Map<String, Class<?>> classCache, String key) {
        MethodSpec spec = methods.get(key);
        return spec == null ? null : spec.resolve(bridge, classCache);
    }

    Field field(HostBridge bridge, Map<String, Class<?>> classCache, String key) {
        FieldSpec spec = fields.get(key);
        return spec == null ? null : spec.resolve(bridge, classCache);
    }

    Map<Method, Object> photoProviderDefaults(HostBridge bridge) {
        Map<String, Class<?>> classCache = new HashMap<>();
        Map<Method, Object> defaults = new HashMap<>();
        for (Map.Entry<String, MethodSpec> entry : methods.entrySet()) {
            String key = entry.getKey();
            Object value;
            if (key.startsWith(PROVIDER_TRUE_PREFIX)) {
                value = Boolean.TRUE;
            } else if (key.startsWith(PROVIDER_MINUS_ONE_PREFIX)) {
                value = -1;
            } else {
                continue;
            }
            Method method = entry.getValue().resolve(bridge, classCache);
            if (method != null) {
                defaults.put(method, value);
            }
        }
        return Collections.unmodifiableMap(defaults);
    }

    boolean hasAudioTimerSupport() {
        return hasKeys(classes, KEY_APA, KEY_IO, KEY_ABMSI, KEY_BS, KEY_NP)
                && hasKeys(methods, "io.addView", "io.dismiss", "abmsi.setTextAndIcon3")
                && hasKeys(fields, "mc.audioPlayer", "apa.optionsButton", "io.scrimView");
    }

    boolean hasVideoBackgroundSupport() {
        return hasKeys(classes, KEY_PV, KEY_MC, KEY_VP, KEY_MC_VPD, KEY_MPS, KEY_PRVV)
                && hasKeys(methods, "mc.cleanupPlayer4", "mc.updateVideoState",
                "mc.canStartMusicPlayerService", "pv.closePhoto", "pv.setParentActivity",
                "exo.getPlaybackState")
                && hasKeys(fields, "pv.videoPlayer", "pv.videoItem", "pv.currentMessage",
                "mc.videoPlayer", "mc.playingMessage", "mc.isPaused", "mc.playerNum",
                "vp.exoPlayer");
    }

    boolean hasListenUiSupport() {
        return hasVideoBackgroundSupport()
                && hasKeys(classes, KEY_AB, KEY_SBV, KEY_SBVD, KEY_BIV, KEY_RLIV, KEY_PPD, KEY_MDC)
                && hasKeys(methods, "mdc.loadMedia", "sbv.setProgress", "rliv.setAnimation3");
    }

    boolean hasNotificationSupport() {
        return hasKeys(classes, KEY_MPS, KEY_MSC, KEY_MMC_BLD)
                && hasKeys(methods, "mps.createNotification", "mps.updatePlaybackState")
                && hasKeys(fields, "mps.mediaSession");
    }

    private static boolean hasKeys(Map<String, ?> map, String... keys) {
        for (String key : keys) {
            if (!map.containsKey(key)) return false;
        }
        return true;
    }

    static boolean hasMinimumCore(NagramDexProfile profile) {
        return profile != null && profile.missingCoreKeys().isEmpty();
    }

    List<String> missingCoreKeys() {
        List<String> missing = new ArrayList<>();
        addMissingKeys(missing, CORE_CLASS_KEYS, classes);
        addMissingKeys(missing, CORE_METHOD_KEYS, methods);
        addMissingKeys(missing, CORE_FIELD_KEYS, fields);
        return missing;
    }

    private static void addMissingKeys(List<String> missing, List<String> required, Map<String, ?> bindings) {
        for (String key : required) {
            if (!bindings.containsKey(key)) missing.add(key);
        }
    }

    static NagramDexProfile resolve(ApplicationInfo app, ClassLoader loader, HostBridge.Logger logger,
                                    java.util.function.IntConsumer progress) {
        if (app == null || app.sourceDir == null || app.dataDir == null) {
            logger.log("缺少宿主 APK 或数据目录，无法解析 宿主混淆符号", null);
            return null;
        }
        File cache = new File(app.dataDir, CACHE_PATH);
        try {
            List<File> apks = collectApkFiles(app);
            String apkFingerprint = dexFingerprint(apks);
            HostBridge verifyBridge = new HostBridge(loader, logger);
            NagramDexProfile cached = loadableProfile(readCache(cache, apkFingerprint), verifyBridge, logger);
            if (cached != null) {
                logger.log("命中 DexKit DEX CRC 缓存（类=" + cached.classes.size()
                        + ", 方法=" + cached.methods.size()
                        + ", 字段=" + cached.fields.size() + "）", null);
                return cached;
            }
            progress.accept(0);
            System.loadLibrary("dexkit");
            // 阿里规约 02-(三)：DexKit native bridge 在 try-with-resources 内释放。
            try (DexKitBridge dex = openDexKitBridge(app, loader, logger)) {
                if (dex == null) {
                    logger.log("DexKitBridge 初始化失败", null);
                    return null;
                }
                NagramDexProfile resolved = NagramDexResolver.resolve(dex, loader, app.className, logger, progress);
                NagramDexProfile usable = loadableProfile(resolved, verifyBridge, logger);
                if (usable == null) return null;
                try {
                    // Cache discoveries, not loader-specific misses; verify them again next launch.
                    writeCache(cache, apkFingerprint, resolved);
                } catch (IOException e) {
                    logger.log("保存 DexKit 缓存失败，继续使用内存结果", e);
                }
                return usable;
            }
        } catch (RuntimeException | LinkageError e) {
            logger.log("解析宿主 DEX 失败", e);
            return null;
        }
    }

    private static DexKitBridge openDexKitBridge(ApplicationInfo app, ClassLoader loader, HostBridge.Logger logger) {
        try {
            DexKitBridge byLoader = DexKitBridge.create(loader, false);
            if (byLoader != null && byLoader.isValid()) {
                return byLoader;
            }
            if (byLoader != null) byLoader.close();
        } catch (Throwable t) {
            logger.log("通过 ClassLoader 打开 DexKit 失败，回退至 APK 路径", t);
        }
        try {
            DexKitBridge byApk = DexKitBridge.create(app.sourceDir);
            if (byApk != null && byApk.isValid()) {
                return byApk;
            }
            if (byApk != null) byApk.close();
        } catch (Throwable t) {
            logger.log("通过 APK 路径打开 DexKit 失败", t);
        }
        return null;
    }

    private static List<File> collectApkFiles(ApplicationInfo app) {
        List<File> apks = new ArrayList<>();
        apks.add(new File(app.sourceDir));
        if (app.splitSourceDirs != null) {
            for (String split : app.splitSourceDirs) {
                if (split != null && !split.isEmpty()) {
                    apks.add(new File(split));
                }
            }
        }
        return apks;
    }

    /**
     * 从 APK 中央目录读取所有 {@code classes*.dex} 的长度与 CRC32 作为轻量指纹，
     * 避免冷启动对完整 APK 计算 SHA-256。
     */
    static String dexFingerprint(List<File> apks) {
        if (apks == null || apks.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (File apk : apks) {
            if (apk == null || !apk.isFile()) continue;
            if (sb.length() > 0) sb.append('|');
            sb.append(apk.getName()).append('#').append(apk.length());
            try {
                List<String> dexEntries = readDexCrcs(apk);
                Collections.sort(dexEntries);
                for (String entry : dexEntries) {
                    sb.append(';').append(entry);
                }
            } catch (IOException e) {
                // 中央目录不可读时，用修改时间区分同尺寸的文件。
                sb.append('#').append(apk.lastModified());
            }
        }
        return sb.toString();
    }

    private static List<String> readDexCrcs(File apk) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            List<String> out = new ArrayList<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (!name.contains("/") && name.startsWith("classes") && name.endsWith(".dex")) {
                    out.add(name + ':' + entry.getSize() + ':' + Long.toHexString(entry.getCrc()));
                }
            }
            return out;
        }
    }

    static NagramDexProfile loadableProfile(NagramDexProfile profile, HostBridge bridge, HostBridge.Logger logger) {
        if (!hasMinimumCore(profile)) return null;
        bridge.bindClasses(profile.classes);
        Map<String, Class<?>> cache = new HashMap<>();
        Map<String, String> classes = new HashMap<>(profile.classes);
        Map<String, MethodSpec> methods = new HashMap<>(profile.methods);
        Map<String, FieldSpec> fields = new HashMap<>(profile.fields);
        classes.entrySet().removeIf(entry -> loadOwner(bridge, cache, entry.getValue()) == null);
        methods.entrySet().removeIf(entry -> entry.getValue().resolve(bridge, cache) == null);
        fields.entrySet().removeIf(entry -> entry.getValue().resolve(bridge, cache) == null);

        if (classes.size() == profile.classes.size() && methods.size() == profile.methods.size()
                && fields.size() == profile.fields.size()) return profile;
        NagramDexProfile usable = new NagramDexProfile(classes, methods, fields);
        List<String> missingCore = usable.missingCoreKeys();
        if (!missingCore.isEmpty()) {
            logger.log("DexKit 反射缺少必需绑定：" + missingCore, null);
            return null;
        }
        logger.log("DexKit 跳过不可用的可选绑定：类=" + (profile.classes.size() - classes.size())
                + ", 方法=" + (profile.methods.size() - methods.size())
                + ", 字段=" + (profile.fields.size() - fields.size()), null);
        return usable;
    }

    static NagramDexProfile readCache(File file, String apkFingerprint) {
        if (file == null || !file.isFile() || apkFingerprint == null || apkFingerprint.isEmpty()) return null;
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            props.load(in);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
        if (!RULE_VERSION.equals(props.getProperty("rules"))
                || !apkFingerprint.equals(props.getProperty("apk"))) {
            return null;
        }
        NagramDexProfile profile = fromProperties(props);
        return hasMinimumCore(profile) ? profile : null;
    }

    static void writeCache(File file, String apkFingerprint, NagramDexProfile profile) throws IOException {
        File parent = file.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("无法创建宿主缓存目录");
        }
        Properties props = profile.toProperties();
        props.setProperty("rules", RULE_VERSION);
        props.setProperty("apk", apkFingerprint);
        File temporary = File.createTempFile("nagram-dex-", ".tmp", parent);
        try {
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                props.store(out, "DexKit resolution cache");
            }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
    }

    Properties toProperties() {
        Properties props = new Properties();
        for (Map.Entry<String, String> entry : classes.entrySet()) {
            props.setProperty(CLASS_PREFIX + entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, MethodSpec> entry : methods.entrySet()) {
            props.setProperty(METHOD_PREFIX + entry.getKey(), entry.getValue().encode());
        }
        for (Map.Entry<String, FieldSpec> entry : fields.entrySet()) {
            props.setProperty(FIELD_PREFIX + entry.getKey(), entry.getValue().encode());
        }
        return props;
    }

    static NagramDexProfile fromProperties(Properties props) {
        if (props == null) return null;
        Map<String, String> cls = new HashMap<>();
        Map<String, MethodSpec> meth = new HashMap<>();
        Map<String, FieldSpec> fld = new HashMap<>();
        for (String key : props.stringPropertyNames()) {
            String value = props.getProperty(key);
            if (value == null || value.isEmpty()) continue;
            if (key.startsWith(CLASS_PREFIX)) {
                cls.put(key.substring(CLASS_PREFIX.length()), value);
            } else if (key.startsWith(METHOD_PREFIX)) {
                MethodSpec decoded = MethodSpec.decode(value);
                if (decoded != null) meth.put(key.substring(METHOD_PREFIX.length()), decoded);
            } else if (key.startsWith(FIELD_PREFIX)) {
                FieldSpec decoded = FieldSpec.decode(value);
                if (decoded != null) fld.put(key.substring(FIELD_PREFIX.length()), decoded);
            }
        }
        return new NagramDexProfile(cls, meth, fld);
    }

    private static Class<?> loadOwner(HostBridge bridge, Map<String, Class<?>> cache, String className) {
        Class<?> cached = cache.get(className);
        if (cached != null) return cached;
        Class<?> loaded = bridge.loadClass(className);
        if (loaded != null) cache.put(className, loaded);
        return loaded;
    }

    /** 将 DexKit 数组类型名（如 {@code int[]} / {@code foo.Bar[]}）转为 Java 反射类名。 */
    static String toJavaTypeName(String dexType) {
        if (dexType == null || !dexType.endsWith("[]")) return dexType;
        int dims = 0;
        String base = dexType;
        while (base.endsWith("[]")) {
            dims++;
            base = base.substring(0, base.length() - 2);
        }
        StringBuilder sb = new StringBuilder(dims + base.length() + 2);
        for (int i = 0; i < dims; i++) sb.append('[');
        switch (base) {
            case "boolean": return sb.append('Z').toString();
            case "byte": return sb.append('B').toString();
            case "char": return sb.append('C').toString();
            case "short": return sb.append('S').toString();
            case "int": return sb.append('I').toString();
            case "float": return sb.append('F').toString();
            case "long": return sb.append('J').toString();
            case "double": return sb.append('D').toString();
            default: return sb.append('L').append(base).append(';').toString();
        }
    }
}
