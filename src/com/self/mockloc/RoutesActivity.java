package com.self.mockloc;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 2.19「我的路线」子页：我的路线（保存的 Plan）+ 最近使用（history，最多 5 条）。
 * 由 SettingsActivity 的「当前路线」条件行进入；点整卡 / 点历史行 = 设为当前路线（沿路线）。
 * 画路线仍走 RouteDrawActivity（REQ_ROUTE=301 / EXTRA_PATH="route_path"），
 * 回来后在 onActivityResult 里弹「保存并使用 / 仅本次使用 / 取消」。
 */
public class RoutesActivity extends Activity {

    private static final int REQ_ROUTE = 301;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Theme theme;

    private LinearLayout emptyBox;
    private LinearLayout plansHead;
    private LinearLayout plansBox;
    private LinearLayout historyHead;
    private LinearLayout historyBox;
    private LinearLayout bottomBar;
    private TextView tvPlanCount;
    private TextView tvTemp;
    private TextView tvClear;
    private TextView tvHistoryFoot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = Theme.get(this);
        Ui.systemBars(this, theme);
        getWindow().setBackgroundDrawable(new ColorDrawable(theme.surface));

        // 自愈：旧版在「最近使用」里选到已保存路线的 path 时把 activeName 写成了「最近路线」。
        healActiveName(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.surface);

        // ── 顶栏：‹ 返回 +「我的路线」 ──
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(6), dp(6), dp(16), dp(6));
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(28f);
        back.setTextColor(theme.text);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("返回设置");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        Ui.addPressScale(back);
        top.addView(back, new LinearLayout.LayoutParams(dp(Ui.TOUCH_DP), dp(Ui.TOUCH_DP)));
        TextView title = new TextView(this);
        title.setText("我的路线");
        title.setTextSize(19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(theme.text);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        tlp.leftMargin = dp(2);
        top.addView(title, tlp);
        root.addView(top, new LinearLayout.LayoutParams(MATCH, WRAP));

        // ── 可滚动内容 ──
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), 0, dp(16), dp(24));
        sv.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));

        emptyBox = buildEmptyState();
        content.addView(emptyBox, new LinearLayout.LayoutParams(MATCH, WRAP));

        // 我的路线组头：标题 + 条数
        plansHead = new LinearLayout(this);
        plansHead.setOrientation(LinearLayout.HORIZONTAL);
        plansHead.setGravity(Gravity.CENTER_VERTICAL);
        plansHead.setPadding(dp(2), dp(12), dp(2), dp(8));
        plansHead.addView(sectionLabel("我的路线"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        tvPlanCount = new TextView(this);
        tvPlanCount.setTextSize(12f);
        tvPlanCount.setTextColor(theme.text2);
        plansHead.addView(tvPlanCount, new LinearLayout.LayoutParams(WRAP, WRAP));
        content.addView(plansHead, new LinearLayout.LayoutParams(MATCH, WRAP));

        tvTemp = new TextView(this);
        tvTemp.setTextSize(12.5f);
        tvTemp.setTextColor(theme.text2);
        tvTemp.setPadding(dp(2), 0, dp(2), dp(6));
        tvTemp.setLineSpacing(0f, 1.1f);
        content.addView(tvTemp, new LinearLayout.LayoutParams(MATCH, WRAP));

        plansBox = new LinearLayout(this);
        plansBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(plansBox, new LinearLayout.LayoutParams(MATCH, WRAP));

        // 最近使用组头：标题 +「清空」
        historyHead = new LinearLayout(this);
        historyHead.setOrientation(LinearLayout.HORIZONTAL);
        historyHead.setGravity(Gravity.CENTER_VERTICAL);
        historyHead.setPadding(dp(2), dp(10), dp(0), dp(0));
        historyHead.addView(sectionLabel("最近使用"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        tvClear = new TextView(this);
        tvClear.setText("清空");
        tvClear.setTextSize(13f);
        tvClear.setTextColor(theme.text2);
        tvClear.setGravity(Gravity.CENTER);
        tvClear.setMinWidth(dp(Ui.TOUCH_DP));
        tvClear.setMinHeight(dp(Ui.TOUCH_DP));
        tvClear.setPadding(dp(10), dp(10), dp(10), dp(10));
        tvClear.setContentDescription("清空最近使用记录");
        tvClear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClearHistory();
            }
        });
        Ui.addPressScale(tvClear);
        historyHead.addView(tvClear, new LinearLayout.LayoutParams(WRAP, WRAP));
        content.addView(historyHead, new LinearLayout.LayoutParams(MATCH, WRAP));

        historyBox = new LinearLayout(this);
        historyBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(historyBox, new LinearLayout.LayoutParams(MATCH, WRAP));

        tvHistoryFoot = new TextView(this);
        tvHistoryFoot.setText("只保留最近 5 条，点一下即可使用");
        tvHistoryFoot.setTextSize(11.5f);
        tvHistoryFoot.setTextColor(theme.text3);
        tvHistoryFoot.setPadding(dp(2), dp(10), dp(2), 0);
        content.addView(tvHistoryFoot, new LinearLayout.LayoutParams(MATCH, WRAP));

        root.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        // ── 吸底主按钮 ──
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.VERTICAL);
        bottomBar.setPadding(dp(16), dp(6), dp(16), dp(12));
        bottomBar.setBackgroundColor(theme.surface);
        bottomBar.addView(buildDrawButton("＋ 在地图上画一条新路线", 14.5f),
                new LinearLayout.LayoutParams(MATCH, dp(48)));
        root.addView(bottomBar, new LinearLayout.LayoutParams(MATCH, WRAP));

        setContentView(root);
        renderAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppState.mainVisible = true;
        renderAll();
    }

    @Override
    protected void onPause() {
        AppState.mainVisible = false;
        super.onPause();
        // Repo / RouteStore 都是即时落盘；返回 Settings / Main 后由它们的 onResume 回读。
    }

    // ───────────────────────── 数据辅助（static，供 SettingsActivity 复用） ─────────────────────────

    /** 在已保存的「我的路线」里按 path 找 Plan；找不到返回 null。 */
    static RouteStore.Plan findSaved(Context c, String path) {
        if (path == null || path.length() == 0) return null;
        List<RouteStore.Plan> plans = RouteStore.plans(c);
        for (int i = 0; i < plans.size(); i++) {
            RouteStore.Plan p = plans.get(i);
            if (p.path.equals(path)) return p;
        }
        return null;
    }

    /**
     * 2.19 修复：若当前 activePath 命中了某条已保存路线，但 activeName 仍是旧版「最近使用」
     * 留下的泛化名（「最近路线」/「最近使用」/空），就改回该 Plan 的 name。
     * 有意保留的语义不动：临时路线（「仅本次使用」→「临时路线」）以及用户自己起的路线名。
     */
    static void healActiveName(Context c) {
        String path = Repo.activePath(c);
        if (path.length() == 0) return;
        String name = Repo.activeName(c);
        boolean generic = name.length() == 0 || "最近路线".equals(name)
                || "最近使用".equals(name) || "未命名".equals(name);
        if (!generic) return;
        RouteStore.Plan p = findSaved(c, path);
        if (p != null && !p.name.equals(name)) {
            Repo.setActivePath(c, path, p.name);
        }
    }

    /** 「仅本次使用」选出来的临时路线：即使 path 恰好和某条已保存路线相同，也仍是临时语义。 */
    private boolean isTempActive() {
        return Repo.activePath(this).length() > 0
                && "临时路线".equals(Repo.activeName(this));
    }

    /** 某条已保存路线是否是当前使用中的那一条（临时路线不算，避免和「当前使用：临时路线」重复）。 */
    private boolean isActiveSaved(RouteStore.Plan p) {
        return p.path.equals(Repo.activePath(this)) && !isTempActive();
    }

    // ───────────────────────── 渲染 ─────────────────────────

    private void renderAll() {
        healActiveName(this);
        List<RouteStore.Plan> plans = RouteStore.plans(this);
        List<RouteStore.Plan> hist = RouteStore.history(this);
        boolean hasTemp = hasUnsavedActive();
        boolean empty = plans.isEmpty() && hist.isEmpty() && !hasTemp;

        emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
        plansHead.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvTemp.setVisibility((!empty && hasTemp) ? View.VISIBLE : View.GONE);
        plansBox.setVisibility(empty ? View.GONE : View.VISIBLE);
        historyHead.setVisibility(empty ? View.GONE : View.VISIBLE);
        historyBox.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvHistoryFoot.setVisibility((!empty && !hist.isEmpty()) ? View.VISIBLE : View.GONE);
        bottomBar.setVisibility(empty ? View.GONE : View.VISIBLE);

        if (hasTemp) {
            String nm = Repo.activeName(this);
            tvTemp.setText("当前使用：" + (nm.length() == 0 ? "未命名" : nm) + "（未保存）");
        }

        tvPlanCount.setText("共 " + plans.size() + " 条");
        tvClear.setVisibility(hist.isEmpty() ? View.GONE : View.VISIBLE);

        plansBox.removeAllViews();
        historyBox.removeAllViews();
        if (empty) return;

        if (plans.isEmpty()) {
            plansBox.addView(placeholder("还没有保存的路线，点下方按钮在地图上画一条。"));
        } else {
            for (int i = 0; i < plans.size(); i++) {
                plansBox.addView(planCard(plans.get(i)));
            }
        }
        if (hist.isEmpty()) {
            historyBox.addView(placeholder("开始后，用过的路线会自动记在这里。"));
        } else {
            for (int i = 0; i < hist.size(); i++) {
                historyBox.addView(historyRow(hist.get(i)));
            }
        }
    }

    private boolean hasUnsavedActive() {
        String path = Repo.activePath(this);
        if (path.length() == 0) return false;
        return isTempActive() || findSaved(this, path) == null;
    }

    private LinearLayout buildEmptyState() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(8), dp(46), dp(8), dp(16));

        GlyphView icon = new GlyphView(this, theme, GlyphView.ROUTE);
        box.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));

        TextView h = new TextView(this);
        h.setText("还没有保存的路线");
        h.setTextSize(17f);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setTextColor(theme.text);
        h.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        hlp.topMargin = dp(14);
        box.addView(h, hlp);

        TextView sub = new TextView(this);
        sub.setText("在地图上点几下，就能画出第一条路线。");
        sub.setTextSize(12.5f);
        sub.setTextColor(theme.text2);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.topMargin = dp(6);
        box.addView(sub, slp);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MATCH, dp(48));
        clp.topMargin = dp(20);
        box.addView(buildDrawButton("＋ 画第一条路线", 14.5f), clp);

        TextView hint = new TextView(this);
        hint.setText("最近使用：开始模拟后，用过的路线会自动记在这里。");
        hint.setTextSize(12.5f);
        hint.setTextColor(theme.text2);
        hint.setGravity(Gravity.CENTER);
        hint.setSingleLine(true);
        hint.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hlp2 = new LinearLayout.LayoutParams(MATCH, WRAP);
        hlp2.topMargin = dp(18);
        box.addView(hint, hlp2);
        return box;
    }

    private Press3DView buildDrawButton(String label, float sizeSp) {
        Press3DView b = new Press3DView(this, theme, label, Press3DView.PRIMARY);
        b.setTextSize(sizeSp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDraw();
            }
        });
        return b;
    }

    private TextView sectionLabel(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(theme.text2);
        t.setLetterSpacing(0.06f);
        t.setSingleLine(true);
        return t;
    }

    private TextView placeholder(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12.5f);
        t.setTextColor(theme.text2);
        t.setLineSpacing(0f, 1.15f);
        t.setPadding(dp(2), dp(6), dp(2), dp(6));
        return t;
    }

    /** 已保存路线卡：整卡点击=设为当前路线；右缘 ⋯ 48dp 热区→底部操作单。 */
    private View planCard(final RouteStore.Plan p) {
        final boolean active = isActiveSaved(p);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(72));
        card.setPadding(dp(12), dp(12), dp(4), dp(12));
        if (active) {
            card.setBackground(Ui.round(Ui.mix(theme.card, theme.primary, 0.06f), dp(16), dp(1.5f), theme.primary));
        } else {
            card.setBackground(Ui.card(theme.cardTop, theme.cardBottom, dp(16), dp(1), theme.stroke));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);

        GlyphView icon = new GlyphView(this, theme, GlyphView.ROUTE);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(40), dp(40));
        ilp.rightMargin = dp(12);
        card.addView(icon, ilp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        card.addView(mid, new LinearLayout.LayoutParams(0, WRAP, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextSize(15.5f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(theme.text);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        titleRow.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1f));
        if (active) {
            TextView badge = new TextView(this);
            badge.setText("使用中");
            badge.setTextSize(11f);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setTextColor(theme.primary);
            badge.setBackground(Ui.round(theme.primaryContainer, dp(20), dp(1), theme.primaryBorder));
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            badge.setSingleLine(true);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(WRAP, WRAP);
            blp.leftMargin = dp(8);
            titleRow.addView(badge, blp);
        }
        mid.addView(titleRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView meta = new TextView(this);
        meta.setText(countPoints(p.path) + " 个点 · " + fmtLen(p.length));
        meta.setTextSize(12.5f);
        meta.setTextColor(theme.text2);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        mlp.topMargin = dp(3);
        mid.addView(meta, mlp);

        TextView more = new TextView(this);
        more.setText("⋯");
        more.setTextSize(21f);
        more.setTextColor(theme.text2);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("「" + p.name + "」的更多操作");
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPlanMenu(p);
            }
        });
        Ui.addPressScale(more);
        card.addView(more, new LinearLayout.LayoutParams(dp(Ui.TOUCH_DP), dp(Ui.TOUCH_DP)));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectPlan(p);
            }
        });
        Ui.addPressScale(card);
        return card;
    }

    /** 最近使用行：点一下设为当前路线（沿路线）；标题名只读，重命名去「我的路线」。 */
    private View historyRow(final RouteStore.Plan h) {
        RouteStore.Plan saved = findSaved(this, h.path);
        String title = saved != null ? saved.name : "最近路线";
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(12), dp(8), dp(12), dp(8));
        row.setBackground(Ui.round(theme.card, dp(14), dp(1), theme.stroke));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        GlyphView clock = new GlyphView(this, theme, GlyphView.CLOCK);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(32), dp(32));
        clp.rightMargin = dp(10);
        row.addView(clock, clp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        row.addView(mid, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView name = new TextView(this);
        name.setText(title);
        name.setTextSize(14.5f);
        name.setTextColor(theme.text);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name, new LinearLayout.LayoutParams(MATCH, WRAP));
        // 副标题固定「最近使用」（study-2 §3.3）；是否命中已保存路线只体现在标题名上。
        TextView sub = new TextView(this);
        sub.setText("最近使用");
        sub.setTextSize(11.5f);
        sub.setTextColor(theme.text2);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.topMargin = dp(1);
        mid.addView(sub, slp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        rlp.leftMargin = dp(8);
        row.addView(right, rlp);
        TextView meta = new TextView(this);
        meta.setText(countPoints(h.path) + " 个点 · " + fmtLen(h.length));
        meta.setTextSize(11.5f);
        meta.setTextColor(theme.text2);
        meta.setGravity(Gravity.END);
        right.addView(meta, new LinearLayout.LayoutParams(WRAP, WRAP));
        TextView use = new TextView(this);
        use.setText("使用 ›");
        use.setTextSize(12.5f);
        use.setTextColor(theme.primary);
        use.setGravity(Gravity.END);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(WRAP, WRAP);
        ulp.topMargin = dp(3);
        right.addView(use, ulp);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectHistory(h);
            }
        });
        Ui.addPressScale(row);
        return row;
    }

    // ───────────────────────── 选择 / 重命名 / 删除 / 清空 ─────────────────────────

    /** 整卡点击：设为当前路线（沿路线），名字用 Plan 自己的名字。 */
    private void selectPlan(final RouteStore.Plan p) {
        boolean already = p.path.equals(Repo.activePath(this))
                && p.name.equals(Repo.activeName(this))
                && Repo.mode(this) == Repo.MODE_ROUTE;
        if (!already) {
            Repo.setActivePath(this, p.path, p.name);
            Repo.setMode(this, Repo.MODE_ROUTE);
        }
        renderAll();
        Toast.makeText(this, already ? "已是当前路线" : "已设为当前路线", Toast.LENGTH_SHORT).show();
    }

    /**
     * 点最近使用行：2.19 修复——path 命中已保存 Plan 时用 Plan.name（不再强制写成「最近路线」）；
     * 对不上已保存路线时（例如临时画过、没保存的）才叫「最近路线」。
     */
    private void selectHistory(final RouteStore.Plan h) {
        RouteStore.Plan saved = findSaved(this, h.path);
        String name = saved != null ? saved.name : "最近路线";
        boolean already = h.path.equals(Repo.activePath(this))
                && name.equals(Repo.activeName(this))
                && Repo.mode(this) == Repo.MODE_ROUTE;
        if (!already) {
            Repo.setActivePath(this, h.path, name);
            Repo.setMode(this, Repo.MODE_ROUTE);
        }
        renderAll();
        Toast.makeText(this, already ? "已是当前路线" : "已设为当前路线", Toast.LENGTH_SHORT).show();
    }

    /** 右缘 ⋯ → 底部操作单：重命名 / 删除路线（红） / 取消。 */
    private void showPlanMenu(final RouteStore.Plan p) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(dp(10), 0, dp(10), dp(10));

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Ui.card(theme.elevated, theme.card, dp(20), dp(1), theme.stroke));
        sheet.setPadding(dp(8), dp(10), dp(8), dp(8));

        TextView head = new TextView(this);
        head.setText("路线「" + p.name + "」");
        head.setTextSize(12.5f);
        head.setTextColor(theme.text2);
        head.setGravity(Gravity.CENTER);
        head.setPadding(dp(8), dp(6), dp(8), dp(8));
        head.setMaxLines(1);
        head.setEllipsize(TextUtils.TruncateAt.END);
        sheet.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView rename = sheetButton("重命名", theme.text);
        rename.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                renamePlanDialog(p);
            }
        });
        sheet.addView(rename, new LinearLayout.LayoutParams(MATCH, WRAP));
        addSheetDivider(sheet);

        TextView delete = sheetButton("删除路线", theme.danger);
        delete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                confirmDeletePlan(p);
            }
        });
        sheet.addView(delete, new LinearLayout.LayoutParams(MATCH, WRAP));
        addSheetDivider(sheet);

        TextView cancel = sheetButton("取消", theme.text2);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        sheet.addView(cancel, new LinearLayout.LayoutParams(MATCH, WRAP));

        outer.addView(sheet, new FrameLayout.LayoutParams(MATCH, WRAP));
        dlg.setContentView(outer);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.dimAmount = 0.55f;
            w.setAttributes(wlp);
        }
        dlg.show();
    }

    private TextView sheetButton(String label, int color) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15.5f);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(52));
        t.setPadding(dp(12), dp(15), dp(12), dp(15));
        Ui.addPressScale(t);
        return t;
    }

    private void addSheetDivider(LinearLayout sheet) {
        View v = new View(this);
        v.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(1));
        lp.leftMargin = dp(10);
        lp.rightMargin = dp(10);
        sheet.addView(v, lp);
    }

    private void renamePlanDialog(final RouteStore.Plan p) {
        final EditText input = new EditText(this);
        Ui.styleInput(input, theme);
        input.setText(p.name);
        input.setHint("路线名称，例如：上班路线");
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        final AlertDialog dlg = Ui.dialog(this, theme)
                .setTitle("重命名路线")
                .setView(dialogInputWrap(input))
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .create();
        dlg.show();
        Ui.styleDialog(dlg, theme);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.length() == 0) {
                    input.setError("名称不能为空");
                    return;
                }
                if (s.length() > 30) {
                    input.setError("名称最多 30 个字");
                    return;
                }
                RouteStore.renamePlan(RoutesActivity.this, p.id, s);
                if (p.path.equals(Repo.activePath(RoutesActivity.this)) && !isTempActive()) {
                    // 使用中的路线改了名，activeName 立刻跟上（临时路线不受影响）
                    Repo.setActivePath(RoutesActivity.this, p.path, s);
                }
                dlg.dismiss();
                renderAll();
                Toast.makeText(RoutesActivity.this, "已重命名为「" + s + "」", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmDeletePlan(final RouteStore.Plan p) {
        final boolean isActive = isActiveSaved(p);
        AlertDialog dd = Ui.dialog(this, theme)
                .setTitle("删除路线「" + p.name + "」？")
                .setMessage((isActive ? "这是当前正在使用的路线，删除后会切回「定点」模式。\n\n" : "")
                        + "删除后无法恢复，需要重新在地图上画。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        RouteStore.deletePlan(RoutesActivity.this, p.id);
                        if (isActive) {
                            Repo.clearActivePath(RoutesActivity.this);
                        }
                        renderAll();
                        Toast.makeText(RoutesActivity.this, "已删除路线「" + p.name + "」", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
        Ui.dangerButton(dd, theme);
    }

    private void confirmClearHistory() {
        if (RouteStore.history(this).isEmpty()) {
            Toast.makeText(this, "还没有最近使用的记录", Toast.LENGTH_SHORT).show();
            return;
        }
        Ui.dialog(this, theme)
                .setTitle("清空最近使用记录？")
                .setMessage("只清空历史记录，不会删除「我的路线」里保存的路线。")
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        RouteStore.clearHistory(RoutesActivity.this);
                        renderAll();
                        Toast.makeText(RoutesActivity.this, "已清空最近使用记录", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ───────────────────────── 画路线 → 保存 / 仅本次使用 / 取消 ─────────────────────────

    private void openDraw() {
        Intent i = new Intent(this, RouteDrawActivity.class);
        i.putExtra(RouteDrawActivity.EXTRA_PATH, "");
        startActivityForResult(i, REQ_ROUTE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_ROUTE || resultCode != RESULT_OK || data == null) return;
        final String raw = data.getStringExtra(RouteDrawActivity.EXTRA_PATH);
        if (raw == null) return;
        final String path = Store.normalizePath(raw);
        if (path.length() == 0) return;

        final EditText input = new EditText(this);
        Ui.styleInput(input, theme);
        input.setHint("例如：上班路线");
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setText(nextRouteName());

        final AlertDialog dlg = Ui.dialog(this, theme)
                .setTitle("保存这条路线")
                .setMessage(countPoints(path) + " 个点 · " + fmtLen(RouteStore.length(path)))
                .setView(dialogInputWrap(input))
                .setPositiveButton("保存并使用", null)
                .setNegativeButton("仅本次使用", null)
                .setNeutralButton("取消", null)
                .create();
        dlg.show();
        Ui.styleDialog(dlg, theme);
        // 保存并使用：先校验名字（禁空、≤30），不合法就留在弹窗里提示
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.length() == 0) {
                    input.setError("名称不能为空");
                    return;
                }
                if (s.length() > 30) {
                    input.setError("名称最多 30 个字");
                    return;
                }
                RouteStore.Plan np = RouteStore.addPlan(RoutesActivity.this, s, path);
                dlg.dismiss();
                if (np != null) {
                    Repo.setActivePath(RoutesActivity.this, np.path, np.name);
                    Repo.setMode(RoutesActivity.this, Repo.MODE_ROUTE);
                    renderAll();
                    Toast.makeText(RoutesActivity.this, "已设为当前路线", Toast.LENGTH_SHORT).show();
                }
            }
        });
        // 仅本次使用：不保存进「我的路线」，名字固定「临时路线」，仍会进「最近使用」
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Repo.setActivePath(RoutesActivity.this, path, "临时路线");
                Repo.setMode(RoutesActivity.this, Repo.MODE_ROUTE);
                dlg.dismiss();
                renderAll();
                Toast.makeText(RoutesActivity.this, "已设为当前路线", Toast.LENGTH_SHORT).show();
            }
        });
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
    }

    // ───────────────────────── 小工具 ─────────────────────────

    /** 给 AlertDialog 里的输入框留出与正文一致的左右边距。 */
    private View dialogInputWrap(EditText input) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(22), dp(4), dp(22), 0);
        wrap.addView(input, new LinearLayout.LayoutParams(MATCH, WRAP));
        return wrap;
    }

    /** 新路线的默认名：路线 1、路线 2…（取第一个没被占用的） */
    private String nextRouteName() {
        List<RouteStore.Plan> plans = RouteStore.plans(this);
        for (int n = 1; n < 1000; n++) {
            String cand = "路线 " + n;
            boolean used = false;
            for (int i = 0; i < plans.size(); i++) {
                if (cand.equals(plans.get(i).name)) {
                    used = true;
                    break;
                }
            }
            if (!used) return cand;
        }
        return "路线";
    }

    static String fmtLen(double m) {
        if (m < 1000) {
            if (m < 10) return String.format(java.util.Locale.US, "%.2f", m / 1000.0) + " 公里";
            return String.format(java.util.Locale.US, "%.1f", m / 1000.0) + " 公里";
        }
        return String.format(java.util.Locale.US, "%.2f", m / 1000.0) + " 公里";
    }

    /** 与 MainActivity / 旧版一致的计点方式：非空端点的分号段数。 */
    static int countPoints(String path) {
        if (path == null || path.length() == 0) return 0;
        int n = 0;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == ';') n++;
        }
        if (path.charAt(path.length() - 1) != ';') n++;
        return n;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    // ───────────────────────── 自绘图标（路线折线 / 时钟），不新增 drawable 资源 ─────────────────────────

    private static class GlyphView extends View {
        static final int ROUTE = 0;
        static final int CLOCK = 1;

        private final Theme theme;
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlyphView(Context c, Theme t, int kind) {
            super(c);
            this.theme = t;
            this.kind = kind;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (kind == ROUTE) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.mix(theme.card, theme.accent, 0.14f));
                float r = w * 0.30f;
                canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, paint);
                Path path = new Path();
                path.moveTo(w * 0.25f, h * 0.68f);
                path.lineTo(w * 0.42f, h * 0.36f);
                path.lineTo(w * 0.58f, h * 0.60f);
                path.lineTo(w * 0.76f, h * 0.30f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(w * 0.055f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setColor(theme.accent);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(w * 0.25f, h * 0.68f, w * 0.075f, paint);
                canvas.drawCircle(w * 0.76f, h * 0.30f, w * 0.075f, paint);
            } else {
                float cx = w / 2f, cy = h / 2f, r = w * 0.48f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Ui.mix(theme.card, theme.accent, 0.12f));
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(w * 0.075f);
                paint.setColor(theme.accent);
                canvas.drawCircle(cx, cy, r * 0.74f, paint);
                canvas.drawLine(cx, cy, cx, cy - r * 0.46f, paint);
                canvas.drawLine(cx, cy, cx + r * 0.38f, cy + r * 0.24f, paint);
            }
        }
    }
}
