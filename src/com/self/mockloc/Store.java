package com.self.mockloc;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** 收藏与历史点位；存 SharedPreferences，单条格式 name\tlat\tlng（坐标一律 GCJ-02）。 */
public final class Store {

    private static final String PREF = "points";
    private static final String K_FAV = "fav";
    private static final String K_HIS = "his";
    private static final int MAX_HIS = 20;
    /** 与最近一条历史相距在此范围内视为重复，不再记录。 */
    private static final double HIS_DEDUPE_M = 20;

    private Store() {}

    public static final class Item {
        public final String name;
        public final double lat;
        public final double lng;

        public Item(String n, double a, double b) {
            name = n;
            lat = a;
            lng = b;
        }
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static List<Item> parse(String raw) {
        List<Item> out = new ArrayList<Item>();
        if (raw == null || raw.length() == 0) return out;
        String[] lines = raw.split("\\n");
        for (int i = 0; i < lines.length; i++) {
            String[] f = lines[i].split("\\t");
            if (f.length < 3) continue;
            try {
                out.add(new Item(f[0], Double.parseDouble(f[1]), Double.parseDouble(f[2])));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static void save(Context c, String key, List<Item> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Item it = list.get(i);
            if (sb.length() > 0) sb.append('\n');
            sb.append(it.name.replace('\t', ' ').replace('\n', ' '))
                    .append('\t').append(it.lat).append('\t').append(it.lng);
        }
        sp(c).edit().putString(key, sb.toString()).apply();
    }

    public static List<Item> favs(Context c) {
        return parse(sp(c).getString(K_FAV, ""));
    }

    public static List<Item> history(Context c) {
        return parse(sp(c).getString(K_HIS, ""));
    }

    public static void addFav(Context c, String name, double lat, double lng) {
        List<Item> l = favs(c);
        String n = (name == null || name.trim().length() == 0)
                ? Geo.fmt(lat, 5) + ", " + Geo.fmt(lng, 5) : name.trim();
        l.add(0, new Item(n, lat, lng));
        save(c, K_FAV, l);
    }

    public static void removeFav(Context c, int index) {
        List<Item> l = favs(c);
        if (index >= 0 && index < l.size()) {
            l.remove(index);
            save(c, K_FAV, l);
        }
    }

    public static void addHistory(Context c, double lat, double lng) {
        List<Item> l = history(c);
        if (!l.isEmpty()) {
            Item last = l.get(0);
            if (Geo.distance(last.lat, last.lng, lat, lng) < HIS_DEDUPE_M) return;
        }
        l.add(0, new Item(Geo.fmt(lat, 5) + ", " + Geo.fmt(lng, 5), lat, lng));
        while (l.size() > MAX_HIS) l.remove(l.size() - 1);
        save(c, K_HIS, l);
    }

    public static void clearHistory(Context c) {
        sp(c).edit().remove(K_HIS).apply();
    }

    /** 兼容读取：旧版本把数值存成了字符串，直接 getFloat 会抛 ClassCastException。 */
    public static float num(SharedPreferences sp, String key, float def) {
        try {
            return sp.getFloat(key, def);
        } catch (ClassCastException e) {
            try {
                String s = sp.getString(key, null);
                return s == null || s.trim().length() == 0 ? def : Float.parseFloat(s.trim());
            } catch (Exception ignored) {
                return def;
            }
        }
    }

    /** 把换行/分号混排的坐标文本规范成 "lat,lng;lat,lng"。 */
    public static String normalizePath(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        String[] chunks = raw.split("[;\\n\\r]+");
        for (int i = 0; i < chunks.length; i++) {
            String[] f = chunks[i].trim().split("[,\\s]+");
            if (f.length < 2) continue;
            try {
                double a = Double.parseDouble(f[0]);
                double b = Double.parseDouble(f[1]);
                if (Math.abs(a) > 90 || Math.abs(b) > 180) continue;
                if (sb.length() > 0) sb.append(';');
                sb.append(a).append(',').append(b);
            } catch (NumberFormatException ignored) {
            }
        }
        return sb.toString();
    }
}
