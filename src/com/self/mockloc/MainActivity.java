package com.self.mockloc;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.amap.api.location.AMapLocation;
import com.amap.api.location.AMapLocationClient;
import com.amap.api.location.AMapLocationClientOption;
import com.amap.api.location.AMapLocationListener;
import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.MapView;
import com.amap.api.maps.MapsInitializer;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.maps.model.Polyline;
import com.amap.api.maps.model.PolylineOptions;

import android.location.Location;
import android.location.LocationManager;

import java.util.ArrayList;
import java.util.List;

/** 地图为主界面：搜索在顶部，当前位置与主按钮固定在底部。 */
public class MainActivity extends Activity {

    private static final int REQ_PERM = 101;
    /** 2.15：从常驻通知点进来的 Intent 会带这个标记——正在模拟时回首页不应再播开启动画。 */
    public static final String EXTRA_FROM_NOTIFICATION = "from_notification";
    /** 2.15：开启动画层（null 表示当前没有在播）。 */
    /** 2.15.1：系统开屏退场回调的兜底等待（毫秒）。等到还没回调就直接开播 SplashView。 */
    static final int SPLASH_FALLBACK_MS = 1600;
    private SplashView splashView;
    /** 2.15.1：退场渐变时是否已经把系统栏图标切成浅色（深色主题）。 */
    private boolean splashExitDark;
    /** 2.15.1：Activity 是否在前台（onResume 之后、onPause 之前）。 */
    private boolean activityResumed;
    /** 2.15.1：该开播时若不在前台，先记下来，等 onResume 再开（不在后台偷跑动画）。 */
    private boolean splashStartPending;
    private static final String PREF = "mockloc";
    /** 首次进入时的说明弹窗只出现一次（老用户升级后也看一次，讲清必需项与可选项）。 */
    private static final String K_ONBOARDED = "onboarded_v2";
    /** 上一轮轮询是否处于“运行中”，用于识别 running→idle 的自动结束并同步位置。 */
    private boolean sawRunning;
    /** 到达目标自动停止后的提示文案；再次开始或手动停止时清空。 */
    private String lastAutoStopNote = "";

    private Theme theme;
    private MapView mapView;
    private AMap aMap;
    private Marker marker;
    private Polyline routeLine;
    private boolean mapReady;

    private double curLat = 39.908700, curLng = 116.397500;
    /** 进路线模式前的位置，停止后回到这里——位置是独立的，路线只是播放。 */
    private double originLat, originLng;
    private boolean hasOrigin;
    private boolean locatedOnce;
    private boolean realApplied;
    private AMapLocationClient locClient;

    private TextView tvAddr, tvSub, tvGuide;
    /** 2.20：没有可用高德 Key 时显示在地图中央的引导卡（点它去设置里填写 Key）。 */
    private View keyHintBox;
    /** 2.14：主/次行动按钮换成带厚底与按压回弹的 {@link Press3DView}（仍是 TextView 子类，点击监听不变）。 */
    private Press3DView btnToggle, btnStop;
    /** 2.14：主界面进度条换成自绘的 Duolingo 式胶囊（带追赶动画与进度头）。 */
    private ProgressCapsule progressBar;
    private LinearLayout speedRow, cardBox;
    private View statusDot;
    private View searchBarRef;
    /** 2.14：主按钮最近一次显示的文字，用于只在文案真的变化时触发微弹。 */
    private String lastToggleLabel = "";
    private String lastStateKey = "";
    private android.animation.ValueAnimator breathAnim;
    private View speedChipRowWrap;
    private boolean follow = true;
    private Polyline trail;
    private final List<LatLng> trailPts = new ArrayList<LatLng>();
    private EditText etSearch;
    private LinearLayout resultList, chipRow, favRow;
    private HorizontalScrollView favRail;
    private LinearLayout toolsRow;
    private View topFade;
    private TextView tvMoreTools;
    private boolean toolsOpen;
    /** 2.19：主界面入场是否已播（与 Splash 退场叠播，且只播一次）。 */
    private boolean mainEntered;
    /** 2.19：相机偏移锚点上次生效值（避免每轮轮询重复设置）。 */
    private int lastAnchorY = -1;
    /** 2.19：上一轮常去收藏数（renderChips 只在首次 / 收藏变化时播入场）。 */
    private int lastFavCount = -1;
    /** 2.19：状态灯当前色与过渡动画。 */
    private int lastDotColor;
    private android.animation.ValueAnimator dotAnim;
    private ScrollView resultWrapper;
    private final int resultWrapperId = View.generateViewId();

    private long lastQueryAt = 0, lastSearchAt = 0;
    private String lastQuery = "";
    private List<Places.Hit> lastHits = null;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            updateState();
            if (MockService.Status.running && mapReady && marker != null) {
                LatLng ll = new LatLng(MockService.Status.lat, MockService.Status.lng);
                marker.setPosition(ll);
                applyMapAnchor();
                if (follow) aMap.moveCamera(CameraUpdateFactory.newLatLng(ll));
                if (!MockService.Status.paused) addTrail(ll);
            }
            ui.postDelayed(this, 500);
        }
    };
    private final Runnable addrTask = new Runnable() {
        @Override
        public void run() {
            resolveAddress();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        theme = Theme.get(this);
        // 2.20：必须在任何高德对象创建之前把 Key 交给 SDK（用户自填优先，其次安装包内置）
        AmapKey.apply(this);
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);

        FrameLayout root = new FrameLayout(this);

        mapView = new MapView(this);
        root.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mapView.onCreate(b);
        aMap = mapView.getMap();

        aMap.setOnMapLoadedListener(new AMap.OnMapLoadedListener() {
            @Override
            public void onMapLoaded() {
                mapReady = true;
                if (theme.dark) {
                    aMap.setMapType(AMap.MAP_TYPE_NIGHT);
                }
                applyMapAnchor();
                aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(curLat, curLng), 16f));
                if (marker == null) {
                    marker = aMap.addMarker(new MarkerOptions()
                            .position(new LatLng(curLat, curLng)).title("模拟位置"));
                    marker.setDraggable(true);
                }
                aMap.setOnMapClickListener(new AMap.OnMapClickListener() {
                    @Override
                    public void onMapClick(LatLng latLng) {
                        pick(latLng);
                    }
                });
                aMap.setOnMarkerDragListener(new AMap.OnMarkerDragListener() {
                    @Override
                    public void onMarkerDragStart(Marker m) {
                    }

                    @Override
                    public void onMarkerDrag(Marker m) {
                        curLat = m.getPosition().latitude;
                        curLng = m.getPosition().longitude;
                        updateState();
                    }

                    @Override
                    public void onMarkerDragEnd(Marker m) {
                        pick(m.getPosition());
                    }
                });
                refreshRoutePreview();
                mapView.post(new Runnable() {
                    @Override
                    public void run() {
                        applyMapAnchor();
                    }
                });
            }
        });

        // 2.18：地图全出血。顶部不再铺不透明色条，改成 bg → 透明的渐变：
        // 状态栏与搜索条仍然清晰，地图则一路延伸到屏幕顶端。
        topFade = new View(this);
        topFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{theme.dark ? 0xF20B0F14 : 0xF5F3F5F8,
                        theme.dark ? 0xB30B0F14 : 0xB3F3F5F8,
                        theme.dark ? 0x000B0F14 : 0x00F3F5F8}));
        FrameLayout.LayoutParams fadeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, statusBarHeight() + dp(128));
        fadeLp.gravity = Gravity.TOP;
        topFade.setClickable(false);
        topFade.setFocusable(false);
        root.addView(topFade, fadeLp);

        buildSearchBar(root);
        buildFavRail(root);
        buildKeyHint(root);
        buildResultList(root);
        buildBottomCard(root);

        setContentView(root);

        loadPrefs();
        updateState();
        ui.postDelayed(addrTask, 300);
        renderChips();
        locateRealOnce();

        // 2.15：冷启动开启动画（浅冷灰底上的深海军蓝玻璃罗盘：找北 → 锁定 → 圆形遮罩退场）。
        // 只有「真正冷启动回首页」才播：重建（旋转/分屏）、从通知返回、后台模拟仍在跑时都不播。
        boolean showSplash = b == null
                && !getIntent().getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)
                && !MockService.Status.running;
        if (showSplash) {
            // 开启动画期间先盖住主界面，并把 2.14 的错峰入场压住，等遮罩退场后再一起进
            if (searchBarRef != null) searchBarRef.setAlpha(0f);
            if (cardBox != null) cardBox.setAlpha(0f);
            splashView = new SplashView(this, new SplashView.Listener() {
                @Override
                public void onSplashFinished() {
                    finishSplash();
                }
            });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            // 盖过搜索条(elev 4dp)、卡片等带 elevation 的控件
            splashView.setElevation(dp(1000));
            root.addView(splashView, lp);
            setupSplashSystemBars();
            splashView.setExitTint(new SplashView.ExitTint() {
                @Override
                public void onExitProgress(float exit) {
                    applySplashExitTint(exit);
                }
            });
            // 2.15.1：必须等系统开屏窗口退场后再启动时间轴。以前在 onCreate 里直接 start()，
            // 系统 SplashScreen 还盖着约 330ms（并再用约 130ms 淡出），SplashView 的时间轴却
            // 早已跑过入场段（罗盘已放大/倾斜/指针在转）：系统图标淡出 + 动画中段淡入 → 双罗盘重影。
            startSplashAfterSystemSplash();
        } else {
            setupSystemBars();
            maybeOnboard();
            mainEntered = true;
            playMainEntrance();
        }
    }

    /** 2.14 的错峰入场（顶部搜索栏 → 底部卡片）；开启动画结束时补播，通知直达时直接播。 */
    private void playMainEntrance() {
        // 必须在 setContentView 之后调用（View 已有父容器，动画才会真正跑）。
        if (searchBarRef != null) MotionUtil.enterUp(searchBarRef, 0, -10f, Motion.ENTER_MS);
        if (cardBox != null) MotionUtil.enterUp(cardBox, 90, 28f, 420);
    }

    /** 2.19：把某个视图的上/下边换算到 MapView 内的 y（拿不到返回 -1）。 */
    private int mapY(View v, boolean bottomEdge) {
        if (v == null || mapView == null || v.getHeight() <= 0) return -1;
        int[] a = new int[2];
        int[] b = new int[2];
        v.getLocationInWindow(a);
        mapView.getLocationInWindow(b);
        int y = (bottomEdge ? a[1] + v.getHeight() : a[1]) - b[1];
        return y > 0 ? y : -1;
    }

    /**
     * 2.19：相机偏移——让地图中心（目标钉）落在「搜索条底 ↔ 底卡顶」这段可见地图区的正中，
     * 而不是屏幕几何中心（2.18 遗留：图钉贴边/被底卡盖）。
     * setPointToCenter(sw/2, anchorY) 改变的是之后所有 moveCamera/animateCamera 的屏幕中心点；
     * 锚点没变就跳过（500ms 轮询不会重复触发）。
     */
    private void applyMapAnchor() {
        if (aMap == null) return;
        int sh = mapView != null && mapView.getHeight() > 0
                ? mapView.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int top = statusBarHeight() + dp(76);
        int t = mapY(searchBarRef, true);
        if (t > 0) top = t;
        int bottom = sh - dp(286);
        int b = mapY(cardBox, false);
        if (b > 0) bottom = b;
        int anchorY = (top + bottom) / 2;
        if (anchorY < top + dp(60)) anchorY = top + dp(60);
        if (anchorY > sh - dp(120)) anchorY = sh - dp(120);
        if (lastAnchorY > 0 && Math.abs(anchorY - lastAnchorY) < 2) return;
        lastAnchorY = anchorY;
        try {
            aMap.setPointToCenter(getResources().getDisplayMetrics().widthPixels / 2, anchorY);
            // 锚点变了：把当前图钉重新居中一次（否则要等下一次相机动作才生效）
            if (mapReady && marker != null) {
                aMap.moveCamera(CameraUpdateFactory.newLatLng(marker.getPosition()));
            }
        } catch (Throwable ignored) {
        }
    }

    /** 开启动画结束（自然播完或用户轻点跳过）：撤掉遮罩层，恢复主界面入场与首次引导。 */
    private void finishSplash() {
        if (splashView == null) return;
        final SplashView sv = splashView;
        splashView = null;
        splashStartPending = false;
        ViewGroup parent = (ViewGroup) sv.getParent();
        if (parent != null) parent.removeView(sv);
        setupSystemBars();
        if (!mainEntered) {
            mainEntered = true;
            playMainEntrance();
        }
        maybeOnboard();
    }

    /** 开启动画期间的系统栏：浅冷灰底 + 深色图标（避免深色模式下白图标压在浅灰上看不清）。 */
    private void setupSplashSystemBars() {
        splashExitDark = false;
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            getWindow().setStatusBarColor(SplashView.SPLASH_BG_TOP);
            getWindow().setNavigationBarColor(SplashView.SPLASH_BG_BOTTOM);
            View decor = getWindow().getDecorView();
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    c.setSystemBarsAppearance(mask, mask);
                }
            } else {
                decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                        | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 2.15.1：安装系统开屏退场监听（API 31+）。系统开屏窗口一退场立刻移除它（不做整屏淡出），
     * 同一时刻才 start() SplashView 的时间轴 —— 于是 t=0 静态帧（居中 154dp 罗盘 + 纯色底）
     * 正好接在系统图标后面，入场/找北/锁定/退场整段动画从此完整可见。
     */
    private void startSplashAfterSystemSplash() {
        boolean hooked = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                hooked = SplashExitHook.install(this);
            } catch (Throwable ignored) {
                hooked = false;
            }
        }
        if (!hooked) {
            startSplashNow();
            return;
        }
        // 兜底：个别 ROM 可能不回退场回调；1.6s 后动画还没启动就直接开（start() 幂等，不会重播）。
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                startSplashNow();
            }
        }, SPLASH_FALLBACK_MS);
    }

    /** 2.15.1：系统开屏窗口退场（API 31+ 回调触发；同包测试也直接调它模拟退场）。 */
    void onSystemSplashExit() {
        startSplashNow();
    }

    /** 启动开启动画时间轴（幂等：已开始/已结束/已撤层时无副作用）。不在前台则等 onResume 再开。 */
    private void startSplashNow() {
        if (splashView == null) return;
        if (!activityResumed) {
            splashStartPending = true;
            return;
        }
        splashStartPending = false;
        splashView.start();
    }

    /** API 31+ 系统 SplashScreen 退场监听：立刻移除系统开屏窗口，随即开播 SplashView。 */
    private static final class SplashExitHook {
        static boolean install(final MainActivity a) {
            if (Build.VERSION.SDK_INT < 31) return false;
            android.window.SplashScreen ss = a.getSplashScreen();
            if (ss == null) return false;
            ss.setOnExitAnimationListener(new android.window.SplashScreen.OnExitAnimationListener() {
                @Override
                public void onSplashScreenExit(android.window.SplashScreenView view) {
                    try {
                        if (view != null) view.remove();
                    } catch (Throwable ignored) {
                    }
                    a.onSystemSplashExit();
                }
            });
            return true;
        }
    }

    /** 2.15.1：退场遮罩收缩时，同步把状态栏/底栏从开屏浅色渐变到主界面表面色（图标随之切浅/保持）。 */
    private void applySplashExitTint(float exit) {
        if (splashView == null) return;
        // 2.19：退场一开始就把主界面入场叠加上（2.65s → 约 2.35s 静止）
        if (!mainEntered && exit > 0.01f) {
            mainEntered = true;
            playMainEntrance();
        }
        float t = exit < 0f ? 0f : (exit > 1f ? 1f : exit);
        try {
            getWindow().setStatusBarColor(blendColor(SplashView.SPLASH_BG_TOP, theme.surface, t));
            getWindow().setNavigationBarColor(blendColor(SplashView.SPLASH_BG_BOTTOM, theme.surface, t));
            if (theme.dark && !splashExitDark && t >= 0.5f) {
                // 深色主题：底色过半即切浅色图标（与主界面最终状态一致）；浅色主题全程保持深色图标
                splashExitDark = true;
                View decor = getWindow().getDecorView();
                if (Build.VERSION.SDK_INT >= 30) {
                    android.view.WindowInsetsController c = getWindow().getInsetsController();
                    if (c != null) {
                        int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                        c.setSystemBarsAppearance(0, mask);
                    }
                } else {
                    int flags = decor.getSystemUiVisibility();
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    decor.setSystemUiVisibility(flags);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 两色按 t（0..1）线性混合（含 alpha）。 */
    private static int blendColor(int from, int to, float t) {
        float u = 1f - t;
        int a = Math.round(Color.alpha(from) * u + Color.alpha(to) * t);
        int r = Math.round(Color.red(from) * u + Color.red(to) * t);
        int g = Math.round(Color.green(from) * u + Color.green(to) * t);
        int b = Math.round(Color.blue(from) * u + Color.blue(to) * t);
        return Color.argb(a, r, g, b);
    }

    /** 首次打开：先用一段话讲清“要做什么、必须开哪两项、哪些是可选的”，再请求定位权限。 */
    private void maybeOnboard() {
        SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
        if (sp.getBoolean(K_ONBOARDED, false)) {
            // 已看过说明：定位权限没给就按系统流程申请，不再重复弹窗
            if (!hasFineLocation()) requestLocationPerm();
            return;
        }
        sp.edit().putBoolean(K_ONBOARDED, true).apply();
        Ui.dialog(this, theme)
                .setTitle("欢迎使用定位模拟器")
                .setMessage("它能把你当前的位置“播放”到别的应用里：在地图上选点定点停留、沿路线移动，或用悬浮摇杆随时改方向。\n\n"
                        + "开始前只需完成 2 项必需设置：\n"
                        + "① 在开发者选项里把「选择模拟位置信息应用」设为定位模拟器\n"
                        + "② 允许本应用使用定位权限\n\n"
                        + "悬浮窗（摇杆、悬浮进度条）、省电设置、通知提醒属于可选增强，不影响基本使用，之后可在主页提示条里随时补开。\n\n"
                        + "提示：模拟位置会带“模拟”标记，部分应用可能识别并限制；请仅用于自己的测试等合规场景。")
                .setPositiveButton("去完成设置", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        requestLocationPerm();
                        if (!mockAllowed()) openDevSettings();
                    }
                })
                .setNegativeButton("稍后", null)
                .setCancelable(false)
                .show();
    }

    private void requestLocationPerm() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    "android.permission.POST_NOTIFICATIONS"}, REQ_PERM);
        } else {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_PERM);
        }
    }

    private void setupSystemBars() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        View decor = getWindow().getDecorView();
        decor.setBackgroundColor(theme.surface);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(theme.surface);

        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                if (theme.dark) {
                    c.setSystemBarsAppearance(0, mask);
                } else {
                    c.setSystemBarsAppearance(mask, mask);
                }
            }
        } else {
            int flags = decor.getSystemUiVisibility();
            if (theme.dark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    // ---- 顶部搜索 ----

    private void buildSearchBar(FrameLayout root) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), 0, dp(8), 0);
        // 2.18：玻璃胶囊（glass + glassBorder）——地图从半透明底透出来，一条就够，不再叠蓝按钮。
        bar.setBackground(Ui.round(theme.glass, dp(28), dp(1), theme.glassBorder));
        bar.setElevation(dp(4));
        searchBarRef = bar;

        bar.addView(searchIcon(theme.accent));

        etSearch = new EditText(this);
        etSearch.setHint("搜索地点或坐标");
        etSearch.setTextSize(15.5f);
        etSearch.setSingleLine(true);
        etSearch.setBackgroundColor(Color.TRANSPARENT);
        etSearch.setTextColor(theme.text);
        etSearch.setHintTextColor(theme.text3);
        etSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        etSearch.setInputType(InputType.TYPE_CLASS_TEXT);
        etSearch.setPadding(dp(8), 0, dp(8), 0);
        etSearch.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    doSearch();
                    return true;
                }
                return false;
            }
        });

        final TextView btnClear = new TextView(this);
        btnClear.setText("×");
        btnClear.setTextSize(18);
        btnClear.setTextColor(theme.text3);
        btnClear.setGravity(Gravity.CENTER);
        btnClear.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnClear.setMinWidth(dp(40));
        btnClear.setMinHeight(dp(40));
        btnClear.setContentDescription("清空搜索");
        btnClear.setVisibility(View.GONE);
        btnClear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                etSearch.setText("");
                resultWrapper.setVisibility(View.GONE);
                updateFavRail();
            }
        });
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                btnClear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
            }
        });

        // 2.14：搜索按钮做成小号蓝调胶囊（TINTED），可点高度 48dp，有按压回弹
        final Press3DView btnSearch = new Press3DView(this, theme, "搜索", Press3DView.TINTED);
        btnSearch.setTextSize(13.5f);
        btnSearch.setMinWidth(dp(64));
        btnSearch.setMinHeight(dp(Ui.TOUCH_DP));
        btnSearch.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(Ui.TOUCH_DP)));
        btnSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doSearch();
            }
        });

        bar.addView(etSearch);
        bar.addView(btnClear);
        bar.addView(btnSearch);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.topMargin = statusBarHeight() + dp(14);
        root.addView(bar, lp);
    }

    /** Material 3 搜索栏的 24dp 前导放大镜，用 Canvas 画，避免依赖图标资源。 */
    private View searchIcon(final int color) {
        View v = new View(this) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas c) {
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                float cx = getWidth() / 2f - dp(1);
                float cy = getHeight() / 2f - dp(1);
                float r = dp(6);
                c.drawCircle(cx, cy, r, p);
                c.drawLine(cx + r * 0.7f, cy + r * 0.7f,
                        cx + r * 1.7f, cy + r * 1.7f, p);
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        return v;
    }

    private void buildResultList(FrameLayout root) {
        resultWrapper = new ScrollView(this);
        resultWrapper.setId(resultWrapperId);
        resultList = new LinearLayout(this);
        resultList.setOrientation(LinearLayout.VERTICAL);
        resultList.setPadding(dp(4), dp(6), dp(4), dp(6));
        // 2.14：Apple 式分组列表卡片：大圆角 + 细描边 + 轻阴影
        resultList.setBackground(Ui.card(theme.cardTop, theme.cardBottom,
                dp(20), dp(1), theme.stroke));
        resultWrapper.addView(resultList);
        resultWrapper.setVisibility(View.GONE);
        resultWrapper.setElevation(dp(6));
        resultWrapper.setClipToPadding(false);
        resultWrapper.setPadding(0, 0, 0, 0);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.topMargin = statusBarHeight() + dp(88);
        root.addView(resultWrapper, lp);
    }

    // ---- 底部卡片 ----

    private void buildFavRail(FrameLayout root) {
        // 2.18：收藏地点从卡片里「工具行」升成搜索条下的「常去」rail；只有收藏非空、未运行、
        // 且搜索面板未展开时才出现。
        favRail = new HorizontalScrollView(this);
        favRail.setHorizontalScrollBarEnabled(false);
        favRail.setClipToPadding(false);
        favRail.setPadding(dp(16), 0, dp(16), 0);
        favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRail.addView(favRow);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP;
        lp.topMargin = statusBarHeight() + dp(80);
        favRail.setVisibility(View.GONE);
        root.addView(favRail, lp);
    }

    private void updateFavRail() {
        if (favRail == null || favRow == null) return;
        boolean show = favRow.getChildCount() > 0
                && !MockService.Status.running
                && (resultWrapper == null || resultWrapper.getVisibility() != View.VISIBLE);
        favRail.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /**
     * 2.20：没有可用高德 Key 时（普通用户拿到通用 APK、还没去设置里填写），地图只会是一张空白底图。
     * 与其让用户对着空白困惑，不如在地图中央放一张引导卡：点一下直达设置页的 Key 输入框。
     * 位置在收藏 rail 之后、结果列表之前，所以搜索结果会盖在它上面；层级低于底部主卡与启动动画。
     */
    private void buildKeyHint(FrameLayout root) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(14));
        box.setBackground(Ui.card(theme.cardTop, theme.cardBottom, dp(20), dp(1), theme.stroke));
        box.setElevation(dp(2));
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription("去设置填写高德地图 Key");

        TextView t = new TextView(this);
        t.setText("地图需要高德 Key");
        t.setTextSize(16f);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(theme.text);
        box.addView(t);

        TextView s = new TextView(this);
        s.setText("免费申请一个，填入后立即生效");
        s.setTextSize(12.5f);
        s.setTextColor(theme.text2);
        s.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        box.addView(s, slp);

        TextView cta = new TextView(this);
        cta.setText("去填写 Key ›");
        cta.setTextSize(13.5f);
        cta.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cta.setTextColor(theme.primary);
        cta.setGravity(Gravity.CENTER);
        cta.setMinHeight(dp(40));
        cta.setPadding(dp(8), dp(8), dp(8), 0);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(2);
        box.addView(cta, clp);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        Ui.addPressScale(box);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        lp.leftMargin = dp(26);
        lp.rightMargin = dp(26);
        lp.bottomMargin = dp(70);
        box.setLayoutParams(lp);
        box.setVisibility(AmapKey.hasKey(this) ? View.GONE : View.VISIBLE);
        keyHintBox = box;
        root.addView(box);
    }

    /** 2.20：随 updateState 刷新——有 Key（自填或内置）就收起引导卡。 */
    private void refreshKeyHint() {
        if (keyHintBox == null) return;
        keyHintBox.setVisibility(AmapKey.hasKey(this) ? View.GONE : View.VISIBLE);
    }

    private void buildBottomCard(FrameLayout root) {
        // 2.18：底部控制面板 —— 一张卡只做一件事：确认目标 → 开始。
        // 自上而下：目标头 → 状态行 → 权限提示 → 进度 → 速度分段轨 → 更多工具 → 主按钮。
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(12), dp(18), dp(12));
        card.setBackground(Ui.card(theme.cardTop, theme.cardBottom, dp(24), dp(1), theme.stroke));
        card.setElevation(dp(8));
        card.setClipToOutline(false);
        cardBox = card;

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        // 状态指示灯（未开始=灰，运行中=绿呼吸，暂停=琥珀）—— 与文字状态一起做「双编码」
        statusDot = Ui.dot(this, theme.text3, 9);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(9);
        head.addView(statusDot, dotLp);

        tvAddr = new TextView(this);
        tvAddr.setTextSize(17);
        tvAddr.setTextColor(theme.text);
        tvAddr.setMaxLines(2);
        tvAddr.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvAddr.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tvAddr.setText("正在读取地址…");
        head.addView(tvAddr, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 设置入口：TINTED 文字按钮（无厚底、不抢主行动），触控仍 48dp
        final Press3DView btnSettings = new Press3DView(this, theme, "设置", Press3DView.TINTED);
        btnSettings.setTextSize(13.5f);
        btnSettings.setMinWidth(dp(64));
        btnSettings.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(Ui.TOUCH_DP)));
        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        head.addView(btnSettings);
        card.addView(head);

        // 2.19：状态行与「更多工具」并成一行（tvSub 单行省略），底卡 287→约 238dp，多让出 ~49dp 地图。
        // 行高取 40dp：与 2.18 的「更多工具」行持平，不为压高度而再降低触控高度（40→36）；238dp 仍 ≤242dp 目标。
        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        tvSub = new TextView(this);
        tvSub.setTextSize(13);
        tvSub.setTextColor(theme.text2);
        tvSub.setSingleLine(true);
        tvSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvSub.setPadding(dp(1), 0, dp(6), 0);
        subRow.addView(tvSub, new LinearLayout.LayoutParams(0, dp(40), 1f));
        card.addView(subRow);

        tvGuide = new TextView(this);
        tvGuide.setTextSize(13);
        tvGuide.setTextColor(theme.warn);
        tvGuide.setBackground(Ui.round(theme.warnBg, dp(12), dp(1), Ui.alpha(theme.warn, 0x66)));
        tvGuide.setPadding(dp(14), dp(10), dp(14), dp(10));
        tvGuide.setGravity(Gravity.CENTER_VERTICAL);
        tvGuide.setMinHeight(dp(44));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(8);
        tvGuide.setLayoutParams(glp);
        tvGuide.setVisibility(View.GONE);
        tvGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGuideDialog();
            }
        });
        card.addView(tvGuide);

        progressBar = new ProgressCapsule(this);
        progressBar.setMax(1000);
        progressBar.setThemeColors(theme);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        plp.topMargin = dp(8);
        progressBar.setLayoutParams(plp);
        card.addView(progressBar);

        // 速度分段轨：4 个 Press3DView CHIP 放进一条轨道（选中=主色滑块，未选=轨道色）
        FrameLayout speedTrack = new FrameLayout(this);
        speedTrack.setBackground(Ui.round(theme.fill, dp(16), dp(1), theme.stroke));
        speedTrack.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trackLp.topMargin = dp(8);
        speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        addSpeedChip("步行", 1.4f);
        addSpeedChip("跑步", 3f);
        addSpeedChip("骑行", 5f);
        addSpeedChip("驾车", 15f);
        speedTrack.addView(speedRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(speedTrack, trackLp);

        // 更多工具：默认收起，点开后卡内展开（不弹层）——收藏这里 / 摇杆模式 / 目标里程
        tvMoreTools = new TextView(this);
        tvMoreTools.setTextSize(13);
        tvMoreTools.setTextColor(theme.primary);
        tvMoreTools.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tvMoreTools.setGravity(Gravity.CENTER_VERTICAL);
        tvMoreTools.setMinHeight(dp(40));
        tvMoreTools.setPadding(dp(10), 0, dp(0), 0);
        tvMoreTools.setText("更多工具  ▾");
        tvMoreTools.setContentDescription("展开更多工具：收藏地点、摇杆模式、目标里程");
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        tvMoreTools.setLayoutParams(mlp);
        tvMoreTools.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toolsOpen = !toolsOpen;
                toolsRow.setVisibility(toolsOpen ? View.VISIBLE : View.GONE);
                tvMoreTools.setText(toolsOpen ? "收起工具  ▴" : "更多工具  ▾");
                if (toolsOpen) {
                    // 2.19：展开时工具 chip 错峰入场
                    for (int i = 0; i < chipRow.getChildCount(); i++) {
                        MotionUtil.enterUp(chipRow.getChildAt(i), Math.min(i * 22, 140), 4f, 220);
                    }
                }
            }
        });
        subRow.addView(tvMoreTools);

        toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setVisibility(View.GONE);
        toolsRow.setPadding(0, 0, 0, dp(2));
        chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.addView(chipRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        HorizontalScrollView toolsScroll = new HorizontalScrollView(this);
        toolsScroll.setHorizontalScrollBarEnabled(false);
        toolsScroll.setClipToPadding(false);
        toolsScroll.addView(toolsRow);
        card.addView(toolsScroll);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        btnToggle = new Press3DView(this, theme, "开始", Press3DView.PRIMARY);
        btnToggle.setTextSize(16.5f);
        btnToggle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        blp.topMargin = dp(8);
        btnToggle.setLayoutParams(blp);
        btnToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!mockAllowed() || !hasFineLocation()) {
                    showGuideDialog();
                    return;
                }
                if (MockService.Status.running) {
                    togglePause();
                } else {
                    startMock();
                }
            }
        });
        btnRow.addView(btnToggle);

        btnStop = new Press3DView(this, theme, "停止", Press3DView.DANGER);
        btnStop.setTextSize(15);
        btnStop.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(96), dp(56));
        slp.topMargin = dp(8);
        slp.leftMargin = dp(10);
        btnStop.setLayoutParams(slp);
        btnStop.setVisibility(View.GONE);
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopMock();
            }
        });
        btnRow.addView(btnStop);
        card.addView(btnRow);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        lp.bottomMargin = dp(16);
        root.addView(card, lp);
    }
    private void addSpeedChip(String label, final float v) {
        // 2.14：速度预设是「可选中的分段按钮」—— 选中蓝面白字、未选灰面深字，
        // 带厚底与按压回弹；触控高度 48dp，长按/短按行为与 2.13 完全一致。
        final Press3DView c = new Press3DView(this, theme, label, Press3DView.CHIP);
        c.setTextSize(13.5f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        if (speedRow.getChildCount() > 0) lp.leftMargin = dp(4);
        c.setLayoutParams(lp);
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View x) {
                Repo.setSpeed(MainActivity.this, v);
                if (MockService.Status.running) {
                    startService(new Intent(MainActivity.this, MockService.class)
                            .setAction(MockService.ACTION_SPEED)
                            .putExtra(MockService.EXTRA_SPEED, v));
                }
                refreshSpeedChips(false);
                MotionUtil.bounceOnce(c);
            }
        });
        speedRow.addView(c);
    }

    private void refreshSpeedChips() {
        refreshSpeedChips(true);
    }

    /** animate=false 时直接设选中态（用户刚点的那个 chip 已经在弹跳，不再叠一层缩放）。 */
    private void refreshSpeedChips(boolean animate) {
        if (speedRow == null) return;
        float cur = Repo.speed(this);
        float[] vals = {1.4f, 3f, 5f, 15f};
        for (int i = 0; i < speedRow.getChildCount() && i < vals.length; i++) {
            View ch = speedRow.getChildAt(i);
            if (!(ch instanceof Press3DView)) continue;
            Press3DView v = (Press3DView) ch;
            boolean on = Math.abs(cur - vals[i]) < 0.05f;
            if (v.isSelectedState() != on) {
                v.setSelectedState(on);
                if (animate) MotionUtil.bounceOnce(v);
            }
        }
    }

    private void togglePause() {
        startService(new Intent(this, MockService.class).setAction(
                MockService.Status.paused ? MockService.ACTION_RESUME : MockService.ACTION_PAUSE));
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateState();
            }
        }, 200);
    }

    private String fmtDur(long sec) {
        if (sec < 60) return sec + " 秒";
        long min = sec / 60;
        if (min < 60) return min + " 分钟";
        return (min / 60) + " 小时 " + (min % 60) + " 分";
    }

    private void addTrail(LatLng ll) {
        if (!trailPts.isEmpty()) {
            LatLng last = trailPts.get(trailPts.size() - 1);
            if (Geo.distance(last.latitude, last.longitude, ll.latitude, ll.longitude) < 4) return;
        }
        trailPts.add(ll);
        if (trailPts.size() > 600) trailPts.remove(0);
        if (aMap == null) return;
        if (trail != null) {
            trail.remove();
            trail = null;
        }
        if (trailPts.size() >= 2) {
            trail = aMap.addPolyline(new PolylineOptions()
                    .addAll(trailPts)
                    .width(dp(8))
                    .color(theme.dark ? 0x668AB4F8 : 0x662F6FED));
        }
    }

    private void clearTrail() {
        trailPts.clear();
        if (trail != null) {
            trail.remove();
            trail = null;
        }
    }

    // ---- 位置选择 ----

    private void pick(LatLng l) {
        curLat = l.latitude;
        curLng = l.longitude;
        if (marker != null) marker.setPosition(l);
        applyMapAnchor();
        if (aMap != null) aMap.animateCamera(CameraUpdateFactory.newLatLng(l));
        updateState();
        ui.removeCallbacks(addrTask);
        ui.postDelayed(addrTask, 400);
        savePrefs();
    }

    private void resolveAddress() {
        final double lat = curLat, lng = curLng;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String addr = Places.describe(MainActivity.this, lat, lng);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (Math.abs(lat - curLat) < 1e-9 && Math.abs(lng - curLng) < 1e-9) {
                            tvAddr.setText(addr != null && addr.length() > 0 ? addr : shortCoord());
                        }
                    }
                });
            }
        }).start();
    }

    private String shortCoord() {
        return Geo.fmt(curLat, 4) + ", " + Geo.fmt(curLng, 4);
    }

    // ---- 首次使用引导：把分散的授权集中到一处 ----

    /**
     * 2.13：区分「必需」与「可选」。
     * 2.12 把悬浮窗、忽略电池优化和两项必需权限一起计数并编号 ①②③④，
     * 用户会以为不全部打开就不能开始，引导条也永远不消失。
     */
    private void refreshGuide() {
        if (tvGuide == null) return;
        int req = missingRequiredCount();
        int opt = missingOptionalCount();
        if (req == 0 && opt == 0) {
            tvGuide.setVisibility(View.GONE);
            return;
        }
        if (req > 0) {
            // 缺必需权限：唯一一条琥珀提示（卡内只出现一次，不再与正文/主按钮三处重复）
            tvGuide.setText("还差 " + req + " 项必需设置 · 点此完成");
            tvGuide.setTextColor(theme.warn);
            tvGuide.setBackground(Ui.round(theme.warnBg, dp(12), dp(1), Ui.alpha(theme.warn, 0x66)));
            tvGuide.setPadding(dp(14), dp(10), dp(14), dp(10));
            tvGuide.setMinHeight(dp(44));
        } else {
            // 只缺可选增强：退成页脚小字，不再抢视线
            tvGuide.setText("还有 " + opt + " 项可选增强 · 点此查看");
            tvGuide.setTextColor(theme.text2);
            tvGuide.setBackground(null);
            tvGuide.setPadding(dp(1), dp(2), dp(1), dp(2));
            tvGuide.setMinHeight(0);
        }
        tvGuide.setVisibility(View.VISIBLE);
    }

    /** 没有这两项就无法开始模拟。 */
    private int missingRequiredCount() {
        int n = 0;
        if (!mockAllowed()) n++;
        if (!hasFineLocation()) n++;
        return n;
    }

    /** 只影响摇杆 / 悬浮条 / 后台稳定性，缺了也能定点或沿路线模拟。 */
    private int missingOptionalCount() {
        int n = 0;
        if (!android.provider.Settings.canDrawOverlays(this)) n++;
        if (!isIgnoringBattery()) n++;
        return n;
    }

    private boolean hasFineLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** 判断不了时当作已开启，避免误报。 */
    private boolean isIgnoringBattery() {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable t) {
            return true;
        }
    }

    private void showGuideDialog() {
        final List<String> labels = new ArrayList<String>();
        final List<Integer> kinds = new ArrayList<Integer>();
        if (!mockAllowed()) {
            labels.add("【必需】开启「选择模拟位置信息应用」权限");
            kinds.add(1);
        }
        if (!hasFineLocation()) {
            labels.add("【必需】允许「定位」权限");
            kinds.add(2);
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            labels.add("【可选】悬浮窗：显示悬浮摇杆、悬浮进度条");
            kinds.add(3);
        }
        if (!isIgnoringBattery()) {
            labels.add("【可选】省电设置：避免后台被系统限制");
            kinds.add(4);
        }
        if (labels.isEmpty()) {
            Toast.makeText(this, "设置已齐全", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean needRequired = missingRequiredCount() > 0;
        // 2.16：真机实测发现「同时 setMessage + setItems」时列表项不显示（只剩说明文字与「关闭」），
        // 引导弹窗因此不可操作。改为纯列表弹窗：标题写明还差几项，列表项自带【必需】/【可选】标记。
        Ui.dialog(this, theme)
                .setTitle(needRequired
                        ? "还差 " + missingRequiredCount() + " 项必需设置，点一项去开启"
                        : "可选增强设置（不开启也能模拟）")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int k = kinds.get(which);
                        if (k == 1) {
                            openDevSettings();
                        } else if (k == 2) {
                            requestLocationPerm();
                        } else if (k == 3) {
                            openOverlaySettings();
                        } else {
                            openBatterySettings();
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable ignored) {
        }
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(
                        android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    // ---- 首次使用引导：把分散的授权集中到一处 ----

    /** 判断不了时当作已开启，避免误报。 */
    // ---- 首次使用引导：把分散的授权集中到一处 ----

    /** 判断不了时当作已开启，避免误报。 */
    private boolean mockAllowed() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            return ops.checkOpNoThrow("android:mock_location",
                    android.os.Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---- 真实位置：应用一打开就落在用户本人所在处 ----

    private void locateRealOnce() {
        if (locatedOnce) return;
        locatedOnce = true;
        // 先读系统缓存（通常已经有上一次定位结果），再请求一次更精确的
        locateBySystem();
        locateByAmap();
    }

    /** 高德定位：有 WiFi/基站辅助，室内比纯系统定位可靠。返回 GCJ-02。 */
    private boolean locateByAmap() {
        try {
            AMapLocationClient.updatePrivacyShow(this, true, true);
            AMapLocationClient.updatePrivacyAgree(this, true);
            locClient = new AMapLocationClient(getApplicationContext());
            AMapLocationClientOption opt = new AMapLocationClientOption();
            opt.setOnceLocation(true);
            opt.setOnceLocationLatest(true);
            opt.setNeedAddress(false);
            opt.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
            locClient.setLocationOption(opt);
            locClient.setLocationListener(new AMapLocationListener() {
                @Override
                public void onLocationChanged(AMapLocation loc) {
                    if (loc == null) return;
                    android.util.Log.i("mockloc", "amap locate err=" + loc.getErrorCode()
                            + " " + loc.getLatitude() + "," + loc.getLongitude());
                    if (loc.getErrorCode() == 0 && loc.getLatitude() != 0) {
                        applyRealGcj(loc.getLatitude(), loc.getLongitude());
                    }
                    try {
                        locClient.stopLocation();
                    } catch (Throwable ignored) {
                    }
                }
            });
            locClient.startLocation();
            return true;
        } catch (Throwable t) {
            android.util.Log.e("mockloc", "amap locate init failed", t);
            return false;
        }
    }

    /** 回落到系统定位：拿到的是 WGS-84，需要转换。 */
    private void locateBySystem() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return;
            List<String> providers = lm.getProviders(true);
            Location best = null;
            for (int i = 0; i < providers.size(); i++) {
                Location l = lm.getLastKnownLocation(providers.get(i));
                if (l == null || isMockLocation(l)) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
            android.util.Log.i("mockloc", "sys locate best="
                    + (best == null ? "null" : best.getLatitude() + "," + best.getLongitude()));
            if (best != null) {
                applyReal(best.getLatitude(), best.getLongitude());
            } else {
                ui.postDelayed(locateFailHint, 6000);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyRealGcj(double gcjLat, double gcjLng) {
        realApplied = true;
        curLat = gcjLat;
        curLng = gcjLng;
        Repo.setLocation(this, curLat, curLng);
        if (mapReady && marker != null && aMap != null) {
            LatLng ll = new LatLng(curLat, curLng);
            marker.setPosition(ll);
            applyMapAnchor();
            aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(ll, 16f));
        }
        ui.removeCallbacks(addrTask);
        ui.postDelayed(addrTask, 300);
        updateState();
    }

    private final Runnable locateFailHint = new Runnable() {
        @Override
        public void run() {
            if (realApplied) return;
            Toast.makeText(MainActivity.this,
                    "没拿到当前位置。请确认系统定位已开启，或直接点地图选位置。",
                    Toast.LENGTH_LONG).show();
        }
    };

    /** 自家模拟服务在跑时，系统位置就是假的，不能拿来当真实位置。 */
    private boolean isMockLocation(Location l) {
        if (Build.VERSION.SDK_INT >= 31) return l.isMock();
        return l.isFromMockProvider();
    }

    private void applyReal(double wgsLat, double wgsLng) {
        realApplied = true;
        double[] gcj = Geo.wgs2gcj(wgsLat, wgsLng);
        curLat = gcj[0];
        curLng = gcj[1];
        Repo.setLocation(this, curLat, curLng);
        if (mapReady && marker != null && aMap != null) {
            LatLng ll = new LatLng(curLat, curLng);
            marker.setPosition(ll);
            applyMapAnchor();
            aMap.animateCamera(CameraUpdateFactory.newLatLngZoom(ll, 16f));
        }
        ui.removeCallbacks(addrTask);
        ui.postDelayed(addrTask, 300);
        updateState();
    }

    private void openDevSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            Toast.makeText(this, "找到「选择模拟位置信息应用」，选中「定位模拟器」", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开开发者选项", Toast.LENGTH_SHORT).show();
        }
    }

    /** 未授权时把主按钮变成引导，而不是让用户点一个注定失败的按钮。 */
    private void updateState() {
        refreshGuide();
        refreshKeyHint();
        int m = Repo.mode(this);
        String mode;
        if (MockService.Status.running && MockService.MODE_JOYSTICK.equals(MockService.Status.mode)) {
            mode = "摇杆";
        } else if (m == Repo.MODE_ROUTE && Repo.activePath(this).length() > 0) {
            String name = Repo.activeName(this);
            mode = name.length() > 0 ? "沿路线 · " + name : "沿路线";
        } else {
            mode = "定点";
        }

        boolean running = MockService.Status.running;
        boolean paused = MockService.Status.paused;

        // 2.18：运行中收起「更多工具」——收藏这里/摇杆模式/目标里程都是启动前的准备动作，
        // 运行中只留状态、进度、速度与暂停/停止（与常去 rail 的运行中隐藏保持一致）。
        if (tvMoreTools != null) {
            tvMoreTools.setVisibility(running ? View.GONE : View.VISIBLE);
            if (running && toolsOpen) {
                toolsOpen = false;
                toolsRow.setVisibility(View.GONE);
                tvMoreTools.setText("更多工具  ▾");
            }
        }

        // 2.13：识别“到达目标自动停止” —— 服务把 running 置回 false 且保留 note，
        // 这里负责提示一句并同步落点，避免用户只看到按钮变回“开始模拟”以为闪退。
        if (sawRunning && !running) {
            String note = MockService.Status.note == null ? "" : MockService.Status.note;
            if (note.startsWith("已达目标")) {
                lastAutoStopNote = note;
                curLat = Repo.lat(this);
                curLng = Repo.lng(this);
                if (mapReady && marker != null && aMap != null) {
                    LatLng ll = new LatLng(curLat, curLng);
                    marker.setPosition(ll);
                    applyMapAnchor();
                    if (follow) aMap.moveCamera(CameraUpdateFactory.newLatLng(ll));
                }
                ui.removeCallbacks(addrTask);
                ui.postDelayed(addrTask, 300);
                savePrefs();
                Toast.makeText(this, note, Toast.LENGTH_LONG).show();
            }
        }
        sawRunning = running;

        if (!mockAllowed() || !hasFineLocation()) {
            if (!mockAllowed() && !hasFineLocation()) {
                tvSub.setText("先在开发者选项里把「选择模拟位置信息应用」设为定位模拟器，并允许使用定位");
            } else if (!mockAllowed()) {
                tvSub.setText("先在开发者选项里把「选择模拟位置信息应用」设为定位模拟器");
            } else {
                tvSub.setText("还没有开启定位权限：点「去完成设置」按提示允许");
            }
            tvSub.setTextColor(theme.danger);
            setToggleLabel("去完成设置");
            if (btnStop != null) btnStop.setVisibility(View.GONE);
            if (progressBar != null) {
                progressBar.setVisibility(View.GONE);
                progressBar.reset(); // 2.18.1：清 shown，下一轮进度从 0 起，不从 100% 倒抽
            }
            // 2.18：缺权限的引导态也要让速度分段轨显示当前选中项（否则四段全灰，像没选速度）。
            if (speedRow != null) refreshSpeedChips();
            updateFavRail();
            applyStatusVisual(false, false);
            applyMapAnchor();
            return;
        }

        if (btnStop != null) btnStop.setVisibility(running ? View.VISIBLE : View.GONE);
        if (speedRow != null) {
            // 2.18：速度分段轨常驻（放在主按钮上方），启动前也能改。
            refreshSpeedChips();
        }

        if (running) {
            StringBuilder sb = new StringBuilder(paused ? "已暂停" : "正在模拟");
            if ("atStart".equals(MockService.Status.phase)) {
                sb.append(" · 已在起点 · 即将出发");
            } else {
                sb.append(" · ").append(mode);
                if (MockService.Status.hasProgress()) {
                    sb.append(" · ").append(Math.round(MockService.Status.ratio() * 100)).append("%");
                    long sec = MockService.Status.remainingSeconds();
                    if (sec >= 0) sb.append(" · 剩余 ").append(fmtDur(sec));
                }
                // 2.13：运行中显示当前速度与预设名，点速度 chip 后能立刻看到反馈
                if (MockService.MODE_FIXED.equals(MockService.Status.mode)) {
                    sb.append(" · 原地不动");
                } else if (MockService.Status.speed > 0.05f) {
                    sb.append(" · ").append(Formats.speedText(MockService.Status.speed));
                }
            }
            tvSub.setText(sb.toString());
            // 2.14：运行/暂停不再只靠文字颜色区分，同时有状态灯（呼吸绿/橙）与进度条
            tvSub.setTextColor(paused ? theme.paused : theme.running);
            setToggleLabel(paused ? "继续" : "暂停");
            if (progressBar != null) {
                if (MockService.Status.hasProgress()) {
                    progressBar.setVisibility(View.VISIBLE);
                    // 追赶式平滑：500ms 一次轮询，进度条自己补间，避免一格一格跳
                    progressBar.setProgressSmooth((int) (MockService.Status.ratio() * 1000));
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }
        } else {
            if (lastAutoStopNote.length() > 0) {
                tvSub.setText(lastAutoStopNote);
                tvSub.setTextColor(theme.onSurfaceVariant);
            } else {
                tvSub.setText("未开始 · " + mode);
                tvSub.setTextColor(theme.onSurfaceVariant);
            }
            setToggleLabel("开始");
            if (progressBar != null) {
                progressBar.setVisibility(View.GONE);
                progressBar.reset(); // 2.18.1：停止后清空 shown（见 ProgressCapsule.reset）
            }
        }
        updateFavRail();
        applyStatusVisual(running, paused);
        applyMapAnchor();
    }

    /**
     * 2.14：主按钮文案的统一切换口——只有文字真的变化才触发一次微弹（避免每 500ms 轮询都抖一下），
     * 同时按状态切换按钮种类：未开始/继续=绿主按钮，暂停中=橙调（提示"已暂停，点继续"）。
     */
    private void setToggleLabel(String label) {
        boolean changed = !label.equals(lastToggleLabel);
        lastToggleLabel = label;
        int kind = MockService.Status.running && MockService.Status.paused
                ? Press3DView.PAUSED : Press3DView.PRIMARY;
        if (btnToggle.getKind() != kind) btnToggle.setKind(kind);
        if (changed) {
            btnToggle.setLabelAnimated(label);
        } else if (!label.contentEquals(btnToggle.getText())) {
            btnToggle.setText(label);
        }
    }

    /**
     * 2.14：状态灯 + 呼吸动画。运行中（未暂停）绿点缓慢呼吸；暂停橙点常亮；未开始灰点。
     * 只在状态真正变化时动，避免每次轮询重启动画。
     */
    private void applyStatusVisual(boolean running, boolean paused) {
        String key = !running ? "idle" : (paused ? "paused" : "run");
        if (key.equals(lastStateKey)) {
            // 2.18.1：onPause 会停掉呼吸；回前台状态没变（key 相同）时要把呼吸重新接上
            if (running && !paused && statusDot != null && breathAnim == null) {
                breathAnim = MotionUtil.breath(statusDot, Motion.BREATH_MS);
            }
            return;
        }
        lastStateKey = key;
        if (breathAnim != null) {
            breathAnim.cancel();
            breathAnim = null;
        }
        if (statusDot == null) return;
        statusDot.setAlpha(1f);
        final int color = !running ? theme.text3 : (paused ? theme.paused : theme.running);
        if (lastDotColor == 0) {
            lastDotColor = color;
            statusDot.setBackground(Ui.dot(this, color, 9).getBackground());
        } else {
            // 2.19：状态灯颜色 160ms 过渡（未开始灰 → 运行绿 → 暂停琥珀），不再硬切
            if (dotAnim != null) {
                dotAnim.cancel();
                dotAnim = null;
            }
            final int from = lastDotColor;
            lastDotColor = color;
            dotAnim = android.animation.ValueAnimator.ofArgb(from, color);
            dotAnim.setDuration(160);
            dotAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    if (statusDot != null && key.equals(lastStateKey)) {
                        int c = ((Integer) a.getAnimatedValue()).intValue();
                        statusDot.setBackground(Ui.dot(MainActivity.this, c, 9).getBackground());
                    }
                }
            });
            dotAnim.start();
        }
        if (running && !paused) {
            breathAnim = MotionUtil.breath(statusDot, Motion.BREATH_MS);
        }
    }

    private String coordText() {
        return Geo.fmt(curLat, 5) + ", " + Geo.fmt(curLng, 5);
    }

    // ---- 搜索 ----

    private void doSearch() {
        final String q = etSearch.getText().toString().trim();
        if (q.length() == 0) return;
        hideKeyboard();
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastSearchAt < 1500) return;
        lastSearchAt = now;
        if (q.equals(lastQuery) && lastHits != null && now - lastQueryAt < 120000) {
            renderSearch(lastHits);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Places.Hit> hits = Places.search(MainActivity.this, q);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        lastQuery = q;
                        lastHits = hits;
                        lastQueryAt = android.os.SystemClock.elapsedRealtime();
                        renderSearch(hits);
                    }
                });
            }
        }).start();
    }

    private void renderSearch(List<Places.Hit> hits) {
        resultList.removeAllViews();
        if (hits.isEmpty()) {
            Toast.makeText(this, "没找到，换个词或过几秒再试", Toast.LENGTH_SHORT).show();
            resultWrapper.setVisibility(View.GONE);
            updateFavRail();
            return;
        }
        resultWrapper.setVisibility(View.VISIBLE);
        updateFavRail();
        MotionUtil.showPop(resultWrapper, 0);
        for (int i = 0; i < hits.size(); i++) {
            final Places.Hit h = hits.get(i);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(14), dp(12), dp(14), dp(12));
            item.setBackground(Ui.round(0x00000000, dp(12)));
            item.setClickable(true);
            // 2.14：结果行也有按压缩放（不消费事件，点击照常触发）
            Ui.addPressScale(item);
            TextView t = new TextView(this);
            t.setText(h.title);
            t.setTextSize(15);
            t.setTextColor(theme.onSurface);
            TextView d = new TextView(this);
            d.setText(h.detail);
            d.setTextSize(12);
            d.setTextColor(theme.onSurfaceVariant);
            d.setPadding(0, dp(2), 0, 0);
            item.addView(t);
            item.addView(d);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MotionUtil.fadeOut(resultWrapper, null);
                    etSearch.setText(h.title);
                    etSearch.clearFocus();
                    pick(new LatLng(h.lat, h.lng));
                    tvAddr.setText(h.title);
                }
            });
            resultList.addView(item);
            MotionUtil.enterUp(item, Math.min(i * 28, 200), 6f, 240);
        }
    }

    // ---- 常用地点 chips ----

    private void renderChips() {
        if (favRow == null || chipRow == null) return;
        favRow.removeAllViews();
        chipRow.removeAllViews();

        // 收藏地点 → 顶部「常去」rail（未运行、搜索面板未开时显示）
        List<Store.Item> favs = Store.favs(this);
        for (int i = 0; i < favs.size(); i++) {
            final Store.Item it = favs.get(i);
            final int idx = i;
            TextView chip = tonalChip(favLabel(it), false);
            chip.setContentDescription("收藏地点：" + it.name + "，长按可删除");
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pick(new LatLng(it.lat, it.lng));
                    tvAddr.setText(it.name);
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    Ui.dialog(MainActivity.this, theme)
                            .setTitle("删除收藏地点")
                            .setMessage("确定删除「" + it.name + "」吗？")
                            .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    Store.removeFav(MainActivity.this, idx);
                                    renderChips();
                                    Toast.makeText(MainActivity.this, "已删除收藏「" + it.name + "」", Toast.LENGTH_SHORT).show();
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                    return true;
                }
            });
            favRow.addView(chip, chipLp());
        }

        // 更多工具（卡内折叠区）：收藏这个位置 / 摇杆模式 / 目标里程
        TextView add = tonalChip("收藏这里", false);
        add.setContentDescription("收藏这个位置");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askSaveFav();
            }
        });
        chipRow.addView(add, chipLp());

        TextView joy = tonalChip("摇杆模式", false);
        joy.setContentDescription("摇杆模式：用悬浮摇杆控制移动");
        joy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleJoystick();
            }
        });
        chipRow.addView(joy, chipLp());

        final boolean hasTarget = Repo.targetKm(this) > 0;
        TextView target = tonalChip(targetLabel(), hasTarget);
        target.setContentDescription(hasTarget
                ? "目标里程：" + fmtKm(Repo.targetKm(this)) + " 公里，点击修改"
                : "设置目标里程");
        target.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askTargetKm();
            }
        });
        chipRow.addView(target, chipLp());

        updateFavRail();
        // 2.19：只在首次或收藏数变化时播错峰入场（从设置页返回 onResume→renderChips 不再整行闪一下）
        boolean animate = favs.size() != lastFavCount;
        lastFavCount = favs.size();
        if (animate) {
            for (int i = 0; i < favRow.getChildCount(); i++) {
                MotionUtil.enterUp(favRow.getChildAt(i), Math.min(i * 22, 140), 4f, 220);
            }
        }
    }
    private String targetLabel() {
        float km = Repo.targetKm(this);
        return km > 0 ? "目标 " + fmtKm(km) + " 公里" : "设目标";
    }

    /** 公里数的口语写法：整数不带小数（3 → “3”），非整数最多两位（2.5 → “2.5”）。 */
    static String fmtKm(float km) {
        if (Math.abs(km - Math.round(km)) < 0.005f) return String.valueOf(Math.round(km));
        String s = Geo.fmt(km, 2);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** 到达目标自动停止：给校园跑这类固定里程的场景用。 */
    private void askTargetKm() {
        final EditText input = new EditText(this);
        styleDialogInput(input);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        float cur = Repo.targetKm(this);
        input.setText(cur > 0 ? String.valueOf(cur) : "");
        input.setHint("公里，例如 2 或 2.5");

        final android.app.AlertDialog dlg = Ui.dialog(this, theme)
                .setTitle("到达目标自动停止")
                .setMessage("沿路线或拖动摇杆时，累计走满该里程会自动停止并提示；「定点 · 原地不动」模式不累计里程，不受影响。")
                .setView(dialogInputWrap(input))
                .setPositiveButton("确定", null)
                .setNeutralButton("清除目标", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.show();
        Ui.styleDialog(dlg, theme);
        // 2.13：原来的“确定”用默认监听，非法输入被吞成 0 并提示“已取消目标”，
        // 很容易让人以为目标设置成功。这里先校验、不关闭弹窗，并单独提供“清除目标”。
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String s = input.getText().toString().trim();
                float val = -1f;
                try {
                    val = Float.parseFloat(s);
                } catch (Exception ignored) {
                }
                if (s.length() == 0 || Float.isNaN(val) || Float.isInfinite(val) || val < 0f || val > 500f) {
                    input.setError("请输入 0–500 之间的公里数，例如 2 或 2.5");
                    return;
                }
                Repo.setTargetKm(MainActivity.this, val);
                renderChips();
                dlg.dismiss();
                Toast.makeText(MainActivity.this,
                        val > 0 ? "到达 " + fmtKm(val) + " 公里后自动停止"
                                : "未设置目标（不限里程）",
                        Toast.LENGTH_SHORT).show();
            }
        });
        dlg.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Repo.setTargetKm(MainActivity.this, 0f);
                renderChips();
                dlg.dismiss();
                Toast.makeText(MainActivity.this, "已清除目标距离", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** 摇杆要不要悬浮窗权限；没有就直接引导去开。 */
    private void toggleJoystick() {
        boolean joyRunning = MockService.Status.running
                && MockService.MODE_JOYSTICK.equals(MockService.Status.mode);
        if (joyRunning) {
            stopMock();
            return;
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "摇杆是一个悬浮窗，请先允许「悬浮窗」权限", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) {
            }
            return;
        }
        clearTrail();
        hasOrigin = false;
        lastAutoStopNote = "";
        Intent i = new Intent(this, MockService.class)
                .setAction(MockService.ACTION_START)
                .putExtra(MockService.EXTRA_LAT, curLat)
                .putExtra(MockService.EXTRA_LNG, curLng)
                .putExtra(MockService.EXTRA_SPEED, Math.max(3f, Repo.speed(this)))
                .putExtra(MockService.EXTRA_ACC, Repo.acc(this))
                .putExtra(MockService.EXTRA_MODE, MockService.MODE_JOYSTICK);
        startForegroundService(i);
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateState();
            }
        }, 600);
    }

    private String favLabel(Store.Item it) {
        String n = it.name == null ? "" : it.name.trim();
        if (n.matches("[0-9.\\-]+, ?[0-9.\\-]+")) return "未命名";
        return n.length() > 10 ? n.substring(0, 10) + "…" : n;
    }

    /** 2.18：tonal 胶囊（未选=中性填充，选中=主色 tonal 底 + 深绿字）—— 用于收藏/摇杆/目标。 */
    private TextView tonalChip(String label, boolean on) {
        Press3DView t = new Press3DView(this, theme, label, Press3DView.TONAL);
        t.setTextSize(13.5f);
        t.setSelectedState(on);
        return t;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(Ui.TOUCH_DP));
        lp.rightMargin = dp(8);
        return lp;
    }
    /** 2.18：弹窗内输入框统一为圆角输入面 + 边距（与设置页同一套材质）。 */
    private void styleDialogInput(EditText e) {
        e.setTextSize(15);
        e.setTextColor(theme.text);
        e.setHintTextColor(theme.text3);
        e.setBackground(Ui.round(theme.inputBg, dp(12), dp(1), theme.stroke));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.setMinHeight(dp(Ui.TOUCH_DP));
        e.setSingleLine(true);
    }

    private View dialogInputWrap(EditText e) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(12), dp(24), dp(2));
        box.addView(e, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(Ui.TOUCH_DP)));
        return box;
    }

    private void askSaveFav() {
        final EditText input = new EditText(this);
        styleDialogInput(input);
        input.setHint("例如：家、公司");
        Ui.dialog(this, theme)
                .setTitle("收藏这个位置")
                .setView(dialogInputWrap(input))
                .setPositiveButton("收藏", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Store.addFav(MainActivity.this, input.getText().toString(), curLat, curLng);
                        renderChips();
                        Toast.makeText(MainActivity.this, "已收藏", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---- 路线预览 ----

    private void refreshRoutePreview() {
        if (!mapReady || aMap == null) return;
        if (routeLine != null) {
            routeLine.remove();
            routeLine = null;
        }
        String path = Repo.activePath(this);
        if (path.length() == 0) return;
        // 路线离当前位置太远时不画，避免地图上出现一条指向远方的误导线
        double[] start = RouteStore.start(path);
        if (start != null) {
            double d = Geo.distance(curLat, curLng, start[0], start[1]);
            if (d > 30000) return;
        }
        List<LatLng> pts = new ArrayList<LatLng>();
        String[] items = path.split(";");
        for (int i = 0; i < items.length; i++) {
            String[] f = items[i].split(",");
            if (f.length < 2) continue;
            try {
                pts.add(new LatLng(Double.parseDouble(f[0]), Double.parseDouble(f[1])));
            } catch (NumberFormatException ignored) {
            }
        }
        if (pts.size() < 2) return;
        routeLine = aMap.addPolyline(new PolylineOptions()
                .addAll(pts)
                .width(dp(6))
                .color(theme.dark ? 0xCC8AB4F8 : 0xCC2F6FED));
    }

    // ---- 启停 ----

    /** 有目标距离时提前告知，否则走一半自动停止会被当成 bug。 */
    private void announceTarget() {
        float tk = Repo.targetKm(this);
        if (tk <= 0) return;
        Toast.makeText(this,
                "到 " + fmtKm(tk) + " 公里自动停止；想一直走，点「目标 " + fmtKm(tk) + " 公里」清除目标",
                Toast.LENGTH_LONG).show();
    }

    /** 有目标距离时提前告知，否则走一半自动停止会被当成 bug。 */
    private void startMock() {
        announceTarget();
        int mode = Repo.mode(this);
        if (mode == Repo.MODE_ROUTE) {
            final String path = Repo.activePath(this);
            if (path.length() == 0) {
                Toast.makeText(this, "还没有选中路线，去设置里选一条或画一条", Toast.LENGTH_LONG).show();
                return;
            }
            double[] start = RouteStore.start(path);
            if (start != null) {
                double dist = Geo.distance(curLat, curLng, start[0], start[1]);
                if (dist > 1000) {
                    Ui.dialog(this, theme)
                            .setTitle("路线起点在别处")
                            .setMessage("路线起点在 " + fmtDist(dist) + " 外。开始后模拟位置会直接设到起点，"
                                    + "然后沿路线移动。你设定的位置不会被改动，停止后会回到原处。")
                            .setPositiveButton("开始", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    launchRoute(path);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                    return;
                }
            }
            launchRoute(path);
        } else {
            launchFixed();
        }
    }

    private void launchRoute(String path) {
        clearTrail();
        lastAutoStopNote = "";
        originLat = curLat;
        originLng = curLng;
        hasOrigin = true;
        Intent i = new Intent(this, MockService.class)
                .setAction(MockService.ACTION_START)
                .putExtra(MockService.EXTRA_LAT, curLat)
                .putExtra(MockService.EXTRA_LNG, curLng)
                .putExtra(MockService.EXTRA_SPEED, Repo.speed(this))
                .putExtra(MockService.EXTRA_ACC, Repo.acc(this))
                .putExtra(MockService.EXTRA_MODE, MockService.MODE_ROUTE)
                .putExtra(MockService.EXTRA_PATH, path)
                .putExtra(MockService.EXTRA_LOOP, Repo.loop(this));
        startForegroundService(i);
        RouteStore.addHistory(this, path);
        savePrefs();
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateState();
            }
        }, 600);
    }

    private void launchFixed() {
        clearTrail();
        hasOrigin = false;
        lastAutoStopNote = "";
        Intent i = new Intent(this, MockService.class)
                .setAction(MockService.ACTION_START)
                .putExtra(MockService.EXTRA_LAT, curLat)
                .putExtra(MockService.EXTRA_LNG, curLng)
                .putExtra(MockService.EXTRA_SPEED, Repo.speed(this))
                .putExtra(MockService.EXTRA_ACC, Repo.acc(this))
                .putExtra(MockService.EXTRA_MODE, MockService.MODE_FIXED);
        startForegroundService(i);
        savePrefs();
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateState();
            }
        }, 600);
    }

    private String fmtDist(double m) {
        return m >= 1000 ? Geo.fmt(m / 1000.0, 1) + " 公里" : Geo.fmt(m, 0) + " 米";
    }

    private void stopMock() {
        // 用 startService 传 STOP，服务需要收到 action 才能执行 provider 注销
        lastAutoStopNote = "";
        startService(new Intent(this, MockService.class).setAction(MockService.ACTION_STOP));
        Toast.makeText(this, "已停止模拟位置", Toast.LENGTH_SHORT).show();
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateState();
                // 路线是“播放”，停下来就回到用户设定的位置
                if (hasOrigin) {
                    curLat = originLat;
                    curLng = originLng;
                    hasOrigin = false;
                    savePrefs();
                    if (mapReady && marker != null) {
                        marker.setPosition(new LatLng(curLat, curLng));
                        applyMapAnchor();
                        aMap.animateCamera(CameraUpdateFactory.newLatLng(new LatLng(curLat, curLng)));
                    }
                    ui.postDelayed(addrTask, 300);
                }
            }
        }, 400);
    }

    private double parseD(String s, double def) {
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return def;
        }
    }

    // ---- 生命周期 ----

    @Override
    protected void onResume() {
        super.onResume();
        AppState.mainVisible = true;
        activityResumed = true;
        if (mapView != null) mapView.onResume();
        // 2.15：开启动画还没结束就返回前台，接着播（不在后台偷跑完）
        if (splashView != null) {
            // 2.15.1：开播时机到了但当时不在前台 → 现在补开，再继续时间轴
            if (splashStartPending) startSplashNow();
            splashView.resumeAnimation();
        }
        // 位置只由本页维护：回到前台时不再从存储覆盖，避免把刚定位到的真实位置冲掉
        updateState();
        renderChips();
        refreshRoutePreview();
        ui.post(poll);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERM) return;
        for (int i = 0; i < grantResults.length; i++) {
            if (grantResults[i] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                locatedOnce = false;
                locateRealOnce();
                break;
            }
        }
    }

    @Override
    protected void onPause() {
        AppState.mainVisible = false;
        activityResumed = false;
        ui.removeCallbacks(poll);
        // 2.18.1：后台不烧动画——停掉状态灯呼吸，alpha 复位；回前台由 applyStatusVisual 重新接上
        if (breathAnim != null) {
            breathAnim.cancel();
            breathAnim = null;
        }
        if (dotAnim != null) {
            dotAnim.cancel();
            dotAnim = null;
        }
        if (statusDot != null) statusDot.setAlpha(1f);
        if (splashView != null) splashView.pauseAnimation();
        savePrefs();
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        AppState.mainVisible = false;
        if (splashView != null) {
            splashView.stop();
            splashView = null;
        }
        if (breathAnim != null) {
            breathAnim.cancel();
            breathAnim = null;
        }
        if (dotAnim != null) {
            dotAnim.cancel();
            dotAnim = null;
        }
        if (locClient != null) {
            try {
                locClient.stopLocation();
                locClient.onDestroy();
            } catch (Throwable ignored) {
            }
        }
        if (mapView != null) mapView.onDestroy();
        super.onDestroy();
    }

    // ---- 持久化 ----

    private void loadPrefs() {
        curLat = Repo.lat(this);
        curLng = Repo.lng(this);
    }

    private void savePrefs() {
        Repo.setLocation(this, curLat, curLng);
    }

    // ---- 工具 ----

    private void hideKeyboard() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            im.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(24);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
