package com.parcelbox.owner;

import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The card that asks the owner to allow or deny a delivery before the deadline. */
final class DeliveryCard extends LinearLayout {
    interface Answer { void send(String action); }

    private final TextView pill, over, name;
    private final View bar;
    private final ImageView photo;
    private State.Request bound;

    DeliveryCard(Ui ui, Answer answer) {
        super(ui.c);
        setOrientation(VERTICAL);
        int pad = ui.dp(16);
        setPadding(pad, pad, pad, pad);
        setBackground(ui.round(R.color.warn_soft, 24, R.color.warn_line));

        LinearLayout top = ui.row();
        TextView heading = ui.text(17, R.color.text, 700);
        heading.setText("Delivery waiting");
        top.addView(heading, ui.weight(0));
        pill = ui.text(13, R.color.on_accent, 700);
        pill.setFontFeatureSettings("tnum");
        pill.setPadding(ui.dp(11), ui.dp(5), ui.dp(11), ui.dp(5));
        pill.setBackground(ui.round(R.color.warn, 999));
        top.addView(pill);
        addView(top);

        FrameLayout track = new FrameLayout(ui.c);
        track.setBackground(ui.round(R.color.warn_line, 4));
        track.setClipToOutline(true);
        bar = new View(ui.c);
        bar.setBackground(ui.round(R.color.warn, 4));
        bar.setPivotX(0);
        track.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        LinearLayout.LayoutParams tp = ui.lp(Ui.MATCH, ui.dp(4), 12);
        tp.bottomMargin = ui.dp(14);
        addView(track, tp);

        photo = new ImageView(ui.c);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(ui.round(R.color.neutral_soft, 16));
        photo.setClipToOutline(true);
        photo.setContentDescription("Photo of the parcel label");
        addView(photo, ui.lp(Ui.MATCH, ui.dp(200)));

        over = ui.label("NAME ON THE LABEL");
        over.setTextSize(11);
        addView(over, ui.lp(Ui.MATCH, Ui.WRAP, 14));
        name = ui.text(20, R.color.text, 700);
        addView(name, ui.lp(Ui.MATCH, Ui.WRAP, 4));

        LinearLayout answers = ui.row();
        TextView deny = ui.button("Deny", 52, 16, 16, R.color.surface, R.color.alert,
                v -> tap(v, answer, MqttService.ACTION_DENY));
        deny.setBackground(ui.ripple(ui.round(R.color.surface, 16, R.color.line)));
        answers.addView(deny, ui.weight(0));
        TextView allow = ui.button("Allow", 52, 16, 16, R.color.ok, R.color.on_accent,
                v -> tap(v, answer, MqttService.ACTION_APPROVE));
        LinearLayout.LayoutParams ap = ui.weight(0);
        ap.leftMargin = ui.dp(10);
        answers.addView(allow, ap);
        addView(answers, ui.lp(Ui.MATCH, Ui.WRAP, 14));
    }

    private static void tap(View v, Answer answer, String action) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        answer.send(action);
    }

    void bind(State.Request r) {
        if (r == bound) {
            tick();
            return;
        }
        bound = r;
        tick();
        photo.setVisibility(r.photo == null ? GONE : VISIBLE);
        photo.setImageBitmap(r.photo);
        boolean hasOcr = !r.ocr.isEmpty();
        over.setVisibility(hasOcr ? VISIBLE : GONE);
        name.setText(hasOcr ? r.ocr : r.caption);
        name.setVisibility(name.length() == 0 ? GONE : VISIBLE);

        long now = System.currentTimeMillis();
        long left = Math.max(0, r.deadline - now);
        bar.animate().cancel();
        bar.setScaleX(r.deadline > r.received ? (float) left / (r.deadline - r.received) : 0f);
        bar.animate().scaleX(0f).setDuration(left).setInterpolator(new LinearInterpolator()).start();
    }

    /** Refreshes the seconds left. The activity calls it once a second while a request waits. */
    void tick() {
        State.Request r = bound;
        if (r == null) return;
        long left = Math.max(0, (r.deadline - System.currentTimeMillis() + 999) / 1000);
        pill.setText(left + " s");
    }

    /** Stops the bar. The next bind restarts it from the time left. */
    void stopAnimations() {
        bar.animate().cancel();
        bound = null;
    }
}
