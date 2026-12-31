package com.shitianyaa.nagramx.videotimer;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.util.SparseArray;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.enums.MatchType;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.FieldData;
import org.luckypray.dexkit.result.FieldUsingType;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.result.UsingFieldData;
import org.luckypray.dexkit.result.UsingNumberData;

import java.io.File;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 基于 DexKit 求解 Nagram 和 Telegram 的混淆类、方法与字段布局。
 */
final class NagramDexResolver {

    private NagramDexResolver() {
    }

    static NagramDexProfile resolve(DexKitBridge dex, ClassLoader loader, String applicationClass,
                                    HostBridge.Logger logger, java.util.function.IntConsumer progress) {
        ResolverState s = new ResolverState(dex, logger);
        progress.accept(1);
        if (!resolveCoreAndControllerClasses(s)) return null;
        progress.accept(2);
        if (!resolveMediaAndPlayerClasses(s)) return null;
        progress.accept(3);
        resolveUiClasses(s);
        progress.accept(4);
        if (!resolvePlayerAndPhotoMembers(s)) return null;
        progress.accept(5);
        resolveAudioServiceAndMediaMembers(s);
        progress.accept(6);
        resolveUiWidgetMembers(s);
        progress.accept(7);
        resolveApplicationContext(s, applicationClass);
        resolveMessengerUtilMembers(s, loader);
        NagramDexProfile profile = new NagramDexProfile(s.classes, s.methods, s.fields);
        List<String> missing = profile.missingCoreKeys();
        if (!missing.isEmpty()) {
            logger.log("DexKit 缺少核心符号：" + String.join(", ", missing), null);
            return null;
        }
        return profile;
    }

    // Pause and seek notify by account; video state asks the account's FileLoader.
    // Only independent, unambiguous reads that agree can identify the account.
    static <T> T selectAccountField(List<T> pause, List<T> seek, List<T> video) {
        if (pause.size() > 1 || seek.size() > 1) return null;
        if (!pause.isEmpty() && !seek.isEmpty()) {
            return pause.get(0).equals(seek.get(0)) ? pause.get(0) : null;
        }
        List<T> audio = pause.isEmpty() ? seek : pause;
        return audio.size() == 1 && video.size() == 1 && audio.get(0).equals(video.get(0)) ? audio.get(0) : null;
    }

    static <T> List<T> menuItemCandidates(List<T> candidates, Predicate<T> usedByViewer) {
        if (candidates.size() < 2) return candidates;
        List<T> matches = new ArrayList<>(candidates);
        matches.removeIf(usedByViewer.negate());
        return matches;
    }

    static <T> List<T> documentGetterCandidates(List<T> getters, Predicate<T> calledByPlay, Predicate<T> calledByVideo) {
        if (getters.size() < 2) return getters;
        List<T> played = new ArrayList<>(getters);
        played.removeIf(calledByPlay.negate());
        if (!played.isEmpty()) return played;
        List<T> video = new ArrayList<>(getters);
        video.removeIf(calledByVideo.negate());
        return video;
    }

    private static boolean resolveCoreAndControllerClasses(ResolverState s) {
        ClassData cm = s.getClass(NagramDexProfile.KEY_CM);
        if (cm == null || cm.getSuperClass() == null) {
            s.logger.log("宿主缺少 ConnectionsManager 或 BaseController", null);
            return false;
        }
        ClassData bc = cm.getSuperClass();
        s.putClass(NagramDexProfile.KEY_BC, bc);
        s.putReturnClass(NagramDexProfile.KEY_FL, bc, "getFileLoader");
        s.putReturnClass(NagramDexProfile.KEY_MDC, bc, "getMediaDataController");
        s.putReturnClass(NagramDexProfile.KEY_MS, bc, "getMessagesStorage");
        s.putReturnClass(NagramDexProfile.KEY_MC_CTRL, bc, "getMessagesController");
        s.putReturnClass(NagramDexProfile.KEY_UC, bc, "getUserConfig");
        s.putReturnClass(NagramDexProfile.KEY_NC, bc, "getNotificationCenter");

        s.putClass(NagramDexProfile.KEY_SC, s.findUniqueClass("SharedConfig", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Arrays.asList("playOrderReversed", "repeatMode", "mainconfig", "devicePerformanceClass"),
                        StringMatchType.Equals))));
        s.putClass(NagramDexProfile.KEY_AU, s.findUniqueClass("AndroidUtilities", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Arrays.asList("%d:%02d:%02d", "fonts/rmedium.ttf"), StringMatchType.Equals))));
        s.putClass(NagramDexProfile.KEY_LC, s.findUniqueClass("LocaleController", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Collections.singletonList(" isLoadingRemote="), StringMatchType.Equals))));
        s.putClass(NagramDexProfile.KEY_IL, s.findUniqueClass("ImageLoader", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Arrays.asList("audio path = ", "000000000_999999.f"), StringMatchType.Equals))));

        List<ClassData> imlocHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().addMethod(MethodMatcher.create()
                        .paramTypes("org.telegram.tgnet.TLRPC$PhotoSize", "org.telegram.tgnet.TLObject"))))) {
            for (MethodData m : c.getMethods()) {
                if (m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLRPC$PhotoSize", "org.telegram.tgnet.TLObject"))
                        && c.getName().equals(m.getReturnTypeName())) {
                    imlocHits.add(c);
                    break;
                }
            }
        }
        s.putClass(NagramDexProfile.KEY_IMLOC, s.unique(imlocHits, "ImageLocation"));

        String peerType = s.tlFieldType("org.telegram.tgnet.TLRPC$Message", "peer_id", "org.telegram.tgnet.TLRPC$Peer");
        String inputPeerType = s.tlFieldType("org.telegram.tgnet.TLRPC$TL_messages_sendMessage", "peer", "org.telegram.tgnet.TLRPC$InputPeer");
        if (peerType != null && inputPeerType != null) {
            s.putClass(NagramDexProfile.KEY_DLGO, s.findUniqueClass("DialogObject", FindClass.create()
                    .matcher(ClassMatcher.create()
                            .addMethod(MethodMatcher.create().paramTypes(peerType).returnType("long"))
                            .addMethod(MethodMatcher.create().paramTypes(inputPeerType).returnType("long")))));
        } else {
            s.logger.log("DexKit 缺少 DialogObject 参数类型：peer=" + peerType + ", inputPeer=" + inputPeerType, null);
        }

        return s.hasClasses(
                NagramDexProfile.KEY_FL, NagramDexProfile.KEY_MC_CTRL,
                NagramDexProfile.KEY_UC, NagramDexProfile.KEY_NC,
                NagramDexProfile.KEY_AU, NagramDexProfile.KEY_LC, NagramDexProfile.KEY_DLGO);
    }

    private static boolean resolveMediaAndPlayerClasses(ResolverState s) {
        List<ClassData> vpdHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().modifiers(Modifier.INTERFACE, MatchType.Contains)
                        .addMethod(MethodMatcher.create().name("onRenderedFirstFrame"))
                        .addMethod(MethodMatcher.create().name("onSurfaceDestroyed"))
                        .addMethod(MethodMatcher.create().name("onStateChanged"))
                        .addMethod(MethodMatcher.create().name("onVideoSizeChanged"))))) {
            vpdHits.add(c);
        }
        ClassData vpd = s.putClass(NagramDexProfile.KEY_VPD, s.unique(vpdHits, "VideoPlayerDelegate"));
        if (vpd == null) return false;

        ClassData vp = s.putClass(NagramDexProfile.KEY_VP, s.findUniqueClass("VideoPlayer", FindClass.create()
                .matcher(ClassMatcher.create()
                        .addFieldForType(vpd.getName())
                        .addFieldForType(TextureView.class.getName()))));
        if (vp == null) return false;

        ClassData mc = s.getClass(NagramDexProfile.KEY_MC);
        ClassData pv = s.getClass(NagramDexProfile.KEY_PV);
        if (!s.hasClasses(NagramDexProfile.KEY_MC, NagramDexProfile.KEY_PV)) return false;

        ClassData mo = s.putClass(NagramDexProfile.KEY_MO, resolveMessageObject(s, mc, pv));
        if (mo == null) return false;

        // R8 可以把委托中的捕获字段合并为 Object，Telegram 13.5.0 还追加了一个可空第 6 参。
        List<ClassData> mcVpdHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().addInterface(vpd.getName())))) {
            for (MethodData m : c.getMethods()) {
                if (!"<init>".equals(m.getName())) continue;
                List<String> pt = m.getParamTypeNames();
                if ((pt.size() == 5 || (pt.size() == 6 && s.isAppType(pt.get(5))))
                        && pt.subList(0, 5).equals(Arrays.asList(mc.getName(), "int", mo.getName(), "int[]", "boolean"))) {
                    mcVpdHits.add(c);
                    break;
                }
            }
        }
        s.putClass(NagramDexProfile.KEY_MC_VPD, s.unique(mcVpdHits, "MCVideoPlayerDelegate"));

        List<ClassData> pvVpSubHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().superClass(vp.getName())))) {
            if (!s.methods(c, m -> "onRenderedFirstFrame".equals(m.getName()) && m.getParamCount() == 0
                    && !s.writeFieldsOf(m, pv.getName(), "boolean").isEmpty()).isEmpty()) {
                pvVpSubHits.add(c);
            }
        }
        s.putClass(NagramDexProfile.KEY_VP_PV_SUB, s.unique(pvVpSubHits, "PhotoViewerVideoPlayerSubclass"));

        List<ClassData> exoHits = new ArrayList<>();
        Set<String> seenExo = new HashSet<>();
        for (FieldData f : vp.getFields()) {
            String tn = f.getTypeName();
            if (s.isAppType(tn) && seenExo.add(tn)) {
                ClassData fc = s.getClass(tn);
                if (fc != null && s.hasMethod(fc, "getDuration", "long")) exoHits.add(fc);
            }
        }
        s.putClass(NagramDexProfile.KEY_EXO, s.unique(exoHits, "ExoPlayerImpl"));

        ClassData tms = s.putClass(NagramDexProfile.KEY_TMS, s.findUniqueClass("TelegramMediaSession", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Arrays.asList("TelegramMediaSession", "auto_lastSelectedDialog"), StringMatchType.Equals))));
        ClassData scb = null;
        if (tms != null) {
            List<ClassData> scbHits = s.dex.findClass(FindClass.create()
                    .matcher(ClassMatcher.create()
                            .addFieldForType(tms.getName())
                            .addEqString("org.telegram.android.musicplayer.shuffle")));
            if (scbHits.isEmpty()) {
                Set<String> seenScb = new HashSet<>();
                for (MethodData m : tms.getMethods()) {
                    for (MethodData inv : s.invokedMethods(m)) {
                        if (!"<init>".equals(inv.getName())) continue;
                        String owner = inv.getDeclaredClassName();
                        if (!seenScb.add(owner)) continue;
                        ClassData cls = s.getClass(owner);
                        if (cls != null && s.classUsesStrings(cls,
                                "org.telegram.android.musicplayer.shuffle",
                                "org.telegram.android.musicplayer.repeat")) {
                            scbHits.add(cls);
                        }
                    }
                }
            }
            scb = s.putClass(NagramDexProfile.KEY_SCB, s.unique(scbHits, "SessionCallback"));
        }
        ClassData mps = s.getClass(NagramDexProfile.KEY_MPS);
        if (scb != null && scb.getSuperClass() != null) {
            String scbBase = scb.getSuperClass().getName();
            List<ClassData> mscbHits = new ArrayList<>();
            for (ClassData c : s.dex.findClass(FindClass.create()
                    .matcher(ClassMatcher.create().superClass(scbBase)
                            .addEqString("org.telegram.android.musicplayer.repeat")))) {
                if (!c.getName().equals(scb.getName())) mscbHits.add(c);
            }
            if (mscbHits.isEmpty() && mps != null && s.classConstructs(mps, scb.getName())
                    && s.classUsesStrings(scb, "org.telegram.android.musicplayer.repeat")) {
                mscbHits.add(scb);
            }
            s.putClass(NagramDexProfile.KEY_MSCB, s.unique(mscbHits, "MusicServiceCallback"));
        }

        s.putClass(NagramDexProfile.KEY_PMC, s.findUniqueClass("PlatformMediaCallback", FindClass.create()
                .matcher(ClassMatcher.create().superClass("android.media.session.MediaSession$Callback"))));
        if (mps != null) {
            List<ClassData> mscHits = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (FieldData f : mps.getFields()) {
                String tn = f.getTypeName();
                if (!s.isPlatformType(tn) && seen.add(tn)) {
                    ClassData fc = s.getClass(tn);
                    if (fc != null && s.hasParamType(fc, "android.support.v4.media.session.PlaybackStateCompat", "void")) {
                        mscHits.add(fc);
                    }
                }
            }
            ClassData msc = s.putClass(NagramDexProfile.KEY_MSC, s.unique(mscHits, "MediaSessionCompat"));
            if (msc != null) {
                s.putClass(NagramDexProfile.KEY_MS_IMPL, s.findUniqueClass("MediaSessionImplApi21", FindClass.create()
                        .matcher(ClassMatcher.create()
                                .addFieldForType("android.media.session.MediaSession")
                                .addFieldForType("android.support.v4.media.session.MediaSessionCompat$Token"))));
            }
        }

        List<ClassData> mmcHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().addFieldForType("android.os.Bundle")))) {
            for (MethodData m : c.getMethods()) {
                if (m.getParamTypeNames().contains("android.support.v4.media.MediaMetadataCompat")) {
                    mmcHits.add(c);
                    break;
                }
            }
        }
        s.putClass(NagramDexProfile.KEY_MMC_BLD, s.unique(mmcHits, "MediaMetadataCompatBuilder"));
        return s.hasClasses(NagramDexProfile.KEY_EXO);
    }

    private static ClassData resolveMessageObject(ResolverState s, ClassData mc, ClassData pv) {
        Set<String> viewerTypes = new HashSet<>();
        for (FieldData field : pv.getFields()) {
            if (s.isAppType(field.getTypeName())) viewerTypes.add(field.getTypeName());
        }
        List<ClassData> candidates = new ArrayList<>();
        for (FieldData field : mc.getFields()) {
            String type = field.getTypeName();
            if (viewerTypes.remove(type)) {
                ClassData candidate = s.dex.getClassData(type);
                if (candidate != null && s.hasFieldOfType(candidate, "org.telegram.tgnet.TLRPC$Message")) {
                    candidates.add(candidate);
                }
            }
        }
        return s.unique(candidates, "MessageObject");
    }

    private static void resolveUiClasses(ResolverState s) {
        ClassData ca = s.putClass(NagramDexProfile.KEY_CA, s.findUniqueClass("ChatActivity", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Arrays.asList("ChatActivity didReceiveNewMessages start", "PreviewForwardMessagesCount"),
                        StringMatchType.Equals))));
        ClassData bf = (ca != null && ca.getSuperClass() != null)
                ? s.putClass(NagramDexProfile.KEY_BF, ca.getSuperClass()) : null;
        ClassData ab = bf != null ? s.putFieldClass(NagramDexProfile.KEY_AB, bf, "actionBar") : null;
        ClassData rp = bf != null ? s.putFieldClass(NagramDexProfile.KEY_RP, bf, "resourceProvider") : null;

        s.putClass(NagramDexProfile.KEY_TC, s.findUniqueClass("ThemeColors", FindClass.create()
                .matcher(ClassMatcher.create().usingStrings(
                        Arrays.asList("wallpaperFileOffset", "dialogBackground"), StringMatchType.Equals))));

        if (rp != null) {
            List<ClassData> dtpHits = new ArrayList<>();
            for (ClassData c : s.dex.findClass(FindClass.create()
                    .matcher(ClassMatcher.create().addInterface(rp.getName())))) {
                for (MethodData m : c.getMethods()) {
                    if (s.hasInt(m, -1308622848) && s.hasInt(m, -1056964608)) {
                        dtpHits.add(c);
                        break;
                    }
                }
            }
            s.putClass(NagramDexProfile.KEY_DTP, s.unique(dtpHits, "DarkThemeResourceProvider"));

            s.putClass(NagramDexProfile.KEY_THEME, s.findUniqueClass("Theme", FindClass.create()
                    .matcher(ClassMatcher.create().addMethod(MethodMatcher.create()
                            .modifiers(Modifier.STATIC, MatchType.Contains)
                            .paramTypes("int", rp.getName())
                            .returnType(Integer.class.getName())))));
        }

        ClassData abmi = s.putClass(NagramDexProfile.KEY_ABMI, s.findUniqueClass("ActionBarMenuItem", FindClass.create()
                .matcher(ClassMatcher.create().superClass(FrameLayout.class.getName())
                        .addMethod(MethodMatcher.create().name("getIconView"))
                        .addMethod(MethodMatcher.create().name("getPopupLayout"))
                        .addMethod(MethodMatcher.create().name("setShowedFromBottom")))));
        String popupLayoutType = "org.telegram.ui.ActionBar.ActionBarPopupWindow$ActionBarPopupWindowLayout";
        if (abmi != null) {
            List<ClassData> abmHits = new ArrayList<>();
            for (FieldData f : abmi.getFields()) {
                String tn = f.getTypeName();
                if (Modifier.isFinal(f.getModifiers()) && s.isAppType(tn)) {
                    ClassData fc = s.getClass(tn);
                    if (fc != null && fc.getSuperClass() != null
                            && LinearLayout.class.getName().equals(fc.getSuperClass().getName())) {
                        abmHits.add(fc);
                    }
                }
            }
            s.putClass(NagramDexProfile.KEY_ABM, s.unique(abmHits, "ActionBarMenu"));
            s.putReturnClass(NagramDexProfile.KEY_RLIV, abmi, "getIconView");
            for (MethodData m : abmi.getMethods()) {
                if ("getPopupLayout".equals(m.getName()) && m.getParamCount() == 0) {
                    popupLayoutType = m.getReturnTypeName();
                    break;
                }
            }
        }

        s.putClass(NagramDexProfile.KEY_ABMSI, s.findUniqueClass("ActionBarMenuSubItem", FindClass.create()
                .matcher(ClassMatcher.create().superClass(FrameLayout.class.getName())
                        .addMethod(MethodMatcher.create().name("setSubtext"))
                        .addMethod(MethodMatcher.create().name("setSelectorColor"))
                        .addMethod(MethodMatcher.create().name("setRightIcon"))
                        .addMethod(MethodMatcher.create().name("setCheckColor")))));

        ClassData apc = s.putClass(NagramDexProfile.KEY_APC, s.findUniqueClass("AudioPlayerCell", FindClass.create()
                .matcher(ClassMatcher.create()
                        .addFieldForType(NagramDexProfile.KEY_RP2)
                        .addMethod(MethodMatcher.create().name("getMessageObject"))
                        .addMethod(MethodMatcher.create().name("getObserverTag"))
                        .addMethod(MethodMatcher.create().name("updateColors")))));
        ClassData apa = null;
        if (apc != null) {
            apa = s.putClass(NagramDexProfile.KEY_APA, s.findUniqueClass("AudioPlayerAlert", FindClass.create()
                    .matcher(ClassMatcher.create()
                            .addMethod(MethodMatcher.create().name("getObserverTag"))
                            .addMethod(MethodMatcher.create().name("didReceivedNotification"))
                            .addMethod(MethodMatcher.create().name("onBackPressed"))
                            .addMethod(MethodMatcher.create().addInvoke(
                                    MethodMatcher.create().declaredClass(apc.getName()))))));
        }
        if (apa != null && apa.getSuperClass() != null) {
            s.putClass(NagramDexProfile.KEY_BS, apa.getSuperClass());
        }

        s.putClass(NagramDexProfile.KEY_NP, s.findUniqueClass("NumberPicker", FindClass.create()
                .matcher(ClassMatcher.create().superClass(LinearLayout.class.getName())
                        .addMethod(MethodMatcher.create().name("getValue"))
                        .addMethod(MethodMatcher.create().name("setAllItemsCount"))
                        .addMethod(MethodMatcher.create().name("setWrapSelectorWheel"))
                        .addMethod(MethodMatcher.create().name("setMaxValue")))));

        ClassData sbv = s.putClass(NagramDexProfile.KEY_SBV, s.findUniqueClass("SeekBarView", FindClass.create()
                .matcher(ClassMatcher.create().superClass(FrameLayout.class.getName())
                        .addMethod(MethodMatcher.create().name("setDelegate"))
                        .addMethod(MethodMatcher.create().name("setReportChanges"))
                        .addMethod(MethodMatcher.create().name("setOuterColor"))
                        .addMethod(MethodMatcher.create().name("setInnerColor")))));
        if (sbv != null) {
            for (MethodData m : sbv.getMethods()) {
                if ("setDelegate".equals(m.getName()) && m.getParamCount() == 1) {
                    s.putClass(NagramDexProfile.KEY_SBVD, s.getClass(m.getParamTypeNames().get(0)));
                    break;
                }
            }
        }

        List<ClassData> bivHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().superClass(View.class.getName())
                        .addMethod(MethodMatcher.create().name("setRoundRadius"))
                        .addMethod(MethodMatcher.create().name("getImageReceiver"))
                        .addMethod(MethodMatcher.create().name("setImageDrawable"))))) {
            int irCount = 0;
            for (FieldData f : c.getFields()) if (NagramDexProfile.KEY_IR.equals(f.getTypeName())) irCount++;
            if (irCount == 2) bivHits.add(c);
        }
        s.putClass(NagramDexProfile.KEY_BIV, s.unique(bivHits, "BackupImageView"));

        ClassData sid = s.putClass(NagramDexProfile.KEY_SID, s.findUniqueClass("SpeedIconDrawable", FindClass.create()
                .matcher(ClassMatcher.create()
                        .superClass(Drawable.class.getName())
                        .addInterface("android.graphics.drawable.Drawable$Callback")
                        .addEqString("X"))));
        if (sid != null) {
            List<ClassData> atdHits = new ArrayList<>();
            for (FieldData f : sid.getFields()) {
                if (s.isAppType(f.getTypeName()) && !f.getTypeName().equals(sid.getName())) {
                    ClassData fc = s.getClass(f.getTypeName());
                    if (fc != null) atdHits.add(fc);
                }
            }
            s.putClass(NagramDexProfile.KEY_ATD, s.unique(atdHits, "AnimatedTextDrawable"));
        }

        ClassData ppd = null;
        if (apa != null && sid != null) {
            List<ClassData> ppdHits = new ArrayList<>();
            for (FieldData f : apa.getFields()) {
                String tn = f.getTypeName();
                if (s.isAppType(tn) && !tn.equals(sid.getName())) {
                    ClassData fc = s.getClass(tn);
                    if (fc != null && fc.getSuperClass() != null
                            && Drawable.class.getName().equals(fc.getSuperClass().getName())
                            && s.methods(fc, mm -> !s.isStatic(mm)
                                    && mm.getParamTypeNames().equals(Arrays.asList("boolean", "boolean"))).size() == 1) {
                        ppdHits.add(fc);
                    }
                }
            }
            ppd = s.putClass(NagramDexProfile.KEY_PPD, s.unique(ppdHits, "PlayPauseDrawable"));
        }

        List<ClassData> ioHits = new ArrayList<>();
        for (ClassData c : s.dex.findClass(FindClass.create()
                .matcher(ClassMatcher.create().superClass(Object.class.getName())
                        .addFieldForType(popupLayoutType)))) {
            for (MethodData m : c.getMethods()) {
                if (!s.isStatic(m) && m.getParamCount() == 0
                        && s.invokesNameContains(m, "showAtLocation")) {
                    ioHits.add(c);
                    break;
                }
            }
        }
        ClassData io = s.putClass(NagramDexProfile.KEY_IO, s.unique(ioHits, "ItemOptions"));
        if (io != null) {
            for (FieldData f : io.getFields()) {
                ClassData ft = s.getClass(f.getTypeName());
                if (ft != null && ft.getSuperClass() != null && ft.getSuperClass().getSuperClass() != null
                        && PopupWindow.class.getName().equals(ft.getSuperClass().getSuperClass().getName())) {
                    s.putClass(NagramDexProfile.KEY_ABPW, ft.getSuperClass());
                    break;
                }
            }
        }

        ClassData pv = s.getClass(NagramDexProfile.KEY_PV);
        if (pv != null && ppd != null) {
            List<ClassData> ppvHits = new ArrayList<>();
            for (FieldData f : pv.getFields()) {
                String tn = f.getTypeName();
                if (s.isArrayOfAppType(tn)) {
                    String elem = tn.substring(0, tn.length() - 2);
                    ClassData fc = s.getClass(elem);
                    if (fc != null && s.hasFieldOfType(fc, ppd.getName())) ppvHits.add(fc);
                }
            }
            s.putClass(NagramDexProfile.KEY_PPV, s.unique(ppvHits, "PhotoProgressView"));
        }

        ClassData mo = s.getClass(NagramDexProfile.KEY_MO);
        if (pv != null && mo != null && ca != null) {
            MethodData openPhoto = s.unique(s.methods(pv, m -> !s.isStatic(m)
                    && m.getParamCount() == 6
                    && "boolean".equals(m.getReturnTypeName())
                    && m.getParamTypeNames().subList(0, 5).equals(Arrays.asList(
                            mo.getName(), ca.getName(), "long", "long", "long"))), "PV.openPhoto");
            if (openPhoto != null) {
                s.putMethod("pv.openPhoto", openPhoto);
                String providerBase = openPhoto.getParamTypeNames().get(5);
                ClassData base = s.getClass(providerBase);
                Set<String> providerTypes = new HashSet<>();
                providerTypes.add(providerBase);
                if (base != null) {
                    for (ClassData parent : base.getInterfaces()) {
                        providerTypes.add(parent.getName());
                    }
                }
                MethodData openList = s.putMethod("pv.openPhotoList", s.unique(s.methods(pv, m -> !s.isStatic(m)
                        && m.getParamCount() == 6
                        && "boolean".equals(m.getReturnTypeName())
                        && m.getParamTypeNames().subList(0, 5).equals(Arrays.asList(
                                ArrayList.class.getName(), "int", "long", "long", "long"))
                        && providerTypes.contains(m.getParamTypeNames().get(5))), "PV.openPhotoList"));
                List<ClassData> epHits = new ArrayList<>();
                for (ClassData c : s.dex.findClass(FindClass.create()
                        .matcher(ClassMatcher.create().superClass(providerBase).fieldCount(0)))) {
                    for (MethodData m : c.getMethods()) {
                        if (m.isConstructor() && m.getParamCount() == 0) {
                            epHits.add(c);
                            break;
                        }
                    }
                }
                if (!epHits.isEmpty()) {
                    s.putClass(NagramDexProfile.KEY_PV_PROVIDER, s.unique(epHits, "EmptyPhotoViewerProvider"));
                }
                if (openList != null && base != null) {
                    resolvePhotoProviderDefaults(s, base, s.getClass(openList.getParamTypeNames().get(5)));
                }
            }

            List<ClassData> drawerHits = new ArrayList<>();
            for (ClassData c : s.dex.findClass(FindClass.create()
                    .matcher(ClassMatcher.create().superClass(FrameLayout.class.getName())
                            .addFieldForType(NagramDexProfile.KEY_PV)
                            .addMethod(MethodMatcher.create().name("dispatchDraw"))
                            .addMethod(MethodMatcher.create().name("onDraw"))))) {
                drawerHits.add(c);
            }
            s.putClass(NagramDexProfile.KEY_PV_DRAWER, s.unique(drawerHits, "FrameLayoutDrawer"));
        }

        if (ab != null && apa != null) {
            s.putClass(NagramDexProfile.KEY_FCV_CLICK, s.findUniqueClass("FCVOnClick", FindClass.create()
                    .matcher(ClassMatcher.create()
                            .addInterface("android.view.View$OnClickListener")
                            .addFieldForType(NagramDexProfile.KEY_FCV)
                            .addMethod(MethodMatcher.create().addInvoke(
                                    MethodMatcher.create().declaredClass(apa.getName()))))));
        }
    }

    private static boolean resolvePlayerAndPhotoMembers(ResolverState s) {
        ClassData vp = s.getClass(NagramDexProfile.KEY_VP);
        ClassData vpd = s.getClass(NagramDexProfile.KEY_VPD);
        ClassData exo = s.getClass(NagramDexProfile.KEY_EXO);
        ClassData pv = s.getClass(NagramDexProfile.KEY_PV);
        ClassData pvSub = s.getClass(NagramDexProfile.KEY_VP_PV_SUB);
        ClassData ppv = s.getClass(NagramDexProfile.KEY_PPV);
        ClassData mo = s.getClass(NagramDexProfile.KEY_MO);
        ClassData mc = s.getClass(NagramDexProfile.KEY_MC);
        ClassData prvv = s.getClass(NagramDexProfile.KEY_PRVV);
        ClassData sc = s.getClass(NagramDexProfile.KEY_SC);
        ClassData abmi = s.getClass(NagramDexProfile.KEY_ABMI);
        ClassData abmsi = s.getClass(NagramDexProfile.KEY_ABMSI);
        ClassData bf = s.getClass(NagramDexProfile.KEY_BF);
        ClassData rp = s.getClass(NagramDexProfile.KEY_RP);
        ClassData la = s.getClass(NagramDexProfile.KEY_LA);

        // VideoPlayer + ExoPlayer
        MethodData viewerRelease = s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "void".equals(m.getReturnTypeName()) && s.invokes(m, vp.getName(), null, "()long")
                && s.writeFieldsOf(m, pv.getName(), vp.getName()).size() == 1), "pv.releasePlayer");
        List<MethodData> durations = s.methods(vp, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "long".equals(m.getReturnTypeName())
                && s.invokes(m, exo.getName(), "getDuration", "()long"));
        if (durations.size() > 1 && viewerRelease != null) {
            durations.removeIf(m -> !s.invokesMethod(viewerRelease, m));
        }
        MethodData vpDur = s.putMethod("vp.getDuration", s.unique(durations, "vp.getDuration"));
        List<MethodData> positions = s.methods(vp, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "long".equals(m.getReturnTypeName())
                && s.invokesClass(m, exo.getName())
                && !s.invokes(m, exo.getName(), "getDuration", "()long"));
        if (positions.size() > 1 && viewerRelease != null) {
            positions.removeIf(m -> !s.invokesMethod(viewerRelease, m));
        }
        MethodData vpPos = s.putMethod("vp.getCurrentPosition", s.unique(positions, "vp.getCurrentPosition"));
        MethodData vpSeek2 = s.putMethod("vp.seekTo2", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Arrays.asList("long", "boolean"))
                && "void".equals(m.getReturnTypeName())
                && (s.invokesDescriptor(m, "(int,long)void")
                        || s.invokes(m, exo.getName(), null, "(long)void"))), "vp.seekTo2"));
        MethodData vpSeek = s.putMethod("vp.seekTo", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && !Modifier.isFinal(m.getModifiers())
                && m.getParamTypeNames().equals(Collections.singletonList("long"))
                && s.invokesMethod(m, vpSeek2)), "vp.seekTo"));
        MethodData vpIsPlaying = s.putMethod("vp.isPlaying", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.invokesReturn(m, exo.getName(), "()boolean")), "vp.isPlaying"));
        s.putField("vp.delegate", s.unique(s.fields(vp, f -> vpd.getName().equals(f.getTypeName())), "vp.delegate"));
        MethodData vpOnState = s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Arrays.asList("int", "boolean"))
                && "void".equals(m.getReturnTypeName())
                && s.invokes(m, vpd.getName(), "onStateChanged", "(boolean,int)void")), "vp.onPlayerStateChanged");
        MethodData vpPlay = s.putMethod("vp.play", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && !Modifier.isFinal(m.getModifiers())
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.readFields(m).size() >= 2 && s.writeFields(m).size() == 1
                && s.invokesParamReturn(m, exo.getName(), "(boolean)void")
                && !s.invokes(m, "android.os.Handler", "removeCallbacksAndMessages", "(java.lang.Object)void")), "vp.play"));
        MethodData vpPause = s.putMethod("vp.pause", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && !Modifier.isFinal(m.getModifiers())
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.readFields(m).size() >= 2 && s.writeFields(m).size() == 1
                && s.invokesParamReturn(m, exo.getName(), "(boolean)void")
                && s.invokes(m, "android.os.Handler", "removeCallbacksAndMessages", "(java.lang.Object)void")), "vp.pause"));
        MethodData vpLoop = s.putMethod("vp.setLooping", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "void".equals(m.getReturnTypeName())
                && s.writeFields(m).size() == 1
                && s.invokesParamReturn(m, exo.getName(), "(int)void")), "vp.setLooping"));
        s.putMethod("vp.setStreamType", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("int"))
                && "void".equals(m.getReturnTypeName())
                && s.invokesClass(m, exo.getName())), "vp.setStreamType"));
        s.putMethod("vp.setTextureView", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList(TextureView.class.getName()))), "vp.setTextureView"));
        s.putMethod("vp.setSurfaceView", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList(SurfaceView.class.getName()))), "vp.setSurfaceView"));
        MethodData vpSetVol = s.putMethod("vp.setVolume", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("float"))
                && "void".equals(m.getReturnTypeName())
                && s.invokesParamReturn(m, exo.getName(), "(float)void")), "vp.setVolume"));
        s.putMethod("vp.setPlaybackSpeed", s.unique(s.methods(vp, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("float"))
                && "void".equals(m.getReturnTypeName())
                && s.invokesClass(m, exo.getName())
                && !s.invokesParamReturn(m, exo.getName(), "(float)void")), "vp.setPlaybackSpeed"));
        s.putField("vp.textureView", s.unique(s.fields(vp, f -> TextureView.class.getName().equals(f.getTypeName())), "vp.textureView"));
        s.putField("vp.surfaceView", s.unique(s.fields(vp, f -> SurfaceView.class.getName().equals(f.getTypeName())), "vp.surfaceView"));
        if (vpLoop != null) {
            s.putField("vp.looping", s.unique(s.writeFieldsOf(vpLoop, vp.getName(), "boolean"), "vp.looping"));
        }
        if (vpDur != null) {
            s.putField("vp.exoPlayer", s.unique(s.readFieldsOf(vpDur, vp.getName(), exo.getName()), "vp.exoPlayer"));
        }
        if (vpOnState != null) {
            s.putMethod("exo.getPlaybackState", s.unique(s.invokedMethods(vpOnState, exo.getName(), 0, "int"), "exo.getPlaybackState"));
            s.putMethod("exo.getPlayWhenReady", s.unique(s.invokedMethods(vpOnState, exo.getName(), 0, "boolean"), "exo.getPlayWhenReady"));
        }

        // PhotoProgressView + PhotoViewer
        MethodData ppvAlpha = null;
        if (ppv != null) {
            s.putMethod("ppv.setBackgroundState", s.unique(s.methods(ppv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "boolean", "boolean"))), "ppv.setBackgroundState"));
            ppvAlpha = s.putMethod("ppv.setIndexedAlpha", s.unique(s.methods(ppv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "float", "boolean"))), "ppv.setIndexedAlpha"));
            MethodData ppvBgMethod = s.methods.containsKey("ppv.setBackgroundState")
                    ? s.getMethodBySpec(ppv, s.methods.get("ppv.setBackgroundState")) : null;
            if (ppvBgMethod != null) {
                s.putField("ppv.backgroundState", s.unique(s.readFieldsOf(ppvBgMethod, ppv.getName(), "int"), "ppv.backgroundState"));
            }
            s.putField("pv.photoProgressViews", s.unique(s.fields(pv, f -> f.getTypeName().equals(ppv.getName() + "[]")), "pv.photoProgressViews"));
        }

        s.putMethod("pv.getInstance", s.unique(s.methods(pv, m -> s.isStatic(m)
                && m.getParamCount() == 0 && pv.getName().equals(m.getReturnTypeName())
                && s.invokes(m, pv.getName(), "<init>", "()void")), "pv.getInstance"));
        FieldData pvStaticInst = s.unique(s.fields(pv, f -> s.isStatic(f) && pv.getName().equals(f.getTypeName())), "pv.instanceField");
        if (pvStaticInst != null) {
            s.putMethod("pv.hasInstance", s.unique(s.methods(pv, m -> s.isStatic(m)
                    && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                    && s.readFields(m).size() == 1
                    && s.readsField(m, pvStaticInst)), "pv.hasInstance"));
        }
        if (bf != null && rp != null) {
            s.putMethod("pv.setParentActivity", s.unique(s.methods(pv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList(Activity.class.getName(), bf.getName(), rp.getName()))), "pv.setParentActivity"));
        }
        MethodData pvUpd = null;
        if (ppvAlpha != null) {
            final MethodData alphaRef = ppvAlpha;
            pvUpd = s.putMethod("pv.updatePlayerState", s.unique(s.methods(pv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "boolean"))
                    && s.invokesMethod(m, vpIsPlaying) && s.invokesMethod(m, alphaRef)), "pv.updatePlayerState"));
        }
        if (pvUpd != null) {
            s.putField("pv.currentMessage", s.unique(s.readFieldsOf(pvUpd, pv.getName(), mo.getName()), "pv.currentMessage"));
        }
        List<FieldData> imagesArrCandidates = new ArrayList<>();
        for (MethodData m : pv.getMethods()) {
            if (!s.invokes(m, ArrayList.class.getName(), "<init>", "(java.util.Collection)void")) continue;
            List<FieldData> arrReads = s.readFieldsOf(m, pv.getName(), ArrayList.class.getName());
            if (arrReads.size() != 1) continue;
            for (MethodData inv : s.invokedMethods(m)) {
                if (!"<init>".equals(inv.getName())) continue;
                ClassData owner = s.getClass(inv.getDeclaredClassName());
                if (owner != null && !owner.getName().equals(pv.getName()) && s.hasFieldOfType(owner, pv.getName())) {
                    imagesArrCandidates.add(arrReads.get(0));
                    break;
                }
            }
        }
        s.putField("pv.imagesArr", s.unique(imagesArrCandidates, "pv.imagesArr"));
        MethodData pvVis = s.putMethod("pv.isVisible", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.invokedMethods(m).isEmpty() && s.readFields(m).size() == 2
                && s.readFieldsOf(m, pv.getName(), "boolean").size() == 1), "pv.isVisible"));
        if (pvVis != null) {
            s.putField("pv.isVisible", s.unique(s.readFieldsOf(pvVis, pv.getName(), "boolean"), "pv.isVisible"));
        }
        MethodData drawProgress = s.putMethod("pv.drawProgress", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && "void".equals(m.getReturnTypeName())
                && (m.getParamTypeNames().equals(Arrays.asList(Canvas.class.getName(), "float", "float", "float", "float"))
                || m.getParamTypeNames().equals(Arrays.asList("float", "float", "float", "float", Canvas.class.getName())))),
                "pv.drawProgress"));
        s.putMethod("pv.closePhoto", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Arrays.asList("boolean", "boolean"))
                && s.usingStrings(m).contains("seeking from photo viewer to animation object")), "pv.closePhoto"));
        s.putMethod("pv.playVideoOrWeb", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.invokedMethods(m).size() == 2 && s.invokesMethod(m, vpPlay)), "pv.playVideoOrWeb"));
        s.putMethod("pv.pauseVideoOrWeb", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.invokedMethods(m).size() == 2 && s.invokesMethod(m, vpPause)), "pv.pauseVideoOrWeb"));
        s.putMethod("pv.setImageIndex", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("int"))
                && s.invokesDescriptorOnClass(m, pv.getName(), "(int,boolean,boolean,boolean)void")), "pv.setImageIndex"));
        s.putMethod("pv.onActionClick", s.unique(s.methods(pv, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("int"))
                && s.invokesMethod(m, vpSeek)), "pv.onActionClick"));

        resolveViewerPlaybackFields(s, pv, vp.getName(), viewerRelease, pvUpd, drawProgress);
        s.putField("pv.parentActivity", s.unique(s.fields(pv, f -> Activity.class.getName().equals(f.getTypeName())), "pv.parentActivity"));
        s.putField("pv.activityContext", s.unique(s.fields(pv, f -> "android.view.ContextThemeWrapper".equals(f.getTypeName())), "pv.activityContext"));
        if (abmsi != null) {
            s.putField("pv.loopItem", s.unique(s.fields(pv, f -> abmsi.getName().equals(f.getTypeName()) && s.anyMethodReadsAndInvokes(pv, f, vpLoop)), "pv.loopItem"));
        }
        if (abmi != null) {
            s.putField("pv.videoItem", s.unique(s.fields(pv, f -> abmi.getName().equals(f.getTypeName()) && s.anySpeedSetupMethod(pv, f)), "pv.videoItem"));
        }
        ClassData drawer = s.getClass(NagramDexProfile.KEY_PV_DRAWER);
        if (drawer != null) {
            s.putField("pv.containerView", s.unique(s.fields(pv, f -> drawer.getName().equals(f.getTypeName())), "pv.containerView"));
        }
        MethodData firstFrame = s.unique(s.methods(pvSub, m -> "onRenderedFirstFrame".equals(m.getName())
                && m.getParamCount() == 0), "pvSub.onRenderedFirstFrame");
        if (firstFrame != null) {
            s.putField("pv.firstFrameRendered",
                    s.unique(s.writeFieldsOf(firstFrame, pv.getName(), "boolean"), "pv.firstFrameRendered"));
        }
        resolvePlaybackSpeedMembers(s, pv, vp, exo, firstFrame);

        // MessageObject
        s.putMethod("mc.requestAudioFocus", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList(mo.getName()))
                && "void".equals(m.getReturnTypeName())
                && s.invokesNameContains(m, "requestAudioFocus")), "mc.requestAudioFocus"));
        ClassData mcvd = s.getClass(NagramDexProfile.KEY_MC_VPD);
        MethodData mcvdOnState = mcvd == null ? null : s.unique(s.methods(mcvd, m -> "onStateChanged".equals(m.getName())
                && m.getParamTypeNames().equals(Arrays.asList("boolean", "int"))), "mcvd.onStateChanged");
        MethodData mcUpdateVideoState = resolveVideoStateUpdate(s, mc, mo, mcvdOnState);
        s.putField("mo.messageOwner", s.unique(s.fields(mo, f -> "org.telegram.tgnet.TLRPC$Message".equals(f.getTypeName())), "mo.messageOwner"));
        String gameType = s.tlFieldType("org.telegram.tgnet.TLRPC$MessageMedia", "game", "org.telegram.tgnet.TLRPC$TL_game");
        String fwdHeaderType = s.tlFieldType("org.telegram.tgnet.TLRPC$Message", "fwd_from", "org.telegram.tgnet.TLRPC$MessageFwdHeader");
        String peerType = s.tlFieldType("org.telegram.tgnet.TLRPC$Message", "peer_id", "org.telegram.tgnet.TLRPC$Peer");
        MethodData moDocSt = s.putMethod("mo.getDocumentStatic", gameType == null ? null : s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Message"))
                && "org.telegram.tgnet.TLRPC$Document".equals(m.getReturnTypeName())
                && s.readsNamedField(m, gameType, "document")), "mo.getDocumentStatic"));
        List<MethodData> documentGetters = s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "org.telegram.tgnet.TLRPC$Document".equals(m.getReturnTypeName())
                && s.invokesMethod(m, moDocSt));
        MethodData moVidDoc = s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Document"))
                && "boolean".equals(m.getReturnTypeName()) && s.usingStrings(m).contains("video/x-matroska")), "mo.isVideoDoc");
        MethodData moVidSt = s.putMethod("mo.isVideoMessageStatic", s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Message"))
                && "boolean".equals(m.getReturnTypeName()) && s.invokesMethod(m, moVidDoc)), "mo.isVideoMessageStatic"));
        MethodData moVid = s.putMethod("mo.isVideo", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.invokedMethods(m).size() == 1 && s.invokesMethod(m, moVidSt)), "mo.isVideo"));
        MethodData moMusicDoc = s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Document"))
                && "boolean".equals(m.getReturnTypeName()) && s.usingStrings(m).contains("audio/flac")), "mo.isMusicDoc");
        MethodData moMusicSt = s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Message"))
                && "boolean".equals(m.getReturnTypeName()) && s.invokesMethod(m, moMusicDoc)), "mo.isMusicSt");
        MethodData moMusic = s.putMethod("mo.isMusic", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.invokesMethod(m, moMusicSt) && s.invokesMethod(m, moVidSt)), "mo.isMusic"));
        s.putMethod("mo.getId", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "int".equals(m.getReturnTypeName())
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$Message", "ephemeralAnchorMsgId")), "mo.getId"));
        MethodData moDidSt = s.putMethod("mo.getDialogIdStatic", s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Message"))
                && "long".equals(m.getReturnTypeName())
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$Message", "dialog_id")
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$Message", "from_id")), "mo.getDialogIdStatic"));
        s.putMethod("mo.getDialogId", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "long".equals(m.getReturnTypeName())
                && s.invokedMethods(m).size() == 1 && s.invokesMethod(m, moDidSt)), "mo.getDialogId"));
        s.putMethod("mo.getSenderId", fwdHeaderType == null || peerType == null ? null : s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "long".equals(m.getReturnTypeName())
                && s.readsNamedField(m, fwdHeaderType, "saved_from_peer")
                && s.readsNamedField(m, peerType, "user_id")), "mo.getSenderId"));
        s.putMethod("mo.getDuration", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "double".equals(m.getReturnTypeName())
                && documentGetters.stream().anyMatch(getter -> s.invokesMethod(m, getter))
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$DocumentAttribute", "duration")), "mo.getDuration"));
        s.putMethod("mo.getMusicTitle1", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "java.lang.String".equals(m.getReturnTypeName())
                && s.usingStrings(m).contains("/")), "mo.getMusicTitle1"));
        s.putMethod("mo.getMusicAuthor1", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "java.lang.String".equals(m.getReturnTypeName())
                && !s.usingStrings(m).contains("/")
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$DocumentAttribute", "performer")), "mo.getMusicAuthor1"));
        s.putMethod("mo.isLivePhoto", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$MessageMedia", "live_photo")), "mo.isLivePhoto"));
        s.putMethod("mo.isOutOwner", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$Message", "out")
                && s.readFields(m).size() == 2), "mo.isOutOwner"));
        MethodData moRvDoc = s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Document"))
                && "boolean".equals(m.getReturnTypeName())
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$DocumentAttribute", "round_message")
                && s.usingStrings(m).contains("video/mp4")), "mo.isRoundDoc");
        MethodData moRvSt = s.unique(s.methods(mo, m -> s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Message"))
                && "boolean".equals(m.getReturnTypeName()) && s.invokesMethod(m, moRvDoc)), "mo.isRoundSt");
        s.putMethod("mo.isRoundVideo", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.invokesMethod(m, moRvSt) && s.readsField(m, s.getFieldByKey(mo, "mo.messageOwner"))
                && s.writeFieldsOf(m, mo.getName(), "byte").size()
                        + s.writeFieldsOf(m, mo.getName(), "int").size() == 1), "mo.isRoundVideo"));
        s.putMethod("mo.isSecretMedia", s.unique(s.methods(mo, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$Message", "ttl")
                && !s.invokes(m, Math.class.getName(), "max", "(int,int)int")
                && s.invokesMethod(m, moVidSt)), "mo.isSecretMedia"));
        if (pvUpd != null) {
            s.putField("mo.caption", s.unique(s.readFieldsOf(pvUpd, mo.getName(), CharSequence.class.getName()), "mo.caption"));
        }

        // MediaController + PipRoundVideoView
        MethodData prvvShow = prvv == null ? null : s.putMethod("prvv.show", s.unique(s.methods(prvv, m -> !s.isStatic(m)
                && la != null && m.getParamTypeNames().equals(Arrays.asList(la.getName(), Runnable.class.getName()))), "prvv.show"));
        if (prvv != null) {
            s.putMethod("prvv.close", s.unique(s.methods(prvv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && s.invokes(m, "android.view.ViewManager", "removeView", "(android.view.View)void")), "prvv.close"));
        }
        s.putMethod("mc.getInstance", s.unique(s.methods(mc, m -> s.isStatic(m)
                && m.getParamCount() == 0 && mc.getName().equals(m.getReturnTypeName())), "mc.getInstance"));
        MethodData mcClean4 = s.putMethod("mc.cleanupPlayer4", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Arrays.asList("boolean", "boolean", "boolean", "boolean"))
                && s.invokesMethod(m, vpPos)), "mc.cleanupPlayer4"));
        MethodData mcPlay = s.putMethod("mc.playMessage", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList(mo.getName()))
                && "boolean".equals(m.getReturnTypeName())
                && s.invokesMethod(m, moMusic)
                && (s.invokesMethod(m, moVidSt) || s.invokesMethod(m, moVid))), "mc.playMessage"));
        // getDocument and its fast variant can call the same static helper. Prefer
        // the getter used in normal playback; the video callback is only a fallback.
        s.putMethod("mo.getDocument", s.unique(documentGetterCandidates(documentGetters,
                m -> s.invokesMethod(mcPlay, m), m -> s.invokesMethod(mcUpdateVideoState, m)), "mo.getDocument"));
        MethodData mcPause = s.putMethod("mc.pauseMessage", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Arrays.asList(mo.getName(), "boolean"))
                && "boolean".equals(m.getReturnTypeName()) && s.invokesMethod(m, vpPause)), "mc.pauseMessage"));
        FieldData mcPlayingFld = s.putField("mc.playingMessage",
                s.unique(s.readFieldsOf(mcPause, mc.getName(), mo.getName()), "mc.playingMessage"));
        s.putMethod("mc.getPlayingMessageObject", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && mo.getName().equals(m.getReturnTypeName())
                && s.readFields(m).size() == 1 && s.readsField(m, mcPlayingFld)), "mc.getPlayingMessageObject"));
        MethodData mcPausedCheck = s.putMethod("mc.isMessagePaused", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && s.invokedMethods(m).isEmpty() && s.readFields(m).size() == 2
                && s.allReadFieldsHaveType(m, "boolean")), "mc.isMessagePaused"));
        MethodData mcClear = s.putMethod("mc.clearPlaylist", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.invokes(m, ArrayList.class.getName(), "clear", "()void")
                && s.invokes(m, HashMap.class.getName(), "clear", "()void")
                && !s.invokesClass(m, mc.getName())), "mc.clearPlaylist"));
        MethodData mcSort = s.putMethod("mc.sortPlaylist", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.invokes(m, Collections.class.getName(), "sort", null)), "mc.sortPlaylist"));
        MethodData mcShuffle = s.putMethod("mc.buildShuffledPlayList", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.invokes(m, ArrayList.class.getName(), "remove", "(int)java.lang.Object")
                && s.invokes(m, "java.util.Random", "nextInt", "(int)int")), "mc.buildShuffledPlayList"));
        MethodData mcNext = s.putMethod("mc.playNextMessage", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "void".equals(m.getReturnTypeName()) && s.invokesMethod(m, mcPlay)
                && sc != null && s.readsClass(m, sc.getName())), "mc.playNextMessage"));
        if (mcNext != null) {
            s.putMethod("mc.playNextMessageWithoutOrder", mcNext);
        }
        MethodData mcSeek = s.putMethod("mc.seekToProgress", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Arrays.asList(mo.getName(), "float"))
                && ("void".equals(m.getReturnTypeName()) || "boolean".equals(m.getReturnTypeName()))
                && s.invokesMethod(m, vpSeek)), "mc.seekToProgress"));
        s.putMethod("mc.playPreviousMessage", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.invokesMethod(m, mcPlay) && s.invokesMethod(m, mcSeek)), "mc.playPreviousMessage"));
        MethodData mcSetTv = s.putMethod("mc.setTextureView", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 4
                && TextureView.class.getName().equals(m.getParamTypeNames().get(0))
                && FrameLayout.class.getName().equals(m.getParamTypeNames().get(2))
                && "boolean".equals(m.getParamTypeNames().get(3))), "mc.setTextureView"));
        // Recent hosts create the round window in a controller helper shared by
        // playMessage and setTextureView. R8 can inline closeRoundPip into its callers.
        MethodData showPip = prvv == null && mcSetTv != null ? s.putMethod("mc.showRoundPip",
                s.unique(s.methods(mc, m -> !s.isStatic(m) && "void".equals(m.getReturnTypeName())
                        && m.getParamTypeNames().equals(Collections.singletonList(Bitmap.class.getName()))
                        && s.invokesMethod(mcSetTv, m)
                        && s.invokesDescriptorOnClass(m, vp.getName(), "(android.view.TextureView)void")),
                        "mc.showRoundPip")) : null;
        MethodData show = showPip != null ? showPip : prvvShow;
        MethodData mcSetCvv = show == null ? null : s.putMethod("mc.setCurrentVideoVisible", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "void".equals(m.getReturnTypeName())
                && s.invokesMethod(m, show)), "mc.setCurrentVideoVisible"));
        if (showPip != null && mcSetCvv != null) {
            FieldData pip = s.unique(s.fields(mc, f -> !s.isStatic(f)
                    && s.writesField(showPip, f) && s.readsField(showPip, f)
                    && s.readsField(mcSetCvv, f)
                    && s.invokes(showPip, f.getTypeName(), "<init>", "()void")), "mc.roundPip");
            if (pip != null) {
                s.putField("mc.pipRoundVideoView", pip);
                s.putClass(NagramDexProfile.KEY_PRVV, s.getClass(pip.getTypeName()));
                // R8 may inline closeRoundPip or retain the controller helper.
                MethodData closer = mcSetCvv;
                if (!s.writesField(mcSetCvv, pip)) {
                    closer = s.unique(s.methods(mc, m -> !s.isStatic(m) && m.getParamCount() == 0
                            && "void".equals(m.getReturnTypeName()) && s.invokesMethod(mcSetCvv, m)
                            && s.readsField(m, pip) && s.writesField(m, pip)), "mc.closeRoundPip");
                }
                if (closer != null) {
                    s.putMethod("prvv.close", s.unique(s.invokedMethods(closer, pip.getTypeName(), 0, "void"),
                            "prvv.close"));
                }
            }
        }
        List<MethodData> progressHits = s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList(mo.getName()))
                && "long".equals(m.getReturnTypeName()) && s.invokesMethod(m, vpPos));
        if (progressHits.size() > 1) {
            progressHits.removeIf(m -> s.invokes(m, System.class.getName(), "nanoTime", "()long"));
        }
        s.putMethod("mc.getProgressMs", s.unique(progressHits, "mc.getProgressMs"));
        s.putMethod("mc.isSamePlayingMessage", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList(mo.getName()))
                && "boolean".equals(m.getReturnTypeName())
                && !s.invokesClass(m, mc.getName()) && s.readsField(m, mcPlayingFld)), "mc.isSamePlayingMessage"));
        s.putMethod("mc.getPlaybackSpeed", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                && "float".equals(m.getReturnTypeName())), "mc.getPlaybackSpeed"));
        MethodData mcSetSpd = s.putMethod("mc.setPlaybackSpeed", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && ((m.getParamTypeNames().equals(Arrays.asList("float", "boolean"))
                || m.getParamTypeNames().equals(Arrays.asList("boolean", "float"))))), "mc.setPlaybackSpeed"));
        MethodData mcUpdVol = s.putMethod("mc.updateVolume", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                && s.readFields(m).size() == 4 && s.invokesMethod(m, vpSetVol)), "mc.updateVolume"));
        s.putMethod("mc.startProgressTimer", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && "void".equals(m.getReturnTypeName())
                && (m.getParamCount() == 0 || m.getParamTypeNames().equals(Collections.singletonList(mo.getName())))
                && s.invokes(m, "java.util.Timer", "schedule", "(java.util.TimerTask,long,long)void")), "mc.startProgressTimer"));
        s.putMethod("mc.canStartMusicPlayerService", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                && mcPlay != null && s.invokesMethod(mcPlay, m) && s.readsClass(m, mo.getName())), "mc.canStartMusicPlayerService"));

        if (la != null) {
            s.putField("mc.baseActivity", s.unique(s.fields(mc, f -> la.getName().equals(f.getTypeName())), "mc.baseActivity"));
        }
        if (prvv != null) {
            s.putField("mc.pipRoundVideoView", s.unique(s.fields(mc, f -> prvv.getName().equals(f.getTypeName())), "mc.pipRoundVideoView"));
        }
        s.putField("mc.currentTextureView", s.unique(s.fields(mc, f -> TextureView.class.getName().equals(f.getTypeName())), "mc.currentTextureView"));
        s.putField("mc.currentTextureViewContainer", s.unique(s.fields(mc, f -> FrameLayout.class.getName().equals(f.getTypeName())), "mc.currentTextureViewContainer"));
        if (mcClear != null) {
            s.putField("mc.playlistMap", s.unique(s.readFieldsOf(mcClear, mc.getName(), HashMap.class.getName()), "mc.playlistMap"));
        }
        if (mcSort != null) {
            FieldData playlistFld = s.putField("mc.playlist", s.unique(s.readFieldsOf(mcSort, mc.getName(), ArrayList.class.getName()), "mc.playlist"));
            if (playlistFld != null && mcShuffle != null) {
                List<FieldData> shufCandidates = new ArrayList<>();
                for (FieldData f : s.readFieldsOf(mcShuffle, mc.getName(), ArrayList.class.getName())) {
                    if (!f.getName().equals(playlistFld.getName())) shufCandidates.add(f);
                }
                s.putField("mc.shuffledPlaylist", s.unique(shufCandidates, "mc.shuffledPlaylist"));
            }
        }
        if (mcShuffle != null) {
            s.putField("mc.currentPlaylistNum", s.unique(s.writeFieldsOf(mcShuffle, mc.getName(), "int"), "mc.currentPlaylistNum"));
        }
        FieldData mcIsPaused = s.putField("mc.isPaused", s.unique(s.writeFieldsOf(mcPause, mc.getName(), "boolean"), "mc.isPaused"));
        if (mcPausedCheck != null && mcIsPaused != null) {
            List<FieldData> dl = new ArrayList<>();
            for (FieldData f : s.readFieldsOf(mcPausedCheck, mc.getName(), "boolean")) {
                if (!f.getName().equals(mcIsPaused.getName())) dl.add(f);
            }
            s.putField("mc.downloading", s.unique(dl, "mc.downloading"));
        }
        if (mcSetCvv != null && showPip == null) {
            s.putField("mc.pipSwitchingState", s.unique(s.writeFieldsOf(mcSetCvv, mc.getName(), "int"), "mc.pipSwitchingState"));
        }
        List<FieldData> mcVideoPlayers = s.readFieldsOf(mcUpdateVideoState, mc.getName(), vp.getName());
        if (mcVideoPlayers.size() != 1) {
            mcVideoPlayers = s.readFieldsOf(mcSetCvv, mc.getName(), vp.getName());
        }
        FieldData mcVpFld = s.putField("mc.videoPlayer", s.unique(mcVideoPlayers, "mc.videoPlayer"));
        s.putMethod("mc.injectVideoPlayer", s.unique(s.methods(mc, m -> !s.isStatic(m)
                && "void".equals(m.getReturnTypeName())
                && m.getParamTypeNames().equals(Arrays.asList(vp.getName(), mo.getName()))
                && s.writesField(m, mcVpFld)), "mc.injectVideoPlayer"));
        if (mcUpdVol != null && mcVpFld != null) {
            List<FieldData> ap = new ArrayList<>();
            for (FieldData f : s.readFieldsOf(mcUpdVol, mc.getName(), vp.getName())) {
                if (!f.getName().equals(mcVpFld.getName())) ap.add(f);
            }
            s.putField("mc.audioPlayer", s.unique(ap, "mc.audioPlayer"));
        }
        if (mcSetTv != null) {
            s.putField("mc.currentAspectRatioFrameLayout", s.unique(s.fields(mc, f -> f.getTypeName().equals(mcSetTv.getParamTypeNames().get(1))), "mc.currentAspectRatioFrameLayout"));
        }
        if (mcUpdateVideoState != null) {
            List<FieldData> wrBools = s.writeFieldsOf(mcUpdateVideoState, mc.getName(), "boolean");
            for (FieldData bf2 : wrBools) {
                if (s.readsField(mcUpdateVideoState, bf2)) s.putField("mc.playerWasReady", bf2);
                else if (mcSetTv != null && s.writesField(mcSetTv, bf2)) s.putField("mc.currentAspectRatioReady", bf2);
            }
        }
        ClassData accountNotifications = s.getClass(NagramDexProfile.KEY_NC);
        s.putField("mo.currentAccount", selectAccountField(
                s.accountReads(mcPause, mo, accountNotifications),
                s.accountReads(mcSeek, mo, accountNotifications),
                s.accountReads(mcUpdateVideoState, mo, s.getClass(NagramDexProfile.KEY_FL))));
        if (mcClean4 != null) {
            List<FieldData> goingList = new ArrayList<>();
            for (FieldData f : s.readFieldsOf(mcClean4, mc.getName(), mo.getName())) {
                if (mcPlayingFld == null || !f.getName().equals(mcPlayingFld.getName())) goingList.add(f);
            }
            s.putField("mc.goingToShowMessage", s.unique(goingList, "mc.goingToShowMessage"));
        }
        if (mcvdOnState != null) {
            s.putField("mc.playerNum", s.unique(s.readFieldsOf(mcvdOnState, mc.getName(), "int"), "mc.playerNum"));
        }
        return true;
    }

    private static void resolveViewerPlaybackFields(ResolverState s, ClassData viewer, String playerType,
                                                   MethodData release, MethodData updateState, MethodData drawProgress) {
        String viewerType = viewer.getName();
        List<FieldData> stateFlags = s.writeFieldsOf(updateState, viewerType, "boolean");
        if (drawProgress != null) {
            List<FieldData> pauseFlags = s.readFieldsOf(drawProgress, viewerType, "boolean");
            pauseFlags.retainAll(stateFlags);
            s.putField("pv.manuallyPaused", s.unique(pauseFlags, "pv.manuallyPaused"));
        }

        FieldData activePlayer = s.putField("pv.videoPlayer",
                s.unique(s.writeFieldsOf(release, viewerType, playerType), "pv.videoPlayer"));
        if (activePlayer == null) {
            return;
        }
        FieldData pendingPlayer = s.putField("pv.injectingVideoPlayer", s.unique(s.fields(viewer,
                field -> playerType.equals(field.getTypeName()) && !activePlayer.getName().equals(field.getName())),
                "pv.injectingVideoPlayer"));
        if (pendingPlayer == null) {
            return;
        }
        MethodData prepare = s.unique(s.methods(viewer, method -> !s.isStatic(method)
                && s.readsField(method, activePlayer) && s.writesField(method, activePlayer)
                && s.readsField(method, pendingPlayer) && s.writesField(method, pendingPlayer)
                && s.invokesMethod(method, release)
                && ("preparePlayer".equals(method.getName()) || s.invokesMethod(method, updateState))),
                "pv.preparePlayer");
        if (prepare == null) {
            return;
        }
        // Preparing and releasing a player both change these flags. Only isPlaying changes during playback.
        List<FieldData> transferFlags = s.writeFieldsOf(prepare, viewerType, "boolean");
        transferFlags.retainAll(s.writeFieldsOf(release, viewerType, "boolean"));
        if (updateState != null) {
            List<FieldData> playingFlags = new ArrayList<>(transferFlags);
            playingFlags.retainAll(stateFlags);
            s.putField("pv.isPlaying", s.unique(playingFlags, "pv.isPlaying"));
            transferFlags.removeAll(stateFlags);
        }
        s.putField("pv.playerInjected", s.unique(transferFlags, "pv.playerInjected"));

        // The delegate installed by preparePlayer marks the texture ready on its first frame.
        String delegateType = s.getClass(NagramDexProfile.KEY_VPD).getName();
        Set<FieldData> textureFlags = new HashSet<>();
        for (MethodData call : s.invokedMethods(prepare)) {
            if (!call.isConstructor()) {
                continue;
            }
            ClassData owner = s.getClass(call.getDeclaredClassName());
            if (owner == null || owner.getInterfaces().stream().noneMatch(type -> delegateType.equals(type.getName()))) {
                continue;
            }
            for (MethodData frame : s.methods(owner, method ->
                    "onRenderedFirstFrame".equals(method.getName()) && method.getParamCount() == 0)) {
                List<FieldData> flags = s.writeFieldsOf(frame, viewerType, "boolean");
                flags.retainAll(s.readFieldsOf(frame, viewerType, "boolean"));
                textureFlags.addAll(flags);
            }
        }
        s.putField("pv.textureUploaded", s.unique(new ArrayList<>(textureFlags), "pv.textureUploaded"));
    }

    private static void resolvePlaybackSpeedMembers(ResolverState s, ClassData viewer, ClassData player,
                                                   ClassData exo, MethodData firstFrame) {
        MethodData setSpeed = s.getMethodByKey(player, "vp.setPlaybackSpeed");
        s.putMethod("pv.chooseSpeed", s.unique(s.methods(viewer, method -> !s.isStatic(method)
                && "void".equals(method.getReturnTypeName())
                && (method.getParamTypeNames().equals(Arrays.asList("float", "boolean", "boolean"))
                || method.getParamTypeNames().equals(Arrays.asList("boolean", "boolean", "float")))
                && s.usingStrings(method).contains("playback_speed") && s.invokesMethod(method, setSpeed)),
                "pv.chooseSpeed"));
        if (firstFrame == null || setSpeed == null) {
            return;
        }
        // The viewer's first-frame callback reads speed for CastSync, after R8 inlines the player getter.
        List<MethodData> getters = new ArrayList<>();
        for (MethodData call : s.invokedMethods(firstFrame)) {
            String parametersType = call.getReturnTypeName();
            if (exo.getName().equals(call.getDeclaredClassName()) && call.getParamCount() == 0
                    && s.invokesParamReturn(setSpeed, exo.getName(), "(" + parametersType + ")void")
                    && s.readFieldsOf(firstFrame, parametersType, "float").size() == 1) {
                getters.add(call);
            }
        }
        MethodData getter = s.putMethod("exo.getPlaybackParameters", s.unique(getters, "exo.getPlaybackParameters"));
        if (getter != null) {
            s.putField("vp.speed", s.readFieldsOf(firstFrame, getter.getReturnTypeName(), "float").get(0));
        }
    }

    private static MethodData resolveVideoStateUpdate(ResolverState s, ClassData media, ClassData message,
                                                      MethodData delegateCallback) {
        List<String> instanceParams = Arrays.asList(message.getName(), "int[]", "boolean", "boolean", "int");
        List<String> staticParams = new ArrayList<>();
        staticParams.add(media.getName());
        staticParams.addAll(instanceParams);
        List<MethodData> candidates = s.methods(media, method -> "void".equals(method.getReturnTypeName())
                && method.getParamTypeNames().equals(s.isStatic(method) ? staticParams : instanceParams));
        if (delegateCallback != null && candidates.size() > 1) {
            candidates.removeIf(method -> !s.invokesMethod(delegateCallback, method));
        }
        return s.putMethod("mc.updateVideoState", s.unique(candidates, "mc.updateVideoState"));
    }

    private static void resolveAudioServiceAndMediaMembers(ResolverState s) {
        ClassData mc = s.getClass(NagramDexProfile.KEY_MC);
        ClassData mo = s.getClass(NagramDexProfile.KEY_MO);
        ClassData sc = s.getClass(NagramDexProfile.KEY_SC);
        ClassData mps = s.getClass(NagramDexProfile.KEY_MPS);
        ClassData tms = s.getClass(NagramDexProfile.KEY_TMS);
        ClassData scb = s.getClass(NagramDexProfile.KEY_SCB);
        ClassData mscb = s.getClass(NagramDexProfile.KEY_MSCB);
        ClassData msc = s.getClass(NagramDexProfile.KEY_MSC);
        ClassData msImpl = s.getClass(NagramDexProfile.KEY_MS_IMPL);
        ClassData mmcBld = s.getClass(NagramDexProfile.KEY_MMC_BLD);
        ClassData pmc = s.getClass(NagramDexProfile.KEY_PMC);
        MethodData mcPlay = s.getMethodByKey(mc, "mc.playMessage");
        MethodData mcPause = s.getMethodByKey(mc, "mc.pauseMessage");
        MethodData mcNext = s.getMethodByKey(mc, "mc.playNextMessage");
        MethodData mcPrev = s.getMethodByKey(mc, "mc.playPreviousMessage");
        MethodData mcClean4 = s.getMethodByKey(mc, "mc.cleanupPlayer4");
        FieldData mcPlayingFld = s.getFieldByKey(mc, "mc.playingMessage");

        if (sc != null) {
            MethodData repSetter = s.unique(s.methods(sc, m -> m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && s.usingStrings(m).contains("repeatMode")), "sc.setRepeatMode");
            if (repSetter != null) {
                s.putField("sc.repeatMode", s.unique(s.writeFieldsOf(repSetter, sc.getName(), "int"), "sc.repeatMode"));
            }
            s.putMethod("sc.animationsEnabled", s.unique(s.methods(sc, m -> s.isStatic(m)
                    && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                    && s.usingStrings(m).contains("view_animations")), "sc.animationsEnabled"));
            if (mcClean4 != null) {
                for (MethodData z : s.methods(mc, m -> !s.isStatic(m)
                        && m.getParamCount() == 0 && "boolean".equals(m.getReturnTypeName())
                        && s.invokesMethod(mcClean4, m))) {
                    List<FieldData> scBools = s.readFieldsOf(z, sc.getName(), "boolean");
                    if (scBools.size() == 1) {
                        s.putField("sc.shuffleMusic", scBools.get(0));
                        break;
                    }
                }
            }
        }

        if (mps != null && mo != null) {
            s.putMethod("mps.createNotification", s.unique(s.methods(mps, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList(mo.getName(), "boolean"))
                    && "void".equals(m.getReturnTypeName())), "mps.createNotification"));
            s.putMethod("mps.updatePlaybackState", s.unique(s.methods(mps, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("long"))
                    && "void".equals(m.getReturnTypeName())), "mps.updatePlaybackState"));
            if (msc != null) {
                s.putField("mps.mediaSession", s.unique(s.fields(mps, f -> msc.getName().equals(f.getTypeName())), "mps.mediaSession"));
            }
        }

        if (tms != null && mcPlayingFld != null) {
            s.putMethod("tms.getAvailableActions", s.unique(s.methods(tms, m -> s.isStatic(m)
                    && m.getParamCount() == 0 && "long".equals(m.getReturnTypeName())
                    && s.readsField(m, mcPlayingFld)), "tms.getAvailableActions"));
            s.putMethod("tms.publishPlaybackState", s.unique(s.methods(tms, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("android.support.v4.media.session.PlaybackStateCompat"))), "tms.publishPlaybackState"));
            if (msc != null) {
                s.putField("tms.mediaSession", s.unique(s.fields(tms, f -> msc.getName().equals(f.getTypeName())), "tms.mediaSession"));
            }
        }

        if (msc != null && msImpl != null) {
            s.putField("msc.impl", s.unique(s.fields(msc, f -> Object.class.getName().equals(f.getTypeName())
                    && s.anyMethodCastsTo(msc, f, msImpl.getName())), "msc.impl"));
            s.putField("msImpl.platformSession", s.unique(s.fields(msImpl, f -> "android.media.session.MediaSession".equals(f.getTypeName())), "msImpl.platformSession"));
            s.putMethod("msc.setMetadata", s.unique(s.methods(msc, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("android.support.v4.media.MediaMetadataCompat"))), "msc.setMetadata"));
        }
        if (mmcBld != null) {
            s.putField("mmcBuilder.bundle", s.unique(s.fields(mmcBld, f -> "android.os.Bundle".equals(f.getTypeName())), "mmcBuilder.bundle"));
            s.putMethod("mmcBuilder.putString", s.unique(s.methods(mmcBld, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("java.lang.String", "java.lang.String"))
                    && "void".equals(m.getReturnTypeName())
                    && (s.invokes(m, "android.os.BaseBundle", "putString", null)
                        || s.invokes(m, "android.os.Bundle", "putCharSequence", "(java.lang.String,java.lang.CharSequence)void"))),
                    "mmcBuilder.putString"));
        }

        if (scb != null) {
            s.putMethod("scb.onSkipToNext", s.unique(s.methods(scb, m -> !s.isStatic(m) && m.getParamCount() == 0 && s.invokesMethod(m, mcNext)), "scb.onSkipToNext"));
            s.putMethod("scb.onSkipToPrevious", s.unique(s.methods(scb, m -> !s.isStatic(m) && m.getParamCount() == 0 && s.invokesMethod(m, mcPrev)), "scb.onSkipToPrevious"));
            s.putMethod("scb.onCustomAction", s.unique(s.methods(scb, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("java.lang.String"))
                    && s.usingStrings(m).contains("org.telegram.android.musicplayer.repeat")), "scb.onCustomAction"));
        }
        if (mscb != null) {
            s.putMethod("mscb.onSkipToNext", s.unique(s.methods(mscb, m -> !s.isStatic(m) && m.getParamCount() == 0 && s.invokesMethod(m, mcNext)), "mscb.onSkipToNext"));
            s.putMethod("mscb.onSkipToPrevious", s.unique(s.methods(mscb, m -> !s.isStatic(m) && m.getParamCount() == 0 && s.invokesMethod(m, mcPrev)), "mscb.onSkipToPrevious"));
            s.putMethod("mscb.onPlay", s.unique(s.methods(mscb, m -> !s.isStatic(m) && m.getParamCount() == 0 && s.invokesMethod(m, mcPlay)), "mscb.onPlay"));
            s.putMethod("mscb.onPause", s.unique(s.methods(mscb, m -> !s.isStatic(m) && m.getParamCount() == 0 && s.invokesMethod(m, mcPause)), "mscb.onPause"));
            s.putMethod("mscb.onCustomAction", s.unique(s.methods(mscb, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("java.lang.String"))
                    && s.usingStrings(m).contains("org.telegram.android.musicplayer.repeat")), "mscb.onCustomAction"));
        }
        if (scb != null && mscb != null && sc != null) {
            for (MethodData m : s.methods(mscb, mm -> !s.isStatic(mm)
                    && mm.getParamTypeNames().equals(Collections.singletonList("int")))) {
                if (s.readsClass(m, sc.getName())) {
                    if (s.invokes(m, mc.getName(), null, "(int)void")) s.putMethod("mscb.onSetShuffleMode", m);
                    else s.putMethod("mscb.onSetRepeatMode", m);
                }
            }
            for (MethodData m : s.methods(scb, mm -> !s.isStatic(mm)
                    && mm.getParamTypeNames().equals(Collections.singletonList("int")))) {
                if (s.invokes(m, mc.getName(), null, "(int)void")) s.putMethod("scb.onSetShuffleMode", m);
                else if (s.readsClass(m, sc.getName())) s.putMethod("scb.onSetRepeatMode", m);
            }
        }
        if (pmc != null) {
            for (String n : new String[]{"onSkipToNext", "onSkipToPrevious", "onCustomAction"}) {
                MethodData pm = s.unique(s.methods(pmc, m -> n.equals(m.getName())), "pmc." + n);
                if (pm != null) s.putMethod("pmc." + n, pm);
            }
        }
        if (mcClean4 != null && mcPlay != null && mcPause != null) {
            MethodData mcC0 = null;
            for (MethodData z : s.methods(mc, m -> !s.isStatic(m) && m.getParamCount() == 0
                    && "boolean".equals(m.getReturnTypeName()) && s.invokesMethod(mcClean4, m))) {
                if (s.invokesMethod(z, mcPlay) && s.invokesMethod(z, mcPause)) {
                    mcC0 = z;
                    break;
                }
            }
            if (mcC0 != null) {
                s.putField("mc.forceLoopCurrentPlaylist", s.unique(s.writeFieldsOf(mcC0, mc.getName(), "boolean"), "mc.forceLoopCurrentPlaylist"));
            }
        }
    }

    /**
     * R8 can remove every constructor from the empty provider while keeping a list opener that
     * accepts its interface. Read the empty implementation's return values for that interface.
     */
    private static void resolvePhotoProviderDefaults(ResolverState s, ClassData base, ClassData provider) {
        if (provider == null || !Modifier.isInterface(provider.getModifiers()) || base.equals(provider)) {
            return;
        }
        Map<String, MethodData> defaults = new HashMap<>();
        for (MethodData method : provider.getMethods()) {
            if (s.isStatic(method)) {
                continue;
            }
            MethodData implementation = s.unique(s.methods(base, m -> m.getName().equals(method.getName())
                    && m.getReturnTypeName().equals(method.getReturnTypeName())
                    && m.getParamTypeNames().equals(method.getParamTypeNames())), "PhotoViewer provider " + method.getName());
            if (implementation == null) {
                return;
            }
            List<String> ops = implementation.getOpNames();
            String prefix = null;
            if ("boolean".equals(method.getReturnTypeName())) {
                if (ops.equals(Arrays.asList("const/4", "return")) && s.hasInt(implementation, 1)
                        || ops.equals(Arrays.asList("instance-of", "xor-int/lit8", "return"))
                        && s.hasInt(implementation, 1)) {
                    prefix = NagramDexProfile.PROVIDER_TRUE_PREFIX;
                } else if (!ops.equals(Arrays.asList("instance-of", "return"))
                        && !(ops.equals(Arrays.asList("const/4", "return")) && s.hasInt(implementation, 0))) {
                    return;
                }
            } else if ("int".equals(method.getReturnTypeName())) {
                if (!ops.equals(Arrays.asList("const/4", "return"))) {
                    return;
                }
                if (s.hasInt(implementation, -1)) {
                    prefix = NagramDexProfile.PROVIDER_MINUS_ONE_PREFIX;
                } else if (!s.hasInt(implementation, 0)) {
                    return;
                }
            }
            if (prefix != null) {
                defaults.put(prefix + defaults.size(), method);
            }
        }
        s.putClass(NagramDexProfile.KEY_PV_PROVIDER_INTERFACE, provider);
        for (Map.Entry<String, MethodData> entry : defaults.entrySet()) {
            s.putMethod(entry.getKey(), entry.getValue());
        }
    }

    private static void resolveUiWidgetMembers(ResolverState s) {
        ClassData fcv = s.getClass(NagramDexProfile.KEY_FCV);
        ClassData sid = s.getClass(NagramDexProfile.KEY_SID);
        ClassData atd = s.getClass(NagramDexProfile.KEY_ATD);
        ClassData ppd = s.getClass(NagramDexProfile.KEY_PPD);
        ClassData mo = s.getClass(NagramDexProfile.KEY_MO);
        ClassData apa = s.getClass(NagramDexProfile.KEY_APA);
        ClassData apc = s.getClass(NagramDexProfile.KEY_APC);
        ClassData bs = s.getClass(NagramDexProfile.KEY_BS);
        ClassData io = s.getClass(NagramDexProfile.KEY_IO);
        ClassData ab = s.getClass(NagramDexProfile.KEY_AB);
        ClassData abm = s.getClass(NagramDexProfile.KEY_ABM);
        ClassData abmi = s.getClass(NagramDexProfile.KEY_ABMI);
        ClassData abmsi = s.getClass(NagramDexProfile.KEY_ABMSI);
        ClassData abpw = s.getClass(NagramDexProfile.KEY_ABPW);
        ClassData biv = s.getClass(NagramDexProfile.KEY_BIV);
        ClassData imloc = s.getClass(NagramDexProfile.KEY_IMLOC);
        ClassData sbv = s.getClass(NagramDexProfile.KEY_SBV);
        ClassData sbvd = s.getClass(NagramDexProfile.KEY_SBVD);
        ClassData rliv = s.getClass(NagramDexProfile.KEY_RLIV);
        ClassData np = s.getClass(NagramDexProfile.KEY_NP);
        ClassData rp = s.getClass(NagramDexProfile.KEY_RP);
        ClassData rp2 = s.getClass(NagramDexProfile.KEY_RP2);
        ClassData ir = s.getClass(NagramDexProfile.KEY_IR);
        ClassData mc = s.getClass(NagramDexProfile.KEY_MC);
        ClassData fcvClick = s.getClass(NagramDexProfile.KEY_FCV_CLICK);

        MethodData mcPlay = s.getMethodByKey(mc, "mc.playMessage");
        MethodData mcSetSpd = s.getMethodByKey(mc, "mc.setPlaybackSpeed");

        // FragmentContextView + TextViewSwitcher + Speed + Click
        MethodData sidSetVal = sid == null ? null : s.putMethod("sid.setValue", s.unique(s.methods(sid, m -> !s.isStatic(m)
                && "void".equals(m.getReturnTypeName())
                && (m.getParamTypeNames().equals(Arrays.asList("float", "boolean"))
                    || m.getParamTypeNames().equals(Arrays.asList("boolean", "float")))), "sid.setValue"));
        if (fcv != null) {
            if (sid != null) {
                s.putField("fcv.speedDrawable", s.unique(s.fields(fcv, f -> sid.getName().equals(f.getTypeName())), "fcv.speedDrawable"));
            }
            if (ppd != null) {
                s.putField("fcv.playPauseDrawable", s.unique(s.fields(fcv, f -> ppd.getName().equals(f.getTypeName())), "fcv.playPauseDrawable"));
            }
            s.putField("fcv.lastMessage", s.unique(s.fields(fcv, f -> mo.getName().equals(f.getTypeName())), "fcv.lastMessage"));
            MethodData fcvCheck = s.putMethod("fcv.checkPlayer", s.unique(s.methods(fcv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && "void".equals(m.getReturnTypeName())
                    && s.usingStrings(m).contains(" - ")), "fcv.checkPlayer"));
            if (sidSetVal != null) {
                MethodData fcvUpdBtn = s.putMethod("fcv.updatePlaybackButton", s.unique(s.methods(fcv, m -> !s.isStatic(m)
                        && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                        && "void".equals(m.getReturnTypeName())
                        && s.invokesMethod(m, sidSetVal)), "fcv.updatePlaybackButton"));
                if (fcvUpdBtn != null) {
                    List<FieldData> pureReadBools = new ArrayList<>();
                    Set<FieldData> written = s.writeFields(fcvUpdBtn);
                    for (FieldData r : s.readFieldsOf(fcvUpdBtn, fcv.getName(), "boolean")) {
                        if (!written.contains(r)) pureReadBools.add(r);
                    }
                    s.putField("fcv.isMusic", s.unique(pureReadBools, "fcv.isMusic"));
                }
            }
            if (fcvCheck != null) {
                List<FieldData> tvsReads = new ArrayList<>();
                ClassData tvsChild = null;
                for (FieldData r : s.readFields(fcvCheck)) {
                    if (r.getDeclaredClassName().equals(fcv.getName()) && s.isAppType(r.getTypeName())) {
                        ClassData fc = s.getClass(r.getTypeName());
                        if (fc != null && fc.getSuperClass() != null
                                && s.isAppType(fc.getSuperClass().getName())
                                && !s.methods(fc.getSuperClass(), mm -> !s.isStatic(mm)
                                        && mm.getParamTypeNames().equals(Arrays.asList(CharSequence.class.getName(), "boolean"))).isEmpty()) {
                            tvsChild = fc;
                            tvsReads.add(r);
                        }
                    }
                }
                if (tvsChild != null) {
                    ClassData tvs = s.putClass(NagramDexProfile.KEY_TVS, tvsChild.getSuperClass());
                    s.putField("fcv.titleView", s.unique(tvsReads, "fcv.titleView"));
                    s.putMethod("tvs.setText", s.unique(s.methods(tvs, m -> !s.isStatic(m)
                            && m.getParamTypeNames().equals(Arrays.asList(CharSequence.class.getName(), "boolean"))), "tvs.setText"));
                    MethodData didRec = s.unique(s.methods(fcv, m -> "didReceivedNotification".equals(m.getName())), "fcv.didReceivedNotification");
                    if (didRec != null) {
                        s.putField("fcv.subtitleView", s.unique(s.readFieldsOf(didRec, fcv.getName(), tvsChild.getName()), "fcv.subtitleView"));
                    }
                }
                MethodData fcvUpdateStyle = s.unique(
                        s.methods(fcv, m -> !s.isStatic(m)
                                && m.getParamTypeNames().equals(Collections.singletonList("int"))
                                && "void".equals(m.getReturnTypeName())
                                && s.invokesMethod(fcvCheck, m)
                                && !s.writeFieldsOf(m, fcv.getName(), "int").isEmpty()), "fcv.updateStyle");
                if (fcvUpdateStyle != null) {
                    s.putField("fcv.currentStyle", s.unique(s.writeFieldsOf(fcvUpdateStyle, fcv.getName(), "int"), "fcv.currentStyle"));
                }
            }
            MethodData fcvOnAttach = s.unique(s.methods(fcv, m -> "onAttachedToWindow".equals(m.getName()) && m.getParamCount() == 0), "fcv.onAttach");
            if (fcvOnAttach != null) {
                List<FieldData> finalFlags = new ArrayList<>();
                for (FieldData field : s.readFieldsOf(fcvOnAttach, fcv.getName(), "boolean")) {
                    if (!Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers())) {
                        finalFlags.add(field);
                    }
                }
                s.putField("fcv.isLocation", s.unique(finalFlags, "fcv.isLocation"));
            }
        }
        if (fcvClick != null) {
            s.putField("fcvClick.contextView", s.unique(s.fields(fcvClick, f -> fcv.getName().equals(f.getTypeName())), "fcvClick.contextView"));
            s.putMethod("fcvClick.onClick", s.unique(s.methods(fcvClick, m -> "onClick".equals(m.getName()) && m.getParamCount() == 1), "fcvClick.onClick"));
        }
        if (mcSetSpd != null && fcv != null) {
            ClassData fcvSpeed = s.putClass(NagramDexProfile.KEY_FCV_SPEED, s.findUniqueClass("FCVSpeedHelper", FindClass.create()
                    .matcher(ClassMatcher.create().addFieldForType(NagramDexProfile.KEY_FCV)
                            .addMethod(MethodMatcher.create().addInvoke(
                                    MethodMatcher.create().declaredClass(mc.getName()).name(mcSetSpd.getName()))))));
            if (fcvSpeed != null) {
                s.putField("fcvSpeed.contextView", s.unique(s.fields(fcvSpeed, f -> fcv.getName().equals(f.getTypeName())), "fcvSpeed.contextView"));
                for (MethodData m : fcvSpeed.getMethods()) {
                    if (!s.isStatic(m) && m.getParamCount() == 1 && "void".equals(m.getReturnTypeName()) && s.invokesMethod(m, mcSetSpd)) {
                        s.putMethod("fcvSpeed.onItemClick", m);
                        break;
                    }
                }
            }
        }

        // AudioPlayerAlert + AudioPlayerCell
        if (apa != null && abmi != null) {
            s.putField("apa.lastInstance", s.unique(s.fields(apa, f -> apa.getName().equals(f.getTypeName())), "apa.lastInstance"));
            List<MethodData> findTagSubMethods = s.methods(abmi, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && "void".equals(m.getReturnTypeName())
                    && s.invokesNameContains(m, "findViewWithTag"));
            Set<String> tagMethodNames = new HashSet<>();
            for (MethodData tm : findTagSubMethods) tagMethodNames.add(tm.getName());

            List<FieldData> optionCandidates = s.fields(apa, f -> abmi.getName().equals(f.getTypeName())
                    && s.anyMethodReadsAndInvokes(apa, f, s.methodDescriptorMatch(abmi.getName(), "setIconColor"))
                    && s.anyMethodReadsAndInvokes(apa, f, s.methodDescriptorMatch(abmi.getName(), "setAdditionalYOffset"))
                    && (tagMethodNames.isEmpty() || s.anyMethodReadsAndInvokes(apa, f,
                            inv -> abmi.getName().equals(inv.getDeclaredClassName()) && tagMethodNames.contains(inv.getName()))));
            s.putField("apa.optionsButton", s.unique(optionCandidates, "apa.optionsButton"));

            if (imloc != null) {
                s.putMethod("apa.getArtworkLocation", s.unique(s.methods(apa, m -> s.isStatic(m)
                        && m.getParamTypeNames().equals(Collections.singletonList(mo.getName()))
                        && imloc.getName().equals(m.getReturnTypeName())), "apa.getArtworkLocation"));
            }
            s.putMethod("apa.updateTitle", s.unique(s.methods(apa, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && s.usingStrings(m).contains("-:--")), "apa.updateTitle"));
            MethodData moDur = s.getMethodByKey(mo, "mo.getDuration");
            MethodData apaUpdProg = moDur == null ? null : s.putMethod("apa.updateProgress2", s.unique(s.methods(apa, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList(mo.getName(), "boolean"))
                    && s.invokesMethod(m, moDur)), "apa.updateProgress2"));
            if (apaUpdProg != null) {
                s.putField("mo.audioProgress", s.unique(s.readFieldsOf(apaUpdProg, mo.getName(), "float"), "mo.audioProgress"));
                s.putField("mo.audioProgressSec", s.unique(s.writeFieldsOf(apaUpdProg, mo.getName(), "int"), "mo.audioProgressSec"));
                if (mcPlay != null) {
                    List<FieldData> msCandidates = new ArrayList<>();
                    for (FieldData f : s.readFieldsOf(mcPlay, mo.getName(), "int")) {
                        if (f.getName().equals(s.fieldNameOf("mo.currentAccount"))
                                || f.getName().equals(s.fieldNameOf("mo.audioProgressSec"))) {
                            continue;
                        }
                        if (s.writesField(mcPlay, f)) msCandidates.add(f);
                    }
                    s.putField("mo.audioProgressMs", s.unique(msCandidates, "mo.audioProgressMs"));
                }
            }
        }

        if (apc != null) {
            s.putMethod("apc.didPressedButton", s.unique(s.methods(apc, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                    && s.invokesMethod(m, mcPlay)), "apc.didPressedButton"));
            s.putMethod("apc.updateButtonState", s.unique(s.methods(apc, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("boolean", "boolean"))
                    && "void".equals(m.getReturnTypeName())), "apc.updateButtonState"));
            if (rp2 != null) {
                s.putField("apc.radialProgress", s.unique(s.fields(apc, f -> rp2.getName().equals(f.getTypeName())), "apc.radialProgress"));
            }
            s.putField("apc.currentMessage", s.unique(s.fields(apc, f -> mo.getName().equals(f.getTypeName())), "apc.currentMessage"));
        }
        if (rp2 != null && ir != null) {
            s.putField("rp2.overlayImageView", s.unique(s.fields(rp2, f -> ir.getName().equals(f.getTypeName())), "rp2.overlayImageView"));
        }
        if (ir != null) {
            for (MethodData m : s.methods(ir, mm -> !s.isStatic(mm)
                    && mm.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && "void".equals(mm.getReturnTypeName()) && s.writeFields(mm).size() == 1)) {
                FieldData written = s.writeFields(m).iterator().next();
                for (MethodData caller : s.methods(ir, gm -> !s.isStatic(gm)
                        && gm.getParamCount() == 0 && "boolean".equals(gm.getReturnTypeName())
                        && s.readsField(gm, written) && s.readFields(gm).size() == 2
                        && s.readFieldsOf(gm, ir.getName(), "boolean").size() == 2)) {
                    s.putMethod("ir.setCrossfadeWithOldImage", m);
                    break;
                }
            }
            s.putMethod("ir.setImageBitmap", s.unique(s.methods(ir, mm -> !s.isStatic(mm)
                    && mm.getParamTypeNames().equals(Collections.singletonList(Bitmap.class.getName()))
                    && "void".equals(mm.getReturnTypeName())
                    && s.invokes(mm, BitmapDrawable.class.getName(), "<init>", null)), "ir.setImageBitmap"));
        }

        // BottomSheet + NumberPicker
        if (bs != null) {
            s.putField("bs.customView", s.unique(s.fields(bs, f -> ViewGroup.class.getName().equals(f.getTypeName())
                    && s.anyMethodReadsOnlyAndAddsView(bs, f)), "bs.customView"));
            s.putMethod("bs.fixNavigationBar1", s.unique(s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && s.writeFields(m).size() == 6), "bs.fixNavigationBar1"));
            s.putMethod("bs.fixNavigationBar0", s.unique(s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                    && s.invokesDescriptorOnClass(m, bs.getName(), "(int)void")
                    && s.hasInt(m, 0)), "bs.fixNavigationBar0"));
            List<MethodData> backgrounds = s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && "void".equals(m.getReturnTypeName())
                    && s.invokes(m, Drawable.class.getName(), "setColorFilter", null));
            // The theme-key wrapper uses ColorFilter; only the raw-color setter takes a tint and mode.
            if (backgrounds.size() > 1) {
                backgrounds.removeIf(m -> !s.invokes(m, Drawable.class.getName(), "setColorFilter",
                        "(int,android.graphics.PorterDuff$Mode)void"));
            }
            s.putMethod("bs.setBackgroundColor", s.unique(backgrounds, "bs.setBackgroundColor"));
            s.putMethod("bs.setCanDismissWithSwipe", s.unique(s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && s.invokes(m, View.class.getName(), "setTranslationY", "(float)void")), "bs.setCanDismissWithSwipe"));
            s.putMethod("bs.setUseLightStatusBar", s.unique(s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && s.hasInt(m, 8192)), "bs.setUseLightStatusBar"));
            s.putMethod("bs.skipDismissAnimation", s.unique(s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                    && s.invokedMethods(m).isEmpty() && s.writeFields(m).size() == 1
                    && s.writeFieldsOf(m, bs.getName(), "boolean").size() == 1), "bs.skipDismissAnimation"));
            s.putMethod("bs.setApplyBottomPadding", s.unique(s.methods(bs, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && s.invokedMethods(m).isEmpty() && s.writeFields(m).size() == 2
                    && s.writeFieldsOf(m, bs.getName(), "boolean").size() == 2), "bs.setApplyBottomPadding"));
        }
        if (np != null) {
            MethodData npChange = s.unique(s.methods(np, m -> "setOnValueChangedListener".equals(m.getName()) && m.getParamCount() == 1), "np.setOnValueChangedListener");
            if (npChange != null) s.putMethod("np.setOnValueChangedListener", npChange);
            MethodData npFmt = s.unique(s.methods(np, m -> "setFormatter".equals(m.getName()) && m.getParamCount() == 1), "np.setFormatter");
            if (npFmt != null) s.putMethod("np.setFormatter", npFmt);
        }

        // ItemOptions + ActionBar*
        if (io != null && abmsi != null) {
            s.putMethod("io.show", s.unique(s.methods(io, m -> !s.isStatic(m) && m.getParamCount() == 0
                    && s.invokesNameContains(m, "showAtLocation")), "io.show"));
            s.putMethod("io.dismiss", s.unique(s.methods(io, m -> !s.isStatic(m) && m.getParamCount() == 0
                    && s.invokesNameContains(m, "removeOnScrollChangedListener")), "io.dismiss"));
            s.putMethod("io.addView", s.unique(s.methods(io, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList(abmsi.getName()))
                    && s.invokes(m, abmsi.getName(), "setSelectorColor", "(int)void")), "io.addView"));
            s.putField("io.scrimView", s.unique(s.fields(io, f -> Modifier.isFinal(f.getModifiers())
                    && View.class.getName().equals(f.getTypeName())), "io.scrimView"));
            if (rp != null) {
                s.putField("io.resourcesProvider", s.unique(s.fields(io, f -> rp.getName().equals(f.getTypeName())), "io.resourcesProvider"));
            }
            if (abpw != null) {
                s.putField("io.actionBarPopupWindow", s.unique(s.fields(io, f -> {
                    ClassData ft = s.getClass(f.getTypeName());
                    return ft != null && ft.getSuperClass() != null && abpw.getName().equals(ft.getSuperClass().getName());
                }), "io.actionBarPopupWindow"));
            }
        }

        if (ab != null && abm != null && abmi != null) {
            s.putMethod("ab.createMenu", s.unique(s.methods(ab, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && abm.getName().equals(m.getReturnTypeName())
                    && s.invokes(m, ViewGroup.class.getName(), "addView", null)), "ab.createMenu"));
            MethodData abmT = s.unique(s.methods(abm, m -> !s.isStatic(m) && m.getParamCount() == 0
                    && s.invokes(m, abmi.getName(), "setIconColor", "(int)void")), "abm.updateItemsColor");
            MethodData abmS = s.unique(s.methods(abm, m -> !s.isStatic(m) && m.getParamCount() == 0
                    && s.invokesNameContains(m, "setBackgroundDrawable")), "abm.updateItemsBgColor");
            if (abmT != null) {
                s.putMethod("ab.setItemsColor", s.unique(s.methods(ab, m -> !s.isStatic(m)
                        && m.getParamTypeNames().equals(Arrays.asList("int", "boolean"))
                        && s.invokesMethod(m, abmT)), "ab.setItemsColor"));
            }
            if (abmS != null) {
                s.putMethod("ab.setItemsBackgroundColor", s.unique(s.methods(ab, m -> !s.isStatic(m)
                        && m.getParamTypeNames().equals(Arrays.asList("int", "boolean"))
                        && s.invokesMethod(m, abmS)), "ab.setItemsBackgroundColor"));
            }
            s.putMethod("abm.addItem", s.unique(s.methods(abm, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "int"))
                    && abmi.getName().equals(m.getReturnTypeName())
                    && s.invokedMethods(m).size() == 2), "abm.addItem"));
        }

        if (abmi != null && abmsi != null) {
            List<MethodData> menuItems = s.methods(abmi, m -> !s.isStatic(m)
                    && (m.getParamTypeNames().equals(Arrays.asList("int", "int", CharSequence.class.getName()))
                    || m.getParamTypeNames().equals(Arrays.asList("int", "int", String.class.getName())))
                    && abmsi.getName().equals(m.getReturnTypeName()));
            // Some builds retain two wrappers with identical signatures but different flags.
            ClassData viewer = s.getClass(NagramDexProfile.KEY_PV);
            s.putMethod("abmi.addSubItem", s.unique(menuItemCandidates(menuItems, item ->
                    viewer != null && viewer.getMethods().stream().anyMatch(m -> s.invokesMethod(m, item))),
                    "abmi.addSubItem"));
            if (abpw != null) {
                s.putMethod("abmi.closeSubMenu", s.unique(s.methods(abmi, m -> !s.isStatic(m)
                        && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                        && s.invokes(m, abpw.getName(), "dismiss", "()void")), "abmi.closeSubMenu"));
                s.putMethod("abmi.toggleSubMenu", s.unique(s.methods(abmi, m -> !s.isStatic(m)
                        && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                        && s.invokesClass(m, abpw.getName())
                        && !s.invokes(m, abpw.getName(), "dismiss", "()void")
                        && s.invokedMethods(m).size() <= 3), "abmi.toggleSubMenu"));
            }
        }

        if (abmsi != null) {
            s.putMethod("abmsi.setColors", s.unique(s.methods(abmsi, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "int"))
                    && s.invokesNameContains(m, "setTextColor") && s.invokesNameContains(m, "setIconColor")), "abmsi.setColors"));
            s.putMethod("abmsi.setEnabledByColor4", s.unique(s.methods(abmsi, m -> !s.isStatic(m)
                    && (m.getParamTypeNames().equals(Arrays.asList("int", "int", "int", "boolean"))
                    || m.getParamTypeNames().equals(Arrays.asList("boolean", "int", "int", "int")))), "abmsi.setEnabledByColor4"));
            s.putMethod("abmsi.setTextAndIcon3", s.unique(s.methods(abmsi, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList(CharSequence.class.getName(), "int", Drawable.class.getName()))), "abmsi.setTextAndIcon3"));
        }

        if (ppd != null) {
            s.putMethod("ppd.setPause", s.unique(s.methods(ppd, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("boolean", "boolean"))), "ppd.setPause"));
        }
        if (sid != null) {
            s.putField("sid.animatedText", s.unique(s.fields(sid, f -> atd != null && atd.getName().equals(f.getTypeName())), "sid.animatedText"));
            s.putField("sid.paint", s.unique(s.fields(sid, f -> Paint.class.getName().equals(f.getTypeName())), "sid.paint"));
        }
        if (atd != null) {
            s.putMethod("atd.setTextColor", s.unique(s.methods(atd, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && s.invokes(m, Paint.class.getName(), "setColor", "(int)void")), "atd.setTextColor"));
        }
        if (rliv != null) {
            s.putMethod("rliv.setAnimation3", s.unique(s.methods(rliv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "int", "int"))), "rliv.setAnimation3"));
            s.putMethod("rliv.setLayerColor", s.unique(s.methods(rliv, m -> !s.isStatic(m)
                    && (m.getParamTypeNames().equals(Arrays.asList("int", "java.lang.String"))
                    || m.getParamTypeNames().equals(Arrays.asList("java.lang.String", "int")))), "rliv.setLayerColor"));
            s.putMethod("rliv.playAnimation", s.unique(s.methods(rliv, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                    && !"onAttachedToWindow".equals(m.getName())
                    && s.invokesNameContains(m, "start")), "rliv.playAnimation"));
        }

        if (sbv != null && sbvd != null) {
            List<MethodData> setters = s.methods(sbv, m -> "setProgress".equals(m.getName())
                    && m.getParamTypeNames().equals(Collections.singletonList("float")));
            MethodData wrapper = setters.size() == 1 ? setters.get(0) : null;
            s.putMethod("sbv.setProgress", s.unique(s.methods(sbv, m -> !s.isStatic(m)
                    && "void".equals(m.getReturnTypeName())
                    && ((m.getParamTypeNames().equals(Arrays.asList("float", "boolean"))
                            && s.invokes(m, View.class.getName(), "invalidate", "()void"))
                        || (m.getParamTypeNames().equals(Arrays.asList("boolean", "float"))
                            && s.invokesMethod(wrapper, m)))), "sbv.setProgress"));
            s.putMethod("sbvd.onSeekBarDrag", s.unique(s.methods(sbvd, m ->
                    m.getParamTypeNames().equals(Arrays.asList("float", "boolean"))
                    || m.getParamTypeNames().equals(Arrays.asList("boolean", "float"))), "sbvd.onSeekBarDrag"));
            s.putMethod("sbvd.onSeekBarPressed", s.unique(s.methods(sbvd, m ->
                    !s.isStatic(m) && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && "void".equals(m.getReturnTypeName())), "sbvd.onSeekBarPressed"));
        }

        if (biv != null && imloc != null) {
            s.putMethod("biv.setImageFull", s.unique(s.methods(biv, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList(
                            imloc.getName(), "java.lang.String", imloc.getName(), "java.lang.String",
                            Drawable.class.getName(), "java.lang.String", "int", Object.class.getName()))), "biv.setImageFull"));
            MethodData imlocCreate = s.unique(s.methods(imloc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("java.lang.String"))
                    && imloc.getName().equals(m.getReturnTypeName())), "imloc.getForPath");
            if (imlocCreate != null) {
                s.putField("imloc.path", s.unique(s.writeFieldsOf(imlocCreate, imloc.getName(), "java.lang.String"), "imloc.path"));
            }
            s.putMethod("imloc.getForDocument", s.unique(s.methods(imloc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLRPC$PhotoSize", "org.telegram.tgnet.TLRPC$Document"))
                    && imloc.getName().equals(m.getReturnTypeName())), "imloc.getForDocument"));
        }
    }

    // R8 may rename ApplicationLoader while keeping its manifest subclass.
    private static void resolveApplicationContext(ResolverState s, String applicationClass) {
        ClassData owner = s.getClass(NagramDexProfile.KEY_AL);
        if (owner == null && applicationClass != null) {
            owner = s.dex.getClassData(applicationClass);
        }
        while (owner != null && !owner.getName().startsWith("android.")) {
            List<FieldData> fields = s.fields(owner, f -> s.isStatic(f)
                    && Context.class.getName().equals(f.getTypeName()));
            if (!fields.isEmpty()) {
                FieldData context = s.unique(fields, "al.context");
                if (context != null) {
                    s.putClass(NagramDexProfile.KEY_AL, owner);
                    s.putField("al.context", context);
                }
                return;
            }
            owner = owner.getSuperClass();
        }
    }

    private static void resolveMessengerUtilMembers(ResolverState s, ClassLoader loader) {
        ClassData ca = s.getClass(NagramDexProfile.KEY_CA);
        ClassData fl = s.getClass(NagramDexProfile.KEY_FL);
        ClassData mdc = s.getClass(NagramDexProfile.KEY_MDC);
        ClassData sc = s.getClass(NagramDexProfile.KEY_SC);
        ClassData lc = s.getClass(NagramDexProfile.KEY_LC);
        ClassData au = s.getClass(NagramDexProfile.KEY_AU);
        ClassData mcCtrl = s.getClass(NagramDexProfile.KEY_MC_CTRL);
        ClassData uc = s.getClass(NagramDexProfile.KEY_UC);
        ClassData il = s.getClass(NagramDexProfile.KEY_IL);
        ClassData imloc = s.getClass(NagramDexProfile.KEY_IMLOC);
        ClassData dlgo = s.getClass(NagramDexProfile.KEY_DLGO);
        ClassData theme = s.getClass(NagramDexProfile.KEY_THEME);
        ClassData tc = s.getClass(NagramDexProfile.KEY_TC);
        ClassData dtp = s.getClass(NagramDexProfile.KEY_DTP);
        ClassData rp = s.getClass(NagramDexProfile.KEY_RP);
        ClassData nc = s.getClass(NagramDexProfile.KEY_NC);
        ClassData la = s.getClass(NagramDexProfile.KEY_LA);
        ClassData mc = s.getClass(NagramDexProfile.KEY_MC);
        ClassData mo = s.getClass(NagramDexProfile.KEY_MO);
        ClassData pv = s.getClass(NagramDexProfile.KEY_PV);

        MethodData mcPlay = s.getMethodByKey(mc, "mc.playMessage");
        MethodData mcPause = s.getMethodByKey(mc, "mc.pauseMessage");
        MethodData mcSeek = s.getMethodByKey(mc, "mc.seekToProgress");
        MethodData mcSetSpd = s.getMethodByKey(mc, "mc.setPlaybackSpeed");
        MethodData mcClean4 = s.getMethodByKey(mc, "mc.cleanupPlayer4");

        // Notification senders are Peer objects. The InputPeer overload has the same return type.
        String peerType = s.tlFieldType("org.telegram.tgnet.TLRPC$Message", "peer_id", "org.telegram.tgnet.TLRPC$Peer");
        s.putMethod("dlgo.getPeerDialogId", peerType == null ? null : s.unique(s.methods(dlgo, m -> s.isStatic(m)
                && "long".equals(m.getReturnTypeName())
                && m.getParamTypeNames().equals(Collections.singletonList(peerType))),
                "dlgo.getPeerDialogId"));

        if (fl != null) {
            s.putMethod("fl.getInstance", s.unique(s.methods(fl, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && fl.getName().equals(m.getReturnTypeName())), "fl.getInstance"));
            s.putMethod("fl.getDocumentFileName", s.unique(s.methods(fl, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Document"))
                    && "java.lang.String".equals(m.getReturnTypeName())
                    && s.readsNamedField(m, "org.telegram.tgnet.TLRPC$Document", "file_name_fixed")), "fl.getDocumentFileName"));
            s.putMethod("fl.getClosestPhotoSizeWithSize", s.unique(s.methods(fl, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", ArrayList.class.getName()))
                    && "org.telegram.tgnet.TLRPC$PhotoSize".equals(m.getReturnTypeName())), "fl.getClosestPhotoSizeWithSize"));
            s.putMethod("fl.loadFile4", s.unique(s.methods(fl, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLRPC$Document", Object.class.getName(), "int", "int"))), "fl.loadFile4"));
            if (imloc != null) {
                s.putMethod("fl.loadFile5", s.unique(s.methods(fl, m -> !s.isStatic(m)
                        && m.getParamTypeNames().equals(Arrays.asList(imloc.getName(), Object.class.getName(), "java.lang.String", "int", "int"))), "fl.loadFile5"));
            }
            s.putMethod("fl.setLoadingVideo", s.unique(s.methods(fl, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLRPC$Document", "boolean"))
                    && s.invokes(m, HashMap.class.getName(), "containsKey", null)), "fl.setLoadingVideo"));
            s.putMethod("fl.setLoadingVideoForPlayer", s.unique(s.methods(fl, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLRPC$Document", "boolean"))
                    && s.invokes(m, HashMap.class.getName(), "put", null)
                    && !s.invokes(m, HashMap.class.getName(), "containsKey", null)), "fl.setLoadingVideoForPlayer"));
            s.putMethod("fl.getPathToMessage", s.unique(s.methods(fl, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLRPC$Message", "boolean", "boolean"))
                    && File.class.getName().equals(m.getReturnTypeName())), "fl.getPathToMessage"));
            s.putMethod("fl.getPathToAttach", s.unique(s.methods(fl, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("org.telegram.tgnet.TLObject", "boolean"))
                    && File.class.getName().equals(m.getReturnTypeName())), "fl.getPathToAttach"));
            s.putMethod("fl.cancelLoadFile", s.unique(s.methods(fl, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("org.telegram.tgnet.TLRPC$Document"))
                    && s.invokedMethods(m).size() == 1
                    && !s.invokesDescriptor(m, "(org.telegram.tgnet.TLRPC$Document)void")), "fl.cancelLoadFile"));
        }

        if (ca != null) {
            // R8 inlines the two-argument cleanup wrapper in ChatActivity's texture update.
            if (mcClean4 != null) {
                s.putMethod("ca.updateTextureViewPosition", s.unique(s.methods(ca, m -> !s.isStatic(m)
                        && m.getParamTypeNames().equals(Arrays.asList("boolean", "boolean"))
                        && "void".equals(m.getReturnTypeName())
                        && s.invokesNameContains(m, "getChildCount") && s.invokesMethod(m, mcClean4)),
                        "ca.updateTextureViewPosition"));
            }
            s.putMethod("ca.updateVisibleRowsSelection", s.unique(s.methods(ca, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("boolean"))
                    && s.invokesNameContains(m, "setDrawSelectionBackground")), "ca.updateVisibleRowsSelection"));
            s.putMethod("ca.updateMessagesVisiblePart", s.unique(s.methods(ca, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                    && s.readFields(m).size() >= 5
                    && s.invokesDescriptorOnClass(m, mc.getName(), "(boolean)void")), "ca.updateMessagesVisiblePart"));
            s.putMethod("ca.openPhotoViewerForMessage", s.unique(s.methods(ca, m -> !s.isStatic(m)
                    && m.getParamCount() == 2 && mo.getName().equals(m.getParamTypeNames().get(1))
                    && s.invokesReturn(m, pv.getName(), null)
                    && s.invokesDescriptorOnClass(m, pv.getName(), "boolean")), "ca.openPhotoViewerForMessage"));
        }

        if (lc != null) {
            s.putMethod("lc.formatPluralString", s.unique(s.methods(lc, m -> s.isStatic(m)
                    && (m.getParamTypeNames().equals(Arrays.asList("int", "java.lang.String"))
                    || m.getParamTypeNames().equals(Arrays.asList("java.lang.String", "int")))
                    && "java.lang.String".equals(m.getReturnTypeName())
                    && s.usingStrings(m).contains("_other")), "lc.formatPluralString"));
            s.putMethod("lc.getString2", s.unique(s.methods(lc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "java.lang.String"))
                    && "java.lang.String".equals(m.getReturnTypeName())
                    && s.usingStrings(m).isEmpty()
                    && s.invokesDescriptorOnClass(m, lc.getName(), "(int,java.lang.String,java.lang.String)java.lang.String")), "lc.getString2"));
            s.putMethod("lc.formatString", s.unique(s.methods(lc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("java.lang.String", Object[].class.getTypeName()))
                    && "java.lang.String".equals(m.getReturnTypeName())
                    && s.usingStrings(m).contains("LOC_ERR: ")), "lc.formatString"));
        }

        if (au != null) {
            s.putMethod("au.dp", s.unique(s.methods(au, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("float"))
                    && "int".equals(m.getReturnTypeName())
                    && s.invokes(m, Math.class.getName(), "ceil", "(double)double")), "au.dp"));
            s.putMethod("au.boldTypeface", s.unique(s.methods(au, m -> s.isStatic(m)
                    && m.getParamCount() == 0 && Typeface.class.getName().equals(m.getReturnTypeName())
                    && s.usingStrings(m).contains("fonts/rmedium.ttf")), "au.boldTypeface"));
            s.putMethod("au.formatShortDuration2", s.unique(s.methods(au, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "boolean"))
                    && "java.lang.String".equals(m.getReturnTypeName())
                    && s.usingStrings(m).contains("%d:%02d")), "au.formatShortDuration2"));
        }

        if (mcCtrl != null) {
            s.putMethod("mc_c.getInstance", s.unique(s.methods(mcCtrl, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && mcCtrl.getName().equals(m.getReturnTypeName())), "mc_c.getInstance"));
            s.putMethod("mc_c.getPeerName", s.unique(s.methods(mcCtrl, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("long"))
                    && "java.lang.String".equals(m.getReturnTypeName())
                    && s.invokesDescriptorOnClass(m, mcCtrl.getName(), "(long,boolean)java.lang.String")), "mc_c.getPeerName"));
        }
        if (uc != null) {
            s.putMethod("uc.getInstance", s.unique(s.methods(uc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && uc.getName().equals(m.getReturnTypeName())), "uc.getInstance"));
            String userType = s.resolveUserType(uc);
            s.putMethod("uc.getClientUserId", userType == null ? null : s.unique(s.methods(uc, m -> !s.isStatic(m)
                    && m.getParamCount() == 0 && "long".equals(m.getReturnTypeName())
                    && s.readsNamedField(m, userType, "id")), "uc.getClientUserId"));
        }
        if (il != null) {
            s.putMethod("il.getStrippedPhotoBitmap", s.unique(s.methods(il, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("java.lang.String", "byte[]"))
                    && "android.graphics.Bitmap".equals(m.getReturnTypeName())), "il.getStrippedPhotoBitmap"));
        }
        if (mdc != null) {
            s.putMethod("mdc.getInstance", s.unique(s.methods(mdc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && mdc.getName().equals(m.getReturnTypeName())), "mdc.getInstance"));
            s.putMethod("mdc.loadMedia", s.unique(s.methods(mdc, m -> !s.isStatic(m)
                    && (m.getParamCount() == 11 || m.getParamCount() == 12)
                    && m.getParamTypeNames().subList(0, 9).equals(Arrays.asList(
                            "long", "int", "int", "int", "int", "long", "int", "int", "int"))
                    && "java.lang.String".equals(m.getParamTypeNames().get(10))
                    && (m.getParamCount() == 11 || "boolean".equals(m.getParamTypeNames().get(11)))
                    && s.usingStrings(m).contains("load media did ")), "mdc.loadMedia"));
        }

        if (theme != null) {
            s.putMethod("theme.createSelectorDrawable", s.unique(s.methods(theme, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", "int", "int"))
                    && s.invokes(m, RippleDrawable.class.getName(), "setRadius", "(int)void")),
                    "theme.createSelectorDrawable"));
        }
        if (theme != null && rp != null) {
            MethodData thGetRp = s.putMethod("theme.getColorRp", s.unique(s.methods(theme, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", rp.getName()))
                    && "int".equals(m.getReturnTypeName())
                    && s.invokesDescriptorOnClass(m, theme.getName(), "(int," + rp.getName() + ")java.lang.Integer")), "theme.getColorRp"));
            if (thGetRp != null) {
                s.putMethod("theme.getColor", s.unique(s.methods(theme, m -> s.isStatic(m)
                        && m.getParamTypeNames().equals(Collections.singletonList("int"))
                        && "int".equals(m.getReturnTypeName())
                        && s.invokesDescriptorOnClass(m, theme.getName(), "(boolean[],int,boolean)int")
                        && s.invokesMethod(thGetRp, m)), "theme.getColor"));
            }
        }
        if (tc != null) {
            s.putMethod("tc.getIntKey", s.unique(s.methods(tc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("java.lang.String"))
                    && "int".equals(m.getReturnTypeName())), "tc.getIntKey"));
        }
        if (dtp != null) {
            s.putMethod("dtp.getColor", s.unique(s.methods(dtp, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && "int".equals(m.getReturnTypeName())
                    && s.invokes(m, "android.util.SparseIntArray", "indexOfKey", "(int)int")), "dtp.getColor"));
        }

        if (nc != null) {
            s.putMethod("nc.getInstance", s.unique(s.methods(nc, m -> s.isStatic(m)
                    && m.getParamTypeNames().equals(Collections.singletonList("int"))
                    && nc.getName().equals(m.getReturnTypeName())
                    && (uc == null || !s.invokesClass(m, uc.getName()))), "nc.getInstance"));
            MethodData ncAdd = s.putMethod("nc.addObserver", s.unique(s.methods(nc, m -> !s.isStatic(m)
                    && m.getParamCount() == 2 && "int".equals(m.getParamTypeNames().get(1))
                    && !"int".equals(m.getParamTypeNames().get(0))
                    && "void".equals(m.getReturnTypeName())
                    && (s.invokes(m, SparseArray.class.getName(), "put", "(int,java.lang.Object)void")
                            || s.invokes(m, RuntimeException.class.getName(), "<init>", "(java.lang.String)void"))
                    && s.invokes(m, ArrayList.class.getName(), "add", "(java.lang.Object)boolean")
                    && !s.invokes(m, ArrayList.class.getName(), "remove", "(java.lang.Object)boolean")), "nc.addObserver"));
            if (ncAdd != null) {
                s.putMethod("nc.removeObserver", s.unique(s.methods(nc, m -> !s.isStatic(m)
                        && m.getParamTypeNames().equals(ncAdd.getParamTypeNames())
                        && s.invokes(m, ArrayList.class.getName(), "remove", "(int)java.lang.Object")), "nc.removeObserver"));
            }
            s.putMethod("nc.postNotificationName", s.unique(s.methods(nc, m -> !s.isStatic(m)
                    && m.getParamTypeNames().equals(Arrays.asList("int", Object[].class.getTypeName()))
                    && s.invokesDescriptorOnClass(m, nc.getName(), "(java.lang.Object[],int,boolean)void")), "nc.postNotificationName"));

            if (mdc != null) {
                Set<FieldData> pageEvents = new HashSet<>();
                for (ClassData rCls : s.dex.findClass(FindClass.create()
                        .matcher(ClassMatcher.create().addInterface(Runnable.class.getName()).addFieldForType(mdc.getName())))) {
                    for (MethodData m : rCls.getMethods()) {
                        if (m.getParamCount() == 0 && "void".equals(m.getReturnTypeName())
                                && s.readsPageResponse(m)
                                && s.invokes(m, nc.getName(), null, "(int,java.lang.Object[])void")) {
                            // Earlier media callbacks can read users and chats without posting a page.
                            List<FieldData> events = s.readFieldsOf(m, nc.getName(), "int");
                            for (FieldData field : events) {
                                if (s.isStatic(field)) pageEvents.add(field);
                            }
                            if (events.isEmpty()) {
                                FieldData inlined = inlinedPageEvent(s, nc, m, loader);
                                if (inlined != null) pageEvents.add(inlined);
                            }
                        }
                    }
                }
                s.putField("nc.mediaDidLoad", s.unique(new ArrayList<>(pageEvents), "nc.mediaDidLoad"));
            }
            if (mcPause != null) {
                s.putField("nc.messagePlayingPlayStateChanged", s.unique(s.readFieldsOf(mcPause, nc.getName(), "int"), "nc.messagePlayingPlayStateChanged"));
            }
            if (mcSeek != null) {
                s.putField("nc.messagePlayingDidSeek", s.unique(s.readFieldsOf(mcSeek, nc.getName(), "int"), "nc.messagePlayingDidSeek"));
            }
            if (mcSetSpd != null) {
                s.putField("nc.messagePlayingSpeedChanged", s.unique(s.readFieldsOf(mcSetSpd, nc.getName(), "int"), "nc.messagePlayingSpeedChanged"));
            }
            if (mcPlay != null) {
                List<FieldData> didStartCandidates = new ArrayList<>();
                for (FieldData f : s.readFieldsOf(mcPlay, nc.getName(), "int")) {
                    if (f.getName().equals(s.fieldNameOf("nc.messagePlayingPlayStateChanged"))
                            || f.getName().equals(s.fieldNameOf("nc.messagePlayingDidSeek"))
                            || f.getName().equals(s.fieldNameOf("nc.messagePlayingSpeedChanged"))) {
                        continue;
                    }
                    if (mcClean4 != null && s.readsField(mcClean4, f)) continue;
                    didStartCandidates.add(f);
                }
                s.putField("nc.messagePlayingDidStart", s.unique(didStartCandidates, "nc.messagePlayingDidStart"));
            }
        }

        if (la != null) {
            List<FieldData> activities = s.fields(la, f -> s.isStatic(f) && la.getName().equals(f.getTypeName()));
            if (activities.size() > 1) {
                activities.removeIf(f -> s.methods(la, m -> "onCreate".equals(m.getName()) && s.writesField(m, f)).isEmpty());
            }
            s.putField("la.instance", s.unique(activities, "la.instance"));
        }
    }

    // The media page notification carries eight arguments. Ignore array indexes and flags.
    private static FieldData inlinedPageEvent(ResolverState s, ClassData nc, MethodData callback, ClassLoader loader) {
        Set<Integer> ids = new HashSet<>();
        for (UsingNumberData number : s.usingNumbers(callback)) {
            if (number.getBitWidth() <= 32 && number.intValue() > 8) ids.add(number.intValue());
        }
        if (!s.hasInt(callback, 8) || ids.size() != 1) return null;
        int id = ids.iterator().next();
        List<FieldData> hits = new ArrayList<>();
        try {
            for (FieldData field : nc.getFields()) {
                if (!s.isStatic(field) || !Modifier.isFinal(field.getModifiers())
                        || !"int".equals(field.getTypeName())) continue;
                java.lang.reflect.Field constant = field.getFieldInstance(loader);
                constant.setAccessible(true);
                if (constant.getInt(null) == id) hits.add(field);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            s.logger.log("读取分页事件常量失败", e);
            return null;
        }
        return s.unique(hits, "nc.mediaDidLoad.inline");
    }

    // ---- DexKit 辅助查询器 ----

    private static final class ResolverState {
        final DexKitBridge dex;
        final HostBridge.Logger logger;
        final Map<String, String> classes = new HashMap<>();
        final Map<String, NagramDexProfile.MethodSpec> methods = new HashMap<>();
        final Map<String, NagramDexProfile.FieldSpec> fields = new HashMap<>();
        final Map<String, ClassData> classDataCache = new HashMap<>();
        private final Map<MethodData, Set<String>> strCache = new HashMap<>();
        private final Map<MethodData, List<UsingNumberData>> numCache = new HashMap<>();
        private final Map<MethodData, List<MethodData>> invCache = new HashMap<>();
        private final Map<MethodData, List<UsingFieldData>> fldCache = new HashMap<>();

        ResolverState(DexKitBridge dex, HostBridge.Logger logger) {
            this.dex = dex;
            this.logger = logger;
        }

        ClassData getClass(String name) {
            String actualName = classes.getOrDefault(name, name);
            ClassData cached = classDataCache.get(actualName);
            return cached != null ? cached : putClass(name, dex.getClassData(actualName));
        }

        ClassData putClass(String key, ClassData c) {
            if (c != null) {
                classes.put(key, c.getName());
                classDataCache.put(c.getName(), c);
            }
            return c;
        }

        ClassData putReturnClass(String key, ClassData owner, String methodName) {
            for (MethodData m : owner.getMethods()) {
                if (methodName.equals(m.getName()) && m.getParamCount() == 0) {
                    return putClass(key, getClass(m.getReturnTypeName()));
                }
            }
            return null;
        }

        ClassData putFieldClass(String key, ClassData owner, String fieldName) {
            for (FieldData f : owner.getFields()) {
                if (fieldName.equals(f.getName())) {
                    return putClass(key, getClass(f.getTypeName()));
                }
            }
            return null;
        }

        MethodData putMethod(String key, MethodData m) {
            if (m != null) {
                List<String> params = new ArrayList<>();
                for (String p : m.getParamTypeNames()) params.add(NagramDexProfile.toJavaTypeName(p));
                methods.put(key, new NagramDexProfile.MethodSpec(m.getDeclaredClassName(), m.getName(), params,
                        NagramDexProfile.toJavaTypeName(m.getReturnTypeName())));
            }
            return m;
        }

        FieldData putField(String key, FieldData f) {
            if (f != null) {
                fields.put(key, new NagramDexProfile.FieldSpec(
                        f.getDeclaredClassName(), f.getName(), NagramDexProfile.toJavaTypeName(f.getTypeName())));
            }
            return f;
        }

        String fieldNameOf(String key) {
            NagramDexProfile.FieldSpec spec = fields.get(key);
            return spec == null ? "" : spec.fieldName;
        }

        MethodData getMethodByKey(ClassData owner, String key) {
            return getMethodBySpec(owner, methods.get(key));
        }

        MethodData getMethodBySpec(ClassData owner, NagramDexProfile.MethodSpec spec) {
            if (owner == null || spec == null || !owner.getName().equals(spec.className)) return null;
            for (MethodData m : owner.getMethods()) {
                if (!m.getName().equals(spec.methodName) || m.getParamCount() != spec.paramTypes.size()
                        || !NagramDexProfile.toJavaTypeName(m.getReturnTypeName()).equals(spec.returnType)) continue;
                boolean match = true;
                for (int i = 0; i < spec.paramTypes.size(); i++) {
                    if (!NagramDexProfile.toJavaTypeName(m.getParamTypeNames().get(i)).equals(spec.paramTypes.get(i))) {
                        match = false;
                        break;
                    }
                }
                if (match) return m;
            }
            return null;
        }

        FieldData getFieldByKey(ClassData owner, String key) {
            NagramDexProfile.FieldSpec spec = fields.get(key);
            if (owner == null || spec == null) return null;
            for (FieldData f : owner.getFields()) {
                if (f.getName().equals(spec.fieldName)
                        && NagramDexProfile.toJavaTypeName(f.getTypeName()).equals(spec.fieldTypeName)) {
                    return f;
                }
            }
            return null;
        }

        boolean hasClasses(String... keys) {
            List<String> missing = new ArrayList<>();
            for (String key : keys) {
                if (!classes.containsKey(key)) missing.add(key);
            }
            if (!missing.isEmpty()) {
                logger.log("DexKit 缺少必需类：" + String.join(", ", missing), null);
            }
            return missing.isEmpty();
        }

        ClassData findUniqueClass(String label, FindClass query) {
            return unique(dex.findClass(query), label);
        }

        <T> T unique(List<T> items, String label) {
            if (items != null && items.size() == 1) return items.get(0);
            int size = items == null ? -1 : items.size();
            logger.log("DexKit " + label + " 候选数=" + size, null);
            return null;
        }

        boolean isPlatformType(String tn) {
            if (tn == null || tn.isEmpty()) return true;
            return tn.startsWith("java.")
                    || tn.startsWith("javax.")
                    || tn.startsWith("android.")
                    || tn.startsWith("dalvik.")
                    || tn.startsWith("kotlin.")
                    || tn.startsWith("kotlinx.")
                    || tn.equals("void")
                    || tn.equals("boolean")
                    || tn.equals("byte")
                    || tn.equals("char")
                    || tn.equals("short")
                    || tn.equals("int")
                    || tn.equals("float")
                    || tn.equals("long")
                    || tn.equals("double");
        }

        boolean isAppType(String tn) {
            return tn != null && !tn.startsWith("[") && !tn.endsWith("[]") && !isPlatformType(tn);
        }

        boolean isArrayOfAppType(String tn) {
            return tn != null && tn.endsWith("[]") && isAppType(tn.substring(0, tn.length() - 2));
        }

        boolean isStatic(MethodData m) {
            return Modifier.isStatic(m.getModifiers());
        }

        boolean isStatic(FieldData f) {
            return Modifier.isStatic(f.getModifiers());
        }

        boolean hasMethod(ClassData c, String name, String returnType) {
            for (MethodData m : c.getMethods()) {
                if (name.equals(m.getName()) && m.getParamCount() == 0 && returnType.equals(m.getReturnTypeName())) {
                    return true;
                }
            }
            return false;
        }

        boolean hasParamType(ClassData c, String paramType, String returnType) {
            for (MethodData m : c.getMethods()) {
                if (m.getParamTypeNames().equals(Collections.singletonList(paramType))
                        && returnType.equals(m.getReturnTypeName())) {
                    return true;
                }
            }
            return false;
        }

        boolean hasFieldOfType(ClassData c, String typeName) {
            for (FieldData f : c.getFields()) if (typeName.equals(f.getTypeName())) return true;
            return false;
        }

        interface MethodPred {
            boolean test(MethodData m);
        }

        interface FieldPred {
            boolean test(FieldData f);
        }

        List<MethodData> methods(ClassData c, MethodPred pred) {
            if (c == null) return Collections.emptyList();
            List<MethodData> out = new ArrayList<>();
            for (MethodData m : c.getMethods()) if (pred.test(m)) out.add(m);
            return out;
        }

        List<FieldData> fields(ClassData c, FieldPred pred) {
            if (c == null) return Collections.emptyList();
            List<FieldData> out = new ArrayList<>();
            for (FieldData f : c.getFields()) if (pred.test(f)) out.add(f);
            return out;
        }

        Set<String> usingStrings(MethodData m) {
            return strCache.computeIfAbsent(m, mm -> new HashSet<>(mm.getUsingStrings()));
        }

        List<UsingNumberData> usingNumbers(MethodData m) {
            return numCache.computeIfAbsent(m, MethodData::getUsingNumbers);
        }

        boolean hasInt(MethodData m, int val) {
            for (UsingNumberData n : usingNumbers(m)) {
                if (n.getBitWidth() <= 32 && n.intValue() == val) return true;
            }
            return false;
        }

        List<MethodData> invokedMethods(MethodData m) {
            return invCache.computeIfAbsent(m, mm -> new ArrayList<>(mm.getInvokes()));
        }

        List<MethodData> invokedMethods(MethodData m, String owner, int paramCount, String ret) {
            List<MethodData> out = new ArrayList<>();
            for (MethodData i : invokedMethods(m)) {
                if (owner.equals(i.getDeclaredClassName()) && i.getParamCount() == paramCount
                        && ret.equals(i.getReturnTypeName())) {
                    out.add(i);
                }
            }
            return out;
        }

        boolean invokesMethod(MethodData m, MethodData target) {
            if (m == null || target == null) return false;
            String tc = target.getDeclaredClassName();
            String tn = target.getName();
            List<String> tp = target.getParamTypeNames();
            String tr = target.getReturnTypeName();
            for (MethodData i : invokedMethods(m)) {
                if (tc.equals(i.getDeclaredClassName()) && tn.equals(i.getName())
                        && tr.equals(i.getReturnTypeName()) && tp.equals(i.getParamTypeNames())) {
                    return true;
                }
            }
            return false;
        }

        boolean invokes(MethodData m, String owner, String name, String descSig) {
            for (MethodData i : invokedMethods(m)) {
                if (!owner.equals(i.getDeclaredClassName())) continue;
                if (name != null && !name.equals(i.getName())) continue;
                if (descSig != null && !sigOf(i).equals(descSig)) continue;
                return true;
            }
            return false;
        }

        boolean invokesDescriptor(MethodData m, String descSig) {
            for (MethodData i : invokedMethods(m)) if (sigOf(i).equals(descSig)) return true;
            return false;
        }

        boolean invokesDescriptorOnClass(MethodData m, String owner, String descOrRet) {
            for (MethodData i : invokedMethods(m)) {
                if (!owner.equals(i.getDeclaredClassName())) continue;
                if (descOrRet.startsWith("(") ? sigOf(i).equals(descOrRet) : i.getReturnTypeName().equals(descOrRet)) {
                    return true;
                }
            }
            return false;
        }

        boolean invokesReturn(MethodData m, String owner, String sig) {
            for (MethodData i : invokedMethods(m)) {
                if (!owner.equals(i.getDeclaredClassName())) continue;
                if (sig != null) {
                    if (sig.equals(sigOf(i))) return true;
                } else {
                    return true;
                }
            }
            return false;
        }

        boolean invokesParamReturn(MethodData m, String owner, String descSig) {
            return invokes(m, owner, null, descSig);
        }

        boolean invokesPrefixParam(MethodData m, String owner, String paramPrefix) {
            for (MethodData i : invokedMethods(m)) {
                if (!owner.equals(i.getDeclaredClassName()) || i.getParamCount() != 1) continue;
                if (i.getParamTypeNames().get(0).startsWith(paramPrefix)) return true;
            }
            return false;
        }

        boolean invokesClass(MethodData m, String owner) {
            for (MethodData i : invokedMethods(m)) if (owner.equals(i.getDeclaredClassName())) return true;
            return false;
        }

        boolean invokesNameContains(MethodData m, String part) {
            for (MethodData i : invokedMethods(m)) if (i.getName().contains(part)) return true;
            return false;
        }

        private static String sigOf(MethodData m) {
            StringBuilder sb = new StringBuilder("(");
            List<String> ps = m.getParamTypeNames();
            for (int i = 0; i < ps.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(ps.get(i));
            }
            return sb.append(')').append(m.getReturnTypeName()).toString();
        }

        List<UsingFieldData> usingFields(MethodData m) {
            return m == null ? Collections.emptyList()
                    : fldCache.computeIfAbsent(m, mm -> new ArrayList<>(mm.getUsingFields()));
        }

        Set<FieldData> readFields(MethodData m) {
            Set<FieldData> out = new HashSet<>();
            for (UsingFieldData u : usingFields(m)) if (u.getUsingType() == FieldUsingType.Read) out.add(u.getField());
            return out;
        }

        Set<FieldData> writeFields(MethodData m) {
            Set<FieldData> out = new HashSet<>();
            for (UsingFieldData u : usingFields(m)) if (u.getUsingType() == FieldUsingType.Write) out.add(u.getField());
            return out;
        }

        List<FieldData> readFieldsOf(MethodData m, String owner, String typeName) {
            List<FieldData> out = new ArrayList<>();
            for (FieldData f : readFields(m)) {
                if (owner.equals(f.getDeclaredClassName()) && typeName.equals(f.getTypeName())) out.add(f);
            }
            return out;
        }

        List<FieldData> accountReads(MethodData method, ClassData message, ClassData service) {
            if (method == null || service == null) return Collections.emptyList();
            for (MethodData call : invokedMethods(method)) {
                if (service.getName().equals(call.getDeclaredClassName())
                        && service.getName().equals(call.getReturnTypeName())
                        && call.getParamTypeNames().equals(Collections.singletonList("int"))
                        && isStatic(call)) {
                    List<FieldData> reads = readFieldsOf(method, message.getName(), "int");
                    reads.removeIf(this::isStatic);
                    return reads;
                }
            }
            return Collections.emptyList();
        }

        List<FieldData> writeFieldsOf(MethodData m, String owner, String typeName) {
            List<FieldData> out = new ArrayList<>();
            for (FieldData f : writeFields(m)) {
                if (owner.equals(f.getDeclaredClassName()) && typeName.equals(f.getTypeName())) out.add(f);
            }
            return out;
        }

        boolean readsField(MethodData m, FieldData f) {
            return f != null && readFields(m).contains(f);
        }

        boolean writesField(MethodData m, FieldData f) {
            return f != null && writeFields(m).contains(f);
        }

        String tlFieldType(String ownerName, String fieldName, String fallback) {
            ClassData owner = getClass(ownerName);
            if (owner != null) {
                for (FieldData f : owner.getFields()) {
                    if (fieldName.equals(f.getName())) return f.getTypeName();
                }
            }
            return fallback != null && dex.getClassData(fallback) != null ? fallback : null;
        }

        boolean isTlObjectSubclass(ClassData cls) {
            ClassData cur = cls;
            for (int i = 0; i < 6 && cur != null; i++) {
                ClassData sup = cur.getSuperClass();
                if (sup == null) return false;
                if ("org.telegram.tgnet.TLObject".equals(sup.getName())) return true;
                cur = sup;
            }
            return false;
        }

        boolean hasFieldOnHierarchy(ClassData cls, String name, String type) {
            ClassData cur = cls;
            for (int i = 0; i < 6 && cur != null; i++) {
                for (FieldData f : cur.getFields()) {
                    if (name.equals(f.getName()) && type.equals(f.getTypeName())) return true;
                }
                cur = cur.getSuperClass();
            }
            return false;
        }

        String resolveUserType(ClassData userConfig) {
            if (userConfig != null) {
                Set<String> seen = new HashSet<>();
                List<String> hits = new ArrayList<>();
                for (FieldData f : userConfig.getFields()) {
                    String tn = f.getTypeName();
                    if (!isAppType(tn) || !seen.add(tn)) continue;
                    ClassData fc = getClass(tn);
                    if (fc != null && isTlObjectSubclass(fc)
                            && hasFieldOnHierarchy(fc, "id", "long")
                            && hasFieldOnHierarchy(fc, "first_name", "java.lang.String")
                            && hasFieldOnHierarchy(fc, "username", "java.lang.String")) {
                        hits.add(tn);
                    }
                }
                if (hits.size() == 1) return hits.get(0);
            }
            return dex.getClassData("org.telegram.tgnet.TLRPC$User") != null ? "org.telegram.tgnet.TLRPC$User" : null;
        }

        boolean readsPageResponse(MethodData m) {
            Set<String> matched = new HashSet<>();
            for (FieldData f : readFields(m)) {
                String name = f.getName();
                if (!"users".equals(name) && !"chats".equals(name) && !"count".equals(name)) continue;
                ClassData owner = getClass(f.getDeclaredClassName());
                if (owner != null && isTlObjectSubclass(owner)
                        && hasFieldOnHierarchy(owner, "users", ArrayList.class.getName())
                        && hasFieldOnHierarchy(owner, "chats", ArrayList.class.getName())
                        && hasFieldOnHierarchy(owner, "messages", ArrayList.class.getName())
                        && hasFieldOnHierarchy(owner, "count", "int")) {
                    matched.add(name);
                }
            }
            return matched.size() == 3;
        }

        boolean classUsesStrings(ClassData cls, String... targets) {
            Set<String> all = new HashSet<>();
            for (MethodData m : cls.getMethods()) all.addAll(usingStrings(m));
            for (String target : targets) {
                if (!all.contains(target)) return false;
            }
            return true;
        }

        boolean classConstructs(ClassData cls, String targetClass) {
            for (MethodData m : cls.getMethods()) {
                for (MethodData inv : invokedMethods(m)) {
                    if ("<init>".equals(inv.getName()) && targetClass.equals(inv.getDeclaredClassName())) return true;
                }
            }
            return false;
        }

        boolean readsNamedField(MethodData m, String owner, String name) {
            for (FieldData f : readFields(m)) {
                if (owner.equals(f.getDeclaredClassName()) && name.equals(f.getName())) return true;
            }
            return false;
        }

        boolean readsClass(MethodData m, String owner) {
            for (FieldData f : readFields(m)) if (owner.equals(f.getDeclaredClassName())) return true;
            return false;
        }

        boolean allReadFieldsHaveType(MethodData m, String typeName) {
            Set<FieldData> reads = readFields(m);
            if (reads.isEmpty()) return false;
            for (FieldData f : reads) if (!typeName.equals(f.getTypeName())) return false;
            return true;
        }

        boolean anyMethodReadsAndInvokes(ClassData owner, FieldData f, MethodData invokedTarget) {
            if (invokedTarget == null) return false;
            for (MethodData m : owner.getMethods()) {
                if (readsField(m, f) && invokesMethod(m, invokedTarget)) return true;
            }
            return false;
        }

        boolean anyMethodReadsAndInvokes(ClassData owner, FieldData f, MethodPred pred) {
            for (MethodData m : owner.getMethods()) {
                if (readsField(m, f)) {
                    for (MethodData inv : invokedMethods(m)) if (pred.test(inv)) return true;
                }
            }
            return false;
        }

        MethodPred methodDescriptorMatch(String owner, String name) {
            return i -> owner.equals(i.getDeclaredClassName()) && name.equals(i.getName());
        }

        boolean anySpeedSetupMethod(ClassData pv, FieldData f) {
            for (MethodData m : pv.getMethods()) {
                if (m.getParamTypeNames().equals(Arrays.asList("boolean", "boolean", "float"))
                        && usingStrings(m).contains("playback_speed") && readsField(m, f)) {
                    return true;
                }
            }
            return false;
        }

        boolean anyMethodReadsOnlyAndAddsView(ClassData bs, FieldData f) {
            for (MethodData m : bs.getMethods()) {
                if (readsField(m, f) && !writesField(m, f)
                        && invokes(m, ViewGroup.class.getName(), "addView", "(android.view.View,android.view.ViewGroup$LayoutParams)void")) {
                    return true;
                }
            }
            return false;
        }

        boolean anyMethodCastsTo(ClassData cls, FieldData f, String targetClass) {
            for (MethodData m : cls.getMethods()) {
                if (readsField(m, f) && invokesClass(m, targetClass)) return true;
            }
            return false;
        }
    }
}
