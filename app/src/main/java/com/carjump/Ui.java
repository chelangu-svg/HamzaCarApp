package com.carjump;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;

/** 界面零件：卡片、设置行、大按钮。液态玻璃样式与 HamzaLink 一致。 */
final class Ui {
    final Activity a;
    final boolean dark;
    final int button, surface, variant, text, muted, primary, onPrimary, soft, divider, ok, warn;

    Ui(Activity a) {
        this.a = a;
        dark = !a.getResources().getBoolean(R.bool.light);
        button = a.getColor(R.color.button);
        surface = a.getColor(R.color.surface);
        variant = a.getColor(R.color.surface_variant);
        text = a.getColor(R.color.text);
        muted = a.getColor(R.color.muted);
        primary = a.getColor(R.color.primary);
        onPrimary = a.getColor(R.color.on_primary);
        soft = a.getColor(R.color.primary_soft);
        divider = a.getColor(R.color.divider);
        ok = a.getColor(R.color.ok);
        warn = a.getColor(R.color.warn);
    }

    int dp(float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    Glass.Pane pane(int tint, int radius) {
        return new Glass.Pane(tint, dp(radius), a.getResources().getDisplayMetrics().density, dark);
    }

    Drawable ripple(Drawable content, int radius) {
        int press = (primary & 0xFFFFFF) | 0x22000000;
        return new RippleDrawable(ColorStateList.valueOf(press), content, round(Color.WHITE, radius));
    }

    LinearLayout.LayoutParams size(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** 往页面加一张玻璃卡片，可带小标题。 */
    LinearLayout section(LinearLayout page, String title) {
        if (title != null) page.addView(text(title, 13, muted, false), size(-2, -2, 6, 18, 0, 8));
        LinearLayout card = column();
        card.setBackground(pane(surface, 26));
        card.setClipToOutline(true);
        card.setPadding(0, dp(6), 0, dp(6));
        page.addView(card, size(-1, -2, 0, title == null ? 14 : 0, 0, 0));
        return card;
    }

    private LinearLayout rowIn(LinearLayout card, String title, String note) {
        if (card.getChildCount() > 0) {
            View line = new View(a);
            line.setBackgroundColor(divider);
            card.addView(line, size(-1, Math.max(1, dp(0.7f)), 18, 0, 18, 0));
        }
        LinearLayout r = row();
        r.setMinimumHeight(dp(58));
        r.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout words = column();
        words.addView(text(title, 16, text, false));
        TextView n = text(note, 12, muted, false);
        n.setPadding(0, dp(2), 0, 0);
        n.setVisibility(note == null ? View.GONE : View.VISIBLE);
        words.addView(n);
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    /** 一行设置。r.getTag() 是 {备注, 右侧文字} 两个 TextView，方便更新。 */
    LinearLayout value(LinearLayout card, String title, String value, String note, Runnable onClick) {
        LinearLayout r = rowIn(card, title, note);
        TextView v = oneLine(text(onClick == null ? value : value + " ›", 15, onClick == null ? muted : primary, false));
        v.setMaxWidth(dp(170));
        r.addView(v, size(-2, -2, 12, 0, 0, 0));
        LinearLayout words = (LinearLayout) r.getChildAt(r.getChildCount() - 2);
        r.setTag(new TextView[]{(TextView) words.getChildAt(1), v});
        if (onClick != null) {
            r.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), 0));
            r.setOnClickListener(x -> onClick.run());
        }
        return r;
    }

    void toggle(LinearLayout card, String title, String note, boolean on, Consumer<Boolean> onChange) {
        LinearLayout r = rowIn(card, title, note);
        Switch s = new Switch(a);
        s.setChecked(on);
        s.setContentDescription(title);
        s.setOnCheckedChangeListener((b, v) -> onChange.accept(v));
        r.addView(s, size(-2, dp(48), 12, 0, 0, 0));
        r.setOnClickListener(x -> s.toggle());
    }

    TextView button(String label, boolean quiet, Runnable onClick) {
        TextView b = text(label, 17, quiet ? text : onPrimary, true);
        b.setGravity(Gravity.CENTER);
        // 蓝色按钮用较暗的边缘光，白光会让它发灰。
        Drawable glass = quiet ? pane(variant, 27) : new Glass.Pane(button, dp(27), a.getResources().getDisplayMetrics().density, true);
        b.setBackground(ripple(glass, 27));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }
}
