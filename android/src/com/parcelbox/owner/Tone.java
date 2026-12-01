package com.parcelbox.owner;

/** A meaning shared by tiles, banners, the connection chip and event dots. values-night holds the dark pair. */
enum Tone {
    OK(R.color.ok, R.color.ok_soft),
    WARN(R.color.warn, R.color.warn_soft),
    ALERT(R.color.alert, R.color.alert_soft),
    INFO(R.color.brand, R.color.brand_soft),
    NONE(R.color.neutral, R.color.neutral_soft);

    final int fg;
    final int soft;

    Tone(int fg, int soft) {
        this.fg = fg;
        this.soft = soft;
    }
}
