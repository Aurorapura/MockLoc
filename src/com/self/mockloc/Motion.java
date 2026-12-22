package com.self.mockloc;

/**
 * 2.14 动效参数的唯一出口：动画时长、缓动曲线与弹簧公式。
 *
 * 纯数学、不依赖 Android，可被纯 JVM 单元测试（CoreTest）直接覆盖——
 * 这样「动效是否够弹、是否过冲、是否收敛」不必靠肉眼猜。
 *
 * 设计依据（详见 2.14 调研笔记）：
 * - Apple HIG「Motion」建议短暂、精确的动画，常规交互 150–300ms；
 *   interruption（可打断）与 reduced motion 必须被尊重。
 * - Duolingo 的按钮/进度反馈以「按下去就立刻有反应 + 松手带一点回弹」为核心，
 *   即 press 阶段极短（~90ms），release 用带 1 次过冲的弹簧。
 */
public final class Motion {

    private Motion() {
    }

    /** 按压反馈：立即缩小到 96%（Duolingo 式「压下去」）。 */
    public static final float PRESS_SCALE = 0.96f;

    /** 按压时按钮下沉的 dp（3D 厚底被踩扁）。 */
    public static final float PRESS_DEPTH_DP = 4f;

    /** 标准按钮按下时长（ms）：要「一按就有」，不能等。 */
    public static final int PRESS_MS = 90;

    /** 标准按钮回弹时长（ms）。 */
    public static final int RELEASE_MS = 260;

    /** 页面/卡片入场时长（ms）。 */
    public static final int ENTER_MS = 320;

    /** 轻量淡入/交叉过渡（ms）。 */
    public static final int FADE_MS = 200;

    /** 进度条平滑跟随时长（ms）。 */
    public static final int PROGRESS_MS = 420;

    /** 模拟运行中呼吸灯的周期（ms），慢而不打扰。 */
    public static final int BREATH_MS = 1800;

    /** 主按钮从「开始」切到「暂停」等状态变化时的微弹时长（ms）。 */
    public static final int PULSE_MS = 280;

    /** 2.18.1：选中/收藏「弹一下」的时长（ms）。首尾都必须精确回到 1（旧 bounceOnce 会停在 1.08）。 */
    public static final int BUMP_MS = 220;

    /** 弹簧：自然频率（rad/s）。越大回弹越快。 */
    public static final float SPRING_STIFFNESS = 22f;
    /** 弹簧：阻尼比。1=临界阻尼不过冲；0.62 过冲约 8%，有「Q 弹」但不晃眼。 */
    public static final float SPRING_DAMPING = 0.62f;

    /**
     * 标准 ease-out cubic：t ∈ [0,1] → [0,1]，起步快、收尾慢。
     * 用于淡入、位移、进度条。
     */
    public static float easeOutCubic(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    /** ease-in cubic：用于淡出（先慢后快离开）。 */
    public static float easeInCubic(float t) {
        t = clamp01(t);
        return t * t * t;
    }

    /**
     * 2.18.1「弹一下」的缩放曲线：t=0 与 t=1 都精确为 1，峰值 1+peak（在 easeOutCubic=0.5 处）。
     * 用 sin(π·easeOutCubic(t)) 保证起得快、回落柔；旧 bounceOnce 把 easeOutBack(0→1) 直接
     * 映射成 1+0.08·value，动画结束停在 1.08 不回位——点过的芯片永久大一圈，这里根治。
     */
    public static float bumpScale(float t, float peak) {
        t = clamp01(t);
        return 1f + peak * (float) Math.sin(Math.PI * easeOutCubic(t));
    }

    /** 标准 ease-out：语义上等价于 Apple 的 easeOut。 */
    public static float easeOut(float t) {
        return easeOutCubic(t);
    }

    /** ease-in-out（对称过渡）。 */
    public static float easeInOut(float t) {
        t = clamp01(t);
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    /**
     * ease-out-back：带一次过冲的缓动（c1 控制过冲量），用于「弹出来」的强调。
     * c1=1.70158 时过冲约 10%；t=1 时必须精确等于 1，保证动画能收敛。
     */
    public static float easeOutBack(float t) {
        return easeOutBack(t, 1.70158f);
    }

    public static float easeOutBack(float t, float overshoot) {
        t = clamp01(t);
        float u = t - 1f;
        return 1f + (overshoot + 1f) * u * u * u + overshoot * u * u;
    }

    /**
     * 阻尼弹簧的解析解（欠阻尼/临界阻尼都适用，起点 0、终点 1）：
     * x(t) = 1 - e^(-ζωt) * (cos(ωd t) + (ζω/ωd) sin(ωd t))
     * 当 ζ=1（临界阻尼）时退化为 1 - e^(-ωt) * (1 + ωt)。
     * 要求：t=0 → 0；t→∞ → 1；单调收敛（ζ>0）。
     */
    public static float spring(float tSec, float omega, float zeta) {
        if (tSec <= 0f) return 0f;
        if (zeta < 0f) zeta = 0f;
        if (zeta >= 1f) {
            float e = (float) Math.exp(-omega * tSec);
            return 1f - e * (1f + omega * tSec);
        }
        float wd = omega * (float) Math.sqrt(1f - zeta * zeta);
        float env = (float) Math.exp(-zeta * omega * tSec);
        return 1f - env * ((float) Math.cos(wd * tSec) + (zeta * omega / wd) * (float) Math.sin(wd * tSec));
    }

    /** 用默认参数（22 rad/s、阻尼 0.62）的弹簧；tSec 为经过的秒数。 */
    public static float spring(float tSec) {
        return spring(tSec, SPRING_STIFFNESS, SPRING_DAMPING);
    }

    /** 归一化到 0..1 的进度（clamp）。 */
    public static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }

    /** 线性插值。 */
    public static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    /** 整数毫秒 → 秒（避免调用方到处写 /1000f）。 */
    public static float sec(int ms) {
        return ms / 1000f;
    }
}
