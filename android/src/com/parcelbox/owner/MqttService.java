package com.parcelbox.owner;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Base64;

import org.eclipse.paho.client.mqttv3.IMqttActionListener;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class MqttService extends Service implements MqttCallbackExtended {
    static final String ACTION_START = "com.parcelbox.owner.START";
    static final String ACTION_STOP = "com.parcelbox.owner.STOP";
    static final String ACTION_APPROVE = "com.parcelbox.owner.APPROVE";
    static final String ACTION_DENY = "com.parcelbox.owner.DENY";
    static final String PREFS = "parcelbox";
    static final String PREF_BROKER = "broker";
    static final String TOPIC_FACE_IN = "parcelbox/owner/face";

    private static final String T_APPROVAL = "parcelbox/gw/approval";
    private static final String T_APPROVE_CMD = "parcelbox/cmd/approve";
    private static final String T_LOCK = "parcelbox/node/lock";
    private static final String T_LID = "parcelbox/node/lid";
    private static final String T_INSIDE = "parcelbox/node/inside";
    private static final String T_TRACKING = "parcelbox/node/tracking";
    private static final String T_ENV = "parcelbox/node/env";
    private static final String T_FILL = "parcelbox/node/fill";
    private static final String T_MOTION = "parcelbox/gw/motion";
    private static final String T_EVENT = "parcelbox/gw/event";
    private static final String T_FACE_OUT = "parcelbox/vision/face";

    private static final String CH_LISTEN = "listen";
    private static final String CH_ALERT = "alert";
    private static final int ID_FOREGROUND = 1;
    private static final int ID_ALERT = 2;
    private static final int ID_RESULT = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MqttConnectOptions options;
    private NotificationManager nm;
    private long lastSince = -1;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        nm = getSystemService(NotificationManager.class);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // A null intent means the system restarted a killed service.
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_APPROVE.equals(action) || ACTION_DENY.equals(action)) {
            if (State.client == null) {
                stopSelf();
            } else {
                publishAnswer(ACTION_APPROVE.equals(action) ? "approve" : "deny");
            }
            return START_STICKY;
        }

        nm.createNotificationChannel(new NotificationChannel(CH_LISTEN, "Listening", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CH_ALERT, "Delivery alerts", NotificationManager.IMPORTANCE_HIGH));
        Notification n = new Notification.Builder(this, CH_LISTEN)
                .setSmallIcon(R.drawable.ic_stat_box)
                .setColor(getColor(R.color.notification_accent))
                .setContentTitle("Parcel Box")
                .setContentText("Listening for deliveries")
                .setContentIntent(openApp())
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_FOREGROUND, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
        } else {
            startForeground(ID_FOREGROUND, n);
        }

        if (State.client == null) startClient();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        MqttAsyncClient c = State.client;
        State.client = null;
        State.status = "Stopped";
        State.request = null;
        State.changed();
        nm.cancel(ID_ALERT);
        if (c != null) {
            new Thread(() -> {
                try { c.disconnect().waitForCompletion(2000); } catch (MqttException ignored) { }
                try { c.close(); } catch (MqttException ignored) { }
            }).start();
        }
    }

    private void startClient() {
        String broker = getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_BROKER, "");
        String hostPort = broker.contains(":") ? broker : broker + ":1883";
        try {
            MqttAsyncClient c = new MqttAsyncClient("tcp://" + hostPort,
                    "parcelbox-owner-" + UUID.randomUUID().toString().substring(0, 8), new MemoryPersistence());
            c.setCallback(this);
            options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(10);
            options.setKeepAliveInterval(30);
            State.client = c;
            connect();
        } catch (MqttException | IllegalArgumentException e) {
            State.status = "Bad broker address";
            State.changed();
        }
    }

    private void connect() {
        MqttAsyncClient c = State.client;
        if (c == null) return;
        State.status = "Connecting...";
        State.changed();
        try {
            c.connect(options, null, new IMqttActionListener() {
                @Override public void onSuccess(IMqttToken t) { }

                // Paho auto-reconnect only starts after a first successful connect, so retry the first one here.
                @Override public void onFailure(IMqttToken t, Throwable e) {
                    State.status = "Cannot reach the broker, retrying";
                    State.changed();
                    handler.postDelayed(MqttService.this::connect, 3000);
                }
            });
        } catch (MqttException e) {
            handler.postDelayed(this::connect, 3000);
        }
    }

    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        State.status = "Connected";
        State.changed();
        try {
            State.client.subscribe(
                    new String[] {T_APPROVAL, T_LOCK, T_FACE_OUT, T_LID, T_INSIDE, T_TRACKING, T_ENV, T_FILL, T_MOTION, T_EVENT},
                    new int[] {1, 1, 1, 1, 1, 1, 1, 1, 1, 1});
        } catch (MqttException e) {
            State.status = "Subscribe failed";
            State.changed();
        }
    }

    @Override
    public void connectionLost(Throwable cause) {
        State.status = "Reconnecting...";
        State.changed();
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) { }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        JSONObject o;
        try {
            o = new JSONObject(new String(message.getPayload(), StandardCharsets.UTF_8));
        } catch (JSONException e) {
            return;
        }
        switch (topic) {
            case T_APPROVAL:
                onApproval(o, message.isRetained());
                break;
            case T_LOCK:
                State.locked = o.optInt("locked", -1);
                break;
            case T_LID:
                State.lid = o.optInt("open", -1);
                break;
            case T_INSIDE:
            case T_TRACKING:
                State.inside = o.optInt("present", -1);
                break;
            case T_ENV:
                State.tempC = o.optDouble("temp_c", Double.NaN);
                break;
            case T_FILL:
                State.fillPct = o.optDouble("fill_pct", Double.NaN);
                break;
            case T_MOTION:
                State.alarm = o.optInt("alarm", -1);
                break;
            case T_EVENT:
                String name = o.optString("event");
                if (!name.isEmpty()) State.addEvent(name);
                break;
            case T_FACE_OUT:
                State.face = o.optInt("match") == 1 ? "Face matched, box unlocked" : "Face not recognized";
                break;
        }
        State.changed();
    }

    private void onApproval(JSONObject o, boolean retained) {
        if (o.optInt("pending") == 1) {
            long since = o.optLong("since");
            // The retained message replays on every reconnect, so only a new `since` is a new request.
            if (since == lastSince) return;
            lastSince = since;
            Bitmap photo = null;
            String b64 = o.optString("photo");
            if (!b64.isEmpty()) photo = Img.decodeUpright(Base64.decode(b64, Base64.DEFAULT), 1024);
            // The Pi clock can be minutes off, so count from when the phone received it.
            long now = System.currentTimeMillis();
            State.Request r = new State.Request(since, o.optString("ocr_text"), o.optString("caption"), photo,
                    now, now + o.optInt("timeout_s", 30) * 1000L);
            State.request = r;
            State.result = "";
            postAlert(r);
            return;
        }
        State.request = null;
        nm.cancel(ID_ALERT);
        if (retained) return;
        String text = resultText(o.optString("result"));
        if (text == null) return;
        State.result = text;
        nm.notify(ID_RESULT, new Notification.Builder(this, CH_LISTEN)
                .setSmallIcon(R.drawable.ic_stat_box)
                .setColor(getColor(R.color.notification_accent))
                .setContentTitle("Parcel Box")
                .setContentText(text)
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .setTimeoutAfter(15000)
                .build());
    }

    private static String resultText(String result) {
        switch (result) {
            case "approved": return "Opened";
            case "denied": return "Kept locked";
            case "timeout": return "No answer, kept locked";
            case "full": return "Box is full";
            default: return null;
        }
    }

    private void postAlert(State.Request r) {
        String text = !r.ocr.isEmpty() ? r.ocr : !r.caption.isEmpty() ? r.caption : "A name not on your list";
        Notification.Builder b = new Notification.Builder(this, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_box)
                .setColor(getColor(R.color.notification_accent))
                .setContentTitle("Delivery waiting")
                .setContentText(text)
                .setContentIntent(openApp())
                .addAction(new Notification.Action.Builder(null, "Allow", answerIntent(ACTION_APPROVE)).build())
                .addAction(new Notification.Action.Builder(null, "Deny", answerIntent(ACTION_DENY)).build());
        if (r.photo != null) {
            b.setLargeIcon(r.photo);
            b.setStyle(new Notification.BigPictureStyle().bigPicture(r.photo).bigLargeIcon((Bitmap) null));
        }
        nm.notify(ID_ALERT, b.build());
    }

    private PendingIntent answerIntent(String action) {
        Intent i = new Intent(this, MqttService.class).setAction(action);
        return PendingIntent.getService(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void publishAnswer(String answer) {
        try {
            State.client.publish(T_APPROVE_CMD, answer.getBytes(StandardCharsets.UTF_8), 1, false);
        } catch (MqttException e) {
            State.status = "Answer not sent, check the connection";
            State.changed();
        }
    }
}
