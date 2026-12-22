package com.self.mockloc;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;

/**
 * 悬浮状态条：覆盖在目标应用上方，显示已走距离、用时、配速。
 * 整条可拖动，避免挡住地图关键区域。
 *
 * <p>2.14 美工/动效升级：
 * <ul>
 *   <li>外观：深色半透明「Liquid Glass」胶囊——上亮下暗的渐变底 + 1dp 高光描边 +
 *       下方柔边投影 + 左侧一个随运行状态变色的状态点（运行=绿、暂停=琥珀、待机=灰）；</li>
 *   <li>层次：主数值 17sp 粗体（大数字一眼可读），副行 11sp 次级色；右侧为三段式
 *       「拖拽把手」胶囊，明确表达「可拖动」；</li>
 *   <li>兼容：仍是一个自绘 View，窗口参数 {@link #lp(Context)} 与对外方法
 *       {@link #setData(String, String)}、{@link #attachWindow} 保持不变。</li>
 * </ul>
 *
 * <p>2.19 动效补齐（study-5 §7）：
 * <ul>
 *   <li>出现：{@code onAttachedToWindow} 里 alpha 0→1 + translationY -4dp→0（180ms easeOutCubic）；</li>
 *   <li>拖动：按下 press 0→1 90ms easeOutCubic，整体 scale 1→0.98、阴影下沉 2dp；松手 160ms 回弹；
 *       超过系统 touch slop 才开始移动窗口；</li>
 *   <li>隐藏：{@link #dismiss()} 淡出 + scale→0.96（120ms）后自行 {@code wm.removeView(this)}；
 *       reduceMotion 直接移除；</li>
 *   <li>文案：主行变化时 revealAlpha 从 0 起（不再写死 0.35 跳变）、revealY 5dp→0，200ms；
 *       副行只换值不重播；全部接 reduceMotion；</li>
 *   <li>状态点：进入 run 时一次性 1.2s 光晕，之后静止（非常驻呼吸）；</li>
 *   <li>读屏：{@code contentDescription = main + "，" + sub}，内容变化才更新。</li>
 * </ul>
 * 说明：点按展开/收起（study-5 §7「点击」）需产品确认，本次未实现；点按目前无业务语义。
 */
public class FloatHud extends View {

    public static final float WIDTH_DP = 252f;
    public static final float HEIGHT_DP = 58f;

    // 与主页/摇杆同一套语义色（深色玻璃上要用更亮的档位，否则对比度不够）
    private static final int C_RUN = 0xFF4ADE80;
    private static final int C_PAUSE = 0xFFFBBF24;
    private static final int C_IDLE = 0xFF94A3B8;

    // 2.19 动效时长（ms）
    private static final int ENTER_MS = 180;
    private static final int PRESS_IN_MS = 90;
    private static final int PRESS_OUT_MS = 160;
    private static final int HIDE_MS = 120;
    private static final float ENTER_SHIFT_DP = 4f;
    private static final float PRESS_SCALE = 0.02f;   // 1 → 0.98
    private static final float HIDE_SCALE = 0.96f;
    private static final float REVEAL_Y_DP = 5f;
    private static final int TAP_SLOP_DP = 8;
    private static final int TAP_MAX_MS = 220;

    private static final TimeInterpolator EASE_OUT_CUBIC = new TimeInterpolator() {
        @Override
        public float getInterpolation(float t) {
            return Motion.easeOutCubic(t);
        }
    };

    private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pMain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pSub = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pDot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pDotHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pGrip = new Paint(Paint.ANTI_ALIAS_FLAG);

    private String main = "0.00 km";
    private String sub = "等待开始";
    private int state = 0; // 0=idle, 1=run, 2=paused

    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private boolean touchDown;       // 手指是否还按在 HUD 上
    private boolean dragging;        // 是否已超过 touch slop、真正开始拖动窗口
    private int lpStartX, lpStartY;
    private float downRawX, downRawY;
    private long downAt = 0L;

    // 动效状态
    private int dotColor = C_IDLE;
    private long pulseAt = 0L;
    private float revealY = 0f;      // 文案切换时正数=还在下方（上移入场）
    private float revealAlpha = 1f;   // 文案切换时 0→1（2.19：从 0 起，不再写死 0.35）
    private float press = 0f;         // 0=常态，1=拖动中（整体略缩放/下沉，表示"拿起了"）
    private final Path gripPath = new Path();
    private ValueAnimator pressAnim;
    private ValueAnimator revealAnim;
    private boolean dismissing;
    private boolean removed;

    public FloatHud(Context c) {
        super(c);
        pBg.setStyle(Paint.Style.FILL);
        pBg.setColor(0xE6101720);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(dp(1));
        pStroke.setColor(0x33FFFFFF);
        pShadow.setStyle(Paint.Style.FILL);
        pShadow.setColor(0x55000000);
        pMain.setColor(0xFFFFFFFF);
        pMain.setTextSize(dp(17));
        pMain.setFakeBoldText(true);
        pSub.setColor(0xFFB4BECE);
        pSub.setTextSize(dp(11));
        pGrip.setStyle(Paint.Style.FILL);
        pGrip.setColor(0x66FFFFFF);
        pDot.setStyle(Paint.Style.FILL);
        pDot.setColor(C_IDLE);
        pDotHalo.setStyle(Paint.Style.FILL);
        pDotHalo.setColor(0x33FFFFFF);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        setContentDescription(this.main + "，" + this.sub);
    }

    /**
     * 2.19：出现动效——alpha 0→1、translationY -4dp→0，180ms easeOutCubic。
     * reduceMotion 直接落到终态。不触感。
     */
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removed = false;
        if (dismissing) return;
        if (MotionUtil.reduceMotion(getContext())) {
            setAlpha(1f);
            setTranslationY(0f);
            return;
        }
        setAlpha(0f);
        setTranslationY(-dp(ENTER_SHIFT_DP));
        animate().cancel();
        animate().alpha(1f).translationY(0f)
                .setDuration(ENTER_MS)
                .setInterpolator(EASE_OUT_CUBIC)
                .start();
    }

    @Override
    protected void onDetachedFromWindow() {
        animate().cancel();
        if (pressAnim != null) {
            ValueAnimator a = pressAnim;
            pressAnim = null;
            a.cancel();
        }
        if (revealAnim != null) {
            ValueAnimator a = revealAnim;
            revealAnim = null;
            a.cancel();
        }
        touchDown = false;
        dragging = false;
        removed = true;
        super.onDetachedFromWindow();
    }

    /**
     * 2.19：隐藏动效——cancel 旧动画，alpha→0、scale→0.96（120ms easeOutCubic）后自行
     * {@code wm.removeView(this)}；reduceMotion（或尚未 attach）直接移除。
     *
     * <p>调用方（MockService.hideHud）应在调用本方法前先把 {@code hud}/{@code hudLp} 字段置空，
     * 不要直接 {@code wm.removeView(hud)}——那样会跳过淡出。重复调用幂等。
     */
    public void dismiss() {
        if (removed || dismissing) return;
        dismissing = true;
        touchDown = false;
        dragging = false;
        if (revealAnim != null) {
            ValueAnimator a = revealAnim;
            revealAnim = null;
            a.cancel();
        }
        if (pressAnim != null) {
            ValueAnimator a = pressAnim;
            pressAnim = null;
            a.cancel();
        }
        animate().cancel();
        if (MotionUtil.reduceMotion(getContext()) || !isAttachedToWindow()) {
            removeSelf();
            return;
        }
        animate().alpha(0f).scaleX(HIDE_SCALE).scaleY(HIDE_SCALE)
                .setDuration(HIDE_MS)
                .setInterpolator(EASE_OUT_CUBIC)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        removeSelf();
                    }
                })
                .start();
    }

    private void removeSelf() {
        if (removed) return;
        removed = true;
        try {
            if (wm != null) wm.removeView(this);
        } catch (Throwable ignored) {
        }
    }

    public void setData(String main, String sub) {
        if (main == null) main = "";
        if (sub == null) sub = "";
        String newMain = main, newSub = sub;
        // 状态由 MockService 拼进主行：暂停时以 "已暂停 · " 开头，其余有耗时/配速即视为运行中。
        int newState = newMain.startsWith("已暂停") ? 2
                : ((newSub.contains("用时") || newSub.contains("配速")) ? 1 : 0);
        if (newMain.equals(this.main) && newSub.equals(this.sub) && newState == this.state) return;
        boolean titleChanged = !newMain.equals(this.main);
        boolean subChanged = !newSub.equals(this.sub);
        this.main = newMain;
        this.sub = newSub;
        if (newState != this.state) {
            this.state = newState;
            this.dotColor = newState == 1 ? C_RUN : (newState == 2 ? C_PAUSE : C_IDLE);
            this.pulseAt = System.currentTimeMillis();
        } else if (titleChanged) {
            this.pulseAt = System.currentTimeMillis();
        }
        // 读屏：内容变了才更新（主 + 副）
        if (titleChanged || subChanged) {
            setContentDescription(newMain + "，" + newSub);
        }
        // 2.19：只有主行变化才重播「淡入上移」；副行只换值不重播；reduceMotion 直接终态
        if (titleChanged) {
            cancelReveal();
            if (MotionUtil.reduceMotion(getContext())) {
                revealAlpha = 1f;
                revealY = 0f;
            } else {
                revealAlpha = 0f;
                revealY = dp(REVEAL_Y_DP);
                startReveal();
            }
        }
        invalidate();
    }

    private void cancelReveal() {
        if (revealAnim != null) {
            ValueAnimator a = revealAnim;
            revealAnim = null;
            a.cancel();
        }
    }

    /** 文案切换：revealAlpha 0→1、revealY 5dp→0，Motion.FADE_MS(200) easeOutCubic。 */
    private void startReveal() {
        final float startY = dp(REVEAL_Y_DP);
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(Motion.FADE_MS);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (revealAnim != an) return;
                float e = Motion.easeOutCubic(an.getAnimatedFraction());
                revealAlpha = e;
                revealY = startY * (1f - e);
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (revealAnim == a) {
                    revealAlpha = 1f;
                    revealY = 0f;
                    revealAnim = null;
                    invalidate();
                }
            }
        });
        revealAnim = a;
        a.start();
    }

    /** 拖动按压：按下 0→1 90ms，松手 1→0 160ms（easeOutCubic，可打断；reduceMotion 直接落值）。 */
    private void animatePress(final float target) {
        if (pressAnim != null) {
            ValueAnimator old = pressAnim;
            pressAnim = null;
            old.cancel();
        }
        if (MotionUtil.reduceMotion(getContext())) {
            press = target;
            invalidate();
            return;
        }
        final float from = press;
        if (Math.abs(from - target) < 0.001f) {
            press = target;
            invalidate();
            return;
        }
        final int ms = target > from ? PRESS_IN_MS : PRESS_OUT_MS;
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator an) {
                if (pressAnim != an) return;
                press = from + (target - from) * Motion.easeOutCubic(an.getAnimatedFraction());
                invalidate();
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (pressAnim == a) {
                    press = target;
                    pressAnim = null;
                    invalidate();
                }
            }
        });
        pressAnim = a;
        a.start();
    }

    public void attachWindow(WindowManager w, WindowManager.LayoutParams params) {
        wm = w;
        lp = params;
    }

    @Override
    protected void onDraw(Canvas c) {
        final float S = dp(1f);
        float w = getWidth(), h = getHeight();
        float inset = 4 * S;             // 左右留白给投影
        float r = (h - inset * 2 - 4 * S) / 2f;
        RectF bg = new RectF(inset, inset, w - inset, h - inset - 4 * S);

        // 状态点：进入 run 时一次性 1.2s 光晕（以时钟推进，不需要外部 ticker），之后静止、无常驻循环；
        // 光晕从满强度线性衰减到 0，不留下肉眼可见的灰环。
        long now = System.currentTimeMillis();
        float halo = 0f;
        if (pulseAt > 0 && state == 1) {
            long dt = now - pulseAt;
            if (dt < 1200) {
                halo = 1f - dt / 1200f;
                if (halo < 0f) halo = 0f;
                postInvalidateOnAnimation();
            } else {
                pulseAt = 0;
            }
        }

        // 整体拖动时的微缩放（以中心为锚），给"拿起来了"的手感：1 → 0.98
        float scale = 1f - PRESS_SCALE * press;
        c.save();
        c.scale(scale, scale, w / 2f, h / 2f);

        // 1) 投影（柔和；按下时再下沉 2dp——"拿起来了"）
        float lift = 2f * S * press;
        pShadow.setColor(0x40000000);
        c.drawRoundRect(new RectF(bg.left + 2 * S, bg.top + 4 * S + lift, bg.right - 2 * S, bg.bottom + 5 * S + lift), r + 2 * S, r + 2 * S, pShadow);

        // 2) 玻璃底：上亮下暗的深蓝黑渐变
        pBg.setShader(new LinearGradient(0, bg.top, 0, bg.bottom,
                new int[]{0xF01B2430, 0xEB101720, 0xF20B1017},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(bg, r, r, pBg);
        pBg.setShader(null);

        // 3) 内高光 + 外描边
        pStroke.setColor(0x40FFFFFF);
        pStroke.setStrokeWidth(1 * S);
        c.drawRoundRect(new RectF(bg.left + 1 * S, bg.top + 1 * S, bg.right - 1 * S, bg.bottom - 1 * S), r - 1 * S, r - 1 * S, pStroke);
        pStroke.setColor(0x22FFFFFF);
        c.drawRoundRect(new RectF(bg.left, bg.top, bg.right, bg.bottom), r, r, pStroke);

        // 4) 左侧状态点：仅 run 一次性光晕 + 实心点
        float cx = bg.left + 20 * S;
        float cy = bg.top + bg.height() / 2f;
        if (state == 1 && halo > 0f) {
            int ha = (int) (0x40 * halo);
            pDotHalo.setColor((ha << 24) | (dotColor & 0xFFFFFF));
            c.drawCircle(cx, cy, (7.5f + 3f * halo) * S, pDotHalo);
        }
        pDot.setColor(dotColor);
        c.drawCircle(cx, cy, 4f * S, pDot);
        // 小高光，让点看起来是"亮的"
        pDot.setColor(0x88FFFFFF);
        c.drawCircle(cx - 1.2f * S, cy - 1.4f * S, 1.3f * S, pDot);

        // 5) 文案区（主行切换时从 alpha 0 淡入、上移 5dp→0）
        float tx = bg.left + 36 * S;
        int saveMainColor = pMain.getColor();
        int saveSubColor = pSub.getColor();
        pMain.setColor(withAlpha(saveMainColor, revealAlpha));
        pSub.setColor(withAlpha(saveSubColor, revealAlpha));
        // 主行基线：整体垂直居中偏上；副行贴底
        float mainBase = bg.top + bg.height() * 0.485f + revealY;
        float subBase = bg.top + bg.height() * 0.80f + revealY * 0.6f;
        c.drawText(main, tx, mainBase, pMain);
        c.drawText(sub, tx, subBase, pSub);
        pMain.setColor(saveMainColor);
        pSub.setColor(saveSubColor);

        // 6) 右侧拖拽把手：三段胶囊竖线组成的"grip"（更像 iOS 的 grabber，明确可拖）
        float gx = bg.right - 17 * S;
        float gy = cy;
        pGrip.setColor(0x59FFFFFF);
        for (int i = -1; i <= 1; i++) {
            c.drawRoundRect(new RectF(gx - 5 * S, gy + i * 4.6f * S - 1.1f * S,
                    gx + 5 * S, gy + i * 4.6f * S + 1.1f * S), 1.1f * S, 1.1f * S, pGrip);
        }
        c.restore();
    }

    private static int withAlpha(int color, float alpha) {
        int a = (int) (255 * Math.max(0f, Math.min(1f, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (wm == null || lp == null || dismissing) return false;
                touchDown = true;
                dragging = false;
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                lpStartX = lp.x;
                lpStartY = lp.y;
                downAt = SystemClock.uptimeMillis();
                // 2.19：press 0→1 用 90ms，不再瞬时跳；scale→0.98、阴影下沉在 onDraw 里由 press 驱动
                animatePress(1f);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!touchDown) return false;
                float dx = e.getRawX() - downRawX;
                float dy = e.getRawY() - downRawY;
                // 达到系统 touch slop 后才算拖动（避免轻触时窗口跟着抖）
                if (!dragging) {
                    int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                    if (Math.hypot(dx, dy) < slop) return true;
                    dragging = true;
                }
                // 1:1 跟手：用按下点到当前点的总位移，不改动画
                lp.x = (int) (lpStartX + dx);
                lp.y = (int) (lpStartY + dy);
                clamp();
                try {
                    wm.updateViewLayout(this, lp);
                } catch (Throwable ignored) {
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!touchDown) return true;
                boolean wasDrag = dragging;
                touchDown = false;
                dragging = false;
                animatePress(0f);
                if (e.getActionMasked() == MotionEvent.ACTION_UP && !wasDrag) {
                    // 点按判定：总位移 < 8dp 且按下时长 < 220ms → 视为点击。
                    // 2.19 暂不赋予点击业务语义（展开/收起需产品确认）；仅走标准 performClick。
                    float mvx = e.getRawX() - downRawX;
                    float mvy = e.getRawY() - downRawY;
                    boolean tap = Math.hypot(mvx, mvy) < dp(TAP_SLOP_DP)
                            && (SystemClock.uptimeMillis() - downAt) < TAP_MAX_MS;
                    if (tap) {
                        try {
                            performClick();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void clamp() {
        if (lp == null) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int maxX = Math.max(0, dm.widthPixels - lp.width);
        int maxY = Math.max(0, dm.heightPixels - lp.height);
        if (lp.x < 0) lp.x = 0;
        if (lp.y < 0) lp.y = 0;
        if (lp.x > maxX) lp.x = maxX;
        if (lp.y > maxY) lp.y = maxY;
    }

    public static WindowManager.LayoutParams lp(Context c) {
        int type = android.os.Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                Ui.dp(c, WIDTH_DP), Ui.dp(c, HEIGHT_DP), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
        p.x = Ui.dp(c, 12);
        p.y = Ui.dp(c, 120);
        return p;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
