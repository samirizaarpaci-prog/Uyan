package com.sraatolye.uyan;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Kalkış alarmı, erteleme ve hatırlatmalar.
 *
 * Sayfa (index.html) planın günlerini hesaplayıp buraya gönderir: her gün için kalkış ("kalk"), yatma hatırlatması ("yat")
 * ve ışık hatırlatması ("isik") zamanları, listeden sonra da her gün aynı saatte tekrar edenler ("sonra").
 * Burada her tür için sıradaki olay bulunur ve telefona kurulur. Bir olay çalınca bir sonraki kurulur.
 *
 * Liste telefon kilit açılmadan da okunabilen depoda (cihaz korumalı depo) tutulur. Böylece telefon gece yeniden
 * başlasa bile, kilit açılmadan önce alarm yeniden kurulur ve çalar.
 */
final class Zamanlayici {
    static final String EYLEM_CAL = "com.sraatolye.uyan.CAL";
    static final String EYLEM_ERTELE = "com.sraatolye.uyan.ERTELE";
    static final String EYLEM_KAPAT = "com.sraatolye.uyan.KAPAT";

    static final String KANAL_ALARM = "kalkis_alarmi";
    static final String KANAL_HATIRLATMA = "hatirlatma";
    static final String KANAL_DURUM = "alarm_durumu";

    static final int NO_ALARM = 1;
    static final int NO_ERTELE = 2;
    static final int NO_YAT = 3;
    static final int NO_ISIK = 4;

    /** Alarm ekranı ve bildirimi en çok bu kadar çalar, sonra susar. */
    static final long CALMA_SURESI = 10 * 60 * 1000L;

    private static final int KOD_KALK = 11;
    private static final int KOD_ERTELE = 12;
    private static final int KOD_YAT = 13;
    private static final int KOD_ISIK = 14;
    private static final int KOD_DENEME = 15;
    private static final int KOD_GOSTER = 21;
    private static final int KOD_TAM_EKRAN = 31;
    private static final int KOD_ERTELE_DUGME = 32;
    private static final int KOD_KAPAT_DUGME = 33;
    private static final int KOD_AC = 34;
    private static final int KOD_SAAT_UYGULAMASI = 41;

    private static final String DOSYA = "zamanlama.json";
    private static final String ETIKET = "Uyan";
    private static final int VURGU = 0xFFF29A4A;

    private Zamanlayici() {
    }

    /** Kilit açılmadan da okunabilen depo. */
    static Context korumali(Context c) {
        Context d = c.createDeviceProtectedStorageContext();
        return d == null ? c : d;
    }

    static SharedPreferences depo(Context c) {
        return korumali(c).getSharedPreferences("uyan", Context.MODE_PRIVATE);
    }

    // ───────────── Liste ─────────────

    /** Sayfadan gelen listeyi saklar ve alarmları kurar. */
    static synchronized void kaydet(Context c, String json) {
        JSONObject z;
        try {
            z = new JSONObject(json);
        } catch (JSONException e) {
            Log.w(ETIKET, "Bozuk zamanlama geldi", e);
            return;
        }
        File f = new File(korumali(c).getFilesDir(), DOSYA);
        File gecici = new File(korumali(c).getFilesDir(), DOSYA + ".yeni");
        try (OutputStream o = new FileOutputStream(gecici)) {
            o.write(z.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(ETIKET, "Zamanlama yazılamadı", e);
            return;
        }
        if (!gecici.renameTo(f)) {
            Log.w(ETIKET, "Zamanlama dosyası değiştirilemedi");
        }
        planla(c);
    }

    static synchronized JSONObject oku(Context c) {
        File f = new File(korumali(c).getFilesDir(), DOSYA);
        if (!f.exists()) return new JSONObject();
        try (InputStream in = new FileInputStream(f)) {
            byte[] veri = new byte[(int) Math.min(f.length(), 4_000_000L)];
            int n = 0;
            while (n < veri.length) {
                int r = in.read(veri, n, veri.length - n);
                if (r < 0) break;
                n += r;
            }
            return new JSONObject(new String(veri, 0, n, StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            Log.w(ETIKET, "Zamanlama okunamadı", e);
            return new JSONObject();
        }
    }

    static boolean alarmAcik(JSONObject z) {
        JSONObject a = z.optJSONObject("alarm");
        return a != null && a.optBoolean("acik", false);
    }

    static int erteleDk(JSONObject z) {
        JSONObject a = z.optJSONObject("alarm");
        int d = a == null ? 10 : a.optInt("erteleDk", 10);
        return Math.max(1, Math.min(60, d));
    }

    /** Saklı listeye göre sıradaki kalkış alarmını ve hatırlatmaları kurar (yoksa siler). */
    static synchronized void planla(Context c) {
        JSONObject z = oku(c);
        long simdi = System.currentTimeMillis();
        Olay kalk = alarmAcik(z) ? siradaki(z, "kalk", simdi) : null;
        if (kalk != null) alarmSaatiKur(c, KOD_KALK, "kalk", kalk);
        else iptal(c, KOD_KALK, "kalk");
        Olay yat = siradaki(z, "yat", simdi);
        if (yat != null) hatirlatmaKur(c, KOD_YAT, "yat", yat);
        else iptal(c, KOD_YAT, "yat");
        Olay isik = siradaki(z, "isik", simdi);
        if (isik != null) hatirlatmaKur(c, KOD_ISIK, "isik", isik);
        else iptal(c, KOD_ISIK, "isik");
        depo(c).edit().putLong("sonrakiKalk", kalk == null ? 0L : kalk.zaman).apply();
    }

    /** Bir türün sıradaki olayı: listede şimdiden sonraki en yakın olay, yoksa "sonra"daki günlük saatin bir sonraki gelişi. */
    static Olay siradaki(JSONObject z, String tur, long simdi) {
        long esik = simdi + 5000L;
        Olay en = null;
        long sonListe = Long.MIN_VALUE;
        JSONArray liste = z.optJSONArray("olaylar");
        if (liste != null) {
            for (int i = 0; i < liste.length(); i++) {
                JSONObject o = liste.optJSONObject(i);
                if (o == null || !tur.equals(o.optString("tur"))) continue;
                long t = zamanOku(o.optString("zaman"));
                if (t <= 0) continue;
                if (t > sonListe) sonListe = t;
                if (t > esik && (en == null || t < en.zaman)) en = new Olay(t, o.optString("zaman"), o);
            }
        }
        if (en != null) return en;
        JSONArray sonra = z.optJSONArray("sonra");
        if (sonra != null) {
            for (int i = 0; i < sonra.length(); i++) {
                JSONObject o = sonra.optJSONObject(i);
                if (o == null || !tur.equals(o.optString("tur"))) continue;
                long t = gunlukSonraki(o.optString("saat"), Math.max(esik, sonListe));
                if (t > 0) return new Olay(t, zamanYaz(t), o);
            }
        }
        return null;
    }

    // ───────────── Kurma ve silme ─────────────

    private static void alarmSaatiKur(Context c, int kod, String tur, Olay o) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent islem = calNiyeti(c, kod, tur, o, PendingIntent.FLAG_UPDATE_CURRENT);
        if (islem == null) return;
        Intent ac = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent goster = PendingIntent.getActivity(c, KOD_GOSTER, ac,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(o.zaman, goster), islem);
        } catch (SecurityException e) {
            // "Alarmlar ve hatırlatıcılar" izni kapatılmışsa en yakın yolla kur
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.zaman, islem);
            } catch (SecurityException e2) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.zaman, islem);
            }
        }
    }

    private static void hatirlatmaKur(Context c, int kod, String tur, Olay o) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent islem = calNiyeti(c, kod, tur, o, PendingIntent.FLAG_UPDATE_CURRENT);
        if (islem == null) return;
        try {
            if (kesinAlarmVar(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.zaman, islem);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.zaman, islem);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.zaman, islem);
        }
    }

    private static void iptal(Context c, int kod, String tur) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = calNiyeti(c, kod, tur, null, PendingIntent.FLAG_NO_CREATE);
        if (pi != null) {
            if (am != null) am.cancel(pi);
            pi.cancel();
        }
    }

    private static PendingIntent calNiyeti(Context c, int kod, String tur, Olay o, int bayrak) {
        Intent i = new Intent(c, AlarmAlici.class)
                .setAction(EYLEM_CAL)
                .setData(Uri.parse("uyan://cal/" + tur + "/" + kod))
                .putExtra("tur", tur);
        if (o != null) {
            i.putExtra("plan", o.plan)
                    .putExtra("baslik", o.baslik)
                    .putExtra("metin", o.metin)
                    .putExtra("alarmSaat", o.alarmSaat);
        }
        return PendingIntent.getBroadcast(c, kod, i, bayrak | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Android 12 ve sonrasında kesin alarm izni var mı? (Uyan "alarm saati" iznini kullanır; çoğu telefonda açıktır.) */
    static boolean kesinAlarmVar(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    static boolean tamEkranVar(Context c) {
        if (Build.VERSION.SDK_INT < 34) return true;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.canUseFullScreenIntent();
    }

    static boolean bildirimVar(Context c) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    /** Deneme alarmı: birkaç saniye sonra gerçek alarm gibi çalar. */
    static void deneme(Context c, int saniye) {
        long t = System.currentTimeMillis() + Math.max(1, saniye) * 1000L;
        Olay o = new Olay(t, zamanYaz(t), "Deneme alarmı", "Alarm böyle çalacak. Kapatmak için “Kalktım”a dokun.", "");
        alarmSaatiKur(c, KOD_DENEME, "deneme", o);
    }

    // ───────────── Çalma ─────────────

    /** Kurulan bir olayın zamanı geldi. */
    static void caldi(Context c, Intent i) {
        String tur = i.getStringExtra("tur");
        if (tur == null) return;
        String baslik = metinVeya(i.getStringExtra("baslik"), "Günaydın");
        String metin = metinVeya(i.getStringExtra("metin"), "");
        switch (tur) {
            case "kalk": {
                JSONObject z = oku(c);
                if (!alarmAcik(z)) {
                    planla(c);
                    return;
                }
                depo(c).edit()
                        .putString("calanPlan", metinVeya(i.getStringExtra("plan"), zamanYaz(System.currentTimeMillis())))
                        .putString("calanBaslik", baslik)
                        .putString("calanMetin", metin)
                        .putBoolean("calanDeneme", false)
                        .apply();
                alarmCal(c, baslik, metin, false);
                planla(c);
                break;
            }
            case "ertele": {
                SharedPreferences d = depo(c);
                alarmCal(c, d.getString("calanBaslik", "Günaydın"), d.getString("calanMetin", ""), false);
                break;
            }
            case "deneme":
                depo(c).edit()
                        .putString("calanBaslik", baslik)
                        .putString("calanMetin", metin)
                        .putBoolean("calanDeneme", true)
                        .apply();
                alarmCal(c, baslik, metin, true);
                break;
            case "yat":
            case "isik":
                hatirlatmaGoster(c, tur, baslik, metin, metinVeya(i.getStringExtra("alarmSaat"), ""));
                planla(c);
                break;
            default:
                break;
        }
    }

    /** Alarm bildirimi: ses durdurulana kadar tekrar eder; ekran kapalıysa ya da kilitliyse alarm ekranını açar. */
    static void alarmCal(Context c, String baslik, String metin, boolean deneme) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        kanallariKur(c);
        depo(c).edit().putLong("caliyor", System.currentTimeMillis()).apply();
        Intent ekran = new Intent(c, AlarmEkrani.class)
                .putExtra("baslik", baslik)
                .putExtra("metin", metin)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tamEkran = PendingIntent.getActivity(c, KOD_TAM_EKRAN, ekran,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String saat = saatYaz(System.currentTimeMillis());
        String govde = metin.isEmpty() ? "Saat " + saat : saat + " · " + metin;
        Notification.Builder b = new Notification.Builder(c, KANAL_ALARM)
                .setSmallIcon(R.drawable.ic_bildirim)
                .setColor(VURGU)
                .setContentTitle(baslik)
                .setContentText(govde)
                .setStyle(new Notification.BigTextStyle().bigText(govde))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setFullScreenIntent(tamEkran, true)
                .setContentIntent(tamEkran)
                .setOngoing(true)
                .setAutoCancel(false)
                .setShowWhen(true)
                .setTimeoutAfter(CALMA_SURESI)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_bildirim),
                        erteleYazisi(c), eylemNiyeti(c, EYLEM_ERTELE, KOD_ERTELE_DUGME)).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_bildirim),
                        "Kalktım", eylemNiyeti(c, EYLEM_KAPAT, KOD_KAPAT_DUGME)).build());
        Notification n = b.build();
        n.flags |= Notification.FLAG_INSISTENT;
        nm.cancel(NO_ERTELE);
        nm.notify(NO_ALARM, n);
        Log.i(ETIKET, deneme ? "Deneme alarmı çaldı" : "Kalkış alarmı çaldı");
    }

    static String erteleYazisi(Context c) {
        return erteleDk(oku(c)) + " dk ertele";
    }

    private static PendingIntent eylemNiyeti(Context c, String eylem, int kod) {
        Intent i = new Intent(c, AlarmAlici.class).setAction(eylem);
        return PendingIntent.getBroadcast(c, kod, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** "Ertele": alarm susar, birkaç dakika sonra yeniden çalar. */
    static synchronized void ertele(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NO_ALARM);
        SharedPreferences d = depo(c);
        boolean deneme = d.getBoolean("calanDeneme", false);
        long t = System.currentTimeMillis() + erteleDk(oku(c)) * 60_000L;
        Olay o = new Olay(t, d.getString("calanPlan", zamanYaz(t)), d.getString("calanBaslik", "Günaydın"), d.getString("calanMetin", ""), "");
        alarmSaatiKur(c, KOD_ERTELE, deneme ? "deneme" : "ertele", o);
        if (nm != null) {
            kanallariKur(c);
            Notification n = new Notification.Builder(c, KANAL_DURUM)
                    .setSmallIcon(R.drawable.ic_bildirim)
                    .setColor(VURGU)
                    .setContentTitle("Alarm ertelendi")
                    .setContentText("Yeniden çalacağı saat: " + saatYaz(t))
                    .setOngoing(true)
                    .setShowWhen(false)
                    .setCategory(Notification.CATEGORY_ALARM)
                    .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_bildirim),
                            "Alarmı kapat", eylemNiyeti(c, EYLEM_KAPAT, KOD_KAPAT_DUGME)).build())
                    .build();
            nm.notify(NO_ERTELE, n);
        }
        alarmEkraniniKapat(c);
    }

    /** "Kalktım": alarm ve ertelemesi durur; gerçek bir kalkış alarmıysa saati kaydedilir (sayfa işaretlemek için okur). */
    static synchronized void kapat(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(NO_ALARM);
            nm.cancel(NO_ERTELE);
        }
        iptal(c, KOD_ERTELE, "ertele");
        iptal(c, KOD_ERTELE, "deneme");
        SharedPreferences d = depo(c);
        SharedPreferences.Editor e = d.edit().putLong("caliyor", 0L);
        if (!d.getBoolean("calanDeneme", false) && d.getLong("caliyor", 0L) > 0L) {
            try {
                JSONObject k = new JSONObject()
                        .put("plan", d.getString("calanPlan", ""))
                        .put("basildi", zamanYaz(System.currentTimeMillis()));
                e.putString("kalkisKaydi", k.toString());
            } catch (JSONException ignored) {
                // kayıt yazılamazsa işaret elle konur
            }
        }
        e.apply();
        alarmEkraniniKapat(c);
    }

    private static void alarmEkraniniKapat(Context c) {
        c.sendBroadcast(new Intent(AlarmEkrani.EYLEM_BITTI).setPackage(c.getPackageName()));
    }

    private static void hatirlatmaGoster(Context c, String tur, String baslik, String metin, String alarmSaat) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || !bildirimVar(c)) return;
        kanallariKur(c);
        Intent ac = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent dokun = PendingIntent.getActivity(c, KOD_AC, ac, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, KANAL_HATIRLATMA)
                .setSmallIcon(R.drawable.ic_bildirim)
                .setColor(VURGU)
                .setContentTitle(baslik)
                .setContentText(metin)
                .setStyle(new Notification.BigTextStyle().bigText(metin))
                .setContentIntent(dokun)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setShowWhen(true);
        if (!alarmSaat.isEmpty()) {
            PendingIntent saatPi = PendingIntent.getActivity(c, KOD_SAAT_UYGULAMASI, saatUygulamasiNiyeti(alarmSaat),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_bildirim),
                    "Alarmı " + alarmSaat + " kur", saatPi).build());
        }
        nm.notify("yat".equals(tur) ? NO_YAT : NO_ISIK, b.build());
    }

    /** Telefonun kendi saat uygulamasında alarm kurma ekranı (yedek alarm). */
    static Intent saatUygulamasiNiyeti(String saat) {
        int s = 6;
        int d = 0;
        try {
            String[] p = saat.split(":");
            s = Math.max(0, Math.min(23, Integer.parseInt(p[0].trim())));
            d = Math.max(0, Math.min(59, Integer.parseInt(p[1].trim())));
        } catch (Exception e) {
            // bozuksa 06:00
        }
        return new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, s)
                .putExtra(AlarmClock.EXTRA_MINUTES, d)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Uyan (yedek)")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static void kanallariKur(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel alarm = new NotificationChannel(KANAL_ALARM, "Kalkış alarmı", NotificationManager.IMPORTANCE_HIGH);
        alarm.setDescription("Her sabah plandaki saatte çalan alarm.");
        alarm.setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
        alarm.enableVibration(true);
        alarm.setVibrationPattern(new long[]{0, 700, 500, 700, 500});
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        NotificationChannel hat = new NotificationChannel(KANAL_HATIRLATMA, "Hatırlatmalar", NotificationManager.IMPORTANCE_HIGH);
        hat.setDescription("Yatma vakti ve ışık hatırlatmaları.");
        NotificationChannel durum = new NotificationChannel(KANAL_DURUM, "Ertelenen alarm", NotificationManager.IMPORTANCE_LOW);
        durum.setDescription("Ertelenen alarmın yeniden çalacağı saat.");
        nm.createNotificationChannels(Arrays.asList(alarm, hat, durum));
    }

    // ───────────── Zaman yazıları ─────────────

    /** "YYYY-AA-GG SS:DD" (yerel saat) → milisaniye; bozuksa 0. */
    static long zamanOku(String s) {
        if (s == null || s.length() != 16) return 0L;
        try {
            int y = Integer.parseInt(s.substring(0, 4));
            int a = Integer.parseInt(s.substring(5, 7));
            int g = Integer.parseInt(s.substring(8, 10));
            int sa = Integer.parseInt(s.substring(11, 13));
            int dk = Integer.parseInt(s.substring(14, 16));
            Calendar k = Calendar.getInstance();
            k.clear();
            k.set(y, a - 1, g, sa, dk, 0);
            return k.getTimeInMillis();
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    static String zamanYaz(long t) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(t));
    }

    static String saatYaz(long t) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(t));
    }

    /** "SS:DD" saatinin, sonra anından sonraki ilk gelişi. */
    static long gunlukSonraki(String saat, long sonra) {
        int s;
        int d;
        try {
            String[] p = saat.split(":");
            s = Integer.parseInt(p[0].trim());
            d = Integer.parseInt(p[1].trim());
        } catch (Exception e) {
            return 0L;
        }
        if (s < 0 || s > 23 || d < 0 || d > 59) return 0L;
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(sonra);
        k.set(Calendar.HOUR_OF_DAY, s);
        k.set(Calendar.MINUTE, d);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        while (k.getTimeInMillis() <= sonra) k.add(Calendar.DAY_OF_YEAR, 1);
        return k.getTimeInMillis();
    }

    private static String metinVeya(String s, String yoksa) {
        return s == null || s.isEmpty() ? yoksa : s;
    }

    /** Kurulacak bir olay. */
    static final class Olay {
        final long zaman;
        final String plan;
        final String baslik;
        final String metin;
        final String alarmSaat;

        Olay(long zaman, String plan, JSONObject o) {
            this(zaman, plan, o.optString("baslik", ""), o.optString("metin", ""), o.optString("alarmSaat", ""));
        }

        Olay(long zaman, String plan, String baslik, String metin, String alarmSaat) {
            this.zaman = zaman;
            this.plan = plan;
            this.baslik = baslik;
            this.metin = metin;
            this.alarmSaat = alarmSaat;
        }
    }
}
