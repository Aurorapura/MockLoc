package com.self.mockloc;

import android.Manifest;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;

/** 定位自检：权限 → 模拟位置授权 → 写入测试坐标 → 读回 → 清理。输出面向普通用户，尽量少用术语。 */
public final class SelfCheck {

    private SelfCheck() {}

    /** 同步执行，调用方需放在后台线程。输入为 GCJ-02 探针坐标。 */
    public static String run(Context ctx, double gcjLat, double gcjLng) {
        StringBuilder sb = new StringBuilder();
        sb.append("定位检查结果\n");
        sb.append("设备：").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append("（Android ").append(Build.VERSION.RELEASE).append("）\n\n");

        boolean fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        sb.append(fine || coarse ? "✓ " : "✗ ").append("已允许本应用使用定位");
        if (!fine && !coarse) sb.append("（缺这项，检查无法继续）");
        sb.append('\n');

        int mode = -1;
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            mode = ops.checkOpNoThrow("android:mock_location", Process.myUid(), ctx.getPackageName());
        } catch (Throwable ignored) {
        }
        sb.append(mode == AppOpsManager.MODE_ALLOWED ? "✓ " : "✗ ")
                .append("已在开发者选项里把「选择模拟位置信息应用」设为定位模拟器");
        if (mode != AppOpsManager.MODE_ALLOWED) sb.append("（缺这项，检查无法继续）");
        sb.append('\n');

        if (mode != AppOpsManager.MODE_ALLOWED) {
            sb.append("\n检查中止：请先打开开发者选项 →「选择模拟位置信息应用」选中「定位模拟器」，再回来重试。\n");
            return sb.toString();
        }
        if (!fine) {
            sb.append("\n检查中止：请先允许本应用使用定位权限，再回来重试。\n");
            return sb.toString();
        }

        LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        double[] wgs = Geo.gcj2wgs(gcjLat, gcjLng);
        String prov = "gps";
        boolean registered = false;
        try {
            try {
                lm.removeTestProvider(prov);
            } catch (Throwable ignored) {
            }
            lm.addTestProvider(prov, false, true, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
            registered = true;
            sb.append("✓ 已建立测试用的定位来源\n");

            lm.setTestProviderEnabled(prov, true);
            Location loc = new Location(prov);
            loc.setLatitude(wgs[0]);
            loc.setLongitude(wgs[1]);
            loc.setAccuracy(5f);
            loc.setTime(System.currentTimeMillis());
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            if (Build.VERSION.SDK_INT >= 31) loc.setMock(true);
            lm.setTestProviderLocation(prov, loc);
            sb.append("✓ 已写入测试坐标 ").append(Geo.fmt(wgs[0], 6)).append(", ")
                    .append(Geo.fmt(wgs[1], 6)).append('\n');

            Location back = null;
            for (int i = 0; i < 15 && back == null; i++) {
                back = lm.getLastKnownLocation(prov);
                if (back == null) {
                    try {
                        Thread.sleep(80);
                    } catch (InterruptedException ignored) {
                    }
                }
            }
            if (back == null) {
                sb.append("✗ 读不回刚写入的坐标：系统没有交出刚才的位置\n");
            } else {
                double err = Geo.distance(wgs[0], wgs[1], back.getLatitude(), back.getLongitude());
                if (err < 1.0) {
                    sb.append("✓ 读回一致（").append(Geo.fmt(back.getLatitude(), 6)).append(", ")
                            .append(Geo.fmt(back.getLongitude(), 6)).append("，相差 ")
                            .append(Geo.fmt(err, 1)).append(" 米）\n");
                } else {
                    sb.append("! 读回偏差 ").append(Geo.fmt(err, 1)).append(" 米（")
                            .append(Geo.fmt(back.getLatitude(), 6)).append(", ")
                            .append(Geo.fmt(back.getLongitude(), 6))
                            .append("）：可能被系统或其他定位来源覆盖\n");
                }
                boolean mock = back.isFromMockProvider()
                        || (Build.VERSION.SDK_INT >= 31 && back.isMock());
                sb.append(mock ? "✓ 系统已把这个位置标记为模拟（部分应用会识别并限制）\n"
                        : "! 系统没有把这个位置标记为模拟（个别系统行为不同）\n");
            }
        } catch (SecurityException e) {
            sb.append("✗ 系统拒绝了写入：模拟位置授权可能还没生效，请稍后再试\n");
        } catch (Throwable t) {
            sb.append("✗ 检查失败：").append(t.getClass().getSimpleName()).append("：")
                    .append(t.getMessage()).append('\n');
        } finally {
            if (registered) {
                try {
                    lm.setTestProviderEnabled(prov, false);
                } catch (Throwable ignored) {
                }
                try {
                    lm.removeTestProvider(prov);
                } catch (Throwable ignored) {
                }
                sb.append("✓ 检查完毕，已清理测试用的定位来源\n");
            }
        }
        return sb.toString();
    }
}
