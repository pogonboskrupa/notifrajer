package ba.spd.nedim;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Nativne obavijesti: prikvačeni rokovi ostaju u traci (ongoing), alarmi se zakazuju preko AlarmManager-a
 * i obnavljaju nakon restarta telefona. Stanje je u SharedPreferences jer JS (WebView) ne radi kad je aplikacija zatvorena.
 */
final class Notifs {
    static final String CH_PIN = "pin", CH_ALARM = "alarm";
    static final String ACT_ALARM = "ba.spd.nedim.ALARM", ACT_CMD = "ba.spd.nedim.CMD";
    private static final String PREFS = "notifs", K_ITEMS = "items", K_CMDS = "cmds", K_FIRED = "fired";
    private static final long SNOOZE_MS = 3600_000L;

    private Notifs() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    private static NotificationManager nm(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

    private static JSONArray load(Context c) {
        try { return new JSONArray(prefs(c).getString(K_ITEMS, "[]")); } catch (JSONException e) { return new JSONArray(); }
    }

    private static void save(Context c, JSONArray a) { prefs(c).edit().putString(K_ITEMS, a.toString()).apply(); }

    private static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager m = nm(c);
        m.createNotificationChannel(new NotificationChannel(CH_PIN, "Prikvačeni rokovi", NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel(CH_ALARM, "Alarmi", NotificationManager.IMPORTANCE_HIGH));
    }

    /** Poziva JS: [{id,title,text,pin,at}]. Ono što je nestalo iz liste uklanja se iz trake i rasporeda. */
    static void sync(Context c, String json) {
        JSONArray neu;
        try { neu = new JSONArray(json); } catch (JSONException e) { return; }
        JSONArray old = load(c);
        for (int i = 0; i < old.length(); i++) {
            String id = old.optJSONObject(i).optString("id");
            if (!has(neu, id)) cancel(c, id);
        }
        save(c, neu);
        apply(c, false);
    }

    private static boolean has(JSONArray a, String id) {
        for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) return true;
        return false;
    }

    /** missed=true (nakon restarta): alarmi čije je vrijeme prošlo dok je telefon bio ugašen javljaju se odmah. */
    static void apply(Context c, boolean missed) {
        channels(c);
        JSONArray a = load(c);
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            String id = o.optString("id");
            if (o.optBoolean("pin")) postPinned(c, o);
            else nm(c).cancel("pin:" + id, 0);
            long at = o.optLong("at");
            if (at > now) schedule(c, id, at);
            else if (missed && at > 0 && !isFired(c, id, at)) fire(c, id);
        }
    }

    private static void cancel(Context c, String id) {
        nm(c).cancel("pin:" + id, 0);
        nm(c).cancel("alarm:" + id, 0);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(alarmPi(c, id));
    }

    private static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent alarmPi(Context c, String id) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACT_ALARM).setData(Uri.parse("spd://alarm/" + Uri.encode(id))).putExtra("id", id);
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent cmdPi(Context c, String cmd, String id) {
        Intent i = new Intent(c, ActionReceiver.class).setAction(ACT_CMD).setData(Uri.parse("spd://" + cmd + "/" + Uri.encode(id)))
                .putExtra("cmd", cmd).putExtra("id", id);
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Notification.Action action(Context c, String label, String cmd, String id) {
        return new Notification.Action.Builder(0, label, cmdPi(c, cmd, id)).build();
    }

    private static Notification.Builder builder(Context c, String ch) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
    }

    private static void postPinned(Context c, JSONObject o) {
        String id = o.optString("id");
        Notification n = builder(c, CH_PIN).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(o.optString("title")).setContentText(o.optString("text"))
                .setStyle(new Notification.BigTextStyle().bigText(o.optString("text")))
                .setOngoing(true).setShowWhen(false).setContentIntent(open(c))
                // Android 14+ dopušta odbacivanje trajnih obavijesti; prikvačeni rok se odmah vraća.
                .setDeleteIntent(cmdPi(c, "repost", id))
                .addAction(action(c, "Završeno", "done", id)).build();
        nm(c).notify("pin:" + id, 0, n);
    }

    private static void schedule(Context c, String id, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = alarmPi(c, id);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    private static boolean isFired(Context c, String id, long at) {
        return prefs(c).getString(K_FIRED, "").contains("\n" + id + "|" + at + "\n");
    }

    static void fire(Context c, String id) {
        channels(c);
        JSONArray a = load(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (!id.equals(o.optString("id"))) continue;
            long at = o.optLong("at");
            if (at <= 0 || isFired(c, id, at)) return;
            String f = prefs(c).getString(K_FIRED, "");
            if (f.length() > 4000) f = "";
            prefs(c).edit().putString(K_FIRED, (f.isEmpty() ? "\n" : f) + id + "|" + at + "\n").apply();
            Notification n = builder(c, CH_ALARM).setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("🔔 " + o.optString("title")).setContentText(o.optString("text"))
                    .setStyle(new Notification.BigTextStyle().bigText(o.optString("text")))
                    .setAutoCancel(true).setContentIntent(open(c)).setPriority(Notification.PRIORITY_HIGH)
                    .addAction(action(c, "Potvrdi", "ack", id)).addAction(action(c, "Odgodi 1h", "snooze", id)).build();
            nm(c).notify("alarm:" + id, 0, n);
            return;
        }
    }

    /** Dugme na obavijesti: odmah primijeni lokalno (radi i kad je aplikacija zatvorena), a JS preuzme naredbu pri otvaranju. */
    static void command(Context c, String cmd, String id) {
        if ("repost".equals(cmd)) {
            JSONArray items = load(c);
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.optJSONObject(i);
                if (id.equals(o.optString("id")) && o.optBoolean("pin")) postPinned(c, o);
            }
            return;
        }
        long ts = System.currentTimeMillis() + SNOOZE_MS;
        JSONArray a = load(c), out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (!id.equals(o.optString("id"))) { out.put(o); continue; }
            try {
                if ("done".equals(cmd)) continue; // ukloni iz liste
                o.put("at", "snooze".equals(cmd) ? ts : 0);
            } catch (JSONException ignore) { }
            out.put(o);
        }
        save(c, out);
        nm(c).cancel("alarm:" + id, 0);
        if ("done".equals(cmd)) cancel(c, id);
        else if ("snooze".equals(cmd)) schedule(c, id, ts);
        SharedPreferences p = prefs(c);
        p.edit().putString(K_CMDS, p.getString(K_CMDS, "") + cmd + "|" + id + "|" + ts + "\n").apply();
    }

    /** Naredbe koje JS još nije primijenio; čita se i briše. */
    static String takeCommands(Context c) {
        SharedPreferences p = prefs(c);
        String s = p.getString(K_CMDS, "");
        if (!s.isEmpty()) p.edit().remove(K_CMDS).apply();
        return s;
    }
}
