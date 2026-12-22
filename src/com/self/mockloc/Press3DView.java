package com.self.mockloc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

/**
 * 2.14 触感按钮：Duolingo 式「厚底 3D 按钮」+ Apple HIG 式克制的按压反馈。
 *
 * 视觉结构（自下而上）：
 *  - 底部厚边：比按钮面深 1–2 档的同色系圆角矩形，露在按钮下方 depth dp；
 *  - 按钮面：圆角矩形，文字居中；
 *  - 按下时按钮面下沉 depth dp（厚边被「踩扁」），松手用带轻微回弹的弹簧复位。
 *
 * 交互约束：
 *  - 仍是 TextView：setOnClickListener / setOnLongClickListener / setText / setTextColor
 *    全部照常可用，外部调用方无需改写点击逻辑；
 *  - 可点击高度 = 文字高度 + 上下内边距 + 厚底，始终 ≥ 48dp（见 {@link #MIN_TOUCH_DP}）；
 *  - 禁用态（isEnabled()==false）不触发按压动画，也把底部厚边压平，表达「不可按」；
 *  - 可打断：新按下会取消正在进行的回弹动画，改从当前下沉量继续，不跳帧。
 *
 * 本类不读取系统「减弱动态效果」——因为下沉幅度只有 4dp、时长 90/260ms，
 * 属于「状态反馈」而非装饰性动画；页面级入场动画的开关在 {@link MotionUtil} 里统一处理。
 */
public class Press3DView extends TextView {

    /** 主行动按钮：绿面 + 深绿厚底（Duolingo 式）。 */
    public static final int PRIMARY = 0;
    /** 次按钮：灰面 + 深灰厚底。 */
    public static final int SECONDARY = 1;
    /** 危险/停止：浅红面 + 暗红厚底。 */
    public static final int DANGER = 2;
    /** 强调但非主行动：蓝调浅面。 */
    public static final int TINTED = 3;
    /** 2.18：速度分段轨里的可选段：未选=轨道色，选中=主行动绿滑块。 */
    public static final int CHIP = 4;
    /** 2.18：tonal 工具胶囊：未选=中性填充，选中=主色 tonal 底 + onPrimaryContainer 字。 */
    public static final int TONAL = 5;
    /** 2.19：暂停态「继续」按钮：琥珀 tonal 底 + 暂停色字（取代 TINTED，成为暂停态专属编码）。 */
    public static final int PAUSED = 6;

    /** 所有按钮的最小可点高度（含厚底）：48dp。 */
    public static final int MIN_TOUCH_DP = 48;

    private Theme theme;
    private int kind;
    private boolean selected;
    /** 按钮面下沉比例：0=静止，1=完全按下。 */
    private float sink;
    private ValueAnimator anim;
    private ValueAnimator pulseAnim;
    /** 2.18.1：按下后手指是否仍在按钮内（滑出 / 超过 touchSlop 就取消按压，滚动时不「粘着」）。 */
    private boolean pressActive;
    private float downX, downY;
    /** 2.19：加载态——显示 18dp 旋转指示器并拦截点击。 */
    private boolean loading;
    private ValueAnimator loadingAnim;
    private float spin;
    private final Paint pSpin = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint pFace = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pShadow = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float radiusPx;
    private float depthPx;

    public Press3DView(Context c, Theme t, CharSequence label, int kind) {
        super(c);
        this.theme = t == null ? Theme.get(c) : t;
        this.kind = kind;
        setText(label == null ? "" : label);
        setGravity(android.view.Gravity.CENTER);
        setAllCaps(false);
        setIncludeFontPadding(false);
        setClickable(true);
        setFocusable(true);
        setBackground(new ColorDrawable(0)); // 去掉系统默认按钮底，仍可点击
        pFace.setStyle(Paint.Style.FILL);
        pShadow.setStyle(Paint.Style.FILL);
        applyKind();
    }

    // ---- 外观配置 ----

    /** 切换按钮种类（PRIMARY/SECONDARY/DANGER/TINTED/CHIP），不改变文字与点击监听。 */
    public void setKind(int kind) {
        this.kind = kind;
        applyKind();
        invalidate();
    }

    public int getKind() {
        return kind;
    }

    /** CHIP 专用：切换选中态（选中=蓝面白字，未选=灰面深字）。 */
    public void setSelectedState(boolean sel) {
        if (this.selected == sel) return;
        this.selected = sel;
        super.setSelected(sel); // 2.18.1：同步给无障碍，TalkBack 才能读到「已选中」
        applyKind();
        invalidate();
    }

    public boolean isSelectedState() {
        return selected;
    }

    /** 2.19：加载态（18dp 旋转指示器，800ms / 圈）——期间拦截点击，不触发 onClick。 */
    public void setLoading(boolean on) {
        if (loading == on) return;
        loading = on;
        if (on) {
            if (loadingAnim == null) {
                loadingAnim = ValueAnimator.ofFloat(0f, 1f);
                loadingAnim.setDuration(800);
                loadingAnim.setRepeatCount(ValueAnimator.INFINITE);
                loadingAnim.setInterpolator(new android.view.animation.LinearInterpolator());
                loadingAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator a) {
                        spin = a.getAnimatedFraction() * 360f;
                        invalidate();
                    }
                });
                loadingAnim.start();
            }
        } else {
            if (loadingAnim != null) {
                loadingAnim.cancel();
                loadingAnim = null;
            }
            spin = 0f;
        }
        invalidate();
    }

    public boolean isLoading() {
        return loading;
    }

    private int faceColor() {
        switch (kind) {
            case PRIMARY:
                return theme.btnFace;
            case DANGER:
                return theme.stopBg;
            case TINTED:
                return Ui.mix(theme.card, theme.primary, 0.13f);
            case CHIP:
                return selected ? theme.primary : theme.fill;
            case TONAL:
                return selected ? theme.primaryContainer : theme.fill;
            case SECONDARY:
            default:
                return theme.btn2Face;
        }
    }

    private int shadowColor() {
        switch (kind) {
            case PRIMARY:
                return theme.btnShadow;
            case DANGER:
                return theme.stopShadow;
            case TINTED:
                return Ui.mix(theme.card, theme.primary, 0.26f);
            case CHIP:
                return selected ? theme.btnShadow : theme.fill;
            case TONAL:
                return selected ? theme.primaryContainer : theme.fill;
            case PAUSED:
                return theme.pausedBg;
            case SECONDARY:
            default:
                return theme.btn2Shadow;
        }
    }

    private int pressedColor() {
        switch (kind) {
            case PRIMARY:
                return theme.btnPressed;
            case DANGER:
                return Ui.mix(theme.stopBg, theme.stopShadow, 0.35f);
            case TINTED:
                return Ui.mix(theme.card, theme.primary, 0.20f);
            case CHIP:
                return selected ? theme.btnPressed : Ui.mix(theme.fill, theme.text, 0.08f);
            case TONAL:
                return selected ? Ui.mix(theme.primaryContainer, theme.primary, 0.10f)
                        : Ui.mix(theme.fill, theme.text, 0.06f);
            case PAUSED:
                return Ui.mix(theme.pausedBg, theme.paused, 0.10f);
            case SECONDARY:
            default:
                return theme.btn2Pressed;
        }
    }

    /** 根据种类与主题设置文字色、内边距、圆角与厚底深度。 */
    private void applyKind() {
        Context c = getContext();
        int textColor;
        // 2.18：除主按钮保留 3dp 厚底外，其余种类一律 depth=0 的扁平 tonal / 分段样式。
        int top = dp(12);
        int hpad = dp(18);
        switch (kind) {
            case PRIMARY:
                textColor = theme.btnText;
                radiusPx = dp(16);
                depthPx = dp(3);
                break;
            case DANGER:
                textColor = theme.stopText;
                radiusPx = dp(16);
                depthPx = 0;
                break;
            case TINTED:
                textColor = theme.primary;
                radiusPx = dp(16);
                depthPx = 0;
                hpad = dp(14);
                break;
            case CHIP:
                textColor = selected ? onColor(theme.primary) : theme.text;
                radiusPx = dp(13);
                depthPx = 0;
                hpad = dp(10);
                break;
            case TONAL:
                textColor = selected ? theme.onPrimaryContainer : theme.text;
                radiusPx = dp(24);
                depthPx = 0;
                hpad = dp(14);
                break;
            case PAUSED:
                textColor = theme.paused;
                radiusPx = dp(16);
                depthPx = 0;
                hpad = dp(14);
                break;
            case SECONDARY:
            default:
                textColor = theme.btn2Text;
                radiusPx = dp(16);
                depthPx = 0;
                break;
        }
        setTextColor(textColor);
        // 底部额外留出 depth 给厚边：文字在「按钮面」里垂直居中
        setPadding(hpad, top, hpad, top + (int) depthPx);
        setMinHeight(dp(MIN_TOUCH_DP));
        setMinimumHeight(dp(MIN_TOUCH_DP));
        setMinWidth(dp(MIN_TOUCH_DP));
    }

    /**
     * 给定背景色，返回其上可读的墨色（亮底用深字、暗底用白字）。
     * 2.14：改为直接比较两种墨色的实际对比度，而不是按亮度阈值猜——
     * 例如深色主题的选中态蓝面 #6FA8FF 配白字只有 2.4:1，配深字有 7.6:1；
     * 品牌绿 #58CC02 同理（白字 2.1:1 / 深字 8.7:1）。
     */
    static int onColor(int bg) {
        int darkInk = 0xFF10161C;
        int white = 0xFFFFFFFF;
        return Ui.contrast(bg, darkInk) > Ui.contrast(bg, white) ? darkInk : white;
    }

    // ---- 绘制 ----

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float d = depthPx;
        float s = sink * d;
        float r = Math.min(radiusPx, Math.min(w, h - d) / 2f);
        boolean enabled = isEnabled();
        // 2.19：禁用 = 面混入 60% 页面底色 + 文字 α45% + 厚边压平到 0（不再只是变薄）
        float flat = enabled ? 1f : 0f;

        if (d > 0f && flat > 0f) {
            pShadow.setColor(shadowColor());
            c.drawRoundRect(new RectF(0, d * flat, w, h), r, r, pShadow);
        }

        pFace.setColor(enabled ? (sink > 0.02f ? pressedColor() : faceColor())
                : Ui.mix(faceColor(), theme.bg, 0.60f));
        pFace.setAlpha(255);
        c.drawRoundRect(new RectF(0, s, w, h - d * flat + s), r, r, pFace);

        if (loading) {
            // 2.19：18dp 旋转指示器（与文字同色），不绘制文字
            pSpin.setStyle(Paint.Style.STROKE);
            pSpin.setStrokeWidth(dp(2));
            pSpin.setStrokeCap(Paint.Cap.ROUND);
            pSpin.setColor(getCurrentTextColor());
            float cx = w / 2f, cy = h / 2f + s;
            float rad = dp(9);
            c.save();
            c.rotate(spin, cx, cy);
            c.drawArc(new RectF(cx - rad, cy - rad, cx + rad, cy + rad), -90f, 250f, false, pSpin);
            c.restore();
            return;
        }

        int alpha = getCurrentTextColor() >>> 24;
        if (alpha == 0) return;
        int oldAlpha = getPaint().getAlpha();
        if (!enabled) getPaint().setAlpha(oldAlpha * 45 / 100);
        c.save();
        c.translate(0, s);
        super.onDraw(c);
        c.restore();
        if (!enabled) getPaint().setAlpha(oldAlpha);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        invalidate();
    }

    // ---- 按压动效 ----

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (loading) return true; // 2.19：加载中拦截点击（不触发 super.onTouchEvent → 无 click）
        int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        if (action == MotionEvent.ACTION_DOWN) {
            if (isEnabled()) {
                cancelAnim();
                pressActive = true;
                downX = e.getX();
                downY = e.getY();
                sinkTo(1f, Motion.PRESS_MS);
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            // 2.18.1：手指滑出按钮 / 超过 touchSlop → 取消按压并回弹（滚动列表时按钮不「粘住」）
            if (pressActive && (Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop
                    || e.getX() < 0 || e.getY() < 0 || e.getX() > getWidth() || e.getY() > getHeight())) {
                pressActive = false;
                cancelAnim();
                sinkTo(0f, 120);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (pressActive) {
                pressActive = false;
                if (isEnabled()) {
                    cancelAnim();
                    release();
                } else {
                    sink = 0f;
                    invalidate();
                }
            } else if (action == MotionEvent.ACTION_CANCEL && sink != 0f) {
                cancelAnim();
                sinkTo(0f, 120);
            }
        }
        return super.onTouchEvent(e);
    }

    /**
     * 2.18.1：触感反馈移到真正点击成功时（performClick）——滚动取消、滑出不再无辜震动；
     * 也避免调用方在 onClick 里再手动震一次造成「双震」。
     */
    @Override
    public boolean performClick() {
        if (loading) return false;
        try {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Throwable ignored) {
        }
        return super.performClick();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnim();
        pressActive = false;
        if (loadingAnim != null) {
            loadingAnim.cancel();
            loadingAnim = null;
        }
        if (pulseAnim != null) {
            pulseAnim.cancel();
            pulseAnim = null;
        }
        super.onDetachedFromWindow();
    }

    private void cancelAnim() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    /** 按下：90ms 内下沉到 1（ease-out，一按就有）。 */
    private void sinkTo(final float target, int ms) {
        final float from = sink;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(ms);
        anim.setInterpolator(new DecelerateInterpolator(2f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float t = a.getAnimatedFraction();
                sink = from + (target - from) * Motion.easeOutCubic(t);
                invalidate();
            }
        });
        anim.start();
    }

    /** 松手：260ms 弹簧回弹（轻微过冲，最多向上弹 12% 的厚底高度）。 */
    private void release() {
        final float from = sink;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(Motion.RELEASE_MS);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float t = a.getAnimatedFraction();
                // 1 - easeOutBack(t) ：从 1 出发，越过 0 一点再回到 0
                float k = 1f - Motion.easeOutBack(t, 1.15f);
                sink = from * k;
                if (t >= 1f) sink = 0f;
                invalidate();
            }
        });
        anim.start();
    }

    /**
     * 状态变化时的微弹：文字变了才弹一下（1 → 1.045 → 1），提示「状态已切换」。
     * 用在「开始模拟 ↔ 暂停 ↔ 继续」「已收藏」等文案变化处。
     */
    public void pulse() {
        if (pulseAnim != null) pulseAnim.cancel();
        final float base = 1f;
        pulseAnim = ValueAnimator.ofFloat(0f, 1f);
        pulseAnim.setDuration(Motion.PULSE_MS);
        pulseAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float t = a.getAnimatedFraction();
                float s = 1f + 0.045f * (float) Math.sin(Math.PI * Motion.easeOutCubic(t));
                setScaleX(base * s);
                setScaleY(base * s);
                if (t >= 1f) {
                    setScaleX(1f);
                    setScaleY(1f);
                }
            }
        });
        pulseAnim.start();
    }

    /** 文字变化 + 微弹的组合：只有内容真的变了才触发动画。 */
    public void setLabelAnimated(CharSequence s) {
        CharSequence old = getText();
        String ns = s == null ? "" : s.toString();
        if (old != null && ns.contentEquals(old)) return;
        setText(ns);
        pulse();
    }

    private int dp(int v) {
        return Ui.dp(getContext(), v);
    }
}
