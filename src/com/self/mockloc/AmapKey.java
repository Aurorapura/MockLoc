package com.self.mockloc;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Bundle;

import com.amap.api.location.AMapLocationClient;
import com.amap.api.maps.MapsInitializer;

import java.security.MessageDigest;

/**
 * 2.20：高德地图 Key 的「用户自填」通道。
 *
 * 背景：高德 Android SDK 的 Key 与「包名 + 签名证书 SHA-1」绑定，普通用户拿到通用 APK 后
 * 无处填写、也没有对应签名的 Key，地图就会一直空白。2.20 起：
 *   1) 设置页顶部提供输入框，用户可粘贴自己在高德开放平台免费申请的 Key，并就地复制本包的
 *      包名与签名 SHA-1（申请 Key 时要填的两项）；
 *   2) 保存后写入本机 SharedPreferences（不加密上传、不联网上报），随即用新 Key 重新初始化
 *      高德 SDK —— 应用自动重载（进程重启 + 主界面重建），无需重装、无需手动杀进程；
 *   3) 输入框旁有「获取 Key ›」链接，直达高德官方申请指引网页。
 *
 * 优先级：用户自填 > 安装包内置（manifest 的 com.amap.api.v2.apikey，仅开发者自编译时存在）。
 * 发布用的通用 APK 不内置任何 Key（占位符会被 build.py 留空）。
 */
public final class AmapKey {

    /** 与 Store/Repo 同一个偏好文件。 */
    private static final String PREF = "mockloc";
    private static final String K_KEY = "amap_key";
    /** 申请高德 Android SDK Key 的官方指引页（手机浏览器可直接打开）。 */
    public static final String GUIDE_URL = "https://lbs.amap.com/api/android-sdk/guide/create-project/get-key";
    /** manifest 占位符：未配置时不当作有效 Key。 */
    private static final String PLACEHOLDER = "__AMAP_KEY__";

    private AmapKey() {
    }

    /** 用户自己填写并保存的 Key；没填过返回 ""。 */
    public static String saved(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            String k = sp == null ? null : sp.getString(K_KEY, "");
            return k == null ? "" : k.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 安装包内置的 Key（开发者自编译时由 apikey.txt 注入）；发布版没有，返回 ""。 */
    public static String builtin(Context c) {
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(
                    c.getPackageName(), PackageManager.GET_META_DATA);
            Bundle md = ai == null ? null : ai.metaData;
            String k = md == null ? null : md.getString("com.amap.api.v2.apikey");
            if (k == null) return "";
            k = k.trim();
            if (k.length() == 0 || PLACEHOLDER.equals(k)) return "";
            return k;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 最终生效的 Key：用户自填优先，否则内置；都没有返回 ""。 */
    public static String effective(Context c) {
        String k = saved(c);
        return k.length() > 0 ? k : builtin(c);
    }

    /** 当前是否有可用 Key（地图能正常加载的前提）。 */
    public static boolean hasKey(Context c) {
        return effective(c).length() > 0;
    }

    /** 保存用户自填的 Key（commit 同步落盘，保证随后的进程重启能读到）。空串表示清除。 */
    public static void save(Context c, String key) {
        try {
            String k = key == null ? "" : key.trim();
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            if (sp != null) sp.edit().putString(K_KEY, k).commit();
        } catch (Throwable ignored) {
        }
    }

    /**
     * 在创建任何高德对象之前调用：把有效 Key 交给地图 SDK 与定位 SDK。
     * 官方要求 Key 必须在业务初始化之前设置，所以主界面 onCreate、画路线页 onCreate 开头都会调用。
     * 注意：调用后若用户又改了 Key，需要新的进程才能让 SDK 从零初始化——见 SettingsActivity 的自动重载。
     */
    public static void apply(Context c) {
        if (c == null) return;
        String k = effective(c);
        if (k.length() == 0) return;
        try {
            MapsInitializer.setApiKey(k);
        } catch (Throwable ignored) {
        }
        try {
            AMapLocationClient.setApiKey(k);
        } catch (Throwable ignored) {
        }
    }

    /** 本应用的包名（申请 Key 时需要填写）。 */
    public static String packageName(Context c) {
        try {
            return c.getPackageName();
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * 本机安装包的签名证书 SHA-1（大写、冒号分隔；申请 Key 时需要填写）。
     * 优先读 APK 的当前签名（SigningInfo），读不到再退回旧接口；失败返回 ""。
     */
    public static String sha1(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            String pkg = c.getPackageName();
            byte[] cert = null;
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo si = pi == null ? null : pi.signingInfo;
                if (si != null) {
                    Signature[] arr = si.hasMultipleSigners()
                            ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
                    if (arr != null && arr.length > 0) cert = arr[0].toByteArray();
                }
            } catch (Throwable ignored) {
            }
            if (cert == null) {
                try {
                    PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                    Signature[] arr = pi == null ? null : pi.signatures;
                    if (arr != null && arr.length > 0) cert = arr[0].toByteArray();
                } catch (Throwable ignored) {
                }
            }
            if (cert == null) return "";
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            return formatSha1(md.digest(cert));
        } catch (Throwable t) {
            return "";
        }
    }

    /** 把 20 字节摘要格式化为高德控制台要求的「大写十六进制、冒号分隔」SHA-1。 */
    static String formatSha1(byte[] dig) {
        StringBuilder sb = new StringBuilder(dig.length * 3);
        for (int i = 0; i < dig.length; i++) {
            if (i > 0) sb.append(':');
            int v = dig[i] & 0xFF;
            if (v < 16) sb.append('0');
            sb.append(Integer.toHexString(v).toUpperCase());
        }
        return sb.toString();
    }
}
