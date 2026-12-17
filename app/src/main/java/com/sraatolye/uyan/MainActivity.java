package com.sraatolye.uyan;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Uyan uygulamasının Android kabuğu.
 * Uygulamanın kendisi app/src/main/assets/index.html sayfasıdır; bu sınıf onu tam ekran açar, geri tuşunu sayfaya iletir
 * ve sayfanın istediği telefon işlerini yapar: alarm ve hatırlatmaları kurmak (Zamanlayici), izinleri sormak,
 * telefonun saat uygulamasını açmak ve Gündüz/Gece görünümü.
 * Sayfa https://appassets.androidplatform.net/ adresinden, telefonun içindeki dosyalardan sunulur; internete çıkılmaz.
 */
public class MainActivity extends Activity {
    private static final String KOK_ALAN = "appassets.androidplatform.net";
    private static final String SAYFA = "https://" + KOK_ALAN + "/index.html";
    private static final String BILDIRIM_IZNI = "android.permission.POST_NOTIFICATIONS";
    private static final int IZIN_KODU = 41;
    /** Sayfadaki Gündüz ve Gece zemin renkleriyle aynı. */
    private static final int ZEMIN_GUNDUZ = 0xFFF3F4F8;
    private static final int ZEMIN_GECE = 0xFF090D1A;

    private FrameLayout kok;
    private WebView web;
    private boolean sayfaHazir = false;
    private String bekleyenDeneme = null;

    static SharedPreferences tercihler(Context c) {
        return c.getSharedPreferences("uyan_gorunum", Context.MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean gece = geceMi();
        int zemin = gece ? ZEMIN_GECE : ZEMIN_GUNDUZ;

        kok = new FrameLayout(this);
        kok.setBackgroundColor(zemin);
        web = new WebView(this);
        web.setBackgroundColor(zemin);
        kok.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(kok);
        getWindow().getDecorView().setBackgroundColor(zemin);

        cubuklariAyarla(kok);
        cubukRenkleri(gece);
        sayfayiAyarla();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::geri);
        }
        Zamanlayici.kanallariKur(this);
        Zamanlayici.planla(this);
        denemeKomutu(getIntent());
        web.loadUrl(SAYFA);
    }

    /** Görünüm tercihi: "gece", "gunduz" ya da "sistem" (telefonun karanlık modu). */
    private boolean geceMi() {
        String t = tercihler(this).getString("tema", "sistem");
        if ("gece".equals(t)) return true;
        if ("gunduz".equals(t)) return false;
        return sistemGece();
    }

    private boolean sistemGece() {
        int m = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return m == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Ekran kenardan kenara çizilir; içerik durum çubuğu, gezinme çubuğu ve klavye kadar içeride durur. */
    @SuppressWarnings("deprecation")
    private void cubuklariAyarla(View kokGorunum) {
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        }
        kokGorunum.setOnApplyWindowInsetsListener((v, insets) -> {
            int sol, ust, sag, alt;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets k = insets.getInsets(WindowInsets.Type.ime());
                sol = s.left;
                ust = s.top;
                sag = s.right;
                alt = Math.max(s.bottom, k.bottom);
            } else {
                sol = insets.getSystemWindowInsetLeft();
                ust = insets.getSystemWindowInsetTop();
                sag = insets.getSystemWindowInsetRight();
                alt = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(sol, ust, sag, alt);
            return insets;
        });
    }

    /** Gündüz görünümünde sistem çubuklarındaki simgeler koyu, Gece görünümünde açık renk olur. */
    @SuppressWarnings("deprecation")
    private void cubukRenkleri(boolean gece) {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int acik = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(gece ? 0 : acik, acik);
            }
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!gece) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            w.getDecorView().setSystemUiVisibility(f);
        }
    }

    private void sayfayiAyarla() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // plan ve işaretler bu depoda (localStorage) tutulur
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(Math.min(s.getTextZoom(), 125));
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " UyanApp");
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.addJavascriptInterface(new Kopru(), "UyanAndroid");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i("UyanSayfa", m.messageLevel() + ": " + m.message() + " (" + m.lineNumber() + ")");
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest istek) {
                Uri u = istek.getUrl();
                if (KOK_ALAN.equals(u.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u)); // dış bağlantılar (kaynaklar) tarayıcıda açılır
                } catch (Exception e) {
                    // açacak uygulama yoksa bir şey yapma
                }
                return true;
            }

            /** Sayfanın dosyaları telefonun içinden gelir. */
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest istek) {
                Uri u = istek.getUrl();
                if (!KOK_ALAN.equals(u.getHost())) return bulunamadi();
                return dosyaVer(u.getPath());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                sayfaHazir = true;
                bekleyenDenemeyiGonder();
            }
        });
    }

    /** Geri tuşu: açık pencereyi ya da kurulumu kapatır, başka sekmedeysen Bugün'e döner; yoksa uygulamayı arka plana alır. */
    private void geri() {
        if (web == null) {
            moveTaskToBack(true);
            return;
        }
        web.evaluateJavascript("(window.uyanGeri && window.uyanGeri()) ? 1 : 0", sonuc -> {
            if (!"1".equals(sonuc)) moveTaskToBack(true);
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        geri(); // Android 12 ve öncesi
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        denemeKomutu(intent);
    }

    /** Yalnızca deneme (debug) paketinde: emülatör denemesi sayfayı örnek planla doldurur, sekme değiştirir, alarmı çaldırır. */
    private void denemeKomutu(Intent i) {
        if (!BuildConfig.DEBUG || i == null) return;
        String k = i.getStringExtra("deneme");
        if (k == null) return;
        i.removeExtra("deneme");
        if ("alarm".equals(k)) {
            Zamanlayici.deneme(getApplicationContext(), 5);
            return;
        }
        bekleyenDeneme = k;
        bekleyenDenemeyiGonder();
    }

    private void bekleyenDenemeyiGonder() {
        if (web == null || !sayfaHazir || bekleyenDeneme == null) return;
        String k = bekleyenDeneme;
        bekleyenDeneme = null;
        web.evaluateJavascript("window.uyanDeneme && window.uyanDeneme(" + JSONObject.quote(k) + ")", null);
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            if (sayfaHazir) web.evaluateJavascript("window.uyanOnPlan && window.uyanOnPlan()", null);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration yeni) {
        super.onConfigurationChanged(yeni);
        temaUygula(tercihler(this).getString("tema", "sistem"));
        if (web != null) web.evaluateJavascript("window.uyanSistemTema && window.uyanSistemTema(" + sistemGece() + ")", null);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("UyanAndroid");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    // ───────────── İzinler ─────────────

    /** İzin penceresini açar; daha önce kesin "hayır" denmişse telefonun bildirim ayarlarını açar. */
    private void izinIste() {
        if (Zamanlayici.bildirimVar(this)) {
            izinSonucu();
            return;
        }
        SharedPreferences t = tercihler(this);
        boolean soruldu = t.getBoolean("izinSoruldu", false);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(BILDIRIM_IZNI) != PackageManager.PERMISSION_GRANTED
                && (!soruldu || shouldShowRequestPermissionRationale(BILDIRIM_IZNI))) {
            t.edit().putBoolean("izinSoruldu", true).apply();
            requestPermissions(new String[]{BILDIRIM_IZNI}, IZIN_KODU);
        } else {
            bildirimAyarlariniAc();
        }
    }

    @Override
    public void onRequestPermissionsResult(int kod, String[] izinler, int[] sonuclar) {
        super.onRequestPermissionsResult(kod, izinler, sonuclar);
        if (kod == IZIN_KODU) izinSonucu();
    }

    private void izinSonucu() {
        boolean verildi = Zamanlayici.bildirimVar(this);
        if (verildi) Zamanlayici.planla(this);
        if (web != null) web.evaluateJavascript("window.uyanIzin && window.uyanIzin(" + verildi + ")", null);
    }

    private void bildirimAyarlariniAc() {
        try {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } catch (Exception e) {
            uygulamaAyarlariniAc();
        }
    }

    /** "Alarmlar ve hatırlatıcılar" izni (Android 12 ve sonrası). */
    private void kesinAlarmAyariniAc() {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            uygulamaAyarlariniAc();
        }
    }

    /** Kilit ekranında tam ekran alarm izni (Android 14 ve sonrası). */
    private void tamEkranAyariniAc() {
        if (Build.VERSION.SDK_INT < 34) return;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            uygulamaAyarlariniAc();
        }
    }

    private void uygulamaAyarlariniAc() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            // ayar ekranı açılamadı
        }
    }

    // ───────────── Sayfanın dosyaları ─────────────

    /** https://appassets.androidplatform.net/yol isteğini telefonun içindeki assets/yol dosyasıyla karşılar. */
    private WebResourceResponse dosyaVer(String yol) {
        if (yol == null || yol.isEmpty() || "/".equals(yol)) yol = "/index.html";
        if (yol.contains("..")) return bulunamadi();
        try {
            InputStream in = getAssets().open(yol.substring(1));
            Map<String, String> basliklar = new HashMap<>();
            basliklar.put("Cache-Control", "no-cache");
            return new WebResourceResponse(dosyaTuru(yol), "utf-8", 200, "OK", basliklar, in);
        } catch (IOException e) {
            return bulunamadi();
        }
    }

    private static WebResourceResponse bulunamadi() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<>(),
                new ByteArrayInputStream(new byte[0]));
    }

    private static String dosyaTuru(String yol) {
        String k = yol.toLowerCase(Locale.ROOT);
        if (k.endsWith(".html")) return "text/html";
        if (k.endsWith(".js")) return "text/javascript";
        if (k.endsWith(".css")) return "text/css";
        if (k.endsWith(".svg")) return "image/svg+xml";
        if (k.endsWith(".png")) return "image/png";
        if (k.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    // ───────────── Görünüm, sürüm ─────────────

    private void temaUygula(String tema) {
        tercihler(this).edit().putString("tema", tema).apply();
        boolean gece = geceMi();
        int zemin = gece ? ZEMIN_GECE : ZEMIN_GUNDUZ;
        if (kok != null) kok.setBackgroundColor(zemin);
        if (web != null) web.setBackgroundColor(zemin);
        getWindow().getDecorView().setBackgroundColor(zemin);
        cubukRenkleri(gece);
    }

    @SuppressWarnings("deprecation")
    private String surumAdi() {
        try {
            PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            return p.versionName == null ? "" : p.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    /** Sayfanın çağırdığı köprü (sayfada window.UyanAndroid). Bu metotlar ayrı bir iş parçacığında çalışır. */
    private class Kopru {
        @JavascriptInterface
        public void planla(String json) {
            Zamanlayici.kaydet(getApplicationContext(), json);
        }

        @JavascriptInterface
        public String sonrakiAlarm() {
            long t = Zamanlayici.depo(getApplicationContext()).getLong("sonrakiKalk", 0L);
            return t > 0 ? Zamanlayici.zamanYaz(t) : "";
        }

        @JavascriptInterface
        public String kalkisKaydi() {
            return Zamanlayici.depo(getApplicationContext()).getString("kalkisKaydi", "");
        }

        @JavascriptInterface
        public String bildirimIzni() {
            return Zamanlayici.bildirimVar(getApplicationContext()) ? "acik" : "kapali";
        }

        @JavascriptInterface
        public void bildirimIzniIste() {
            runOnUiThread(MainActivity.this::izinIste);
        }

        @JavascriptInterface
        public void bildirimAyarlari() {
            runOnUiThread(MainActivity.this::bildirimAyarlariniAc);
        }

        @JavascriptInterface
        public String tamEkranIzni() {
            return Zamanlayici.tamEkranVar(getApplicationContext()) ? "acik" : "kapali";
        }

        @JavascriptInterface
        public void tamEkranAyari() {
            runOnUiThread(MainActivity.this::tamEkranAyariniAc);
        }

        @JavascriptInterface
        public boolean kesinAlarm() {
            return Zamanlayici.kesinAlarmVar(getApplicationContext());
        }

        @JavascriptInterface
        public void kesinAlarmAyari() {
            runOnUiThread(MainActivity.this::kesinAlarmAyariniAc);
        }

        @JavascriptInterface
        public void alarmiDene() {
            Zamanlayici.deneme(getApplicationContext(), 10);
        }

        /** Telefonun saat uygulamasında, verilen saate alarm kurma ekranını açar. */
        @JavascriptInterface
        public boolean saatUygulamasi(String saat) {
            try {
                startActivity(Zamanlayici.saatUygulamasiNiyeti(saat));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void tema(String tema) {
            String t = "gece".equals(tema) || "gunduz".equals(tema) ? tema : "sistem";
            runOnUiThread(() -> temaUygula(t));
        }

        @JavascriptInterface
        public boolean sistemGece() {
            return MainActivity.this.sistemGece();
        }

        @JavascriptInterface
        public String surum() {
            return surumAdi();
        }
    }
}
