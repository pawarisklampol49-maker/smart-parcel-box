package com.parcelbox.owner;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import org.eclipse.paho.client.mqttv3.MqttAsyncClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

final class State {
    interface Listener { void changed(); }

    static final class Parcel {
        final String ocr;
        final boolean onAllowList;
        final Bitmap photo;

        Parcel(String ocr, boolean onAllowList, Bitmap photo) {
            this.ocr = ocr;
            this.onAllowList = onAllowList;
            this.photo = photo;
        }

        String name() {
            return ocr.isEmpty() ? "Name not readable" : ocr;
        }
    }

    static final class Event {
        final long time;
        final String label;
        final Tone tone;

        Event(long time, String label, Tone tone) {
            this.time = time;
            this.label = label;
            this.tone = tone;
        }
    }

    static final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static volatile String status = "Stopped";
    static volatile Parcel parcel;
    static volatile int locked = -1;
    static volatile int lid = -1;
    static volatile int inside = -1;
    static volatile int near = -1;
    static volatile double tempC = Double.NaN;
    static volatile int alarm = -1;
    static volatile List<Event> events = Collections.emptyList();
    static volatile String face = "";
    static volatile MqttAsyncClient client;

    static void addEvent(String name) {
        addEvent(EventKind.labelOf(name), EventKind.toneOf(name));
    }

    static void addOcrResult(String text, boolean onAllowList) {
        if (text.isEmpty()) {
            addEvent("OCR: no name read", Tone.WARN);
        } else if (onAllowList) {
            addEvent("OCR: " + text + " · on your allow list", Tone.OK);
        } else {
            addEvent("OCR: " + text + " · not on your allow list", Tone.WARN);
        }
    }

    private static void addEvent(String label, Tone tone) {
        List<Event> next = new ArrayList<>(events);
        next.add(0, new Event(System.currentTimeMillis(), label, tone));
        events = next.subList(0, Math.min(next.size(), 10));
    }

    static void changed() {
        MAIN.post(() -> { for (Listener l : listeners) l.changed(); });
    }

    private State() {}
}
