package com.parcelbox.owner;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import org.eclipse.paho.client.mqttv3.MqttAsyncClient;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Process-wide state shared by MqttService (writer) and MainActivity (reader). */
final class State {
    interface Listener { void changed(); }

    static final class Request {
        final long since;
        final String ocr;
        final String caption;
        final Bitmap photo;

        Request(long since, String ocr, String caption, Bitmap photo) {
            this.since = since;
            this.ocr = ocr;
            this.caption = caption;
            this.photo = photo;
        }
    }

    static final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static volatile String status = "Stopped";
    static volatile Request request;
    static volatile int locked = -1;
    static volatile String face = "";
    static volatile String result = "";
    static volatile MqttAsyncClient client;

    static void changed() {
        MAIN.post(() -> { for (Listener l : listeners) l.changed(); });
    }

    private State() {}
}
