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

    static final class Request {
        final long since;
        final String ocr;
        final String caption;
        final Bitmap photo;
        final long received;
        final long deadline;

        Request(long since, String ocr, String caption, Bitmap photo, long received, long deadline) {
            this.since = since;
            this.ocr = ocr;
            this.caption = caption;
            this.photo = photo;
            this.received = received;
            this.deadline = deadline;
        }
    }

    static final class Event {
        final long time;
        final String name;

        Event(long time, String name) {
            this.time = time;
            this.name = name;
        }
    }

    static final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static volatile String status = "Stopped";
    static volatile Request request;
    static volatile int locked = -1;
    static volatile int lid = -1;
    static volatile int inside = -1;
    static volatile double tempC = Double.NaN;
    static volatile double fillPct = Double.NaN;
    static volatile int alarm = -1;
    static volatile List<Event> events = Collections.emptyList();
    static volatile String face = "";
    static volatile String result = "";
    static volatile MqttAsyncClient client;

    static void addEvent(String name) {
        List<Event> next = new ArrayList<>(events);
        next.add(0, new Event(System.currentTimeMillis(), name));
        events = next.subList(0, Math.min(next.size(), 10));
    }

    static void changed() {
        MAIN.post(() -> { for (Listener l : listeners) l.changed(); });
    }

    private State() {}
}
