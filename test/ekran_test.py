"""Uyan uygulama sayfasının uçtan uca denemesi.

Kullanım: python3 test/ekran_test.py [ekran_goruntusu_klasoru]
Sayfayı telefon boyutunda açar, sahte bir telefon köprüsü (UyanAndroid) takar, saati elle ilerletir,
planı kurar, işaretler, adımı uzatır, ayarları değiştirir ve her adımda ekran görüntüsü alır.
"""
import datetime
import functools
import http.server
import json
import os
import socketserver
import sys
import threading

from playwright.sync_api import sync_playwright

KOK = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets')
CIKTI = sys.argv[1] if len(sys.argv) > 1 else '/tmp/uyan-ekran'
os.makedirs(CIKTI, exist_ok=True)
PORT = 8871
TR = datetime.timezone(datetime.timedelta(hours=3))

SAHTE_KOPRU = """
window.__kopru = [];
window.__izin = sessionStorage.getItem('izin') || 'kapali';  // yeniden yüklemede izin hatırlanır
window.__tam = 'acik';
window.__kalkis = '';
window.__sistemGece = false;
window.UyanAndroid = {
  planla(j) { window.__kopru.push(['planla', JSON.parse(j)]); },
  sonrakiAlarm() { return ''; },
  kalkisKaydi() { return window.__kalkis; },
  bildirimIzni() { return window.__izin; },
  bildirimIzniIste() { window.__kopru.push(['bildirimIzniIste']); setTimeout(() => { window.__izin = 'acik'; sessionStorage.setItem('izin', 'acik'); window.uyanIzin(true); }, 30); },
  bildirimAyarlari() { window.__kopru.push(['bildirimAyarlari']); },
  tamEkranIzni() { return window.__tam; },
  tamEkranAyari() { window.__kopru.push(['tamEkranAyari']); },
  kesinAlarm() { return true; },
  kesinAlarmAyari() { window.__kopru.push(['kesinAlarmAyari']); },
  alarmiDene() { window.__kopru.push(['alarmiDene']); },
  saatUygulamasi(s) { window.__kopru.push(['saatUygulamasi', s]); return true; },
  tema(t) { window.__kopru.push(['tema', t]); },
  sistemGece() { return window.__sistemGece; },
  surum() { return '1.0.1'; },
};
"""


class Sessiz(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a):
        pass


def sunucu():
    socketserver.TCPServer.allow_reuse_address = True
    s = socketserver.TCPServer(('127.0.0.1', PORT), functools.partial(Sessiz, directory=KOK))
    threading.Thread(target=s.serve_forever, daemon=True).start()
    return s


def zaman(y, a, g, s=0, d=0):
    return datetime.datetime(y, a, g, s, d, tzinfo=TR)


def main():
    srv = sunucu()
    hatalar = []
    adim = [0]

    with sync_playwright() as pw:
        tarayici = pw.chromium.launch()
        ctx = tarayici.new_context(viewport={'width': 390, 'height': 844}, device_scale_factor=2,
                                   locale='tr-TR', timezone_id='Europe/Istanbul')
        sayfa = ctx.new_page()
        sayfa.add_init_script(SAHTE_KOPRU)
        sayfa.on('pageerror', lambda e: hatalar.append('pageerror: ' + str(e)))
        sayfa.on('console', lambda m: hatalar.append('console: ' + m.text) if m.type == 'error' else None)
        sayfa.clock.install(time=zaman(2026, 12, 17, 20, 0))
        sayfa.goto(f'http://127.0.0.1:{PORT}/index.html')

        def resim(ad, tam=True):
            adim[0] += 1
            sayfa.screenshot(path=os.path.join(CIKTI, f'{adim[0]:02d}-{ad}.png'), full_page=tam)

        def metin(sec):
            return sayfa.locator(sec).inner_text()

        def son_plan():
            k = sayfa.evaluate('window.__kopru')
            p = [x[1] for x in k if x[0] == 'planla']
            assert p, 'telefona plan gitmedi'
            return p[-1]

        def durum():
            return sayfa.evaluate("JSON.parse(localStorage.getItem('uyan.durum.v1'))")

        def bekle(ms=200):
            sayfa.clock.run_for(ms)

        # ── 1. İlk açılış: kurulum açık ──
        assert sayfa.locator('#kurulum').is_visible(), 'ilk açılışta kurulum açılmalı'
        assert metin('#kurulum-baslik') == 'Planını kur'
        assert 'Saatleri girince' in metin('#k-onizleme')
        assert sayfa.input_value('#k-bas') == '2026-12-18', 'başlangıç yarın olmalı'
        assert sayfa.locator('#diyalog-zemin').is_hidden(), 'yeni kurulumda Yenilikler açılmaz'
        sayfa.wait_for_timeout(400)
        g = sayfa.evaluate("[document.querySelector('#k-hedef').getBoundingClientRect().width, document.querySelector('#k-sure').getBoundingClientRect().width]")
        assert abs(g[0] - g[1]) < 1, f'saat kutusu sütunu doldurmalı: {g}'
        assert sayfa.locator('.saat-kutu.saat-bos').count() == 3, 'boş saat kutularında "Saat seç" yazmalı'
        resim('kurulum-bos', tam=False)

        # Eksik bilgiyle kaydetme denemesi
        sayfa.click('#k-kaydet')
        assert sayfa.locator('#kurulum').is_visible()

        sayfa.fill('#k-yat', '02:00')
        sayfa.fill('#k-kalk', '10:00')
        assert sayfa.locator('.saat-kutu.saat-bos').count() == 1
        assert sayfa.input_value('#k-sure') == '480', 'süre şimdiki süreye göre önerilmeli'
        sayfa.fill('#k-hedef', '06:00')
        sayfa.select_option('#k-sure', '420')
        on = metin('#k-onizleme')
        assert '8 adımda hedefe' in on, on
        assert '14 gün · 1 Ocak' in on, on
        assert 'Hedef · 1 Oca\n23:00 – 06:00' in on, on
        assert "İlk gece 01:30'da yat, 18 Aralık sabahı 09:30'da kalk." in on, on
        sayfa.select_option('#k-sure', '360')
        assert sayfa.locator('#k-sure-not').is_visible(), '6 saatte uyarı görünmeli'
        sayfa.select_option('#k-sure', '420')
        assert sayfa.locator('#k-sure-not').is_hidden()
        # Özel hız seçenekleri
        sayfa.click('label.hiz:has(input[value="ozel"])')
        assert sayfa.locator('#k-ozel').is_visible()
        sayfa.select_option('#k-adim', '60')
        sayfa.select_option('#k-gun', '1')
        assert '45 dakikadan hızlı' in metin('#k-onizleme')
        sayfa.click('label.hiz:has(input[value="dengeli"])')
        assert sayfa.locator('#k-ozel').is_hidden()
        sayfa.locator('#kurulum').evaluate('e => e.scrollTop = 0')
        resim('kurulum-dolu', tam=False)
        sayfa.locator('#kurulum').evaluate('e => e.scrollTop = e.scrollHeight')
        resim('kurulum-onizleme', tam=False)

        sayfa.click('#k-kaydet')
        bekle()
        assert sayfa.locator('#kurulum').is_hidden(), 'kayıttan sonra kurulum kapanmalı'
        assert 'Plan kuruldu' in metin('#tost')
        saatler = sayfa.locator('.saat b').all_inner_texts()
        assert saatler == ['01:30', '09:30'], saatler
        assert 'Plan bu gece başlıyor' in metin('.cip'), metin('.cip')
        assert 'Yarın kalk' in metin('.saatler')
        assert 'Bu gece yat' in metin('.saatler')
        assert 'Yatmana 5 saat 30 dakika var.' in metin('.gok-not'), metin('.gok-not')
        assert 'Sonraki adım 20 Aralık: 01:00 – 09:00' in metin('.sonraki'), metin('.sonraki')
        k = sayfa.evaluate('window.__kopru')
        assert any(x[0] == 'bildirimIzniIste' for x in k), 'bildirim izni istenmeli'
        z = son_plan()
        kalk = [o for o in z['olaylar'] if o['tur'] == 'kalk']
        assert any(o['zaman'] == '2026-12-18 09:30' and o['metin'] == 'Adım 1/8 · Hedef 06:00' for o in kalk), kalk[:4]
        assert any(o['tur'] == 'yat' and o['zaman'] == '2026-12-18 01:00' for o in z['olaylar'])
        assert z['sonra'][0] == {'tur': 'kalk', 'saat': '06:00', 'baslik': 'Günaydın', 'metin': 'Hedef saatin. Bu düzeni koru.'}, z['sonra']
        assert 'Alarm kurulu' in metin('.serit'), metin('.serit')
        assert "Yarın 09:30'da çalacak" in metin('.serit'), metin('.serit')
        resim('bugun-ilk')

        # ── 2. İşaretler ve seri ──
        sayfa.click('label.isaret:has(input[data-isaret="kalk"])')
        assert durum()['isaret']['2026-12-17']['kalk'] is True
        assert 'Saatinde kalkış serisi: 1 gün' in metin('.seri'), metin('.seri')

        # ── 3. Bir hafta sonra: 4. adım ──
        sayfa.clock.set_system_time(zaman(2026, 12, 24, 12, 0))
        sayfa.evaluate('window.uyanOnPlan()')
        assert metin('.cip') == 'Adım 4/8', metin('.cip')
        assert sayfa.locator('.saat b').all_inner_texts() == ['00:00', '08:00']
        for g in ['2026-12-21', '2026-12-22', '2026-12-23', '2026-12-24']:
            sayfa.evaluate(f"(() => {{ const d = JSON.parse(localStorage.getItem('uyan.durum.v1')); d.isaret['{g}'] = {{kalk: true, isik: true}}; localStorage.setItem('uyan.durum.v1', JSON.stringify(d)); }})()")
        sayfa.reload()
        bekle()
        assert 'Saatinde kalkış serisi: 4 gün' in metin('.seri'), metin('.seri')
        assert sayfa.locator('.gecmis .dolu').count() == 5
        resim('bugun-adim4')

        # Adımı uzat
        sayfa.click('[data-eylem="uzat"]')
        assert 'Hedefe varış: 2 Ocak' in metin('#tost'), metin('#tost')
        assert durum()['plan']['uzatma'] == {'4': 1}
        assert 'Bu adım 1 gün uzatıldı.' in metin('.zor')
        sayfa.click('[data-eylem="tost-eylem"]')  # Geri al
        assert durum()['plan']['uzatma'] == {}
        sayfa.click('[data-eylem="uzat"]')
        assert durum()['plan']['uzatma'] == {'4': 1}

        # ── 4. Plan sekmesi ──
        sayfa.click('#menu button[data-sekme="plan"]')
        satirlar = sayfa.locator('#sayfa-plan tbody tr')
        assert satirlar.count() == 9
        assert '+1 gün uzatıldı' in satirlar.nth(4).inner_text()
        assert '24–26 Ara' in satirlar.nth(4).inner_text(), satirlar.nth(4).inner_text()
        assert "2 Ocak'tan" in satirlar.nth(8).inner_text(), satirlar.nth(8).inner_text()
        assert 'simdi' in (satirlar.nth(4).get_attribute('class') or '')
        assert 'Kalkışı 4 saat erkene çekiyorsun.' in metin('#sayfa-plan .olgular')
        assert 'Uyku süresi: 8 saat → 7 saat.' in metin('#sayfa-plan .olgular')
        tw = sayfa.evaluate("[document.querySelector('.tablo-kutu').scrollWidth, document.querySelector('.tablo-kutu').clientWidth]")
        assert tw[0] <= tw[1], f'adım tablosu ekrana sığmalı: {tw}'
        resim('plan')

        # ── 5. Bilgi ──
        sayfa.click('#menu button[data-sekme="bilgi"]')
        assert 'Eastman' in metin('#sayfa-bilgi')
        assert sayfa.locator('#sayfa-bilgi .kaynaklar li').count() == 9
        resim('bilgi')

        # ── 6. Ayarlar ──
        sayfa.click('#menu button[data-sekme="ayarlar"]')
        resim('ayarlar')
        sayfa.click('[data-eylem="alarm-dene"]')
        assert any(x[0] == 'alarmiDene' for x in sayfa.evaluate('window.__kopru'))
        sayfa.click('[data-eylem="saat-uygulamasi"]')
        assert ['saatUygulamasi', '08:00'] in sayfa.evaluate('window.__kopru')
        sayfa.click('label.ayar-sira:has(input[data-ayar="alarm.acik"])')
        z = son_plan()
        assert not any(o['tur'] == 'kalk' for o in z['olaylar']), 'alarm kapalıyken kalkış olayı olmamalı'
        assert z['alarm']['acik'] is False
        degisen = [o for o in z['olaylar'] if o['tur'] == 'yat' and o.get('alarmSaat')]
        assert degisen, 'adım değişen gecede saat uygulaması önerilmeli'
        sayfa.select_option('select[data-ayar="hatirlat.yatOnce"]', '45')
        assert son_plan()['olaylar'][0]['baslik'] in ('Yatmana 45 dakika kaldı',), son_plan()['olaylar'][0]
        sayfa.click('label.ayar-sira:has(input[data-ayar="hatirlat.isik"])')
        assert any(o['tur'] == 'isik' for o in son_plan()['olaylar'])
        sayfa.click('label.ayar-sira:has(input[data-ayar="alarm.acik"])')
        assert son_plan()['alarm']['acik'] is True
        # Tam ekran izni kapalıysa uyarı
        sayfa.evaluate("window.__tam = 'kapali'")
        sayfa.click('#menu button[data-sekme="bugun"]')
        assert 'Kilit ekranında açılmaz' in metin('#sayfa-bugun')
        sayfa.evaluate("window.__tam = 'acik'")

        # ── 7. Gece görünümü ──
        sayfa.click('#menu button[data-sekme="ayarlar"]')
        sayfa.click('[data-eylem="tema"][data-tema="gece"]')
        assert sayfa.evaluate('document.body.dataset.tema') == 'gece'
        assert ['tema', 'gece'] in sayfa.evaluate('window.__kopru')
        sayfa.click('#menu button[data-sekme="bugun"]')
        resim('bugun-gece')
        sayfa.click('#menu button[data-sekme="plan"]')
        resim('plan-gece')
        sayfa.click('#menu button[data-sekme="ayarlar"]')
        resim('ayarlar-gece')
        sayfa.click('[data-eylem="tema"][data-tema="sistem"]')
        assert sayfa.evaluate('document.body.dataset.tema') == 'gunduz'
        sayfa.evaluate('window.__sistemGece = true; window.uyanSistemTema(true)')
        assert sayfa.evaluate('document.body.dataset.tema') == 'gece'
        sayfa.evaluate('window.__sistemGece = false; window.uyanSistemTema(false)')

        # ── 8. Planı değiştir: bu geceki adımdan başlar ──
        sayfa.click('#sayfa-ayarlar [data-eylem="kurulum"]')
        assert metin('#kurulum-baslik') == 'Planı değiştir'
        assert sayfa.input_value('#k-yat') == '00:00'
        assert sayfa.input_value('#k-kalk') == '08:00'
        assert sayfa.input_value('#k-hedef') == '06:00'
        assert sayfa.input_value('#k-bas') == '2026-12-26'
        assert 'bu geceki adımdan' in metin('#kurulum')
        assert sayfa.evaluate('window.uyanGeri()') is True
        assert sayfa.locator('#kurulum').is_hidden()

        # ── 9. Alarmdaki "Kalktım" işareti koyar ──
        sayfa.evaluate("window.__kalkis = JSON.stringify({plan: '2026-12-25 08:00', basildi: '2026-12-25 08:07'})")
        sayfa.clock.set_system_time(zaman(2026, 12, 25, 8, 10))
        sayfa.evaluate('window.uyanOnPlan()')
        assert durum()['isaret']['2026-12-25']['kalk'] is True
        assert 'Saatinde kalktım' in metin('#tost')
        # aynı kayıt ikinci kez uygulanmaz
        sayfa.click('#menu button[data-sekme="bugun"]')
        sayfa.click('label.isaret:has(input[data-isaret="kalk"])')
        sayfa.evaluate('window.uyanOnPlan()')
        assert durum()['isaret']['2026-12-25']['kalk'] is False
        # geç basıldıysa işaret konmaz
        sayfa.evaluate("window.__kalkis = JSON.stringify({plan: '2026-12-26 08:00', basildi: '2026-12-26 09:10'})")
        sayfa.clock.set_system_time(zaman(2026, 12, 26, 9, 15))
        sayfa.evaluate('window.uyanOnPlan()')
        assert not durum()['isaret'].get('2026-12-26', {}).get('kalk')

        # ── 10. Gecenin içinde ve hedefte ──
        sayfa.clock.set_system_time(zaman(2026, 12, 27, 0, 40))
        sayfa.evaluate('window.uyanOnPlan()')
        assert 'geçti' in metin('.saatler'), metin('.saatler')
        resim('bugun-gec', tam=False)
        sayfa.clock.set_system_time(zaman(2026, 12, 27, 5, 0))
        sayfa.evaluate('window.uyanOnPlan()')
        assert 'Uyku vakti' in metin('.gok-not'), metin('.gok-not')
        assert 'Bu sabah kalk' in metin('.saatler')
        sayfa.clock.set_system_time(zaman(2027, 1, 5, 12, 0))
        sayfa.evaluate('window.uyanOnPlan()')
        assert metin('.cip') == 'Hedeftesin'
        assert sayfa.locator('.saat b').all_inner_texts() == ['23:00', '06:00']
        assert sayfa.locator('.zor').count() == 0
        resim('bugun-hedef', tam=False)

        # ── 11. Geri tuşu ve Yenilikler ──
        sayfa.click('#menu button[data-sekme="ayarlar"]')
        sayfa.click('[data-eylem="yenilikler"]')
        assert sayfa.locator('#diyalog-zemin').is_visible()
        assert 'Sürüm 1.0.1' in metin('#diyalog')
        resim('yenilikler', tam=False)
        assert sayfa.evaluate('window.uyanGeri()') is True
        assert sayfa.locator('#diyalog-zemin').is_hidden()
        assert sayfa.evaluate('window.uyanGeri()') is True  # Ayarlar → Bugün
        assert sayfa.evaluate('window.uyanGeri()') is False

        # Güncelleme sonrası Yenilikler bir kez görünür
        sayfa.evaluate("localStorage.setItem('uyan.yenilik', '1.0.0')")
        sayfa.reload()
        bekle()
        assert sayfa.locator('#diyalog-zemin').is_visible(), 'güncellemeden sonra Yenilikler görünmeli'
        assert 'Uyan güncellendi' in metin('#diyalog')
        sayfa.click('[data-eylem="diyalog-kapat"]')
        sayfa.reload()
        bekle()
        assert sayfa.locator('#diyalog-zemin').is_hidden()

        # ── 12. Planı sil ──
        sayfa.click('#menu button[data-sekme="ayarlar"]')
        sayfa.click('[data-eylem="plan-sil"]')
        sayfa.click('[data-eylem="plan-sil-onay"]')
        assert durum()['plan'] is None
        assert son_plan()['olaylar'] == []
        assert 'Planını kur' in metin('#sayfa-bugun')
        resim('bos', tam=False)

        # ── 13. İleri alma planı (erken kalkan biri) ──
        sayfa.click('#sayfa-bugun [data-eylem="kurulum"]')
        sayfa.fill('#k-yat', '21:00')
        sayfa.fill('#k-kalk', '04:00')
        sayfa.fill('#k-hedef', '07:00')
        sayfa.select_option('#k-sure', '480')
        assert '6 adımda hedefe' in metin('#k-onizleme'), metin('#k-onizleme')
        sayfa.click('#k-kaydet')
        assert 'Akşam aydınlık bir yerde kaldım' in metin('#sayfa-bugun')
        sayfa.click('#menu button[data-sekme="plan"]')
        assert 'ileri alıyorsun' in metin('#sayfa-plan')
        resim('plan-ileri')

        # ── 14. Dar ekran ──
        sayfa.set_viewport_size({'width': 360, 'height': 760})
        sayfa.click('#menu button[data-sekme="bugun"]')
        resim('bugun-dar')
        sayfa.click('#menu button[data-sekme="plan"]')
        tw = sayfa.evaluate("[document.querySelector('.tablo-kutu').scrollWidth, document.querySelector('.tablo-kutu').clientWidth]")
        assert tw[0] <= tw[1], f'dar ekranda adım tablosu sığmalı: {tw}'
        resim('plan-dar')
        genislik = sayfa.evaluate('document.documentElement.scrollWidth')
        assert genislik <= 360, f'sayfa yana taşıyor: {genislik}'

        tarayici.close()
    srv.shutdown()
    if hatalar:
        print('\n'.join(hatalar))
        raise SystemExit('Sayfada hata var')
    print(f'Ekran denemesi geçti ({adim[0]} görüntü: {CIKTI})')


if __name__ == '__main__':
    main()
