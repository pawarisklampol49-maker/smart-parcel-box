package com.parcelbox.owner;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The gradient card at the top: it shows the lock state, or why the app cannot know it. */
final class HeroView extends LinearLayout {
    private static final int FADE_MS = 250;
    private static final ArgbEvaluator ARGB = new ArgbEvaluator();

    private final Ui ui;
    private final GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0, 0});
    private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextView title, sub;
    private final FrameLayout glyph;
    private final ImageView icon;
    private final ValueAnimator fade = ValueAnimator.ofFloat(0, 1).setDuration(FADE_MS);
    private final ObjectAnimator pulse;
    private Hero shown;
    private int fromA, toA;

    HeroView(Ui ui) {
        super(ui.c);
        this.ui = ui;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(ui.dp(22), ui.dp(22), ui.dp(22), ui.dp(22));
        setMinimumHeight(ui.dp(172));
        bg.setCornerRadius(ui.dp(28));
        setBackground(bg);
        setClipToOutline(true);
        setClipToPadding(false);
        setWillNotDraw(false);

        LinearLayout words = ui.column();
        TextView over = ui.text(12, R.color.on_hero, 600);
        over.setText("YOUR BOX");
        over.setLetterSpacing(0.1f);
        over.setAlpha(0.78f);
        words.addView(over);
        title = ui.text(32, R.color.on_hero, 700);
        title.setLetterSpacing(-0.015f);
        title.setMaxLines(1);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setAutoSizeTextTypeUniformWithConfiguration(24, 32, 1, TypedValue.COMPLEX_UNIT_SP);
        words.addView(title, ui.lp(Ui.MATCH, ui.dp(42), 2));
        sub = ui.text(14, R.color.on_hero, 400);
        sub.setAlpha(0.9f);
        words.addView(sub, ui.lp(Ui.MATCH, Ui.WRAP, 4));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1);
        wp.rightMargin = ui.dp(12);
        addView(words, wp);

        glyph = new FrameLayout(ui.c);
        glyph.setBackground(ui.oval(R.color.hero_glyph));
        glyph.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        icon = ui.icon(R.drawable.ic_lock, R.color.on_hero);
        glyph.addView(icon, new FrameLayout.LayoutParams(ui.dp(40), ui.dp(40), Gravity.CENTER));
        addView(glyph, ui.lp(ui.dp(78), ui.dp(78)));

        pulse = ObjectAnimator.ofPropertyValuesHolder(glyph,
                PropertyValuesHolder.ofFloat(SCALE_X, 1f, 1.09f),
                PropertyValuesHolder.ofFloat(SCALE_Y, 1f, 1.09f));
        pulse.setDuration(800);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        fade.addUpdateListener(a -> {
            float f = a.getAnimatedFraction();
            bg.setColors(new int[] {(int) ARGB.evaluate(f, fromA, shown.from), (int) ARGB.evaluate(f, toA, shown.to)});
        });
    }

    void bind(Hero h, String subtitle) {
        sub.setText(subtitle);
        if (h != shown) {
            title.setText(h.title);
            icon.setImageResource(h.icon);
            boolean first = shown == null;
            int[] now = bg.getColors();
            fromA = now[0];
            toA = now[1];
            shown = h;
            fade.cancel();
            if (first) {
                bg.setColors(new int[] {h.from, h.to});
            } else {
                fade.start();
                icon.setAlpha(0f);
                icon.setScaleX(0.7f);
                icon.setScaleY(0.7f);
                icon.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(FADE_MS).start();
            }
        }
        if (h == Hero.ALARM && !pulse.isStarted()) {
            pulse.start();
        } else if (h != Hero.ALARM && pulse.isStarted()) {
            pulse.cancel();
            glyph.setScaleX(1f);
            glyph.setScaleY(1f);
        }
    }

    /** Ends every animation at its final frame. The next bind restarts the pulse if the alarm is still on. */
    void stopAnimations() {
        if (fade.isRunning()) fade.end();
        icon.animate().cancel();
        icon.setAlpha(1f);
        icon.setScaleX(1f);
        icon.setScaleY(1f);
        pulse.cancel();
        glyph.setScaleX(1f);
        glyph.setScaleY(1f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        circle.setColor(0x17FFFFFF);
        canvas.drawCircle(w - ui.dp(45), ui.dp(25), ui.dp(105), circle);
        circle.setColor(0x0FFFFFFF);
        canvas.drawCircle(w - ui.dp(115), h + ui.dp(25), ui.dp(75), circle);
    }
}
