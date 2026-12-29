# Yalnız deneme: uygulamayı bilgisayardaki Firebase öykünücülerine bağlar (gerçek kurallar, uydurma hesaplar).
import sys
p="app/src/main/java/com/alideniz/adtmusic/data/cloud/Firebase.kt"; s=open(p).read()
for a,b in (("https://firestore.googleapis.com/v1","http://10.0.2.2:8080/v1"),("https://identitytoolkit.googleapis.com/v1","http://10.0.2.2:9099/identitytoolkit.googleapis.com/v1"),("https://securetoken.googleapis.com/v1","http://10.0.2.2:9099/securetoken.googleapis.com/v1")):
    assert a in s,a; s=s.replace(a,b)
open(p,"w").write(s)
p="app/src/main/AndroidManifest.xml"; s=open(p).read(); s=s.replace("<application","<application android:usesCleartextTraffic=\"true\"",1); open(p,"w").write(s)
