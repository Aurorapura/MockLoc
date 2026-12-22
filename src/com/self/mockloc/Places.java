package com.self.mockloc;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 地址服务：走系统 Geocoder，不依赖任何地图 SDK 与 Key。
 * 输入输出坐标统一为 GCJ-02（Geocoder 内部使用 WGS-84）。
 */
public final class Places {

    private Places() {}

    public static final class Hit {
        public final String title;
        public final String detail;
        public final double lat;   // GCJ-02
        public final double lng;

        Hit(String t, String d, double a, double b) {
            title = t;
            detail = d;
            lat = a;
            lng = b;
        }
    }

    /** 按名称搜索地点，最多 6 条。失败返回空列表。 */
    public static List<Hit> search(Context ctx, String q) {
        List<Hit> out = new ArrayList<Hit>();
        if (q == null || q.trim().length() == 0) return out;
        // 2.19：搜索框里直接贴经纬度（"31.2304,121.4737" / "31.2304 121.4737"）→ 本地解析，
        // 不走系统 Geocoder（它只认地名，坐标会返回空）；按 GCJ-02 处理，与高德地图一致。
        double[] coord = Geo.parseLatLng(q);
        if (coord != null) {
            out.add(new Hit("坐标 " + Geo.fmt(coord[0], 6) + ", " + Geo.fmt(coord[1], 6),
                    "直接使用该坐标（按 GCJ-02 处理）", coord[0], coord[1]));
            return out;
        }
        try {
            Geocoder g = new Geocoder(ctx, Locale.CHINA);
            List<Address> list = g.getFromLocationName(q.trim(), 6);
            if (list == null || list.isEmpty()) {
                android.util.Log.w("mockloc", "geocoder empty for " + q + ", retrying");
                try {
                    Thread.sleep(400);
                } catch (InterruptedException ignored) {
                }
                Geocoder g2 = new Geocoder(ctx, Locale.getDefault());
                list = g2.getFromLocationName(q.trim(), 6);
            }
            if (list == null) {
                android.util.Log.w("mockloc", "geocoder returned null for " + q);
                return out;
            }
            android.util.Log.i("mockloc", "geocoder hits=" + list.size() + " for " + q);
            for (int i = 0; i < list.size(); i++) {
                Address a = list.get(i);
                if (a == null || !a.hasLatitude() || !a.hasLongitude()) continue;
                if (Math.abs(a.getLatitude()) > 90 || Math.abs(a.getLongitude()) > 180) continue;
                double[] gcj = Geo.wgs2gcj(a.getLatitude(), a.getLongitude());
                out.add(new Hit(titleOf(a), detailOf(a), gcj[0], gcj[1]));
            }
        } catch (Throwable t) {
            android.util.Log.e("mockloc", "geocoder search failed: " + q, t);
        }
        return out;
    }

    /** 坐标 → 可读地址；失败返回 null。 */
    public static String describe(Context ctx, double gcjLat, double gcjLng) {
        try {
            Geocoder g = new Geocoder(ctx, Locale.CHINA);
            double[] w = Geo.gcj2wgs(gcjLat, gcjLng);
            List<Address> list = g.getFromLocation(w[0], w[1], 1);
            if (list != null && !list.isEmpty()) {
                String d = detailOf(list.get(0));
                if (d != null && d.length() > 0) return d;
            }
        } catch (Throwable t) {
            android.util.Log.e("mockloc", "geocoder describe failed", t);
        }
        return null;
    }

    private static String titleOf(Address a) {
        String n = a.getFeatureName();
        if (n == null || n.length() == 0) n = a.getThoroughfare();
        if (n == null || n.length() == 0) n = a.getLocality();
        if (n == null || n.length() == 0) n = "未命名地点";
        return n;
    }

    private static String detailOf(Address a) {
        List<String> lines = new ArrayList<String>();
        for (int i = 0; i <= a.getMaxAddressLineIndex(); i++) {
            String s = a.getAddressLine(i);
            if (s == null) continue;
            s = s.trim();
            if (s.length() == 0) continue;
            boolean merged = false;
            for (int j = 0; j < lines.size(); j++) {
                String old = lines.get(j);
                if (old.contains(s) || s.contains(old)) {
                    if (s.length() > old.length()) lines.set(j, s);
                    merged = true;
                    break;
                }
            }
            if (!merged) lines.add(s);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(lines.get(i));
        }
        if (sb.length() == 0) {
            String admin = a.getAdminArea();
            String city = a.getLocality();
            String road = a.getThoroughfare();
            if (admin != null) sb.append(admin);
            if (city != null && !city.equals(admin)) sb.append(city);
            if (road != null) sb.append(road);
        }
        String out = sb.toString().trim();
        return out.length() > 42 ? out.substring(0, 42) + "…" : out;
    }
}
