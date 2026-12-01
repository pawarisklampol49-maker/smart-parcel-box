package com.parcelbox.owner;

import java.util.Locale;

enum EventKind {
    PARCEL_ARRIVED("Parcel arrived", Tone.INFO),
    VISION_TIMEOUT("Name not read in time", Tone.WARN),
    LOCKED("Locked", Tone.OK),
    OWNER_UNLOCKED("Owner unlocked (face)", Tone.OK),
    FACE_DENIED("Face not recognized", Tone.ALERT),
    UNLOCKED("Unlocked, box empty", Tone.NONE),
    EMPTIED("Parcel taken out", Tone.NONE),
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
