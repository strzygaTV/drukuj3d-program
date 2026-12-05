package pl.drukuj3d.klient;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

/**
 * 1.5.36 – widget klienta: kafle ofert z grafikami (wizualizacje) i przycisk „Wyceń wydruk”.
 * Nie zbiera ani nie pobiera żadnych danych – każdy kafel tylko otwiera aplikację na właściwej ofercie (de3de.pl/#oferta).
 * Na wąskim widgecie chowa trzecią kolumnę, na niskim drugi rząd.
 */
public class WidzetKlient extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) buduj(c, m, id); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { buduj(c, m, id); }

    private static PendingIntent otworz(Context c, String sekcja, int kod) {
        Intent i = new Intent(c, MainActivity.class).setAction("pl.drukuj3d.klient.WIDZET." + sekcja).putExtra("sekcja", sekcja)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, kod, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void buduj(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widzet_kl);
        int w = 300, h = 220;
        try { Bundle o = m.getAppWidgetOptions(id);
            w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300); h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 220); } catch (Exception ignored) { }
        boolean trzy = w >= 250, dwa = h >= 170;
        v.setViewVisibility(R.id.k3, trzy ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.k6, trzy ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kRz2, dwa ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kPyt, w >= 230 ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.kGora, otworz(c, "cennik", 60));
        v.setOnClickPendingIntent(R.id.k1, otworz(c, "druk", 61));
        v.setOnClickPendingIntent(R.id.k2, otworz(c, "litery", 62));
        v.setOnClickPendingIntent(R.id.k3, otworz(c, "kasetony", 63));
        v.setOnClickPendingIntent(R.id.k4, otworz(c, "witraze", 64));
        v.setOnClickPendingIntent(R.id.k5, otworz(c, "lampy", 65));
        v.setOnClickPendingIntent(R.id.k6, otworz(c, "skan", 66));
        v.setOnClickPendingIntent(R.id.kWyc, otworz(c, "druk", 67));
        try { m.updateAppWidget(id, v); } catch (Exception ignored) { }
    }
}
