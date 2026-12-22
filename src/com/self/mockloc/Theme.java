package com.self.mockloc;

import android.content.Context;
import android.content.res.Configuration;

/**
 * 颜色与尺寸：跟随系统深浅色。
 *
 * 2.18 视觉系统「Night Chart · 夜航仪表」：冷石墨表面让位于地图；
 * 一种行动绿（primary）只给开始/完成/运行；一种信息蓝（accent）只给路线/链接/焦点；
 * 用字阶、留白、细描边和 tonal 层次替代厚底与实心亮蓝。
 *
 * 2.14/2.15/2.16/2.17 的字段名全部保留并重新赋值（别名：surface=bg、container=fill、
 * onSurface=text、onSurfaceVariant=text2、blue=accent、green=success、orange=paused、
 * red=danger、yellow=warn），旧代码无需改动即可继续编译；新增字段只做加法。
 */
public final class Theme {

    public final boolean dark;

    // ---- 原有 token（语义不变，值为 2.18 新色板） ----
    public final int surface;
    public final int container;
    public final int onSurface;
    public final int onSurfaceVariant;
    public final int primary;
    public final int outline;
    public final int danger;
    public final int success;

    // ---- 2.14 新增：层次与页面背景 ----
    public final int bg;
    public final int card;
    public final int fill;
    public final int stroke;
    public final int text;
    public final int text2;
    public final int text3;

    // ---- 2.14 语义色 ----
    public final int blue;
    public final int green;
    public final int orange;
    public final int red;
    public final int yellow;
    public final int running;
    public final int runningBg;
    public final int paused;
    public final int pausedBg;
    public final int warn;
    public final int warnBg;

    // ---- 2.14 按钮 ----
    public final int btnFace;
    public final int btnShadow;
    public final int btnPressed;
    public final int btnText;
    public final int btn2Face;
    public final int btn2Shadow;
    public final int btn2Pressed;
    public final int btn2Text;
    public final int stopBg;
    public final int stopShadow;
    public final int stopText;

    // ---- 2.14 进度条与阴影 ----
    public final int progressTrack;
    public final int progressFill;
    public final int shadowSoft;

    // ---- 2.18 新增：Night Chart 材质与语义 token ----
    /** 卡片顶部高光色 / 底部色。 */
    public final int cardTop;
    public final int cardBottom;
    /** 弹窗、结果面板、Toast、HUD。 */
    public final int elevated;
    /** 输入框凹槽底。 */
    public final int inputBg;
    /** 组内分隔线。 */
    public final int divider;
    /** 弹窗遮罩。 */
    public final int scrim;
    /** 玻璃材质：仅搜索条、画线顶部提示、摇杆 HUD。 */
    public final int glass;
    public final int glassBorder;
    /** 主行动色上的字/图标。 */
    public final int onPrimary;
    /** tonal 底、选中 chip、当前行底。 */
    public final int primaryContainer;
    public final int onPrimaryContainer;
    public final int primaryBorder;
    /** 信息蓝（= blue/accent）：链接、焦点、路线点、放大镜。 */
    public final int accent;
    public final int onAccent;
    /** 危险 tonal 底/边/字。 */
    public final int dangerBg;
    public final int dangerBorder;
    public final int onDanger;
    /** 次按钮 / 停止按钮 / 分段轨道的描边。 */
    public final int btn2Border;
    public final int stopBorder;
    /** 进度渐变终色、滑块芯色。 */
    public final int progressFillEnd;
    public final int knob;

    // ---- Duolingo 品牌参考色（历史文档引用；2.18 起不再用于界面） ----
    public static final int DUO_GREEN = 0xFF58CC02;
    public static final int DUO_GREEN_PRESSED = 0xFF46A302;
    public static final int DUO_GREEN_SHADOW = 0xFF3F8F01;
    public static final int DUO_BLUE = 0xFF1CB0F6;
    public static final int DUO_ORANGE = 0xFFFF9600;
    public static final int DUO_EEL = 0xFF4B4B4B;
    public static final int DUO_SWAN = 0xFFE5E5E5;

    private Theme(boolean dark) {
        this.dark = dark;
        if (dark) {
            bg = 0xFF0B0F14;
            surface = bg;
            card = 0xFF151C24;
            cardTop = 0xFF1A222C;
            cardBottom = 0xFF141B23;
            elevated = 0xFF1F2934;
            container = 0xFF212C38;
            fill = 0xFF212C38;
            inputBg = 0xFF0F161E;
            stroke = 0xFF2A3745;
            outline = 0xFF3C4C5E;
            divider = 0xFF1F2B37;
            scrim = 0x99060A0F;
            glass = 0xEB151C24;
            glassBorder = 0x24FFFFFF;
            onSurface = 0xFFF2F6FA;
            text = 0xFFF2F6FA;
            text2 = 0xFFA9B6C4;
            text3 = 0xFF8494A6;
            onSurfaceVariant = 0xFFA9B6C4;
            primary = 0xFF46E0A0;
            onPrimary = 0xFF04140D;
            primaryContainer = 0xFF103A2D;
            onPrimaryContainer = 0xFFA6F3D0;
            primaryBorder = 0xFF2A7A5E;
            accent = 0xFF8AB4FF;
            blue = accent;
            onAccent = 0xFF061633;
            green = 0xFF4DE3A5;
            success = green;
            orange = 0xFFFFC466;
            danger = 0xFFFF7070;
            red = danger;
            dangerBg = 0xFF3A1F23;
            dangerBorder = 0xFF6B3336;
            onDanger = 0xFF1A0708;
            yellow = 0xFFFFD166;
            running = 0xFF4DE3A5;
            runningBg = 0xFF12352A;
            paused = 0xFFFFC466;
            pausedBg = 0xFF342A18;
            warn = 0xFFFFD166;
            warnBg = 0xFF332C17;
            btnFace = 0xFF46E0A0;
            btnShadow = 0xFF248F65;
            btnPressed = 0xFF5BE9AD;
            btnText = 0xFF04140D;
            btn2Face = 0xFF212C38;
            btn2Shadow = 0xFF212C38;
            btn2Pressed = 0xFF2C3A49;
            btn2Text = 0xFFF2F6FA;
            btn2Border = 0xFF2A3745;
            stopBg = 0xFF3A1F23;
            stopShadow = 0xFF3A1F23;
            stopText = 0xFFFF7070;
            stopBorder = 0xFF6B3336;
            progressTrack = 0xFF212C38;
            progressFill = 0xFF46E0A0;
            progressFillEnd = 0xFF7CEFC0;
            knob = 0xFF151C24;
            shadowSoft = 0x66000000;
        } else {
            bg = 0xFFF3F5F8;
            surface = bg;
            card = 0xFFFFFFFF;
            cardTop = 0xFFFFFFFF;
            cardBottom = 0xFFFFFFFF;
            elevated = 0xFFFFFFFF;
            container = 0xFFEEF2F6;
            fill = 0xFFEEF2F6;
            inputBg = 0xFFF7F9FB;
            stroke = 0xFFE3E8EE;
            outline = 0xFFC9D3DE;
            divider = 0xFFE8ECF1;
            scrim = 0x800E1720;
            glass = 0xF2FFFFFF;
            glassBorder = 0x140E1720;
            onSurface = 0xFF0E1720;
            text = 0xFF0E1720;
            text2 = 0xFF44525F;
            text3 = 0xFF5D6C7B;
            onSurfaceVariant = 0xFF44525F;
            primary = 0xFF087A52;
            onPrimary = 0xFFFFFFFF;
            primaryContainer = 0xFFDDF3E8;
            onPrimaryContainer = 0xFF064532;
            primaryBorder = 0xFF7FC9AC;
            accent = 0xFF2559C9;
            blue = accent;
            onAccent = 0xFFFFFFFF;
            green = 0xFF0A7551;
            success = green;
            orange = 0xFF8A5300;
            danger = 0xFFC4362E;
            red = danger;
            dangerBg = 0xFFFBEAE8;
            dangerBorder = 0xFFE9B8B4;
            onDanger = 0xFFFFFFFF;
            yellow = 0xFF7A5A00;
            running = 0xFF0A7551;
            runningBg = 0xFFE1F5EC;
            paused = 0xFF8A5300;
            pausedBg = 0xFFFBEFD9;
            warn = 0xFF7A5A00;
            warnBg = 0xFFFBF3D9;
            btnFace = 0xFF087A52;
            btnShadow = 0xFF04543A;
            btnPressed = 0xFF066947;
            btnText = 0xFFFFFFFF;
            btn2Face = 0xFFEEF2F6;
            btn2Shadow = 0xFFEEF2F6;
            btn2Pressed = 0xFFE2E8EE;
            btn2Text = 0xFF0E1720;
            btn2Border = 0xFFE3E8EE;
            stopBg = 0xFFFBEAE8;
            stopShadow = 0xFFFBEAE8;
            stopText = 0xFFC4362E;
            stopBorder = 0xFFE9B8B4;
            progressTrack = 0xFFE6ECF1;
            progressFill = 0xFF087A52;
            progressFillEnd = 0xFF33B083;
            knob = 0xFFFFFFFF;
            shadowSoft = 0x140B1A2A;
        }
    }

    public static Theme get(Context c) {
        int mode = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return new Theme(mode == Configuration.UI_MODE_NIGHT_YES);
    }
}
