package com.self.mockloc;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 位置示意图：以当前模拟位置为中心，按真实方位和距离绘制收藏点、路线与目标点。
 * 不使用任何地图底图与网络数据。
 */
public class SketchView extends View {

    public interface Listener {
        void onPickPoint(double gcjLat, double gcjLng);

        void onPickFav(Store.Item item);
    }

    private static final float MIN_METERS = 50f;
    private static final float MAX_METERS = 200000f;
    private static final float[] GRID_CANDIDATES =
            {10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000, 50000};

    private double centerLat = 39.908700, centerLng = 116.397500;
    private List<Store.Item> favs = new ArrayList<Store.Item>();
    private double[][] route;
    private double targetLat, targetLng;
    private boolean hasTarget;
    private float viewMeters = 2000f;
    private Listener listener;

    private final List<float[]> favScreen = new ArrayList<float[]>();

    private final Paint pBg = new Paint();
    private final Paint pGrid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pDot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float downX, downY;
    private boolean moved;

    public SketchView(Context c) {
        super(c);
        pBg.setColor(0xFFF7F9FC);
        pGrid.setColor(0xFFE3E8F0);
        pGrid.setStrokeWidth(dp(1));
        pText.setColor(0xFF7A8494);
        pText.setTextSize(dp(11));
        pDot.setStyle(Paint.Style.FILL);
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(dp(2));
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(dp(2));
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setCenter(double lat, double lng) {
        centerLat = lat;
        centerLng = lng;
    }

    public void setFavs(List<Store.Item> list) {
        favs = list == null ? new ArrayList<Store.Item>() : list;
    }

    public void setRoute(double[][] pts) {
        route = pts;
    }

    public void setTarget(double lat, double lng) {
        targetLat = lat;
        targetLng = lng;
        hasTarget = true;
    }

    public void clearTarget() {
        hasTarget = false;
    }

    public void zoom(boolean in) {
        viewMeters = in ? Math.max(MIN_METERS, viewMeters / 2f)
                : Math.min(MAX_METERS, viewMeters * 2f);
        invalidate();
    }

    public void resetZoom() {
        viewMeters = 2000f;
        invalidate();
    }

    public float getViewMeters() {
        return viewMeters;
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, w, h), dp(12), dp(12), Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        cv.drawRect(0, 0, w, h, pBg);

        float ppm = w / viewMeters;
        float cx = w / 2f;
        float cy = h / 2f;

        // 网格
        float gridM = pickGrid(viewMeters);
        float stepPx = gridM * ppm;
        if (stepPx > dp(14)) {
            for (float x = cx % stepPx; x < w; x += stepPx) cv.drawLine(x, 0, x, h, pGrid);
            for (float y = cy % stepPx; y < h; y += stepPx) cv.drawLine(0, y, w, y, pGrid);
        }

        // 路线
        if (route != null && route.length >= 2) {
            Path path = new Path();
            for (int i = 0; i < route.length; i++) {
                float[] s = toScreen(route[i][0], route[i][1], cx, cy, ppm);
                if (i == 0) path.moveTo(s[0], s[1]);
                else path.lineTo(s[0], s[1]);
            }
            pLine.setColor(0xFF12A594);
            cv.drawPath(path, pLine);
            pDot.setColor(0xFF12A594);
            for (int i = 0; i < route.length; i++) {
                float[] s = toScreen(route[i][0], route[i][1], cx, cy, ppm);
                if (inside(s, w, h)) cv.drawCircle(s[0], s[1], dp(3), pDot);
            }
        }

        // 收藏点
        favScreen.clear();
        pDot.setColor(0xFFF2994A);
        for (int i = 0; i < favs.size(); i++) {
            Store.Item it = favs.get(i);
            float[] s = toScreen(it.lat, it.lng, cx, cy, ppm);
            favScreen.add(s);
            if (!inside(s, w, h)) continue;
            cv.drawCircle(s[0], s[1], dp(5), pDot);
            cv.drawText(it.name, s[0] + dp(8), s[1] + dp(4), pText);
        }

        // 目标点
        if (hasTarget) {
            float[] s = toScreen(targetLat, targetLng, cx, cy, ppm);
            if (inside(s, w, h)) {
                pDot.setColor(0xFFEB5757);
                cv.drawCircle(s[0], s[1], dp(6), pDot);
                cv.drawText("目标", s[0] + dp(9), s[1] + dp(4), pText);
            }
        }

        // 中心（当前位置）
        pStroke.setColor(0xFF2F6FED);
        cv.drawCircle(cx, cy, dp(8), pStroke);
        pDot.setColor(0xFF2F6FED);
        cv.drawCircle(cx, cy, dp(3), pDot);

        // 比例尺
        float barM = viewMeters / 5f;
        float barPx = barM * ppm;
        float bx = w - dp(16) - barPx;
        float by = h - dp(14);
        pStroke.setColor(0xFF5A6472);
        pStroke.setStrokeWidth(dp(1.5f));
        cv.drawLine(bx, by, bx + barPx, by, pStroke);
        cv.drawLine(bx, by - dp(4), bx, by + dp(4), pStroke);
        cv.drawLine(bx + barPx, by - dp(4), bx + barPx, by + dp(4), pStroke);
        cv.drawText(fmtMeters(barM), bx, by - dp(7), pText);

        // 北向
        pStroke.setColor(0xFF5A6472);
        cv.drawLine(dp(18), dp(46), dp(18), dp(24), pStroke);
        cv.drawLine(dp(18), dp(24), dp(14), dp(33), pStroke);
        cv.drawLine(dp(18), dp(24), dp(22), dp(33), pStroke);
        cv.drawText("N", dp(26), dp(30), pText);

        cv.restore();

        pStroke.setStrokeWidth(dp(2));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getX() - downX, e.getY() - downY) > dp(16)) moved = true;
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) handleTap(e.getX(), e.getY());
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void handleTap(float x, float y) {
        if (listener == null) return;
        for (int i = 0; i < favScreen.size(); i++) {
            float[] s = favScreen.get(i);
            if (Math.hypot(x - s[0], y - s[1]) < dp(24)) {
                listener.onPickFav(favs.get(i));
                return;
            }
        }
        int w = getWidth();
        int h = getHeight();
        float ppm = w / viewMeters;
        double[] g = toGeo(x, y, w / 2f, h / 2f, ppm);
        listener.onPickPoint(g[0], g[1]);
    }

    // ---- 投影 ----

    private float[] toScreen(double lat, double lng, float cx, float cy, float ppm) {
        double dx = (lng - centerLng) * 111320.0 * Math.cos(Math.toRadians(centerLat));
        double dy = (lat - centerLat) * 110540.0;
        return new float[]{(float) (cx + dx * ppm), (float) (cy - dy * ppm)};
    }

    private double[] toGeo(float x, float y, float cx, float cy, float ppm) {
        double dx = (x - cx) / ppm;
        double dy = (cy - y) / ppm;
        double lat = centerLat + dy / 110540.0;
        double lng = centerLng + dx / (111320.0 * Math.cos(Math.toRadians(centerLat)));
        return new double[]{lat, lng};
    }

    private float pickGrid(float meters) {
        for (int i = 0; i < GRID_CANDIDATES.length; i++) {
            if (GRID_CANDIDATES[i] >= meters / 12f) return GRID_CANDIDATES[i];
        }
        return GRID_CANDIDATES[GRID_CANDIDATES.length - 1];
    }

    private boolean inside(float[] s, int w, int h) {
        return s[0] > -dp(40) && s[0] < w + dp(40) && s[1] > -dp(30) && s[1] < h + dp(30);
    }

    private String fmtMeters(float m) {
        if (m >= 1000) return String.format(java.util.Locale.US, "%.1f km", m / 1000f);
        return String.format(java.util.Locale.US, "%.0f m", m);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
