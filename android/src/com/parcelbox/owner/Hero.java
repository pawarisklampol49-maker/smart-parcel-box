package com.parcelbox.owner;

import java.util.ArrayList;
import java.util.List;

enum Hero {
    OFFLINE(0xFF343B4A, 0xFF5C6577, R.drawable.ic_plug, "Not connected", "Start listening to see your box"),
    CONNECTING(0xFF243E9E, 0xFF4C72E6, R.drawable.ic_wifi, "Connecting"),
    WAITING(0xFF243E9E, 0xFF4C72E6, R.drawable.ic_lid, "Waiting", "No message from the box yet"),
    ALARM(0xFF99111A, 0xFFEE4545, R.drawable.ic_alert, "Theft alarm", "The box was moved or tilted"),
    UNLOCKED(0xFFA8400A, 0xFFF2761F, R.drawable.ic_unlock, "Unlocked", "Locks again when the lid closes"),
    LOCKED(0xFF0A6F54, 0xFF16B585, R.drawable.ic_lock, "Locked");

    final int from;
    final int to;
    final int icon;
    final String title;
    private final String fixedSubtitle;

    Hero(int from, int to, int icon, String title, String fixedSubtitle) {
        this.from = from;
        this.to = to;
        this.icon = icon;
        this.title = title;
        this.fixedSubtitle = fixedSubtitle;
    }

    Hero(int from, int to, int icon, String title) {
        this(from, to, icon, title, "");
    }

    static Hero of(String status, int locked, int alarm) {
        if (status.equals("Stopped")) return OFFLINE;
        if (!status.equals("Connected")) return CONNECTING;
        if (alarm == 1) return ALARM;
        if (locked < 0) return WAITING;
        return locked == 1 ? LOCKED : UNLOCKED;
    }

    String subtitle(String status, int lid, int inside) {
        switch (this) {
            case CONNECTING:
                return status;
            case LOCKED:
                return lockedSubtitle(lid, inside);
            case UNLOCKED:
                return inside < 0 ? fixedSubtitle : inside == 1 ? "Locks when the lid closes" : "Empty, stays unlocked";
            default:
                return fixedSubtitle;
        }
    }

    private static String lockedSubtitle(int lid, int inside) {
        List<String> parts = new ArrayList<>();
        if (lid >= 0) parts.add(lid == 1 ? "Lid open" : "Lid closed");
        if (inside >= 0) parts.add(inside == 1 ? "Parcel inside" : "No parcel inside");
        return parts.isEmpty() ? "Everything is quiet" : String.join(" · ", parts);
    }
}
