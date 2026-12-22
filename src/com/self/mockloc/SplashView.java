package com.self.mockloc;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * 2.15 开启动画「罗盘校准 · 定位锁定」。
 *
 * 视觉来源：用户给的参考图——浅冷灰环境底上一枚深海军蓝玻璃圆角方形罗盘 App 图标：
 * 细线表盘环（四正位留缺口并带短刻度）+ 折纸风双色三角指针（左上白面、右下灰面、
 * 交界一道折痕阴影）+ 电光蓝玻璃轴心。
 *
 * 动画把这枚静态图标演成一段「找北」：
 * - 从系统开屏图标的位置/大小起身 → 上移放大到主视觉（easeOutBack 轻微过冲、一度微倾后摆正）；
 * - 一道玻璃高光扫过；表盘上一段亮弧从正北顺时针扫描 330°；
 * - 指针被拨动逆时针甩开，再以欠阻尼弹簧回正：越过正北回摆约 25°、再反向约 2°后收敛；
 * - 轴心锁定瞬间脉冲 + 闪光 + 辉光，两圈电光蓝定位波纹从轴心荡开；
 * - 状态行「正在校准方向…」→「定位已就绪」，标题/副标题/跳过提示依次淡入；
 * - 以轴心为圆心的圆形遮罩收缩退场，露出地图主界面。
 *
 * 全部图形用 Canvas 现场绘制（无位图、无第三方库、无字体/素材版权问题），
 * 每一帧的姿态都来自 {@link LaunchTimeline#at(int)} 这条单一时间轴。
 *
 * 交互与降级（沿用 2.15 第一版的约定）：
 * - 轻点任意处立即跳过（宁可少看这一小段动画，也不能让老用户觉得被挡住）；
 * - 系统开启「减弱动态效果」时不播位移动画，只停留一小段静态品牌终帧（REDUCED_HOLD_MS）后直接进主界面；
 * - 退场是圆形遮罩收缩，露出底下的地图主界面（不是生硬的整屏切走）。
 *
 * 2.19 重定时（study-4 §4.2 S1）：整条时间轴从 2140ms 压到 1700ms
 * （ENTRY 0–520、SPIN 160–460、SWEEP 160–820、TITLE 520–840、SUB 640–940、
 *  CALIB 600–760 / out 760–900、READY 790–1010、LOCK_AT 790、HINT 1040–1260、
 *  EXIT_AT 1300 / EXIT_MS 400、REDUCED_HOLD_MS 360），全部常量来自 {@link LaunchTimeline}；
 * 本类只把几条环境氛围曲线（背景渐变/光池/轨道环/落地投影/三点相位）按 1700/2140 等比压缩，
 * 其余绘制逻辑不变。退场进度仍通过 {@link ExitTint} 每帧回报（MainActivity 在 exit&gt;0 时叠播主界面入场）。
 */
public final class SplashView extends View {

    /** 浅冷灰环境底：顶部 / 中部 / 底部（参考图取样：上 (241,242,246) 下 (208,212,222)）。 */
    public static final int SPLASH_BG_TOP = 0xFFF4F6F9;
    public static final int SPLASH_BG_MID = 0xFFEAEDF2;
    public static final int SPLASH_BG_BOTTOM = 0xFFD8DEE8;
    /**
     * 系统开屏窗口的纯色底（= res/values 与 values-v31 的 themes.xml 里的 splash_bg）。
     * t=0 帧先铺这个纯色，再随入场渐入纵向渐变与白色光池，接棒那一帧才和系统图标画面一致、不闪色。
     */
    public static final int SPLASH_SYS_BG = 0xFFEEF1F6;
    /** 深墨蓝：标题主色（浅灰底上 ≥ 13:1）。 */
    public static final int SPLASH_INK = 0xFF0F1B2B;
    /** 副标题颜色（浅灰底上 ≥ 6:1）。 */
    public static final int SPLASH_SUBTLE = 0xFF3F4E65;
    /** 副标题 / 跳过提示 / 校准状态的不透明度。 */
    public static final float SUB_ALPHA = 1.0f;
    public static final float HINT_ALPHA = 0.92f;
    public static final float CALIB_ALPHA = 1.0f;
    /** 锁定文案与状态点的电光蓝（和轴心同色系，浅灰底上 ≥ 4.5:1）。 */
    public static final int SPLASH_READY = 0xFF085A9F;
    /** 轴心 / 波纹 / 扫描弧的电光蓝（纯图形元素，不承载正文）。 */
    public static final int BLUE_HI = 0xFF8FE0FF;
    public static final int BLUE_MAIN = 0xFF0B9DF0;
    public static final int BLUE_LO = 0xFF057FE0;
    public static final int BLUE_ACCENT = 0xFF2E9BFF;

    /**
     * t=0 接棒时罗盘 tile 的边长（dp）。
     * 真机 1220×2712 / 520dpi 实测：系统开屏图标（ic_splash_mark 164 单位 tile）外框 bbox 为 518×526px
     * （深色阈值 L<110 量得 516px 宽）。我们的玻璃 tile 取 163.5dp → T=531px，外框 bbox 实测 518×519px，
     * 宽与系统图标一致（154dp 时外框只有 487px，接棒会窄 6%）。
     */
    public static final float START_TILE_DP = 163.5f;
    /** 主视觉时罗盘 tile 的边长（dp）。 */
    public static final float FINAL_TILE_DP = 200f;
    /**
     * t=0 时 tile 中心的纵向位置（占 SplashView 高度的比例）。
     * 真机 1220×2712 / 520dpi、targetSdk 33：内容区 top=130、h=2530。逐帧量测系统开屏图标外框为
     * y[1102,1628]（中心 1365，比整屏中心 1356 低 9px——MIUI 把图标放在状态栏下区域的视觉中心）。
     * 我们的 View 从 top=130 开始 → 本地中心 1235 → 1235/2530 = 0.4881；此时 t=0 外框 y[1100,1630]，
     * 与系统图标上下各差 2px。
     */
    public static final float START_CY_FRAC = 0.4881f;
    /** 主视觉时 tile 中心的纵向位置（占 SplashView 高度的比例）。 */
    public static final float FINAL_CY_FRAC = 0.385f;

    /** 完成回调（动画自然播完或用户轻点跳过都会调用，且只调用一次）。 */
    public interface Listener {
        void onSplashFinished();
    }

    /**
     * 可选回调：退场遮罩进度（0 = 还没开始收缩，1 = 已完全露出主界面）。
     * 供 Activity 在退场过程中逐帧把状态栏/导航栏底色从开屏浅色过渡到主界面表面色，
     * 避免「浅色顶栏+深色图标」一直撑到遮罩结束再硬切的闪跳。老调用方不用实现它。
     */
    public interface ExitTint {
        void onExitProgress(float exit);
    }

    private final Listener listener;
    private ExitTint exitTint;

    /** 安装退场进度回调（可空）。 */
    public void setExitTint(ExitTint l) {
        this.exitTint = l;
    }
    private final boolean reduced;
    private ValueAnimator anim;
    private int currentMs;
    private boolean started;
    private boolean finished;
    /**
     * 减弱动效模式下的静态帧停留计时。故意不用 ValueAnimator：
     * 系统关闭动画时 ValueAnimator 会被缩短成 0ms，那就完全看不到静态品牌帧了；
     * Handler 计时不受动画缩放影响，能真正停满 REDUCED_HOLD_MS。
     */
    private final Runnable reducedHoldDone = new Runnable() {
        @Override
        public void run() {
            reducedHoldPosted = false;
            if (finished) return;
            currentMs = LaunchTimeline.EXIT_AT;
            finish();
        }
    };
    private boolean reducedHoldPosted;
    private long reducedHoldEndAt;
    private long reducedHoldRemainingMs = LaunchTimeline.REDUCED_HOLD_MS;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tilePath = new Path();
    private final Path clipPath = new Path();
    private final Path needleWhite = new Path();
    private final Path needleGray = new Path();
    private final Path scratchPath = new Path();
    private final RectF rect = new RectF();
    private final RectF rect2 = new RectF();
    private final RectF oval = new RectF();
    private Shader bgShader;
    private Typeface blackTypeface;
    private Typeface mediumTypeface;

    public SplashView(Context c, Listener l) {
        super(c);
        this.listener = l;
        this.reduced = MotionUtil.reduceMotion(c);
        setClickable(true);
        setFocusable(true);
        setContentDescription("定位模拟器开启动画，轻点任意处跳过");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.FILL);
        textPaint.setTextAlign(Paint.Align.CENTER);
        try {
            blackTypeface = Typeface.create("sans-serif-black", Typeface.BOLD);
            mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        } catch (Throwable ignored) {
        }
        if (blackTypeface == null) blackTypeface = Typeface.DEFAULT_BOLD;
        if (mediumTypeface == null) mediumTypeface = Typeface.DEFAULT;
    }

    /** 开始播放（只生效一次）。 */
    public void start() {
        if (started || finished) return;
        started = true;
        final boolean useReduced = reduced;
        if (useReduced) {
            // 静态品牌终帧：直接画退场前的确定终态，停 REDUCED_HOLD_MS 后进主界面
            currentMs = LaunchTimeline.EXIT_AT;
            reducedHoldRemainingMs = LaunchTimeline.REDUCED_HOLD_MS;
            scheduleReducedHold(reducedHoldRemainingMs);
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(LaunchTimeline.TOTAL_MS);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator va) {
                // 减弱动效时画面始终停在静态品牌帧（EXIT_AT），时间轴读数也保持该点
                currentMs = useReduced ? LaunchTimeline.EXIT_AT
                        : Math.round(va.getAnimatedFraction() * LaunchTimeline.TOTAL_MS);
                // 退场开始后把遮罩进度报给 Activity（状态栏/底栏随之从浅色渐变到主界面表面色）
                if (exitTint != null && !useReduced && currentMs > LaunchTimeline.EXIT_AT) {
                    float ex = Motion.easeInOut((currentMs - LaunchTimeline.EXIT_AT)
                            / (float) LaunchTimeline.EXIT_MS);
                    exitTint.onExitProgress(ex < 0f ? 0f : (ex > 1f ? 1f : ex));
                }
                invalidate();
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                // 被 cancel（skip/stop）时 finished 已被置位，finish() 不会再回调
                if (finished) return;
                finish();
            }
        });
        invalidate();
        anim.start();
    }

    private void scheduleReducedHold(long delayMs) {
        reducedHoldEndAt = android.os.SystemClock.uptimeMillis() + delayMs;
        reducedHoldPosted = true;
        postDelayed(reducedHoldDone, delayMs);
    }

    /** 暂停（页面进入后台时停表，回来继续，避免在后台偷偷跑完触发弹窗）。 */
    public void pauseAnimation() {
        if (finished) return;
        if (reduced) {
            if (reducedHoldPosted) {
                removeCallbacks(reducedHoldDone);
                reducedHoldPosted = false;
                reducedHoldRemainingMs = Math.max(0L,
                        reducedHoldEndAt - android.os.SystemClock.uptimeMillis());
            }
            return;
        }
        if (anim != null && anim.isRunning() && !anim.isPaused()) {
            try {
                anim.pause();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 继续。 */
    public void resumeAnimation() {
        if (finished) return;
        if (reduced) {
            if (started && !reducedHoldPosted) {
                long delay = Math.max(0L, reducedHoldRemainingMs);
                reducedHoldRemainingMs = 0L;
                scheduleReducedHold(delay);
            }
            return;
        }
        if (anim != null && anim.isPaused()) {
            try {
                anim.resume();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 立即结束并回调（轻点跳过）。重复调用无副作用。 */
    public void skip() {
        if (finished) return;
        finished = true;
        removeCallbacks(reducedHoldDone);
        reducedHoldPosted = false;
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        if (listener != null) listener.onSplashFinished();
    }

    /** 停止但不回调（Activity 销毁时清理用）。 */
    public void stop() {
        finished = true;
        removeCallbacks(reducedHoldDone);
        reducedHoldPosted = false;
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    private void finish() {
        if (finished) return;
        finished = true;
        removeCallbacks(reducedHoldDone);
        reducedHoldPosted = false;
        anim = null;
        if (listener != null) listener.onSplashFinished();
    }

    public boolean isFinished() {
        return finished;
    }

    public int getCurrentTimeMs() {
        return currentMs;
    }

    /** 测试钩子：不启动动画/计时器，直接把画面定格在时间轴 tMs 处并重绘。 */
    void setFrameForTest(int tMs) {
        currentMs = Math.max(0, Math.min(LaunchTimeline.TOTAL_MS, tMs));
        invalidate();
    }

    public boolean isReducedMotionMode() {
        return reduced;
    }

    @Override
    protected void onDetachedFromWindow() {
        // 被移除时若还在播，静默停掉，避免动画回调到已销毁的 Activity
        if (!finished && anim != null) {
            stop();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            bgShader = new LinearGradient(0f, 0f, 0f, h,
                    new int[]{SPLASH_BG_TOP, SPLASH_BG_MID, SPLASH_BG_BOTTOM},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            skip();
            return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        skip();
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;
        final float dens = getResources().getDisplayMetrics().density;
        final float sp = getResources().getDisplayMetrics().scaledDensity;
        final float cx = w / 2f;
        // 以 360×760dp 为设计基准，窄屏/矮屏整体等比缩小，避免罗盘与文案互相挤压
        final float s = Math.min(1f, Math.min(w / (360f * dens), h / (760f * dens)));
        final boolean showFinal = reduced;
        final int tNow = showFinal ? LaunchTimeline.EXIT_AT : currentMs;
        final LaunchTimeline.State st = LaunchTimeline.at(tNow);

        // 终态（遮罩已完全收缩）：整屏透明，露出主界面
        if (st.exit >= 1f) return;

        // 主视觉中轴：tile 中心略高于屏幕中线；入场时从系统开屏图标所在的屏幕中心起身
        final float finalCy = h * FINAL_CY_FRAC;
        final float startCy = h * START_CY_FRAC;
        final float ep = Motion.clamp01(st.tileEntry);
        final float cy = startCy + (finalCy - startCy) * ep;
        final float T = (START_TILE_DP + (FINAL_TILE_DP - START_TILE_DP) * st.tileEntry) * dens * s;

        boolean clipped = false;
        if (st.exit > 0f) {
            // 退场：以罗盘轴心为圆心的圆形遮罩收缩到 0；圆外透明，露出下层主界面
            float maxR = (float) Math.hypot(cx, Math.max(cy, h - cy)) + 2f;
            float r = maxR * (1f - st.exit);
            if (r <= 0.5f) return;
            clipPath.reset();
            clipPath.addCircle(cx, cy, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clipPath);
            clipped = true;
        }

        // 1) 浅冷灰环境底：t=0 先铺系统开屏同款纯色（与系统图标帧无缝接棒），
        //    入场前 210ms 再渐入上亮下暗的纵向渐变（2.19 按 1700/2140 等比压缩：260 → 210）。
        final float bgIn = Motion.easeOutCubic(tNow / 210f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(SPLASH_SYS_BG);
        paint.setAlpha(255);
        canvas.drawRect(0f, 0f, w, h, paint);
        if (bgIn > 0f) {
            paint.setShader(bgShader);
            paint.setAlpha(Math.round(255f * bgIn));
            canvas.drawRect(0f, 0f, w, h, paint);
            paint.setShader(null);
            paint.setAlpha(255);
        }

        // 2) 柔和的白色光池 + 锁定时的电光蓝氛围光（都在 tile 后面）
        //    光池在系统图标里没有，t=0 从 0 起、入场时渐亮，避免接棒瞬间周围一圈突然发白。
        // 2.19：光池 40–400 → 32–300（×1700/2140 等比压缩）。
        final float poolIn = Motion.easeOutCubic((tNow - 32) / 300f);
        if (poolIn > 0f) {
            rect.set(cx - T * 1.9f, cy - T * 1.9f, cx + T * 1.9f, cy + T * 1.9f);
            paint.setShader(new RadialGradient(cx, cy, T * 1.9f,
                    new int[]{withAlpha(0xFFFFFFFF, 0.60f * poolIn), withAlpha(0xFFFFFFFF, 0.333f * poolIn),
                            0x00FFFFFF},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
            paint.setShader(null);
        }
        if (st.lockFlash > 0.005f || st.lockGlow > 0f) {
            float aura = Math.max(st.lockFlash * 0.85f, st.lockGlow * 0.20f);
            rect.set(cx - T * 1.55f, cy - T * 1.55f, cx + T * 1.55f, cy + T * 1.55f);
            paint.setShader(new RadialGradient(cx, cy, T * 1.55f,
                    new int[]{withAlpha(BLUE_ACCENT, 0.34f * aura), withAlpha(BLUE_ACCENT, 0.12f * aura),
                            withAlpha(BLUE_ACCENT, 0f)},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
            paint.setShader(null);
        }

        // 3) 背景细轨道环：两道很淡的同心圆环，从 tile 周围缓缓撑开（不抢主体，给构图一个「刻度盘」的暗示）
        float haloIn = Motion.easeOutCubic((tNow - 146) / 460f); // 2.19：180/560 → 146/460
        if (haloIn > 0f) {
            float base = T * 0.5f + 14f * dens * s;
            for (int i = 0; i < 2; i++) {
                float grow = 0.86f + 0.14f * haloIn;
                float r = (base + i * 22f * dens * s) * grow;
                if (r >= T * 0.5f) continue;
                float a = (i == 0 ? 0.16f : 0.10f) * haloIn;
                strokePaint.setShader(null);
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth((i == 0 ? 1.4f : 1.0f) * dens * s);
                strokePaint.setColor(withAlpha(0xFF5B6E8C, a));
                canvas.drawCircle(cx, cy, r, strokePaint);
            }
        }

        // 4) 罗盘 tile（落地投影 → 银边 → 玻璃表盘 → 指针 → 轴心 → 波纹 → 高光）
        drawCompassTile(canvas, cx, cy, T, st, tNow, dens * s);

        // 5) 标题 / 副标题 / 状态行 / 跳过提示
        final float titleY = cy + T * 0.5f + 82f * dens * s + st.titleLiftDp * dens * s;
        final float subY = titleY + 42f * dens * s;
        final float statusY = subY + 48f * dens * s;
        if (st.titleAlpha > 0f) {
            textPaint.setTypeface(blackTypeface);
            textPaint.setTextSize(34f * sp * s);
            textPaint.setLetterSpacing(0.02f);
            textPaint.setColor(withAlpha(SPLASH_INK, st.titleAlpha));
            canvas.drawText("定位模拟器", cx, titleY, textPaint);
            textPaint.setLetterSpacing(0f);
        }
        if (st.subAlpha > 0f) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(16f * sp * s);
            textPaint.setColor(withAlpha(SPLASH_SUBTLE, SUB_ALPHA * st.subAlpha));
            canvas.drawText("想去哪儿，就定哪儿", cx, subY, textPaint);
        }
        if (st.calibAlpha > 0.004f || st.readyAlpha > 0.004f) {
            textPaint.setTypeface(mediumTypeface);
            textPaint.setTextSize(15f * sp * s);
            textPaint.setLetterSpacing(0.04f);
            final float dotR = 3.2f * dens * s;
            final float gap = 8f * dens * s;
            if (st.calibAlpha > 0.004f) {
                String txt = "正在校准方向…";
                float tw = textPaint.measureText(txt);
                float a = CALIB_ALPHA * st.calibAlpha;
                // 校准中：三点小圆依次明灭，暗示「正在找北」
                float[] phase = {0f, 0.33f, 0.66f};
                float totalW = 3f * (dotR * 2f) + 2f * (gap * 0.8f);
                float x0 = cx - totalW / 2f + dotR;
                for (int i = 0; i < 3; i++) {
                    float ph = (tNow / 420f + phase[i]) % 1f; // 2.19：三点相位 520 → 420
                    float br = 0.35f + 0.65f * (float) Math.pow(Math.sin(Math.PI * ph), 2);
                    paint.setShader(null);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(withAlpha(0xFF5A6E8A, a * br));
                    canvas.drawCircle(x0 + i * (dotR * 2f + gap * 0.8f), statusY - 5f * dens * s, dotR, paint);
                }
                textPaint.setColor(withAlpha(0xFF2F3E55, a));
                canvas.drawText(txt, cx + totalW * 0.5f + gap, statusY, textPaint);
            }
            if (st.readyAlpha > 0.004f) {
                String txt = "定位已就绪";
                float tw = textPaint.measureText(txt);
                float a = st.readyAlpha;
                float totalW = dotR * 2f + gap + tw;
                float x0 = cx - totalW / 2f + dotR;
                // 就绪：蓝点 + 两圈细晕
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(withAlpha(BLUE_MAIN, a * 0.22f));
                canvas.drawCircle(x0, statusY - 5f * dens * s, dotR * 2.4f, paint);
                paint.setColor(withAlpha(0xFF0A7AD6, a));
                canvas.drawCircle(x0, statusY - 5f * dens * s, dotR, paint);
                textPaint.setColor(withAlpha(SPLASH_READY, a));
                canvas.drawText(txt, x0 + dotR + gap + tw / 2f, statusY, textPaint);
            }
            textPaint.setLetterSpacing(0f);
        }
        if (st.hintAlpha > 0f) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(13f * sp * s);
            textPaint.setColor(withAlpha(0xFF3F4E65, HINT_ALPHA * st.hintAlpha));
            canvas.drawText("轻点任意处跳过", cx, h - 56f * dens * s, textPaint);
        }

        if (clipped) canvas.restore();
    }

    /**
     * 绘制整枚罗盘 tile。参考图坐标以 193×199 的 tile 为基准；这里把 tile 画成 T×T 的圆角方形，
     * 指针/表盘/轴心的坐标按 u = T / 196 从参考图坐标映射（原点为轴心 (130.5, 139.5)）。
     */
    private void drawCompassTile(Canvas canvas, float cx, float cy, float T,
                                 LaunchTimeline.State st, int tNow, float unit) {
        final float half = T * 0.5f;
        final float u = T / 196f;
        final float rTile = half * 0.245f;

        // ---- 4.0 入场倾斜：绕 tile 中心旋转一个小角度（起止 0） ----
        canvas.save();
        canvas.rotate(st.tileTilt, cx, cy);

        // ---- 4.1 落地投影：多层椭圆叠出柔和阴影（贴底但略下移，随 tile 变大而加深） ----
        // 系统图标本身没有投影：t=0 从 0 起、入场时渐显，接棒时不突兀。
        final float shadowDepth = 0.92f + 0.10f * Motion.clamp01(st.tileEntry);
        final float shadowIn = Motion.easeOutCubic((tNow - 32) / 260f); // 2.19：40/320 → 32/260
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        if (shadowIn > 0f) {
            for (int i = 12; i >= 1; i--) {
                float f = i / 12f;
                float ex = half * (0.98f + 0.20f * f);
                float ey = half * (0.10f + 0.17f * f);
                oval.set(cx - ex, cy + half * shadowDepth - ey * 0.35f,
                        cx + ex, cy + half * shadowDepth + ey * 0.75f);
                int alpha = Math.round((26f * (1f - f) * (1f - f) + 2f) * shadowIn);
                if (alpha <= 0) continue;
                paint.setColor((alpha << 24) | 0x1A2B44);
                canvas.drawOval(oval, paint);
            }
        }

        // ---- 4.2 外圈银白亮边（rim light）：圆角矩形用左上亮、右下暗的金属感渐变 ----
        rect.set(cx - half, cy - half, cx + half, cy + half);
        // Shader 颜色会再乘上 Paint 的 alpha：阴影循环把 alpha 调低了，这里必须复位，否则整块玻璃被冲淡
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(cx - half, cy - half, cx + half, cy + half,
                new int[]{0xFFFDFEFF, 0xFFF1F4F8, 0xFFC9D0DB, 0xFFF6F8FB},
                new float[]{0f, 0.30f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, rTile, rTile, paint);
        paint.setShader(null);

        // ---- 4.3 深海军蓝玻璃主体：垂直渐变（顶部蓝灰反光 → 底部近黑） ----
        final float inset = T * 0.011f;
        rect2.set(cx - half + inset, cy - half + inset, cx + half - inset, cy + half - inset);
        final float rBody = rTile - inset * 0.6f;
        tilePath.reset();
        tilePath.addRoundRect(rect2, rBody, rBody, Path.Direction.CW);
        paint.setShader(new LinearGradient(0f, rect2.top, 0f, rect2.bottom,
                new int[]{0xFF3E4C61, 0xFF314056, 0xFF223044, 0xFF162030, 0xFF0B121D},
                new float[]{0f, 0.14f, 0.36f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect2, rBody, rBody, paint);
        paint.setShader(null);

        canvas.save();
        canvas.clipPath(tilePath);

        // 顶部内侧的冷色反光（玻璃厚度的暗示）：沿顶边的半透明白色渐隐
        rect.set(rect2.left, rect2.top, rect2.right, rect2.top + T * 0.26f);
        paint.setShader(new LinearGradient(0f, rect2.top, 0f, rect2.top + T * 0.26f,
                new int[]{0x66DDE7F5, 0x22DDE7F5, 0x00DDE7F5}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, paint);
        paint.setShader(null);
        // 底部内侧的冷光回弹（很淡）
        rect.set(rect2.left, rect2.bottom - T * 0.16f, rect2.right, rect2.bottom);
        paint.setShader(new LinearGradient(0f, rect2.bottom - T * 0.16f, 0f, rect2.bottom,
                new int[]{0x003E5B86, 0x223E5B86}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, paint);
        paint.setShader(null);
        // 紧贴内缘的一圈 1px 冷色高光描边（左上亮、右下弱）——必须基于整块 rect2，
        // 不能沿用上一步的「底部回弹」细条 rect，否则会变成底边一条胶囊形描边
        rect.set(rect2);
        rect.inset(0.9f * unit, 0.9f * unit);
        strokePaint.setAlpha(255);
        strokePaint.setShader(new LinearGradient(0f, rect.top, 0f, rect.bottom,
                new int[]{0x55E9F2FF, 0x14E9F2FF, 0x08FFFFFF, 0x1CA9C4E8},
                new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.6f * unit);
        canvas.drawRoundRect(rect, rBody - 0.9f * unit, rBody - 0.9f * unit, strokePaint);
        strokePaint.setShader(null);

        // 表盘/指针的参考坐标映射：原点为轴心（参考图 130.5, 139.5）
        final float ox = cx;
        final float oy = cy;
        final float ringR = 69.4f * u;

        // ---- 4.4 表盘环：四正位各留 8° 缺口，每段 82°；环线随竖向做明暗渐变 ----
        oval.set(ox - ringR, oy - ringR, ox + ringR, oy + ringR);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.BUTT);
        strokePaint.setStrokeWidth(1.55f * u);
        strokePaint.setShader(new LinearGradient(0f, oy - ringR, 0f, oy + ringR,
                new int[]{0xFFE6EDF7, 0xFFC5D0DF, 0xFF9BA9BC, 0xFFDDE6F2},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        for (int i = 0; i < 4; i++) {
            canvas.drawArc(oval, i * 90f + 4.5f, 81f, false, strokePaint);
        }
        strokePaint.setShader(null);

        // 四个短刻度：被缺口让出位置，略微探出环外（上/下亮，左/右略暗）
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeWidth(2.0f * u);
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90.0);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float r0 = ringR - 1.2f * u;
            float r1 = ringR + 4.6f * u;
            boolean bright = (i == 1 || i == 3); // 90°=正上(屏幕 y 向下)、270°=正下
            strokePaint.setColor(bright ? 0xFFE9F0F8 : 0xFFA9B6C8);
            canvas.drawLine(ox + ca * r0, oy + sa * r0, ox + ca * r1, oy + sa * r1, strokePaint);
        }

        // ---- 4.5 轴心（先画好，指针在它后面；锁定闪光/波纹在指针后绘制） ----
        final float hubR = 10.3f * u;

        // ---- 4.6 指针：折纸风双色三角（参考图逐像素拟合的顶点） ----
        // 白面：上尖 (130.5,70.5)、右腰 (158.3,134.8)、左下尖 (85,180.5)
        // 灰面：右腰 (158.0,135.4)、折角 (115.0,164.5)、下尖 (131.6,208.2)
        needleGray.reset();
        needleGray.moveTo(ox + (158.0f - 130.5f) * u, oy + (135.4f - 139.5f) * u);
        needleGray.lineTo(ox + (115.0f - 130.5f) * u, oy + (164.5f - 139.5f) * u);
        needleGray.lineTo(ox + (131.6f - 130.5f) * u, oy + (208.2f - 139.5f) * u);
        needleGray.close();
        needleWhite.reset();
        needleWhite.moveTo(ox + (130.5f - 130.5f) * u, oy + (70.5f - 139.5f) * u);
        needleWhite.lineTo(ox + (158.3f - 130.5f) * u, oy + (134.8f - 139.5f) * u);
        needleWhite.lineTo(ox + (85.0f - 130.5f) * u, oy + (180.5f - 139.5f) * u);
        needleWhite.close();

        canvas.save();
        canvas.rotate(st.needleAngle, ox, oy);

        // 指针在表盘上的柔和投影（向右下偏移一点，压在深色底上只是加深）
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        canvas.save();
        canvas.translate(2.4f * u, 3.6f * u);
        paint.setColor(0x55000000);
        canvas.drawPath(needleGray, paint);
        canvas.drawPath(needleWhite, paint);
        canvas.restore();

        // 灰面：右上受光 → 下尖转暗
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(ox + 22f * u, oy - 2f * u, ox + 2f * u, oy + 68f * u,
                new int[]{0xFFD6D9DE, 0xFFB3B6BE, 0xFF989CA7, 0xFF9A9EA9},
                new float[]{0f, 0.30f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(needleGray, paint);
        paint.setShader(null);

        // 折痕投影：白面压在灰面上的阴影——沿白面右下边向灰面里晕开一条深色带（裁剪到灰面内）
        canvas.save();
        canvas.clipPath(needleGray);
        scratchPath.reset();
        scratchPath.moveTo(ox + (158.3f - 130.5f) * u, oy + (134.8f - 139.5f) * u);
        scratchPath.lineTo(ox + (85.0f - 130.5f) * u, oy + (180.5f - 139.5f) * u);
        float[] shadowW = {9.0f, 6.0f, 3.0f, 1.4f};
        int[] shadowA = {14, 26, 44, 70};
        for (int i = 0; i < shadowW.length; i++) {
            strokePaint.setShader(null);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(shadowW[i] * u);
            strokePaint.setStrokeCap(Paint.Cap.BUTT);
            strokePaint.setColor((shadowA[i] << 24) | 0x0A0F18);
            canvas.drawPath(scratchPath, strokePaint);
        }
        canvas.restore();

        // 白面：主体近纯白，往左下尖略微转灰
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(ox, oy - 66f * u, ox - 36f * u, oy + 44f * u,
                new int[]{0xFFFFFFFF, 0xFFFDFDFE, 0xFFF3F4F7, 0xFFE2E5EB},
                new float[]{0f, 0.42f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(needleWhite, paint);
        paint.setShader(null);

        // 白面右下边的一道细亮边（折线的纸边高光）
        strokePaint.setShader(null);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.3f * u);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(0xE6FFFFFF);
        canvas.drawLine(ox + (157.4f - 130.5f) * u, oy + (135.3f - 139.5f) * u,
                ox + (85.6f - 130.5f) * u, oy + (180.2f - 139.5f) * u, strokePaint);

        // 右腰顶点处的一点折角高光
        paint.setAlpha(255);
        paint.setShader(new RadialGradient(ox + 26f * u, oy - 4f * u, 7f * u,
                new int[]{0xCCFFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(ox + 26f * u, oy - 4f * u, 7f * u, paint);
        paint.setShader(null);

        // ---- 4.7 蓝轴心：玻璃球质感（左上高光 → 主蓝 → 右下深蓝），外带一圈淡蓝光晕 ----
        final float hs = st.hubScale;
        final float hr = hubR * hs;
        // 外晕（受锁定增强）
        rect.set(ox - hr * 2.2f, oy - hr * 2.2f, ox + hr * 2.2f, oy + hr * 2.2f);
        paint.setAlpha(255);
        paint.setShader(new RadialGradient(ox, oy, hr * 2.2f,
                new int[]{withAlpha(BLUE_ACCENT, 0.50f + 0.25f * st.lockGlow),
                        withAlpha(BLUE_ACCENT, 0.20f + 0.15f * st.lockGlow), 0x002E9BFF},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, paint);
        paint.setShader(null);
        // 球体
        oval.set(ox - hr, oy - hr, ox + hr, oy + hr);
        paint.setAlpha(255);
        paint.setShader(new RadialGradient(ox - hr * 0.34f, oy - hr * 0.40f, hr * 1.55f,
                new int[]{0xFFB9EDFF, 0xFF3DB6FF, BLUE_MAIN, 0xFF0A86E8, BLUE_LO},
                new float[]{0f, 0.24f, 0.52f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawOval(oval, paint);
        paint.setShader(null);
        // 边缘暗环（玻璃球边界更清晰）
        strokePaint.setShader(null);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.0f * u);
        strokePaint.setColor(0x55307BB8);
        canvas.drawOval(oval, strokePaint);
        // 左上高光弧
        rect2.set(ox - hr * 0.78f, oy - hr * 0.80f, ox + hr * 0.78f, oy + hr * 0.80f);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeWidth(1.9f * u);
        strokePaint.setColor(0xCCFFFFFF);
        canvas.drawArc(rect2, 188f, 86f, false, strokePaint);
        // 高光小点
        paint.setShader(null);
        paint.setColor(0x66FFFFFF);
        oval.set(ox - hr * 0.42f, oy - hr * 0.68f, ox + hr * 0.02f, oy - hr * 0.34f);
        canvas.drawOval(oval, paint);

        canvas.restore(); // end needle rotate

        // ---- 4.8 定位波纹：从轴心向外荡开的电光蓝细环（裁剪在玻璃 tile 内，像雷达在表盘上扫） ----
        for (int k = 0; k < 2; k++) {
            float p = k == 0 ? st.ripple1 : st.ripple2;
            if (p < 0f || p >= 1f) continue;
            float e = Motion.easeOutCubic(p);
            float rr = (12f + 92f * e) * u;
            float a = 0.80f * (1f - p) * (1f - p);
            strokePaint.setShader(null);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeWidth((0.35f + 3.6f * (1f - p)) * u);
            strokePaint.setColor(withAlpha(0xFF7DD3FF, a));
            canvas.drawCircle(ox, oy, rr, strokePaint);
        }

        // ---- 4.9 表盘扫描亮弧：从正北顺时针扫 330°，到锁定前淡出让位给锁定闪光 ----
        if (st.sweep >= 0f && st.sweepAlpha > 0.004f) {
            float sa = SWEEP_START_DEG;
            float sweepDeg = LaunchTimeline.SWEEP_DEG * Motion.easeOutCubic(st.sweep);
            float a = st.sweepAlpha;
            // 外圈大光晕
            strokePaint.setShader(null);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeWidth(9f * u);
            strokePaint.setColor(withAlpha(BLUE_ACCENT, 0.22f * a));
            canvas.drawArc(oval, sa, sweepDeg, false, strokePaint);
            // 主体亮弧
            strokePaint.setStrokeWidth(2.6f * u);
            strokePaint.setColor(withAlpha(0xFFC4EEFF, 0.95f * a));
            canvas.drawArc(oval, sa, sweepDeg, false, strokePaint);
            // 弧的头部亮点（扫到哪，亮到哪）
            double ha = Math.toRadians(sa + sweepDeg);
            float hx = ox + (float) Math.cos(ha) * ringR;
            float hy = oy + (float) Math.sin(ha) * ringR;
            paint.setAlpha(255);
            paint.setShader(new RadialGradient(hx, hy, 10f * u,
                    new int[]{withAlpha(0xFFFFFFFF, 0.95f * a), withAlpha(0xFF8FD8FF, 0.55f * a), 0x008FD8FF},
                    new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(hx, hy, 10f * u, paint);
            paint.setShader(null);
        }

        // ---- 4.10 锁定闪光：轴心瞬间扩散的白蓝光晕 + 表盘环被点亮 ----
        if (st.lockFlash > 0.004f) {
            float f = st.lockFlash;
            rect.set(ox - 74f * u, oy - 74f * u, ox + 74f * u, oy + 74f * u);
            paint.setShader(new RadialGradient(ox, oy, 74f * u,
                    new int[]{withAlpha(0xFFE8F8FF, 0.55f * f), withAlpha(BLUE_ACCENT, 0.30f * f),
                            withAlpha(BLUE_ACCENT, 0f)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
            paint.setShader(null);
            strokePaint.setShader(null);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeWidth(5.0f * u);
            strokePaint.setColor(withAlpha(BLUE_ACCENT, 0.32f * f));
            canvas.drawCircle(ox, oy, ringR, strokePaint);
            strokePaint.setStrokeWidth(1.9f * u);
            strokePaint.setColor(withAlpha(0xFFD6F3FF, 0.90f * f));
            canvas.drawCircle(ox, oy, ringR, strokePaint);
        }

        // ---- 4.11 玻璃高光：斜向一条柔和的白色光带扫过整个 tile ----
        if (st.sheen >= 0f && st.sheen < 1f) {
            float p = st.sheen;
            canvas.save();
            canvas.rotate(-24f, cx, cy);
            float bandW = T * 0.34f;
            float startX = cx - half * 1.55f;
            float travel = half * 3.1f + bandW;
            float bx = startX + travel * Motion.easeInOut(p) - bandW * 0.5f;
            rect.set(bx, cy - half * 1.3f, bx + bandW, cy + half * 1.3f);
            paint.setAlpha(255);
            paint.setShader(new LinearGradient(bx, 0f, bx + bandW, 0f,
                    new int[]{0x00FFFFFF, 0x24FFFFFF, 0x60FFFFFF, 0x24FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.28f, 0.5f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
            paint.setShader(null);
            // 第二道更细更亮的副光带
            float bx2 = bx - bandW * 0.62f;
            rect.set(bx2, cy - half * 1.3f, bx2 + bandW * 0.22f, cy + half * 1.3f);
            paint.setAlpha(255);
            paint.setShader(new LinearGradient(bx2, 0f, bx2 + bandW * 0.22f, 0f,
                    new int[]{0x00FFFFFF, 0x3AFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
            paint.setShader(null);
            canvas.restore();
        }

        canvas.restore(); // end clip(tilePath)
        canvas.restore(); // end rotate(tileTilt)
    }

    /** 扫描弧的起始角（Canvas 角度体系：0°=正右，顺时针为正；-90°=正上/正北）。 */
    private static final float SWEEP_START_DEG = -90f;

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
