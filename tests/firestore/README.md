# Profil rozetleri güvenlik testi

Yalnızca yerel Firestore emülatöründe çalışır; gerçek kullanıcı veya Firebase projesine bağlanmaz.
Node ve Java 21 ile geçici klasörde çalıştırın:

```sh
mkdir -p /tmp/adt-badge-test
cp firestore.rules tests/firestore/profile-badges.mjs /tmp/adt-badge-test/
cd /tmp/adt-badge-test
npm install firebase-tools@14.22.0 @firebase/rules-unit-testing firebase
printf '%s\n' '{"firestore":{"rules":"firestore.rules"},"emulators":{"firestore":{"port":8187},"ui":{"enabled":false}}}' > firebase.json
npx firebase emulators:exec --project demo-adt-badges --only firestore 'node profile-badges.mjs'
```
