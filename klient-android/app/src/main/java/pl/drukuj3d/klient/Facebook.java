package pl.drukuj3d.klient;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;

/** 1.7.7: link do Facebooka (np. profile.php?id=…) otwieramy w aplikacji Facebook prosto na profilu.
 *  W przeglądarce Facebook każe się logować albo przerzuca na aktualności – aplikacja ma już zalogowaną sesję.
 *  Kolejno: Facebook (facewebmodal = ten sam adres w aplikacji), Facebook (fb://profile/ID), Facebook Lite; gdy brak – false (przeglądarka). */
final class Facebook {
    private Facebook() { }

    static boolean jest(Uri u) {
        String h = u == null ? null : u.getHost();
        if (h == null) return false;
        h = h.toLowerCase(java.util.Locale.ROOT);
        return h.equals("facebook.com") || h.endsWith(".facebook.com") || h.equals("fb.com") || h.endsWith(".fb.com");
    }

    static boolean otworz(Activity a, Uri u) {
        if (!jest(u)) return false;
        String www = u.toString().replaceFirst("^http://", "https://").replaceFirst("://(m|mobile|web)\\.facebook\\.com", "://www.facebook.com");
        if (uruchom(a, Uri.parse("fb://facewebmodal/f?href=" + Uri.encode(www)), "com.facebook.katana")) return true;
        String id = null;
        try { id = u.getQueryParameter("id"); } catch (Exception ignored) { }
        if (id != null && id.matches("\\d{5,}") && uruchom(a, Uri.parse("fb://profile/" + id), "com.facebook.katana")) return true;
        return uruchom(a, Uri.parse(www), "com.facebook.lite");
    }

    private static boolean uruchom(Activity a, Uri u, String pakiet) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, u);
            i.setPackage(pakiet);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
