package com.parcelbox.owner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Sizes, type and drawable factories. Sizes are in dp and sp, the color arguments are R.color ids. */
final class Ui {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    final Context c;
    private final float density;

    Ui(Context c) {
        this.c = c;
        density = c.getResources().getDisplayMetrics().density;
    }

    int dp(float v) {
        return Math.round(v * density);
    }

    int color(int res) {
        return c.getColor(res);
    }

    TextView text(float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color(color));
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** An uppercase section label such as STATUS. */
    TextView label(String s) {
        TextView t = text(12, R.color.text2, 600);
        t.setLetterSpacing(0.09f);
        t.setText(s);
        return t;
    }

    ImageView icon(int drawable, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(drawable);
        v.setImageTintList(ColorStateList.valueOf(color(color)));
        return v;
    }

    GradientDrawable round(int fill, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(fill));
        d.setCornerRadius(dp(radius));
        return d;
    }

    GradientDrawable round(int fill, float radius, int stroke) {
        GradientDrawable d = round(fill, radius);
        d.setStroke(dp(1), color(stroke));
        return d;
    }

    GradientDrawable oval(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color(fill));
        return d;
    }

    Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(color(R.color.ripple)), content, null);
    }

    /** A tappable surface: label centered, ripple, the given height. */
    TextView button(String label, float height, float radius, float sp, int fill, int textColor, View.OnClickListener l) {
        TextView b = text(sp, textColor, 600);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(height));
        b.setBackground(ripple(round(fill, radius)));
        b.setOnClickListener(l);
        return b;
    }

    /** A small pill that keeps a 48 dp touch target by drawing inset from its bounds. */
    Drawable pill(int fill, float radius, float insetV) {
        return ripple(new InsetDrawable(round(fill, radius), 0, dp(insetV), 0, dp(insetV)));
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    LinearLayout.LayoutParams lp(int w, int h, float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    LinearLayout.LayoutParams weight(float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.topMargin = dp(top);
        return p;
    }
}
