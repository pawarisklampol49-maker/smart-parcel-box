package com.parcelbox.owner;

import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class DeliveryCard extends LinearLayout {
    private final Ui ui;
    private final TextView name, allowList;
    private final GradientDrawable allowDot;
    private final ImageView photo;
    private State.Parcel bound;

    DeliveryCard(Ui ui) {
        super(ui.c);
        this.ui = ui;
        setOrientation(VERTICAL);
        int pad = ui.dp(16);
        setPadding(pad, pad, pad, pad);

        TextView heading = ui.text(17, R.color.text, 700);
        heading.setText("Parcel arrived");
        LinearLayout.LayoutParams hp = ui.lp(Ui.MATCH, Ui.WRAP);
        hp.bottomMargin = ui.dp(14);
        addView(heading, hp);

        photo = new ImageView(ui.c);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(ui.round(R.color.neutral_soft, 16));
        photo.setClipToOutline(true);
        photo.setContentDescription("Photo of the parcel label");
        addView(photo, ui.lp(Ui.MATCH, ui.dp(200)));

        TextView over = ui.label("NAME ON THE LABEL");
        over.setTextSize(11);
        addView(over, ui.lp(Ui.MATCH, Ui.WRAP, 14));
        name = ui.text(20, R.color.text, 700);
        addView(name, ui.lp(Ui.MATCH, Ui.WRAP, 4));

        allowList = ui.text(15, R.color.text, 600);
        allowDot = new GradientDrawable();
        allowDot.setShape(GradientDrawable.OVAL);
        allowDot.setSize(ui.dp(8), ui.dp(8));
        allowList.setCompoundDrawablesRelativeWithIntrinsicBounds(allowDot, null, null, null);
        allowList.setCompoundDrawablePadding(ui.dp(8));
        addView(allowList, ui.lp(Ui.MATCH, Ui.WRAP, 12));
    }

    void bind(State.Parcel p) {
        if (p == bound) return;
        bound = p;
        setBackground(p.onAllowList
                ? ui.round(R.color.surface, 24, R.color.line)
                : ui.round(R.color.warn_soft, 24, R.color.warn_line));
        photo.setVisibility(p.photo == null ? GONE : VISIBLE);
        photo.setImageBitmap(p.photo);
        name.setText(p.name());
        name.setTextColor(ui.color(p.ocr.isEmpty() ? R.color.text2 : R.color.text));
        Tone tone = p.onAllowList ? Tone.OK : Tone.WARN;
        allowList.setText(p.onAllowList ? "On your allow list" : "Not on your allow list");
        allowList.setTextColor(ui.color(tone.fg));
        allowDot.setColor(ui.color(tone.fg));
    }
}
