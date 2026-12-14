package ba.spd.nedim;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Widget na početnom ekranu: današnja šihta i najbliži rokovi. Podatke šalje aplikacija (Widget.save). */
public class Widget extends AppWidgetProvider {
    private static final String PREF = "widget";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        RemoteViews v = build(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    /** Sprema najnovije stanje iz aplikacije i osvježi sve postavljene widgete. */
    public static void save(Context c, String json) {
        c.getSharedPreferences(PREF, 0).edit().putString("d", json).apply();
        refresh(c);
    }

    public static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class));
        if (ids.length == 0) return;
        RemoteViews v = build(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    private static int id(Context c, String name) {
        return c.getResources().getIdentifier(name, "id", c.getPackageName());
    }

    private static RemoteViews build(Context c) {
        int layout = c.getResources().getIdentifier("widget", "layout", c.getPackageName());
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        Date now = new Date();
        String danas = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now);
        v.setTextViewText(id(c, "tv_title"), "ŠPD Nedim · " + new SimpleDateFormat("EEE, dd.MM.yyyy", new Locale("bs")).format(now));
        String sihta = "Otvori aplikaciju";
        String[] rid = {"tv_r1", "tv_r2", "tv_r3"};
        int prikazano = 0, ukupno = 0;
        try {
            JSONObject d = new JSONObject(c.getSharedPreferences(PREF, 0).getString("d", "{}"));
            if (d.length() > 0) {
                // Šihta važi samo za dan kad je poslana; poslije ponoći se ne prikazuje zastarjelo stanje.
                sihta = danas.equals(d.optString("dan")) ? d.optString("sihta", "") : "Šihta: otvori aplikaciju";
                JSONArray r = d.optJSONArray("rokovi");
                ukupno = d.optInt("ukupno", r == null ? 0 : r.length());
                SimpleDateFormat f = new SimpleDateFormat("dd.MM. HH:mm", Locale.US);
                for (int i = 0; r != null && i < r.length() && prikazano < rid.length; i++) {
                    JSONObject o = r.getJSONObject(i);
                    long ms = o.optLong("ms", 0);
                    boolean kasni = ms > 0 && ms < now.getTime();
                    String kad = ms > 0 ? f.format(new Date(ms)) : "bez roka";
                    int tv = id(c, rid[prikazano]);
                    v.setTextViewText(tv, (kasni ? "! " : "• ") + o.optString("t") + " · " + kad);
                    v.setTextColor(tv, kasni ? Color.parseColor("#F07A72") : Color.parseColor("#E4EBE5"));
                    prikazano++;
                }
            }
        } catch (Exception e) {
            sihta = "Otvori aplikaciju";
        }
        v.setTextViewText(id(c, "tv_sihta"), sihta);
        for (int i = prikazano; i < rid.length; i++) v.setTextViewText(id(c, rid[i]), i == 0 ? "Nema otvorenih rokova" : "");
        v.setTextViewText(id(c, "tv_more"), ukupno > prikazano ? "još " + (ukupno - prikazano) + " rokova" : "");
        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(id(c, "root"), PendingIntent.getActivity(c, 7, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
