package pl.pogoda.senior;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Strażnik w tle (co ok. 30 min, także po restarcie telefonu):
 * 1) sprawdza prognozę dla wybranej miejscowości i gdy pojawi się groźne zjawisko – pokazuje powiadomienie (czerwone, z dźwiękiem),
 * 2) raz na kilka godzin sprawdza, czy jest nowa wersja apki, i sama ją instaluje.
 * Do internetu idą tylko współrzędne miejscowości.
 */
public class Straznik extends JobService {
    static final int JOB = 7001;
    static final String KANAL = "ostrzezenia", KANAL_AKT = "aktualizacje";

    public static void zaplanuj(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB) return;
        js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, Straznik.class))
                .setPeriodic(30 * 60 * 1000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true).build());
    }

    public static void kanaly(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel k = new NotificationChannel(KANAL, "Ostrzeżenia pogodowe", NotificationManager.IMPORTANCE_HIGH);
        k.setDescription("Gołoledź, burza, silny wiatr, mróz, upał – wyskakuje na ekranie");
        k.enableLights(true); k.setLightColor(Color.RED); k.enableVibration(true);
        k.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 600});
        k.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(k);
        NotificationChannel a = new NotificationChannel(KANAL_AKT, "Aktualizacje apki", NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(a);
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            try { sprawdzPogode(this); } catch (Exception e) { }
            try { Aktualizacje.moze(this, false); } catch (Exception e) { }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return true; }

    static String pobierz(String u) throws Exception {
        // audyt 29.12: tylko szyfrowane połączenie i najwyżej 2 MB – zła odpowiedź serwera nie wyłączy ostrzeżeń
        // (przekierowania zostają: opis wersji na GitHubie przychodzi przez przekierowanie, a Android nie przejdzie z https na http)
        if (u == null || !u.startsWith("https://")) throw new Exception("tylko https");
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(20000); c.setRequestProperty("User-Agent", "Pogoda");
        if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
            byte[] b = new byte[16384]; int n;
            while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 2_000_000) throw new Exception("za duża odpowiedź"); }
            return o.toString("UTF-8");
        }
    }

    /** {id, tytuł, rada} – te same progi co w apce (tylko ostrzeżenia „czerwone”). */
    static List<String[]> ostrzezenia(JSONObject d) throws Exception {
        List<String[]> w = new ArrayList<>();
        JSONObject h = d.getJSONObject("hourly");
        JSONArray tm = h.getJSONArray("time");
        String teraz = new SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).format(new Date());
        int od = 0; for (int i = 0; i < tm.length(); i++) if (tm.getString(i).substring(0, 13).compareTo(teraz) >= 0) { od = i; break; }
        int n = Math.min(tm.length(), od + 24);
        JSONArray T = h.getJSONArray("temperature_2m"), AT = h.getJSONArray("apparent_temperature"), P = h.getJSONArray("precipitation"),
                K = h.getJSONArray("weather_code"), G = h.getJSONArray("wind_gusts_10m"), DP = h.getJSONArray("dew_point_2m"), SN = h.getJSONArray("snowfall");
        String[] golo = null, slisko = null, burza = null, wiatr = null, snieg = null, mroz = null, upal = null;
        for (int i = od; i < n; i++) {
            int k = K.optInt(i); double t = T.optDouble(i, 99), at = AT.optDouble(i, 99), p = P.optDouble(i, 0), g = G.optDouble(i, 0), dp = DP.optDouble(i, -99), sn = SN.optDouble(i, 0);
            String kiedy = kiedy(tm.getString(i));
            if (golo == null && (k == 56 || k == 57 || k == 66 || k == 67)) golo = new String[]{"golo", "Gołoledź – bardzo ślisko", "Lepiej nie wychodzić z domu. Od " + kiedy};
            if (slisko == null && t <= 1 && (p > 0.05 || (t - dp < 1.5 && t > -8))) slisko = new String[]{"slisko", "Ślisko na chodnikach", "Uważaj przy wyjściu. Od " + kiedy};
            if (burza == null && (k == 95 || k == 96 || k == 99)) burza = new String[]{"burza", "Burza", "Zostań w domu, gdy grzmi. Od " + kiedy};
            if (wiatr == null && g >= 60) wiatr = new String[]{"wiatr", "Bardzo silny wiatr", "Uważaj na gałęzie. Od " + kiedy};
            if (snieg == null && (sn >= 0.3 || k == 71 || k == 73 || k == 75 || k == 77 || k == 85 || k == 86)) snieg = new String[]{"snieg", "Pada śnieg", "Ostrożnie na chodnikach. Od " + kiedy};
            if (mroz == null && at <= -10) mroz = new String[]{"mroz", "Silny mróz", "Ciepło się ubierz. Od " + kiedy};
            if (upal == null && t >= 30) upal = new String[]{"upal", "Upał", "Pij dużo wody. Od " + kiedy};
        }
        if (golo != null) w.add(golo); else if (slisko != null) w.add(slisko);
        for (String[] x : new String[][]{burza, wiatr, snieg, mroz, upal}) if (x != null) w.add(x);
        JSONObject dl = d.optJSONObject("daily");
        if (dl != null && dl.has("uv_index_max") && dl.getJSONArray("uv_index_max").optDouble(0, 0) >= 8)
            w.add(new String[]{"uv", "Bardzo mocne słońce", "Unikaj słońca w południe, kapelusz i krem z filtrem."});
        return w;
    }

    static String kiedy(String iso) {
        String dzis = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int g = Integer.parseInt(iso.substring(11, 13));
        return (iso.startsWith(dzis) ? "dziś" : "jutro") + " " + g + ":00";
    }

    static void sprawdzPogode(Context c) throws Exception {
        SharedPreferences sp = c.getSharedPreferences("pogoda", MODE_PRIVATE);
        float lat = sp.getFloat("lat", 53.1235f), lon = sp.getFloat("lon", 18.0084f);   // przed pierwszym otwarciem apki: Bydgoszcz
        String miejsce = sp.getString("n", "Bydgoszcz");
        String u = "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,apparent_temperature,weather_code,is_day"
                + "&hourly=temperature_2m,apparent_temperature,precipitation,weather_code,wind_gusts_10m,dew_point_2m,snowfall,is_day"
                + "&daily=uv_index_max,temperature_2m_max,temperature_2m_min&timezone=Europe%2FWarsaw&forecast_days=2&wind_speed_unit=kmh";
        JSONObject d = new JSONObject(pobierz(u));
        List<String[]> w = ostrzezenia(d);
        try { zapiszWidget(sp, d, w, miejsce); } catch (Exception e) { }
        Widzety.odswiezWszystkie(c);
        if (!sp.contains("lat")) return;   // ostrzeżenia na telefonie dopiero po wybraniu miejscowości w apce
        String dzis = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        for (String[] x : w) {
            String klucz = "pokazane_" + x[0];
            if (dzis.equals(sp.getString(klucz, ""))) continue;   // to samo ostrzeżenie najwyżej raz dziennie
            pokaz(c, x[0].hashCode(), x[1] + (miejsce.isEmpty() ? "" : " – " + miejsce), x[2]);
            sp.edit().putString(klucz, dzis).apply();
        }
    }

    /** dane dla widgetów: teraz, dziś min/max, ostrzeżenie i trzy najbliższe pory dnia */
    static void zapiszWidget(SharedPreferences sp, JSONObject d, List<String[]> w, String miejsce) throws Exception {
        JSONObject c = d.getJSONObject("current"), h = d.getJSONObject("hourly"), dl = d.getJSONObject("daily");
        JSONObject o = new JSONObject();
        o.put("n", miejsce);
        o.put("t", Math.round(c.getDouble("temperature_2m")));
        o.put("o", Math.round(c.getDouble("apparent_temperature")));
        o.put("k", c.getInt("weather_code")); o.put("dz", c.optInt("is_day", 1));
        o.put("min", Math.round(dl.getJSONArray("temperature_2m_min").getDouble(0)));
        o.put("max", Math.round(dl.getJSONArray("temperature_2m_max").getDouble(0)));
        if (!w.isEmpty()) { String[] x = w.get(0); o.put("uw", x[1] + " – " + x[2].replaceAll("^.*Od ", "od ")); o.put("alarm", true); }
        JSONArray tm = h.getJSONArray("time");
        String teraz = new SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).format(new Date());
        int g = Integer.parseInt(teraz.substring(11, 13));
        String[][] PORY = {{"Rano", "08"}, {"W dzień", "13"}, {"Wieczorem", "19"}, {"W nocy", "23"}};
        JSONArray pory = new JSONArray();
        for (int dz = 0; dz < 2 && pory.length() < 3; dz++)
            for (String[] p : PORY) {
                if (pory.length() >= 3) break;
                if (dz == 0 && Integer.parseInt(p[1]) <= g) continue;
                String szukaj = (dz == 0 ? teraz.substring(0, 10) : tm.getString(24).substring(0, 10)) + "T" + p[1] + ":00";
                for (int i = 0; i < tm.length(); i++) if (tm.getString(i).equals(szukaj)) {
                    JSONObject x = new JSONObject();
                    x.put("n", (dz == 1 ? "Jutro " + p[0].toLowerCase(Locale.ROOT) : p[0]));
                    x.put("t", Math.round(h.getJSONArray("temperature_2m").getDouble(i)));
                    x.put("k", h.getJSONArray("weather_code").getInt(i)); x.put("dz", h.getJSONArray("is_day").optInt(i, 1));
                    pory.put(x); break;
                }
            }
        o.put("pory", pory); o.put("czas", System.currentTimeMillis());
        sp.edit().putString("widget", o.toString()).apply();
    }

    static void pokaz(Context c, int id, String tytul, String tekst) {
        kanaly(c);
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, KANAL)
                .setSmallIcon(R.drawable.ic_powiad).setColor(Color.RED).setColorized(true)
                .setContentTitle("⚠ " + tytul).setContentText(tekst)
                .setStyle(new Notification.BigTextStyle().bigText(tekst))
                .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pi).setAutoCancel(true).build();
        try { c.getSystemService(NotificationManager.class).notify(id, n); } catch (SecurityException e) { }
    }
}
