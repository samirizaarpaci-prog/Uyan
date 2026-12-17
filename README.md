# Uyan

Uyku saatini küçük adımlarla değiştiren Android uygulaması. SRA Atölye.

Bir anda değiştirilen uyku düzeni uzun sürmez, çünkü vücudun iç saati bir günde ancak biraz kayabilir.
Uyan, şu anki yatış ve kalkış saatini hedefe adım adım taşır ve her sabah plandaki saatte uyandırır.

- **Kurulum:** şu anki yatış ve kalkış saati, hedef kalkış saati, uyku süresi, hız ve ilk adımın başlayacağı sabah.
  Hız seçenekleri: *Yavaş* (iki günde bir 15 dakika), *Dengeli* (iki günde bir 30 dakika, önerilen), *Hızlı* (her gün 30 dakika)
  ve *Özel* (15/30/45/60 dakika; 1/2/3 gün ya da 1 hafta). Önizleme kaç adımda ve hangi gün hedefe varılacağını gösterir.
- Yatış ve kalkış her adımda seçilen kadar hedefe yaklaşır; hedefe önce varan orada durur.
  Örnek: 02:00–10:00 → 23:00–06:00 (7 saat), iki günde bir 30 dakika: 8 adım, 14 gün.
- Kalkış saati erkene de (öne çekme) ileriye de (geç kalkmak isteyenler) alınabilir; ışık önerileri yöne göre değişir.
- **Bugün:** bu gece yatış ve sabah kalkış saati, kalan süre, adım ilerlemesi ve sonraki adım; alarmın durumu;
  günün işaretleri (saatinde kalktım, ışık, son saatte ekranı bıraktım, saatinde yattım), saatinde kalkış serisi ve son 14 gün.
  Gün, uykunun ortasında değişir: gece 01:00'de hâlâ bir önceki günün işaretleri görünür.
- **Adımı uzat:** uykuya dalmakta zorlanılırsa o adım bir gün uzar, sonraki adımlar bir gün kayar (geri alınabilir).
- **Kalkış alarmı:** her sabah plandaki saatte çalar; plan ilerledikçe saati kendisi değişir. Ekran kapalıysa ya da kilitliyse
  tam ekran alarm açılır (**Kalktım** / **Ertele**). Ses, telefonun alarm sesidir ve durdurulana kadar (en çok 10 dakika) tekrar eder.
  Telefon gece yeniden başlarsa alarm kilit açılmadan önce de yeniden kurulur. **Kalktım**'a planlanan saatten en çok
  20 dakika sonra basılırsa o günün "Saatinde kalktım" işareti kendiliğinden konur.
- **Hatırlatmalar:** yatma vaktinden önce (tam vaktinde, 15, 30, 45 ya da 60 dakika önce); adım değişen gecelerde yeni kalkış
  saatini de söyler. İsteğe bağlı ışık hatırlatması: erkene çekerken kalkıştan 5 dakika sonra, ileri alırken yatıştan 3 saat önce.
- **Saat uygulamasında yedek kur:** telefonun kendi saat uygulamasında, sıradaki kalkış saatine alarm kurma ekranını açar.
- **Bilgi:** önerilerin dayandığı bilimsel çalışmalar ve kaynak listesi.
- **Görünüm:** Telefona göre, Gündüz ya da Gece.
- Plan ve işaretler yalnızca telefonda tutulur. Uygulamanın internet izni yoktur.
- **Yenilikler:** güncellemeden sonra bir kez gösterilir; Ayarlar → Hakkında → **Yenilikler** ile yeniden açılır.

## Nasıl çalışır

- Uygulamanın ekranları tek bir sayfadır: `app/src/main/assets/index.html`. Plan hesabı ve Türkçe ekler
  (`06:00'da`, `07:00'ye`, `18 Aralık'ta`) `app/src/main/assets/plan.js` içindedir.
- Sayfa planın günlerini hesaplar ve telefona bir liste gönderir: her gün için kalkış, yatma hatırlatması ve ışık zamanı;
  listenin sonundan sonra her gün aynı saatte tekrar edenler. `Zamanlayici.java` her tür için sıradakini kurar
  (kalkış alarmı `setAlarmClock` ile, yani durum çubuğunda alarm simgesiyle) ve biri çalınca bir sonrakini kurar.
  Liste, telefonun kilidi açılmadan da okunabilen depoda (`zamanlama.json`) tutulur.
- `AlarmEkrani.java`: kilit ekranının üstünde açılan alarm ekranı. `AlarmAlici.java`: alarm zamanı, bildirim düğmeleri,
  telefonun açılması, uygulamanın güncellenmesi ve saat değişikliği.
- `MainActivity.java`: sayfayı tam ekran açar (`https://appassets.androidplatform.net/`, dosyalar telefonun içinden gelir),
  geri tuşunu sayfaya iletir, izinleri sorar.

## Telefona kurmak

1. Deponun **Releases** sayfasını aç.
2. En üstteki **Uyan-1.0.N.apk** dosyasını indirip aç.
3. "Bilinmeyen uygulamalar" uyarısı çıkarsa bu kaynağa izin ver ve **Yükle**'ye bas.
4. İlk açılışta bildirim izni sorulunca **İzin ver**: alarm bildirimle çalar.

Yeni sürüm eskisinin üstüne kurulur; planın ve işaretlerin silinmez.

## Derleme ve denemeler

`main` dalına her yüklemede GitHub APK'yı derler, Android emülatöründe dener ve geçerse **Releases** sayfasına koyar
(Actions → Android APK). Emülatörün ekran görüntüleri ve özeti çalışmanın `emulator-ekran` paketindedir.
Derleme ya da deneme hata verirse kaydı Issues'a yazılır. Paketler `keys/` klasöründeki deneme anahtarıyla imzalanır.
Son paketin bir kopyası `apk` dalında, son emülatör denemesinin görüntüleri `deneme-ekran` dalında durur
(bu iki dal her derlemede baştan yazılır; geçmiş tutmaz).

Sürüm adı `app/build.gradle` içindeki `surumAdi` ile elle artırılır; aynı sürüm `index.html` içindeki `YENILIKLER` listesinin
başına ve aşağıdaki Yenilikler'e yazılır. Sürüm kodu derleme sırasından gelir, böylece her paket bir öncekinin üstüne kurulur.

- `node test/plan_test.js` — plan hesabı, gün sınırı, Türkçe ekler, telefona giden liste ve sürüm adlarının uyumu.
- `python3 test/ekran_test.py /tmp/uyan-ekran` — Playwright ile sayfayı telefon boyutunda açar, sahte bir telefon köprüsü takar,
  saati ilerleterek planı kurar, işaretler, adımı uzatır, ayarları değiştirir ve ekran görüntüleri alır.
- `test/emulator.sh` — iş akışında emülatörde çalışır: örnek planla sekmelerin görüntüsünü alır, alarmların kurulduğunu,
  ekran kapalıyken alarm ekranının açıldığını, **Ertele** ve **Kalktım**'ın çalıştığını ve çökme olmadığını denetler.

## Yenilikler

- **1.0.1** — İlk sürüm: kurulum ve önizleme; adım adım plan; kendini ayarlayan, kilit ekranında açılan ve ertelenebilen
  kalkış alarmı; yatma ve ışık hatırlatmaları; günün işaretleri ve saatinde kalkış serisi; adımı uzatma; Bilgi sekmesinde
  bilimsel kaynaklar; Gündüz ve Gece görünümü.
