package com.self.mockloc;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * 2.14：Duolingo 式「粗胶囊进度条」——圆角、带高光、带扫光动画。
 *
 * 替代系统 ProgressBar：系统 widget 在不同 ROM 上的进度色/轨道色不一致，
 * 且无法做出「进度头上一个小亮点往前跑」的活力感。
 *
 * 行为等价：setMax / setProgress / getProgress 与 ProgressBar 一致（0..1000），
 * 并额外提供 {@link #setProgressSmooth(int)} 做追赶式动画。
 */
public class ProgressCapsule extends View {

    private final Paint pTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pHighlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pKnob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pKnobCore = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int max = 1000;
    private int progress = 0;
    private float shown = 0f;      // 当前绘制的比例（0..1）
    private float target = 0f;     // 目标比例
    private boolean animating;
    private long animStart;
    private int animDuration = 420;
    private float fromRatio;

    private int trackColor = 0xFFE3E8EF;
    private int fillStart = 0xFF46A302;
    private int fillEnd = 0xFF58CC02;
    private int knobColor = 0xFFFFFFFF;
    private int knobCoreColor = 0xFF58CC02;
    private boolean smooth = false;
    private boolean showKnob = true;

    public ProgressCapsule(Context c) {
        super(c);
        pTrack.setStyle(Paint.Style.FILL);
        pFill.setStyle(Paint.Style.FILL);
        pHighlight.setStyle(Paint.Style.FILL);
        pKnob.setStyle(Paint.Style.FILL);
        pKnobCore.setStyle(Paint.Style.FILL);
    }

    public void setThemeColors(Theme t) {
        this.trackColor = t.progressTrack;
        this.fillStart = t.progressFill;
        this.fillEnd = t.progressFillEnd;
        this.knobColor = t.knob;
        this.knobCoreColor = t.progressFill;
        invalidate();
    }

    public void setShowKnob(boolean show) {
        this.showKnob = show;
        invalidate();
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
    }

    public void setMax(int max) {
        this.max = Math.max(1, max);
    }

    public int getMax() {
        return max;
    }

    public void setProgress(int p) {
        this.progress = Math.max(0, Math.min(max, p));
        this.target = this.progress / (float) max;
        this.shown = this.target;
        this.animating = false;
        invalidate();
    }

    public int getProgress() {
        return progress;
    }

    /**
     * 2.18.1：停止/隐藏时清空绘制值与目标值。旧版隐藏后 shown 仍停在上一轮的 100%，
     * 下一轮 setProgressSmooth(0) 就会从 100% 倒抽回 0（study-4 §2.1）。
     */
    public void reset() {
        this.progress = 0;
        this.target = 0f;
        this.shown = 0f;
        this.fromRatio = 0f;
        this.animating = false;
        invalidate();
    }

    /** 立即设到某个进度（带动画：从当前显示值追赶过去）。 */
    public void setProgressSmooth(int p) {
        p = Math.max(0, Math.min(max, p));
        this.progress = p;
        this.target = p / (float) max;
        if (MotionUtil.reduceMotion(getContext())) {
            this.shown = this.target;
            invalidate();
            return;
        }
        this.fromRatio = this.shown;
        this.animStart = android.os.SystemClock.uptimeMillis();
        this.animDuration = Motion.PROGRESS_MS;
        if (!animating) {
            animating = true;
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        // 动画推进
        if (animating) {
            long now = android.os.SystemClock.uptimeMillis();
            float t = Motion.clamp01((now - animStart) / (float) animDuration);
            float e = Motion.easeOutCubic(t);
            shown = fromRatio + (target - fromRatio) * e;
            if (t >= 1f) {
                animating = false;
                shown = target;
            } else {
                postInvalidateOnAnimation();
            }
        }

        float r = h / 2f;
        RectF track = new RectF(0, 0, w, h);
        pTrack.setColor(trackColor);
        c.drawRoundRect(track, r, r, pTrack);

        float fw = Math.max(h, shown * w);
        RectF fill = new RectF(0, 0, fw, h);
        pFill.setShader(new LinearGradient(0, 0, Math.max(1f, w), 0,
                fillStart, fillEnd, Shader.TileMode.CLAMP));
        c.drawRoundRect(fill, r, r, pFill);

        // 顶部高光：一条更亮的细弧，让进度条像有弧度（Duolingo 进度条的「糖衣」）
        if (fw > h * 0.8f) {
            pHighlight.setColor(0x33FFFFFF);
            RectF hl = new RectF(h * 0.42f, h * 0.16f, fw - h * 0.42f, h * 0.46f);
            if (hl.right > hl.left) c.drawRoundRect(hl, hl.height() / 2f, hl.height() / 2f, pHighlight);
        }

        // 进度头：白色圆点 + 绿芯，像 Duolingo 进度条上的「小水滴」
        if (showKnob && shown > 0.005f && shown < 0.999f && fw > h) {
            float cx = fw - h * 0.5f;
            float cy = h / 2f;
            pKnob.setColor(knobColor);
            c.drawCircle(cx, cy, h * 0.34f, pKnob);
            pKnobCore.setColor(knobCoreColor);
            c.drawCircle(cx, cy, h * 0.16f, pKnobCore);
        }
    }
}
