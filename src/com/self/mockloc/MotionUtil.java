package com.self.mockloc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/**
 * 2.14 动效编排工具：把 {@link Motion} 里的参数落到 View 上。
 *
 * 原则（对应调研结论）：
 * 1. 动效只做「解释状态变化 / 引导注意力」，时长 150–350ms，不做循环晃动干扰地图操作；
 * 2. 所有入场动画「一帧内可完成」：即使动画被系统跳过或用户开启减弱动效，最终状态也必须正确；
 * 3. 尊重系统「减弱动态效果」（API 31+ Settings.Global.ANIMATOR_DURATION_SCALE==0）；
 * 4. 进度数值用「追赶式」平滑，而不是每 500ms 跳一格。
 */
public final class MotionUtil {

    /**
     * 2.18.1：统一四档缓动（study-4 §3）——
     * ED 进场（快出慢收）、EA 退场（慢起快走）、EMPH 强调（用户触发）、STD 标准。
     */
    public static final Interpolator ED = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    public static final Interpolator EA = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    public static final Interpolator EMPH = new PathInterpolator(0.2f, 0f, 0f, 1f);
    public static final Interpolator STD = new PathInterpolator(0f, 0f, 0f, 1f);

    private MotionUtil() {
    }

    /** 系统是否关闭了动画（开发者选项动画缩放=0，或 API 31+ 的减弱动态效果）。 */
    public static boolean reduceMotion(Context c) {
        if (c == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                // 部分 ROM 没有该常量字段的写入权限，读取拿不到就忽略
            }
            float scale = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (scale == 0f) return true;
        } catch (Throwable ignored) {
        }
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                float a = Settings.Global.getFloat(c.getContentResolver(),
                        "animator_duration_scale", 1f);
                if (a == 0f) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 入场：从「下方 dy dp + 透明度 0」缓动到位，按 delayMs 错峰。
     * 若开启减弱动效，直接显示终态。
     */
    public static void enterUp(final View v, int delayMs, float dyDp, int durationMs) {
        if (v == null) return;
        if (reduceMotion(v.getContext())) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
            v.setVisibility(View.VISIBLE);
            return;
        }
        final float dy = Ui.dp(v.getContext(), dyDp);
        v.animate().cancel(); // 2.18.1：重入先取消旧动画，终态不被旧监听/旧 delay 覆盖
        v.setVisibility(View.VISIBLE);
        v.setAlpha(0f);
        v.setTranslationY(dy);
        v.animate().alpha(1f).translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(durationMs)
                .setInterpolator(ED)
                .start();
    }

    /** 入场：淡入 + 轻微放大（用于浮层/结果列表）。 */
    public static void popIn(final View v, int delayMs, int durationMs) {
        if (v == null) return;
        if (reduceMotion(v.getContext())) {
            v.setAlpha(1f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        v.animate().cancel(); // 2.18.1：取消可能残留的旧动画，避免终态被覆盖
        v.setAlpha(0f);
        v.setScaleX(0.96f);
        v.setScaleY(0.96f);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(delayMs)
                .setDuration(durationMs)
                .setInterpolator(ED)
                .start();
    }

    /** 呼吸灯：在 alpha 0.55 ↔ 1.0 间缓慢往复（运行中状态点）。返回可被 cancel 的动画。 */
    public static ValueAnimator breath(final View v, int periodMs) {
        if (v == null) return null;
        if (reduceMotion(v.getContext())) {
            v.setAlpha(1f);
            return null;
        }
        ValueAnimator a = ValueAnimator.ofFloat(0.55f, 1f);
        a.setDuration(periodMs);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator va) {
                v.setAlpha((Float) va.getAnimatedValue());
            }
        });
        a.start();
        return a;
    }

    /**
     * 进度条「追赶式」平滑：从 from 缓动到 to（0..1000）。
     * 每个 tick 都可以调用；新调用会取消旧的，保证不排队、不抖动。
     */
    public static ValueAnimator smoothProgress(final android.widget.ProgressBar bar,
                                               int to, int durationMs) {
        if (bar == null) return null;
        int from = bar.getProgress();
        if (from == to) return null;
        if (reduceMotion(bar.getContext())) {
            bar.setProgress(to);
            return null;
        }
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(durationMs);
        a.setInterpolator(new DecelerateInterpolator(1.4f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator va) {
                bar.setProgress((Integer) va.getAnimatedValue());
            }
        });
        a.start();
        return a;
    }

    /** 数字变化时用「滚动计数」而不是瞬间跳变（用于主按钮/里程显示）。 */
    public static ValueAnimator countUp(final android.widget.TextView tv,
                                        final float from, final float to,
                                        final String fmt, int durationMs) {
        if (tv == null) return null;
        if (reduceMotion(tv.getContext()) || Math.abs(to - from) < 1e-4f) {
            tv.setText(String.format(java.util.Locale.US, fmt, to));
            return null;
        }
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(durationMs);
        a.setInterpolator(new DecelerateInterpolator(1.4f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator va) {
                float t = Motion.easeOutCubic(va.getAnimatedFraction());
                tv.setText(String.format(java.util.Locale.US, fmt, from + (to - from) * t));
            }
        });
        a.start();
        return a;
    }

    /** 淡出并隐藏（用于结果列表/提示条收起）。 */
    public static void fadeOut(final View v, final Runnable onEnd) {
        if (v == null) return;
        if (reduceMotion(v.getContext())) {
            v.setVisibility(View.GONE);
            if (onEnd != null) onEnd.run();
            return;
        }
        v.animate().cancel(); // 2.18.1：淡出前取消入场动画，避免 alpha 被旧动画拉回 1
        v.animate().alpha(0f).setDuration(Motion.FADE_MS)
                .setInterpolator(EA)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        v.setVisibility(View.GONE);
                        v.setAlpha(1f);
                        if (onEnd != null) onEnd.run();
                    }
                }).start();
    }

    /** 显示浮层并 popIn（重置上一次 fadeOut 可能留下的 alpha）。 */
    public static void showPop(final View v, int delayMs) {
        if (v == null) return;
        v.setVisibility(View.VISIBLE);
        popIn(v, delayMs, Motion.FADE_MS + 40);
    }

    /**
     * 2.18.1：选中/收藏「弹一下」——从 1 鼓到 1+peak 再精确回到 1。
     * 旧 bounceOnce 把 easeOutBack(0→1) 直接映射成 1+0.08·value，动画结束停在 1.08，
     * 于是点过的速度芯片永久比别的芯片大一圈（study-4 §2.1 实测）。新曲线首尾都是 1。
     */
    public static void bumpOnce(final View v, final float peak) {
        if (v == null) return;
        if (reduceMotion(v.getContext())) {
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        v.animate().cancel();
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(Motion.BUMP_MS);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator va) {
                float s = Motion.bumpScale(va.getAnimatedFraction(), peak);
                v.setScaleX(s);
                v.setScaleY(s);
            }
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator anim) {
                // 取消（重入 / 离屏）与正常结束都强制复位：不留下残影
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
        });
        a.start();
    }

    /** 兼容旧调用：默认峰值 6%（≈1.06 倍，明确可感但不夸张）。 */
    public static void bounceOnce(final View v) {
        bumpOnce(v, 0.06f);
    }
}
