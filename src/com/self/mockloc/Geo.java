package com.self.mockloc;

/** 坐标系换算：WGS-84（GPS 原始）与 GCJ-02（高德/腾讯地图）互转，以及几何工具。 */
public final class Geo {
    private static final double PI = 3.1415926535897932384626;
    private static final double A = 6378245.0;
    private static final double EE = 0.00669342162296594323;
    private static final double EARTH_R = 6371008.8;

    private Geo() {}

    public static boolean outOfChina(double lat, double lng) {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271;
    }

    private static double transformLat(double x, double y) {
        double r = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x));
        r += (20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0 / 3.0;
        r += (20.0 * Math.sin(y * PI) + 40.0 * Math.sin(y / 3.0 * PI)) * 2.0 / 3.0;
        r += (160.0 * Math.sin(y / 12.0 * PI) + 320 * Math.sin(y * PI / 30.0)) * 2.0 / 3.0;
        return r;
    }

    private static double transformLng(double x, double y) {
        double r = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x));
        r += (20.0 * Math.sin(6.0 * x * PI) + 20.0 * Math.sin(2.0 * x * PI)) * 2.0 / 3.0;
        r += (20.0 * Math.sin(x * PI) + 40.0 * Math.sin(x / 3.0 * PI)) * 2.0 / 3.0;
        r += (150.0 * Math.sin(x / 12.0 * PI) + 300.0 * Math.sin(x / 30.0 * PI)) * 2.0 / 3.0;
        return r;
    }

    /** 返回 {lat, lng}，输入为 GCJ-02。 */
    public static double[] wgs2gcj(double lat, double lng) {
        if (outOfChina(lat, lng)) return new double[]{lat, lng};
        double dLat = transformLat(lng - 105.0, lat - 35.0);
        double dLng = transformLng(lng - 105.0, lat - 35.0);
        double radLat = lat / 180.0 * PI;
        double magic = Math.sin(radLat);
        magic = 1 - EE * magic * magic;
        double sqrtMagic = Math.sqrt(magic);
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI);
        dLng = (dLng * 180.0) / (A / sqrtMagic * Math.cos(radLat) * PI);
        return new double[]{lat + dLat, lng + dLng};
    }

    /** 迭代反解，误差 < 1 m。返回 {lat, lng}，输入为 GCJ-02。 */
    public static double[] gcj2wgs(double lat, double lng) {
        if (outOfChina(lat, lng)) return new double[]{lat, lng};
        double wLat = lat, wLng = lng;
        for (int i = 0; i < 8; i++) {
            double[] fwd = wgs2gcj(wLat, wLng);
            double dLat = fwd[0] - lat, dLng = fwd[1] - lng;
            if (Math.abs(dLat) < 1e-9 && Math.abs(dLng) < 1e-9) break;
            wLat -= dLat;
            wLng -= dLng;
        }
        return new double[]{wLat, wLng};
    }

    /** 两点间距离（米）。 */
    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_R * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** 起点指向终点的方位角，范围 [0, 360)。 */
    public static float bearing(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2), dl = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        if (y == 0 && x == 0) return 0f;                 // 同一点
        double deg = (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0;
        float b = (float) deg;
        // 浮点舍入可能得到 360.0f，而 Location.setBearing 只接受 [0, 360)
        if (b >= 360f || b < 0f) b = 0f;
        return b;
    }

    /** BD-09（百度）→ GCJ-02。 */
    public static double[] bd09ToGcj(double lat, double lng) {
        double x = lng - 0.0065, y = lat - 0.006;
        double z = Math.sqrt(x * x + y * y) - 0.00002 * Math.sin(y * PI * 3000.0 / 180.0);
        double theta = Math.atan2(y, x) - 0.000003 * Math.cos(x * PI * 3000.0 / 180.0);
        return new double[]{z * Math.sin(theta), z * Math.cos(theta)};
    }

    /** GCJ-02 → BD-09（百度）。 */
    public static double[] gcjToBd09(double lat, double lng) {
        double z = Math.sqrt(lng * lng + lat * lat) + 0.00002 * Math.sin(lat * PI * 3000.0 / 180.0);
        double theta = Math.atan2(lat, lng) + 0.000003 * Math.cos(lng * PI * 3000.0 / 180.0);
        return new double[]{z * Math.sin(theta) + 0.006, z * Math.cos(theta) + 0.0065};
    }

    /** 任意坐标系 → WGS-84。sys: 0=GCJ, 1=WGS, 2=BD09。 */
    public static double[] toWgs(double lat, double lng, int sys) {
        if (sys == 1) return new double[]{lat, lng};
        if (sys == 2) {
            double[] g = bd09ToGcj(lat, lng);
            return gcj2wgs(g[0], g[1]);
        }
        return gcj2wgs(lat, lng);
    }

    /** WGS-84 → 任意坐标系。sys: 0=GCJ, 1=WGS, 2=BD09。 */
    public static double[] fromWgs(double lat, double lng, int sys) {
        if (sys == 1) return new double[]{lat, lng};
        double[] g = wgs2gcj(lat, lng);
        if (sys == 2) return gcjToBd09(g[0], g[1]);
        return g;
    }

    /** 沿方位角前进距离（米），返回 {lat, lng}。 */
    public static double[] offset(double lat, double lng, double meters, double bearingDeg) {
        double br = Math.toRadians(bearingDeg);
        double d = meters / EARTH_R;
        double p1 = Math.toRadians(lat), l1 = Math.toRadians(lng);
        double p2 = Math.asin(Math.sin(p1) * Math.cos(d) + Math.cos(p1) * Math.sin(d) * Math.cos(br));
        double l2 = l1 + Math.atan2(Math.sin(br) * Math.sin(d) * Math.cos(p1),
                Math.cos(d) - Math.sin(p1) * Math.sin(p2));
        return new double[]{Math.toDegrees(p2), ((Math.toDegrees(l2) + 540) % 360) - 180};
    }

    public static String fmt(double v, int digits) {
        return String.format(java.util.Locale.US, "%." + digits + "f", v);
    }

    /** 2.19：搜索框里直接输入经纬度的写法（只认「两个数、无其他文字」）。 */
    private static final java.util.regex.Pattern LATLNG = java.util.regex.Pattern.compile(
            "^\\s*(?:(?:坐标|经纬度)\\s*[:：]?\\s*)?"
            + "([+-]?\\d{1,3}(?:\\.\\d+)?)\\s*[,，;；\\s°度]\\s*"
            + "([+-]?\\d{1,3}(?:\\.\\d+)?)\\s*[°度]?\\s*$");

    /**
     * 2.19：把「坐标」输入解析为 {lat, lng}（GCJ-02，按高德/腾讯约定）；
     * 支持半角/全角逗号、顿号、空格分隔，可带 ° / 度 与「坐标:」前缀。
     * 解析失败、越界、或不是恰好两个数字时返回 null（调用方继续走正常地点搜索）。
     */
    public static double[] parseLatLng(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = LATLNG.matcher(s);
        if (!m.matches()) return null;
        try {
            double lat = Double.parseDouble(m.group(1));
            double lng = Double.parseDouble(m.group(2));
            if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;
            return new double[]{lat, lng};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
