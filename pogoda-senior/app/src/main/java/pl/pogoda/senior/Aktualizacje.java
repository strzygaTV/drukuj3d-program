package pl.pogoda.senior;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Samoaktualizacja: pobiera opis najnowszej wersji (pogoda.json) i – gdy jest nowsza – sam plik APK, sprawdza sumę SHA-256
 * i instaluje go na istniejącą apkę (dane zostają). Od Androida 12 bez pytania; na starszym telefonie pokazuje powiadomienie „dotknij, aby zaktualizować”.
 */
public class Aktualizacje {
    static String info = "";

    /** wymus=true – sprawdź od razu (przycisk); inaczej najwyżej co 6 godzin. */
    static void moze(Context c, boolean wymus) {
        SharedPreferences sp = c.getSharedPreferences("pogoda", Context.MODE_PRIVATE);
        long teraz = System.currentTimeMillis();
        if (!wymus && teraz - sp.getLong("akt_t", 0) < 6 * 3600 * 1000L) return;
        sp.edit().putLong("akt_t", teraz).apply();
        try {
            JSONObject o = new JSONObject(Straznik.pobierz(BuildConfig.AKT_URL + "pogoda.json?t=" + teraz / 60000));
            int kod = o.getInt("kod");
            if (kod <= BuildConfig.VERSION_CODE) { info = "masz najnowszą"; return; }
            if (!c.getPackageManager().canRequestPackageInstalls()) { info = "nowa wersja czeka na zgodę"; return; }
            String apk = o.getString("apk");
            if (!apk.startsWith("https://")) apk = BuildConfig.AKT_URL + apk;
            File f = new File(c.getCacheDir(), "nowa.apk");
            pobierzPlik(apk, f);
            String sha = o.optString("sha", "");
            if (sha.length() != 64 || !sha.equalsIgnoreCase(sha(f))) { info = "zła suma kontrolna"; f.delete(); return; }
            instaluj(c, f);
            info = "instaluję wersję " + o.optString("wersja", "" + kod);
        } catch (Exception e) { info = "brak połączenia z serwerem aktualizacji"; }
    }

    static void pobierzPlik(String url, File cel) throws Exception {
        String u = url;
        for (int k = 0; k < 6; k++) {
            if (u == null || !u.startsWith("https://")) throw new Exception("tylko https");
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent", "Pogoda");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) { u = c.getHeaderField("Location"); c.disconnect(); continue; }
            if (code != 200) throw new Exception("serwer " + code);
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(cel)) {
                byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
            }
            return;
        }
        throw new Exception("za dużo przekierowań");
    }

    static String sha(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) md.update(b, 0, n); }
        StringBuilder sb = new StringBuilder(); for (byte x : md.digest()) sb.append(String.format("%02x", x)); return sb.toString();
    }

    static void instaluj(Context c, File f) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("app.apk", 0, f.length())) {
                byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); s.fsync(out);
            }
            Intent i = new Intent(c, Odbiornik.class);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, i, fl).getIntentSender());
        }
    }

    /** Gdy Android chce potwierdzenia (starszy telefon albo pierwszy raz) – powiadomienie, które otwiera okno „Zaktualizować?”. */
    public static class Odbiornik extends BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
            if (st != PackageInstaller.STATUS_PENDING_USER_ACTION) return;
            Intent pot = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (pot == null) return;
            pot.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (MainActivity.widoczna) { try { ctx.startActivity(pot); return; } catch (Exception e) { } }
            Straznik.kanaly(ctx);
            PendingIntent p = PendingIntent.getActivity(ctx, 9, pot, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(ctx, Straznik.KANAL_AKT).setSmallIcon(R.drawable.ic_powiad)
                    .setContentTitle("Nowa wersja Pogody").setContentText("Dotknij, aby zaktualizować").setContentIntent(p).setAutoCancel(true).build();
            try { ctx.getSystemService(NotificationManager.class).notify(9, n); } catch (SecurityException e) { }
        }
    }
}
