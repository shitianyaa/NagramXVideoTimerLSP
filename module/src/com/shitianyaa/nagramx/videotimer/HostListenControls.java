package com.shitianyaa.nagramx.videotimer;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.IntSupplier;

final class HostListenControls {
    private static final float[] SPEEDS = {0.5f, 1f, 1.2f, 1.5f, 1.7f, 2f};
    private static final String[] SPEED_ICONS = {
            "msg_speed_slow", "msg_speed_normal", "msg_speed_medium",
            "msg_speed_fast", "msg_speed_veryfast", "msg_speed_superfast"
    };
    private static final String[] SPEED_LABELS = {
            "SpeedSlow", "SpeedNormal", "SpeedMedium", "SpeedFast", "SpeedVeryFast", "SpeedSuperFast"
    };
    private static final String[] SKIP_LAYERS = {"Triangle 3", "Triangle 4", "Rectangle 4"};
    private static final int CIRCLE_MASK = 1;
    private static final int SIDE_BUTTON_RADIUS_DP = 18;
    private static final int SKIP_RADIUS_DP = 22;
    private static final int PLAY_RADIUS_DP = 24;
    private final Context context;
    private final HostBridge bridge;
    private final HostTheme theme;
    private final HostStrings strings;
    private final int tint;
    private final int accent;
    private final int playerColor;
    private final int timeColor;
    private final Class<?> themeClass;
    private Object speedIcon;
    private Method speedSetter;
    private Method progressSetter;
    private View[] speedOptions;

    HostListenControls(Context context, HostProfile host, HostTheme theme, HostStrings strings, int tint, int accent) {
        this.context = context;
        this.bridge = host.bridge;
        this.theme = theme;
        this.strings = strings;
        this.tint = tint;
        this.accent = accent;
        playerColor = theme.color("player_button", tint);
        timeColor = theme.color("player_time", tint);
        themeClass = bridge.loadClass("org.telegram.ui.ActionBar.Theme");
    }

    View skip(boolean next, Runnable action) {
        ImageView animation = skipAnimation();
        ImageView view = animation == null ? new ImageView(context) : animation;
        if (animation == null) {
            view.setImageDrawable(ListenVideoIcons.previous(context, playerColor));
        }
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setBackground(playerSelector(SKIP_RADIUS_DP));
        if (next) {
            view.setRotation(180f);
        }
        view.setContentDescription(strings.get(context, next ? "ListenVideoNext" : "ListenVideoPrevious"));
        view.setOnClickListener(button -> {
            HostTheme.tickHaptic(button);
            if (animation != null) {
                bridge.invokeNamed(animation, "playAnimation");
            }
            action.run();
        });
        return view;
    }

    private ImageView skipAnimation() {
        int raw = resource("player_prev", "raw");
        if (raw == 0) {
            return null;
        }
        Object instance = bridge.newInstance("org.telegram.ui.Components.RLottieImageView", context);
        if (!(instance instanceof ImageView)) {
            // R8 can inline the Lottie view constructor into ActionBarMenuItem.
            instance = bridge.invokeNamed(menu(null, 0), "getIconView");
        }
        if (!(instance instanceof ImageView)) {
            return null;
        }
        ImageView view = (ImageView) instance;
        bridge.invokeNamed(view, "setAnimation", raw, 20, 20);
        if (view.getDrawable() == null) {
            return null;
        }
        for (String layer : SKIP_LAYERS) {
            bridge.invokeAdaptive(view, "setLayerColor", layer, playerColor);
        }
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        return view;
    }

    ImageView playButton(Drawable icon, Runnable action) {
        ImageView view = new ImageView(context);
        if (icon != null) {
            view.setImageDrawable(icon);
        } else {
            view.setImageResource(resource("play_mini_video", "drawable"));
        }
        view.setColorFilter(playerColor, PorterDuff.Mode.MULTIPLY);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setBackground(playerSelector(PLAY_RADIUS_DP));
        view.setContentDescription(strings.get(context, "ListenVideoPlay"));
        view.setOnClickListener(button -> {
            HostTheme.tapHaptic(button);
            action.run();
        });
        return view;
    }

    View action(String icon, String name, Runnable action) {
        int id = resource(icon, "drawable");
        View view = actionDrawable(id == 0 ? null : context.getDrawable(id), name, playerColor, action);
        view.setBackground(playerSelector(SIDE_BUTTON_RADIUS_DP));
        return view;
    }

    View action(Drawable icon, String name, Runnable action) {
        return actionDrawable(icon, name, tint, action);
    }

    void setActionIconColor(View view, int color) {
        if (view != null) {
            bridge.invokeNamed(view, "setIconColor", color);
        }
    }

    private View actionDrawable(Drawable icon, String name, int color, Runnable action) {
        View view = menu(name, color);
        if (view.getVisibility() == View.GONE) return view;
        if (icon != null) {
            bridge.invokeNamed(view, "setIcon", icon);
        }
        view.setOnClickListener(button -> {
            HostTheme.tapHaptic(button);
            action.run();
        });
        return view;
    }

    View speed(ListenVideoAgent player) {
        if (!player.canSetSpeed()) return hidden();
        View menu = menu("ListenVideoSpeed", timeColor);
        if (menu.getVisibility() == View.GONE) return menu;
        menu.setBackground(playerSelector(SIDE_BUTTON_RADIUS_DP));
        speedIcon = bridge.newInstance("org.telegram.ui.Components.SpeedIconDrawable", true);
        if (speedIcon == null) {
            speedIcon = bridge.newInstance("org.telegram.ui.Components.SpeedIconDrawable");
        }
        if (speedIcon instanceof Drawable) {
            speedSetter = animatedSetter(bridge, speedIcon.getClass(), "setValue");
            applySpeedIconColor(timeColor);
            bridge.invokeNamed(menu, "setIcon", speedIcon);
        } else {
            bridge.invokeNamed(menu, "setIcon", resource("msg_speed", "drawable"));
        }
        bridge.invokeNamed(menu, "setLongClickEnabled", false);
        bridge.invokeNamed(menu, "setShowSubmenuByMove", false);
        bridge.invokeNamed(menu, "setAnchor", menu);
        bridge.invokeNamed(menu, "setShowOnTop", true);
        speedOptions = new View[SPEEDS.length];
        for (int i = 0; i < SPEEDS.length; i++) {
            float value = SPEEDS[i];
            Object item = bridge.invokeNamed(menu, "addSubItem", i, resource(SPEED_ICONS[i], "drawable"),
                    strings.get(context, SPEED_LABELS[i]));
            if (item instanceof View) {
                View option = (View) item;
                speedOptions[i] = option;
                option.setOnClickListener(view -> {
                    HostTheme.tickHaptic(view);
                    bridge.invokeNamed(menu, "closeSubMenu");
                    player.setSpeed(value);
                });
            }
        }
        // addSubItem initializes the host popup layout lazily.
        bridge.invokeNamed(menu, "setShowedFromBottom", true);
        menu.setOnClickListener(v -> {
            HostTheme.tapHaptic(v);
            updateSpeed(player.speed(), false);
            bridge.invokeNamed(menu, "toggleSubMenu");
        });
        return menu;
    }

    void updateSpeed(float speed) {
        updateSpeed(speed, false);
    }

    void updateSpeed(float speed, boolean animated) {
        if (speedIcon != null) {
            boolean customSpeed = Math.abs(speed - 1f) >= 0.05f;
            applySpeedIconColor(customSpeed ? theme.color("player_buttonActive", accent) : timeColor);
            applyAnimatedValue(bridge, speedIcon, speedSetter, speed, animated);
        }
        if (speedOptions == null) return;
        for (int i = 0; i < speedOptions.length; i++) {
            AudioTimerMenu.applyEnabledColor(bridge, speedOptions[i],
                    Math.abs(speed - SPEEDS[i]) < 0.05f, tint, tint, accent);
        }
    }

    private void applySpeedIconColor(int color) {
        if (speedIcon == null) return;
        Method setColor = bridge.findMethod(speedIcon.getClass(), "setColor", int.class);
        if (setColor != null) {
            bridge.invoke(speedIcon, setColor, color);
            return;
        }
        Object paint = bridge.getField(speedIcon, "paint");
        if (paint instanceof Paint) {
            ((Paint) paint).setColor(color);
        }
        Object animatedText = bridge.getField(speedIcon, "animatedText");
        if (animatedText != null) {
            bridge.invokeNamed(animatedText, "setTextColor", color);
        }
        if (speedIcon instanceof Drawable) {
            ((Drawable) speedIcon).invalidateSelf();
        }
    }

    View seekBar(ListenVideoPage page) {
        Object instance = bridge.newInstance("org.telegram.ui.Components.SeekBarView", context);
        return instance instanceof View ? seekBar(page, (View) instance) : hidden();
    }

    private static Method delegateSetter(HostBridge bridge, Class<?> view) {
        return bridge.findMethod(view, "setDelegate", 1, method ->
                method.getParameterTypes()[0].isInterface());
    }

    private static Method dragCallback(HostBridge bridge, Class<?> delegate) {
        return bridge.findMethod(delegate, "onSeekBarDrag", 2, method -> {
            Class<?>[] params = method.getParameterTypes();
            return method.getReturnType() == void.class
                    && ((params[0] == float.class && params[1] == boolean.class)
                            || (params[0] == boolean.class && params[1] == float.class));
        });
    }

    private static Method progressSetter(HostBridge bridge, Class<?> type) {
        Method animated = animatedSetter(bridge, type, "setProgress");
        return animated != null ? animated : bridge.findMethod(type, "setProgress", float.class);
    }

    static void checkSeekBar(StartupChecks checks, HostBridge bridge) {
        Class<?> view = bridge.loadClass(NagramDexProfile.KEY_SBV);
        Method setter = delegateSetter(bridge, view);
        checks.record("SeekBarView.onSeekBarDrag", setter != null
                && dragCallback(bridge, setter.getParameterTypes()[0]) != null);
        checks.record("SeekBarView.setProgress", progressSetter(bridge, view) != null);
    }

    View seekBar(ListenVideoPage page, View view) {
        Method setter = delegateSetter(bridge, view.getClass());
        if (setter == null) return hidden();
        Class<?> delegate = setter.getParameterTypes()[0];
        Method dragMethod = dragCallback(bridge, delegate);
        Method pressMethod = bridge.findMethod(delegate, "onSeekBarPressed", 1, method ->
                method.getReturnType() == void.class && method.getParameterTypes()[0] == boolean.class);
        if (dragMethod == null) return hidden();
        boolean stopFirst = dragMethod.getParameterTypes()[0] == boolean.class;
        Object callback = Proxy.newProxyInstance(delegate.getClassLoader(), new Class<?>[]{delegate}, (proxy, method, args) -> {
            String name = method.getName();
            if ("equals".equals(name)) return proxy == args[0];
            if ("hashCode".equals(name)) return System.identityHashCode(proxy);
            if ("toString".equals(name)) return "Listen video seek delegate";
            if ("getContentDescription".equals(name)) return strings.get(context, "AccDescrPlayerSeekBar");
            if (method.equals(dragMethod)) {
                page.onSeekDrag((Boolean) args[stopFirst ? 0 : 1], (Float) args[stopFirst ? 1 : 0]);
            } else if (method.equals(pressMethod)) {
                page.onSeekPressed((Boolean) args[0]);
            }
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            return null;
        });
        if (!bridge.invokeVoid(view, setter, callback)) return hidden();
        progressSetter = progressSetter(bridge, view.getClass());
        bridge.invokeNamed(view, "setReportChanges", true);
        bridge.invokeNamed(view, "setLineWidth", 4);
        bridge.invokeNamed(view, "setOuterColor", theme.color("player_progress", accent));
        bridge.invokeNamed(view, "setInnerColor", theme.color("player_progressBackground", theme.alpha(tint, 51)));
        return view;
    }

    void updateProgress(View view, float position, boolean animated) {
        applyAnimatedValue(bridge, view, progressSetter, position, animated);
    }

    static Method animatedSetter(HostBridge bridge, Class<?> owner, String name) {
        Method setter = bridge.findMethod(owner, name, float.class, boolean.class);
        return setter != null ? setter : bridge.findMethod(owner, name, boolean.class, float.class);
    }

    static void applyAnimatedValue(HostBridge bridge, Object target, Method setter, float value, boolean animated) {
        if (setter == null) return;
        if (setter.getParameterCount() == 1) bridge.invokeVoid(target, setter, value);
        else if (setter.getParameterTypes()[0] == boolean.class) bridge.invokeVoid(target, setter, animated, value);
        else bridge.invokeVoid(target, setter, value, animated);
    }

    private View menu(String label, int color) {
        int selectorColor = theme.alpha(tint, 24);
        Object item = bridge.newInstance("org.telegram.ui.ActionBar.ActionBarMenuItem", context, null, selectorColor, color, false, null);
        if (!(item instanceof View)) return hidden();
        View view = (View) item;
        if (label != null) {
            view.setContentDescription(strings.get(context, label));
        }
        return view;
    }

    private Drawable playerSelector(int radiusDp) {
        int radius = theme.dp(context, radiusDp);
        int color = theme.color("listSelector", theme.alpha(playerColor, 24));
        Object selector = bridge.invokeStatic(themeClass, "createSelectorDrawable", color, CIRCLE_MASK, radius);
        if (selector instanceof Drawable) {
            return (Drawable) selector;
        }
        RippleDrawable fallback = new RippleDrawable(ColorStateList.valueOf(color), null, null);
        fallback.setRadius(radius);
        return fallback;
    }

    private int resource(String name, String type) {
        return context.getResources().getIdentifier(name, type, context.getPackageName());
    }

    /** Applies a vector menu icon while falling back cleanly on forks without 3-arg setTextAndIcon. */
    static void applyMenuIcon(HostBridge bridge, View row, CharSequence label,
                              Drawable icon, IntSupplier fallbackIconRes) {
        if (bridge == null || row == null) {
            return;
        }
        Method setTextAndIcon3 = bridge.findMethod(row.getClass(), "setTextAndIcon", 3, method -> {
            Class<?>[] params = method.getParameterTypes();
            return CharSequence.class.isAssignableFrom(params[0])
                    && params[1] == int.class
                    && Drawable.class.isAssignableFrom(params[2]);
        });
        if (setTextAndIcon3 != null) {
            bridge.invoke(row, setTextAndIcon3, label, 0, icon);
            return;
        }
        int fallback = fallbackIconRes != null ? fallbackIconRes.getAsInt() : 0;
        if (fallback != 0) {
            bridge.invokeNamed(row, "setTextAndIcon", label, fallback);
        }
        Method setIcon = bridge.findMethod(row.getClass(), "setIcon", 1,
                method -> Drawable.class.isAssignableFrom(method.getParameterTypes()[0]));
        if (setIcon != null) {
            bridge.invoke(row, setIcon, icon);
        }
    }

    private View hidden() {
        View view = new View(context);
        view.setVisibility(View.GONE);
        return view;
    }
}
