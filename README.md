<div align="center">

<img src=".github/assets/banner.svg" alt="ADT Music" width="100%"/>

**Reklamsız · Hesap istemeyen** YouTube Music istemcisi — Android, Windows ve Linux.

[![Sürüm](https://img.shields.io/badge/sürüm-1.5-FF5A1F?style=flat-square&labelColor=111111)](https://github.com/alideniztartma/adt-music/releases)
[![APK derle](https://img.shields.io/github/actions/workflow/status/alideniztartma/adt-music/build.yml?style=flat-square&label=Android&labelColor=111111)](https://github.com/alideniztartma/adt-music/actions/workflows/build.yml)
[![Masaüstü derle](https://img.shields.io/github/actions/workflow/status/alideniztartma/adt-music/desktop.yml?style=flat-square&label=Masaüstü&labelColor=111111)](https://github.com/alideniztartma/adt-music/actions/workflows/desktop.yml)
[![Lisans](https://img.shields.io/badge/lisans-GPL--3.0-F4F2EE?style=flat-square&labelColor=111111)](LICENSE)

</div>

## Ekran görüntüleri

| Ana sayfa | Oynatıcı |
|---|---|
| <img src=".github/assets/desktop/home.png" alt="Ana sayfa"/> | <img src=".github/assets/desktop/player.png" alt="Oynatıcı"/> |
| **Kütüphane** | **Koyu tema** |
| <img src=".github/assets/desktop/library.png" alt="Kütüphane"/> | <img src=".github/assets/desktop/dark.png" alt="Koyu tema"/> |

<sub>Masaüstü sürümünden, örnek verilerle. Telefonda aynı görünümün telefona göre düzenlenmiş hâli var.</sub>

## İndir

[**Releases**](https://github.com/alideniztartma/adt-music/releases) sayfasından:

| Sistem | Dosya | Not |
|---|---|---|
| Android 8+ | `ADT Music build N` → `.apk` | Güncellemeler uygulamanın içinden gelir |
| Windows 10/11 | `ADT Music masaüstü N` → `.msi` | Kurulumsuz: `windows-portable.zip` |
| Ubuntu / Debian / Mint | `.deb` → `sudo apt install ./adt-music_*.deb` | Ses için: `sudo apt install vlc` |
| Fedora / diğer Linux | `.rpm` ya da `linux-x64.tar.gz` | Ses için VLC gerekir |

> Android sürümünde (2.9 ve sonrası) açılış, dinleme süresi, kullanılan özellikler ve hatalar isimsiz sayılır. Varsayılan açıktır; Ayarlar → Gizlilik → *Kullanım sayılarını gönder* ile kapanır. Ayrıntısı [Gizlilik](#gizlilik) bölümünde.

## Neler var

- YouTube Music'te şarkı, albüm, sanatçı ve liste arama; trendler, ruh hali sayfaları, otomatik radyo
- Zaman damgalı canlı sözler ve paylaşılabilir söz kartları
- Hız ve ton ayarı, ekolayzer, ses yükseltme, uyku zamanlayıcısı
- İndirme ve internetsiz dinleme, çalma listeleri, beğeniler, geçmiş
- Günlük karışımlar, ADT Wrapped, istatistikler, rozetler, Mixtape
- Şarkıya anı bırakma ve zaman kapsülü
- Kapaktan renk alan tema, koyu mod, köşe ve yazı boyutu seçenekleri
- Yedekleme / geri yükleme; hesap açmazsan kütüphanen ve geçmişin yalnızca senin cihazında

Yalnızca Android'de: ana ekran widget'ı, bildirim ve kilit ekranı kontrolleri, Android Auto, ses görselleştirici, Bluetooth ile otomatik çalma.<br/>
Masaüstü sürümü kendi arayüzüyle gelir: kenar çubuğu, alt oynatıcı çubuğu, sağda Sıra/Sözler paneli ve iki sütunlu "Şimdi çalıyor" ekranı. Hesapla giriş yapınca dinleme geçmişi telefonla masaüstü arasında senkron olur.

Masaüstü kısayolları: **Ctrl+K** ara · **Esc** geri · **Ctrl+Boşluk** çal/duraklat · **Ctrl+←/→** önceki/sonraki · **Ctrl+↑/↓** ses · **Ctrl+L** sözler · **F11** tam ekran oynatıcı · **Alt+←** geri · medya tuşları.

## Gizlilik

Reklam ve reklam takipçisi yok. Hesap açmazsan kütüphanen, dinleme geçmişin ve aramaların cihazından çıkmaz. Hesap açarsan bunların hangilerinin buluta yedeklendiği uygulamada yazar (Ayarlar → Gizlilik).

**Kullanım sayıları (yalnızca Android, 2.9 ve sonrası).** Uygulamanın ne kadar ve nasıl kullanıldığını görüp doğru yeri düzeltebilmek için toplanır.

| Gönderilen | Gönderilmeyen |
|---|---|
| O gün kullanıldı mı, son kullanımdan bu yana kaç gün geçti, yeni kurulum mu | Ad, e-posta, hesap, telefon kimliği |
| Açılış ve çalınan şarkı sayısı, toplam dinleme dakikası | Hangi şarkı, sanatçı ya da liste dinlendi |
| Hangi özellikler kullanıldı (sözler, karaoke, alarm gibi) | Aramalar, mesajlar, arkadaşlar |
| Çökme ve çalma hatası sayısı | Konum, rehber, dosyalar |
| Uygulama ve Android sürümü | |

- **İsimsiz:** Kişi başı kayıt yok. Telefon yalnızca "bugünün toplamını şu kadar artır" der, hangi sayının kimden geldiği saklanmaz.
- **Kapatma:** Ayarlar → Gizlilik → *Kullanım sayılarını gönder*. Gönderme hemen durur, telefonda bekleyen sayılar silinir. Gizli modda dinlediklerin zaten sayılmaz.
- **Nerede:** Google Firebase (Firestore). Her internet isteğinde olduğu gibi IP adresin Google'a görünür, sayılara yazılmaz.
- **Kim görür:** Yalnızca geliştirici. Bunu sunucudaki [kurallar](firestore.rules) sağlar.

**Anında bildirim (2.12 ve sonrası).** Hesabın ve arkadaşın varsa, arkadaşın bir şey gönderince telefonunu Google'ın bildirim servisi (FCM) uyandırır. Araya giren küçük aracı ([push/worker.js](push/worker.js)) arkadaş olduğunuzu kontrol eder. Bildirimin içinde ad, mesaj ya da şarkı yoktur, yalnızca gönderenin hesap numarası vardır; ne geldiğini telefonun kendisi okur. Ayarlar → Bildirimler → *Bildirimler anında gelsin* ile kapanır.

## Kendin derle

Bilgisayarına bir şey kurman gerekmez; GitHub Actions derler.

1. Depoyu fork'la.
2. **Actions** sekmesinde *APK derle* (Android) ve *Masaüstü derle* (Windows + Linux) işleri kendiliğinden çalışır.
3. Dosyalar **Releases** sayfasına düşer.

Android kodu `app/`, masaüstü kodu `desktop/` klasöründe. Şarkılar açılmazsa genelde çözüm, iki `build.gradle.kts` dosyasındaki `NewPipeExtractor` sürümünü [en yenisiyle](https://github.com/TeamNewPipe/NewPipeExtractor/releases) değiştirmektir.

## Yasal uyarı

Bu proje YouTube veya Google LLC ile ilişkili değildir. Eğitim ve kişisel kullanım amaçlıdır; YouTube verilerine [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) ile erişilir.

## Lisans

[GPL-3.0](LICENSE) · Yazı tipi: Archivo ([OFL](FONT_LICENSE_OFL.txt))
