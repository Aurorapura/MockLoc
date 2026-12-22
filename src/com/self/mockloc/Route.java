package com.self.mockloc;

import java.util.ArrayList;
import java.util.List;

/** 多点路线：解析文本坐标，统一转成 GCJ-02，供服务沿折线推进。 */
public final class Route {

    private Route() {}

    /** 解析结果。pts 已转为 GCJ-02。 */
    public static final class Parsed {
        public final double[][] pts;
        public final List<String> names;
        public final int skipped;

        Parsed(double[][] p, List<String> n, int s) {
            pts = p;
            names = n;
            skipped = s;
        }
    }

    /**
     * 每行一个点，支持 lat,lng / lat lng / lat,lng,name 三种写法；
     * 空行与 # 开头的行跳过。sys: 0=GCJ 1=WGS 2=BD09。
     */
    public static Parsed parse(String text, int sys) {
        List<double[]> pts = new ArrayList<double[]>();
        List<String> names = new ArrayList<String>();
        int skipped = 0;
        if (text != null) {
            String[] lines = text.split("\\r?\\n");
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.length() == 0 || line.startsWith("#")) continue;
                String[] parts = line.split("[,;\\s]+");
                if (parts.length < 2) {
                    skipped++;
                    continue;
                }
                try {
                    double lat = Double.parseDouble(parts[0]);
                    double lng = Double.parseDouble(parts[1]);
                    if (Math.abs(lat) > 90 || Math.abs(lng) > 180) {
                        skipped++;
                        continue;
                    }
                    double[] wgs = Geo.toWgs(lat, lng, sys);
                    double[] gcj = Geo.wgs2gcj(wgs[0], wgs[1]);
                    pts.add(gcj);
                    names.add(parts.length >= 3 ? parts[2] : "");
                } catch (NumberFormatException e) {
                    skipped++;
                }
            }
        }
        return new Parsed(pts.toArray(new double[pts.size()][]), names, skipped);
    }

    /** 折线总长（米）。 */
    public static double length(double[][] pts) {
        double sum = 0;
        for (int i = 1; i < pts.length; i++) {
            sum += Geo.distance(pts[i - 1][0], pts[i - 1][1], pts[i][0], pts[i][1]);
        }
        return sum;
    }

    /** 取第 seg 段上已走 done 米处的点，返回 {lat, lng, bearing}。 */
    public static double[] pointAt(double[][] pts, int seg, double done) {
        if (pts.length == 0) return new double[]{0, 0, 0};
        if (seg >= pts.length - 1) {
            double[] last = pts[pts.length - 1];
            return new double[]{last[0], last[1], 0};
        }
        double[] a = pts[seg];
        double[] b = pts[seg + 1];
        double brg = Geo.bearing(a[0], a[1], b[0], b[1]);
        double[] p = Geo.offset(a[0], a[1], done, brg);
        return new double[]{p[0], p[1], brg};
    }
}
