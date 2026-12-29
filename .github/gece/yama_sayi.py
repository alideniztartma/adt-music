# Yalnız deneme dalında: Firestore yerine bilgisayardaki öykünücü (gerçek kural motoru, repodaki firestore.rules).
def sub(p,a,b):
    s=open(p).read(); assert a in s,(p,a); open(p,"w").write(s.replace(a,b,1))
B="app/src/main/java/com/alideniz/adtmusic/"
sub(B+"data/cloud/Firebase.kt",'"https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents"','"http://10.0.2.2:8080/v1/projects/$projectId/databases/(default)/documents"')
sub(B+"data/cloud/Firebase.kt","val projectId: String = BuildConfig.FIREBASE_PROJECT_ID",'val projectId: String = "demo-adt"')
sub("app/src/main/AndroidManifest.xml","<application","<application android:usesCleartextTraffic=\"true\"")
# Çökme denemesi: yalnız bu dalda, kısayolla bilerek çöker
sub(B+"MainActivity.kt",'            "search" -> { ui.focusSearch','            "cok" -> throw IllegalStateException("deneme çökmesi")\n            "search" -> { ui.focusSearch')
