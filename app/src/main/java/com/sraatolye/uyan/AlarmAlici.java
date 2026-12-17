package com.sraatolye.uyan;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Alarm ve hatırlatma zamanı gelince çalar; bildirimdeki "Ertele" ve "Kalktım" düğmelerini karşılar.
 * Telefon açılınca (kilit açılmadan önce de), uygulama güncellenince, saat ya da saat dilimi değişince
 * ve "Alarmlar ve hatırlatıcılar" izni değişince alarmları yeniden kurar.
 */
public class AlarmAlici extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String eylem = i == null ? null : i.getAction();
        if (Zamanlayici.EYLEM_CAL.equals(eylem)) {
            Zamanlayici.caldi(c, i);
        } else if (Zamanlayici.EYLEM_ERTELE.equals(eylem)) {
            Zamanlayici.ertele(c);
        } else if (Zamanlayici.EYLEM_KAPAT.equals(eylem)) {
            Zamanlayici.kapat(c);
        } else {
            Zamanlayici.planla(c);
        }
    }
}
