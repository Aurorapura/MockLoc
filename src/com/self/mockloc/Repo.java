package com.self.mockloc;

import android.content.Context;
import android.content.SharedPreferences;

/** 位置与运行参数的唯一入口，避免各处直接读写 SharedPreferences。 */
public final class Repo {

    private static final String PREF = "mockloc";

    private static final String K_LAT = "curLat";
    private static final String K_LNG = "curLng";
    private static final String K_SPEED = "speed";
    private static final String K_ACC = "acc";
    private static final String K_MODE = "mode";
    private static final String K_PATH = "active_path";
    private static final String K_PATH_NAME = "active_path_name";
    private static final String K_LOOP = "loop";

    private static final String K_TARGET_KM = "target_km";

    public static final int MODE_FIXED = 1;
    public static final int MODE_ROUTE = 3;

    private Repo() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    // ---- 位置（与路线无关） ----

    public static double lat(Context c) {
        return parseD(sp(c).getString(K_LAT, "39.908700"), 39.908700);
    }

    public static double lng(Context c) {
        return parseD(sp(c).getString(K_LNG, "116.397500"), 116.397500);
    }

    public static void setLocation(Context c, double lat, double lng) {
        sp(c).edit().putString(K_LAT, String.valueOf(lat))
                .putString(K_LNG, String.valueOf(lng)).apply();
    }

    // ---- 运行参数 ----

    public static float speed(Context c) {
        return Store.num(sp(c), K_SPEED, 1.4f);
    }

    public static void setSpeed(Context c, float v) {
        sp(c).edit().putFloat(K_SPEED, v).apply();
    }

    public static float acc(Context c) {
        return Store.num(sp(c), K_ACC, 5f);
    }

    public static void setAcc(Context c, float v) {
        sp(c).edit().putFloat(K_ACC, v).apply();
    }

    public static int mode(Context c) {
        return sp(c).getInt(K_MODE, MODE_FIXED);
    }

    public static void setMode(Context c, int mode) {
        sp(c).edit().putInt(K_MODE, mode).apply();
    }

    public static boolean loop(Context c) {
        return sp(c).getBoolean(K_LOOP, false);
    }

    public static void setLoop(Context c, boolean v) {
        sp(c).edit().putBoolean(K_LOOP, v).apply();
    }

    // ---- 当前路线（只存轨迹，不决定位置） ----

    public static String activePath(Context c) {
        return Store.normalizePath(sp(c).getString(K_PATH, ""));
    }

    public static String activeName(Context c) {
        return sp(c).getString(K_PATH_NAME, "");
    }

    public static void setActivePath(Context c, String path, String name) {
        sp(c).edit().putString(K_PATH, Store.normalizePath(path))
                .putString(K_PATH_NAME, name == null ? "" : name).apply();
    }

    public static void clearActivePath(Context c) {
        sp(c).edit().remove(K_PATH).remove(K_PATH_NAME).putInt(K_MODE, MODE_FIXED).apply();
    }

    /** 到达该距离自动停止；0 表示不限。 */
    public static float targetKm(Context c) {
        return Store.num(sp(c), K_TARGET_KM, 0f);
    }

    public static void setTargetKm(Context c, float v) {
        sp(c).edit().putFloat(K_TARGET_KM, v).apply();
    }

    private static double parseD(String s, double def) {
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return def;
        }
    }
}
