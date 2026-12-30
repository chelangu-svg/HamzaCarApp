package com.carjump;

import android.animation.ArgbEvaluator;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** 悬浮在底部的液态玻璃菜单，选中的水滴跟着页面滑动。布局与 HamzaLink 一致。 */
final class GlassNav {
    static final int WIDTH = 300, HEIGHT = 64, MARGIN = 14;
    private static final int GAP = 5;

    final Glass.Lens view;
    private final Ui ui;
    private final View drop;
    private final LinearLayout buttons;
    private static final ArgbEvaluator MIX = new ArgbEvaluator();
    private float at;

    GlassNav(Ui ui, View behind, int[] icons, String[] labels, IntConsumer onPick) {
        this.ui = ui;
        view = new Glass.Lens(ui.a, behind, ui.dark);
        view.setPadding(ui.dp(GAP), ui.dp(GAP), ui.dp(GAP), ui.dp(GAP));
        drop = new View(ui.a);
        drop.setBackground(ui.pane(ui.soft, 40));
        view.addView(drop, new FrameLayout.LayoutParams(0, -1));
        buttons = ui.row();
        for (int i = 0; i < icons.length; i++) {
            int to = i;
            LinearLayout b = ui.column();
            b.setGravity(Gravity.CENTER);
            b.setContentDescription(labels[i]);
            ImageView icon = new ImageView(ui.a);
            icon.setImageResource(icons[i]);
            b.addView(icon, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
            TextView t = ui.text(labels[i], 11, ui.text, false);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            b.addView(t, ui.size(-2, -2, 0, 1, 0, 0));
            b.setOnClickListener(v -> onPick.accept(to));
            buttons.addView(b, new LinearLayout.LayoutParams(0, -1, 1));
        }
        view.addView(buttons, new FrameLayout.LayoutParams(-1, -1));
        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) view.post(this::place);
        });
    }

    /** 水滴和颜色跟着页面位置走，1.5 表示在第二、三项正中间。 */
    void follow(float position) {
        at = position;
        for (int i = 0; i < buttons.getChildCount(); i++) {
            LinearLayout b = (LinearLayout) buttons.getChildAt(i);
            float near = Math.max(0, 1 - Math.abs(i - position));
            int color = (int) MIX.evaluate(near, ui.text, ui.primary);
            b.setSelected(near > 0.5f);
            ((ImageView) b.getChildAt(0)).setColorFilter(color);
            ((TextView) b.getChildAt(1)).setTextColor(color);
        }
        place();
        view.invalidate();
    }

    private void place() {
        int each = (view.getWidth() - view.getPaddingLeft() - view.getPaddingRight()) / buttons.getChildCount();
        if (each <= 0) return;
        if (drop.getLayoutParams().width != each) {
            drop.getLayoutParams().width = each;
            drop.requestLayout();
        }
        drop.setTranslationX(each * at);
        // 移动途中拉长一点，像水滴。
        float moving = 1 - Math.abs(2 * (at - (float) Math.floor(at)) - 1);
        drop.setScaleX(1 + 0.16f * moving);
        drop.setScaleY(1 - 0.06f * moving);
    }
}
