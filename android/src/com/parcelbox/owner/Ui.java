package com.parcelbox.owner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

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

    TextView text(float sp, int colorRes, int weight) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color(colorRes));
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        t.setIncludeFontPadding(false);
        return t;
    }

    TextView label(String s) {
        TextView t = text(12, R.color.text2, 600);
        t.setLetterSpacing(0.09f);
        t.setText(s);
        return t;
    }

    ImageView icon(int drawableRes, int tintRes) {
        ImageView v = new ImageView(c);
        v.setImageResource(drawableRes);
        v.setImageTintList(ColorStateList.valueOf(color(tintRes)));
        return v;
    }

    GradientDrawable round(int fillRes, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(fillRes));
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    GradientDrawable round(int fillRes, float radiusDp, int strokeRes) {
        GradientDrawable d = round(fillRes, radiusDp);
        d.setStroke(dp(1), color(strokeRes));
        return d;
    }

    GradientDrawable oval(int fillRes) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color(fillRes));
        return d;
    }

    Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(color(R.color.ripple)), content, null);
    }

    TextView button(String label, float heightDp, float radiusDp, float sp, int fillRes, int textRes, View.OnClickListener l) {
        TextView b = text(sp, textRes, 600);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(heightDp));
        b.setBackground(ripple(round(fillRes, radiusDp)));
        b.setOnClickListener(l);
        return b;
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

    LinearLayout.LayoutParams lp(int w, int h, float topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(topDp);
        return p;
    }

    LinearLayout.LayoutParams weight(float topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.topMargin = dp(topDp);
        return p;
    }
}
