package com.parcelbox.owner;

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

    // 85 is the gateway's default FULL_PCT, where the box starts refusing parcels.
    static Tone ofFill(double pct) {
        if (Double.isNaN(pct)) return NONE;
        return pct >= 85 ? ALERT : pct >= 70 ? WARN : OK;
    }
}
