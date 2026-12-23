package com.self.mockloc;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 设置页（2.19 首屏重构，按 study-2 §3.3）：
 *   0) 2.20 新增：高德地图 Key —— 输入框 + 旁边「获取 Key」官方网页链接 + 包名/签名 SHA-1 复制；
 *      保存后应用自动重载，地图立即用新 Key 生效（普通用户不必自己编译 APK）
 *   1) 移动方式：定点 / 沿路线（分段）+ 「当前路线」入口（整行 → RoutesActivity 我的路线子页）
 *   2) 移动速度：4 个 Press3DView.CHIP 预设（等宽 48dp）+ 自定义输入 + 换算提示，默认首屏可见
 *   3) 更多设置：默认折叠的 6 项（定位精度 / 目标里程 / 循环 / 省电白名单 / 模拟位置权限 / 自检）
 *
 * 路线列表、最近使用、画路线与保存弹窗都迁到 RoutesActivity；本页只留入口与当前路线摘要。
 * 只改“怎么动”，不碰“在哪”——位置由主界面独立维护。
 */
public class SettingsActivity extends Activity {

    private Theme theme;
    private SharedPreferences sp;

    // 2.20：高德地图 Key（用户自填；保存后自动重载应用生效）
    private EditText etKey;
    private TextView tvKeyState;

    // 移动方式
    private TextView segFixed, segRoute;
    private TextView tvModeDesc;
    private LinearLayout routeRow;
    private TextView tvRouteValue;

    // 移动速度
    private EditText etSpeed;
    private TextView tvSpeedHint;
    // 2.14：速度预设改为 Press3DView.CHIP（未选灰面、选中主色面 + 按压回弹）
    private final java.util.List<Press3DView> speedChips = new java.util.ArrayList<Press3DView>();
    private final java.util.List<Float> speedValues = new java.util.ArrayList<Float>();

    // 更多设置
    private EditText etAcc, etTarget;
    private LinearLayout advancedBox;
    private TextView advChevron;
    private boolean advOpen;
    private TextView checkTarget;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        theme = Theme.get(this);
        Ui.systemBars(this, theme);
        getWindow().setBackgroundDrawable(new ColorDrawable(theme.surface));
        sp = getSharedPreferences("mockloc", MODE_PRIVATE);

        // 2.1 及以前把路线存在 route 键里，先把旧路线搬进「我的路线」
        migrateLegacyRoute();
        // 模式指向路线但实际没有路线时回落到定点，避免出现自相矛盾的状态
        normalizeMode();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.surface);

        // ---- 顶栏（固定，不随内容滚动）----
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(6), dp(16), dp(2));
        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(15);
        back.setTextColor(theme.primary);
        back.setGravity(Gravity.CENTER_VERTICAL);
        // 2.13：返回按钮可点高度撑到 48dp
        back.setPadding(dp(4), 0, dp(16), 0);
        back.setMinHeight(dp(Ui.TOUCH_DP));
        back.setMinWidth(dp(Ui.TOUCH_DP));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        TextView title = new TextView(this);
        title.setText("设置");
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.text);
        top.addView(back);
        top.addView(title);
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), 0, dp(16), dp(28));
        sv.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ================= 0. 高德地图 Key（2.20 新增，置顶） =================
        addKeySection(content);

        // ================= 1. 移动方式 =================
        content.addView(section("移动方式", 12));

        LinearLayout modeCard = newCard();
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Ui.round(theme.fill, dp(12), dp(1), theme.stroke));
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        segFixed = segItem("定点", false);
        segRoute = segItem("沿路线", true);
        LinearLayout.LayoutParams segLp1 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        segLp1.leftMargin = dp(2);
        segLp1.rightMargin = dp(2);
        seg.addView(segFixed, segLp1);
        LinearLayout.LayoutParams segLp2 = new LinearLayout.LayoutParams(0, dp(40), 1f);
        segLp2.leftMargin = dp(2);
        segLp2.rightMargin = dp(2);
        seg.addView(segRoute, segLp2);
        modeCard.addView(seg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tvModeDesc = new TextView(this);
        tvModeDesc.setTextSize(12f);
        tvModeDesc.setTextColor(theme.text2);
        tvModeDesc.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(8);
        modeCard.addView(tvModeDesc, descLp);

        // 分隔线 + 「当前路线」行：整行 → RoutesActivity（我的路线子页）
        // 始终显示（含定点模式）：它是 2.19 设置页里「我的路线 / 最近使用 / 画路线」的唯一入口。
        View modeDiv = new View(this);
        modeDiv.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams modeDivLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        modeDivLp.topMargin = dp(8);
        modeCard.addView(modeDiv, modeDivLp);

        routeRow = new LinearLayout(this);
        routeRow.setOrientation(LinearLayout.HORIZONTAL);
        routeRow.setGravity(Gravity.CENTER_VERTICAL);
        routeRow.setMinimumHeight(dp(Ui.TOUCH_DP));
        routeRow.setPadding(dp(4), 0, dp(2), 0);
        routeRow.setClickable(true);
        routeRow.setFocusable(true);
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rrLp.topMargin = dp(4);
        modeCard.addView(routeRow, rrLp);
        TextView routeLabel = new TextView(this);
        routeLabel.setText("当前路线");
        routeLabel.setTextSize(14.5f);
        routeLabel.setTextColor(theme.text);
        routeRow.addView(routeLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tvRouteValue = new TextView(this);
        tvRouteValue.setTextSize(13.5f);
        tvRouteValue.setMaxLines(1);
        tvRouteValue.setEllipsize(TextUtils.TruncateAt.END);
        tvRouteValue.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rvLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rvLp.leftMargin = dp(8);
        routeRow.addView(tvRouteValue, rvLp);
        routeRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, RoutesActivity.class));
            }
        });
        Ui.addPressScale(routeRow);
        content.addView(modeCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ================= 2. 移动速度 =================
        content.addView(section("移动速度", 14));
        LinearLayout speedCard = newCard();
        // 4 个预设直接等宽铺在卡片里（每个 CHIP 高 48dp：Verify214Test 锁定 LayoutParams.height == dp(48)）
        LinearLayout speeds = new LinearLayout(this);
        speeds.setOrientation(LinearLayout.HORIZONTAL);
        speeds.addView(step("步行", 1.4f));
        speeds.addView(step("跑步", 3.0f));
        speeds.addView(step("骑行", 5f));
        speeds.addView(step("驾车", 15f));
        speedCard.addView(speeds, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams speedRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        speedRowLp.topMargin = dp(8);
        speedCard.addView(speedRow, speedRowLp);

        etSpeed = new EditText(this);
        styleInput(etSpeed);
        etSpeed.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etSpeed.setText(String.valueOf(Repo.speed(this)));
        etSpeed.setHint("例如 1.4");
        etSpeed.setSingleLine(true);
        speedRow.addView(etSpeed, new LinearLayout.LayoutParams(0, dp(Ui.TOUCH_DP), 1f));
        TextView speedUnit = new TextView(this);
        speedUnit.setText("米/秒");
        speedUnit.setTextSize(12.5f);
        speedUnit.setTextColor(theme.text2);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unitLp.leftMargin = dp(10);
        speedRow.addView(speedUnit, unitLp);

        tvSpeedHint = new TextView(this);
        tvSpeedHint.setTextSize(12f);
        tvSpeedHint.setLineSpacing(0f, 1.12f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(6);
        speedCard.addView(tvSpeedHint, hintLp);
        updateSpeedHint(Repo.speed(this));
        refreshSpeedSelection();
        etSpeed.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                float v = parseSpeed(s.toString());
                updateSpeedHint(v);
                refreshSpeedSelection();
            }
        });
        content.addView(speedCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ================= 3. 更多设置（默认折叠）=================
        LinearLayout advCard = newCard();
        LinearLayout advHead = new LinearLayout(this);
        advHead.setOrientation(LinearLayout.HORIZONTAL);
        advHead.setGravity(Gravity.CENTER_VERTICAL);
        advHead.setMinimumHeight(dp(Ui.TOUCH_DP));
        advHead.setPadding(dp(2), dp(2), dp(2), dp(2));
        advHead.setClickable(true);
        LinearLayout advCol = new LinearLayout(this);
        advCol.setOrientation(LinearLayout.VERTICAL);
        TextView advTitle = new TextView(this);
        advTitle.setText("更多设置");
        advTitle.setTextSize(15f);
        advTitle.setTypeface(Typeface.DEFAULT_BOLD);
        advTitle.setTextColor(theme.text);
        advCol.addView(advTitle);
        TextView advSub = new TextView(this);
        advSub.setText("定位精度 · 目标里程 · 循环 · 权限与自检");
        advSub.setTextSize(12f);
        advSub.setTextColor(theme.text2);
        LinearLayout.LayoutParams advSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        advSubLp.topMargin = dp(2);
        advCol.addView(advSub, advSubLp);
        advHead.addView(advCol, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        advChevron = new TextView(this);
        advChevron.setText("▾");
        advChevron.setTextSize(15f);
        advChevron.setTextColor(theme.text2);
        advChevron.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(28),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chevLp.leftMargin = dp(4);
        advHead.addView(advChevron, chevLp);
        advCard.addView(advHead, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        advancedBox = new LinearLayout(this);
        advancedBox.setOrientation(LinearLayout.VERTICAL);
        advancedBox.setVisibility(View.GONE);
        buildAdvanced(advancedBox);
        advCard.addView(advancedBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        advHead.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAdvanced();
            }
        });
        Ui.addPressScale(advHead);
        LinearLayout.LayoutParams advCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        advCardLp.topMargin = dp(14);
        content.addView(advCard, advCardLp);

        setContentView(root);
        refreshModeUi();
    }

    // ---- 生命周期 ----

    @Override
    protected void onResume() {
        super.onResume();
        AppState.mainVisible = true;
        // 从 RoutesActivity 返回后，移动方式 / 当前路线 / 速度输入都可能变了：重读 Repo 刷新首屏。
        normalizeMode();
        refreshModeUi();
        // 2.20：从浏览器/其它页面回来时，Key 的状态也可能变了
        refreshKeyState();
        if (etKey != null && !etKey.hasFocus()) etKey.setText(AmapKey.saved(this));
    }

    @Override
    protected void onPause() {
        AppState.mainVisible = false;
        super.onPause();
        // 2.13：只保存合法速度（>0 且 ≤30），非法输入保留在框里等用户改，不写坏设置。
        if (etSpeed != null) {
            float v = parseSpeed(etSpeed.getText().toString());
            if (v > 0f) Repo.setSpeed(this, v);
        }
        saveAcc();
        saveTarget();
    }

    /** 2.1 及以前把路线存在 route 键里，这里搬到“我的路线”并清掉旧键。 */
    private void migrateLegacyRoute() {
        if (Repo.activePath(this).length() > 0) return;
        String legacy = Store.normalizePath(sp.getString("route", ""));
        if (legacy.length() == 0) return;
        RouteStore.Plan p = RouteStore.addPlan(this, "旧路线", legacy);
        if (p != null) {
            Repo.setActivePath(this, p.path, p.name);
        }
        sp.edit().remove("route").apply();
    }

    private void normalizeMode() {
        if (Repo.mode(this) == Repo.MODE_ROUTE && Repo.activePath(this).length() == 0) {
            Repo.setMode(this, Repo.MODE_FIXED);
        }
    }

    // ---- 移动方式 / 当前路线 ----

    private void refreshModeUi() {
        if (segFixed == null) return;
        boolean route = Repo.mode(this) == Repo.MODE_ROUTE;
        styleSeg(segFixed, !route);
        styleSeg(segRoute, route);
        tvModeDesc.setText(route ? "从起点出发，按速度沿轨迹移动。" : "停在选定位置，不移动。");
        renderCurrent();
    }

    private void styleSeg(TextView t, boolean on) {
        t.setSelected(on);
        if (on) {
            t.setBackground(Ui.round(theme.primaryContainer, dp(10), dp(1), theme.primaryBorder));
            t.setTextColor(theme.primary);
            t.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            t.setBackground(null);
            t.setTextColor(theme.text2);
            t.setTypeface(Typeface.DEFAULT);
        }
    }

    private TextView segItem(String label, final boolean route) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(14f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onModeClick(route);
            }
        });
        return t;
    }

    private void onModeClick(boolean route) {
        if (route) {
            if (Repo.activePath(this).length() == 0) {
                Toast.makeText(this, "先在下面选一条路线，或画一条新的", Toast.LENGTH_LONG).show();
                Repo.setMode(this, Repo.MODE_FIXED);
                refreshModeUi();
                focusRouteRow();
                return;
            }
            Repo.setMode(this, Repo.MODE_ROUTE);
        } else {
            Repo.setMode(this, Repo.MODE_FIXED);
        }
        refreshModeUi();
    }

    /** 没选路线却点了「沿路线」：把「当前路线」行临时高亮一下，告诉用户入口在哪。 */
    private void focusRouteRow() {
        if (routeRow == null) return;
        routeRow.setBackground(Ui.round(Ui.mix(theme.card, theme.primary, 0.10f), dp(12), dp(1), theme.primaryBorder));
        MotionUtil.bumpOnce(routeRow, 0.03f);
        routeRow.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (routeRow != null) routeRow.setBackground(null);
            }
        }, 1500);
    }

    /** 「当前路线」行右侧的值：当前 activeName · 长度；没有则引导去选。 */
    private void renderCurrent() {
        if (tvRouteValue == null) return;
        // 2.19 修复：历史上「最近使用」会把已保存路线改成「最近路线」——这里按保存的路线名自愈。
        RoutesActivity.healActiveName(this);
        String path = Repo.activePath(this);
        if (path.length() == 0) {
            tvRouteValue.setText("未选择  ›");
            tvRouteValue.setTextColor(theme.text2);
            return;
        }
        String name = Repo.activeName(this);
        tvRouteValue.setText((name.length() == 0 ? "未命名" : name)
                + " · " + fmtLen(RouteStore.length(path)) + "  ›");
        tvRouteValue.setTextColor(theme.primary);
    }

    // ---- 移动速度 ----

    /** 解析速度输入；非法（空、非数字、≤0、>30）返回 -1。 */
    private float parseSpeed(String raw) {
        try {
            float v = Float.parseFloat(raw == null ? "" : raw.trim());
            if (Float.isNaN(v) || Float.isInfinite(v) || v <= 0f || v > 30f) return -1f;
            return v;
        } catch (Exception e) {
            return -1f;
        }
    }

    private View step(String label, final float v) {
        final Press3DView chip = new Press3DView(this, theme, label, Press3DView.CHIP);
        chip.setTextSize(13.5f);
        chip.setTag(Float.valueOf(v));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(Ui.TOUCH_DP), 1f);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                etSpeed.setText(String.valueOf(v));
                etSpeed.setSelection(etSpeed.getText().length());
                Repo.setSpeed(SettingsActivity.this, v);
                updateSpeedHint(v);
                refreshSpeedSelection();
                // 2.18.1：触感统一由 Press3DView.performClick 在点击成功时给，这里不再重复震
                MotionUtil.bounceOnce(chip);
            }
        });
        speedChips.add(chip);
        speedValues.add(Float.valueOf(v));
        return chip;
    }

    /** 2.13：输入框里的值正好等于某个预设时也高亮。2.14：选中态走 Press3DView 的选中面。 */
    private void refreshSpeedSelection() {
        float cur = parseSpeed(etSpeed == null ? "" : etSpeed.getText().toString());
        for (int i = 0; i < speedChips.size(); i++) {
            boolean on = cur > 0f && Math.abs(cur - speedValues.get(i).floatValue()) < 0.05f;
            speedChips.get(i).setSelectedState(on);
        }
    }

    private void updateSpeedHint(float v) {
        if (tvSpeedHint == null) return;
        if (v <= 0f) {
            tvSpeedHint.setText("请输入大于 0 的速度（米/秒），例如 1.4；当前输入无效，不会用于移动");
            tvSpeedHint.setTextColor(theme.danger);
            return;
        }
        double kmh = v * 3.6;
        String s = "约合 " + Geo.fmt(kmh, 0) + " 公里/小时 · 沿路线与摇杆使用";
        if (kmh > 120) s += "；数值偏高，请确认单位是米/秒";
        tvSpeedHint.setText(s);
        tvSpeedHint.setTextColor(kmh > 120 ? theme.danger : theme.text2);
    }

    // ---- 更多设置（默认折叠的 6 项）----

    private void toggleAdvanced() {
        advOpen = !advOpen;
        advancedBox.setVisibility(advOpen ? View.VISIBLE : View.GONE);
        if (advChevron != null) advChevron.setText(advOpen ? "▴" : "▾");
    }

    private void buildAdvanced(LinearLayout box) {
        View headDiv = new View(this);
        headDiv.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams hdlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        hdlp.topMargin = dp(12);
        box.addView(headDiv, hdlp);

        // ① 定位精度
        etAcc = new EditText(this);
        styleInput(etAcc);
        etAcc.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etAcc.setText(String.valueOf(Repo.acc(this)));
        etAcc.setHint("5");
        etAcc.setSingleLine(true);
        etAcc.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) saveAcc();
            }
        });
        etAcc.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                etAcc.setError(null);
            }
        });
        LinearLayout accRow = fieldRow("定位精度", etAcc, "米");
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        accLp.topMargin = dp(10);
        box.addView(accRow, accLp);
        LinearLayout.LayoutParams subLp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp1.topMargin = dp(4);
        box.addView(sub("上报给系统的水平误差，一般 5 米即可（1–100 米）"), subLp1);

        // ② 目标里程
        addDivider(box, 10, 2);
        etTarget = new EditText(this);
        styleInput(etTarget);
        etTarget.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        float tk = Repo.targetKm(this);
        etTarget.setText(tk <= 0 ? "0" : String.valueOf(tk));
        etTarget.setHint("0");
        etTarget.setSingleLine(true);
        etTarget.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) saveTarget();
            }
        });
        etTarget.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                etTarget.setError(null);
            }
        });
        LinearLayout targetRow = fieldRow("目标里程", etTarget, "公里");
        LinearLayout.LayoutParams targetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        targetLp.topMargin = dp(8);
        box.addView(targetRow, targetLp);
        LinearLayout.LayoutParams subLp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp2.topMargin = dp(4);
        box.addView(sub("到达目标自动停止；0 表示不限（与主界面同步）"), subLp2);

        // ③ 走完路线后自动重走（整行可点，右侧 Switch 仅沿路线生效）
        addDivider(box, 10, 2);
        LinearLayout loopRow = new LinearLayout(this);
        loopRow.setOrientation(LinearLayout.HORIZONTAL);
        loopRow.setGravity(Gravity.CENTER_VERTICAL);
        loopRow.setMinimumHeight(dp(Ui.TOUCH_DP));
        loopRow.setPadding(dp(2), dp(6), dp(2), dp(6));
        LinearLayout loopCol = new LinearLayout(this);
        loopCol.setOrientation(LinearLayout.VERTICAL);
        TextView loopTitle = new TextView(this);
        loopTitle.setText("走完路线后自动重走");
        loopTitle.setTextSize(14.5f);
        loopTitle.setTextColor(theme.text);
        loopCol.addView(loopTitle);
        TextView loopSub = new TextView(this);
        loopSub.setText("循环 · 仅「沿路线」模式生效");
        loopSub.setTextSize(12f);
        loopSub.setTextColor(theme.text2);
        LinearLayout.LayoutParams loopSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loopSubLp.topMargin = dp(2);
        loopCol.addView(loopSub, loopSubLp);
        loopRow.addView(loopCol, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Switch loopSwitch = new Switch(this);
        loopSwitch.setShowText(false);
        loopSwitch.setChecked(Repo.loop(this));
        loopSwitch.setThumbTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{theme.onPrimary, theme.text3}));
        loopSwitch.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{theme.primary, theme.stroke}));
        loopSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton v, boolean checked) {
                Repo.setLoop(SettingsActivity.this, checked);
            }
        });
        loopRow.addView(loopSwitch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        loopRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loopSwitch.setChecked(!loopSwitch.isChecked());
            }
        });
        box.addView(loopRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ④ 省电白名单
        addDivider(box, 10, 2);
        box.addView(linkRow("省电白名单",
                "锁屏后保持定位：到系统里把本应用设为「无限制」更稳",
                "›", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openBatteryWhitelist();
                    }
                }));

        // ⑤ 模拟位置权限（去开发者选项）
        addDivider(box, 4, 2);
        box.addView(linkRow("模拟位置权限",
                "去开发者选项 →「选择模拟位置信息应用」选中本应用",
                "›", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            startActivity(new Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                        } catch (Throwable t) {
                            Toast.makeText(SettingsActivity.this, "无法打开", Toast.LENGTH_SHORT).show();
                        }
                    }
                }));

        // ⑥ 定位自检（检查 + 结果）
        addDivider(box, 4, 2);
        LinearLayout checkRow = new LinearLayout(this);
        checkRow.setOrientation(LinearLayout.HORIZONTAL);
        checkRow.setGravity(Gravity.CENTER_VERTICAL);
        checkRow.setMinimumHeight(dp(Ui.TOUCH_DP));
        checkRow.setPadding(dp(2), dp(8), dp(2), dp(8));
        LinearLayout checkCol = new LinearLayout(this);
        checkCol.setOrientation(LinearLayout.VERTICAL);
        TextView checkTitle = new TextView(this);
        checkTitle.setText("定位自检");
        checkTitle.setTextSize(14.5f);
        checkTitle.setTextColor(theme.text);
        checkCol.addView(checkTitle);
        TextView checkSub = new TextView(this);
        checkSub.setText("检查权限是否齐全、定位能否正常写入");
        checkSub.setTextSize(12f);
        checkSub.setTextColor(theme.text2);
        LinearLayout.LayoutParams checkSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checkSubLp.topMargin = dp(2);
        checkCol.addView(checkSub, checkSubLp);
        checkRow.addView(checkCol, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView checkBtn = new TextView(this);
        checkBtn.setText("检查");
        checkBtn.setTextSize(13.5f);
        checkBtn.setTypeface(Typeface.DEFAULT_BOLD);
        checkBtn.setTextColor(theme.primary);
        checkBtn.setGravity(Gravity.CENTER);
        checkBtn.setMinHeight(dp(40));
        checkBtn.setMinWidth(dp(60));
        checkBtn.setPadding(dp(16), dp(8), dp(16), dp(8));
        checkBtn.setBackground(Ui.round(theme.primaryContainer, dp(12), dp(1), theme.primaryBorder));
        LinearLayout.LayoutParams checkBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checkBtnLp.leftMargin = dp(8);
        checkRow.addView(checkBtn, checkBtnLp);
        View.OnClickListener run = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runCheck();
            }
        };
        checkBtn.setOnClickListener(run);
        checkRow.setOnClickListener(run);
        Ui.addPressScale(checkBtn);
        box.addView(checkRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        checkTarget = new TextView(this);
        checkTarget.setText("点「检查」后在这里显示结果");
        checkTarget.setTextSize(11.5f);
        checkTarget.setTextColor(theme.text2);
        checkTarget.setTextIsSelectable(true);
        checkTarget.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams checkResLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checkResLp.topMargin = dp(4);
        checkResLp.bottomMargin = dp(4);
        checkTarget.setPadding(0, 0, 0, 0);
        box.addView(checkTarget, checkResLp);
    }

    /** 优先直达本应用的电池优化开关，失败则退到列表页。 */
    private void openBatteryWhitelist() {
        try {
            startActivity(new Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(
                        android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable t2) {
                Toast.makeText(this, "当前系统没有该设置入口", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void runCheck() {
        if (checkTarget == null) return;
        checkTarget.setText("检查中…");
        final double lat = Repo.lat(this);
        final double lng = Repo.lng(this);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String r = SelfCheck.run(SettingsActivity.this, lat, lng);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        checkTarget.setText(r);
                    }
                });
            }
        }).start();
    }

    /** 高级：精度只接受 1–100 米，非法输入不覆盖旧值。 */
    private void saveAcc() {
        if (etAcc == null) return;
        float v = -1f;
        try {
            v = Float.parseFloat(etAcc.getText().toString().trim());
        } catch (Exception ignored) {
        }
        if (Float.isNaN(v) || v < 1f || v > 100f) {
            etAcc.setError("请输入 1–100 之间的米数，例如 5");
            etAcc.setText(String.valueOf(Repo.acc(this)));
            return;
        }
        Repo.setAcc(this, v);
    }

    private void saveTarget() {
        if (etTarget == null) return;
        float v = -1f;
        try {
            v = Float.parseFloat(etTarget.getText().toString().trim());
        } catch (Exception ignored) {
        }
        if (Float.isNaN(v) || v < 0f || v > 500f) {
            etTarget.setError("请输入 0–500 之间的公里数，0 表示不限");
            etTarget.setText(Repo.targetKm(this) <= 0 ? "0" : String.valueOf(Repo.targetKm(this)));
            return;
        }
        Repo.setTargetKm(this, v);
    }

    // ================= 0. 高德地图 Key（2.20 新增） =================

    /**
     * 普通用户拿到通用 APK 后不必自己编译：在这里粘贴自己免费申请的高德 Key 即可。
     * 输入框旁边就是官方申请网页链接；下面给出申请时要填的包名与签名 SHA-1（可一键复制）。
     */
    private void addKeySection(LinearLayout content) {
        content.addView(section("高德地图 Key", 12));
        LinearLayout card = newCard();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        etKey = new EditText(this);
        styleInput(etKey);
        etKey.setHint("粘贴你申请到的高德 Key");
        etKey.setSingleLine(true);
        etKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        etKey.setText(AmapKey.saved(this));
        etKey.setContentDescription("高德地图 Key 输入框");
        row.addView(etKey, new LinearLayout.LayoutParams(0, dp(Ui.TOUCH_DP), 1f));

        // 输入框旁边的链接 → 高德官方「获取 Key」指引网页
        TextView link = new TextView(this);
        link.setText("获取 Key ›");
        link.setTextSize(13.5f);
        link.setTypeface(Typeface.DEFAULT_BOLD);
        link.setTextColor(theme.accent);
        link.setGravity(Gravity.CENTER);
        link.setMinHeight(dp(Ui.TOUCH_DP));
        link.setMinWidth(dp(72));
        link.setPadding(dp(8), 0, dp(2), 0);
        link.setContentDescription("获取高德 Key 网页");
        link.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openKeyGuide();
            }
        });
        Ui.addPressScale(link);
        row.addView(link, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(Ui.TOUCH_DP)));
        card.addView(row);

        TextView tip = sub("还没有 Key？点「获取 Key」去高德开放平台免费申请 Android 平台 Key，再回来粘贴保存。");
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        card.addView(tip, tlp);

        tvKeyState = new TextView(this);
        tvKeyState.setTextSize(12.5f);
        tvKeyState.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        card.addView(tvKeyState, slp);

        addDivider(card, 10, 8);
        card.addView(sub("申请 Key 时要填这两项，已按本机安装包读取（点右侧复制）："));
        addKeyCopyRow(card, "包名", AmapKey.packageName(this));
        addKeyCopyRow(card, "签名 SHA-1", AmapKey.sha1(this));

        final Press3DView save = new Press3DView(this, theme, "保存并生效", Press3DView.PRIMARY);
        save.setTextSize(15f);
        save.setContentDescription("保存 Key 并生效");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(Ui.TOUCH_DP));
        blp.topMargin = dp(12);
        card.addView(save, blp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveKeyAndApply();
            }
        });

        content.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        refreshKeyState();
    }

    /** 刷新 Key 的状态行（已填写 / 仅内置 / 尚未配置）。 */
    private void refreshKeyState() {
        if (tvKeyState == null) return;
        boolean user = AmapKey.saved(this).length() > 0;
        String builtin = AmapKey.builtin(this);
        if (user) {
            tvKeyState.setText("当前状态：已填写自己的 Key（保存在本机）。保存后应用会自动重新加载地图；若仍空白，请检查 Key 是否绑定到上面的包名与签名 SHA-1。");
            tvKeyState.setTextColor(theme.text2);
        } else if (builtin.length() > 0) {
            tvKeyState.setText("当前状态：正在使用安装包内置的 Key；也可以在上面填写自己的 Key 覆盖它。");
            tvKeyState.setTextColor(theme.text2);
        } else {
            tvKeyState.setText("当前状态：尚未配置 —— 还没有可用的高德 Key，地图与地图选点暂时无法加载。");
            tvKeyState.setTextColor(theme.warn);
        }
    }

    /** 一行：左侧「标签 + 值」，右侧「复制」。 */
    private void addKeyCopyRow(LinearLayout card, final String label, final String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(7), dp(2), dp(7));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(12f);
        l.setTextColor(theme.text2);
        col.addView(l);
        TextView v = new TextView(this);
        v.setText(value == null || value.length() == 0 ? "（读取失败）" : value);
        v.setTextSize(13f);
        v.setTypeface(Typeface.MONOSPACE);
        v.setTextColor(theme.text);
        v.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(3);
        col.addView(v, vlp);
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView copy = new TextView(this);
        copy.setText("复制");
        copy.setTextSize(13f);
        copy.setTypeface(Typeface.DEFAULT_BOLD);
        copy.setTextColor(theme.accent);
        copy.setGravity(Gravity.CENTER);
        copy.setMinHeight(dp(44));
        copy.setMinWidth(dp(52));
        copy.setPadding(dp(10), 0, dp(4), 0);
        copy.setContentDescription("复制" + label);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyKeyText(label, value);
            }
        });
        Ui.addPressScale(copy);
        row.addView(copy, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(row);
    }

    /** 复制文本到剪贴板（Android 13+ 系统会自己弹出「已复制」小浮层，这里再给一个 Toast 兜底）。 */
    private void copyKeyText(String label, String value) {
        if (value == null || value.length() == 0) {
            Toast.makeText(this, "没有可复制的" + label, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) throw new IllegalStateException("no clipboard");
            cm.setPrimaryClip(ClipData.newPlainText(label, value));
            Toast.makeText(this, "已复制 " + label, Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "复制失败，请手动记下" + label, Toast.LENGTH_SHORT).show();
        }
    }

    /** 打开高德官方「获取 Key」网页（输入框旁边的链接）；没有浏览器时把网址复制到剪贴板。 */
    private void openKeyGuide() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(AmapKey.GUIDE_URL));
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(i);
        } catch (Throwable t) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("高德 Key 申请", AmapKey.GUIDE_URL));
            } catch (Throwable ignored) {
            }
            Toast.makeText(this, "没有可用浏览器，申请网址已复制：" + AmapKey.GUIDE_URL, Toast.LENGTH_LONG).show();
        }
    }

    /** 「保存并生效」：校验 → 写入本机 → 让 SDK 以新 Key 从零初始化（应用自动重载）。 */
    private void saveKeyAndApply() {
        if (etKey == null) return;
        String raw = etKey.getText() == null ? "" : etKey.getText().toString();
        String k = raw.replaceAll("\\s+", "");
        if (k.length() == 0) {
            etKey.setError("请先粘贴高德 Key（可点右侧「获取 Key」免费申请）");
            etKey.requestFocus();
            return;
        }
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(etKey.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        AmapKey.save(this, k);
        etKey.setText(k);
        // 极端情况下（比如系统限制后台启动 Activity 失败）也能在当前进程先换上新 Key
        AmapKey.apply(this);
        refreshKeyState();
        Toast.makeText(this, "Key 已保存，正在重新加载地图…", Toast.LENGTH_SHORT).show();
        restartToApplyKey();
    }

    /**
     * 2.20 热生效：高德 SDK 的 Key 只能在业务初始化前设置，已初始化的进程不会换 Key。
     * 所以保存后把主界面重新拉起到栈顶（清掉设置页等），稍后半秒结束当前进程；
     * 系统随即用新进程重建主界面，onCreate 里 AmapKey.apply() 用新 Key 初始化地图与定位。
     * 用户看到的就是：点「保存并生效」→ 转场回主界面（启动动画）→ 地图已加载，无需重装/手动重启。
     */
    private void restartToApplyKey() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
        } catch (Throwable t) {
            finish();
            return;
        }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    android.os.Process.killProcess(android.os.Process.myPid());
                } catch (Throwable ignored) {
                }
            }
        }, 500);
    }

    // ---- 小工具 ----

    private int countPoints(String path) {
        String p = Store.normalizePath(path);
        if (p.length() == 0) return 0;
        return p.split(";").length;
    }

    private String fmtLen(double meters) {
        return meters >= 1000 ? Geo.fmt(meters / 1000.0, 2) + " 公里"
                : Geo.fmt(meters, 0) + " 米";
    }

    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(Ui.card(theme.cardTop, theme.cardBottom, dp(18), dp(1), theme.stroke));
        return card;
    }

    private TextView section(String s, int topDp) {
        // 2.18：组标题 12.5sp 加粗次级色 + 字距，和 15sp 的行标题拉开层级
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.06f);
        t.setTextColor(theme.text2);
        t.setPadding(dp(2), dp(topDp), dp(2), dp(6));
        return t;
    }

    private TextView sub(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12f);
        t.setTextColor(theme.text2);
        t.setLineSpacing(0f, 1.15f);
        return t;
    }

    private void addDivider(LinearLayout box, int topDp, int bottomDp) {
        View d = new View(this);
        d.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(topDp);
        lp.bottomMargin = dp(bottomDp);
        box.addView(d, lp);
    }

    /** 一行「标签 + 输入框 + 单位」：用于定位精度 / 目标里程。 */
    private LinearLayout fieldRow(String label, EditText et, String unit) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(Ui.TOUCH_DP));
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(14.5f);
        l.setTextColor(theme.text);
        row.addView(l, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(et, new LinearLayout.LayoutParams(dp(92), dp(Ui.TOUCH_DP)));
        TextView u = new TextView(this);
        u.setText(unit);
        u.setTextSize(12.5f);
        u.setTextColor(theme.text2);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.leftMargin = dp(8);
        row.addView(u, ulp);
        return row;
    }

    /** 可点的设置行：标题 + 副标题 + 右侧箭头（省电白名单 / 模拟位置权限）。 */
    private LinearLayout linkRow(String title, String subtitle, String chevron,
                                 View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(Ui.TOUCH_DP));
        row.setPadding(dp(2), dp(8), dp(2), dp(8));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14.5f);
        t.setTextColor(theme.text);
        col.addView(t);
        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextSize(12f);
        s.setTextColor(theme.text2);
        s.setLineSpacing(0f, 1.12f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        col.addView(s, slp);
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView ch = new TextView(this);
        ch.setText(chevron);
        ch.setTextSize(17f);
        ch.setTextColor(theme.text3);
        ch.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(28),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(4);
        row.addView(ch, clp);
        row.setOnClickListener(click);
        Ui.addPressScale(row);
        return row;
    }

    /** 2.18：弹窗内的输入框包一层内边距，避免默认下划线材质和贴弹窗边缘。 */
    private View dialogInputWrap(EditText e) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(12), dp(24), dp(2));
        box.addView(e, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(Ui.TOUCH_DP)));
        return box;
    }

    /** 2.18：输入框统一为圆角深色输入面（与主界面搜索胶囊、速度输入框同一套材质）。 */
    private void styleInput(EditText e) {
        e.setTextSize(15);
        e.setTextColor(theme.text);
        e.setHintTextColor(theme.text3);
        e.setBackground(Ui.round(theme.inputBg, dp(12), dp(1), theme.stroke));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.setMinHeight(dp(Ui.TOUCH_DP));
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
