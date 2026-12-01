package com.parcelbox.owner;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One STATUS tile: a toned icon dot, the value, and what it measures. */
final class Tile extends LinearLayout {
    private final Ui ui;
    private final GradientDrawable dot;
    private final ImageView icon;
    private final TextView value;

    Tile(Ui ui, String label) {
        super(ui.c);
        this.ui = ui;
        setOrientation(VERTICAL);
        setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(15));
        setBackground(ui.round(R.color.surface, 20, R.color.line));

        FrameLayout circle = new FrameLayout(ui.c);
        dot = ui.oval(R.color.neutral_soft);
        circle.setBackground(dot);
        icon = new ImageView(ui.c);
        circle.addView(icon, new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER));
        circle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        addView(circle, ui.lp(ui.dp(38), ui.dp(38)));

        value = ui.text(20, R.color.text, 600);
        value.setLetterSpacing(-0.01f);
        addView(value, ui.lp(Ui.MATCH, Ui.WRAP, 12));
        TextView caption = ui.text(13, R.color.text2, 400);
        caption.setText(label);
        addView(caption, ui.lp(Ui.MATCH, Ui.WRAP, 4));
    }

    void bind(String text, Tone tone, int iconRes) {
        value.setText(text);
        value.setTextColor(ui.color(tone == Tone.ALERT ? R.color.alert : R.color.text));
        dot.setColor(ui.color(tone.soft));
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(ui.color(tone.fg)));
    }
}
