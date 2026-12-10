package com.shitianyaa.nagramx.videotimer;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.List;

final class SharedVideoMedia {
    interface Result {
        void loaded(List<?> messages, boolean end);
    }

    private static final int VIDEOS_ONLY = 7;
    private static final int PAGE_SIZE = 40;
    private static final int CACHE_FIRST = 1;
    private static final int NO_CACHE_LOOKUP = 0;
    private static final long TIMEOUT_MS = 12_000L;

    private final HostBridge bridge;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Class<?> connections;
    private final Class<?> mediaData;
    private final Class<?> notifications;
    private final Method load;
    private final Method addObserver;
    private final Method removeObserver;
    private final int event;
    private int requestIndex;
    private Request pending;

    SharedVideoMedia(HostBridge bridge) {
        this.bridge = bridge;
        connections = bridge.loadClass("org.telegram.tgnet.ConnectionsManager");
        mediaData = bridge.loadClass("org.telegram.messenger.MediaDataController");
        notifications = bridge.loadClass("org.telegram.messenger.NotificationCenter");
        Method load12 = bridge.findMethod(mediaData, "loadMedia", 12, SharedVideoMedia::isLoadMethod);
        load = load12 != null ? load12 : bridge.findMethod(mediaData, "loadMedia", 11, SharedVideoMedia::isLoadMethod);
        addObserver = bridge.findMethod(notifications, "addObserver", 2, m ->
                isObserverMethod(m) && m.getParameterTypes()[0].isInterface());
        removeObserver = bridge.findMethod(notifications, "removeObserver", 2, m ->
                isObserverMethod(m) && addObserver != null
                        && m.getParameterTypes()[0] == addObserver.getParameterTypes()[0]);
        Object value = bridge.getStaticField(notifications, "mediaDidLoad");
        event = value instanceof Number ? ((Number) value).intValue() : -1;
        if (!available()) {
            bridge.report("SharedVideoMedia 分页不可用：load=" + (load != null)
                    + ", addObserver=" + (addObserver != null) + ", removeObserver=" + (removeObserver != null)
                    + ", mediaDidLoad=" + (event >= 0), null);
        }
    }

    private static boolean isLoadMethod(Method method) {
        Class<?>[] p = method.getParameterTypes();
        return (p.length == 11 || p.length == 12)
                && method.getReturnType() == void.class && !Modifier.isStatic(method.getModifiers())
                && p[0] == long.class && p[1] == int.class && p[2] == int.class && p[3] == int.class
                && p[4] == int.class && p[5] == long.class && p[6] == int.class && p[7] == int.class
                && p[8] == int.class && !p[9].isPrimitive() && p[10] == String.class
                && (p.length == 11 || p[11] == boolean.class);
    }

    private static boolean isObserverMethod(Method method) {
        return method.getReturnType() == void.class && !Modifier.isStatic(method.getModifiers())
                && method.getParameterTypes()[1] == int.class;
    }

    boolean available() {
        return load != null && addObserver != null && removeObserver != null && event >= 0;
    }

    boolean load(int account, long dialog, long topic, int offset, Result onResult) {
        return load(account, dialog, topic, offset, 0, false, onResult);
    }

    boolean load(int account, long dialog, long topic, int maxId, int minId, boolean bypassCache, Result onResult) {
        if (!available() || pending != null || dialog == 0) return false;
        Object data = bridge.invokeStatic(mediaData, "getInstance", account);
        Object center = bridge.invokeStatic(notifications, "getInstance", account);
        Object guid = bridge.invokeStatic(connections, "generateClassGuid");
        if (data == null || center == null || !(guid instanceof Integer)) return false;

        Request request = new Request(account, dialog, (Integer) guid, ++requestIndex, center, minId != 0, onResult);
        pending = request;
        int fromCache = bypassCache ? NO_CACHE_LOOKUP : CACHE_FIRST;
        bridge.report("SharedVideoMedia 请求：index=" + request.index + ", accountSlot=" + account
                + ", topicScoped=" + (topic != 0L) + ", newer=" + request.newer
                + ", anchored=" + (maxId != 0 || minId != 0) + ", cache=" + fromCache, null);
        if (!bridge.invokeVoid(center, addObserver, request.observer, event)) return failedToStart(request);
        if (pending != request) return true;
        if (!main.postDelayed(request.timeout, TIMEOUT_MS)) return failedToStart(request);
        boolean started;
        if (load.getParameterCount() == 11) {
            started = bridge.invokeVoid(data, load, dialog, PAGE_SIZE, maxId, minId, VIDEOS_ONLY, topic,
                    fromCache, request.guid, request.index, null, null);
        } else {
            started = bridge.invokeVoid(data, load, dialog, PAGE_SIZE, maxId, minId, VIDEOS_ONLY, topic,
                    fromCache, request.guid, request.index, null, null, true);
        }
        return started || failedToStart(request);
    }

    private boolean failedToStart(Request request) {
        // An immediate host notification may already have completed this request.
        if (!clear(request)) return true;
        bridge.report("SharedVideoMedia 启动失败：index=" + request.index, null);
        return false;
    }

    void clear() {
        clear(pending);
    }

    private boolean clear(Request request) {
        if (request == null || pending != request) return false;
        pending = null;
        main.removeCallbacks(request.timeout);
        bridge.invoke(request.center, removeObserver, request.observer, event);
        Object manager = bridge.invokeStatic(connections, "getInstance", request.account);
        bridge.invokeNamed(manager, "cancelRequestsForGuid", request.guid);
        return true;
    }

    private final class Request {
        final int account;
        final long dialog;
        final int guid;
        final int index;
        final Object center;
        final boolean newer;
        final Object observer;
        final Runnable timeout;

        Request(int account, long dialog, int guid, int index, Object center, boolean newer, Result onResult) {
            this.account = account;
            this.dialog = dialog;
            this.guid = guid;
            this.index = index;
            this.center = center;
            this.newer = newer;
            Class<?> delegate = addObserver.getParameterTypes()[0];
            observer = Proxy.newProxyInstance(delegate.getClassLoader(), new Class<?>[]{delegate}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "equals": return proxy == args[0];
                    case "hashCode": return System.identityHashCode(proxy);
                    case "toString": return "Shared video observer";
                    default:
                        if (pending == this && args != null && args.length == 3 && Integer.valueOf(event).equals(args[0])
                                && Integer.valueOf(account).equals(args[1]) && args[2] instanceof Object[]) {
                            Object[] payload = (Object[]) args[2];
                            if (matches(payload) && clear(this)) {
                                List<?> messages = (List<?>) payload[2];
                                boolean end = Boolean.TRUE.equals(payload[5]);
                                bridge.report("SharedVideoMedia 完成：index=" + index + ", count=" + messages.size()
                                        + ", total=" + payload[1] + ", end=" + end, null);
                                onResult.loaded(messages, end);
                            }
                        }
                        return null;
                }
            });
            timeout = () -> {
                if (clear(this)) {
                    bridge.report("SharedVideoMedia 超时：index=" + index, null);
                    onResult.loaded(null, false);
                }
            };
        }

        private boolean matches(Object[] payload) {
            return payload.length >= 8 && Long.valueOf(dialog).equals(payload[0]) && payload[2] instanceof List
                    && Integer.valueOf(guid).equals(payload[3]) && Integer.valueOf(VIDEOS_ONLY).equals(payload[4])
                    && payload[5] instanceof Boolean && Boolean.valueOf(newer).equals(payload[6])
                    && Integer.valueOf(index).equals(payload[7]);
        }
    }
}
