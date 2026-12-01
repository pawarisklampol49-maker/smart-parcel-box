package com.parcelbox.owner;

import java.util.Locale;

enum EventKind {
    UNLOCKED("Unlocked", Tone.OK),
    LOCKED("Locked", Tone.OK),
    OWNER_UNLOCKED("Owner unlocked (face)", Tone.OK),
    APPROVAL_REQUESTED("Approval requested", Tone.WARN),
    APPROVAL_TIMEOUT("Approval timed out", Tone.WARN),
    VISION_TIMEOUT("Vision timeout", Tone.WARN),
    DENIED_NO_MATCH("Denied, no match", Tone.ALERT),
    DENIED_FULL("Denied, box full", Tone.ALERT),
    DENIED_BY_OWNER("Denied by owner", Tone.ALERT),
    FACE_DENIED("Face not recognized", Tone.ALERT),
    THEFT_ALARM("Theft alarm", Tone.ALERT);

    private final String label;
    private final Tone tone;

    EventKind(String label, Tone tone) {
        this.label = label;
        this.tone = tone;
    }

    static String labelOf(String name) {
        EventKind k = known(name);
        return k == null ? name : k.label;
    }

    static Tone toneOf(String name) {
        EventKind k = known(name);
        return k == null ? Tone.NONE : k.tone;
    }

    private static EventKind known(String name) {
        try {
            return valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
