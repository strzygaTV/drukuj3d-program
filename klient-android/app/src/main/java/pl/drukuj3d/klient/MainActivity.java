package pl.drukuj3d.klient;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * DRUKUJ 3D – aplikacja dla klientów (wersja 1.8.38). Pokazuje stronę z cennikiem i wyceną.
 * Najpierw próbuje wersji z internetu (zawsze aktualna), a bez sieci otwiera kopię zapisaną w aplikacji.
 * Uprawnienia: tylko INTERNET. Żadnych danych właściciela.
 */
public class MainActivity extends Activity {
    private static final String ONLINE = "https://de3de.pl/";
    private static final String ONLINE_STARY = "https://strzygatv.github.io/drukuj3d-program/";   // GitHub przekierowuje go na de3de.pl
    private static final String OFFLINE = "file:///android_asset/index.html";
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private boolean offline = false;

    public class Most {
        @JavascriptInterface public String wersja() {   // audyt 19.12: prawdziwa wersja apki (było na sztywno „1.5.10”)
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
        }
        /** Znacznik apek zbudowanych od startu serwisu (2026112134). */
        @JavascriptInterface public String kanal() { return "2026112134"; }
        /** Numer wersji aplikacji – strona porównuje go z najnowszym wydaniem i proponuje aktualizację. */
        @JavascriptInterface public long kod() {
            try {
                android.content.pm.PackageInfo i = getPackageManager().getPackageInfo(getPackageName(), 0);
                return android.os.Build.VERSION.SDK_INT >= 28 ? i.getLongVersionCode() : i.versionCode;   // Android 8 nie zna getLongVersionCode
            } catch (Exception e) { return 0; }
        }
        /** 1.8.38: język wybrany na stronie – ten sam ma mieć widget i kopia bez internetu. Tylko pl, en, de. */
        @JavascriptInterface public void jezyk(final String j) {
            if (j == null || !j.matches("pl|en|de") || j.equals(WidzetKlient.jezyk(MainActivity.this))) return;
            getSharedPreferences(WidzetKlient.PREFS, MODE_PRIVATE).edit().putString("jezyk", j).apply();
            runOnUiThread(() -> WidzetKlient.odswiezWszystkie(getApplicationContext()));
        }
        /** 1.5.27: kolor pasków systemowych zgodny ze skórką strony (jasna/ciemna). Przyjmuje tylko #RRGGBB. */
        @JavascriptInterface public void pasek(final String kolor) {
            if (kolor == null || !kolor.matches("#[0-9A-Fa-f]{6}")) return;
            runOnUiThread(() -> ustawPasek(Color.parseColor(kolor)));
        }
    }

    private void ustawPasek(int c) {
        try {
            getWindow().setStatusBarColor(c);
            getWindow().setNavigationBarColor(c);
            boolean jasny = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) > 150;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                android.view.WindowInsetsController ic = getWindow().getInsetsController();
                if (ic != null) ic.setSystemBarsAppearance(jasny ? m : 0, m);
            } else {
                int f = getWindow().getDecorView().getSystemUiVisibility();
                int m = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | (android.os.Build.VERSION.SDK_INT >= 26 ? android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
                getWindow().getDecorView().setSystemUiVisibility(jasny ? (f | m) : (f & ~m));
            }
            if (web != null) web.setBackgroundColor(c);
        } catch (Exception ignored) { }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#0B0D12")); // po starcie pasek w kolorze aplikacji (strona zmienia go przez KlientApp.pasek)
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);              // kopia offline jest czytana przez file:///android_asset/ (nie wymaga dostępu do plików)
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setGeolocationEnabled(false);
        s.setSaveFormData(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        web.addJavascriptInterface(new Most(), "KlientApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith(ONLINE) || u.startsWith(ONLINE_STARY) || u.startsWith("file:///android_asset/")) return false;
                String sch = String.valueOf(r.getUrl().getScheme());
                if (!(sch.equals("https") || sch.equals("http") || sch.equals("mailto") || sch.equals("tel"))) return true;   // inne schematy (intent:, file:, javascript:…) blokujemy
                if (Facebook.otworz(MainActivity.this, r.getUrl())) return true;   // 1.7.7: Facebook w aplikacji FB, prosto na profilu
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (ActivityNotFoundException ignored) { }
                return true;
            }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && !offline) { offline = true; v.loadUrl(kopia(getIntent())); }
            }
            @Override
            public void onReceivedHttpError(WebView v, WebResourceRequest r, android.webkit.WebResourceResponse resp) {
                if (r.isForMainFrame() && !offline) { offline = true; v.loadUrl(kopia(getIntent())); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");                                  // pliki STL / OBJ / 3MF nie mają stałego typu MIME
                try { startActivityForResult(Intent.createChooser(pick, WidzetKlient.teksty(MainActivity.this).getString(R.string.wybierz_plik)), 7); }
                catch (ActivityNotFoundException e) { fileCallback = null; return false; }
                return true;
            }
        });
        web.loadUrl(ONLINE + sekcja(getIntent()));
    }

    /** 1.5.39: przy otwarciu apki widget dociąga świeże promocje (jeśli jest na ekranie; najwyżej co 10 min) */
    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) { web.resumeTimers(); web.onResume(); }   // 1.7.27: strona budzi się dopiero po powrocie do apki
        try { WidzetKlient.odswiez(this, false, null); } catch (Exception ignored) { }
    }

    /** 1.7.27 (oszczędzanie baterii): apka schowana = strona usypia (zegary JS, animacje, sprawdzanie) aż do powrotu. */
    @Override
    protected void onPause() {
        if (web != null) { web.onPause(); web.pauseTimers(); }
        super.onPause();
    }

    /** kopia strony zapisana w apce, w języku wybranym wcześniej na stronie */
    private String kopia(Intent i) {
        String j = WidzetKlient.jezyk(this);
        return OFFLINE + (j.isEmpty() ? "" : "?lang=" + j) + sekcja(i);
    }

    /** 1.5.36: kafle widgetu otwierają konkretną ofertę (de3de.pl/#litery itp.). Tylko małe litery – nic innego nie wchodzi do adresu. */
    private static String sekcja(Intent i) {
        String s = i != null ? i.getStringExtra("sekcja") : null;
        return (s != null && s.matches("[a-z]{2,20}")) ? "#" + s : "";
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String h = sekcja(intent);
        if (web != null && !h.isEmpty()) {
            if (offline) web.loadUrl(kopia(intent));
            else web.evaluateJavascript("location.hash='" + h.substring(1) + "'", null);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7 || fileCallback == null) return;
        Uri[] out = null;
        if (res == RESULT_OK && data != null && data.getData() != null) out = new Uri[]{data.getData()};
        fileCallback.onReceiveValue(out);
        fileCallback = null;
    }

    @Override
    public void onBackPressed() { if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed(); }
}
