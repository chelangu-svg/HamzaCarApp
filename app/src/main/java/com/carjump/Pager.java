package com.carjump;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 左右滑动的几页：跟着手指走，松手后平滑停到最近的一页。 */
final class Pager extends FrameLayout {
    static final int DURATION_MS = 360;

    /** 当前位置，1.5 表示停在第二、三页正中间。 */
    private float position;
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final Consumer<Float> onMove;
    private final IntConsumer onSettle;
    private ValueAnimator run;
    private VelocityTracker speed;
    private float downX, downY, from;
    private boolean dragging;

    Pager(Context c, Consumer<Float> onMove, IntConsumer onSettle) {
        super(c);
        this.onMove = onMove;
        this.onSettle = onSettle;
    }

    void go(int page, boolean animate) {
        stop();
        if (!animate || getWidth() == 0) {
            move(page);
            return;
        }
        run = ValueAnimator.ofFloat(position, page);
        run.setDuration(DURATION_MS);
        run.setInterpolator(new PathInterpolator(0.2f, 0, 0, 1));
        run.addUpdateListener(v -> move((float) v.getAnimatedValue()));
        run.start();
    }

    private void stop() {
        if (run != null) run.cancel();
        run = null;
    }

    private void move(float to) {
        position = Math.max(0, Math.min(getChildCount() - 1, to));
        for (int i = 0; i < getChildCount(); i++) {
            View page = getChildAt(i);
            float off = i - position;
            page.setTranslationX(off * getWidth());
            page.setVisibility(Math.abs(off) < 1 ? VISIBLE : INVISIBLE);
        }
        onMove.accept(position);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (changed) move(position);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            dragging = run != null && run.isRunning(); // 滑动途中按住，直接接着拖
            begin(e);
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !dragging) {
            float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
            if (dx > slop && dx > dy * 1.5f) {
                dragging = true;
                begin(e);
            }
        }
        return dragging;
    }

    private void begin(MotionEvent e) {
        if (dragging) stop();
        downX = e.getX();
        downY = e.getY();
        from = position;
        if (speed == null) speed = VelocityTracker.obtain();
        speed.clear();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // 按在空白处时没有子控件接手，由这里判断是不是横滑。
        if (!dragging && e.getActionMasked() == MotionEvent.ACTION_MOVE) onInterceptTouchEvent(e);
        if (!dragging) return true;
        if (speed == null) begin(e);
        speed.addMovement(e);
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            move(from - (e.getX() - downX) / Math.max(1, getWidth()));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            speed.computeCurrentVelocity(1000);
            float v = action == MotionEvent.ACTION_UP ? speed.getXVelocity() : 0;
            float flick = 400 * getResources().getDisplayMetrics().density;
            int page = v < -flick ? (int) Math.floor(position) + 1 : v > flick ? (int) Math.ceil(position) - 1 : Math.round(position);
            dragging = false;
            onSettle.accept(Math.max(0, Math.min(getChildCount() - 1, page)));
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
        if (speed != null) speed.recycle();
        speed = null;
    }
}
