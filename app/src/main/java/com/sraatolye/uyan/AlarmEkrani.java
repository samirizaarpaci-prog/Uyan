package com.sraatolye.uyan;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

/**
 * Alarm çalarken açılan tam ekran: kilit ekranının üstünde görünür ve ekranı açar.
 * "Kalktım" alarmı kapatır, "Ertele" birkaç dakika sonra yeniden çaldırır. Geri tuşu bir şey yapmaz
 * (yanlışlıkla kapanmasın diye). Alarm bildirimden kapatılırsa bu ekran da kapanır.
 */
public class AlarmEkrani extends Activity {
    static final String EYLEM_BITTI = "com.sraatolye.uyan.ALARM_BITTI";

    private static final int GOK1 = 0xFF0B1022;
    private static final int GOK2 = 0xFF1C2352;
    private static final int SAFAK_ZEMIN = 0xFF5A3448;
    private static final int SAFAK = 0xFFFFB45F;
    private static final int YAZI = 0xFFEEF1FF;
    private static final int YAZI2 = 0xB3EEF1FF;

    private final Handler el = new Handler(Looper.getMainLooper());
    private TextView saat;
    private TextView baslik;
    private TextView metin;
    private TextView ertele;
    private boolean kayitli = false;

    private final Runnable saatiGuncelle = new Runnable() {
        @Override
        public void run() {
            if (saat != null) saat.setText(Zamanlayici.saatYaz(System.currentTimeMillis()));
            el.postDelayed(this, 15_000L);
        }
    };

    private final BroadcastReceiver bitti = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            finish();
        }
    };

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);

        setContentView(arayuz());
        bilgiyiYaz(getIntent());

        IntentFilter f = new IntentFilter(EYLEM_BITTI);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(bitti, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(bitti, f);
        kayitli = true;

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, () -> {
                // geri tuşu alarmı kapatmaz
            });
        }
        el.postDelayed(this::finish, Zamanlayici.CALMA_SURESI);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        bilgiyiYaz(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        el.removeCallbacks(saatiGuncelle);
        el.post(saatiGuncelle);
    }

    @Override
    protected void onPause() {
        el.removeCallbacks(saatiGuncelle);
        super.onPause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Android 12 ve öncesi: geri tuşu alarmı kapatmaz
    }

    @Override
    protected void onDestroy() {
        el.removeCallbacksAndMessages(null);
        if (kayitli) {
            try {
                unregisterReceiver(bitti);
            } catch (IllegalArgumentException e) {
                // zaten çıkarılmış
            }
            kayitli = false;
        }
        super.onDestroy();
    }

    private void bilgiyiYaz(Intent i) {
        String b = i == null ? null : i.getStringExtra("baslik");
        String m = i == null ? null : i.getStringExtra("metin");
        baslik.setText(b == null || b.isEmpty() ? "Günaydın" : b);
        metin.setText(m == null ? "" : m);
        metin.setVisibility(m == null || m.isEmpty() ? View.GONE : View.VISIBLE);
        ertele.setText(Zamanlayici.erteleYazisi(this));
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView yazi(String s, float sp, int renk, boolean kalin) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(renk);
        t.setGravity(Gravity.CENTER);
        if (kalin) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    private TextView dugme(String s, boolean birincil) {
        TextView t = yazi(s, 19, birincil ? 0xFF1C1106 : YAZI, true);
        GradientDrawable z = new GradientDrawable();
        z.setCornerRadius(dp(36));
        if (birincil) {
            z.setColor(SAFAK);
        } else {
            z.setColor(0x14FFFFFF);
            z.setStroke(dp(1.5f), 0x66FFFFFF);
        }
        t.setBackground(z);
        t.setMinHeight(dp(64));
        t.setPadding(dp(24), 0, dp(24), 0);
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    private View arayuz() {
        FrameLayout kok = new FrameLayout(this);
        kok.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{GOK1, GOK2, SAFAK_ZEMIN}));

        LinearLayout sutun = new LinearLayout(this);
        sutun.setOrientation(LinearLayout.VERTICAL);
        sutun.setGravity(Gravity.CENTER_HORIZONTAL);
        int yan = dp(28);
        sutun.setPadding(yan, dp(48), yan, dp(32));
        kok.addView(sutun, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View bosluk1 = new View(this);
        sutun.addView(bosluk1, new LinearLayout.LayoutParams(1, 0, 1f));

        baslik = yazi("Günaydın", 24, SAFAK, true);
        sutun.addView(baslik);

        saat = yazi(Zamanlayici.saatYaz(System.currentTimeMillis()), 92, YAZI, true);
        saat.setFontFeatureSettings("tnum");
        saat.setIncludeFontPadding(false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(8);
        sutun.addView(saat, sp);

        metin = yazi("", 17, YAZI2, false);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mp.topMargin = dp(10);
        sutun.addView(metin, mp);

        View bosluk2 = new View(this);
        sutun.addView(bosluk2, new LinearLayout.LayoutParams(1, 0, 1.4f));

        TextView kalktim = dugme("Kalktım", true);
        kalktim.setOnClickListener(v -> {
            Zamanlayici.kapat(getApplicationContext());
            finish();
        });
        sutun.addView(kalktim, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        ertele = dugme("Ertele", false);
        ertele.setOnClickListener(v -> {
            Zamanlayici.ertele(getApplicationContext());
            finish();
        });
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ep.topMargin = dp(12);
        sutun.addView(ertele, ep);

        TextView ipucu = yazi("Kalkınca perdeyi aç, ışığı yak.", 14, YAZI2, false);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ip.topMargin = dp(18);
        sutun.addView(ipucu, ip);

        kok.setOnApplyWindowInsetsListener((v, insets) -> {
            int ust;
            int alt;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                ust = s.top;
                alt = s.bottom;
            } else {
                ust = insets.getSystemWindowInsetTop();
                alt = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, ust, 0, alt);
            return insets;
        });
        return kok;
    }
}
