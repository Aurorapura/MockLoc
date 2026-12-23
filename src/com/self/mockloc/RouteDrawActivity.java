package com.self.mockloc;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.MapView;
import com.amap.api.maps.MapsInitializer;
import com.amap.api.maps.model.BitmapDescriptor;
import com.amap.api.maps.model.BitmapDescriptorFactory;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.maps.model.Poi;
import com.amap.api.maps.model.Polyline;
import com.amap.api.maps.model.PolylineOptions;

import java.util.ArrayList;
import java.util.List;

/** 在地图上逐点画出路线，返回 "lat,lng;lat,lng;…"。 */
public class RouteDrawActivity extends Activity {

    public static final String EXTRA_PATH = "route_path";
    private static final String K_DRAFT = "draft_pts";

    private MapView mapView;
    private AMap aMap;
    private Theme theme;
    private Polyline line;
    /** 2.17：每个已画点一个带序号的圆点 Marker。之前只画折线（≥2 点才有），第一个点落下去地图上什么都看不到。 */
    private final List<Marker> dots = new ArrayList<Marker>();
    private final List<LatLng> pts = new ArrayList<LatLng>();
    private TextView tvInfo, tvTip;
    // 2.14：底部三颗按钮换成 Press3DView（撤销/清空=灰面厚底，完成=绿主按钮）
    private Press3DView btnUndo, btnClear, btnDone;
    private LinearLayout bottomCard;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        theme = Theme.get(this);
        Ui.systemBars(this, theme);
        getWindow().setBackgroundDrawable(new ColorDrawable(theme.surface));

        // 2.20：与主界面一致，在任何高德对象创建之前交付 Key（用户自填优先）
        AmapKey.apply(this);
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);

        FrameLayout root = new FrameLayout(this);

        mapView = new MapView(this);
        root.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mapView.onCreate(b);
        aMap = mapView.getMap();

        if (b != null) {
            // 2.13：旋转屏幕 / 被系统回收后恢复已画的点，不再白画
            restoreDraft(b.getString(K_DRAFT, ""));
        } else {
            String init = getIntent().getStringExtra(EXTRA_PATH);
            if (init != null && init.trim().length() > 0) restoreDraft(init);
        }

        aMap.setOnMapLoadedListener(new AMap.OnMapLoadedListener() {
            @Override
            public void onMapLoaded() {
                android.util.Log.i("mockloc", "route map loaded, pts=" + pts.size());
                if (theme.dark) {
                    aMap.setMapType(AMap.MAP_TYPE_NIGHT);
                }
                LatLng center = pts.isEmpty()
                        ? new LatLng(Repo.lat(RouteDrawActivity.this), Repo.lng(RouteDrawActivity.this))
                        : pts.get(pts.size() - 1);
                aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 15f));
                redraw();
                aMap.setOnMapClickListener(new AMap.OnMapClickListener() {
                    @Override
                    public void onMapClick(LatLng latLng) {
                        android.util.Log.i("mockloc", "route click " + latLng.latitude);
                        pts.add(latLng);
                        redraw();
                    }
                });
                // 2.17：高德把 POI 图标/名称的点击单独派发，不再走 onMapClick。不接住的话点在学校、食堂这些
                // 标注上就像「点了没反应」。这里把 POI 坐标同样当成一个路径点，保证点哪儿都落得下。
                aMap.setOnPOIClickListener(new AMap.OnPOIClickListener() {
                    @Override
                    public void onPOIClick(Poi poi) {
                        if (poi == null || poi.getCoordinate() == null) return;
                        android.util.Log.i("mockloc", "route poi click " + poi.getName());
                        pts.add(new LatLng(poi.getCoordinate().latitude, poi.getCoordinate().longitude));
                        redraw();
                    }
                });
                android.util.Log.i("mockloc", "route listener set");
            }
        });

        // 2.18：顶部浮条 —— 左侧可见「‹ 返回」胶囊（走 onBackPressed，已画点会先确认），右侧状态胶囊
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(13.5f);
        back.setTextColor(theme.primary);
        back.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(14), 0, dp(14), 0);
        back.setMinHeight(dp(44));
        back.setBackground(Ui.round(theme.glass, dp(22), dp(1), theme.glassBorder));
        back.setElevation(dp(4));
        back.setContentDescription("返回设置");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        topBar.addView(back);

        tvTip = new TextView(this);
        tvTip.setText("画路线");
        tvTip.setTextSize(13.5f);
        tvTip.setTextColor(theme.text);
        tvTip.setGravity(Gravity.CENTER_VERTICAL);
        tvTip.setPadding(dp(14), 0, dp(14), 0);
        tvTip.setMinHeight(dp(44));
        tvTip.setBackground(Ui.round(theme.glass, dp(22), dp(1), theme.glassBorder));
        tvTip.setElevation(dp(4));
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tipLp.leftMargin = dp(8);
        topBar.addView(tvTip, tipLp);

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(12);
        tlp.topMargin = dp(12);
        root.addView(topBar, tlp);

        // 底部卡片（2.14：与主页同一套浮起卡片材质——渐变面、大圆角、细描边、投影）
        LinearLayout card = new LinearLayout(this);
        bottomCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(Ui.card(theme.cardTop, theme.cardBottom, dp(24), dp(1), theme.stroke));
        card.setElevation(dp(10));

        tvInfo = new TextView(this);
        tvInfo.setTextSize(15);
        tvInfo.setTextColor(theme.text);
        tvInfo.setLineSpacing(dp(3), 1f);
        card.addView(tvInfo);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        btns.setPadding(0, dp(10), 0, 0);

        // 2.13：三个按钮统一成自定义外观 + 48dp 高，并给出明确的禁用/可用状态。
        // 2.14：换成 Press3DView——撤销/清空=灰面厚底，完成=绿主按钮；间距 8dp 避免厚底互相顶住。
        btnUndo = textButton("撤销一步", Press3DView.SECONDARY);
        btnUndo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!pts.isEmpty()) {
                    pts.remove(pts.size() - 1);
                    redraw();
                }
            }
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0,
                dp(Ui.TOUCH_DP), 1f);
        ulp.rightMargin = dp(8);
        btns.addView(btnUndo, ulp);

        btnClear = textButton("清空", Press3DView.DANGER);
        btnClear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (pts.isEmpty()) return;
                AlertDialog cd = Ui.dialog(RouteDrawActivity.this, theme)
                        .setTitle("清空已画的路线？")
                        .setMessage("会移除当前的 " + pts.size() + " 个点，清空后需要重新选点。")
                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                pts.clear();
                                redraw();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
                Ui.dangerButton(cd, theme);
            }
        });
        LinearLayout.LayoutParams clpBtn = new LinearLayout.LayoutParams(0,
                dp(Ui.TOUCH_DP), 1f);
        clpBtn.rightMargin = dp(8);
        btns.addView(btnClear, clpBtn);

        btnDone = textButton("完成", Press3DView.PRIMARY);
        btnDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (pts.size() < 2) {
                    Toast.makeText(RouteDrawActivity.this,
                            "至少需要 2 个点，再在地图上点 " + (2 - pts.size()) + " 下", Toast.LENGTH_SHORT).show();
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < pts.size(); i++) {
                    if (i > 0) sb.append(';');
                    sb.append(pts.get(i).latitude).append(',').append(pts.get(i).longitude);
                }
                Intent data = new Intent();
                data.putExtra(EXTRA_PATH, sb.toString());
                setResult(RESULT_OK, data);
                finish();
            }
        });
        btns.addView(btnDone, new LinearLayout.LayoutParams(0,
                dp(Ui.TOUCH_DP), 1.2f));

        card.addView(btns);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.BOTTOM;
        clp.leftMargin = dp(10);
        clp.rightMargin = dp(10);
        clp.bottomMargin = dp(18);
        root.addView(card, clp);

        setContentView(root);
        updateInfo();
        // 2.14：入场——提示条先落位，底部卡片稍后上浮 220ms，连贯而不拖沓
        MotionUtil.enterUp(topBar, 0, -8f, 220);
        MotionUtil.enterUp(card, 60, 28f, 320);
    }

    private Press3DView textButton(String label, int kind) {
        Press3DView t = new Press3DView(this, theme, label, kind);
        t.setTextSize(14.5f);
        return t;
    }

    private void restoreDraft(String raw) {
        if (raw == null || raw.trim().length() == 0) return;
        String[] items = raw.split(";");
        for (int i = 0; i < items.length; i++) {
            String[] f = items[i].split(",");
            if (f.length < 2) continue;
            try {
                pts.add(new LatLng(Double.parseDouble(f[0]), Double.parseDouble(f[1])));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void redraw() {
        if (aMap == null) return;
        if (line != null) {
            line.remove();
            line = null;
        }
        for (int i = 0; i < dots.size(); i++) {
            dots.get(i).remove();
        }
        dots.clear();
        // 2.17：先落点再连线 —— 每点一个带序号的小圆点，落第一个点时地图上立刻有反馈。
        for (int i = 0; i < pts.size(); i++) {
            Marker m = aMap.addMarker(new MarkerOptions()
                    .position(pts.get(i))
                    .icon(dotIcon(i + 1))
                    .anchor(0.5f, 0.5f)
                    .zIndex(10f + i));
            if (m != null) dots.add(m);
        }
        if (pts.size() >= 2) {
            line = aMap.addPolyline(new PolylineOptions()
                    .addAll(pts)
                    .width(dp(6))
                    .color(theme.primary));
        }
        updateInfo();
    }

    /** 2.17：路线点的序号圆点（主题主色实心 + 白圈 + 白色序号），浅色/深色底图都看得清。 */
    private BitmapDescriptor dotIcon(int number) {
        int size = dp(30);
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        float cx = size / 2f;
        float cy = size / 2f;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(theme.primary);
        c.drawCircle(cx, cy, size / 2f - dp(2), fill);
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(2));
        ring.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, size / 2f - dp(3), ring);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(0xFFFFFFFF);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(size * 0.46f);
        Paint.FontMetrics fm = text.getFontMetrics();
        c.drawText(String.valueOf(number), cx, cy - (fm.ascent + fm.descent) / 2f, text);
        return BitmapDescriptorFactory.fromBitmap(bm);
    }

    private void updateInfo() {
        if (tvInfo == null) return;
        double len = 0;
        for (int i = 1; i < pts.size(); i++) {
            len += Geo.distance(pts.get(i - 1).latitude, pts.get(i - 1).longitude,
                    pts.get(i).latitude, pts.get(i).longitude);
        }
        String size = pts.size() + " 个点 · 全长 "
                + (len >= 1000 ? Geo.fmt(len / 1000.0, 2) + " 公里" : Geo.fmt(len, 0) + " 米");
        // 2.13：告诉用户还差什么才能完成，而不是点了“完成”才被拒
        if (pts.isEmpty()) {
            tvInfo.setText(size + "\n在地图上点一下，落下第一个点");
        } else if (pts.size() < 2) {
            tvInfo.setText(size + "\n再点 1 个点，就能连成路线");
        } else {
            tvInfo.setText(size + "\n可以继续添加点，或点「完成」保存");
        }
        if (btnUndo != null) {
            btnUndo.setAlpha(pts.isEmpty() ? 0.4f : 1f);
            btnUndo.setEnabled(!pts.isEmpty());
        }
        if (btnClear != null) {
            btnClear.setAlpha(pts.isEmpty() ? 0.4f : 1f);
            btnClear.setEnabled(!pts.isEmpty());
        }
        if (btnDone != null) {
            btnDone.setAlpha(pts.size() < 2 ? 0.38f : 1f);
            btnDone.setEnabled(pts.size() >= 2);
        }
        if (tvTip != null) {
            tvTip.setText(pts.isEmpty() ? "画路线" : "已选 " + pts.size() + " 点");
        }
    }

    /** 已画了点时返回要确认一次，避免误触返回键丢掉整条路线。 */
    @Override
    public void onBackPressed() {
        if (pts.isEmpty()) {
            super.onBackPressed();
            return;
        }
        AlertDialog ab = Ui.dialog(this, theme)
                .setTitle("放弃这条路线？")
                .setMessage("已画的 " + pts.size() + " 个点不会保存。")
                .setPositiveButton("放弃", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        pts.clear();
                        RouteDrawActivity.super.onBackPressed();
                    }
                })
                .setNegativeButton("继续画", null)
                .show();
        Ui.dangerButton(ab, theme);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppState.mainVisible = true;
        if (mapView != null) mapView.onResume();
    }

    @Override
    protected void onPause() {
        AppState.mainVisible = false;
        super.onPause();
        if (mapView != null) mapView.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pts.size(); i++) {
            if (i > 0) sb.append(';');
            sb.append(pts.get(i).latitude).append(',').append(pts.get(i).longitude);
        }
        outState.putString(K_DRAFT, sb.toString());
    }

    @Override
    protected void onDestroy() {
        if (mapView != null) mapView.onDestroy();
        super.onDestroy();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
