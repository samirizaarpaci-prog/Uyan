// Uyan plan hesabının denemeleri. Çalıştırmak için: node test/plan_test.js
const assert = require('assert');
const fs = require('fs');
const path = require('path');
const U = require('../app/src/main/assets/plan.js');

const G = U.GUN;
const gun = s => U.gunNo(s);
const an = (tarih, saat) => U.gunNo(tarih) * G + U.dk(saat);
let sayi = 0;
const dene = (ad, f) => { f(); sayi++; };

dene('saat ve tarih', () => {
  assert.strictEqual(U.dk('02:00'), 120);
  assert.strictEqual(U.dk('6:05'), 365);
  assert.strictEqual(U.dk('24:00'), null);
  assert.strictEqual(U.dk(''), null);
  assert.strictEqual(U.ss(-60), '23:00');
  assert.strictEqual(U.ss(1500), '01:00');
  assert.strictEqual(U.gunYazi(U.gunNo('2026-12-31') + 1), '2027-01-01');
  assert.strictEqual(U.zamanYazi(an('2026-12-18', '09:30')), '2026-12-18 09:30');
  assert.strictEqual(U.zamanYazi(gun('2026-12-18') * G - 60), '2026-12-17 23:00');
  assert.strictEqual(U.zamanOku('2026-12-18 09:30'), an('2026-12-18', '09:30'));
  assert.strictEqual(U.tarihUzun(gun('2026-12-17')), '17 Aralık Perşembe');
  assert.strictEqual(U.tarihKisa(gun('2027-01-01')), '1 Oca');
  assert.strictEqual(U.sureYazi(480), '8 saat');
  assert.strictEqual(U.sureYazi(450), '7,5 saat');
  assert.strictEqual(U.sureYazi(435), '7 sa 15 dk');
  assert.strictEqual(U.farkYazi(-30), '30 dakika');
  assert.strictEqual(U.farkYazi(90), '1,5 saat');
});

dene('Türkçe ekler', () => {
  const e = (s, t) => U.saatEk(U.dk(s), t);
  assert.strictEqual(e('06:00', 'de'), "06:00'da");
  assert.strictEqual(e('06:00', 'e'), "06:00'ya");
  assert.strictEqual(e('07:00', 'de'), "07:00'de");
  assert.strictEqual(e('07:00', 'e'), "07:00'ye");
  assert.strictEqual(e('23:00', 'de'), "23:00'te");
  assert.strictEqual(e('23:00', 'e'), "23:00'e");
  assert.strictEqual(e('09:30', 'de'), "09:30'da");
  assert.strictEqual(e('09:30', 'e'), "09:30'a");
  assert.strictEqual(e('04:00', 'de'), "04:00'te");
  assert.strictEqual(e('05:00', 'de'), "05:00'te");
  assert.strictEqual(e('08:00', 'de'), "08:00'de");
  assert.strictEqual(e('10:00', 'de'), "10:00'da");
  assert.strictEqual(e('01:00', 'de'), "01:00'de");
  assert.strictEqual(e('02:00', 'e'), "02:00'ye");
  assert.strictEqual(e('00:00', 'de'), "00:00'da");
  assert.strictEqual(e('12:40', 'de'), "12:40'ta");
  assert.strictEqual(e('06:45', 'de'), "06:45'te");
  assert.strictEqual(e('20:00', 'de'), "20:00'de");
  assert.strictEqual(e('06:00', 'den'), "06:00'dan");
  assert.strictEqual(e('23:00', 'den'), "23:00'ten");
  assert.strictEqual(U.tarihEk(gun('2026-12-18'), 'de'), "18 Aralık'ta");
  assert.strictEqual(U.tarihEk(gun('2027-01-01'), 'de'), "1 Ocak'ta");
  assert.strictEqual(U.tarihEk(gun('2027-09-03'), 'de'), "3 Eylül'de");
  assert.strictEqual(U.tarihEk(gun('2027-04-03'), 'de'), "3 Nisan'da");
  assert.strictEqual(U.tarihEk(gun('2027-02-03'), 'de'), "3 Şubat'ta");
});

const ornek = (fazla) => Object.assign({
  yatSimdi: U.dk('02:00'), kalkSimdi: U.dk('10:00'), kalkHedef: U.dk('06:00'), sure: 420,
  adimDk: 30, adimGun: 2, baslangic: '2026-12-18', uzatma: {},
}, fazla || {});
const satir = (P, k) => U.ss(P.adimlar[k].yat) + '/' + U.ss(P.adimlar[k].kalk);

dene('erkene çekme: 02:00–10:00 → 7 saat, 06:00', () => {
  const P = U.planKur(ornek());
  assert.strictEqual(P.n, 8);
  assert.strictEqual(P.yon, -1);
  ['02:00/10:00', '01:30/09:30', '01:00/09:00', '00:30/08:30', '00:00/08:00', '23:30/07:30', '23:00/07:00', '23:00/06:30', '23:00/06:00']
    .forEach((s, k) => assert.strictEqual(satir(P, k), s, 'adım ' + k));
  assert.strictEqual(U.gunYazi(P.hedefGunu), '2027-01-01');
  assert.strictEqual(U.adimBul(P, gun('2026-12-17')), 0);
  assert.strictEqual(U.adimBul(P, gun('2026-12-18')), 1);
  assert.strictEqual(U.adimBul(P, gun('2026-12-19')), 1);
  assert.strictEqual(U.adimBul(P, gun('2026-12-20')), 2);
  assert.strictEqual(U.adimBul(P, gun('2026-12-31')), 7);
  assert.strictEqual(U.adimBul(P, gun('2027-01-01')), 8);
  assert.strictEqual(U.adimBul(P, gun('2027-05-01')), 8);
  // 23:00 yatış bir önceki takvim gününe düşer
  const o = U.olay(P, gun('2026-12-30'));
  assert.strictEqual(U.zamanYazi(o.yat), '2026-12-29 23:00');
  assert.strictEqual(U.zamanYazi(o.kalk), '2026-12-30 06:30');
  assert.deepStrictEqual(U.adimAraligi(P, 1), { ilk: gun('2026-12-18'), son: gun('2026-12-19') });
  assert.deepStrictEqual(U.adimAraligi(P, 8), { ilk: gun('2027-01-01'), son: null });
});

dene('6 saat hedefi', () => {
  const P = U.planKur(ornek({ sure: 360 }));
  ['02:00/10:00', '01:30/09:30', '01:00/09:00', '00:30/08:30', '00:00/08:00', '00:00/07:30', '00:00/07:00', '00:00/06:30', '00:00/06:00']
    .forEach((s, k) => assert.strictEqual(satir(P, k), s, 'adım ' + k));
});

dene('adımı uzatmak sonrakileri kaydırır', () => {
  const P = U.planKur(ornek({ uzatma: { 4: 1 } }));
  assert.strictEqual(U.gunYazi(P.ilk[4]), '2026-12-24');
  assert.strictEqual(U.gunYazi(P.ilk[5]), '2026-12-27');
  assert.strictEqual(U.gunYazi(P.hedefGunu), '2027-01-02');
  assert.strictEqual(U.adimBul(P, gun('2026-12-26')), 4);
});

dene('ileri alma ve uzayan uyku', () => {
  // 21:00–04:00 (7 saat) → 07:00 kalkış, 8 saat: kalkış 3 saat ileri, yatış 2 saat ileri
  const P = U.planKur({ yatSimdi: U.dk('21:00'), kalkSimdi: U.dk('04:00'), kalkHedef: U.dk('07:00'), sure: 480,
    adimDk: 30, adimGun: 1, baslangic: '2027-01-10' });
  assert.strictEqual(P.yon, 1);
  assert.strictEqual(P.n, 6);
  assert.strictEqual(satir(P, 1), '21:30/04:30');
  assert.strictEqual(satir(P, 4), '23:00/06:00');
  assert.strictEqual(satir(P, 6), '23:00/07:00');
  assert.strictEqual(P.hedef.sure, 480);
  // hiçbir ara adım iki ucun dışına çıkmaz
  P.adimlar.forEach(a => assert.ok(a.sure >= 420 && a.sure <= 480));
});

dene('değişiklik yoksa tek adım', () => {
  const P = U.planKur(ornek({ kalkHedef: U.dk('10:00'), sure: 480 }));
  assert.strictEqual(P.n, 0);
  assert.strictEqual(U.adimBul(P, gun('2027-03-01')), 0);
  assert.strictEqual(satir(P, 0), '02:00/10:00');
});

dene('15 dakikalık adımlar ve haftalık', () => {
  const P = U.planKur(ornek({ adimDk: 15, adimGun: 7 }));
  assert.strictEqual(P.n, 16);
  assert.strictEqual(satir(P, 1), '01:45/09:45');
  assert.strictEqual(P.hedefGunu - P.bas, 15 * 7);
});

dene('gün sınırı uykunun ortasıdır', () => {
  const P = U.planKur(ornek());
  // 17 Aralık 20:00: uyanık gün 17 Aralık; sıradaki gece 18 Aralık'ın adımı (01:30 / 09:30)
  let b = U.bugun(P, an('2026-12-17', '20:00'));
  assert.strictEqual(U.gunYazi(b.D), '2026-12-17');
  assert.strictEqual(b.evre, 'gun');
  assert.strictEqual(U.zamanYazi(b.gece.yat), '2026-12-18 01:30');
  assert.strictEqual(U.zamanYazi(b.gece.kalk), '2026-12-18 09:30');
  // 18 Aralık 01:00: hâlâ 17 Aralık'ın günü, yatış önde
  b = U.bugun(P, an('2026-12-18', '01:00'));
  assert.strictEqual(U.gunYazi(b.D), '2026-12-17');
  assert.strictEqual(b.evre, 'gun');
  // 03:00: yatış geçti
  b = U.bugun(P, an('2026-12-18', '03:00'));
  assert.strictEqual(b.evre, 'gec');
  // 06:00: uykunun ortası (05:30) geçti; 18 Aralık'ın günü başladı, kalkış önde
  b = U.bugun(P, an('2026-12-18', '06:00'));
  assert.strictEqual(U.gunYazi(b.D), '2026-12-18');
  assert.strictEqual(b.evre, 'uyku');
  assert.strictEqual(U.zamanYazi(b.gece.kalk), '2026-12-18 09:30');
  // 24 Aralık 12:00: 4. adım; bu gece 00:00 yatış, 08:00 kalkış
  b = U.bugun(P, an('2026-12-24', '12:00'));
  assert.strictEqual(b.gece.k, 4);
  assert.strictEqual(U.zamanYazi(b.gece.yat), '2026-12-25 00:00');
  // 30 Aralık 22:30: yatış 23:00 önde (bir önceki takvim gününde)
  b = U.bugun(P, an('2026-12-30', '22:30'));
  assert.strictEqual(U.gunYazi(b.D), '2026-12-30');
  assert.strictEqual(U.zamanYazi(b.gece.yat), '2026-12-30 23:00');
  assert.strictEqual(U.zamanYazi(b.gece.kalk), '2026-12-31 06:30');
});

dene('denetim', () => {
  assert.strictEqual(U.denetle(ornek()), null);
  assert.ok(U.denetle(ornek({ yatSimdi: U.dk('09:00') })));
  assert.ok(U.denetle(ornek({ kalkHedef: null })));
  assert.ok(U.denetle(ornek({ baslangic: '' })));
});

dene('telefona giden zamanlama', () => {
  const durum = { plan: ornek(), alarm: { acik: true, erteleDk: 10 }, hatirlat: { yat: true, yatOnce: 30, isik: true } };
  const z = U.zamanlama(durum, an('2026-12-17', '20:00'));
  assert.strictEqual(z.alarm.acik, true);
  const bul = (tur, zaman) => z.olaylar.find(o => o.tur === tur && o.zaman === zaman);
  const k = bul('kalk', '2026-12-18 09:30');
  assert.ok(k, 'ilk adımın alarmı');
  assert.strictEqual(k.metin, 'Adım 1/8 · Hedef 06:00');
  const y = bul('yat', '2026-12-18 01:00');
  assert.ok(y, 'ilk gecenin hatırlatması');
  assert.strictEqual(y.baslik, 'Yatmana 30 dakika kaldı');
  assert.strictEqual(y.metin, "01:30'da yatakta ol. Işığı kıs, ekranı bırak. Kalkış 09:30, öncekinden 30 dakika daha erken. Uyan seni 09:30'da uyandıracak.");
  assert.ok(!('alarmSaat' in y));
  assert.ok(bul('isik', '2026-12-18 09:35'), 'sabah ışığı');
  // adım değişmeyen gece
  assert.strictEqual(bul('yat', '2026-12-19 01:00').metin, "01:30'da yatakta ol. Işığı kıs, ekranı bırak. Uyan seni 09:30'da uyandıracak.");
  // 23:00 yatışın hatırlatması önceki akşam
  assert.ok(bul('yat', '2026-12-28 22:30'));
  assert.ok(bul('kalk', '2027-01-01 06:00'));
  assert.strictEqual(bul('kalk', '2027-01-01 06:00').metin, 'Hedef saatin. Bu düzeni koru.');
  assert.strictEqual(bul('kalk', '2026-12-17 10:00').metin, "Plan 18 Aralık'ta başlıyor.");
  // liste hedefin birkaç gün sonrasına kadar, sonra her gün tekrar
  const son = z.olaylar.filter(o => o.tur === 'kalk').map(o => o.zaman).sort().pop();
  assert.strictEqual(son, '2027-01-04 06:00');
  assert.deepStrictEqual(z.sonra.map(s => s.tur + ' ' + s.saat), ['kalk 06:00', 'yat 22:30', 'isik 06:05']);
  // alarm kapalıysa kalkış olayı yok; adım değişen gecede saat uygulaması önerilir
  const z2 = U.zamanlama(Object.assign({}, durum, { alarm: { acik: false, erteleDk: 10 } }), an('2026-12-17', '20:00'));
  assert.ok(!z2.olaylar.some(o => o.tur === 'kalk'));
  assert.ok(!z2.sonra.some(o => o.tur === 'kalk'));
  const y2 = z2.olaylar.find(o => o.tur === 'yat' && o.zaman === '2026-12-18 01:00');
  assert.strictEqual(y2.alarmSaat, '09:30');
  assert.ok(y2.metin.endsWith('Alarmını yeni saate kurmayı unutma.'));
  // plan yoksa boş
  assert.deepStrictEqual(U.zamanlama({ plan: null, alarm: { acik: true } }, 0).olaylar, []);
});

dene('ileri alırken ışık akşamdır', () => {
  const durum = { plan: { yatSimdi: U.dk('21:00'), kalkSimdi: U.dk('04:00'), kalkHedef: U.dk('07:00'), sure: 480,
    adimDk: 30, adimGun: 1, baslangic: '2027-01-10' }, alarm: { acik: false }, hatirlat: { yat: false, isik: true } };
  const z = U.zamanlama(durum, an('2027-01-09', '12:00'));
  // ilk gece 21:30 yatış (9 Ocak akşamı): ışık hatırlatması 3 saat önce
  const i = z.olaylar.find(o => o.tur === 'isik' && o.zaman === '2027-01-09 18:30');
  assert.ok(i, 'ilk akşamın ışık hatırlatması');
  assert.strictEqual(i.baslik, 'Akşam ışığı');
  assert.ok(z.olaylar.find(o => o.tur === 'isik' && o.zaman === '2027-01-10 19:00'), 'ikinci akşam (22:00 yatış)');
});

dene('sürüm adı her yerde aynı', () => {
  const kok = path.join(__dirname, '..');
  const gradle = fs.readFileSync(path.join(kok, 'app', 'build.gradle'), 'utf8');
  const v = /def surumAdi = '([^']+)'/.exec(gradle)[1];
  const sayfa = fs.readFileSync(path.join(kok, 'app', 'src', 'main', 'assets', 'index.html'), 'utf8');
  const ilk = /const YENILIKLER = \[\s*\{ v: '([^']+)'/.exec(sayfa);
  assert.ok(ilk, 'YENILIKLER listesi');
  assert.strictEqual(ilk[1], v, 'Yenilikler sürümü build.gradle ile aynı olmalı');
  const readme = fs.readFileSync(path.join(kok, 'README.md'), 'utf8');
  assert.ok(readme.includes('**' + v + '**'), "README'de bu sürümün yenilikleri olmalı");
});

console.log('Plan denemeleri geçti (' + sayi + ')');
