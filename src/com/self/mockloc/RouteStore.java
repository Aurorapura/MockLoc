package com.self.mockloc;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * 路线数据：自定义方案（不限数量）+ 最近使用历史（最多 5 条）。
 * 与“当前位置”完全解耦：路线只描述轨迹，不决定用户在哪。
 */
public final class RouteStore {

    private static final String PREF = "mockloc";
    private static final String K_PLANS = "route_plans";
    private static final String K_HISTORY = "route_history";
    public static final int HISTORY_LIMIT = 5;

    private RouteStore() {
    }

    public static final class Plan {
        public final String id;
        public final String name;
        public final String path;
        public final double length;   // 米

        Plan(String id, String name, String path, double length) {
            this.id = id;
            this.name = name;
            this.path = path;
            this.length = length;
        }
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static List<Plan> plans(Context c) {
        return parse(sp(c).getString(K_PLANS, ""));
    }

    /** 新建方案；path 需已规范化。返回新方案，失败返回 null。 */
    public static Plan addPlan(Context c, String name, String path) {
        String p = Store.normalizePath(path);
        if (p.length() == 0) return null;
        // 加随机后缀：同一毫秒内连续保存时避免 id 冲突
        String id = System.currentTimeMillis() + "-" + (int) (Math.random() * 10000);
        String clean = clean(name);
        if (clean.length() == 0) clean = "未命名路线";
        List<Plan> list = plans(c);
        list.add(0, new Plan(id, clean, p, length(p)));
        write(c, list);
        return list.get(0);
    }

    public static void deletePlan(Context c, String id) {
        List<Plan> list = plans(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) {
                list.remove(i);
                break;
            }
        }
        write(c, list);
    }

    public static void renamePlan(Context c, String id, String name) {
        List<Plan> list = plans(c);
        for (int i = 0; i < list.size(); i++) {
            Plan p = list.get(i);
            if (p.id.equals(id)) {
                list.set(i, new Plan(p.id, clean(name), p.path, p.length));
                break;
            }
        }
        write(c, list);
    }

    public static Plan find(Context c, String id) {
        if (id == null) return null;
        List<Plan> list = plans(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) return list.get(i);
        }
        return null;
    }

    /** 最近使用历史，最多 5 条，最新在前，相同路径去重。 */
    public static List<Plan> history(Context c) {
        return parse(sp(c).getString(K_HISTORY, ""));
    }

    public static void addHistory(Context c, String path) {
        String p = Store.normalizePath(path);
        if (p.length() == 0) return;
        List<Plan> list = history(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).path.equals(p)) {
                list.remove(i);
                break;
            }
        }
        list.add(0, new Plan("h" + System.currentTimeMillis(), "最近使用", p, length(p)));
        while (list.size() > HISTORY_LIMIT) {
            list.remove(list.size() - 1);
        }
        writeHistory(c, list);
    }

    public static void clearHistory(Context c) {
        sp(c).edit().remove(K_HISTORY).apply();
    }

    // ---- 序列化：id \t name \t length \t path，一行一条 ----

    private static List<Plan> parse(String raw) {
        List<Plan> out = new ArrayList<Plan>();
        if (raw == null || raw.length() == 0) return out;
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.length() == 0) continue;
            String[] f = line.split("\t");
            if (f.length < 4) continue;
            try {
                out.add(new Plan(f[0], f[1], f[3], Double.parseDouble(f[2])));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static void write(Context c, List<Plan> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Plan p = list.get(i);
            if (i > 0) sb.append('\n');
            sb.append(p.id).append('\t').append(p.name).append('\t')
                    .append(p.length).append('\t').append(p.path);
        }
        sp(c).edit().putString(K_PLANS, sb.toString()).apply();
    }

    private static void writeHistory(Context c, List<Plan> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Plan p = list.get(i);
            if (i > 0) sb.append('\n');
            sb.append(p.id).append('\t').append(p.name).append('\t')
                    .append(p.length).append('\t').append(p.path);
        }
        sp(c).edit().putString(K_HISTORY, sb.toString()).apply();
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace("\t", " ").replace("\n", " ").trim();
    }

    public static double length(String path) {
        String p = Store.normalizePath(path);
        if (p.length() == 0) return 0;
        String[] items = p.split(";");
        double len = 0;
        double plat = 0, plng = 0;
        int n = 0;
        for (int i = 0; i < items.length; i++) {
            String[] f = items[i].split(",");
            if (f.length < 2) continue;
            try {
                double a = Double.parseDouble(f[0]);
                double b = Double.parseDouble(f[1]);
                if (n > 0) len += Geo.distance(plat, plng, a, b);
                plat = a;
                plng = b;
                n++;
            } catch (NumberFormatException ignored) {
            }
        }
        return len;
    }

    /** 路径的第一个点，用于判断路线离当前位置多远。 */
    public static double[] start(String path) {
        String p = Store.normalizePath(path);
        if (p.length() == 0) return null;
        String[] items = p.split(";");
        String[] f = items[0].split(",");
        if (f.length < 2) return null;
        try {
            return new double[]{Double.parseDouble(f[0]), Double.parseDouble(f[1])};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
