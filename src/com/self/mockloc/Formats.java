package com.self.mockloc;

import java.util.Locale;

/**
 * 纯格式化函数：不依赖 Android，可被单元测试直接覆盖。
 */
public final class Formats {

    private Formats() {
    }

    /** 米每秒 → 跑步软件通用的 分'秒"/公里；速度过低返回 "--"。 */
    public static String pace(float mps) {
        if (mps <= 0.1f) return "--";
        double secPerKm = 1000.0 / mps;
        long m = (long) (secPerKm / 60);
        long s = Math.round(secPerKm - m * 60);
        if (s >= 60) {
            m += 1;
            s -= 60;
        }
        return m + "'" + String.format(Locale.US, "%02d", s) + "\"";
    }

    /** 秒 → m:ss。 */
    public static String clock(long sec) {
        if (sec < 0) sec = 0;
        return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60);
    }

    /** 米 → x.xx km。 */
    public static String km(double meters) {
        return String.format(Locale.US, "%.2f km", meters / 1000.0);
    }

    /** 秒 → 中文时长，用于"剩余 X"。 */
    public static String duration(long sec) {
        if (sec < 0) sec = 0;
        if (sec < 60) return sec + " 秒";
        long min = sec / 60;
        if (min < 60) return min + " 分钟";
        return (min / 60) + " 小时 " + (min % 60) + " 分";
    }

    /** 速度预设名称：步行 1.4 / 跑步 3 / 骑行 5 / 驾车 15（米每秒），其余叫"自定义"。 */
    public static String speedPreset(float mps) {
        if (Math.abs(mps - 1.4f) < 0.05f) return "步行";
        if (Math.abs(mps - 3f) < 0.05f) return "跑步";
        if (Math.abs(mps - 5f) < 0.05f) return "骑行";
        if (Math.abs(mps - 15f) < 0.05f) return "驾车";
        return "自定义";
    }

    /** 速度的一句话描述，例如 "步行 1.4 m/s"；用于运行状态与悬浮条，让用户一眼确认当前快慢。 */
    public static String speedText(float mps) {
        return String.format(Locale.US, "%s %.1f m/s", speedPreset(mps), mps);
    }
}
