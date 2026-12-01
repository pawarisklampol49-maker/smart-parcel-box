package com.parcelbox.owner;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.eclipse.paho.client.mqttv3.MqttException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements State.Listener {
    private static final int REQ_CAMERA = 1;
    private static final int REQ_NOTIFICATIONS = 2;

    private SharedPreferences prefs;
    private Uri captureUri;

    private static final Map<String, String> EVENT_LABELS = new HashMap<>();
    static {
        EVENT_LABELS.put("unlocked", "Unlocked");
        EVENT_LABELS.put("locked", "Locked");
        EVENT_LABELS.put("denied_no_match", "Denied, no match");
        EVENT_LABELS.put("denied_full", "Denied, box full");
        EVENT_LABELS.put("theft_alarm", "Theft alarm");
        EVENT_LABELS.put("vision_timeout", "Vision timeout");
        EVENT_LABELS.put("approval_requested", "Approval requested");
        EVENT_LABELS.put("denied_by_owner", "Denied by owner");
        EVENT_LABELS.put("approval_timeout", "Approval timed out");
        EVENT_LABELS.put("owner_unlocked", "Owner unlocked (face)");
        EVENT_LABELS.put("face_denied", "Face not recognized");
    }

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateCountdown();
            ticker.postDelayed(this, 1000);
        }
    };

    private boolean night;
    private int muted, primary;
    private EditText broker;
    private TextView badge, detail, lock, lid, inside, temp, alarm, face, result, ocr, countdown;
    private ImageView photo;
    private LinearLayout card, events;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (getActionBar() != null) getActionBar().hide();
        prefs = getSharedPreferences(MqttService.PREFS, MODE_PRIVATE);
        if (saved != null && saved.getString("capture") != null) captureUri = Uri.parse(saved.getString("capture"));
        buildUi();
        // After setContentView: installing the window decor resets the status bar appearance.
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        TypedArray bg = obtainStyledAttributes(new int[] {android.R.attr.colorBackground});
        getWindow().setStatusBarColor(bg.getColor(0, Color.WHITE));
        bg.recycle();
        if (!night && Build.VERSION.SDK_INT >= 30) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light, light);
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (captureUri != null) out.putString("capture", captureUri.toString());
    }

    @Override
    protected void onStart() {
        super.onStart();
        State.listeners.add(this);
        changed();
        ticker.post(tick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        State.listeners.remove(this);
        ticker.removeCallbacks(tick);
    }

    private void buildUi() {
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        TypedArray ta = obtainStyledAttributes(new int[] {android.R.attr.textColorSecondary, android.R.attr.textColorPrimary});
        muted = ta.getColor(0, 0xFF888888);
        primary = ta.getColor(1, night ? 0xFFFFFFFF : 0xFF000000);
        ta.recycle();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(header, 22);
        title.setText("Parcel Box");
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        badge = text(header, 14);
        badge.setPadding(dp(12), dp(4), dp(12), dp(4));
        root.addView(header);
        detail = text(root, 14);
        detail.setTextColor(muted);

        card = card(root, pad);
        card.setBackground(box(night ? 0xFF1A2128 : 0xFFFFFFFF, dp(14), dp(2), night ? 0xFF5AA2FF : 0xFF1D6FD8));
        heading(card, "Delivery waiting");
        photo = new ImageView(this);
        photo.setAdjustViewBounds(true);
        photo.setMaxHeight(dp(300));
        card.addView(photo);
        ocr = text(card, 18);
        countdown = text(card, 16);
        countdown.setTextColor(night ? 0xFFF0B252 : 0xFFB26A00);
        LinearLayout answers = new LinearLayout(this);
        button(answers, "Allow", v -> answer(MqttService.ACTION_APPROVE));
        button(answers, "Deny", v -> answer(MqttService.ACTION_DENY));
        card.addView(answers);

        LinearLayout statusCard = card(root, pad);
        statusCard.setBackground(box(night ? 0xFF1A2128 : 0xFFFFFFFF, dp(14), dp(1), night ? 0xFF2C3640 : 0xFFDDE2E8));
        heading(statusCard, "Status");
        LinearLayout r1 = tileRow(statusCard), r2 = tileRow(statusCard), r3 = tileRow(statusCard);
        lock = tile(r1, "Lock");
        lid = tile(r1, "Lid");
        inside = tile(r2, "Parcel inside");
        temp = tile(r2, "Temperature");
        alarm = tile(r3, "Theft alarm");

        LinearLayout eventsCard = card(root, pad);
        eventsCard.setBackground(box(night ? 0xFF1A2128 : 0xFFFFFFFF, dp(14), dp(1), night ? 0xFF2C3640 : 0xFFDDE2E8));
        heading(eventsCard, "Recent events");
        events = new LinearLayout(this);
        events.setOrientation(LinearLayout.VERTICAL);
        eventsCard.addView(events);

        result = text(root, 16);

        button(root, "Open my box", v -> openCamera());
        face = text(root, 16);

        broker = new EditText(this);
        broker.setHint("Broker IP or IP:port");
        broker.setSingleLine();
        broker.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        broker.setText(prefs.getString(MqttService.PREF_BROKER, ""));
        root.addView(broker);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        button(row, "Start listening", v -> startListening());
        button(row, "Stop", v -> startService(new Intent(this, MqttService.class).setAction(MqttService.ACTION_STOP)));
        root.addView(row);
    }

    private void startListening() {
        prefs.edit().putString(MqttService.PREF_BROKER, broker.getText().toString().trim()).apply();
        startForegroundService(new Intent(this, MqttService.class).setAction(MqttService.ACTION_START));
    }

    private void answer(String action) {
        startService(new Intent(this, MqttService.class).setAction(action));
    }

    @Override
    public void changed() {
        String st = State.status;
        badge.setText(st.equals("Connected") ? "connected" : st.equals("Stopped") ? "stopped" : "reconnecting");
        int c = st.equals("Connected") ? (night ? 0xFF4CC47F : 0xFF1B8A4B) : st.equals("Stopped") ? muted : (night ? 0xFFF0B252 : 0xFFB26A00);
        badge.setTextColor(c);
        badge.setBackground(box(0, dp(20), dp(1), c));
        detail.setText(st);
        detail.setVisibility(st.equals("Connected") || st.equals("Stopped") ? View.GONE : View.VISIBLE);

        lock.setText(State.locked < 0 ? "-" : State.locked == 1 ? "Locked" : "Unlocked");
        lid.setText(State.lid < 0 ? "-" : State.lid == 1 ? "Open" : "Closed");
        inside.setText(State.inside < 0 ? "-" : State.inside == 1 ? "Yes" : "No");
        temp.setText(Double.isNaN(State.tempC) ? "-" : String.format(Locale.ROOT, "%.1f \u00B0C", State.tempC));
        alarm.setText(State.alarm < 0 ? "-" : State.alarm == 1 ? "ALARM" : "Off");
        alarm.setTextColor(State.alarm == 1 ? (night ? 0xFFFF7468 : 0xFFC9362B) : primary);

        events.removeAllViews();
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);
        for (State.Event e : State.events) {
            LinearLayout line = new LinearLayout(this);
            TextView time = text(line, 14);
            time.setText(fmt.format(e.time));
            time.setTextColor(muted);
            time.setPadding(0, dp(4), dp(12), dp(4));
            TextView label = text(line, 14);
            label.setText(EVENT_LABELS.getOrDefault(e.name, e.name));
            label.setPadding(0, dp(4), 0, dp(4));
            events.addView(line);
        }
        if (State.events.isEmpty()) {
            TextView none = text(events, 14);
            none.setText("No events yet");
            none.setTextColor(muted);
        }

        State.Request r = State.request;
        card.setVisibility(r == null ? View.GONE : View.VISIBLE);
        if (r != null) {
            photo.setVisibility(r.photo == null ? View.GONE : View.VISIBLE);
            photo.setImageBitmap(r.photo);
            ocr.setText(r.ocr.isEmpty() ? r.caption : r.ocr);
            updateCountdown();
        }
        result.setText(State.result);
        result.setVisibility(State.result.isEmpty() ? View.GONE : View.VISIBLE);
        face.setText(State.face);
        face.setVisibility(State.face.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void updateCountdown() {
        State.Request r = State.request;
        if (r == null) return;
        long left = Math.max(0, (r.deadline - System.currentTimeMillis() + 999) / 1000);
        countdown.setText(left + " s left to answer");
    }

    private void openCamera() {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "parcelbox-selfie.jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ParcelBox");
        captureUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (captureUri == null) return;
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, captureUri)
                .putExtra("android.intent.extras.CAMERA_FACING", 1);
        try {
            startActivityForResult(i, REQ_CAMERA);
        } catch (RuntimeException e) {
            getContentResolver().delete(captureUri, null, null);
            captureUri = null;
            State.face = "No camera app found";
            changed();
        }
    }

    @Override
    protected void onActivityResult(int req, int resultCode, Intent data) {
        if (req != REQ_CAMERA || captureUri == null) return;
        Uri uri = captureUri;
        captureUri = null;
        if (resultCode != RESULT_OK) {
            getContentResolver().delete(uri, null, null);
            return;
        }
        State.face = "Checking your face...";
        changed();
        new Thread(() -> sendSelfie(uri)).start();
    }

    private void sendSelfie(Uri uri) {
        ContentResolver cr = getContentResolver();
        String error = null;
        try (InputStream in = cr.openInputStream(uri)) {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) raw.write(buf, 0, n);
            Bitmap b = Img.decodeUpright(raw.toByteArray(), 800);
            if (b == null) {
                error = "Could not read the photo";
            } else if (State.client == null) {
                error = "Not connected to the box";
            } else {
                State.client.publish(MqttService.TOPIC_FACE_IN, Img.jpeg(b, 85), 1, false);
            }
        } catch (IOException | MqttException e) {
            error = "Could not send the photo";
        } finally {
            cr.delete(uri, null, null);
        }
        if (error != null) State.face = error;
        State.changed();
    }

    private LinearLayout card(ViewGroup parent, int pad) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        parent.addView(c, lp);
        return c;
    }

    private GradientDrawable box(int fill, int radius, int stroke, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        d.setStroke(stroke, strokeColor);
        return d;
    }

    private void heading(ViewGroup parent, String label) {
        TextView t = text(parent, 12);
        t.setText(label.toUpperCase(Locale.ROOT));
        t.setTextColor(muted);
        t.setLetterSpacing(0.06f);
    }

    private LinearLayout tileRow(ViewGroup parent) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private TextView tile(LinearLayout row, String label) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setBackground(box(night ? 0xFF0F1419 : 0xFFF4F6F9, dp(10), 0, 0));
        TextView value = text(t, 20);
        value.setTypeface(null, Typeface.BOLD);
        value.setPadding(0, 0, 0, 0);
        TextView caption = text(t, 12);
        caption.setText(label);
        caption.setTextColor(muted);
        caption.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(t, lp);
        return value;
    }

    private TextView text(ViewGroup parent, int sp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(primary);
        t.setPadding(0, dp(8), 0, dp(8));
        parent.addView(t);
        return t;
    }

    private Button button(ViewGroup parent, String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(l);
        parent.addView(b, parent instanceof LinearLayout && ((LinearLayout) parent).getOrientation() == LinearLayout.HORIZONTAL
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
