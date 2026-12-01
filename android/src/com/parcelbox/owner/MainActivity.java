package com.parcelbox.owner;

import android.Manifest;
import android.animation.LayoutTransition;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.eclipse.paho.client.mqttv3.MqttException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements State.Listener {
    private static final int REQ_CAMERA = 1;
    private static final int REQ_NOTIFICATIONS = 2;
    private static final String FACE_MATCHED = "Face matched, box unlocked";
    private static final String FACE_CHECKING = "Checking your face...";

    private SharedPreferences prefs;
    private Uri captureUri;
    private Ui ui;

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            delivery.tick();
            ticker.postDelayed(this, 1000);
        }
    };

    private LinearLayout root, events, open, connForm, connRow;
    private LayoutTransition transition;
    private TextView chip, result, face, listeningTo;
    private GradientDrawable chipDot;
    private HeroView hero;
    private DeliveryCard delivery;
    private Tile lid, inside, temp, alarm;
    private EditText broker;
    private List<View> runningOrder, stoppedOrder;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences(MqttService.PREFS, MODE_PRIVATE);
        if (saved != null && saved.getString("capture") != null) captureUri = Uri.parse(saved.getString("capture"));
        ui = new Ui(this);
        buildUi();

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
        hero.stopAnimations();
        delivery.stopAnimations();
    }

    private void buildUi() {
        root = ui.column();
        root.setPadding(ui.dp(20), 0, ui.dp(20), ui.dp(26));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout header = ui.row();
        TextView title = ui.text(28, R.color.text, 700);
        title.setText("Parcel Box");
        title.setLetterSpacing(-0.014f);
        header.addView(title, ui.weight(0));
        chip = ui.text(13, R.color.neutral, 600);
        chip.setPadding(ui.dp(12), ui.dp(7), ui.dp(12), ui.dp(7));
        chipDot = new GradientDrawable();
        chipDot.setShape(GradientDrawable.OVAL);
        chipDot.setSize(ui.dp(8), ui.dp(8));
        chip.setCompoundDrawablesRelativeWithIntrinsicBounds(chipDot, null, null, null);
        chip.setCompoundDrawablePadding(ui.dp(7));
        header.addView(chip);
        header.setLayoutParams(ui.lp(Ui.MATCH, ui.dp(48), 4));

        hero = new HeroView(ui);
        hero.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP, 10));

        delivery = new DeliveryCard(ui, this::answer);
        delivery.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP, 14));

        result = banner();
        face = banner();

        open = ui.row();
        open.setGravity(Gravity.CENTER);
        open.setMinimumHeight(ui.dp(56));
        open.setBackground(ui.ripple(ui.round(R.color.btn, 18)));
        open.setOnClickListener(v -> openCamera());
        open.addView(ui.icon(R.drawable.ic_face, R.color.btn_text), ui.lp(ui.dp(22), ui.dp(22)));
        TextView openText = ui.text(16, R.color.btn_text, 600);
        openText.setText("Open my box");
        LinearLayout.LayoutParams op = ui.lp(Ui.WRAP, Ui.WRAP);
        op.leftMargin = ui.dp(10);
        open.addView(openText, op);
        open.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP, 14));

        LinearLayout grid = ui.column();
        lid = new Tile(ui, "Lid");
        inside = new Tile(ui, "Parcel inside");
        temp = new Tile(ui, "Temperature");
        alarm = new Tile(ui, "Theft alarm");
        grid.addView(tileRow(lid, inside, 0));
        grid.addView(tileRow(temp, alarm, 12));
        grid.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP));

        events = ui.column();
        events.setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(6));
        events.setBackground(ui.round(R.color.surface, 20, R.color.line));
        events.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP));

        View conn = connectionCard();
        View statusLabel = sectionLabel("STATUS"), activityLabel = sectionLabel("RECENT ACTIVITY");
        View connLabel = sectionLabel("CONNECTION");
        runningOrder = List.of(header, hero, delivery, result, open, face,
                statusLabel, grid, activityLabel, events, connLabel, conn);
        stoppedOrder = List.of(header, hero, connLabel, conn, open, result, face,
                statusLabel, grid, activityLabel, events);

        transition = new LayoutTransition();
    }

    private TextView banner() {
        TextView t = ui.text(14, R.color.neutral, 500);
        t.setPadding(ui.dp(14), ui.dp(11), ui.dp(14), ui.dp(11));
        t.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP, 10));
        return t;
    }

    private View sectionLabel(String s) {
        TextView t = ui.label(s);
        t.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        LinearLayout.LayoutParams p = ui.lp(Ui.MATCH, Ui.WRAP, 22);
        p.bottomMargin = ui.dp(10);
        t.setLayoutParams(p);
        return t;
    }

    private LinearLayout tileRow(Tile a, Tile b, float top) {
        LinearLayout r = ui.row();
        r.setGravity(Gravity.NO_GRAVITY);
        r.addView(a, ui.weight(0));
        LinearLayout.LayoutParams bp = ui.weight(0);
        bp.leftMargin = ui.dp(12);
        r.addView(b, bp);
        r.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP, top));
        return r;
    }

    private View connectionCard() {
        LinearLayout card = ui.column();
        int pad = ui.dp(16);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(ui.round(R.color.surface, 20, R.color.line));
        card.setLayoutParams(ui.lp(Ui.MATCH, Ui.WRAP));

        connForm = ui.column();
        TextView hint = ui.text(13, R.color.text2, 400);
        hint.setText("Type the IP address of the laptop that runs the server. The phone must be on the same hotspot.");
        hint.setLineHeight(ui.dp(18));
        hint.setPadding(ui.dp(2), 0, ui.dp(2), 0);
        connForm.addView(hint);
        broker = new EditText(this);
        broker.setTextSize(16);
        broker.setTextColor(ui.color(R.color.text));
        broker.setHintTextColor(ui.color(R.color.text2));
        broker.setHint("Laptop IP, for example 192.168.1.50");
        broker.setSingleLine();
        broker.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        broker.setImeOptions(EditorInfo.IME_ACTION_GO);
        broker.setOnEditorActionListener((v, action, e) -> {
            // A hardware Enter calls this on key down and again on key up.
            if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) startListening();
            return true;
        });
        broker.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        broker.setBackground(ui.round(R.color.field, 14, R.color.line));
        broker.setText(prefs.getString(MqttService.PREF_BROKER, ""));
        connForm.addView(broker, ui.lp(Ui.MATCH, ui.dp(50), 12));
        connForm.addView(ui.button("Start listening", 50, 16, 15, R.color.btn, R.color.btn_text, v -> startListening()),
                ui.lp(Ui.MATCH, Ui.WRAP, 12));
        card.addView(connForm);

        connRow = ui.row();
        LinearLayout words = ui.column();
        TextView small = ui.text(13, R.color.text2, 400);
        small.setText("Listening to");
        words.addView(small);
        listeningTo = ui.text(15, R.color.text, 400);
        words.addView(listeningTo, ui.lp(Ui.MATCH, Ui.WRAP, 3));
        connRow.addView(words, ui.weight(0));
        TextView stop = ui.text(14, R.color.alert, 600);
        stop.setText("Stop");
        stop.setGravity(Gravity.CENTER);
        stop.setMinHeight(ui.dp(48));
        stop.setBackground(ui.pill(R.color.alert_soft, 12, 6.5f));
        stop.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        stop.setOnClickListener(v -> startService(new Intent(this, MqttService.class).setAction(MqttService.ACTION_STOP)));
        connRow.addView(stop);
        // The 48 dp Stop target is taller than its pill, so pull the row in to keep the card's 16 dp look.
        LinearLayout.LayoutParams rp = ui.lp(Ui.MATCH, Ui.WRAP, -6);
        rp.bottomMargin = ui.dp(-6);
        card.addView(connRow, rp);
        return card;
    }

    private void startListening() {
        prefs.edit().putString(MqttService.PREF_BROKER, broker.getText().toString().trim()).apply();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(broker.getWindowToken(), 0);
        broker.clearFocus();
        startForegroundService(new Intent(this, MqttService.class).setAction(MqttService.ACTION_START));
    }

    private void answer(String action) {
        startService(new Intent(this, MqttService.class).setAction(action));
    }

    @Override
    public void changed() {
        String st = State.status;
        boolean running = !st.equals("Stopped");
        boolean live = st.equals("Connected");
        arrange(running ? runningOrder : stoppedOrder);

        Tone chipTone = live ? Tone.OK : running ? Tone.WARN : Tone.NONE;
        chip.setText(live ? "Live" : running ? "Connecting" : "Offline");
        chip.setTextColor(ui.color(chipTone.fg));
        chipDot.setColor(ui.color(chipTone.fg));
        chip.setBackground(ui.round(chipTone.soft, 999));

        State.Request r = State.request;
        Hero h = Hero.of(st, State.locked, State.alarm);
        hero.bind(h, h.subtitle(st, r != null, State.lid, State.inside));
        delivery.setVisibility(r == null ? View.GONE : View.VISIBLE);
        if (r != null) delivery.bind(r);

        showBanner(result, State.result, Tone.NONE);
        String f = State.face;
        showBanner(face, f, f.equals(FACE_MATCHED) ? Tone.OK : f.equals(FACE_CHECKING) ? Tone.NONE : Tone.ALERT);
        open.setEnabled(live);
        open.setAlpha(live ? 1f : 0.4f);

        lid.bind(State.lid < 0 ? "-" : State.lid == 1 ? "Open" : "Closed",
                State.lid < 0 ? Tone.NONE : State.lid == 1 ? Tone.WARN : Tone.OK,
                State.lid == 1 ? R.drawable.ic_lidopen : R.drawable.ic_lid);
        inside.bind(State.inside < 0 ? "-" : State.inside == 1 ? "Yes" : "No",
                State.inside == 1 ? Tone.INFO : Tone.NONE, R.drawable.ic_parcel);
        temp.bind(Double.isNaN(State.tempC) ? "-" : String.format(Locale.ROOT, "%.1f °C", State.tempC),
                Tone.NONE, R.drawable.ic_temp);
        alarm.bind(State.alarm < 0 ? "-" : State.alarm == 1 ? "ALARM" : "Quiet",
                State.alarm < 0 ? Tone.NONE : State.alarm == 1 ? Tone.ALERT : Tone.OK,
                State.alarm == 1 ? R.drawable.ic_alert : R.drawable.ic_shield);

        showEvents(State.events);
        connForm.setVisibility(running ? View.GONE : View.VISIBLE);
        connRow.setVisibility(running ? View.VISIBLE : View.GONE);
        listeningTo.setText(prefs.getString(MqttService.PREF_BROKER, ""));
    }

    /** Puts the sections in the order for the current mode. Reordering skips the layout animation. */
    private void arrange(List<View> order) {
        boolean same = root.getChildCount() == order.size();
        for (int i = 0; same && i < order.size(); i++) same = root.getChildAt(i) == order.get(i);
        if (same) return;
        root.setLayoutTransition(null);
        root.removeAllViews();
        for (View v : order) root.addView(v);
        root.setLayoutTransition(transition);
    }

    private void showBanner(TextView t, String text, Tone tone) {
        t.setText(text);
        t.setTextColor(ui.color(tone.fg));
        t.setBackground(ui.round(tone.soft, 14));
        t.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showEvents(List<State.Event> list) {
        events.removeAllViews();
        if (list.isEmpty()) {
            TextView none = ui.text(15, R.color.text2, 400);
            none.setText("No activity yet");
            none.setGravity(Gravity.CENTER_VERTICAL);
            events.addView(none, ui.lp(Ui.MATCH, ui.dp(46)));
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);
        for (int i = 0; i < list.size(); i++) {
            State.Event e = list.get(i);
            EventKind k = EventKind.of(e.name);
            Tone tone = k == null ? Tone.NONE : k.tone;
            FrameLayout line = new FrameLayout(this);
            if (list.size() > 1) {
                View rail = new View(this);
                rail.setBackgroundColor(ui.color(R.color.line));
                int top = i == 0 ? ui.dp(23) : 0, bottom = i == list.size() - 1 ? ui.dp(23) : ui.dp(46);
                FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(ui.dp(1), bottom - top);
                rp.topMargin = top;
                rp.leftMargin = ui.dp(4.5f);
                line.addView(rail, rp);
            }
            LinearLayout content = ui.row();
            View dot = new View(this);
            dot.setBackground(ui.oval(tone.fg));
            content.addView(dot, ui.lp(ui.dp(10), ui.dp(10)));
            TextView label = ui.text(15, R.color.text, 400);
            label.setText(k == null ? e.name : k.label);
            LinearLayout.LayoutParams lp = ui.weight(0);
            lp.leftMargin = ui.dp(12);
            content.addView(label, lp);
            TextView time = ui.text(13, R.color.text2, 400);
            time.setFontFeatureSettings("tnum");
            time.setText(fmt.format(e.time));
            content.addView(time);
            line.addView(content, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            events.addView(line, ui.lp(Ui.MATCH, ui.dp(46)));
        }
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
        State.face = FACE_CHECKING;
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
}
