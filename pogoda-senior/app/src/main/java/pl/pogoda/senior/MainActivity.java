package pl.pogoda.senior;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.WindowManager;
import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import org.json.JSONObject;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

import java.util.Locale;

/**
 * Pogoda – prosta apka pogodowa dla osoby starszej.
 * Cała strona jest w telefonie (assets/www). Internet tylko po prognozę i mapę.
 * Dodatki z telefonu: czytanie pogody na głos (syntezator mowy Androida) i opcja „ekran nie gaśnie”.
 */
public class MainActivity extends Activity {
    private static final String START = "https://appassets.androidplatform.net/assets/www/index.html";
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsGotowy = false;
    static volatile boolean widoczna = false;
    static volatile MainActivity ja;   // apka na ekranie – z niej Android zawsze pozwala otworzyć okno „Zaktualizować?”

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#03050c"));
        setContentView(web);
        web.setFocusable(true); web.setFocusableInTouchMode(true); web.requestFocus();   // pilot TV: klawisze trafiają do strony

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);   // wielkość liter ustawia sama apka (Duże / Większe / Największe)
        s.setMediaPlaybackRequiresUserGesture(true);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                String sch = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
                if (!sch.equals("https") && !sch.equals("http")) return true;   // audyt 29.12: na zewnątrz tylko zwykłe strony (IMGW), nigdy file:, content:, intent:
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException e) { }
                return true;   // linki zewnętrzne (IMGW) w przeglądarce
            }
        });
        web.addJavascriptInterface(new Most(), "Android");

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int w = tts.setLanguage(new Locale("pl", "PL"));
                ttsGotowy = w != TextToSpeech.LANG_MISSING_DATA && w != TextToSpeech.LANG_NOT_SUPPORTED;
                tts.setSpeechRate(0.9f);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { koniec(); }
                    @Override public void onError(String id) { koniec(); }
                });
            }
        });

        Straznik.kanaly(this);
        Straznik.zaplanuj(this);
        new Thread(() -> { try { Aktualizacje.moze(this, false); } catch (Exception e) { } }).start();

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(START);
    }

    private void koniec() {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.koniecMowy&&koniecMowy()", null); });
    }

    class Most {
        @JavascriptInterface
        public boolean mow(String tekst) {
            if (!ttsGotowy || tts == null) return false;
            tts.speak(tekst, TextToSpeech.QUEUE_FLUSH, null, "pogoda");
            return true;
        }
        /** 1.2: telewizor (Google TV / Android TV) – apka przełącza się na sterowanie pilotem i duży ekran */
        @JavascriptInterface
        public boolean tv() {
            android.app.UiModeManager um = getSystemService(android.app.UiModeManager.class);
            return (um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION)
                    || getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        }
        @JavascriptInterface
        public void wibruj() {
            Vibrator v = getSystemService(Vibrator.class);
            if (v != null) v.vibrate(VibrationEffect.createWaveform(new long[]{0, 500, 250, 500}, -1));
        }
        @JavascriptInterface
        public void miejsce(String n, double lat, double lon) {
            SharedPreferences sp = getSharedPreferences("pogoda", MODE_PRIVATE);
            boolean nowe = !n.equals(sp.getString("n", "")) || !sp.contains("lat");
            sp.edit().putString("n", n).putFloat("lat", (float) lat).putFloat("lon", (float) lon).apply();
            if (nowe || Widzety.stare(MainActivity.this)) Widzety.pobierzWTle(getApplicationContext());
        }
        @JavascriptInterface
        public String stan() {
            try {
                JSONObject o = new JSONObject();
                o.put("powiad", maPowiadomienia());
                o.put("instaluj", getPackageManager().canRequestPackageInstalls());
                o.put("wersja", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
                o.put("info", Aktualizacje.info);
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface
        public void zgodaPowiadomien() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        && !getSharedPreferences("pogoda", MODE_PRIVATE).getBoolean("pytano", false)) {
                    getSharedPreferences("pogoda", MODE_PRIVATE).edit().putBoolean("pytano", true).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                } else {
                    startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                }
            });
        }
        @JavascriptInterface
        public void zgodaInstalacji() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
                catch (Exception e) { }
            });
        }
        @JavascriptInterface
        public void sprawdzAktualizacje() {
            new Thread(() -> { Aktualizacje.moze(MainActivity.this, true); odswiezStan(); }).start();
        }
        @JavascriptInterface
        public void recznie() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.AKT_URL + "Pogoda.apk"))); } catch (Exception e) { }
            });
        }
        @JavascriptInterface
        public void cisza() { if (tts != null) tts.stop(); }
        @JavascriptInterface
        public void ekran(boolean wlacz) {
            runOnUiThread(() -> {
                if (wlacz) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }
    }

    private boolean maPowiadomienia() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        return getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
    }

    void odswiezStan() {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window.poZgodzie&&poZgodzie()", null); });
    }

    @Override
    public void onRequestPermissionsResult(int kod, String[] p, int[] w) { odswiezStan(); }

    @Override
    protected void onResume() { super.onResume(); widoczna = true; ja = this; odswiezStan(); Aktualizacje.potwierdz(this); }

    @Override
    public void onBackPressed() {
        // najpierw zamyka okno (mapa, ustawienia), dopiero potem apkę
        web.evaluateJavascript("window.wstecz&&wstecz()", v -> {
            if (!"true".equals(v)) MainActivity.super.onBackPressed();
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }

    @Override
    protected void onPause() { super.onPause(); widoczna = false; ja = null; if (tts != null) tts.stop(); koniec(); }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
