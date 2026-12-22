package com.self.mockloc;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.Toast;

import java.util.Locale;

/**
 * 悬浮摇杆。
 *
 * 结构自上而下：拖动把手 / 摇杆圆盘 / 锁定按钮。
 * - 按住把手（顶部 48dp 命中区）拖动可更换悬浮窗位置；
 * - 圆盘内滑动决定方向与速度，松手立即归零，摇杆头 240ms 弹簧回中；
 * - 点锁定按钮保持最后的方向与速度继续移动，再点解除。
 *
 * 2.19：命中区放大到 48dp（把手 / 锁定按钮）、圆盘命中半径 +8dp（圆盘外角落不再 emit）、
 * 锁定后摇杆头钉在 72% 半径、外圈橙环一次落定、触感与读屏状态同步更新。
 */
public class JoystickView extends View {

    public interface OnMove {
        void onMove(float bearing, float speed);
    }

    /** 拖窗把手命中区高度（视觉仍是居中 48×6dp 胶囊）。 */
    public static final float HANDLE_DP = 48f;
    public static final float STICK_DP = 150f;
    /** 锁定按钮命中区高度（视觉面 40dp + 3dp 厚底）。 */
    public static final float BUTTON_DP = 48f;
    public static final float TOTAL_DP = HANDLE_DP + STICK_DP + BUTTON_DP;

    /** 圆盘在 150dp 盘内缩 5dp → r=70dp。 */
    private static final float DISC_INSET_DP = 5f;
    /** 圆盘命中半径在可视半径外再放宽 8dp。 */
    public static final float HIT_SLOP_DP = 8f;
    /** 锁定后摇杆头停在半径的 72% 处。 */
    public static final float LOCK_PIN_FACTOR = 0.72f;

    /** 松手 / 解锁后摇杆头回中的弹簧（240ms，约 2% 过冲）。 */
    public static final int RETURN_MS = 240;
    private static final float RETURN_OMEGA = 26f;
    private static final float RETURN_ZETA = 0.78f;
    /** 摇杆头「拿起」生长：半径 ×1.12、投影下偏 2.5→4.5dp。 */
    private static final int GROW_IN_MS = 110;
    private static final int GROW_OUT_MS = 160;
    /** 锁定按钮下沉 / 回弹。 */
    private static final int SINK_IN_MS = 90;
    private static final int SINK_OUT_MS = 220;
    private static final float BUTTON_FACE_DP = 40f;
    private static final float BUTTON_DEPTH_DP = 3f;
    private static final float BUTTON_WIDTH_DP = 124f;
    private static final float BUTTON_RADIUS_DP = 17f;
    /** 把手按下淡入。 */
    private static final int HANDLE_IN_MS = 100;
    /** 锁定橙环落定：300ms，alpha 0.4 → 1，不做常驻呼吸。 */
    private static final int RING_MS = 300;
    private static final float RING_ALPHA_FROM = 0.4f;

    // API 34 的 GESTURE_START / GESTURE_END：编译用的 android-13 jar 里还没有这两个常量，写字面量并做版本守卫。
    private static final int HAPTIC_GESTURE_START = 7;
    private static final int HAPTIC_GESTURE_END = 8;

    private final Paint pBase = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pKnob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pHandle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBtnOff = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBtnOn = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pKnobShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pHandleShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pPanelShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pRingFlash = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float centerX, centerY, radius;
    private float knobX, knobY, knobR;
    private float maxSpeed = 5f;

    private OnMove callback;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private int lpStartX, lpStartY;
    private float downRawX, downRawY;

    private boolean locked;
    private float lastBearing, lastSpeed;
    private boolean draggingWindow;
    private float dragLastX, dragLastY;

    // 2.14：摇杆材质与动效。只做高频操作的轻量反馈（按下即时生效、松手即归位）。
    private static final int C_BLUE_DEEP = 0xFF1B5FD8;
    private static final int C_BLUE = 0xFF2F6FED;
    private static final int C_GREEN = 0xFF1E9E58;
    private static final int C_GREEN_DEEP = 0xFF14783F;
    private static final int C_ORANGE = 0xFFE58500;
    private static final int C_ORANGE_DEEP = 0xFF9A5A06;
    private float knobGrow;      // 0=常态，1=按下/拖动中（摇杆头略放大，表示"抓到了"）
    private float btnSink;       // 0=常态，1=锁定按钮按下（厚底被压扁）
    private float handleHot;     // 0=把手常态 alpha 0.6，1=按下/拖动中 alpha 1.0
    private float lockRingAlpha; // 锁定橙环 alpha（0.4→1 一次落定；未锁 0）
    private long downAt = -1L;
    private boolean inButton;    // 按下时是否落在锁定按钮上
    private boolean inStick;     // 按下时是否落在摇杆圆盘命中区内

    private ValueAnimator growAnim, sinkAnim, handleAnim, knobAnim, ringAnim;

    public JoystickView(Context c) {
        super(c);
        // 2.14 材质转译：
        //  - 圆盘：半透明「玻璃」底 + 中心略亮的径向渐变，比纯色白片更像 iOS 的毛玻璃控件；
        //  - 外圈：1.5dp 亮描边 + 内圈刻度环；锁定环用与主页一致的橙色；
        //  - 摇杆头：蓝色球面（径向高光）+ 深蓝柔边投影，按下略放大；
        //  - 把手：胶囊形拖拽条带细描边；
        //  - 锁定按钮：厚底 3D 胶囊（与 Press3DView 同一套语言），未锁=蓝、已锁=琥珀橙。
        pBase.setStyle(Paint.Style.FILL);
        pBase.setColor(0xE8FFFFFF);
        pRing.setStyle(Paint.Style.STROKE);
        pRing.setStrokeWidth(dp(1.5f));
        pRing.setColor(0x29000000);
        pKnob.setStyle(Paint.Style.FILL);
        pKnob.setColor(C_BLUE);
        pHandle.setStyle(Paint.Style.FILL);
        pHandle.setColor(0xD9FFFFFF);
        pBtnOff.setStyle(Paint.Style.FILL);
        pBtnOff.setColor(C_BLUE_DEEP);
        pBtnOn.setStyle(Paint.Style.FILL);
        pBtnOn.setColor(C_ORANGE_DEEP);
        pText.setColor(0xFFFFFFFF);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(dp(13));
        pText.setFakeBoldText(true);
        pKnobShadow.setStyle(Paint.Style.FILL);
        pKnobShadow.setColor(0x5510192B);
        pHandleShadow.setStyle(Paint.Style.FILL);
        pHandleShadow.setColor(0x22000000);
        pPanelShadow.setStyle(Paint.Style.FILL);
        pPanelShadow.setColor(0x33000000);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        // 2.19 读屏：自绘控件也要让 TalkBack 能聚焦并读出当前状态。
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setFocusable(true);
        refreshContentDescription();
    }

    public void setCallback(OnMove cb) {
        callback = cb;
    }

    /** 控件自己持有窗口参数，拖动时直接更新，避免跨层传递位移产生偏差。 */
    public void attachWindow(WindowManager w, WindowManager.LayoutParams params) {
        wm = w;
        lp = params;
    }

    public void setMaxSpeed(float v) {
        maxSpeed = Math.max(0.5f, v);
    }

    /**
     * 停止模拟时清掉锁定状态，避免下次进来还在走。
     * 2.19：解锁后摇杆头 240ms 弹簧回中；本方法静默（不触感、不 Toast）。
     */
    public void unlock() {
        if (!locked) return;
        setLocked(false);
        emit(0f, 0f);
        animateKnobReturn();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        centerX = w / 2f;
        centerY = dp(HANDLE_DP) + dp(STICK_DP) / 2f;
        radius = dp(STICK_DP) / 2f - dp(DISC_INSET_DP);
        knobR = radius * 0.34f;
        resetKnob();
    }

    @Override
    protected void onDraw(Canvas c) {
        final float S = dp(1f);
        // ---- 拖动把手：胶囊 + 下方投影；按下时 alpha 0.6→1.0 ----
        float hot = 0.6f + 0.4f * handleHot;
        RectF handle = new RectF(centerX - 24 * S, 8 * S, centerX + 24 * S, 14 * S);
        pHandleShadow.setColor(withAlpha(0x22000000, hot));
        c.drawRoundRect(new RectF(handle.left, handle.top + 2 * S, handle.right, handle.bottom + 2 * S),
                3 * S, 3 * S, pHandleShadow);
        pHandle.setColor(withAlpha(0xD9FFFFFF, hot));
        c.drawRoundRect(handle, 3 * S, 3 * S, pHandle);
        pHandle.setColor(0xD9FFFFFF);

        // ---- 圆盘：柔边投影 + 玻璃径向渐变 + 描边 + 刻度环 ----
        pPanelShadow.setColor(0x33000000);
        c.drawCircle(centerX, centerY + 3 * S, radius + 2 * S, pPanelShadow);
        pBase.setShader(new RadialGradient(centerX, centerY - radius * 0.25f, radius * 1.25f,
                new int[]{0xF2FFFFFF, 0xD9F2F6FC, 0x8CFFFFFF},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(centerX, centerY, radius, pBase);
        pBase.setShader(null);
        // 顶部高光弧（只画上半圈，给一点玻璃质感）
        pRingFlash.setStyle(Paint.Style.STROKE);
        pRingFlash.setStrokeWidth(2 * S);
        pRingFlash.setColor(0xCCFFFFFF);
        c.drawArc(new RectF(centerX - radius + 6 * S, centerY - radius + 6 * S,
                centerX + radius - 6 * S, centerY + radius - 6 * S), 205f, 130f, false, pRingFlash);
        // 外描边与内刻度环
        c.drawCircle(centerX, centerY, radius, pRing);
        c.drawCircle(centerX, centerY, radius * 0.55f, pRing);
        // 8 向刻度点（很淡，帮助判断方向）
        pRing.setStyle(Paint.Style.FILL);
        pRing.setColor(0x1F000000);
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(i * 45);
            c.drawCircle(centerX + (float) Math.sin(a) * radius * 0.775f,
                    centerY - (float) Math.cos(a) * radius * 0.775f, 1.6f * S, pRing);
        }
        pRing.setStyle(Paint.Style.STROKE);
        pRing.setStrokeWidth(1.5f * S);
        pRing.setColor(0x29000000);

        // ---- 锁定橙环：3dp、r+4dp；进入锁定时 alpha 0.4→1 一次 300ms 落定，不常驻呼吸 ----
        if (locked) {
            pRingFlash.setStyle(Paint.Style.STROKE);
            pRingFlash.setStrokeWidth(3 * S);
            pRingFlash.setColor(withAlpha(C_ORANGE, lockRingAlpha));
            c.drawCircle(centerX, centerY, radius + 4 * S, pRingFlash);
        }

        // ---- 摇杆头：投影 + 球面渐变 + 顶部高光；按下/拖动中略放大 ----
        float r = knobR * (1f + 0.12f * knobGrow);
        pKnobShadow.setColor(0x5010192B);
        c.drawCircle(knobX, knobY + 2.5f * S + 2f * S * knobGrow, r + 1f * S, pKnobShadow);
        pKnob.setShader(new RadialGradient(knobX - r * 0.32f, knobY - r * 0.38f, r * 1.9f,
                new int[]{0xFF8FB6FF, 0xFF3A7BF5, C_BLUE, C_BLUE_DEEP},
                new float[]{0f, 0.34f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(knobX, knobY, r, pKnob);
        pKnob.setShader(null);
        pRingFlash.setStyle(Paint.Style.STROKE);
        pRingFlash.setStrokeWidth(1.5f * S);
        pRingFlash.setColor(0x99FFFFFF);
        c.drawCircle(knobX, knobY, r - 1.5f * S, pRingFlash);
        // 球面高光小点
        pHandle.setColor(0x80FFFFFF);
        c.drawCircle(knobX - r * 0.34f, knobY - r * 0.38f, r * 0.20f, pHandle);
        pHandle.setColor(0xD9FFFFFF);

        // ---- 锁定按钮：命中区 48dp（y > h-48dp），视觉面 40dp + 3dp 厚底，宽 124dp，r=17dp ----
        float depth = BUTTON_DEPTH_DP * S;
        float btnTop = getHeight() - dp(BUTTON_DP) + 3f * S;
        float btnBottom = btnTop + BUTTON_FACE_DP * S;
        RectF btn = new RectF(centerX - BUTTON_WIDTH_DP * 0.5f * S, btnTop,
                centerX + BUTTON_WIDTH_DP * 0.5f * S, btnBottom);
        float br = BUTTON_RADIUS_DP * S;
        float sink = btnSink * depth;
        // 厚底：未锁 C_BLUE_DEEP(#1B5FD8)，已锁 C_ORANGE_DEEP(#9A5A06)
        pPanelShadow.setColor(locked ? C_ORANGE_DEEP : C_BLUE_DEEP);
        c.drawRoundRect(new RectF(btn.left, btn.top + depth + sink, btn.right, btn.bottom + depth + sink),
                br, br, pPanelShadow);
        // 按钮面：未锁 C_BLUE(#2F6FED)，已锁 C_ORANGE(#E58500)
        Paint face = locked ? pBtnOn : pBtnOff;
        face.setColor(locked ? C_ORANGE : C_BLUE);
        c.drawRoundRect(new RectF(btn.left, btn.top + sink, btn.right, btn.bottom + sink),
                br, br, face);
        String label = locked ? "已锁定 · 点此解除" : "锁定方向";
        float ty = btn.centerY() + sink - (pText.ascent() + pText.descent()) / 2f;
        // 已锁：橙面上用深墨（Press3DView.onColor 对比度选色，6.98:1）；未锁：白字（4.55:1）
        pText.setColor(locked ? Press3DView.onColor(C_ORANGE) : 0xFFFFFFFF);
        // 已锁文案 8 个汉字更宽，右移 4dp 给左侧圆点让位，避免圆点压在「已」字上
        c.drawText(label, centerX + (locked ? 4f * S : 0f), ty, pText);
        // 小锁点：左侧一个 6dp 圆点（未锁=白色 50%，已锁=白色实心）
        pText.setColor(locked ? 0xFFFFFFFF : 0x88FFFFFF);
        c.drawCircle(centerX - (locked ? 55f : 50f) * S, btn.centerY() + sink, 3f * S, pText);
        pText.setColor(0xFFFFFFFF);
    }

    private boolean inLockButton(float y) {
        return y > getHeight() - dp(BUTTON_DP);
    }

    private boolean inDisc(float x, float y) {
        float dx = x - centerX, dy = y - centerY;
        return Math.hypot(dx, dy) <= radius + dp(HIT_SLOP_DP);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downAt = SystemClock.uptimeMillis();
                inButton = false;
                inStick = false;
                draggingWindow = false;
                if (y < dp(HANDLE_DP)) {
                    // 拖窗把手命中区：顶部 48dp 整行
                    if (wm == null || lp == null) return false;
                    draggingWindow = true;
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    lpStartX = lp.x;
                    lpStartY = lp.y;
                    animateHandle(1f, HANDLE_IN_MS);
                    hapticGestureStart();
                    return true;
                }
                if (inLockButton(y)) {
                    // 命中区 48dp；按下下沉 3dp（90ms），松手回弹并触发锁定/解除
                    inButton = true;
                    animateSink(1f, SINK_IN_MS);
                    return true;
                }
                if (inDisc(x, y)) {
                    // 圆盘命中半径 = r + 8dp；圆盘外角落忽略（不 emit、不移动 knob、不解锁）
                    inStick = true;
                    animateGrow(1f, GROW_IN_MS);
                    hapticGestureStart();
                    if (locked) {
                        // 手动推杆即接管，自动解除锁定（解锁触感 VIRTUAL_KEY）
                        setLocked(false);
                        haptic(HapticFeedbackConstants.VIRTUAL_KEY);
                    }
                    trackStick(x, y);
                    return true;
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (draggingWindow) {
                    // 用按下点到当前点的总位移，配合按下时的窗口位置，避免累积误差
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    // gravity 是右下角：x 从右往左算、y 从下往上算，位移方向取反
                    lp.x = lpStartX - (int) dx;
                    lp.y = lpStartY - (int) dy;
                    clampLp();
                    try {
                        wm.updateViewLayout(this, lp);
                    } catch (Throwable ignored) {
                    }
                    return true;
                }
                if (inButton) {
                    // 手指滑出按钮范围就弹起，滑回再按下——和系统按钮一致的可取消语义
                    boolean over = inLockButton(y);
                    if (!over && btnSink > 0.5f) animateSink(0f, 120);
                    else if (over && btnSink < 0.5f) animateSink(1f, SINK_IN_MS);
                    return true;
                }
                if (inStick && !locked) trackStick(x, y);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean cancelled = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
                if (draggingWindow) {
                    draggingWindow = false;
                    animateHandle(0f, GROW_OUT_MS);
                    if (!cancelled) hapticGestureEnd();
                    return true;
                }
                if (inButton) {
                    inButton = false;
                    animateSink(0f, SINK_OUT_MS);
                    // 只有松开时手指还在按钮上才算一次点击（可取消）
                    if (!cancelled && inLockButton(y)) {
                        toggleLock();
                    }
                    return true;
                }
                if (inStick) {
                    inStick = false;
                    animateGrow(0f, GROW_OUT_MS);
                    if (locked) {
                        emit(lastBearing, lastSpeed);
                    } else {
                        // 先立即停（emit(0,0)），再让摇杆头 240ms 弹簧回中；不等动画
                        emit(0f, 0f);
                        animateKnobReturn();
                        invalidate();
                    }
                    return true;
                }
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    // ---- 2.19 状态动效（可打断；减弱动效时直接落到终态；onDetachedFromWindow 全部释放） ----

    private void animateGrow(final float target, int ms) {
        if (growAnim != null) {
            ValueAnimator old = growAnim;
            growAnim = null;
            old.cancel();
        }
        if (MotionUtil.reduceMotion(getContext())) {
            knobGrow = target;
            invalidate();
            return;
        }
        final float from = knobGrow;
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (growAnim != an) return;
                float t = an.getAnimatedFraction();
                knobGrow = from + (target - from) * Motion.easeOutCubic(t);
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (growAnim == a) {
                    knobGrow = target;
                    growAnim = null;
                    invalidate();
                }
            }
        });
        growAnim = a;
        a.start();
    }

    private void animateSink(final float target, int ms) {
        if (sinkAnim != null) {
            ValueAnimator old = sinkAnim;
            sinkAnim = null;
            old.cancel();
        }
        if (MotionUtil.reduceMotion(getContext())) {
            btnSink = target;
            invalidate();
            return;
        }
        final float from = btnSink;
        final boolean release = target < from; // 松手回弹走 spring（220ms，轻微过冲）
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (sinkAnim != an) return;
                float t = an.getAnimatedFraction();
                float k;
                if (release) {
                    k = Motion.spring(t * (SINK_OUT_MS / 1000f), RETURN_OMEGA, RETURN_ZETA);
                } else {
                    k = Motion.easeOutCubic(t);
                }
                float v = from + (target - from) * k;
                btnSink = Math.max(0f, Math.min(1f, v));
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (sinkAnim == a) {
                    btnSink = target;
                    sinkAnim = null;
                    invalidate();
                }
            }
        });
        sinkAnim = a;
        a.start();
    }

    private void animateHandle(final float target, int ms) {
        if (handleAnim != null) {
            ValueAnimator old = handleAnim;
            handleAnim = null;
            old.cancel();
        }
        if (MotionUtil.reduceMotion(getContext())) {
            handleHot = target;
            invalidate();
            return;
        }
        final float from = handleHot;
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (handleAnim != an) return;
                handleHot = from + (target - from) * Motion.easeOutCubic(an.getAnimatedFraction());
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (handleAnim == a) {
                    handleHot = target;
                    handleAnim = null;
                    invalidate();
                }
            }
        });
        handleAnim = a;
        a.start();
    }

    private void animateRing(final float target, int ms) {
        if (ringAnim != null) {
            ValueAnimator old = ringAnim;
            ringAnim = null;
            old.cancel();
        }
        if (MotionUtil.reduceMotion(getContext())) {
            lockRingAlpha = target;
            invalidate();
            return;
        }
        final float from = lockRingAlpha;
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (ringAnim != an) return;
                lockRingAlpha = from + (target - from) * Motion.easeOutCubic(an.getAnimatedFraction());
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (ringAnim == a) {
                    lockRingAlpha = target;
                    ringAnim = null;
                    invalidate();
                }
            }
        });
        ringAnim = a;
        a.start();
    }

    /** 摇杆头从当前位置 240ms 弹簧回中（Motion.spring(t, 26, 0.78)）；reduceMotion 直接居中。 */
    private void animateKnobReturn() {
        if (knobAnim != null) {
            ValueAnimator old = knobAnim;
            knobAnim = null;
            old.cancel();
        }
        final float sx = knobX, sy = knobY;
        final float dx = sx - centerX, dy = sy - centerY;
        if (MotionUtil.reduceMotion(getContext()) || (Math.abs(dx) < 0.01f && Math.abs(dy) < 0.01f)) {
            knobX = centerX;
            knobY = centerY;
            invalidate();
            return;
        }
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(RETURN_MS);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (knobAnim != an) return;
                float tSec = an.getAnimatedFraction() * (RETURN_MS / 1000f);
                float k = Motion.spring(tSec, RETURN_OMEGA, RETURN_ZETA);
                knobX = centerX + dx * (1f - k);
                knobY = centerY + dy * (1f - k);
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (knobAnim == a) {
                    knobX = centerX;
                    knobY = centerY;
                    knobAnim = null;
                    invalidate();
                }
            }
        });
        knobAnim = a;
        a.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (growAnim != null) {
            ValueAnimator a = growAnim;
            growAnim = null;
            a.cancel();
        }
        if (sinkAnim != null) {
            ValueAnimator a = sinkAnim;
            sinkAnim = null;
            a.cancel();
        }
        if (handleAnim != null) {
            ValueAnimator a = handleAnim;
            handleAnim = null;
            a.cancel();
        }
        if (knobAnim != null) {
            ValueAnimator a = knobAnim;
            knobAnim = null;
            a.cancel();
        }
        if (ringAnim != null) {
            ValueAnimator a = ringAnim;
            ringAnim = null;
            a.cancel();
        }
        draggingWindow = false;
        inStick = false;
        inButton = false;
        super.onDetachedFromWindow();
    }

    private void trackStick(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        double dist = Math.hypot(dx, dy);
        if (dist > radius) {
            dx = (float) (dx / dist * radius);
            dy = (float) (dy / dist * radius);
            dist = radius;
        }
        // 手势控制中：若回中动画还在跑先停掉，knob 直接跟手（不插值，保精度）
        if (knobAnim != null) {
            ValueAnimator old = knobAnim;
            knobAnim = null;
            old.cancel();
        }
        knobX = centerX + dx;
        knobY = centerY + dy;
        invalidate();

        if (dist < dp(6)) {
            lastSpeed = 0f;
            emit(0f, 0f);
            return;
        }
        double deg = Math.toDegrees(Math.atan2(dx, -dy));
        if (deg < 0) deg += 360;
        lastBearing = (float) deg;
        lastSpeed = (float) (dist / radius) * maxSpeed;
        emit(lastBearing, lastSpeed);
    }

    private void toggleLock() {
        if (!locked) {
            // 2.16：还没拖过圆盘就点锁定，不要默认朝北自己走起来；先提示选方向，保持未锁定。
            // 2.19：失败给 REJECT 触感（API29 回退 LONG_PRESS），不再发成功震。
            if (lastSpeed < 0.05f) {
                haptic(hapticReject());
                Toast.makeText(getContext(), "先拖动圆盘选个方向，再点锁定",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (knobAnim != null) {
                ValueAnimator old = knobAnim;
                knobAnim = null;
                old.cancel();
            }
            double rad = Math.toRadians(lastBearing);
            knobX = centerX + (float) (Math.sin(rad) * radius * LOCK_PIN_FACTOR);
            knobY = centerY - (float) (Math.cos(rad) * radius * LOCK_PIN_FACTOR);
            setLocked(true);
            haptic(hapticConfirm()); // 锁定成功：CONFIRM（API30+），API29 用 LONG_PRESS
            emit(lastBearing, lastSpeed);
            invalidate();
        } else {
            // 解锁：VIRTUAL_KEY；摇杆头 240ms 弹簧回中，随后 emit(0,0) 停
            setLocked(false);
            haptic(HapticFeedbackConstants.VIRTUAL_KEY);
            emit(0f, 0f);
            animateKnobReturn();
            invalidate();
        }
    }

    /** 锁定状态迁移（不改 knob 位置）：维护橙环落定动画与读屏描述。 */
    private void setLocked(boolean v) {
        if (locked == v) return;
        locked = v;
        if (locked) {
            lockRingAlpha = RING_ALPHA_FROM;
            animateRing(1f, RING_MS);
        } else {
            if (ringAnim != null) {
                ValueAnimator old = ringAnim;
                ringAnim = null;
                old.cancel();
            }
            lockRingAlpha = 0f;
        }
        refreshContentDescription();
        invalidate();
    }

    /** 读屏状态：未锁定给操作提示；已锁定读方向 + 速度 + 如何解除。 */
    private void refreshContentDescription() {
        CharSequence d;
        if (locked) {
            int deg = Math.round(lastBearing) % 360;
            if (deg < 0) deg += 360;
            d = "已锁定，方向" + directionName(lastBearing) + " " + deg + "°，速度 "
                    + String.format(Locale.US, "%.1f", lastSpeed)
                    + " 米/秒，再次点击锁定按钮解除";
        } else {
            d = "悬浮摇杆，未锁定，拖动圆盘控制方向";
        }
        CharSequence old = getContentDescription();
        if (old == null || !d.toString().contentEquals(old)) {
            setContentDescription(d);
        }
    }

    private static String directionName(float bearing) {
        float b = bearing % 360f;
        if (b < 0) b += 360f;
        int idx = Math.round(b / 45f) % 8;
        switch (idx) {
            case 0: return "北";
            case 1: return "东北";
            case 2: return "东";
            case 3: return "东南";
            case 4: return "南";
            case 5: return "西南";
            case 6: return "西";
            default: return "西北";
        }
    }

    private void haptic(int constant) {
        try {
            performHapticFeedback(constant);
        } catch (Throwable ignored) {
        }
    }

    /** 锁定成功：CONFIRM（API 30+），API 29 回退 LONG_PRESS。 */
    private static int hapticConfirm() {
        return Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS;
    }

    /** 未拖先锁：REJECT（API 30+），API 29 回退 LONG_PRESS。 */
    private static int hapticReject() {
        return Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS;
    }

    /** GESTURE_START 仅 API 34+ 有；低版本不发。 */
    private void hapticGestureStart() {
        if (Build.VERSION.SDK_INT >= 34) haptic(HAPTIC_GESTURE_START);
    }

    /** GESTURE_END 仅 API 34+ 有；低版本不发。 */
    private void hapticGestureEnd() {
        if (Build.VERSION.SDK_INT >= 34) haptic(HAPTIC_GESTURE_END);
    }

    private void clampLp() {
        if (lp == null) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int maxX = Math.max(0, dm.widthPixels - lp.width);
        int maxY = Math.max(0, dm.heightPixels - lp.height);
        if (lp.x < 0) lp.x = 0;
        if (lp.y < 0) lp.y = 0;
        if (lp.x > maxX) lp.x = maxX;
        if (lp.y > maxY) lp.y = maxY;
    }

    private void resetKnob() {
        if (knobAnim != null) {
            ValueAnimator old = knobAnim;
            knobAnim = null;
            old.cancel();
        }
        knobX = centerX;
        knobY = centerY;
    }

    private void emit(float bearing, float speed) {
        if (callback != null) callback.onMove(bearing, speed);
    }

    private static int withAlpha(int color, float alpha) {
        float a = Math.max(0f, Math.min(1f, alpha));
        return (color & 0x00FFFFFF) | (Math.round(a * 255f) << 24);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    /** 悬浮窗参数：默认右下角（宽 150dp、高 246dp），可拖动。 */
    public static WindowManager.LayoutParams lp(Context c) {
        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                Ui.dp(c, STICK_DP), Ui.dp(c, TOTAL_DP), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.END;
        p.x = Ui.dp(c, 16);
        p.y = Ui.dp(c, 300);
        return p;
    }
}
