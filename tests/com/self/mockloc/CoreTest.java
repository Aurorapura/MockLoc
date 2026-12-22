package com.self.mockloc;

/**
 * 纯 JVM 单元测试：覆盖坐标换算、距离/方位、配速与时长的格式化。
 * 不依赖 Android，可直接用 java 运行；任何断言失败以退出码 1 结束。
 */
public final class CoreTest {

    private static int failed = 0;
    private static int passed = 0;

    public static void main(String[] args) {
        testGcjRoundTrip();
        testDistance();
        testBearing();
        testOffset();
        testOutOfChina();
        testFormats();
        testParseLatLng();
        testMotion();
        testLaunchTimeline();

        System.out.println("通过 " + passed + " 项，失败 " + failed + " 项");
        if (failed > 0) System.exit(1);
    }

    // ---- Geo ----

    private static void testGcjRoundTrip() {
        double[][] pts = {
                {31.230400, 121.473700},   // 上海
                {39.908700, 116.397500},   // 北京
                {30.258300, 120.216100},   // 杭州
                {45.750000, 126.650000},   // 哈尔滨
        };
        for (double[] p : pts) {
            double[] wgs = Geo.gcj2wgs(p[0], p[1]);
            double[] back = Geo.wgs2gcj(wgs[0], wgs[1]);
            near("gcj→wgs→gcj lat @" + p[0], p[0], back[0], 1e-6);
            near("gcj→wgs→gcj lng @" + p[1], p[1], back[1], 1e-6);
        }
    }

    private static void testDistance() {
        // 赤道上经度 0.001 度约 111.32 米
        near("赤道 0.001°", 111.32, Geo.distance(0, 0, 0.001, 0), 1.0);
        // 纬度 0.001 度在任何经度都约 111.32 米
        near("纬度 0.001°", 111.32, Geo.distance(30, 120, 30.001, 120), 1.0);
        // 同点距离为 0
        near("同点", 0, Geo.distance(31.23, 121.47, 31.23, 121.47), 1e-6);
    }

    private static void testBearing() {
        near("正北", 0, Geo.bearing(0, 0, 0.001, 0), 0.5);
        near("正东", 90, Geo.bearing(0, 0, 0, 0.001), 0.5);
        near("正南", 180, Geo.bearing(0.001, 0, 0, 0), 0.5);
        near("正西", 270, Geo.bearing(0, 0.001, 0, 0), 0.5);
    }

    private static void testOffset() {
        double[] north = Geo.offset(0, 0, 100, 0);
        near("北移 100m", 100, Geo.distance(0, 0, north[0], north[1]), 0.5);
        double[] east = Geo.offset(0, 0, 100, 90);
        near("东移 100m", 100, Geo.distance(0, 0, east[0], east[1]), 0.5);
        // 挪 1 公里再折回，应回到原点附近
        double[] far = Geo.offset(31.23, 121.47, 1000, 45);
        double[] back = Geo.offset(far[0], far[1], 1000, 225);
        near("往返 lat", 31.23, back[0], 1e-4);
        near("往返 lng", 121.47, back[1], 1e-4);
    }

    private static void testOutOfChina() {
        double[] sf = Geo.gcj2wgs(37.7749, -122.4194);
        near("境外不做偏移 lat", 37.7749, sf[0], 1e-9);
        near("境外不做偏移 lng", -122.4194, sf[1], 1e-9);
        expectTrue("境外判定", Geo.outOfChina(37.7749, -122.4194));
        expectTrue("境内判定", !Geo.outOfChina(31.23, 121.47));
    }

    // ---- Formats ----

    private static void testFormats() {
        eq("配速 3 m/s", "5'33\"", Formats.pace(3f));
        eq("配速 4 m/s", "4'10\"", Formats.pace(4f));
        eq("配速 0.05", "--", Formats.pace(0.05f));
        eq("时钟 0", "0:00", Formats.clock(0));
        eq("时钟 125", "2:05", Formats.clock(125));
        eq("时钟负数", "0:00", Formats.clock(-5));
        eq("公里 1234", "1.23 km", Formats.km(1234));
        eq("公里 0", "0.00 km", Formats.km(0));
        eq("时长 45s", "45 秒", Formats.duration(45));
        eq("时长 125s", "2 分钟", Formats.duration(125));
        eq("时长 3600s", "1 小时 0 分", Formats.duration(3600));

        // 2.13：速度预设命名（运行状态 / 悬浮条 / 设置页共用同一套叫法）
        eq("预设 1.4", "步行", Formats.speedPreset(1.4f));
        eq("预设 3", "跑步", Formats.speedPreset(3f));
        eq("预设 5", "骑行", Formats.speedPreset(5f));
        eq("预设 15", "驾车", Formats.speedPreset(15f));
        eq("预设 1.42 仍算步行", "步行", Formats.speedPreset(1.42f));
        eq("预设 0.8", "自定义", Formats.speedPreset(0.8f));
        eq("预设 4.5", "自定义", Formats.speedPreset(4.5f));
        eq("预设 0", "自定义", Formats.speedPreset(0f));
        eq("速度文案 1.4", "步行 1.4 m/s", Formats.speedText(1.4f));
        eq("速度文案 3", "跑步 3.0 m/s", Formats.speedText(3f));
        eq("速度文案 4.5", "自定义 4.5 m/s", Formats.speedText(4.5f));
    }

    // ---- 2.19 坐标输入解析（Geo.parseLatLng：搜索框里直接写经纬度）----

    private static void testParseLatLng() {
        // 合法：半角逗号 / 空格 / 中文「坐标：」前缀 + 全角逗号；返回 {lat, lng} 且 GCJ-02 原样不偏移
        double[] a = Geo.parseLatLng("31.2304,121.4737");
        expectTrue("半角逗号应解析成功", a != null);
        if (a != null) {
            near("半角逗号 lat", 31.2304, a[0], 1e-9);
            near("半角逗号 lng", 121.4737, a[1], 1e-9);
        }
        double[] b = Geo.parseLatLng("31.2304 121.4737");
        expectTrue("空格分隔应解析成功", b != null);
        if (b != null) {
            near("空格 lat", 31.2304, b[0], 1e-9);
            near("空格 lng", 121.4737, b[1], 1e-9);
        }
        double[] c = Geo.parseLatLng("坐标：31.2304，121.4737");
        expectTrue("「坐标：」前缀 + 全角逗号应解析成功", c != null);
        if (c != null) {
            near("坐标前缀 lat", 31.2304, c[0], 1e-9);
            near("坐标前缀 lng", 121.4737, c[1], 1e-9);
        }
        // 其余文档允许的写法：英文前缀 / 度符号 / 负数（南纬西经）
        double[] d = Geo.parseLatLng(" 坐标: -33.8688° 151.2093° ");
        expectTrue("负纬度 + 度符号 + 英文冒号应解析成功", d != null);
        if (d != null) {
            near("负纬 lat", -33.8688, d[0], 1e-9);
            near("负纬 lng", 151.2093, d[1], 1e-9);
        }

        // 非法：地点名 / 越界 / 缺一个数 / null / 多一个数 / 夹带文字 → 一律 null（调用方回落到正常地点搜索）
        expectTrue("地点名「人民广场」不应当作坐标", Geo.parseLatLng("人民广场") == null);
        expectTrue("纬度 91 越界应拒绝", Geo.parseLatLng("91,121") == null);
        expectTrue("经度 181 越界应拒绝", Geo.parseLatLng("31.23,181") == null);
        expectTrue("只给一个数应拒绝", Geo.parseLatLng("31.23") == null);
        expectTrue("null 应拒绝", Geo.parseLatLng(null) == null);
        expectTrue("空串应拒绝", Geo.parseLatLng("") == null);
        expectTrue("三个数应拒绝", Geo.parseLatLng("31.2304,121.4737,5") == null);
        expectTrue("夹带文字应拒绝", Geo.parseLatLng("上海 31.2304,121.4737") == null);
        expectTrue("只有前缀没有数字应拒绝", Geo.parseLatLng("坐标：") == null);
    }

    // ---- Motion（2.14 动效参数纯数学层）----

    private static void testMotion() {
        // 缓动曲线：端点精确、值域 [0,1]（easeOutBack 允许过冲但终点必须收敛到 1）
        near("easeOutCubic 0", 0, Motion.easeOutCubic(0f), 1e-9);
        near("easeOutCubic 1", 1, Motion.easeOutCubic(1f), 1e-9);
        near("easeOutCubic 0.5", 0.875, Motion.easeOutCubic(0.5f), 1e-6);
        near("easeInCubic 0.5", 0.125, Motion.easeInCubic(0.5f), 1e-6);
        near("easeInOut 0", 0, Motion.easeInOut(0f), 1e-9);
        near("easeInOut 1", 1, Motion.easeInOut(1f), 1e-9);
        near("easeInOut 0.5", 0.5, Motion.easeInOut(0.5f), 1e-6);
        near("easeOutBack 0", 0, Motion.easeOutBack(0f), 1e-9);
        near("easeOutBack 1", 1, Motion.easeOutBack(1f), 1e-9);
        // 过冲：中途必须越过 1（证明「Q 弹」存在），但峰值不过分（<1.2）
        float peak = 0f;
        for (int i = 0; i <= 100; i++) {
            float v = Motion.easeOutBack(i / 100f, 1.15f);
            if (v > peak) peak = v;
        }
        expectTrue("easeOutBack(1.15) 应过冲 >1，实际峰值 " + peak, peak > 1.01f);
        expectTrue("easeOutBack(1.15) 过冲应克制 <1.2，实际峰值 " + peak, peak < 1.2f);
        // 越界输入被 clamp，不会把动画推飞
        near("easeOutCubic(-1) clamp", 0, Motion.easeOutCubic(-1f), 1e-9);
        near("easeOutCubic(2) clamp", 1, Motion.easeOutCubic(2f), 1e-9);

        // 弹簧解析解：起点 0、长时间收敛到 1、临界阻尼不过冲
        near("spring t=0", 0, Motion.spring(0f), 1e-9);
        near("spring 收敛", 1, Motion.spring(5f), 1e-4);
        expectTrue("spring 临界阻尼 zeta=1 无过冲 @0.1", Motion.spring(0.1f, 22f, 1f) <= 1f);
        // 默认参数（ζ=0.62）应有一次可见但克制的过冲
        float sp = 0f;
        for (int i = 0; i <= 200; i++) {
            float v = Motion.spring(i / 20f);
            if (v > sp) sp = v;
        }
        expectTrue("默认弹簧应过冲 >1（实际 " + sp + "）", sp > 1.01f);
        expectTrue("默认弹簧过冲 <1.25（实际 " + sp + "）", sp < 1.25f);
        // 按下缩放/下沉参数在合理区间：既有反馈又不夸张
        expectTrue("PRESS_SCALE 在 0.90–0.99", Motion.PRESS_SCALE >= 0.90f && Motion.PRESS_SCALE <= 0.99f);
        expectTrue("PRESS_DEPTH_DP 在 2–6dp", Motion.PRESS_DEPTH_DP >= 2f && Motion.PRESS_DEPTH_DP <= 6f);
        // 时长：按压要快、回弹不拖沓（<=350ms）
        expectTrue("PRESS_MS 60–150", Motion.PRESS_MS >= 60 && Motion.PRESS_MS <= 150);
        expectTrue("RELEASE_MS 180–350", Motion.RELEASE_MS >= 180 && Motion.RELEASE_MS <= 350);
        // 2.18.1：bumpScale 首尾必须精确为 1（旧 bounceOnce 残留 1.08），峰值 = 1+peak
        near("bumpScale(0)=1", 1, Motion.bumpScale(0f, 0.06f), 1e-9);
        near("bumpScale(1)=1", 1, Motion.bumpScale(1f, 0.06f), 1e-9);
        // 峰值出现在 easeOutCubic(t)=0.5 → t=1-cbrt(0.5)≈0.2063，此时 sin(π/2)=1 → 1+peak
        near("bumpScale 峰值 = 1+peak", 1.06f, Motion.bumpScale(1f - (float) Math.cbrt(0.5f), 0.06f), 1e-5);
        // t=0.5 已在回落段（easeOutCubic=0.875 → sin=0.3827 → ≈1.023）
        near("bumpScale(0.5) 回落段", 1.02296f, Motion.bumpScale(0.5f, 0.06f), 1e-4);
        float bp = 0f;
        for (int i = 0; i <= 100; i++) {
            float v = Motion.bumpScale(i / 100f, 0.06f);
            if (v > bp) bp = v;
        }
        expectTrue("bumpScale 峰值在 (1.04, 1.0601]：实际 " + bp, bp > 1.04f && bp <= 1.0601f);
        expectTrue("BUMP_MS 150–300", Motion.BUMP_MS >= 150 && Motion.BUMP_MS <= 300);
        // 阈值工具
        near("clamp01 下界", 0, Motion.clamp01(-0.5f), 1e-9);
        near("clamp01 上界", 1, Motion.clamp01(1.5f), 1e-9);
        near("lerp 中点", 5, Motion.lerp(0f, 10f, 0.5f), 1e-6);
        near("sec(260)", 0.26, Motion.sec(260), 1e-6);
    }

    // ---- 2.15 开启动画时间轴 ----

    private static void testLaunchTimeline() {
        // 2.19 重定时（study-4 §4.2 S1）：总长 1700ms；EXIT_AT 1300 + EXIT_MS 400；
        // 主界面入场叠在遮罩收缩段（1300–1700），减弱动效静态帧只停 REDUCED_HOLD_MS=360ms。
        near("开启动画总时长 = 1700ms（2.19 §4.2 S1）", 1700, LaunchTimeline.TOTAL_MS, 0);
        near("TOTAL_MS = EXIT_AT + EXIT_MS", LaunchTimeline.EXIT_AT + LaunchTimeline.EXIT_MS,
                LaunchTimeline.TOTAL_MS, 0);
        near("EXIT_AT = 1300", 1300, LaunchTimeline.EXIT_AT, 0);
        near("EXIT_MS = 400", 400, LaunchTimeline.EXIT_MS, 0);
        near("REDUCED_HOLD_MS = 360", 360, LaunchTimeline.REDUCED_HOLD_MS, 0);
        near("SETTLE_AT = SPIN_AT + SPIN_MS", LaunchTimeline.SPIN_AT + LaunchTimeline.SPIN_MS,
                LaunchTimeline.SETTLE_AT, 0);

        // ---- 2.19 §4.2 时间表逐项（毫秒；防止以后调某个常量时漏改相邻阶段）----
        // ENTRY 0–520（easeOutBack .9, ±8°）
        near("ENTRY 0–520", 520, LaunchTimeline.ENTRY_MS, 0);
        near("ENTRY_OVERSHOOT=0.9", 0.9, LaunchTimeline.ENTRY_OVERSHOOT, 1e-6);
        near("TILE_TILT_DEG=8", 8, LaunchTimeline.TILE_TILT_DEG, 1e-6);
        // SPIN 160–460（−300°, easeOutCubic）→ SETTLE_AT 460（ω=14.5, ζ=0.62）
        near("SPIN_AT=160", 160, LaunchTimeline.SPIN_AT, 0);
        near("SPIN_MS=300", 300, LaunchTimeline.SPIN_MS, 0);
        near("SETTLE_AT=460", 460, LaunchTimeline.SETTLE_AT, 0);
        near("SPIN_DEG=300", 300, LaunchTimeline.SPIN_DEG, 1e-6);
        near("SETTLE_OMEGA=14.5", 14.5, LaunchTimeline.SETTLE_OMEGA, 1e-6);
        near("SETTLE_ZETA=0.62", 0.62, LaunchTimeline.SETTLE_ZETA, 1e-6);
        // SWEEP 160–820；SHEEN 240–820（与扫描弧同步收束；§4.2 表未单列高光，按比例压缩 300/720 → 240/580）
        near("SWEEP_AT=160", 160, LaunchTimeline.SWEEP_AT, 0);
        near("SWEEP_MS=660（160–820）", 660, LaunchTimeline.SWEEP_MS, 0);
        near("SWEEP_AT+SWEEP_MS=820", 820, LaunchTimeline.SWEEP_AT + LaunchTimeline.SWEEP_MS, 0);
        near("SHEEN_AT=240", 240, LaunchTimeline.SHEEN_AT, 0);
        near("SHEEN_MS=580（240–820）", 580, LaunchTimeline.SHEEN_MS, 0);
        // TITLE 520–840（18dp, easeOutCubic）；SUB 640–940
        near("TITLE_AT=520", 520, LaunchTimeline.TITLE_AT, 0);
        near("TITLE_MS=320（520–840）", 320, LaunchTimeline.TITLE_MS, 0);
        near("TITLE_LIFT_DP=18", 18, LaunchTimeline.TITLE_LIFT_DP, 1e-6);
        near("SUB_AT=640", 640, LaunchTimeline.SUB_AT, 0);
        near("SUB_MS=300（640–940）", 300, LaunchTimeline.SUB_MS, 0);
        // CALIB 600–760 / out 760–900；READY 790–1010
        near("CALIB_AT=600", 600, LaunchTimeline.CALIB_AT, 0);
        near("CALIB_MS=160（600–760）", 160, LaunchTimeline.CALIB_MS, 0);
        near("CALIB_OUT_AT=760", 760, LaunchTimeline.CALIB_OUT_AT, 0);
        near("CALIB_OUT_MS=140（760–900）", 140, LaunchTimeline.CALIB_OUT_MS, 0);
        near("READY_AT=790", 790, LaunchTimeline.READY_AT, 0);
        near("READY_MS=220（790–1010）", 220, LaunchTimeline.READY_MS, 0);
        // LOCK_AT 790（+16% 420, flash 420, ripple 520/+130, glow 160）
        near("LOCK_AT=790", 790, LaunchTimeline.LOCK_AT, 0);
        near("HUB_PULSE_MS=420", 420, LaunchTimeline.HUB_PULSE_MS, 0);
        near("HUB_PULSE_SCALE=0.16", 0.16, LaunchTimeline.HUB_PULSE_SCALE, 1e-6);
        near("LOCK_GLOW_MS=160", 160, LaunchTimeline.LOCK_GLOW_MS, 0);
        near("LOCK_FLASH_MS=420", 420, LaunchTimeline.LOCK_FLASH_MS, 0);
        near("RIPPLE_MS=520", 520, LaunchTimeline.RIPPLE_MS, 0);
        near("RIPPLE2_OFFSET=130", 130, LaunchTimeline.RIPPLE2_OFFSET, 0);
        // HINT 1040–1260
        near("HINT_AT=1040", 1040, LaunchTimeline.HINT_AT, 0);
        near("HINT_MS=220（1040–1260）", 220, LaunchTimeline.HINT_MS, 0);
        // 2.19 交叉淡化：READY_AT=790 落在校准文案淡出段（760–900）的 30/140 处 → 还剩 1−30/140 ≈ 0.7857
        near("READY_AT 时校准文案交叉淡化剩余 = 1-(790-760)/140", 0.7857143f,
                LaunchTimeline.at(LaunchTimeline.READY_AT).calibAlpha, 1e-4);
        near("READY_AT 时就绪文案尚为 0", 0, LaunchTimeline.at(LaunchTimeline.READY_AT).readyAlpha, 1e-6);
        // 退场 1300–1700：在 EXIT_AT 处遮罩尚未开始，在 TOTAL_MS 处完全露出
        near("退场前一刻 exit=0", 0, LaunchTimeline.at(LaunchTimeline.EXIT_AT).exit, 0);

        // ---- 入场：tile 从系统开屏图标位置/大小起身，easeOutBack 轻微过冲后精确回到 1 ----
        LaunchTimeline.State z = LaunchTimeline.at(0);
        near("t0 tileEntry=0", 0, z.tileEntry, 1e-6);
        near("t0 tileTilt=0", 0, z.tileTilt, 1e-6);
        near("t0 needleAngle=0", 0, z.needleAngle, 1e-6);
        near("t0 hubScale=1", 1, z.hubScale, 1e-6);
        near("t0 lockGlow=0", 0, z.lockGlow, 1e-6);
        near("t0 lockFlash=0", 0, z.lockFlash, 1e-6);
        near("t0 ripple1=-1", -1, z.ripple1, 1e-6);
        near("t0 ripple2=-1", -1, z.ripple2, 1e-6);
        near("t0 sheen=-1", -1, z.sheen, 1e-6);
        near("t0 sweep=-1", -1, z.sweep, 1e-6);
        near("t0 sweepAlpha=0", 0, z.sweepAlpha, 1e-6);
        near("t0 titleAlpha=0", 0, z.titleAlpha, 1e-6);
        near("t0 subAlpha=0", 0, z.subAlpha, 1e-6);
        near("t0 calibAlpha=0", 0, z.calibAlpha, 1e-6);
        near("t0 readyAlpha=0", 0, z.readyAlpha, 1e-6);
        near("t0 hintAlpha=0", 0, z.hintAlpha, 1e-6);
        near("t0 titleLiftDp", LaunchTimeline.TITLE_LIFT_DP, z.titleLiftDp, 1e-5);
        near("t0 exit=0", 0, z.exit, 1e-6);

        // 钳制：负数按 0 处理，超长按终态处理
        LaunchTimeline.State neg = LaunchTimeline.at(-500);
        near("t<0 钳到 0", z.tileEntry, neg.tileEntry, 0);
        near("t<0 exit=0", 0, neg.exit, 0);
        LaunchTimeline.State late = LaunchTimeline.at(LaunchTimeline.TOTAL_MS + 5000);
        LaunchTimeline.State end = LaunchTimeline.at(LaunchTimeline.TOTAL_MS);
        near("t>总长 钳到终态", end.exit, late.exit, 0);
        near("t>总长 titleAlpha", 1, late.titleAlpha, 0);

        // 入场过冲：中途略大于 1，落定后精确为 1
        float maxEntry = 0f;
        for (int t = 0; t <= LaunchTimeline.ENTRY_MS; t++) {
            float e = LaunchTimeline.at(t).tileEntry;
            if (e > maxEntry) maxEntry = e;
        }
        expectTrue("入场有轻微过冲（峰值 1.005–1.08，实际 " + maxEntry + "）", maxEntry > 1.005f && maxEntry < 1.08f);
        near("入场落定 tileEntry=1", 1, LaunchTimeline.at(LaunchTimeline.ENTRY_MS).tileEntry, 1e-4);
        near("终态 tileEntry=1", 1, end.tileEntry, 1e-4);

        // 入场倾斜：起止 0，中途最大到 -TILE_TILT_DEG
        near("入场前 tileTilt=0", 0, LaunchTimeline.at(LaunchTimeline.ENTRY_MS).tileTilt, 1e-5);
        near("入场中点 tilt 最大", -LaunchTimeline.TILE_TILT_DEG, LaunchTimeline.at(LaunchTimeline.ENTRY_MS / 2).tileTilt, 1e-3);

        // ---- 指针：160ms 起被拨动逆时针甩到 -300°，460ms 后弹簧回正（ω=14.5；一次可见正过冲，随后收敛） ----
        near("拨动前 needleAngle=0", 0, LaunchTimeline.at(LaunchTimeline.SPIN_AT).needleAngle, 1e-6);
        near("拨动中点 easeOutCubic(0.5)", -LaunchTimeline.SPIN_DEG * 0.875,
                LaunchTimeline.at(LaunchTimeline.SPIN_AT + LaunchTimeline.SPIN_MS / 2).needleAngle, 0.05);
        near("甩到底 needleAngle=-SPIN_DEG", -LaunchTimeline.SPIN_DEG,
                LaunchTimeline.at(LaunchTimeline.SETTLE_AT).needleAngle, 1e-3);
        float minAngle = 0f, maxAfterSettle = -1000f;
        int overCount = 0;
        boolean wasOver = false;
        for (int t = LaunchTimeline.SETTLE_AT; t <= LaunchTimeline.EXIT_AT; t++) {
            float a = LaunchTimeline.at(t).needleAngle;
            if (a < minAngle) minAngle = a;
            if (a > maxAfterSettle) maxAfterSettle = a;
            boolean isOver = a > 1.0f; // 明显越过正北，忽略收敛尾部 < 1° 的噪声
            if (isOver && !wasOver) overCount++;
            wasOver = isOver;
        }
        near("甩到最远 -300°", -LaunchTimeline.SPIN_DEG, minAngle, 0.6);
        expectTrue("回正有一次明显正过冲（约 10°–35°，实际 " + maxAfterSettle + "°）",
                maxAfterSettle > 10f && maxAfterSettle < 35f);
        near("可见正过冲只出现一次", 1, overCount, 0);
        expectTrue("退场前弹簧已基本收敛（|角度| < 3°，实际 " + LaunchTimeline.at(LaunchTimeline.EXIT_AT).needleAngle + "°）",
                Math.abs(LaunchTimeline.at(LaunchTimeline.EXIT_AT).needleAngle) < 3f);
        // 2.19：460→1300 只有 840ms，ω14.5/ζ.62 的解析残差在 EXIT_AT 仍有 ~0.17°；包络 < 0.3° 即静止归零
        near("2.19：退场时指针已静止归北（严格为 0）", 0,
                LaunchTimeline.at(LaunchTimeline.EXIT_AT).needleAngle, 1e-6);
        near("归零前残差已很小（EXIT_AT-60 时 |角度| < 0.3°）", 0,
                LaunchTimeline.at(LaunchTimeline.EXIT_AT - 60).needleAngle, 0.3);
        near("终态 needleAngle 回正为 0", 0, end.needleAngle, 0.05);

        // ---- 扫描亮弧：160–820ms，扫 330°；锁定前（790）淡出让位给闪光 ----
        near("扫描前 sweep=-1", -1, LaunchTimeline.at(LaunchTimeline.SWEEP_AT - 1).sweep, 0);
        near("扫描起点 sweep=0", 0, LaunchTimeline.at(LaunchTimeline.SWEEP_AT).sweep, 0);
        near("扫描中点=0.5", 0.5, LaunchTimeline.at(LaunchTimeline.SWEEP_AT + LaunchTimeline.SWEEP_MS / 2).sweep, 1e-4);
        near("扫描终点=1", 1, LaunchTimeline.at(LaunchTimeline.SWEEP_AT + LaunchTimeline.SWEEP_MS).sweep, 0);
        near("扫描弧开始淡入", 0, LaunchTimeline.at(LaunchTimeline.SWEEP_AT).sweepAlpha, 1e-6);
        expectTrue("扫描弧在扫描中段可见", LaunchTimeline.at(LaunchTimeline.SWEEP_AT + LaunchTimeline.SWEEP_MS / 2).sweepAlpha > 0.6f);
        near("锁定时扫描弧让位", 0, LaunchTimeline.at(LaunchTimeline.LOCK_AT).sweepAlpha, 1e-6);
        expectTrue("扫描角度 320–340°", LaunchTimeline.SWEEP_DEG >= 320f && LaunchTimeline.SWEEP_DEG <= 340f);

        // ---- 玻璃高光：240–820ms 扫过一次（与扫描弧同步收束） ----
        near("高光前 sheen=-1", -1, LaunchTimeline.at(LaunchTimeline.SHEEN_AT - 1).sheen, 0);
        near("高光中点=0.5", 0.5, LaunchTimeline.at(LaunchTimeline.SHEEN_AT + LaunchTimeline.SHEEN_MS / 2).sheen, 1e-4);
        near("高光结束=1", 1, LaunchTimeline.at(LaunchTimeline.SHEEN_AT + LaunchTimeline.SHEEN_MS).sheen, 0);

        // ---- 锁定：790ms，轴心脉冲 16%（420ms）、辉光 160ms、瞬时闪光 420ms、两圈波纹 520ms（+130） ----
        near("锁定前 hubScale=1", 1, LaunchTimeline.at(LaunchTimeline.LOCK_AT - 1).hubScale, 1e-6);
        float hubMax = 1f;
        for (int t = LaunchTimeline.LOCK_AT; t <= LaunchTimeline.LOCK_AT + LaunchTimeline.HUB_PULSE_MS; t++) {
            float h = LaunchTimeline.at(t).hubScale;
            if (h > hubMax) hubMax = h;
        }
        near("轴心脉冲峰值 1.16", 1.16, hubMax, 0.01);
        near("锁定前 lockGlow=0", 0, LaunchTimeline.at(LaunchTimeline.LOCK_AT - 1).lockGlow, 1e-6);
        near("锁定瞬间 lockGlow=0", 0, LaunchTimeline.at(LaunchTimeline.LOCK_AT).lockGlow, 1e-6);
        near("锁定辉光在 LOCK_GLOW_MS 后到 1", 1,
                LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.LOCK_GLOW_MS).lockGlow, 1e-4);
        near("锁定时闪光=1", 1, LaunchTimeline.at(LaunchTimeline.LOCK_AT).lockFlash, 1e-6);
        near("闪光在 LOCK_FLASH_MS 后衰减到 0", 0,
                LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.LOCK_FLASH_MS).lockFlash, 1e-4);
        near("闪光衰减中途介于 0 与 1", 0.125, LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.LOCK_FLASH_MS / 2).lockFlash, 1e-3);

        // 两圈定位波纹：790 / 920 起，各 520ms 0→1；未开始 -1，结束后停在 1
        near("波纹1未开始", -1, LaunchTimeline.at(LaunchTimeline.LOCK_AT - 1).ripple1, 0);
        near("波纹1起点=0", 0, LaunchTimeline.at(LaunchTimeline.LOCK_AT).ripple1, 0);
        near("波纹2未开始", -1, LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.RIPPLE2_OFFSET - 1).ripple2, 0);
        near("波纹2起点=0", 0, LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.RIPPLE2_OFFSET).ripple2, 0);
        near("波纹1中点=0.5", 0.5, LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.RIPPLE_MS / 2).ripple1, 1e-4);
        near("波纹1结束=1", 1, LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.RIPPLE_MS).ripple1, 0);
        near("波纹2结束=1", 1, LaunchTimeline.at(LaunchTimeline.LOCK_AT + LaunchTimeline.RIPPLE2_OFFSET + LaunchTimeline.RIPPLE_MS).ripple2, 0);

        // ---- 文案：标题 / 副标题 / 状态行（校准 → 就绪）/ 跳过提示 ----
        near("标题起点 alpha=0", 0, LaunchTimeline.at(LaunchTimeline.TITLE_AT).titleAlpha, 0);
        near("标题中点 easeOutCubic(0.5)", 0.875, LaunchTimeline.at(LaunchTimeline.TITLE_AT + LaunchTimeline.TITLE_MS / 2).titleAlpha, 1e-3);
        near("标题结束 alpha=1", 1, LaunchTimeline.at(LaunchTimeline.TITLE_AT + LaunchTimeline.TITLE_MS).titleAlpha, 0);
        near("标题到位后 lift=0", 0, LaunchTimeline.at(LaunchTimeline.TITLE_AT + LaunchTimeline.TITLE_MS).titleLiftDp, 1e-4);
        expectTrue("标题上浮途中 lift 递减", LaunchTimeline.at(LaunchTimeline.TITLE_AT + 100).titleLiftDp
                < LaunchTimeline.at(LaunchTimeline.TITLE_AT + 50).titleLiftDp);
        near("副标题起点", 0, LaunchTimeline.at(LaunchTimeline.SUB_AT).subAlpha, 0);
        near("副标题终点", 1, LaunchTimeline.at(LaunchTimeline.SUB_AT + LaunchTimeline.SUB_MS).subAlpha, 0);

        near("状态行校准文案起点", 0, LaunchTimeline.at(LaunchTimeline.CALIB_AT).calibAlpha, 0);
        near("状态行校准文案可见（到 CALIB_AT+CALIB_MS 时为 1）", 1,
                LaunchTimeline.at(LaunchTimeline.CALIB_AT + LaunchTimeline.CALIB_MS).calibAlpha, 1e-4);
        near("校准文案开始淡出后到 0", 0,
                LaunchTimeline.at(LaunchTimeline.CALIB_OUT_AT + LaunchTimeline.CALIB_OUT_MS).calibAlpha, 1e-4);
        near("就绪文案起点", 0, LaunchTimeline.at(LaunchTimeline.READY_AT).readyAlpha, 0);
        near("就绪文案终点", 1, LaunchTimeline.at(LaunchTimeline.READY_AT + LaunchTimeline.READY_MS).readyAlpha, 0);
        near("锁定时就绪文案尚为 0", 0, LaunchTimeline.at(LaunchTimeline.LOCK_AT).readyAlpha, 1e-6);
        expectTrue("校准文案先于就绪文案出现", LaunchTimeline.CALIB_AT < LaunchTimeline.READY_AT);
        expectTrue("就绪文案在退场前已完全可见",
                LaunchTimeline.READY_AT + LaunchTimeline.READY_MS <= LaunchTimeline.EXIT_AT);

        near("跳过提示起点", 0, LaunchTimeline.at(LaunchTimeline.HINT_AT).hintAlpha, 0);
        near("跳过提示终点", 1, LaunchTimeline.at(LaunchTimeline.HINT_AT + LaunchTimeline.HINT_MS).hintAlpha, 0);
        expectTrue("跳过提示在退场前已完全可见", LaunchTimeline.HINT_AT + LaunchTimeline.HINT_MS <= LaunchTimeline.EXIT_AT);

        // ---- 退场圆形遮罩：1300ms 起，400ms 内 easeInOut 0→1，终态完全露出主界面 ----
        near("退场前 exit=0", 0, LaunchTimeline.at(LaunchTimeline.EXIT_AT).exit, 0);
        near("退场 1/4 处 easeInOut=0.0625", 0.0625, LaunchTimeline.at(LaunchTimeline.EXIT_AT + LaunchTimeline.EXIT_MS / 4).exit, 1e-4);
        near("退场中点=0.5", 0.5, LaunchTimeline.at(LaunchTimeline.EXIT_AT + LaunchTimeline.EXIT_MS / 2).exit, 1e-4);
        near("退场终点 exit=1", 1, LaunchTimeline.at(LaunchTimeline.TOTAL_MS).exit, 0);

        // ---- 全程扫描：无 NaN、各单调量不回退、各透明度/缩放始终在 [0,1] ----
        float prevExit = -1f, prevTitle = -1f, prevSub = -1f, prevHint = -1f, prevReady = -1f, prevGlow = -1f;
        boolean monotonic = true, ranged = true, finite = true;
        for (int t = -50; t <= LaunchTimeline.TOTAL_MS + 50; t++) {
            LaunchTimeline.State s = LaunchTimeline.at(t);
            if (Float.isNaN(s.tileEntry) || Float.isNaN(s.tileTilt) || Float.isNaN(s.needleAngle) || Float.isNaN(s.exit)
                    || Float.isNaN(s.titleAlpha) || Float.isNaN(s.subAlpha) || Float.isNaN(s.readyAlpha)
                    || Float.isNaN(s.hintAlpha) || Float.isNaN(s.hubScale) || Float.isNaN(s.lockGlow)
                    || Float.isNaN(s.lockFlash) || Float.isNaN(s.sweepAlpha)) finite = false;
            if (s.exit < prevExit || s.titleAlpha < prevTitle || s.subAlpha < prevSub
                    || s.hintAlpha < prevHint || s.readyAlpha < prevReady || s.lockGlow < prevGlow) monotonic = false;
            prevExit = s.exit;
            prevTitle = s.titleAlpha;
            prevSub = s.subAlpha;
            prevHint = s.hintAlpha;
            prevReady = s.readyAlpha;
            prevGlow = s.lockGlow;
            if (s.exit < 0f || s.exit > 1f || s.titleAlpha < 0f || s.titleAlpha > 1f || s.subAlpha < 0f
                    || s.subAlpha > 1f || s.hintAlpha < 0f || s.hintAlpha > 1f
                    || s.calibAlpha < 0f || s.calibAlpha > 1f || s.readyAlpha < 0f || s.readyAlpha > 1f
                    || s.sweepAlpha < 0f || s.sweepAlpha > 1f || s.lockGlow < 0f || s.lockGlow > 1f
                    || s.lockFlash < 0f || s.lockFlash > 1f) {
                ranged = false;
            }
            if (s.tileEntry < -0.1f || s.tileEntry > 1.1f) ranged = false;
            if (s.hubScale < 0.99f || s.hubScale > 1.17f) ranged = false;
            if (s.titleLiftDp < -1e-3f || s.titleLiftDp > LaunchTimeline.TITLE_LIFT_DP + 1e-3f) ranged = false;
        }
        expectTrue("时间轴全程数值有限", finite);
        expectTrue("退场/标题/副标题/提示/就绪/辉光单调不回退", monotonic);
        expectTrue("透明度、缩放、位移均在合法范围", ranged);

        // 终态：所有元素都停在确定的最终值（退场完成后画面收干净）
        near("终态 titleAlpha=1", 1, end.titleAlpha, 0);
        near("终态 subAlpha=1", 1, end.subAlpha, 0);
        near("终态 hintAlpha=1", 1, end.hintAlpha, 0);
        near("终态 readyAlpha=1", 1, end.readyAlpha, 0);
        near("终态 calibAlpha=0", 0, end.calibAlpha, 1e-6);
        near("终态 sweepAlpha=0", 0, end.sweepAlpha, 1e-6);
        near("终态 lockFlash=0", 0, end.lockFlash, 1e-4);
        near("终态 hubScale=1", 1, end.hubScale, 1e-4);
        near("终态 tileTilt=0", 0, end.tileTilt, 1e-5);
        near("终态 exit=1", 1, end.exit, 0);
    }

    // ---- 断言 ----

    private static void near(String name, double expect, double actual, double tol) {
        if (Math.abs(expect - actual) <= tol) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name + ": 期望 " + expect + "，实际 " + actual);
        }
    }

    private static void eq(String name, String expect, String actual) {
        if (expect == null ? actual == null : expect.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name + ": 期望 [" + expect + "]，实际 [" + actual + "]");
        }
    }

    private static void expectTrue(String name, boolean v) {
        if (v) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name);
        }
    }
}
