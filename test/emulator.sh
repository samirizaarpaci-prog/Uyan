#!/usr/bin/env bash
# Uyan'ı Android emülatöründe dener (GitHub'daki "Android APK" iş akışının "dene" adımı çalıştırır):
# deneme paketini kurar, örnek planla açar, sekmelerin ekran görüntülerini alır, kurulan alarmları kontrol eder,
# deneme alarmını ekran kapalıyken çaldırır, "Ertele" ve "Kalktım" düğmelerine basar.
# Sonuçlar ekran/ klasörüne yazılır; ekran/ozet.txt kısa özettir. Bir şey yanlışsa çıkış kodu 1 olur.
set -u
P=com.sraatolye.uyan
mkdir -p ekran
OZET=ekran/ozet.txt
: > "$OZET"
hata=0
yaz() { echo "$*" | tee -a "$OZET"; }
resim() { adb exec-out screencap -p > "ekran/$1.png"; }
ac() { adb shell am start -W -n "$P/.MainActivity" --es deneme "$1" > /dev/null 2>&1; sleep "${2:-3}"; }
# Ekrandaki yazısı verilen düğmeye dokunur (uiautomator ile yerini bulur).
dokun() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml ekran/ui.xml > /dev/null 2>&1
  local b
  b=$(tr '>' '\n' < ekran/ui.xml | grep "text=\"$1\"" | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then yaz "Düğme bulunamadı: $1"; return 1; fi
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
bildirim_var() { adb shell dumpsys notification --noredact | grep -A3 "pkg=$P" | grep -q "$1"; }
# Uyan'ın telefona kurduğu, sırada bekleyen alarm saatleri (setAlarmClock) sayısı.
saat_alarmi() {
  adb shell dumpsys alarm | tr -d '\r' | awk '/tag=/{b = ($0 ~ /com\.sraatolye\.uyan\.CAL/); next} b && /triggerTime=/{c++; b=0} END{print c+0}'
}

APK=$(ls out/Uyan-*-deneme.apk 2>/dev/null | head -1)
if [ -z "$APK" ]; then yaz "Deneme APK'sı bulunamadı"; exit 1; fi
yaz "APK: $APK"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard > /dev/null 2>&1
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 600000
if ! adb install -r -g "$APK" >> "$OZET" 2>&1; then yaz "KURULAMADI"; exit 1; fi
yaz "Tam ekran izni: $(adb shell appops get $P USE_FULL_SCREEN_INTENT 2>&1 | tr -d '\r')"
adb logcat -c

# 1) İlk açılış: kurulum ekranı açılmalı
adb shell am start -W -n "$P/.MainActivity" > /dev/null 2>&1
sleep 12
resim 01-kurulum

# 2) Örnek planla sekmeler
ac ornek 6
resim 02-bugun
ac sekme:plan; resim 03-plan
ac sekme:bilgi; resim 04-bilgi
ac sekme:ayarlar; resim 05-ayarlar
ac gece 2; ac sekme:bugun 3; resim 06-bugun-gece
ac sistem 2

# 3) Telefona kurulan alarmlar
sleep 2
adb shell dumpsys alarm | tr -d '\r' > ekran/alarm-dokum.txt
grep -n -B2 -A14 "tag=.*com.sraatolye.uyan" ekran/alarm-dokum.txt | head -120 > ekran/alarmlar.txt
grep -i -A3 "next alarm clock" ekran/alarm-dokum.txt | head -12 > ekran/sonraki-alarm.txt
ONCE=$(saat_alarmi)
if [ "$ONCE" -ge 1 ]; then yaz "Kalkış alarmı kuruldu: evet ($ONCE)"; else yaz "Kalkış alarmı kuruldu: HAYIR"; hata=1; fi

# 4) Deneme alarmı ekran kapalıyken: alarm ekranı açılmalı, bildirim çalmalı
ac alarm 1
adb shell input keyevent KEYCODE_HOME
adb shell svc power stayon false
adb shell input keyevent KEYCODE_SLEEP
sleep 15
resim 07-alarm-ekrani
adb shell dumpsys activity activities | grep -E "ResumedActivity|topResumedActivity" > ekran/etkinlik.txt
if grep -q "AlarmEkrani" ekran/etkinlik.txt; then yaz "Alarm ekranı açıldı: evet"; else yaz "Alarm ekranı açıldı: HAYIR"; hata=1; fi
if bildirim_var "kalkis_alarmi"; then yaz "Alarm bildirimi: evet"; else yaz "Alarm bildirimi: HAYIR"; hata=1; fi

# 5) Ertele: alarm susmalı, ertelendi bildirimi ve yeni alarm olmalı
if dokun "10 dk ertele"; then
  sleep 3
  resim 08-ertelendi
  if bildirim_var "alarm_durumu"; then yaz "Ertelendi bildirimi: evet"; else yaz "Ertelendi bildirimi: HAYIR"; hata=1; fi
  SONRA=$(saat_alarmi)
  if [ "$SONRA" -gt "$ONCE" ]; then yaz "Ertelenen alarm kuruldu: evet ($ONCE → $SONRA)"; else yaz "Ertelenen alarm kuruldu: HAYIR ($ONCE → $SONRA)"; hata=1; fi
else
  hata=1
fi

# 6) Yeniden çal, "Kalktım": alarm ve erteleme durmalı
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard > /dev/null 2>&1
sleep 2
ac alarm 1
adb shell input keyevent KEYCODE_HOME
adb shell input keyevent KEYCODE_SLEEP
sleep 15
resim 09-yeniden-caldi
if dokun "Kalktım"; then
  sleep 3
  resim 10-kalktim
  if bildirim_var "kalkis_alarmi"; then yaz "Kalktım sonrası alarm sustu: HAYIR"; hata=1; else yaz "Kalktım sonrası alarm sustu: evet"; fi
  SON=$(saat_alarmi)
  if [ "$SON" -le "$ONCE" ]; then yaz "Erteleme iptal edildi: evet ($SON)"; else yaz "Erteleme iptal edildi: HAYIR ($SON)"; hata=1; fi
else
  hata=1
fi

# 7) Çökme ve sayfa hataları
# Yalnızca Uyan'ın çökmeleri sayılır (emülatördeki başka uygulamalarınki değil).
adb logcat -d -b crash > ekran/cokme-hepsi.txt
grep -E -A30 "Process: com\.sraatolye\.uyan|>>> com\.sraatolye\.uyan|Cmdline: com\.sraatolye\.uyan" ekran/cokme-hepsi.txt > ekran/cokme.txt
if [ -s ekran/cokme.txt ]; then yaz "ÇÖKME VAR"; hata=1; else yaz "Çökme: yok"; fi
adb logcat -d -s UyanSayfa:V Uyan:V > ekran/uyan-log.txt
if grep -q "ERROR:" ekran/uyan-log.txt; then yaz "Sayfa hatası: VAR"; hata=1; else yaz "Sayfa hatası: yok"; fi
PID=$(adb shell pidof $P | tr -d '\r')
adb logcat -d | grep -E "net::ERR|Uncaught" > ekran/web-hata-hepsi.txt
if [ -n "$PID" ]; then
  adb logcat -d --pid="$PID" > ekran/uygulama-log.txt
  grep -E "net::ERR|Uncaught" ekran/uygulama-log.txt > ekran/web-hata.txt
  if [ -s ekran/web-hata.txt ]; then yaz "Web hatası: VAR"; hata=1; else yaz "Web hatası: yok"; fi
fi

yaz "Sonuç: $([ $hata -eq 0 ] && echo GEÇTİ || echo BAŞARISIZ)"
exit $hata
