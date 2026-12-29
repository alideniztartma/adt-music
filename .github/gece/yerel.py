# Yalnız deneme: uygulamayı bilgisayardaki öykünücülere bağlar (gerçek kurallar, uydurma hesaplar, gerçek Worker kodu).
import os, re
def ed(p, prs):
    s = open(p).read()
    for a, b in prs: assert a in s, a; s = s.replace(a, b)
    open(p, "w").write(s)
R = "app/src/main/java/com/alideniz/adtmusic/data/cloud/"
ed(R + "Firebase.kt", [("https://firestore.googleapis.com/v1", "http://10.0.2.2:8081/v1"), ("https://identitytoolkit.googleapis.com/v1", "http://10.0.2.2:9099/identitytoolkit.googleapis.com/v1"), ("https://securetoken.googleapis.com/v1", "http://10.0.2.2:9099/securetoken.googleapis.com/v1")])
ed("app/src/main/AndroidManifest.xml", [("<application", "<application android:usesCleartextTraffic=\"true\"")])
ed(R + "Push.kt", [('SERVER = "https://ntfy.sh"', 'SERVER = "http://10.0.2.2:8088"')])
if os.path.exists(R + "Fcm.kt"):
    ed(R + "Fcm.kt", [("https://raw.githubusercontent.com/alideniztartma/adt-music/main/push/ayar.json", "http://10.0.2.2:8788/ayar.json"),
        ('Regex("^https://[a-z0-9-]+(\\\\.[a-z0-9-]+)*\\\\.workers\\\\.dev/?$")', 'Regex("^http://10.0.2.2:8787$")'),
        ])

if os.path.exists(R + "Fcm.kt"):
    ed(R + "Fcm.kt", [("runCatching { withTimeout(20_000) { fetchToken() } }.getOrNull()", 'runCatching { withTimeout(20_000) { fetchToken() } }.onFailure { android.util.Log.w("FirebaseDeneme", "jeton", it) }.getOrNull()'), ("suspend fun publish(pairs: List<String>) = lock.withLock {", 'suspend fun publish(pairs: List<String>) = lock.withLock { android.util.Log.w("FirebaseDeneme", "publish $pairs $config");')])
