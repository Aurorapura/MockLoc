package com.self.mockloc;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 前台服务：注册 gps / network / fused 三个测试 provider，并每秒写入一次位置。
 * 输入坐标一律按 GCJ-02（高德/腾讯地图）解释，写入系统前转成 WGS-84。
 *
 * 支持运行中暂停、实时调速、摇杆方向控制；暂停时仍持续上报最后位置，
 * 避免目标应用因为定位中断而闪回真实位置。
 */
public class MockService extends Service {

    public static final String ACTION_START = "com.self.mockloc.START";
    public static final String ACTION_STOP = "com.self.mockloc.STOP";
    public static final String ACTION_PAUSE = "com.self.mockloc.PAUSE";
    public static final String ACTION_RESUME = "com.self.mockloc.RESUME";
    public static final String ACTION_SPEED = "com.self.mockloc.SPEED";
    public static final String ACTION_JOYSTICK = "com.self.mockloc.JOYSTICK";

    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_LAT = "lat";
    public static final String EXTRA_LNG = "lng";
    public static final String EXTRA_SPEED = "speed";
    public static final String EXTRA_ACC = "acc";
    public static final String EXTRA_TLAT = "tlat";
    public static final String EXTRA_TLNG = "tlng";
    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_LOOP = "loop";
    public static final String EXTRA_JOY_BEARING = "joy_bearing";
    public static final String EXTRA_JOY_SPEED = "joy_speed";

    public static final String MODE_FIXED = "fixed";
    public static final String MODE_MOVE = "move";
    public static final String MODE_ROUTE = "route";
    public static final String MODE_JOYSTICK = "joystick";

    /** UI 轮询用的状态快照。 */
    public static class Status {
        public static volatile boolean running = false;
        public static volatile boolean paused = false;
        public static volatile double lat = 0, lng = 0;
        /** 已走米数 / 总长米数；非路线模式 total 为 0。 */
        public static volatile double progress = 0, total = 0;
        public static volatile float bearing = 0, speed = 0;
        public static volatile String note = "";
        public static volatile String providers = "";
        public static volatile String mode = "";
        /** atStart=已在起点准备出发，route=沿路线，其他为空。 */
        public static volatile String phase = "";

        public static boolean hasProgress() {
            return total > 0;
        }

        public static double ratio() {
            return total <= 0 ? 0 : Math.max(0, Math.min(1, progress / total));
        }

        /** 按当前速度估算剩余秒数；速度为 0 时返回 -1。 */
        public static long remainingSeconds() {
            if (total <= 0 || speed <= 0.01f) return -1;
            return Math.max(0, (long) ((total - progress) / speed));
        }
    }

    /** 写入频率：1 秒一次对采样更快的目标应用不够，常见跑步类 App 每 1~2 秒取一次，这里给 4 Hz。 */
    private static final long TICK_MS = 250;
    private static final String CHANNEL_ID = "mock";
    private static final int NOTIF_ID = 1001;

    private LocationManager lm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final List<String> registered = new ArrayList<>();

    private String mode = MODE_FIXED;
    private double curLat, curLng;     // GCJ-02
    private double targetLat, targetLng;
    private float speed, accuracy = 5f;
    private float bearing = 0f;
    private double altitude = 45;
    private long lastTick;
    private int tickCount;

    /** 路线模式：GCJ 折线、当前段、段内已走米数。 */
    private double[][] path;
    private boolean loop;
    /** 本次停止是否由“到达目标距离”触发：shutdown 时保留原因，不覆盖成笼统的“已停止”。 */
    private boolean targetReached;
    private int seg;
    private double segDone;
    private boolean arrived;

    /** 路线阶段：位置先直接设到起点，短暂停留后再开始沿路线移动。 */
    private float routeSpeed;
    private double startDelay;

    /** 摇杆模式：由悬浮摇杆广播过来的方向与速度。 */
    private float joyBearing = 0f, joySpeed = 0f;

    private JoystickView joystick;
    private FloatHud hud;
    private android.view.WindowManager.LayoutParams hudLp;
    private long startedAt;
    private android.view.WindowManager wm;
    private android.view.WindowManager.LayoutParams joyLp;

    private final BroadcastReceiver joyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            joyBearing = intent.getFloatExtra(EXTRA_JOY_BEARING, joyBearing);
            joySpeed = intent.getFloatExtra(EXTRA_JOY_SPEED, joySpeed);
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            // 防重入：先摘掉自身，避免 onStartCommand 重复 post 造成多条链并存
            handler.removeCallbacks(this);
            try {
                tick();
            } catch (Throwable t) {
                Status.note = "写入失败: " + t.getClass().getSimpleName();
            }
            long delay = TICK_MS - ((SystemClock.elapsedRealtime() - lastTick) % TICK_MS);
            handler.postDelayed(this, Math.max(20, delay));
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        IntentFilter f = new IntentFilter(ACTION_JOYSTICK);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(joyReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(joyReceiver, f);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            // 系统重启服务但没带参数：不猜测配置，明确清理后退出，避免界面与实际状态不一致
            Status.running = false;
            Status.paused = false;
            Status.note = "服务被系统重启，已停止";
            hideJoystick();
            hideHud();
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {
            shutdown();
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE.equals(action)) {
            if (Status.running) {
                Status.paused = true;
                Status.note = "已暂停";
                notifyStatus();
            }
            return START_STICKY;
        }
        if (ACTION_RESUME.equals(action)) {
            if (Status.running) {
                Status.paused = false;
                lastTick = SystemClock.elapsedRealtime();
                notifyStatus();
            }
            return START_STICKY;
        }
        if (ACTION_SPEED.equals(action)) {
            if (Status.running) {
                speed = intent.getFloatExtra(EXTRA_SPEED, speed);
                routeSpeed = speed;
                Status.speed = speed;
                notifyStatus();
            }
            return START_STICKY;
        }
        if (!ACTION_START.equals(action)) {
            return START_STICKY;
        }

        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        startForegroundSafely();

        mode = intent.getStringExtra(EXTRA_MODE);
        if (mode == null) mode = MODE_FIXED;
        curLat = intent.getDoubleExtra(EXTRA_LAT, 39.908700);
        curLng = intent.getDoubleExtra(EXTRA_LNG, 116.397500);
        targetLat = intent.getDoubleExtra(EXTRA_TLAT, curLat);
        targetLng = intent.getDoubleExtra(EXTRA_TLNG, curLng);
        speed = intent.getFloatExtra(EXTRA_SPEED, 1.4f);
        accuracy = intent.getFloatExtra(EXTRA_ACC, 5f);
        bearing = Geo.bearing(curLat, curLng, targetLat, targetLng);
        Status.paused = false;
        joySpeed = 0f;
        joyBearing = 0f;

        if (MODE_ROUTE.equals(mode)) {
            path = parsePath(intent.getStringExtra(EXTRA_PATH));
            loop = intent.getBooleanExtra(EXTRA_LOOP, false);
            seg = 0;
            segDone = 0;
            arrived = false;
            if (path == null) {
                Status.running = false;
                Status.note = "路线至少需要 2 个有效坐标点";
                notifyStatus();
                stopSelf();
                return START_NOT_STICKY;
            }
            // 位置直接设到起点，停留片刻再出发（不是从当前位置走过去）
            curLat = path[0][0];
            curLng = path[0][1];
            bearing = 0f;
            routeSpeed = speed;
            startDelay = 1.2;
        } else {
            path = null;
            startDelay = 0;
            routeSpeed = speed;
        }

        registered.clear();
        registerProviders();

        if (registered.isEmpty()) {
            Status.running = false;
            Status.note = "无法注册测试 provider：请先在开发者选项里把「选择模拟位置信息应用」设为本应用";
            notifyStatus();
            stopSelf();
            return START_NOT_STICKY;
        }

        Status.providers = join(registered);
        Status.running = true;
        Status.mode = mode;
        Status.lat = curLat;
        Status.lng = curLng;
        Status.speed = speed;
        Status.bearing = bearing;
        Status.total = MODE_ROUTE.equals(mode) && path != null ? Route.length(path) : 0;
        Status.phase = MODE_ROUTE.equals(mode) ? "atStart" : "";
        Status.progress = 0;
        Status.note = noteForMode();

        lastTick = SystemClock.elapsedRealtime();
        startedAt = SystemClock.elapsedRealtime();
        handler.removeCallbacksAndMessages(null);
        handler.post(ticker);
        if (MODE_JOYSTICK.equals(mode)) {
            showJoystick();
        } else {
            hideJoystick();
        }
        showHud();
        notifyStatus();
        // 启动参数不落盘，被系统回收后无法安全恢复，交给用户重新开始
        return START_NOT_STICKY;
    }

    /**
     * 悬浮状态条：目标应用必须保持前台才能持续采集位置，
     * 所以把进度顶到它上面，用户不必切回本应用。
     */
    private void showHud() {
        if (hud != null) return;
        if (!android.provider.Settings.canDrawOverlays(this)) return;
        if (wm == null) {
            wm = (android.view.WindowManager) getSystemService(Context.WINDOW_SERVICE);
        }
        if (wm == null) return;
        hud = new FloatHud(this);
        hudLp = FloatHud.lp(this);
        hud.attachWindow(wm, hudLp);
        try {
            wm.addView(hud, hudLp);
        } catch (Throwable t) {
            hud = null;
            hudLp = null;
        }
    }

    private void hideHud() {
        if (hud == null) return;
        FloatHud h = hud;
        hud = null;
        hudLp = null;
        // 2.19：交给 FloatHud.dismiss()——alpha→0 + scale→0.96 120ms 淡出后自己 removeView；
        // reduceMotion / 未 attach 时它内部直接移除（旧版这里直接 wm.removeView 没有退场动效）
        h.dismiss();
    }

    private void updateHud() {
        // 自己的主界面可见时不需要悬浮条，避免遮住搜索栏
        boolean shouldShow = !AppState.mainVisible;
        if (shouldShow && hud == null) showHud();
        if (!shouldShow && hud != null) {
            hideHud();
            return;
        }
        if (hud == null) return;
        long sec = (SystemClock.elapsedRealtime() - startedAt) / 1000;
        String elapsed = Formats.clock(sec);
        String main, sub;
        if (MODE_ROUTE.equals(Status.mode) && Status.hasProgress()) {
            // 沿路线：最有用的信息是“走了多远 / 配速”，保持原设计
            main = Formats.km(Status.progress);
            sub = elapsed + " · 配速 " + Formats.pace(speed);
        } else if (MODE_JOYSTICK.equals(Status.mode)) {
            // 摇杆：没有固定总里程，显示当前速度和已走距离，而不是恒定的 0.00 km
            main = "摇杆 · " + (speed > 0.05f ? Formats.speedText(speed) : "待推动");
            sub = "用时 " + elapsed + " · 已走 " + Geo.fmt(Status.progress, 0) + " m";
        } else if (MODE_FIXED.equals(Status.mode)) {
            // 定点：位置不动，0.00 km 与配速 -- 没有意义；改为确认“正在保持哪个位置”
            main = "定点 · 保持位置";
            sub = "用时 " + elapsed + " · " + Geo.fmt(curLat, 4) + ", " + Geo.fmt(curLng, 4);
        } else {
            main = Formats.km(Status.progress);
            sub = elapsed + " · 配速 " + Formats.pace(speed);
        }
        // 2.14：暂停时在 HUD 主行最前加「已暂停」，悬浮条状态点随之转为琥珀色（见 FloatHud）
        if (Status.paused && !main.startsWith("已暂停")) main = "已暂停 · " + main;
        hud.setData(main, sub);
    }

    /** 把 m/s 换算成跑步软件通用的 分'秒"/公里。 */
    private static String paceText(float mps) {
        if (mps <= 0.1f) return "--";
        double secPerKm = 1000.0 / mps;
        long m = (long) (secPerKm / 60);
        long s = Math.round(secPerKm - m * 60);
        if (s >= 60) {
            m += 1;
            s -= 60;
        }
        return m + "'" + String.format(java.util.Locale.US, "%02d", s) + "\"";
    }

    /** 到达设定距离后自动停止。 */
    private void checkTarget() {
        if (Status.paused) return;
        float targetKm = Repo.targetKm(this);
        if (targetKm <= 0) return;
        if (Status.progress < targetKm * 1000) return;
        Status.note = String.format(java.util.Locale.US, "已达目标 %.2f km，自动停止", targetKm);
        targetReached = true;
        // 停下来的位置记成设定位置，否则下次打开会跳回旧位置
        Repo.setLocation(this, curLat, curLng);
        android.util.Log.i("mockloc", "target reached: progress=" + Status.progress
                + "m target=" + (targetKm * 1000) + "m");
        notifyStatus();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                shutdown();
            }
        }, 200);
    }

    /**
     * 悬浮状态条：目标应用必须保持前台才能持续采集位置，
     * 所以把进度顶到它上面，用户不必切回本应用。
     */
    /** 悬浮摇杆挂在服务上，离开本应用后仍可操作。 */
    private void showJoystick() {
        if (joystick != null) return;
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Status.note = "缺少悬浮窗权限，无法显示摇杆";
            return;
        }
        wm = (android.view.WindowManager) getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return;
        joystick = new JoystickView(this);
        joystick.setMaxSpeed(Math.max(3f, Repo.speed(this)));
        joystick.setCallback(new JoystickView.OnMove() {
            @Override
            public void onMove(float bearing, float speed) {
                joyBearing = bearing;
                joySpeed = speed;
            }
        });
        joyLp = JoystickView.lp(this);
        joystick.attachWindow(wm, joyLp);
        try {
            wm.addView(joystick, joyLp);
        } catch (Throwable t) {
            joystick = null;
            joyLp = null;
            Status.note = "悬浮窗添加失败：" + t.getClass().getSimpleName();
        }
    }

    private void hideJoystick() {
        if (joystick == null) return;
        joystick.unlock();
        try {
            wm.removeView(joystick);
        } catch (Throwable ignored) {
        }
        joystick = null;
        joyLp = null;
    }

    private String noteForMode() {
        if (MODE_ROUTE.equals(mode)) return "沿路线";
        if (MODE_JOYSTICK.equals(mode)) return "摇杆待命";
        if (MODE_MOVE.equals(mode)) return "移动中";
        return "定点中";
    }

    private void startForegroundSafely() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "定位模拟", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable t) {
            startForeground(NOTIF_ID, n);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        // 2.15：从常驻通知回首页时不要重播开启动画
        open.putExtra(MainActivity.EXTRA_FROM_NOTIFICATION, true);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        b.setContentTitle("定位模拟 · " + label(Status.mode))
                .setContentText(text())
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);

        // 暂停/继续
        boolean paused = Status.paused;
        Intent toggle = new Intent(this, MockService.class)
                .setAction(paused ? ACTION_RESUME : ACTION_PAUSE);
        PendingIntent pt = PendingIntent.getService(this, 2, toggle,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this,
                        paused ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause),
                paused ? "继续" : "暂停", pt).build());

        // 停止
        Intent stop = new Intent(this, MockService.class).setAction(ACTION_STOP);
        PendingIntent ps = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "停止", ps).build());

        return b.build();
    }

    private String label(String m) {
        if (MODE_ROUTE.equals(m)) return "沿路线";
        if (MODE_JOYSTICK.equals(m)) return "摇杆";
        if (MODE_MOVE.equals(m)) return "移动";
        return "定点";
    }

    private String text() {
        if (Status.paused) return "已暂停 · " + Geo.fmt(curLat, 6) + ", " + Geo.fmt(curLng, 6);
        if (Status.hasProgress()) {
            long sec = Status.remainingSeconds();
            String eta = sec < 0 ? "" : " · 剩余 " + fmtDur(sec);
            return String.format(java.util.Locale.US, "%.0f%% · %.0f/%.0f m",
                    Status.ratio() * 100, Status.progress, Status.total) + eta;
        }
        return Status.note + " · " + Geo.fmt(curLat, 6) + ", " + Geo.fmt(curLng, 6);
    }

    private static String fmtDur(long sec) {
        if (sec < 60) return sec + " 秒";
        long min = sec / 60;
        if (min < 60) return min + " 分";
        return (min / 60) + " 小时 " + (min % 60) + " 分";
    }

    private void notifyStatus() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification());
    }

    private void registerProviders() {
        add("gps", false, true, false, false, true, true, true, Criteria.ACCURACY_FINE);
        add("network", true, false, false, false, false, false, false, Criteria.ACCURACY_COARSE);
        add("fused", true, true, false, false, true, true, true, Criteria.ACCURACY_FINE);
        add("passive", false, false, false, true, false, false, false, Criteria.ACCURACY_COARSE);
    }

    @SuppressWarnings("deprecation")
    private void add(String name, boolean network, boolean satellite, boolean cell,
                     boolean cost, boolean altitude, boolean spd, boolean brg, int acc) {
        try {
            lm.addTestProvider(name, network, satellite, cell, cost, altitude, spd, brg,
                    Criteria.POWER_LOW, acc);
            lm.setTestProviderEnabled(name, true);
            registered.add(name);
        } catch (Throwable ignored) {
            // 某些机型没有 fused，或该 provider 已被系统占用
        }
    }

    private void tick() {
        long now = SystemClock.elapsedRealtime();
        double dt = Math.max(0.05, (now - lastTick) / 1000.0);
        lastTick = now;

        if (Status.paused) {
            speed = 0f;
            Status.note = "已暂停";
        } else {
            advance(dt);
        }

        // 暂停时也照常写入，防止目标应用因为定位中断闪回真实位置
        writeLocations();

        Status.lat = curLat;
        Status.lng = curLng;
        Status.bearing = bearing;
        Status.speed = speed;
        updateHud();
        checkTarget();
        if (++tickCount % 20 == 0) {
            notifyStatus();
        }
    }

    private void advance(double dt) {
        if (MODE_ROUTE.equals(mode)) {
            if (startDelay > 0) {
                startDelay -= dt;
                speed = 0f;
                Status.phase = "atStart";
                Status.note = "已在起点，准备出发";
                if (startDelay <= 0) {
                    speed = routeSpeed;
                    Status.phase = "route";
                    Status.note = "开始沿路线";
                }
            } else {
                advanceRoute(dt);
            }
        } else if (MODE_MOVE.equals(mode)) {
            double remain = Geo.distance(curLat, curLng, targetLat, targetLng);
            double step = speed * dt;
            if (remain <= Math.max(0.5, step)) {
                curLat = targetLat;
                curLng = targetLng;
                speed = 0f;
                Status.note = "已到达目标点";
            } else {
                bearing = Geo.bearing(curLat, curLng, targetLat, targetLng);
                double[] next = Geo.offset(curLat, curLng, step, bearing);
                curLat = next[0];
                curLng = next[1];
                Status.note = "移动中 · 剩余 " + Geo.fmt(remain, 0) + " m";
            }
        } else if (MODE_JOYSTICK.equals(mode)) {
            if (joySpeed <= 0.02f) {
                speed = 0f;
                Status.note = "摇杆待命";
            } else {
                bearing = joyBearing;
                speed = joySpeed;
                double[] next = Geo.offset(curLat, curLng, joySpeed * dt, bearing);
                curLat = next[0];
                curLng = next[1];
                Status.progress += joySpeed * dt;
                Status.note = "摇杆移动中";
            }
        } else {
            speed = 0f;
        }
    }

    private void writeLocations() {
        // 地图坐标 → GPS 坐标
        double[] wgs = Geo.gcj2wgs(curLat, curLng);

        long t = System.currentTimeMillis();
        for (String p : registered) {
            Location loc = new Location(p);
            loc.setLatitude(wgs[0]);
            loc.setLongitude(wgs[1]);
            loc.setTime(t);
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            // 轻微的精度抖动，避免出现"完美"的固定值
            loc.setAccuracy(Math.max(1f, accuracy + (random.nextFloat() - 0.5f) * accuracy * 0.3f));
            loc.setAltitude(altitude + (random.nextDouble() - 0.5) * 0.6);
            loc.setSpeed(Math.max(0f, speed));
            // setBearing 只接受 [0, 360)，越界会抛异常并中断整轮写入
            loc.setBearing(bearing >= 360f || bearing < 0f ? 0f : bearing);
            if (Build.VERSION.SDK_INT >= 31) loc.setMock(true);
            try {
                lm.setTestProviderLocation(p, loc);
            } catch (Throwable e) {
                Status.note = "写入 " + p + " 失败：" + e.getClass().getSimpleName();
                android.util.Log.w("mockloc", "setTestProviderLocation(" + p + ") failed", e);
            }
        }
    }

    /** 沿折线推进 dt 秒；到达终点后按 loop 决定重走或停下。 */
    private void advanceRoute(double dt) {
        if (path == null || path.length < 2) {
            speed = 0f;
            return;
        }
        if (arrived) {
            if (!loop) {
                speed = 0f;
                return;
            }
            seg = 0;
            segDone = 0;
            arrived = false;
        }

        double remain = speed * dt;
        while (remain > 0) {
            if (seg >= path.length - 1) break;
            double segLen = Geo.distance(path[seg][0], path[seg][1],
                    path[seg + 1][0], path[seg + 1][1]);
            double left = segLen - segDone;
            if (left <= 0) {
                seg++;
                segDone = 0;
                continue;
            }
            if (remain < left) {
                segDone += remain;
                remain = 0;
            } else {
                remain -= left;
                seg++;
                segDone = 0;
            }
        }

        if (seg >= path.length - 1) {
            bearing = 0f;
            if (loop) {
                seg = 0;
                segDone = 0;
                curLat = path[0][0];
                curLng = path[0][1];
                Status.progress = 0;
                Status.note = "路线循环 · 回到起点";
            } else {
                double[] end = path[path.length - 1];
                curLat = end[0];
                curLng = end[1];
                speed = 0f;
                arrived = true;
                Status.progress = Status.total;
                Status.note = "已到达路线终点";
            }
            return;
        }

        double[] p = Route.pointAt(path, seg, segDone);
        curLat = p[0];
        curLng = p[1];
        bearing = (float) p[2];

        double done = segDone;
        for (int i = 0; i < seg; i++) {
            done += Geo.distance(path[i][0], path[i][1], path[i + 1][0], path[i + 1][1]);
        }
        Status.progress = done;
        Status.total = Route.length(path);
        Status.note = "第 " + (seg + 1) + "/" + (path.length - 1) + " 段"
                + " · 已走 " + Geo.fmt(done, 0) + " m";
    }

    /** 解析 "lat,lng;lat,lng;…"（GCJ-02）。 */
    private static double[][] parsePath(String s) {
        if (s == null || s.trim().length() == 0) return null;
        String[] items = s.split(";");
        List<double[]> list = new ArrayList<double[]>();
        for (int i = 0; i < items.length; i++) {
            String[] f = items[i].split(",");
            if (f.length < 2) continue;
            try {
                double lat = Double.parseDouble(f[0].trim());
                double lng = Double.parseDouble(f[1].trim());
                if (Math.abs(lat) > 90 || Math.abs(lng) > 180) continue;
                list.add(new double[]{lat, lng});
            } catch (NumberFormatException ignored) {
            }
        }
        return list.size() >= 2 ? list.toArray(new double[list.size()][]) : null;
    }

    private void shutdown() {
        handler.removeCallbacks(ticker);
        hideJoystick();
        hideHud();
        hideHud();
        for (String p : registered) {
            try {
                lm.setTestProviderEnabled(p, false);
                lm.removeTestProvider(p);
            } catch (Throwable ignored) {
            }
        }
        registered.clear();
        Status.running = false;
        Status.paused = false;
        Status.progress = 0;
        Status.total = 0;
        // 到达目标自动停止时保留原因，让主界面与通知能说清“为什么停了”
        if (!targetReached) {
            Status.note = "已停止";
        }
        targetReached = false;
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        hideJoystick();
        hideHud();
        hideHud();
        if (!registered.isEmpty()) {
            for (String p : registered) {
                try {
                    lm.setTestProviderEnabled(p, false);
                    lm.removeTestProvider(p);
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            unregisterReceiver(joyReceiver);
        } catch (Throwable ignored) {
        }
        handler.removeCallbacks(ticker);
        Status.running = false;
        Status.paused = false;
        super.onDestroy();
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(" / ");
            sb.append(s);
        }
        return sb.toString();
    }
}
