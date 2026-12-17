/* Uyan — plan hesabı ve Türkçe yazım yardımcıları.
   Sayfada window.UyanPlan olarak, denemelerde (Node) require ile kullanılır.

   Zaman birimi dakikadır. "Mutlak dakika" = gün numarası × 1440 + günün dakikası (yerel saat).
   Plan günü D: o günün sabahki kalkışı ve ondan önceki gecenin yatışı aynı adıma aittir.
   Adımların saatleri D gününün gece yarısına göre "açık" dakikadır: 23:00 yatış −60, 01:30 yatış 90 olarak tutulur. */
(function (kok) {
  'use strict';

  const GUN = 1440;
  const iki = n => String(n).padStart(2, '0');
  const mod = (a, b) => ((a % b) + b) % b;

  /* ───────── Saat ve tarih ───────── */

  /** "SS:DD" → dakika (0–1439); bozuksa null. */
  function dk(s) {
    const m = /^(\d{1,2}):(\d{2})$/.exec(String(s || '').trim());
    if (!m) return null;
    const h = +m[1], d = +m[2];
    if (h > 23 || d > 59) return null;
    return h * 60 + d;
  }

  /** Dakika → "SS:DD" (gün içine katlanır). */
  function ss(m) {
    m = mod(Math.round(m), GUN);
    return iki(Math.floor(m / 60)) + ':' + iki(m % 60);
  }

  /** "YYYY-AA-GG" → gün numarası (1970-01-01 = 0). Yaz saati etkilemez. */
  function gunNo(s) {
    const p = String(s).split('-').map(Number);
    return Math.round(Date.UTC(p[0], p[1] - 1, p[2]) / 864e5);
  }

  /** Gün numarası → "YYYY-AA-GG". */
  function gunYazi(n) {
    const d = new Date(n * 864e5);
    return d.getUTCFullYear() + '-' + iki(d.getUTCMonth() + 1) + '-' + iki(d.getUTCDate());
  }

  /** Mutlak dakika → "YYYY-AA-GG SS:DD" (telefona giden biçim). */
  function zamanYazi(m) {
    m = Math.round(m);
    return gunYazi(Math.floor(m / GUN)) + ' ' + ss(m);
  }

  /** "YYYY-AA-GG SS:DD" → mutlak dakika; bozuksa null. */
  function zamanOku(s) {
    const m = /^(\d{4}-\d{2}-\d{2}) (\d{2}:\d{2})$/.exec(String(s || '').trim());
    if (!m) return null;
    const d = dk(m[2]);
    return d === null ? null : gunNo(m[1]) * GUN + d;
  }

  /** Şimdiki yerel zaman → mutlak dakika (saniyeler kesirli). */
  function simdiDakika(t) {
    const d = t instanceof Date ? t : new Date(t === undefined ? Date.now() : t);
    const g = gunNo(d.getFullYear() + '-' + iki(d.getMonth() + 1) + '-' + iki(d.getDate()));
    return g * GUN + d.getHours() * 60 + d.getMinutes() + d.getSeconds() / 60;
  }

  const AYLAR = ['Ocak', 'Şubat', 'Mart', 'Nisan', 'Mayıs', 'Haziran', 'Temmuz', 'Ağustos', 'Eylül', 'Ekim', 'Kasım', 'Aralık'];
  const AY_KISA = ['Oca', 'Şub', 'Mar', 'Nis', 'May', 'Haz', 'Tem', 'Ağu', 'Eyl', 'Eki', 'Kas', 'Ara'];
  const GUNLER = ['Pazar', 'Pazartesi', 'Salı', 'Çarşamba', 'Perşembe', 'Cuma', 'Cumartesi'];

  function tarihParca(n) {
    const d = new Date(n * 864e5);
    return { y: d.getUTCFullYear(), a: d.getUTCMonth(), g: d.getUTCDate(), hg: d.getUTCDay() };
  }
  /** 18 Aralık */
  function tarih(n) { const t = tarihParca(n); return t.g + ' ' + AYLAR[t.a]; }
  /** 18 Aralık Perşembe */
  function tarihUzun(n) { const t = tarihParca(n); return t.g + ' ' + AYLAR[t.a] + ' ' + GUNLER[t.hg]; }
  /** 18 Ara */
  function tarihKisa(n) { const t = tarihParca(n); return t.g + ' ' + AY_KISA[t.a]; }
  function gunAdi(n) { return GUNLER[tarihParca(n).hg]; }

  /* ───────── Türkçe ekler ───────── */

  const KALIN = 'aıou', INCE = 'eiöü', SERT = 'çfhkpsşt';
  const SAYI = { 1: 'bir', 2: 'iki', 3: 'üç', 4: 'dört', 5: 'beş', 6: 'altı', 7: 'yedi', 8: 'sekiz', 9: 'dokuz',
    10: 'on', 20: 'yirmi', 30: 'otuz', 40: 'kırk', 50: 'elli' };

  /** Saat okunurken söylenen son kelime: 06:00 → "altı", 09:30 → "otuz", 23:00 → "üç". */
  function sonKelime(m) {
    m = mod(Math.round(m), GUN);
    const s = Math.floor(m / 60), d = m % 60;
    const x = d === 0 ? s : d;
    if (x === 0) return 'sıfır';
    return x % 10 ? SAYI[x % 10] : SAYI[x];
  }

  /** Kelimeye ek: tur 'de' (-da/-de/-ta/-te), 'e' (-a/-e/-ya/-ye), 'den' (-dan/-den/-tan/-ten). */
  function kelimeEki(w, tur) {
    const k = w.toLocaleLowerCase('tr');
    let sesli = 'e';
    for (let i = k.length - 1; i >= 0; i--) {
      if (KALIN.includes(k[i])) { sesli = 'a'; break; }
      if (INCE.includes(k[i])) { sesli = 'e'; break; }
    }
    const son = k[k.length - 1];
    if (tur === 'e') return ((KALIN + INCE).includes(son) ? 'y' : '') + sesli;
    return (SERT.includes(son) ? 't' : 'd') + sesli + (tur === 'den' ? 'n' : '');
  }

  /** "06:00'da", "07:00'ye", "23:00'ten". */
  function saatEk(m, tur) { return ss(m) + "'" + kelimeEki(sonKelime(m), tur); }

  /** "18 Aralık'ta", "1 Ocak'a". */
  function tarihEk(n, tur) { const t = tarihParca(n); return t.g + ' ' + AYLAR[t.a] + "'" + kelimeEki(AYLAR[t.a], tur); }

  /** 480 → "8 saat", 450 → "7,5 saat", 435 → "7 sa 15 dk". */
  function sureYazi(m) {
    m = Math.round(m);
    const h = Math.floor(m / 60), r = m % 60;
    if (!r) return h + ' saat';
    if (r === 30) return h + ',5 saat';
    return h ? h + ' sa ' + r + ' dk' : r + ' dk';
  }

  /** 30 → "30 dakika", 90 → "1,5 saat", 60 → "1 saat". */
  function farkYazi(m) {
    m = Math.abs(Math.round(m));
    if (m < 60) return m + ' dakika';
    return sureYazi(m);
  }

  /* ───────── Plan ───────── */

  /** a saatinden b saatine en kısa yol (dakika, −720 < fark ≤ 720). Eksi: erkene, artı: ileriye. */
  function yonluFark(a, b) {
    let d = mod(b - a, GUN);
    if (d > 720) d -= GUN;
    return d;
  }

  /** Şimdiki uyku süresi (dakika). */
  function simdikiSure(p) { return mod(p.kalkSimdi - p.yatSimdi, GUN); }

  /**
   * Planı kurar. p: { yatSimdi, kalkSimdi, kalkHedef, sure, adimDk, adimGun, baslangic, uzatma }
   * Yatış ve kalkış her adımda adimDk kadar hedefe yaklaşır; hedefe önce varan orada durur.
   */
  function planKur(p) {
    const sure0 = simdikiSure(p);
    const kalk0 = p.kalkSimdi;
    const yat0 = kalk0 - sure0;
    const fark = yonluFark(p.kalkSimdi, p.kalkHedef);
    const kalkH = kalk0 + fark;
    const yatH = kalkH - p.sure;
    const farkY = yatH - yat0;
    const s = Math.max(5, p.adimDk | 0);
    const n = Math.max(Math.ceil(Math.abs(fark) / s), Math.ceil(Math.abs(farkY) / s));
    const adimlar = [];
    for (let k = 0; k <= n; k++) {
      const kalk = kalk0 + Math.sign(fark) * Math.min(k * s, Math.abs(fark));
      const yat = yat0 + Math.sign(farkY) * Math.min(k * s, Math.abs(farkY));
      adimlar.push({ k, kalk, yat, sure: kalk - yat });
    }
    const adimGun = Math.max(1, p.adimGun | 0);
    const uz = p.uzatma || {};
    const uzunluk = k => adimGun + Math.max(0, uz[k] | 0);
    const bas = gunNo(p.baslangic);
    const ilk = [null];
    let g = bas;
    for (let k = 1; k <= n; k++) {
      ilk[k] = g;
      if (k < n) g += uzunluk(k);
    }
    return {
      p, n, adimlar, fark, farkY, sure0,
      yon: Math.sign(fark),       // −1 erkene çekiyor, 1 ileri alıyor, 0 kalkış aynı
      bas, ilk, uzunluk,
      hedefGunu: n ? ilk[n] : bas, // hedef saatlerin başladığı gün
      hedef: adimlar[n],
    };
  }

  /** Plan gününün adımı (0: plan başlamadan önceki düzen). */
  function adimBul(P, gun) {
    if (!P.n || gun < P.bas) return 0;
    for (let k = P.n; k >= 1; k--) if (gun >= P.ilk[k]) return k;
    return 0;
  }

  /** Plan gününün olayları (mutlak dakika): sabahki kalkış ve ondan önceki gecenin yatışı. */
  function olay(P, gun) {
    const a = P.adimlar[adimBul(P, gun)];
    return { gun, k: a.k, kalk: gun * GUN + a.kalk, yat: gun * GUN + a.yat, sure: a.sure };
  }

  /** Şu an hangi plan gününün içindeyiz? Gün, uykunun ortasında başlar (kalkıştan birkaç saat önce). */
  function aktifGun(P, simdi) {
    const T = Math.floor(simdi / GUN);
    let D = T - 3;
    for (let d = T - 3; d <= T + 2; d++) {
      const o = olay(P, d);
      if ((o.yat + o.kalk) / 2 <= simdi) D = d;
    }
    return D;
  }

  /**
   * Bugün ekranının durumu.
   * evre 'gun': uyanık gün, sıradaki yatış önde. 'gec': yatış saati geçti. 'uyku': gecenin ikinci yarısı, kalkış önde.
   * gece: sıradaki yatış ve kalkışın plan günü.
   */
  function bugun(P, simdi) {
    const D = aktifGun(P, simdi);
    const o = olay(P, D);
    if (simdi < o.kalk) return { D, evre: 'uyku', gece: o };
    const s = olay(P, D + 1);
    return { D, evre: simdi >= s.yat ? 'gec' : 'gun', gece: s };
  }

  /** Adımın gün aralığı: { ilk, son } (son: null → bitişsiz, hedef adımı). */
  function adimAraligi(P, k) {
    if (k === 0) return { ilk: null, son: P.bas - 1 };
    const ilk = P.ilk[k];
    return { ilk, son: k < P.n ? ilk + P.uzunluk(k) - 1 : null };
  }

  /** Kalkışın takvim günü (kalkış gece yarısını aşarsa plan gününden farklı olabilir). */
  function kalkisGunu(P, gun) { return Math.floor(olay(P, gun).kalk / GUN); }

  /** Kurulum formundaki değerlerin denetimi. Hata yoksa null. */
  function denetle(p) {
    if (p.yatSimdi === null || p.kalkSimdi === null || p.kalkHedef === null) return 'Saatlerin hepsini gir.';
    const s0 = simdikiSure(p);
    if (s0 < 180 || s0 > 840) return 'Şu anki yatış ve kalkış arasında ' + sureYazi(s0) + ' var. Saatleri kontrol et.';
    if (!(p.sure >= 240 && p.sure <= 720)) return 'Uyku süresini seç.';
    if (!/^\d{4}-\d{2}-\d{2}$/.test(String(p.baslangic || ''))) return 'Başlangıç gününü seç.';
    return null;
  }

  /* ───────── Telefona giden zamanlama ───────── */

  /** Kalkış alarmının altında görünen kısa yazı. */
  function kalkMetni(P, o) {
    const H = P.hedef;
    if (o.k === 0 && P.n) return 'Plan ' + tarihEk(P.bas, 'de') + ' başlıyor.';
    if (o.k < P.n) return 'Adım ' + o.k + '/' + P.n + ' · Hedef ' + ss(H.kalk);
    return 'Hedef saatin. Bu düzeni koru.';
  }

  function yatMetinleri(P, d, once, alarmAcik) {
    const o = olay(P, d), on = olay(P, d - 1);
    const a = P.adimlar[o.k], b = P.adimlar[on.k];
    const degisim = a.kalk - b.kalk;
    const baslik = once > 0 ? 'Yatmana ' + once + ' dakika kaldı' : 'Yatma vakti';
    let metin = saatEk(o.yat, 'de') + ' yatakta ol. Işığı kıs, ekranı bırak.';
    if (degisim) metin += ' Kalkış ' + ss(o.kalk) + ', öncekinden ' + farkYazi(degisim) + ' daha ' + (degisim < 0 ? 'erken.' : 'geç.');
    if (alarmAcik) metin += ' Uyan seni ' + saatEk(o.kalk, 'de') + ' uyandıracak.';
    else if (degisim) metin += ' Alarmını yeni saate kurmayı unutma.';
    return { baslik, metin, alarmSaat: !alarmAcik && degisim ? ss(o.kalk) : '' };
  }

  /** Işık hatırlatması: erkene çekerken sabah, ileri alırken akşam. */
  function isikOlayi(P, o) {
    if (P.yon > 0) {
      return { zaman: o.yat - 180, baslik: 'Akşam ışığı',
        metin: 'Yatmana 3 saat var. Aydınlık bir yerde kal; iç saatin ileri kayar. Son saatte ışığı kıs.' };
    }
    return { zaman: o.kalk + 5, baslik: 'Günaydın, ışık zamanı',
      metin: 'Perdeyi aç ya da dışarı çık. İlk yarım saat aydınlıkta kal; iç saatin öne kayar.' };
  }

  /**
   * Telefonun kuracağı alarm ve hatırlatmalar.
   * olaylar: planın sonuna kadar her gün; sonra: listeden sonra her gün aynı saatte tekrar edenler.
   */
  function zamanlama(durum, simdi) {
    const alarm = durum.alarm || {}, hat = durum.hatirlat || {};
    const cikti = { surum: 1, alarm: { acik: false, erteleDk: alarm.erteleDk || 10 }, olaylar: [], sonra: [] };
    if (!durum.plan || denetle(durum.plan)) return cikti;
    const P = planKur(durum.plan);
    const alarmAcik = !!alarm.acik, yatAcik = !!hat.yat, isikAcik = !!hat.isik;
    const once = Math.max(0, hat.yatOnce | 0);
    cikti.alarm.acik = alarmAcik;
    const D0 = aktifGun(P, simdi) - 1;
    const son = Math.min(Math.max(P.hedefGunu + 3, D0 + 4), D0 + 400);
    for (let d = D0; d <= son; d++) {
      const o = olay(P, d);
      if (alarmAcik) cikti.olaylar.push({ tur: 'kalk', zaman: zamanYazi(o.kalk), baslik: 'Günaydın', metin: kalkMetni(P, o) });
      if (yatAcik) {
        const y = yatMetinleri(P, d, once, alarmAcik);
        const ol = { tur: 'yat', zaman: zamanYazi(o.yat - once), baslik: y.baslik, metin: y.metin };
        if (y.alarmSaat) ol.alarmSaat = y.alarmSaat;
        cikti.olaylar.push(ol);
      }
      if (isikAcik) {
        const i = isikOlayi(P, o);
        cikti.olaylar.push({ tur: 'isik', zaman: zamanYazi(i.zaman), baslik: i.baslik, metin: i.metin });
      }
    }
    const H = olay(P, son + 1);
    if (alarmAcik) cikti.sonra.push({ tur: 'kalk', saat: ss(H.kalk), baslik: 'Günaydın', metin: 'Hedef saatin. Bu düzeni koru.' });
    if (yatAcik) {
      cikti.sonra.push({ tur: 'yat', saat: ss(H.yat - once), baslik: once > 0 ? 'Yatmana ' + once + ' dakika kaldı' : 'Yatma vakti',
        metin: saatEk(H.yat, 'de') + ' yatakta ol. Işığı kıs, ekranı bırak.' + (alarmAcik ? ' Uyan seni ' + saatEk(H.kalk, 'de') + ' uyandıracak.' : '') });
    }
    if (isikAcik) {
      const i = isikOlayi(P, H);
      cikti.sonra.push({ tur: 'isik', saat: ss(i.zaman), baslik: i.baslik, metin: i.metin });
    }
    return cikti;
  }

  const UyanPlan = {
    GUN, dk, ss, gunNo, gunYazi, zamanYazi, zamanOku, simdiDakika,
    AYLAR, GUNLER, tarih, tarihUzun, tarihKisa, gunAdi, tarihParca,
    sonKelime, kelimeEki, saatEk, tarihEk, sureYazi, farkYazi,
    yonluFark, simdikiSure, planKur, adimBul, olay, aktifGun, bugun, adimAraligi, kalkisGunu, denetle,
    kalkMetni, zamanlama,
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = UyanPlan;
  else kok.UyanPlan = UyanPlan;
})(typeof window !== 'undefined' ? window : globalThis);
