package pl.pogoda.senior;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Widgety na pulpit (3 wersje do wyboru): Duża, Zegar, Pasek. Każda ma godzinę i datę (zegar systemowy – zawsze aktualny),
 * pogodę teraz i ostrzeżenie. Dane przychodzą ze Strażnika (co ok. 30 min) i przy każdym otwarciu apki.
 * Na Androidzie 12+ widget dostaje układ zależny od rozmiaru (mały / duży), a liczby same się skalują (autoSize).
 */
public class Widzety {
    static final Class<?>[] WSZYSTKIE = {Duzy.class, Zegar.class, Pasek.class};

    public static class Duzy extends Baza { int uklad() { return R.layout.wid_duzy; } }
    public static class Zegar extends Baza { int uklad() { return R.layout.wid_zegar; } }
    public static class Pasek extends Baza { int uklad() { return R.layout.wid_pasek; } }

    public abstract static class Baza extends AppWidgetProvider {
        abstract int uklad();
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
            for (int id : ids) rysuj(c, m, id, uklad());
            if (stare(c)) pobierzWTle(c);   // świeże dane najwyżej co 15 min, nawet gdy coś często woła odświeżenie
        }
        @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { rysuj(c, m, id, uklad()); }
    }

    /** świeże dane z internetu (wątek), potem odświeżenie wszystkich widgetów */
    static void pobierzWTle(Context c) {
        final Context ac = c.getApplicationContext();
        new Thread(() -> { try { Straznik.sprawdzPogode(ac); } catch (Exception e) { odswiezWszystkie(ac); } }).start();
    }

    static void odswiezWszystkie(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : WSZYSTKIE) {
            int[] ids = m.getAppWidgetIds(new ComponentName(c, k));
            int u = k == Duzy.class ? R.layout.wid_duzy : k == Zegar.class ? R.layout.wid_zegar : R.layout.wid_pasek;
            for (int id : ids) rysuj(c, m, id, u);
        }
    }

    /** dane widgetu starsze niż 15 min (albo brak) */
    static boolean stare(Context c) {
        try {
            long t = new JSONObject(c.getSharedPreferences("pogoda", Context.MODE_PRIVATE).getString("widget", "")).optLong("czas", 0);
            return System.currentTimeMillis() - t > 15 * 60_000L;
        } catch (Exception e) { return true; }
    }

    static boolean maWidgety(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : WSZYSTKIE) if (m.getAppWidgetIds(new ComponentName(c, k)).length > 0) return true;
        return false;
    }

    static void rysuj(Context c, AppWidgetManager m, int id, int u) {
        JSONObject d = null;
        try { d = new JSONObject(c.getSharedPreferences("pogoda", Context.MODE_PRIVATE).getString("widget", "")); } catch (Exception e) { }
        RemoteViews duzy = widok(c, u, d, true);
        if (Build.VERSION.SDK_INT >= 31 && u != R.layout.wid_pasek) {
            // mały rozmiar: bez dodatków, żeby reszta była duża i czytelna
            Map<SizeF, RemoteViews> mapa = new HashMap<>();
            mapa.put(new SizeF(160f, 100f), widok(c, u, d, false));
            mapa.put(new SizeF(240f, u == R.layout.wid_duzy ? 250f : 170f), duzy);
            try { m.updateAppWidget(id, new RemoteViews(mapa)); return; } catch (Exception e) { }
        }
        m.updateAppWidget(id, duzy);
    }

    static RemoteViews widok(Context c, int u, JSONObject d, boolean pelny) {
        RemoteViews v = new RemoteViews(c.getPackageName(), u);
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.korzen, PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        if (d == null) {
            v.setTextViewText(R.id.temp, "–");
            v.setTextViewText(R.id.opis, "Otwórz apkę Pogoda");
            v.setViewVisibility(R.id.uwaga, View.GONE);
            if (u == R.layout.wid_duzy) v.setViewVisibility(R.id.pory, View.GONE);
            return v;
        }
        int kod = d.optInt("k"); boolean dzien = d.optInt("dz", 1) == 1;
        v.setImageViewResource(R.id.ik, ikona(kod, dzien));
        v.setTextViewText(R.id.temp, d.optString("t") + "°");
        v.setTextViewText(R.id.opis, opis(kod));
        v.setTextViewText(R.id.miasto, d.optString("n"));
        String uw = d.optString("uw", "");
        boolean alarm = d.optBoolean("alarm", false);
        v.setInt(R.id.korzen, "setBackgroundResource", alarm ? R.drawable.wid_tlo_alarm : R.drawable.wid_tlo);
        if (u == R.layout.wid_pasek) {
            v.setViewVisibility(R.id.uwaga, uw.isEmpty() ? View.GONE : View.VISIBLE);
            v.setTextViewText(R.id.uwaga, "⚠ " + uw);
        } else {
            v.setViewVisibility(R.id.uwaga, View.VISIBLE);
            v.setTextViewText(R.id.uwaga, uw.isEmpty() ? "✓ Spokojna pogoda" : "⚠ " + uw);
            v.setInt(R.id.uwaga, "setBackgroundResource", uw.isEmpty() ? R.drawable.wid_spokoj : R.drawable.wid_uwaga);
        }
        if (u == R.layout.wid_duzy) {
            v.setTextViewText(R.id.odcz, "odczuwalna " + d.optString("o") + "°\ndziś " + d.optString("min") + "° do " + d.optString("max") + "°");
            JSONArray p = d.optJSONArray("pory");
            int[][] P = {{R.id.p1n, R.id.p1i, R.id.p1t}, {R.id.p2n, R.id.p2i, R.id.p2t}, {R.id.p3n, R.id.p3i, R.id.p3t}};
            boolean pokaz = pelny && p != null && p.length() >= 3;
            v.setViewVisibility(R.id.pory, pokaz ? View.VISIBLE : View.GONE);
            if (pokaz) for (int j = 0; j < 3; j++) {
                JSONObject x = p.optJSONObject(j);
                v.setTextViewText(P[j][0], x.optString("n"));
                v.setImageViewResource(P[j][1], ikona(x.optInt("k"), x.optInt("dz", 1) == 1));
                v.setTextViewText(P[j][2], x.optString("t") + "°");
            }
        }
        return v;
    }

    static int ikona(int k, boolean dzien) {
        if (k == 0) return dzien ? R.drawable.w_slonce : R.drawable.w_ksiezyc;
        if (k == 1 || k == 2) return dzien ? R.drawable.w_malo : R.drawable.w_malon;
        if (k == 3) return R.drawable.w_chmura;
        if (k == 45 || k == 48) return R.drawable.w_mgla;
        if (k == 51 || k == 53) return R.drawable.w_mzawka;
        if (k == 56 || k == 57 || k == 66 || k == 67) return R.drawable.w_lod;
        if (k == 65 || k == 82) return R.drawable.w_ulewa;
        if (k >= 71 && k <= 77 || k == 85 || k == 86) return R.drawable.w_snieg;
        if (k >= 95) return R.drawable.w_burza;
        if (k >= 51) return R.drawable.w_deszcz;
        return R.drawable.w_chmura;
    }

    static String opis(int k) {
        switch (k) {
            case 0: return "Bezchmurnie"; case 1: return "Przeważnie pogodnie"; case 2: return "Częściowo pochmurno"; case 3: return "Pochmurno";
            case 45: case 48: return "Mgła"; case 51: return "Słaba mżawka"; case 53: return "Mżawka"; case 55: return "Gęsta mżawka";
            case 56: case 57: return "Marznąca mżawka"; case 61: return "Słaby deszcz"; case 63: return "Deszcz"; case 65: return "Ulewny deszcz";
            case 66: case 67: return "Marznący deszcz"; case 71: return "Słaby śnieg"; case 73: return "Śnieg"; case 75: return "Duży śnieg";
            case 77: return "Ziarna śniegu"; case 80: return "Przelotny deszcz"; case 81: return "Przelotne opady"; case 82: return "Ulewy";
            case 85: return "Przelotny śnieg"; case 86: return "Duży śnieg"; case 95: return "Burza"; case 96: case 99: return "Burza z gradem";
            default: return "";
        }
    }
}
