package com.parcelbox.owner;

import java.util.Locale;

/** Gateway event names (parcelbox/gw/event) with their label and tone. The docs quote these labels. */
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

    final String label;
    final Tone tone;

    EventKind(String label, Tone tone) {
        this.label = label;
        this.tone = tone;
    }

    /** Null for an event name this app version does not know. */
    static EventKind of(String name) {
        try {
            return valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
