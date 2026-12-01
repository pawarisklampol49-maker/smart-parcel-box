package com.parcelbox.owner;

enum Tone {
    OK(R.color.ok, R.color.ok_soft),
    WARN(R.color.warn, R.color.warn_soft),
    ALERT(R.color.alert, R.color.alert_soft),
    INFO(R.color.brand, R.color.brand_soft),
    NONE(R.color.neutral, R.color.neutral_soft);

    // shortcut: copies the gateway's default FULL_PCT, read the real threshold over MQTT once the gateway publishes it
    private static final double GATEWAY_DEFAULT_FULL_PCT = 85;
    private static final double NEARLY_FULL_PCT = 70;

    final int fg;
    final int soft;

    Tone(int fg, int soft) {
        this.fg = fg;
        this.soft = soft;
    }

    static Tone ofFill(double pct) {
        if (Double.isNaN(pct)) return NONE;
        return pct >= GATEWAY_DEFAULT_FULL_PCT ? ALERT : pct >= NEARLY_FULL_PCT ? WARN : OK;
    }
}
