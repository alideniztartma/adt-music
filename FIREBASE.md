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

## Nasıl çalışıyor?

- **Misafir:** Her şey cihazda (Room + SharedPreferences), hiçbir şey dışarı gitmez.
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

Ücretsiz plan sınırları (günde 50.000 okuma / 20.000 yazma) bu kullanım için fazlasıyla yeterli.
