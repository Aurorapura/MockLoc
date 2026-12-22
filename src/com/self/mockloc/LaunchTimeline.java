package com.self.mockloc;

/**
 * 2.15 开启动画「罗盘校准 · 定位锁定」的唯一时间轴：t(ms) → 这一帧的全部参数。
 * 2.19 重定时（study-4 §4.2 S1）：整条压到 <b>1700ms</b>，主界面入场叠在退场遮罩收缩段（1300–1700）。
 *
 * 视觉来源：用户给的参考图——浅冷灰底上一枚深海军蓝玻璃圆角方形罗盘 App 图标
 * （细线表盘环 + 四向刻度缺口 + 折纸风双色指针 + 电光蓝轴心）。参考图是静态的，
 * 这里把它编成一段 1.70 秒的单向时间轴：
 *
 * 节奏（ms，2.19 新表）：
 *   0      – 520   罗盘 tile 从系统开屏图标的位置/大小（居中、163.5dp）起身：
 *                  上移到主视觉、放大到 200dp（easeOutBack 0.9，轻微过冲），途中带 ±8° 摆正；
 *                  背景的细轨道环与光晕同时淡入
 *   160    – 460   指针被「拨动」：逆时针甩到 -300°（easeOutCubic 收速，末速为 0）
 *   160    – 820   表盘上一段亮弧从正北顺时针扫描 330°；240–820 一道玻璃高光扫过 tile
 *   460    –       指针以欠阻尼弹簧回到正北（ω=14.5、ζ=0.62）：先回摆过正北约 +25°，
 *                  再反向约 -2°，随后收敛。像真实指南针找北后的一次回摆
 *   520    – 840   标题「定位模拟器」淡入并上浮 18dp
 *   640    – 940   副标题「想去哪儿，就定哪儿」淡入
 *   600    – 900   状态行「正在校准方向…」淡入（600–760）→ 760–900 淡出
 *   790    – 1010  指针找到北：状态行换成「定位已就绪」；
 *                  蓝轴心脉冲放大 16%（790–1210）、辉光增强（790–950）；
 *                  两圈电光蓝定位波纹从轴心扩散（790 / 920 起，各 520ms）
 *   1040   – 1260  「轻点任意处跳过」淡入
 *   1300   – 1700  圆形遮罩以罗盘轴心为圆心收缩到 0，露出主界面（主界面入场叠播）
 *
 * 任意时刻 < 0 钳到 0，> TOTAL_MS 钳到终态；所有曲线在 EXIT_AT 前收敛到确定终态。
 * 减弱动效：停在 EXIT_AT 的静态品牌帧，REDUCED_HOLD_MS=360 后直进。
 */
public final class LaunchTimeline {

    private LaunchTimeline() {
    }

    /** 入场时长：tile 从系统开屏图标的位置/大小过渡到主视觉。2.19：640 → 520。 */
    public static final int ENTRY_MS = 520;
    /** 入场的 easeOutBack 过冲系数（约 3% 的放大过冲）。 */
    public static final float ENTRY_OVERSHOOT = 0.9f;
    /** 入场途中 tile 的轻微倾斜幅度（度，起止为 0，中途最大）。 */
    public static final float TILE_TILT_DEG = 8f;

    /** 玻璃高光扫过的开始时刻与时长。2.19：300/720 → 240/580（与扫描弧 160–820 同步收束）。 */
    public static final int SHEEN_AT = 240;
    public static final int SHEEN_MS = 580;

    /** 表盘扫描亮弧：开始时刻、时长、从正北顺时针扫过的角度。2.19：240/780 → 160/660。 */
    public static final int SWEEP_AT = 160;
    public static final int SWEEP_MS = 660;
    public static final float SWEEP_DEG = 330f;

    /** 指针先被「拨动」逆时针甩到的角度（度）。 */
    public static final float SPIN_DEG = 300f;
    /** 拨动开始时刻与时长（easeOutCubic，末速为 0 与弹簧初始零速度衔接）。2.19：240/340 → 160/300。 */
    public static final int SPIN_AT = 160;
    public static final int SPIN_MS = 300;
    /** 弹簧回正开始时刻（= SPIN_AT + SPIN_MS = 460）。 */
    public static final int SETTLE_AT = SPIN_AT + SPIN_MS;
    /**
     * 回正弹簧：ω=14.5 rad/s、ζ=0.62（2.19：ω 13.5 → 14.5，在 1300ms 前收敛到 <0.1°）。
     * 第一次过冲约 +25°（回到正北后向顺时针回摆），第二次约 -2°，随后收敛到 0。
     */
    public static final float SETTLE_OMEGA = 14.5f;
    public static final float SETTLE_ZETA = 0.62f;

    /** 标题与副标题。2.19：TITLE 700/360 → 520/320；SUB 840/360 → 640/300。 */
    public static final int TITLE_AT = 520;
    public static final int TITLE_MS = 320;
    public static final float TITLE_LIFT_DP = 18f;
    public static final int SUB_AT = 640;
    public static final int SUB_MS = 300;

    /** 状态行：「正在校准方向…」淡入 / 淡出，「定位已就绪」淡入。2.19：600/160、760/140、790/220。 */
    public static final int CALIB_AT = 600;
    public static final int CALIB_MS = 160;
    public static final int CALIB_OUT_AT = 760;
    public static final int CALIB_OUT_MS = 140;
    public static final int READY_AT = 790;
    public static final int READY_MS = 220;

    /** 锁定：轴心脉动、辉光增强、两圈定位波纹。2.19：LOCK_AT 1020 → 790。 */
    public static final int LOCK_AT = 790;
    public static final int LOCK_GLOW_MS = 160;
    /** 锁定瞬间轴心闪光的衰减时长。 */
    public static final int LOCK_FLASH_MS = 420;
    public static final int HUB_PULSE_MS = 420;
    public static final float HUB_PULSE_SCALE = 0.16f;
    public static final int RIPPLE_MS = 520;
    public static final int RIPPLE2_OFFSET = 130;

    /** 跳过提示淡入。2.19：1280/280 → 1040/220（EXIT_AT 前完全可见）。 */
    public static final int HINT_AT = 1040;
    public static final int HINT_MS = 220;

    /** 退场：圆形遮罩（以罗盘轴心为圆心）收缩开始时刻与时长。2.19：1700/440 → 1300/400。 */
    public static final int EXIT_AT = 1300;
    public static final int EXIT_MS = 400;
    /** 整条时间轴总长（2.19：1700ms）。 */
    public static final int TOTAL_MS = EXIT_AT + EXIT_MS;
    /** 减弱动效时静态终帧的停留时长。2.19：480 → 360。 */
    public static final int REDUCED_HOLD_MS = 360;

    /** 某一帧的全部绘制参数。 */
    public static final class State {
        /**
         * 入场进度：0 = 系统开屏图标的位置/大小（居中 163.5dp），1 = 主视觉（上移、200dp）。
         * easeOutBack：约 3% 过冲后回到 1。
         */
        public float tileEntry;
        /** 入场途中 tile 的倾斜角度（度，起止为 0，中途为 -TILE_TILT_DEG）。 */
        public float tileTilt;
        /** 玻璃高光扫过进度：< 0 未开始；0..1 扫过中。 */
        public float sheen = -1f;
        /** 表盘扫描亮弧进度：< 0 未开始；0..1 扫过中。 */
        public float sweep = -1f;
        /** 扫描亮弧的不透明度：进入淡入、扫完后淡出，锁定瞬间让位给轴心辉光。 */
        public float sweepAlpha;
        /** 锁定瞬间的轴心闪光：0..1（锁定时 1，随后约 0.42s 内衰减到 0）。 */
        public float lockFlash;
        /** 指针角度（度）：0 = 指向正北（参考图姿态）；负 = 逆时针。 */
        public float needleAngle;
        /** 蓝轴心缩放（1 = 常态；锁定瞬间脉冲到 1.16 再回落）。 */
        public float hubScale = 1f;
        /** 锁定辉光：0 → 1（LOCK_AT 后 160ms 内到 1）。 */
        public float lockGlow;
        /** 两圈定位波纹进度：< 0 未开始；0..1 扩散中；到 1 即消失。 */
        public float ripple1 = -1f;
        public float ripple2 = -1f;
        /** 标题 / 副标题 / 状态行 / 跳过提示的透明度。 */
        public float titleAlpha;
        public float subAlpha;
        public float calibAlpha;
        public float readyAlpha;
        public float hintAlpha;
        /** 标题从下方 18dp 上浮的距离（dp）。 */
        public float titleLiftDp = TITLE_LIFT_DP;
        /** 退场遮罩：0 = 尚未开始（全屏可见），1 = 完全收缩（全部露出主界面）。 */
        public float exit;
    }

    /** 计算 tMs 时刻的帧状态；tMs 超界会被钳到 [0, TOTAL_MS]。 */
    public static State at(int tMs) {
        int t = tMs < 0 ? 0 : (tMs > TOTAL_MS ? TOTAL_MS : tMs);
        State s = new State();

        // 1) 入场：tile 尺寸/位置进度（easeOutBack，末端精确为 1）+ 入场倾斜（sin 半波，起止 0）
        s.tileEntry = Motion.easeOutBack(t / (float) ENTRY_MS, ENTRY_OVERSHOOT);
        float ep = Motion.clamp01(t / (float) ENTRY_MS);
        s.tileTilt = -TILE_TILT_DEG * (float) Math.sin(Math.PI * ep);

        // 2) 玻璃高光 & 表盘扫描弧
        s.sheen = window(t, SHEEN_AT, SHEEN_MS);
        s.sweep = window(t, SWEEP_AT, SWEEP_MS);
        // 扫描弧：开始 120ms 淡入；到 LOCK_AT-180 起 180ms 淡出，锁定时恰好让位给闪光
        float sweepIn = Motion.easeOutCubic((t - SWEEP_AT) / 120f);
        float sweepOut = 1f - Motion.easeInOut((t - (LOCK_AT - 180)) / 180f);
        s.sweepAlpha = t < SWEEP_AT ? 0f : sweepIn * sweepOut;

        // 3) 指针：0 → -SPIN_DEG（被拨动，easeOutCubic 末速 0）→ 弹簧回正（带一次可见正过冲）
        if (t > SPIN_AT) {
            if (t < SETTLE_AT) {
                s.needleAngle = -SPIN_DEG * Motion.easeOutCubic((t - SPIN_AT) / (float) SPIN_MS);
            } else {
                float dt = (t - SETTLE_AT) / 1000f;
                float sp = Motion.spring(dt, SETTLE_OMEGA, SETTLE_ZETA);
                float ang = -SPIN_DEG * (1f - sp);
                // 2.19：1700ms 时间轴下 SETTLE_AT(460)→EXIT_AT(1300) 只有 840ms，ω14.5/ζ.62 的弹簧
                // 在退场点仍有 ~0.17° 的不可见残差。包络（SPIN_DEG·e^(-ζωt)）衰减到 0.3° 以内即视为
                // 静止归北（纯函数、无状态），避免把 0.17° 残差当成动画，也保证减弱动效的静态帧严格归零。
                if (dt > 0f && SPIN_DEG * (float) Math.exp(-SETTLE_ZETA * SETTLE_OMEGA * dt) < 0.3f) ang = 0f;
                s.needleAngle = ang;
            }
        }

        // 4) 锁定：轴心脉动 + 辉光 + 瞬时闪光 + 两圈定位波纹
        float pulse = (float) Math.sin(Math.PI * Motion.clamp01((t - LOCK_AT) / (float) HUB_PULSE_MS));
        s.hubScale = 1f + HUB_PULSE_SCALE * pulse;
        s.lockGlow = Motion.easeOutCubic((t - LOCK_AT) / (float) LOCK_GLOW_MS);
        s.lockFlash = t < LOCK_AT ? 0f : 1f - Motion.easeOutCubic((t - LOCK_AT) / (float) LOCK_FLASH_MS);
        s.ripple1 = window(t, LOCK_AT, RIPPLE_MS);
        s.ripple2 = window(t, LOCK_AT + RIPPLE2_OFFSET, RIPPLE_MS);

        // 5) 文案：标题 / 副标题 / 状态行 / 跳过提示
        float te = Motion.easeOutCubic((t - TITLE_AT) / (float) TITLE_MS);
        s.titleAlpha = te;
        s.titleLiftDp = TITLE_LIFT_DP * (1f - te);
        s.subAlpha = Motion.easeOutCubic((t - SUB_AT) / (float) SUB_MS);
        float calibIn = Motion.easeOutCubic((t - CALIB_AT) / (float) CALIB_MS);
        float calibOut = Motion.clamp01((t - CALIB_OUT_AT) / (float) CALIB_OUT_MS);
        s.calibAlpha = calibIn * (1f - calibOut);
        s.readyAlpha = Motion.easeOutCubic((t - READY_AT) / (float) READY_MS);
        s.hintAlpha = Motion.easeOutCubic((t - HINT_AT) / (float) HINT_MS);

        // 6) 退场遮罩
        if (t > EXIT_AT) {
            s.exit = Motion.easeInOut((t - EXIT_AT) / (float) EXIT_MS);
        }
        return s;
    }

    /** 进度窗口：未开始为 -1；窗口内 0..1 线性推进；结束后停在 1。 */
    private static float window(int t, int at, int dur) {
        if (t < at) return -1f;
        return Motion.clamp01((t - at) / (float) dur);
    }
}
