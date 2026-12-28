package pl.drukuj3d.klient;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 1.5.36 – widget klienta: kafle ofert z grafikami (wizualizacje) i przycisk „Wyceń wydruk”.
 * 1.5.39 – animowany gmerek, karuzela „promocje i nowości” i kontakt jednym dotknięciem (telefon, WhatsApp, e-mail).
 * Pobiera TYLKO publiczne pliki strony (komunikaty.json, promocja.json, oferta.json → kontakt) – te same, które czyta
 * de3de.pl. Nic nie wysyła, nie zbiera danych, bez dodatkowych uprawnień. Odświeża się co 30 min i przy otwarciu apki.
 */
public class WidzetKlient extends AppWidgetProvider {
    static final String PREFS = "widzet";
    static final String RAW = "https://raw.githubusercontent.com/strzygaTV/drukuj3d-program/main/";
    static final String[] TYPY = {"promocja", "ceny", "produkt", "oferta", "info"};
    static final int[] TYPY_N = {R.string.t_promocja, R.string.t_ceny, R.string.t_produkt, R.string.t_oferta, R.string.t_info};
    static final int[] TYPY_K = {0xFFFF4D8D, 0xFFFBB03B, 0xFF34D399, 0xFF5B7CFF, 0xFFA78BFA};
    static final String LINKI = "|druk|litery|kasetony|witraze|lampy|skan|katalog|";
    static final String TEL_DOM = "+48 452 133 854", MAIL_DOM = "drukuj3dmtw@proton.me";

    /** 1.8.38: język wybrany na stronie w apce (pl, en, de); pusty = jeszcze nie wybrany, wtedy język telefonu */
    static String jezyk(Context c) {
        String j = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("jezyk", "");
        return j.matches("pl|en|de") ? j : "";
    }
    /** teksty w języku klienta (ten sam, co na stronie), niezależnie od języka telefonu */
    static Context teksty(Context c) {
        String j = jezyk(c);
        if (j.isEmpty()) return c;
        Configuration k = new Configuration(c.getResources().getConfiguration());
        k.setLocale(new Locale(j));
        return c.createConfigurationContext(k);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) buduj(c, m, id);
        odswiez(c, false, goAsync());
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { buduj(c, m, id); }

    /** pobiera publiczne pliki w tle i przebudowuje widgety; wolane też z MainActivity przy otwarciu apki */
    static void odswiez(Context ctx, boolean wymus, final PendingResult pr) {
        final Context c = ctx.getApplicationContext();
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean brak = true;
        try { brak = AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, WidzetKlient.class)).length == 0; } catch (Exception ignored) { }
        if (brak || (!wymus && System.currentTimeMillis() - p.getLong("t", 0) < 10 * 60000L)) { if (!brak) odswiezWszystkie(c); if (pr != null) pr.finish(); return; }
        new Thread(() -> { try {
            SharedPreferences.Editor e = p.edit();
            boolean ok = false;
            for (String f : new String[]{"komunikaty", "promocja", "oferta"}) {
                try { String s = pobierz(RAW + f + ".json?t=" + System.currentTimeMillis()); if (s != null) { new JSONObject(s); e.putString(f, s); ok = true; } }
                catch (Exception ignored) { }
            }
            if (ok) e.putLong("t", System.currentTimeMillis());
            e.apply();
            odswiezWszystkie(c);
        } finally { if (pr != null) pr.finish(); } }).start();
    }

    static void odswiezWszystkie(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            for (int id : m.getAppWidgetIds(new ComponentName(c, WidzetKlient.class))) buduj(c, m, id);
        } catch (Exception ignored) { }
    }

    private static String pobierz(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(6000); h.setReadTimeout(6000); h.setUseCaches(false);
        h.setRequestProperty("User-Agent", "DRUKUJ3D-widget");
        if (h.getResponseCode() != 200) return null;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (InputStream in = h.getInputStream()) { byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > 300000) return null; } }
        return b.toString("UTF-8");
    }

    private static PendingIntent otworz(Context c, String sekcja, int kod) {
        Intent i = new Intent(c, MainActivity.class).setAction("pl.drukuj3d.klient.WIDZET." + sekcja).putExtra("sekcja", sekcja)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, kod, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static PendingIntent zewn(Context c, Intent i, int kod) {
        return PendingIntent.getActivity(c, kod, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // ---------- dane (z internetu = niezaufane: krótkie teksty, znane typy i linki) ----------
    static String txt(Object v, int n) {
        String s = v == null ? "" : String.valueOf(v);
        s = s.replaceAll("[\\u0000-\\u0008\\u000B-\\u001F\\u007F<>]", "").trim();
        return s.length() > n ? s.substring(0, n) : s;
    }
    private static boolean data(String s) { return s != null && s.matches("\\d{4}-\\d\\d-\\d\\d"); }
    private static String doDnia(Context t, String s) {
        if (!data(s)) return "";
        try {
            Locale l = t.getResources().getConfiguration().getLocales().get(0);
            return t.getString(R.string.do_dnia, new SimpleDateFormat(t.getString(R.string.data_wzor), l).format(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s)));
        } catch (Exception e) { return ""; }
    }
    private static int typIdx(String t) { for (int i = 0; i < TYPY.length; i++) if (TYPY[i].equals(t)) return i; return 4; }
    private static JSONObject json(SharedPreferences p, String k) { try { String s = p.getString(k, null); return s == null ? null : new JSONObject(s); } catch (Exception e) { return null; } }

    /** karty do karuzeli: komunikaty widoczne dziś w aplikacji + automatyczna promocja „Kod z aplikacji” (jak półka/dzwonek w apce) */
    static List<String[]> karty(Context t, SharedPreferences p) {
        List<String[]> o = new ArrayList<>();
        String d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        JSONObject k = json(p, "komunikaty");
        boolean apka5 = k == null || k.optBoolean("apka5", true);
        if (k != null && k.optBoolean("wl", true)) {
            JSONArray L = k.optJSONArray("lista");
            for (int i = 0; L != null && i < L.length() && i < 40 && o.size() < 6; i++) {
                JSONObject x = L.optJSONObject(i);
                if (x == null || !x.optBoolean("wl", true)) continue;
                String ty = txt(x.opt("tytul"), 80); if (ty.isEmpty()) continue;
                String od = x.optString("od", ""), dd = x.optString("do", ""), g = x.optString("gdzie", "oba");
                if (data(od) && d.compareTo(od) < 0) continue;
                if (data(dd) && d.compareTo(dd) > 0) continue;
                if (g.equals("strona")) continue;                                   // widget = aplikacja
                String typ = TYPY[typIdx(x.optString("typ"))];
                String link = x.optString("link", ""); if (!LINKI.contains("|" + link + "|") || link.isEmpty()) link = "";
                String by = txt(x.opt("bylo"), 40), je = txt(x.opt("jest"), 40);
                String sub = (!by.isEmpty() || !je.isEmpty()) ? (by + (by.isEmpty() || je.isEmpty() ? "" : " → ") + je) : txt(x.opt("tresc"), 280);
                String prz = txt(x.opt("przycisk"), 28);
                if (prz.isEmpty()) prz = t.getString(link.equals("katalog") ? R.string.katalog : !link.isEmpty() && typ.equals("ceny") ? R.string.sprawdz : R.string.zobacz);
                o.add(new String[]{typ, ty, sub, doDnia(t, dd), link, prz});
            }
        }
        JSONObject pr = json(p, "promocja");
        JSONObject a = pr == null ? null : pr.optJSONObject("apka5");
        if (apka5 && a != null && a.optBoolean("wl", false)) {
            String od = a.optString("od", ""), dd = a.optString("do", "");
            if ((!data(od) || d.compareTo(od) >= 0) && (!data(dd) || d.compareTo(dd) <= 0)) {
                String kod = txt(a.opt("kod"), 20).replaceAll("[^A-Za-z0-9]", "");
                int proc = Math.max(0, Math.min(90, a.optInt("proc", 0))), lim = Math.max(0, a.optInt("limit", 0));
                if (!kod.isEmpty() && proc > 0)
                    o.add(new String[]{"promocja", t.getString(R.string.kod_tytul, proc), t.getString(R.string.kod_tresc, kod, lim > 0 ? t.getString(R.string.kod_maks, lim) : ""), doDnia(t, dd), "druk", t.getString(R.string.wycen)});
            }
        }
        return o;
    }

    static void buduj(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widzet_kl);
        Context t = teksty(c);
        int[][] napisy = {{R.id.t1, R.string.k_druk}, {R.id.t2, R.string.k_litery}, {R.id.t3, R.string.k_kasetony}, {R.id.t4, R.string.k_witraze}, {R.id.t5, R.string.k_lampy}, {R.id.t6, R.string.k_skan}, {R.id.kWiz, R.string.wizual}};
        for (int[] n : napisy) v.setTextViewText(n[0], t.getString(n[1]));
        v.setContentDescription(R.id.kTel, t.getString(R.string.zadzwon));
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int w = 300, h = 220;
        try { Bundle o = m.getAppWidgetOptions(id);
            w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300); h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 220); } catch (Exception ignored) { }

        // karuzela promocji
        List<String[]> K = new ArrayList<>();
        try { K = karty(t, p); } catch (Exception ignored) { }
        boolean promo = !K.isEmpty() && h >= 150;
        v.setViewVisibility(R.id.kPromo, promo ? View.VISIBLE : View.GONE);
        v.removeAllViews(R.id.kPromo);
        if (promo) {
            for (int i = 0; i < K.size(); i++) {
                String[] k = K.get(i);
                int ti = typIdx(k[0]);
                RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.wid_kl_promo);
                r.setInt(R.id.pPasek, "setColorFilter", TYPY_K[ti]);
                r.setTextColor(R.id.pTag, TYPY_K[ti]);
                r.setTextViewText(R.id.pTag, t.getString(TYPY_N[ti]) + (k[3].isEmpty() ? "" : " · " + k[3].toUpperCase(Locale.ROOT)) + (K.size() > 1 ? "  " + (i + 1) + "/" + K.size() : ""));
                r.setTextViewText(R.id.pTytul, k[1]);
                r.setTextViewText(R.id.pTresc, k[2]);
                r.setViewVisibility(R.id.pTresc, k[2].isEmpty() ? View.GONE : View.VISIBLE);
                r.setTextViewText(R.id.pGo, k[5] + " →");
                r.setOnClickPendingIntent(R.id.pRoot, otworz(c, k[4].isEmpty() ? "cennik" : k[4], 70 + i));
                v.addView(R.id.kPromo, r);
            }
        }

        boolean trzy = w >= 250, dwa = promo ? h >= 330 : h >= 170;
        v.setViewVisibility(R.id.k3, trzy ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.k6, trzy ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kRz2, dwa ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kPyt, w >= 230 ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kWiz, w >= 280 ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.kGora, otworz(c, "cennik", 60));
        v.setOnClickPendingIntent(R.id.k1, otworz(c, "druk", 61));
        v.setOnClickPendingIntent(R.id.k2, otworz(c, "litery", 62));
        v.setOnClickPendingIntent(R.id.k3, otworz(c, "kasetony", 63));
        v.setOnClickPendingIntent(R.id.k4, otworz(c, "witraze", 64));
        v.setOnClickPendingIntent(R.id.k5, otworz(c, "lampy", 65));
        v.setOnClickPendingIntent(R.id.k6, otworz(c, "skan", 66));
        v.setOnClickPendingIntent(R.id.kWyc, otworz(c, "druk", 67));
        v.setTextViewText(R.id.kWyc, t.getString(w >= 300 ? R.string.wycen_dl : R.string.wycen_kr));

        // kontakt (z oferta.json → kontakt, jak „Kontakt” na stronie; bez nazwiska i adresu)
        String tel = TEL_DOM, mail = MAIL_DOM;
        try {
            JSONObject of = json(p, "oferta"), kt = of == null ? null : of.optJSONObject("kontakt");
            if (kt != null) {
                String nr = kt.optString("tel", ""); if (nr.matches("\\+?[0-9 ]{9,16}")) tel = nr;
                String e = kt.optString("email", ""); if (e.matches("[A-Za-z0-9._%+-]{1,40}@[A-Za-z0-9.-]{1,40}\\.[A-Za-z]{2,10}")) mail = e;
            }
        } catch (Exception ignored) { }
        String cyfry = tel.replaceAll("[^0-9]", "");
        if (cyfry.length() == 9) cyfry = "48" + cyfry;
        String wiad = t.getString(R.string.wiad_wa);
        try { wiad = URLEncoder.encode(wiad, "UTF-8").replace("+", "%20"); } catch (Exception ignored) { }
        v.setOnClickPendingIntent(R.id.kTel, zewn(c, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:+" + cyfry)), 80));
        v.setOnClickPendingIntent(R.id.kWa, zewn(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + cyfry + "?text=" + wiad)), 81));
        v.setOnClickPendingIntent(R.id.kMail, zewn(c, new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + mail + "?subject=" + Uri.encode(t.getString(R.string.temat)))), 82));
        boolean kontakt = w >= 200;
        v.setViewVisibility(R.id.kTel, kontakt ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kWa, kontakt ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.kMail, kontakt ? View.VISIBLE : View.GONE);
        try { m.updateAppWidget(id, v); } catch (Exception ignored) { }
    }
}
