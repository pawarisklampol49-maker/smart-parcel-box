package com.parcelbox.owner;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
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

public class MainActivity extends Activity implements State.Listener {
    private static final int REQ_CAMERA = 1;
    private static final int REQ_NOTIFICATIONS = 2;

    private SharedPreferences prefs;
    private Uri captureUri;

    private EditText broker;
    private TextView status, lock, face, result, ocr;
    private ImageView photo;
    private LinearLayout card;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences(MqttService.PREFS, MODE_PRIVATE);
        if (saved != null && saved.getString("capture") != null) captureUri = Uri.parse(saved.getString("capture"));
        buildUi();

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
        applyLaunchExtras(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        applyLaunchExtras(intent);
    }

    // Lets a script point the app at a broker and start it: am start --es broker HOST:PORT --ez listen true
    private void applyLaunchExtras(Intent i) {
        if (i.hasExtra("broker")) broker.setText(i.getStringExtra("broker"));
        if (i.getBooleanExtra("listen", false)) startListening();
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
    }

    @Override
    protected void onStop() {
        super.onStop();
        State.listeners.remove(this);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = text(root, 22);
        title.setText("Parcel Box");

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

        status = text(root, 16);
        lock = text(root, 16);

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(pad, pad, pad, pad);
        text(card, 18).setText("Delivery waiting");
        photo = new ImageView(this);
        photo.setAdjustViewBounds(true);
        photo.setMaxHeight(dp(300));
        card.addView(photo);
        ocr = text(card, 18);
        LinearLayout answers = new LinearLayout(this);
        button(answers, "Allow", v -> answer(MqttService.ACTION_APPROVE));
        button(answers, "Deny", v -> answer(MqttService.ACTION_DENY));
        card.addView(answers);
        root.addView(card);

        result = text(root, 16);

        button(root, "Open my box", v -> openCamera());
        face = text(root, 16);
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
        status.setText("Connection: " + State.status);
        lock.setText("Lock: " + (State.locked < 0 ? "unknown" : State.locked == 1 ? "locked" : "unlocked"));
        State.Request r = State.request;
        card.setVisibility(r == null ? View.GONE : View.VISIBLE);
        if (r != null) {
            photo.setVisibility(r.photo == null ? View.GONE : View.VISIBLE);
            photo.setImageBitmap(r.photo);
            ocr.setText(r.ocr.isEmpty() ? r.caption : r.ocr);
        }
        result.setText(State.result);
        result.setVisibility(State.result.isEmpty() ? View.GONE : View.VISIBLE);
        face.setText(State.face);
        face.setVisibility(State.face.isEmpty() ? View.GONE : View.VISIBLE);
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
            Bitmap b = Img.scaled(raw.toByteArray(), 800);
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

    private TextView text(ViewGroup parent, int sp) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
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
