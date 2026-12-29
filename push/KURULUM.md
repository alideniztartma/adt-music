# Anında bildirim aracısı: kurulum (bir kez)

Arkadaşın bir şey gönderince uygulama bu küçük Worker'a haber verir, Worker da Google'ın bildirim servisine (FCM) iletir.
İkisi de ücretsiz plana sığar: Cloudflare günde 100.000 istek, FCM sınırsız. `firestore.rules` değişmez.

Kurulmadıysa ya da çalışmıyorsa uygulama eskisi gibi davranır.

## 1. Cloudflare hesabı

1. <https://dash.cloudflare.com/sign-up> adresinden hesap aç, gelen e-postadaki bağlantıyla adresini doğrula. Ücretsiz plan yeter.
2. Soldan **Workers & Pages** sayfasını bir kez aç. `workers.dev` adını sorarsa bir ad seç (ör. `alideniz`).

## 2. Google anahtarı

Yalnızca bildirim gönderebilen bir anahtar. Firebase'in kendi "Generate new private key" düğmesini kullanma: o anahtar bütün veritabanını açar.

1. <https://console.cloud.google.com/iam-admin/serviceaccounts/create?project=adt-music> sayfasını Firebase'i açtığın hesapla aç.
2. Service account name: `adt-push` → **Create and continue**.
3. **Select a role** kutusunda `Firebase Cloud Messaging API Admin` ara ve seç → **Continue** → **Done**.
4. Listeden `adt-push@...` adresine bas → **Keys** → **Add key** → **Create new key** → **JSON** → **Create**. Dosya iner.

Bu dosyayı kimseye gönderme, bir sohbete yapıştırma, repoya koyma.

## 3. Kurulum (bilgisayarda)

`push` klasöründe:

```bash
npx wrangler@4 login
npx wrangler@4 deploy
npx wrangler@4 secret put FCM_KEY < ~/İndirilenler/adt-music-XXXX.json
```

Çıkan adresi tarayıcıda aç: `{"calisiyor":true,"anahtar":true}` yazmalı.

Android uygulamasının (gizli olmayan) bilgileri:

```bash
npx firebase-tools apps:list ANDROID --project adt-music
npx firebase-tools apps:create ANDROID "ADT Music" --package-name com.alideniz.adtmusic --project adt-music   # listede yoksa
npx firebase-tools apps:sdkconfig ANDROID <App ID> --project adt-music
```

`push/ayar.json` dosyasını doldurup main'e koy: `url` Worker'ın adresi, `app` `mobilesdk_app_id`, `sender` `project_number`.
Telefonlar yeni sürüm beklemeden, uygulama açıldıkça (en geç 3 saat sonraki açılışta) öğrenir. Dosyayı boşaltmak özelliği kapatır.

Kurulunca inen anahtar dosyasını silebilirsin; gerekirse 2. adımdan yenisi alınır.

## Denemek

`node push/worker.test.mjs`
