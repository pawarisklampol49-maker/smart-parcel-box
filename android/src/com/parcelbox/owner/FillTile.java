package com.parcelbox.owner;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

final class FillTile extends LinearLayout {
    private static final String LABEL = "Fill";
    private static final String FULL_LABEL = "Fill · box is full";

    private final Ui ui;
    private final GradientDrawable dot;
    private final GradientDrawable bar;
    private final ImageView icon;
    private final TextView value;
    private final TextView caption;
    private final View level;

    FillTile(Ui ui) {
        super(ui.c);
        this.ui = ui;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(15));
        setBackground(ui.round(R.color.surface, 20, R.color.line));

        FrameLayout circle = new FrameLayout(ui.c);
        dot = ui.oval(R.color.neutral_soft);
        circle.setBackground(dot);
        icon = new ImageView(ui.c);
        icon.setImageResource(R.drawable.ic_fill);
        circle.addView(icon, new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER));
        circle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        addView(circle, ui.lp(ui.dp(38), ui.dp(38)));

        LinearLayout words = ui.column();
        value = ui.text(20, R.color.text, 600);
        value.setLetterSpacing(-0.01f);
        words.addView(value, ui.lp(Ui.MATCH, Ui.WRAP));
        caption = ui.text(13, R.color.text2, 400);
        words.addView(caption, ui.lp(Ui.MATCH, Ui.WRAP, 4));
        // Reserve the full label's width so the meter keeps its length when the box fills.
        words.setMinimumWidth((int) Math.ceil(caption.getPaint().measureText(FULL_LABEL)));
        LinearLayout.LayoutParams wp = ui.lp(Ui.WRAP, Ui.WRAP);
        wp.leftMargin = ui.dp(14);
        addView(words, wp);

        LinearLayout track = ui.row();
        track.setWeightSum(100);
        track.setBackground(ui.round(R.color.neutral_soft, 3));
        bar = ui.round(R.color.neutral, 3);
        level = new View(ui.c);
        level.setBackground(bar);
        track.addView(level, new LinearLayout.LayoutParams(0, Ui.MATCH, 0));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ui.dp(6), 1);
        tp.leftMargin = ui.dp(16);
        addView(track, tp);
    }

    void bind(double pct) {
        Tone tone = Tone.ofFill(pct);
        boolean known = !Double.isNaN(pct);
        value.setText(known ? String.format(Locale.ROOT, "%.0f %%", pct) : "-");
        value.setTextColor(ui.color(tone == Tone.ALERT ? R.color.alert : R.color.text));
        caption.setText(tone == Tone.ALERT ? FULL_LABEL : LABEL);
        dot.setColor(ui.color(tone.soft));
        icon.setImageTintList(ColorStateList.valueOf(ui.color(tone.fg)));
        bar.setColor(ui.color(tone.fg));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) level.getLayoutParams();
        lp.weight = known ? (float) Math.max(0, Math.min(100, pct)) : 0;
        level.setLayoutParams(lp);
    }
}
