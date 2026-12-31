# Hesap ve Mixtape kurulumu (Firebase, sunucusuz)

ADT Music'in hesap ve Mixtape (kodda `Blends`) özellikleri kendi sunucusu olmadan, Firebase'in **ücretsiz Spark planıyla** çalışır.
Anahtarlar girilmezse uygulama yine derlenir ve sadece misafir modunda çalışır.

## 1. Firebase projesi (bir kerelik, ~5 dk)

1. <https://console.firebase.google.com> → **Proje ekle** → ad: `adt-music` (Analytics gerekmez).
2. **Build → Authentication → Get started → Sign-in method → Email/Password → Enable → Save.**
3. **Build → Firestore Database → Create database** → konum: `eur3 (europe-west)` → **production mode**.
4. Firestore → **Rules** sekmesi → repodaki [`firestore.rules`](firestore.rules) dosyasının tamamını yapıştır → **Publish**.
5. **Project settings (⚙️) → General**:
   - **Project ID** → bunu not al.
   - **Web API Key** → bunu not al. (Görünmüyorsa: aynı sayfada *Your apps → Web (</>)* ile bir web uygulaması ekle, anahtar çıkar.)

> Not: Web API anahtarı gizli bir şifre değildir; güvenliği `firestore.rules` sağlar. Kuralları yayınlamayı unutma.

## 2. GitHub Secrets

Repo → **Settings → Secrets and variables → Actions → New repository secret**:

| Ad | Değer |
|---|---|
| `FIREBASE_API_KEY` | Web API Key |
| `FIREBASE_PROJECT_ID` | Project ID |

Sonraki her derlemede (Actions → *APK derle*) hesap ve Mixtape açık gelir.

Yerelde derliyorsan `~/.gradle/gradle.properties` dosyasına ekle:

```properties
adt.firebase.apiKey=...
adt.firebase.projectId=...
```

## 3. Kullanım sayılarını görmek (yalnızca geliştirici)

Sayılar `stats/{gün}` belgelerinde toplanır ve yalnızca `admins` koleksiyonunda belgesi olan hesap okuyabilir. O belgeyi uygulamadan kimse ekleyemez, bir kez elle eklenir:

1. Uygulamada kendi hesabınla giriş yap. Ayarlar → Güncelleme ve hakkında → **Sürüm** satırına 5 kez dokun → **Uygulamanın kullanımı** → **Kimliği kopyala**.
   (Aynı kimlik Console → Authentication → Users listesinde *User UID* olarak da yazar.)
2. Firestore Database → Data → **Start collection** → Collection ID: `admins` → Document ID: kopyaladığın kimlik → **Save** (alan gerekmez; Console isterse `ad` diye boş bir alan bırak).
3. Uygulamada **Yeniden dene**.

`firestore.rules` yayınlanmadan sayılar sunucuya yazılamaz; telefonlarda 14 gün bekler, kurallar yayınlanınca kendiliğinden gider.

## Profil unvanları ve mavi tik

- Yeni kuralları Firebase Console'da yayınlamadan rozet yönetimi kullanılamaz.
- `admins/{uid}` belgesi olan hesap "Yönetici" görünür. Uygulama sahibinin mevcut admin belgesine Console'dan `role: "owner"` eklenirse "Uygulama sahibi" yazılır. Başka kişisel alan koymayın; yalnızca boş `ad` ve kamuya açık `role` okunabilir. Admin koleksiyonu listelenemez ve istemciden yazılamaz.
- Yönetici, Arkadaşlar > Kullanıcı ara veya arkadaş profilinde "Rozet ve unvanı yönet" ile mavi tiki ve 32 karakterlik özel unvanı verir/kaldırır. Unvan herkese görünür; mavi tik yönetim yetkisi vermez. Yönetici yetkisi sadece `admins` belgesinden gelir.
- Yönetici hesabında Ayarlar → Yönetici → Uygulamanın kullanımı görünür. Kişisel dinleme geçmişi, özel profil ve gizli dinleme erişim kuralları değişmedi; mevcut anonim günlük toplamlar ve gizlilik ayarı korunur.

## Nasıl çalışıyor?

- **Misafir:** Kütüphane ve geçmiş cihazda (Room + SharedPreferences), dışarı gitmez. İsimsiz kullanım sayıları açıksa yalnızca günlük toplamlar artar.
- **Hesap:** E-posta + şifre. Kütüphane (beğeniler, listeler, takip edilen sanatçılar, anılar) sıkıştırılıp
  `users/{uid}/data/library` belgesine yazılır. Her eşitlemede bulut ve cihaz birleştirilir, hiçbir şey silinmez.
  Misafirken biriken veriler hesap açılınca hesaba taşınır.
- **Dinleme geçmişi:** `users/{uid}/data/history` belgesinde en yeni 4000 dinleme (sıkıştırılmış). Telefon ve masaüstü
  aynı hesapla giriş yapınca geçmiş, istatistikler ve Wrapped iki cihazda da aynı olur. Bir cihazda geçmiş temizlenirse
  öbüründe de o ana kadarki dinlemeler silinir.
- **Profil:** ad, kullanıcı adı ve küçük resim `profiles/{uid}` belgesinde. Favori şarkılar, kısa söz ve kart rengi
  `profiles/{uid}/songs/_kart` içinde; kurallar bunu yalnızca sahibine ve kabul edilmiş arkadaşlarına okutur. Gizlenen favoriler
  oraya hiç yazılmaz, yalnızca sahibinin okuduğu `users/{uid}/data/profile` belgesinde kalır.
- **Mixtape (Blend):** `blends/{KOD}` belgesi (en fazla 2 üye). Her üye `blends/{KOD}/taste/{uid}` içine kendi zevk özetini
  (en çok dinlediği 25 şarkı + 15 sanatçı) yazar. Liste iki telefonda da aynı kuralla ve aynı günlük tohumla
  hesaplanır, yani ikisi de aynı listeyi görür. Davet linki: `adtmusic://blend/KOD`.

- **Kullanım sayıları:** `stats/2026-12-29` gibi günde tek belge, içinde yalnızca toplamlar. Telefon hesap jetonu olmadan sayaç artırır
  (Firestore `increment`), kişi başı belge ya da kimlik yoktur. Haftalık ve aylık kişi sayısı `gap` dağılımından hesaplanır (`core/UsageReport.kt`).
  Kişi başına günde ortalama 2-5 yazma; geliştirici sayfası her açılışta en çok 121 okuma yapar.

Ücretsiz plan sınırları (günde 50.000 okuma / 20.000 yazma) bu kullanım için fazlasıyla yeterli.
