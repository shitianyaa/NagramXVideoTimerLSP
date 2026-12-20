package com.shitianyaa.nagramx.videotimer;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 把 {@link NagramDexProfile} 的解析结果翻译成 {@link HostBridge} 成员别名表。
 *
 * <p>官网 Nagram 保留了部分类名但通过 R8 改写了方法名与字段名。宿主成员类与业务代码
 * 按源码逻辑名查询 {@link HostBridge}，由别名表在反射入口处换成实际短名。</p>
 */
final class NagramNames {

    private static final Map<String, String> CLASS_KEYS;
    private static final Map<String, String> LOGICAL_NAMES;

    static {
        Map<String, String> prefixes = new HashMap<>();
        prefixes.put("pv", NagramDexProfile.KEY_PV);
        prefixes.put("mc", NagramDexProfile.KEY_MC);
        prefixes.put("vp", NagramDexProfile.KEY_VP);
        prefixes.put("mo", NagramDexProfile.KEY_MO);
        prefixes.put("mps", NagramDexProfile.KEY_MPS);
        prefixes.put("fcv", NagramDexProfile.KEY_FCV);
        prefixes.put("fcvClick", NagramDexProfile.KEY_FCV_CLICK);
        prefixes.put("fcvSpeed", NagramDexProfile.KEY_FCV_SPEED);
        prefixes.put("apa", NagramDexProfile.KEY_APA);
        prefixes.put("apc", NagramDexProfile.KEY_APC);
        prefixes.put("nc", NagramDexProfile.KEY_NC);
        prefixes.put("dlgo", NagramDexProfile.KEY_DLGO);
        prefixes.put("bs", NagramDexProfile.KEY_BS);
        prefixes.put("np", NagramDexProfile.KEY_NP);
        prefixes.put("io", NagramDexProfile.KEY_IO);
        prefixes.put("ab", NagramDexProfile.KEY_AB);
        prefixes.put("abm", NagramDexProfile.KEY_ABM);
        prefixes.put("abmi", NagramDexProfile.KEY_ABMI);
        prefixes.put("abmsi", NagramDexProfile.KEY_ABMSI);
        prefixes.put("rliv", NagramDexProfile.KEY_RLIV);
        prefixes.put("sbv", NagramDexProfile.KEY_SBV);
        prefixes.put("sbvd", NagramDexProfile.KEY_SBVD);
        prefixes.put("biv", NagramDexProfile.KEY_BIV);
        prefixes.put("sid", NagramDexProfile.KEY_SID);
        prefixes.put("atd", NagramDexProfile.KEY_ATD);
        prefixes.put("ppd", NagramDexProfile.KEY_PPD);
        prefixes.put("ppv", NagramDexProfile.KEY_PPV);
        prefixes.put("prvv", NagramDexProfile.KEY_PRVV);
        prefixes.put("fl", NagramDexProfile.KEY_FL);
        prefixes.put("mdc", NagramDexProfile.KEY_MDC);
        prefixes.put("mc_c", NagramDexProfile.KEY_MC_CTRL);
        prefixes.put("uc", NagramDexProfile.KEY_UC);
        prefixes.put("il", NagramDexProfile.KEY_IL);
        prefixes.put("imloc", NagramDexProfile.KEY_IMLOC);
        prefixes.put("theme", NagramDexProfile.KEY_THEME);
        prefixes.put("tc", NagramDexProfile.KEY_TC);
        prefixes.put("dtp", NagramDexProfile.KEY_DTP);
        prefixes.put("lc", NagramDexProfile.KEY_LC);
        prefixes.put("au", NagramDexProfile.KEY_AU);
        prefixes.put("al", NagramDexProfile.KEY_AL);
        prefixes.put("la", NagramDexProfile.KEY_LA);
        prefixes.put("tms", NagramDexProfile.KEY_TMS);
        prefixes.put("scb", NagramDexProfile.KEY_SCB);
        prefixes.put("mscb", NagramDexProfile.KEY_MSCB);
        prefixes.put("pmc", NagramDexProfile.KEY_PMC);
        prefixes.put("msc", NagramDexProfile.KEY_MSC);
        prefixes.put("mmcBuilder", NagramDexProfile.KEY_MMC_BLD);
        prefixes.put("msImpl", NagramDexProfile.KEY_MS_IMPL);
        prefixes.put("tvs", NagramDexProfile.KEY_TVS);
        prefixes.put("sc", NagramDexProfile.KEY_SC);
        prefixes.put("exo", NagramDexProfile.KEY_EXO);
        prefixes.put("ca", NagramDexProfile.KEY_CA);
        prefixes.put("ir", NagramDexProfile.KEY_IR);
        prefixes.put("rp2", NagramDexProfile.KEY_RP2);
        CLASS_KEYS = Collections.unmodifiableMap(prefixes);

        Map<String, String> logical = new HashMap<>();
        // 字段：profile 键名后缀与宿主语义名不同的显式映射
        logical.put("pv.currentMessage", "currentMessageObject");
        logical.put("mc.playingMessage", "playingMessageObject");
        logical.put("mc.goingToShowMessage", "goingToShowMessageObject");
        logical.put("mc.downloading", "downloadingCurrentMessage");
        logical.put("mc.currentAspectRatioReady", "currentAspectRatioFrameLayoutReady");
        logical.put("fcv.subtitleView", "subtitleTextView");
        logical.put("fcv.titleView", "titleTextView");
        logical.put("fcv.lastMessage", "lastMessageObject");
        logical.put("al.context", "applicationContext");
        logical.put("tms.mediaSession", "session");

        // 方法：多签名/语义后缀映射到标准逻辑名（参数数量与类型仍由调用方匹配）
        logical.put("mo.isVideoMessageStatic", "isVideoMessage");
        logical.put("mo.getDialogIdStatic", "getDialogIdFromOwner");
        logical.put("mo.getMusicTitle1", "getMusicTitle");
        logical.put("mo.getMusicAuthor1", "getMusicAuthor");
        logical.put("abmsi.setEnabledByColor4", "setEnabledByColor");
        logical.put("abmsi.setTextAndIcon3", "setTextAndIcon");
        logical.put("rliv.setAnimation3", "setAnimation");
        logical.put("fl.loadFile4", "loadFile");
        logical.put("fl.loadFile5", "loadFile");
        logical.put("biv.setImageFull", "setImage");
        logical.put("pv.openPhotoList", "openPhoto");
        logical.put("mc.cleanupPlayer4", "cleanupPlayer");
        logical.put("bs.fixNavigationBar0", "fixNavigationBar");
        logical.put("bs.fixNavigationBar1", "fixNavigationBar");
        logical.put("apa.updateProgress2", "updateProgress");
        logical.put("lc.getString2", "getString");
        // 保留缓存键，宿主两参方法只选取复数模板。
        logical.put("lc.formatPluralString", "getPluralString");
        logical.put("au.formatShortDuration2", "formatShortDuration");
        logical.put("theme.getColorRp", "getColor");
        LOGICAL_NAMES = Collections.unmodifiableMap(logical);
    }

    final Map<String, List<String>> fields;
    private final Map<String, List<NagramDexProfile.MethodSpec>> methods;

    private NagramNames(Map<String, List<String>> fields, Map<String, List<NagramDexProfile.MethodSpec>> methods) {
        this.fields = fields;
        this.methods = methods;
    }

    static NagramNames build(NagramDexProfile profile) {
        if (profile == null) return new NagramNames(Collections.emptyMap(), Collections.emptyMap());
        Map<String, Set<String>> fields = new HashMap<>();
        Map<String, Set<NagramDexProfile.MethodSpec>> methods = new HashMap<>();
        for (Map.Entry<String, NagramDexProfile.FieldSpec> entry : profile.fields.entrySet()) {
            NagramDexProfile.FieldSpec spec = entry.getValue();
            putMember(profile, fields, entry.getKey(), 'F', -1, spec.className, spec.fieldName);
        }
        for (Map.Entry<String, NagramDexProfile.MethodSpec> entry : profile.methods.entrySet()) {
            NagramDexProfile.MethodSpec spec = entry.getValue();
            putMember(profile, methods, entry.getKey(), 'M', spec.paramTypes.size(), spec.className, spec);
        }
        return new NagramNames(freeze(fields), freeze(methods));
    }

    Map<String, List<Method>> resolveMethods(HostBridge bridge) {
        Map<String, Class<?>> classes = new HashMap<>();
        Map<NagramDexProfile.MethodSpec, Method> resolved = new HashMap<>();
        Map<String, Set<Method>> indexed = new HashMap<>();
        for (Map.Entry<String, List<NagramDexProfile.MethodSpec>> entry : methods.entrySet()) {
            for (NagramDexProfile.MethodSpec spec : entry.getValue()) {
                if (!resolved.containsKey(spec)) resolved.put(spec, spec.resolve(bridge, classes));
                Method method = resolved.get(spec);
                if (method != null) addAlias(indexed, entry.getKey(), method);
            }
        }
        return freeze(indexed);
    }

    private static <T> Map<String, List<T>> freeze(Map<String, Set<T>> values) {
        Map<String, List<T>> frozen = new HashMap<>(values.size());
        for (Map.Entry<String, Set<T>> entry : values.entrySet()) {
            frozen.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(frozen);
    }

    private static <T> void putMember(
            NagramDexProfile profile,
            Map<String, Set<T>> out,
            String profileKey,
            char kind,
            int parameterCount,
            String declaredClassName,
            T binding
    ) {
        int dot = profileKey.indexOf('.');
        if (dot <= 0 || dot + 1 >= profileKey.length()) return;
        String classKey = CLASS_KEYS.get(profileKey.substring(0, dot));
        if (classKey == null) return;
        String ownerType = profile.classes.get(classKey);
        if (ownerType == null && declaredClassName == null) return;

        String rawSuffix = profileKey.substring(dot + 1);
        String logical = LOGICAL_NAMES.getOrDefault(profileKey, rawSuffix);

        if (ownerType != null) {
            registerAliasKeys(out, ownerType, kind, parameterCount, logical, rawSuffix, binding);
        }
        if (declaredClassName != null && !declaredClassName.equals(ownerType)) {
            registerAliasKeys(out, declaredClassName, kind, parameterCount, logical, rawSuffix, binding);
        }
    }

    private static <T> void registerAliasKeys(
            Map<String, Set<T>> out,
            String className,
            char kind,
            int parameterCount,
            String logical,
            String rawSuffix,
            T binding
    ) {
        addAlias(out, HostBridge.aliasKey(className, kind, logical), binding);
        if (kind == 'M' && parameterCount >= 0) {
            addAlias(out, HostBridge.methodArityAliasKey(className, parameterCount, logical), binding);
        }
        if (!rawSuffix.equals(logical)) {
            addAlias(out, HostBridge.aliasKey(className, kind, rawSuffix), binding);
            if (kind == 'M' && parameterCount >= 0) {
                addAlias(out, HostBridge.methodArityAliasKey(className, parameterCount, rawSuffix), binding);
            }
        }
    }

    private static <T> void addAlias(Map<String, Set<T>> out, String key, T binding) {
        Set<T> list = out.get(key);
        if (list == null) {
            list = new LinkedHashSet<>();
            out.put(key, list);
        }
        list.add(binding);
    }
}
