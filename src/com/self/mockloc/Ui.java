package com.self.mockloc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.app.AlertDialog;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** 尺寸、形状、颜色工具的统一出口，避免每个 Activity 重复写 dp / 圆角。 */
public final class Ui {

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 2.18：二级页面（设置 / 画路线）统一系统栏：状态栏、导航栏用页面底色，浅色模式深色图标。 */
    public static void systemBars(android.app.Activity a, Theme t) {
        android.view.Window w = a.getWindow();
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(t.bg);
        w.setNavigationBarColor(t.bg);
        android.view.View decor = w.getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(t.dark ? 0 : mask, mask);
            }
        } else {
            int flags = decor.getSystemUiVisibility();
            if (t.dark) {
                flags &= ~(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            } else {
                flags |= android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable round(int color, float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable d = round(color, radiusPx);
        d.setStroke(strokePx, strokeColor);
        return d;
    }

    /**
     * 2.14：带轻微自上而下渐变的卡片底（Apple 式「材质感」而不是纯色块）。
     * top→bottom 只差一点点明度；radius 为圆角。
     */
    public static GradientDrawable card(int top, int bottom, float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    /** 给颜色换一个 alpha，用来做"选中态"的浅色底。 */
    public static int alpha(int color, int a) {
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /** 线性混合两种不透明颜色：t=0 取 a，t=1 取 b。 */
    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** WCAG 相对亮度（0=黑，1=白），用于自动挑选文字墨色与对比度自检。 */
    public static double luminance(int color) {
        double r = channel((color >> 16) & 0xFF);
        double g = channel((color >> 8) & 0xFF);
        double b = channel(color & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    /** WCAG 对比度（1~21）。 */
    public static double contrast(int c1, int c2) {
        double l1 = luminance(c1), l2 = luminance(c2);
        double hi = Math.max(l1, l2), lo = Math.min(l1, l2);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static double channel(int v) {
        double s = v / 255.0;
        return s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /**
     * 2.14：只做静态样式（圆角 + 底色）的旧版 chip 构造器。
     * 主界面/设置页的新代码改用 {@link Press3DView}（带按压反馈）；
     * 这里保留给仍需「纯展示」标签的地方，行为与 2.13 相同。
     */
    public static TextView chip(Context c, Theme t, String label, boolean accent) {
        TextView v = new TextView(c);
        v.setText(label);
        v.setTextSize(13);
        v.setTextColor(accent ? t.primary : t.onSurface);
        int px = dp(c, 16);
        v.setPadding(px, dp(c, 12), px, dp(c, 12));
        v.setGravity(android.view.Gravity.CENTER);
        v.setBackground(round(t.container, dp(c, 18)));
        return v;
    }

    /**
     * 2.14：iOS 式输入框外观：浅灰填充、1dp 细描边、圆角 14dp、无默认下划线。
     * 不改输入类型 / 监听 / 校验逻辑，只管「壳」。
     */
    public static void styleInput(EditText e, Theme t) {
        e.setBackground(round(t.dark ? t.container : 0xFFF4F6F9, dp(e.getContext(), 14),
                dp(e.getContext(), 1), t.stroke));
        e.setTextColor(t.text);
        e.setHintTextColor(t.text3);
        e.setPadding(dp(e.getContext(), 14), dp(e.getContext(), 12), dp(e.getContext(), 14), dp(e.getContext(), 12));
        e.setMinHeight(dp(e.getContext(), 48));
        if (Build.VERSION.SDK_INT >= 29) {
            // 让光标 / 选中高亮跟随主题，暗色下不会是一根刺眼的自带色
            e.setHighlightColor(alpha(t.primary, 0x33));
        }
    }

    /**
     * 2.14：按下时轻微缩放到 0.96 的通用按压反馈（用于卡片、行、标签等非 3D 按钮）。
     * 2.18.1（study-4 P0）：down 用 easeOutCubic 压下去；松手用 easeOutBack 轻过冲回 1；
     * 手指滑出（列表滚动）立即回弹；每次起新动画先 cancel 旧的，终态强制写回 1，绝不残留缩放。
     */
    public static void addPressScale(View v) {
        final int slop = android.view.ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
        v.setOnTouchListener(new android.view.View.OnTouchListener() {
            private float downX, downY;
            private boolean pressed;
            private ValueAnimator anim;

            private void to(final View view, final float target, int ms, final boolean springBack) {
                if (anim != null) {
                    anim.cancel();
                    anim = null;
                }
                final float from = view.getScaleX();
                if (Math.abs(from - target) < 0.001f && Math.abs(view.getScaleY() - target) < 0.001f) {
                    view.setScaleX(target);
                    view.setScaleY(target);
                    return;
                }
                anim = ValueAnimator.ofFloat(0f, 1f);
                anim.setDuration(ms);
                anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator a) {
                        float t = a.getAnimatedFraction();
                        float k = springBack ? Motion.easeOutBack(t, 1.15f) : Motion.easeOutCubic(t);
                        float s = from + (target - from) * k;
                        view.setScaleX(s);
                        view.setScaleY(s);
                    }
                });
                anim.addListener(new android.animation.AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(android.animation.Animator a) {
                        view.setScaleX(target);
                        view.setScaleY(target);
                    }
                });
                anim.start();
            }

            @Override
            public boolean onTouch(View view, android.view.MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        if (view.isEnabled()) {
                            pressed = true;
                            downX = ev.getX();
                            downY = ev.getY();
                            to(view, Motion.PRESS_SCALE, Motion.PRESS_MS, false);
                        }
                        break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (pressed && (Math.abs(ev.getX() - downX) > slop || Math.abs(ev.getY() - downY) > slop)) {
                            pressed = false; // 滚动/滑出：立刻回弹，不粘着缩小
                            to(view, 1f, Motion.RELEASE_MS, true);
                        }
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (pressed || Math.abs(view.getScaleX() - 1f) > 0.001f) {
                            pressed = false;
                            to(view, 1f, Motion.RELEASE_MS, true);
                        }
                        break;
                }
                // 返回 false：不消费事件，click/longClick 监听照常工作
                return false;
            }
        });
    }

    /** 小圆点（状态指示灯）。 */
    public static View dot(Context c, int color, int sizeDp) {
        View v = new View(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        v.setBackground(d);
        v.setLayoutParams(new ViewGroup.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** 轻材质浮起的阴影（API 29+ 统一用 elevation）。 */
    public static void elevate(View v, Context c, float dp) {
        v.setElevation(dp(c, dp));
        v.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        v.setClipToOutline(false);
    }

    /** 文字按钮的最小触控高度（48dp，对应 Material 的最小触控目标）。 */
    public static final int TOUCH_DP = 48;


    /**
     * 2.18：主题化弹窗。系统 AlertDialog 在 2.18 之前一律白底（深色下刺眼、与页面割裂）。
     * 这里改用 Material Dialog 主题 + 程序化换底/换按钮色，调用方仍可照常 setTitle/setItems/
     * setView/setPositiveButton…；返回的 Builder 在 create()/show() 时自动套用 Night Chart 材质。
     */
    public static AlertDialog.Builder dialog(Context c, Theme t) {
        return new ThemedBuilder(c, t);
    }

    /** 弹窗标题/正文/按钮文字色的统一补丁（也供外部直接 new Builder 后使用）。 */
    public static void styleDialog(AlertDialog d, Theme t) {
        if (d == null) return;
        try {
            if (d.getWindow() != null) {
                d.getWindow().setBackgroundDrawable(card(t.cardTop, t.cardBottom, dp(d.getContext(), 24),
                        dp(d.getContext(), 1), t.stroke));
            }
        } catch (Throwable ignored) {
        }
        tintButton(d, AlertDialog.BUTTON_POSITIVE, t.primary);
        tintButton(d, AlertDialog.BUTTON_NEGATIVE, t.text2);
        tintButton(d, AlertDialog.BUTTON_NEUTRAL, t.text2);
    }

    /** 2.18：危险确认（删除/清空/放弃）的主按钮改用品红，与普通「保存」区分。 */
    public static void dangerButton(AlertDialog d, Theme t) {
        if (d == null) return;
        tintButton(d, AlertDialog.BUTTON_POSITIVE, t.danger);
    }

    private static void tintButton(AlertDialog d, int which, int color) {
        try {
            Button b = d.getButton(which);
            if (b != null) b.setTextColor(color);
        } catch (Throwable ignored) {
        }
    }

    private static final class ThemedBuilder extends AlertDialog.Builder {
        private final Theme t;

        ThemedBuilder(Context c, Theme t) {
            super(c, t.dark ? android.R.style.Theme_Material_Dialog_Alert
                    : android.R.style.Theme_Material_Light_Dialog_Alert);
            this.t = t;
        }

        @Override
        public AlertDialog create() {
            AlertDialog d = super.create();
            try {
                if (d.getWindow() != null) {
                    d.getWindow().setBackgroundDrawable(card(t.cardTop, t.cardBottom,
                            dp(d.getContext(), 24), dp(d.getContext(), 1), t.stroke));
                }
            } catch (Throwable ignored) {
            }
            return d;
        }

        @Override
        public AlertDialog show() {
            AlertDialog d = create();
            d.show();
            styleDialog(d, t);
            return d;
        }
    }

    @SuppressWarnings("unused")
    private static ColorStateList unused() {
        return ColorStateList.valueOf(Color.BLACK);
    }
}
