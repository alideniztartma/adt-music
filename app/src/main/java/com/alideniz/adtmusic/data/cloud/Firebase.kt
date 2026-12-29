package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Call
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Telefon saatleri farklı olabilir; arkadaşlar arası zaman damgaları (çevrimiçi, mesaj sırası,
 * birlikte dinleme) için Firebase sunucusunun saatine göre düzeltilmiş saat kullanılır.
 *
 * İki kaynak var:
 * - Her yanıtın "Date" başlığı: yalnızca 1 sn çözünürlük (±0,5 sn hata). İki telefon arasında
 *   bu, birlikte dinlerken ~1 sn kaymaya kadar çıkabiliyordu.
 * - Firestore yazmalarının döndürdüğü "updateTime": mikrosaniye çözünürlük. Gidiş-dönüş süresi
 *   en kısa olan ölçüm saklanır (NTP mantığı), hata gidiş-dönüşün yarısından azdır (~20-80 ms).
 * Hassas ölçüm varken "Date" başlığı yalnızca telefonun saati elle değiştirildiyse dikkate alınır.
 */
object CloudClock {
    @Volatile private var offset = 0L
    @Volatile var synced = false
        private set
    /** Hassas (updateTime'dan) ölçüm alındı mı */
    @Volatile var precise = false
        private set
    @Volatile private var bestRtt = Long.MAX_VALUE
    @Volatile private var bestAt = 0L

    fun now(): Long = System.currentTimeMillis() + offset

    private val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("GMT")
    }

    @Synchronized
    fun learn(dateHeader: String?, sentAt: Long, receivedAt: Long) {
        val server = dateHeader?.let { runCatching { synchronized(fmt) { fmt.parse(it)?.time } }.getOrNull() } ?: return
        val local = (sentAt + receivedAt) / 2
        val o = server + 500 - local // başlık saniyeyi aşağı yuvarlar: yarım saniye ekle
        if (precise) {
            // Hassas ölçüm varken 1 sn'lik başlık onu bozmasın; ancak saat elle değiştiyse (büyük fark) baştan öğren
            if (kotlin.math.abs(o - offset) < 3_000) return
            precise = false
            bestRtt = Long.MAX_VALUE
            offset = o
            return
        }
        offset = if (synced) (offset * 3 + o) / 4 else o
        synced = true
    }

    /** Firestore yazmasının sunucu zamanı ([iso], ör. 2026-12-23T07:12:17.123456Z) ile hassas öğrenme. */
    @Synchronized
    fun learnPrecise(iso: String, sentAt: Long, receivedAt: Long) {
        val server = isoToMillis(iso) ?: return
        val rtt = receivedAt - sentAt
        if (rtt < 0 || rtt > 4_000) return
        val o = server - (sentAt + receivedAt) / 2
        // Telefon saati elle değiştiyse ya da ağ değiştiyse eski "en iyi" ölçüme takılı kalma
        val stale = receivedAt - bestAt > 10 * 60_000 || kotlin.math.abs(o - offset) > 3_000
        if (!precise || stale || rtt <= bestRtt + bestRtt / 3) {
            offset = o
            bestRtt = if (!precise || stale) rtt else minOf(bestRtt, rtt)
            bestAt = receivedAt
            precise = true
            synced = true
        }
    }

    /** RFC 3339 zamanını milisaniyeye çevirir (mikrosaniyeler yuvarlanır); okunamazsa null. */
    fun isoToMillis(iso: String): Long? = runCatching {
        val i = java.time.Instant.parse(iso)
        i.epochSecond * 1000 + (i.nano + 500_000) / 1_000_000
    }.getOrNull()
}

/**
 * Firebase'e SDK olmadan, düz REST ile bağlanır (Auth + Firestore).
 * Kendi sunucumuz yok: kimlik doğrulama ve veri saklama Firebase'in ücretsiz planında.
 * Anahtarlar derleme sırasında gelir (FIREBASE_API_KEY, FIREBASE_PROJECT_ID);
 * boşsa hesap özellikleri gizlenir ve uygulama misafir olarak çalışır.
 */
class FirebaseApi(
    private val http: Call.Factory,
    val apiKey: String = BuildConfig.FIREBASE_API_KEY,
    val projectId: String = BuildConfig.FIREBASE_PROJECT_ID,
) {
    val configured: Boolean get() = apiKey.isNotBlank() && projectId.isNotBlank()

    private val json = "application/json; charset=utf-8".toMediaType()
    private val docsBase get() = "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents"

    /** Firebase'in döndürdüğü hata (ör. EMAIL_EXISTS). [message] Türkçeye çevrilmiştir. */
    class CloudException(val code: String, val status: Int, message: String) : Exception(message)

    // ============================================================ Auth

    data class Session(
        val uid: String,
        val idToken: String,
        val refreshToken: String,
        val expiresAt: Long,
        val email: String,
        val name: String,
    )

    private suspend fun authCall(method: String, body: JSONObject): JSONObject =
        post("https://identitytoolkit.googleapis.com/v1/accounts:$method?key=$apiKey", body, token = null)

    private fun sessionFrom(o: JSONObject, fallbackName: String = "", fallbackEmail: String = ""): Session = Session(
        uid = o.getString("localId"),
        idToken = o.getString("idToken"),
        refreshToken = o.getString("refreshToken"),
        expiresAt = System.currentTimeMillis() + (o.optString("expiresIn", "3600").toLongOrNull() ?: 3600) * 1000,
        email = o.optString("email").ifBlank { fallbackEmail },
        name = o.optString("displayName").ifBlank { fallbackName },
    )

    suspend fun signUp(email: String, password: String, name: String): Session {
        val s = sessionFrom(
            authCall("signUp", JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)),
            fallbackName = name, fallbackEmail = email,
        )
        runCatching { authCall("update", JSONObject().put("idToken", s.idToken).put("displayName", name).put("returnSecureToken", false)) }
        return s.copy(name = name)
    }

    suspend fun signIn(email: String, password: String): Session = sessionFrom(
        authCall("signInWithPassword", JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)),
        fallbackEmail = email,
    )

    suspend fun updateName(idToken: String, name: String) {
        authCall("update", JSONObject().put("idToken", idToken).put("displayName", name).put("returnSecureToken", false))
    }

    suspend fun sendPasswordReset(email: String) {
        authCall("sendOobCode", JSONObject().put("requestType", "PASSWORD_RESET").put("email", email))
    }

    suspend fun deleteAccount(idToken: String) {
        authCall("delete", JSONObject().put("idToken", idToken))
    }

    /** Süresi dolan kimlik jetonunu yeniler. */
    suspend fun refresh(old: Session): Session = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://securetoken.googleapis.com/v1/token?key=$apiKey")
            .post(FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", old.refreshToken).build())
            .build()
        val o = execute(req)
        old.copy(
            idToken = o.getString("id_token"),
            refreshToken = o.optString("refresh_token", old.refreshToken),
            expiresAt = System.currentTimeMillis() + (o.optString("expires_in", "3600").toLongOrNull() ?: 3600) * 1000,
        )
    }

    // ============================================================ Firestore

    /** Firestore belgesi: yol, alanlar (düz Kotlin değerlerine çevrilmiş) ve son güncelleme zamanı. */
    data class Doc(val path: String, val fields: Map<String, Any?>, val updateTime: String) {
        val id: String get() = path.substringAfterLast('/')
        fun str(k: String): String = fields[k] as? String ?: ""
        fun long(k: String): Long = (fields[k] as? Long) ?: 0L
        @Suppress("UNCHECKED_CAST")
        fun list(k: String): List<Any?> = fields[k] as? List<Any?> ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        fun map(k: String): Map<String, Any?> = fields[k] as? Map<String, Any?> ?: emptyMap()
    }

    /** Belgeyi okur; yoksa null. */
    suspend fun get(token: String, path: String): Doc? = try {
        parseDoc(request("GET", "$docsBase/$path", null, token))
    } catch (e: CloudException) {
        if (e.status == 404) null else throw e
    }

    /** Verilen kimlikle yeni belge oluşturur; varsa ALREADY_EXISTS hatası verir. */
    suspend fun create(token: String, collection: String, id: String, fields: Map<String, Any?>): Doc =
        parseDoc(request("POST", "$docsBase/$collection?documentId=$id", body(fields), token))

    /** Koleksiyona kendiliğinden kimlikli yeni belge ekler. */
    suspend fun add(token: String, collection: String, fields: Map<String, Any?>): Doc =
        parseDoc(request("POST", "$docsBase/$collection", body(fields), token))

    /** Belgeyi tamamen yazar (yoksa oluşturur). */
    suspend fun set(token: String, path: String, fields: Map<String, Any?>): Doc =
        parseDoc(request("PATCH", "$docsBase/$path", body(fields), token))

    /**
     * Yalnızca verilen alanları günceller. [updateTime] verilirse belge o andan beri
     * değişmediyse yazılır (iki kişi aynı anda katılırsa biri yeniden dener).
     */
    suspend fun update(token: String, path: String, fields: Map<String, Any?>, updateTime: String? = null, maskPaths: List<String>? = null): Doc {
        val mask = (maskPaths ?: fields.keys.toList()).joinToString("&") { "updateMask.fieldPaths=${java.net.URLEncoder.encode(it, "UTF-8")}" }
        val pre = if (updateTime != null) "&currentDocument.updateTime=$updateTime" else "&currentDocument.exists=true"
        return parseDoc(request("PATCH", "$docsBase/$path?$mask$pre", body(fields), token))
    }

    suspend fun delete(token: String, path: String) {
        try {
            request("DELETE", "$docsBase/$path", null, token)
        } catch (e: CloudException) {
            if (e.status != 404) throw e
        }
    }

    /** Bir alt koleksiyondaki tüm belgeler. */
    suspend fun list(token: String, collectionPath: String, pageSize: Int = 50): List<Doc> {
        val o = request("GET", "$docsBase/$collectionPath?pageSize=$pageSize", null, token)
        val arr = o.optJSONArray("documents") ?: return emptyList()
        return (0 until arr.length()).map { parseDoc(arr.getJSONObject(it)) }
    }

    /** [field] dizisinde [value] geçen belgeler (ör. üyesi olduğum blend'ler). */
    suspend fun arrayContains(token: String, collection: String, field: String, value: String): List<Doc> {
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                .put(
                    "where", JSONObject().put(
                        "fieldFilter", JSONObject()
                            .put("field", JSONObject().put("fieldPath", field))
                            .put("op", "ARRAY_CONTAINS")
                            .put("value", encode(value))
                    )
                )
                .put("limit", 50)
        )
        val arr = requestArray("$docsBase:runQuery", q, token)
        return (0 until arr.length()).mapNotNull { arr.getJSONObject(it).optJSONObject("document")?.let(::parseDoc) }
    }

    /** [parentPath] altındaki [collection] belgelerinden [orderField]'a göre en yeni [limit] tanesi. */
    suspend fun recent(token: String, parentPath: String, collection: String, orderField: String, limit: Int): List<Doc> {
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", orderField)).put("direction", "DESCENDING")))
                .put("limit", limit)
        )
        val arr = requestArray("$docsBase/$parentPath:runQuery", q, token)
        return (0 until arr.length()).mapNotNull { arr.getJSONObject(it).optJSONObject("document")?.let(::parseDoc) }
    }

    /** Kimliği [prefix] ile başlayan üst düzey [collection] belgeleri (alfabetik, en fazla [limit]). */
    suspend fun prefixIds(token: String, collection: String, prefix: String, limit: Int): List<Doc> {
        val base = "projects/$projectId/databases/(default)/documents/$collection/"
        fun bound(op: String, v: String) = JSONObject().put(
            "fieldFilter", JSONObject()
                .put("field", JSONObject().put("fieldPath", "__name__"))
                .put("op", op)
                .put("value", JSONObject().put("referenceValue", base + v))
        )
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                .put(
                    "where", JSONObject().put(
                        "compositeFilter", JSONObject().put("op", "AND").put(
                            "filters", JSONArray().put(bound("GREATER_THAN_OR_EQUAL", prefix)).put(bound("LESS_THAN", prefix + "\uf8ff"))
                        )
                    )
                )
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", "__name__")).put("direction", "ASCENDING")))
                .put("limit", limit)
        )
        val arr = requestArray("$docsBase:runQuery", q, token)
        return (0 until arr.length()).mapNotNull { arr.getJSONObject(it).optJSONObject("document")?.let(::parseDoc) }
    }

    /** Kimliği [first] ya da sonrası olan üst düzey [collection] belgeleri, kimlik sırasıyla (en fazla [limit]). */
    suspend fun idsFrom(token: String, collection: String, first: String, limit: Int): List<Doc> {
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                .put(
                    "where", JSONObject().put(
                        "fieldFilter", JSONObject()
                            .put("field", JSONObject().put("fieldPath", "__name__"))
                            .put("op", "GREATER_THAN_OR_EQUAL")
                            .put("value", JSONObject().put("referenceValue", "projects/$projectId/databases/(default)/documents/$collection/$first"))
                    )
                )
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", "__name__")).put("direction", "ASCENDING")))
                .put("limit", limit)
        )
        val arr = requestArray("$docsBase:runQuery", q, token)
        return (0 until arr.length()).mapNotNull { arr.getJSONObject(it).optJSONObject("document")?.let(::parseDoc) }
    }

    /**
     * Sayaç artırma: belge yoksa oluşur, [add] alanları sunucuda o kadar artar, [set] alanları yazılır.
     * Bilerek hesap jetonu olmadan gider: kimin gönderdiği sunucuda bilinmez. Çağıran istediği an iptal edebilsin
     * diye istek çalıştırılmadan döner.
     */
    fun increment(path: String, add: Map<String, Long>, set: Map<String, String>): Call {
        val write = JSONObject()
            .put("update", JSONObject().put("name", "projects/$projectId/databases/(default)/documents/$path").put("fields", encodeFields(set)))
            .put("updateMask", JSONObject().put("fieldPaths", JSONArray(set.keys.toList())))
            .put("updateTransforms", JSONArray().apply { add.forEach { (k, v) -> put(JSONObject().put("fieldPath", k).put("increment", encode(v))) } })
        return http.newCall(
            Request.Builder().url("$docsBase:commit")
                .post(JSONObject().put("writes", JSONArray().put(write)).toString().toRequestBody(json)).build(),
        )
    }

    /** [field] > [after] olan belgeler, eskiden yeniye (en fazla [limit]). */
    suspend fun after(token: String, parentPath: String, collection: String, field: String, after: Long, limit: Int): List<Doc> {
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                .put(
                    "where", JSONObject().put(
                        "fieldFilter", JSONObject()
                            .put("field", JSONObject().put("fieldPath", field))
                            .put("op", "GREATER_THAN")
                            .put("value", encode(after))
                    )
                )
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", field)).put("direction", "ASCENDING")))
                .put("limit", limit)
        )
        val arr = requestArray("$docsBase/$parentPath:runQuery", q, token)
        return (0 until arr.length()).mapNotNull { arr.getJSONObject(it).optJSONObject("document")?.let(::parseDoc) }
    }

    // ------------------------------------------------------------ değer dönüşümü

    private fun body(fields: Map<String, Any?>) = JSONObject().put("fields", encodeFields(fields))

    private fun encodeFields(fields: Map<String, Any?>) = JSONObject().apply { fields.forEach { (k, v) -> put(k, encode(v)) } }

    private fun encode(v: Any?): JSONObject = when (v) {
        null -> JSONObject().put("nullValue", JSONObject.NULL)
        is String -> JSONObject().put("stringValue", v)
        is Boolean -> JSONObject().put("booleanValue", v)
        is Int -> JSONObject().put("integerValue", v.toString())
        is Long -> JSONObject().put("integerValue", v.toString())
        is Double -> JSONObject().put("doubleValue", v)
        is Float -> JSONObject().put("doubleValue", v.toDouble())
        is List<*> -> JSONObject().put("arrayValue", JSONObject().put("values", JSONArray().apply { v.forEach { put(encode(it)) } }))
        is Map<*, *> -> JSONObject().put(
            "mapValue",
            JSONObject().put("fields", JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), encode(x)) } }),
        )
        else -> JSONObject().put("stringValue", v.toString())
    }

    private fun decode(o: JSONObject): Any? = when {
        o.has("stringValue") -> o.getString("stringValue")
        o.has("integerValue") -> o.getString("integerValue").toLongOrNull()
        o.has("doubleValue") -> o.getDouble("doubleValue")
        o.has("booleanValue") -> o.getBoolean("booleanValue")
        o.has("timestampValue") -> o.getString("timestampValue")
        o.has("arrayValue") -> {
            val a = o.getJSONObject("arrayValue").optJSONArray("values")
            if (a == null) emptyList<Any?>() else (0 until a.length()).map { decode(a.getJSONObject(it)) }
        }
        o.has("mapValue") -> decodeFields(o.getJSONObject("mapValue").optJSONObject("fields"))
        else -> null
    }

    private fun decodeFields(f: JSONObject?): Map<String, Any?> {
        if (f == null) return emptyMap()
        val m = LinkedHashMap<String, Any?>()
        f.keys().forEach { k -> m[k] = decode(f.getJSONObject(k)) }
        return m
    }

    private fun parseDoc(o: JSONObject) = Doc(
        path = o.optString("name").substringAfter("/documents/"),
        fields = decodeFields(o.optJSONObject("fields")),
        updateTime = o.optString("updateTime"),
    )

    // ------------------------------------------------------------ HTTP

    private suspend fun post(url: String, body: JSONObject, token: String?): JSONObject =
        request("POST", url, body, token)

    private suspend fun request(method: String, url: String, body: JSONObject?, token: String?): JSONObject =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
            if (token != null) b.header("Authorization", "Bearer $token")
            val rb = body?.toString()?.toRequestBody(json)
            when (method) {
                "GET" -> b.get()
                "DELETE" -> b.delete()
                else -> b.method(method, rb ?: "{}".toRequestBody(json))
            }
            execute(b.build())
        }

    private suspend fun requestArray(url: String, body: JSONObject, token: String): JSONArray = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(json)).build()
        val sent = System.currentTimeMillis()
        http.newCall(req).execute().use { r ->
            CloudClock.learn(r.header("Date"), sent, System.currentTimeMillis())
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw error(r.code, text)
            JSONArray(text.ifBlank { "[]" })
        }
    }

    private fun execute(req: Request): JSONObject {
        val sent = System.currentTimeMillis()
        return http.newCall(req).execute().use { r ->
            val received = System.currentTimeMillis()
            CloudClock.learn(r.header("Date"), sent, received)
            val o = parse(r)
            // Yazma yanıtındaki sunucu zamanı: saat farkını milisaniye hassasiyetiyle öğren
            if (req.method == "PATCH" || req.method == "POST") {
                o.optString("updateTime").takeIf { it.isNotEmpty() }?.let { CloudClock.learnPrecise(it, sent, received) }
            }
            o
        }
    }

    private fun parse(r: okhttp3.Response): JSONObject {
        val text = r.body?.string().orEmpty()
        if (!r.isSuccessful) throw error(r.code, text)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun error(status: Int, text: String): CloudException {
        val err = runCatching { JSONObject(text).optJSONObject("error") }.getOrNull()
        val raw = err?.optString("message").orEmpty()
        // Auth hataları "EMAIL_EXISTS" gibi gelir; Firestore hataları ise "status" alanında
        val first = raw.substringBefore(" ").substringBefore(":")
        val code = if (first.length > 2 && first.all { it.isUpperCase() || it == '_' }) first else err?.optString("status").orEmpty()
        return CloudException(code, status, turkish(code, status))
    }

    private fun turkish(code: String, status: Int): String = when (code) {
        "EMAIL_EXISTS" -> "Bu e-posta ile zaten bir hesap var. Giriş yapmayı dene."
        "EMAIL_NOT_FOUND", "INVALID_LOGIN_CREDENTIALS", "INVALID_PASSWORD" -> "E-posta ya da şifre yanlış."
        "INVALID_EMAIL" -> "E-posta adresi geçersiz."
        "WEAK_PASSWORD" -> "Şifre en az 6 karakter olmalı."
        "MISSING_PASSWORD" -> "Şifre gir."
        "USER_DISABLED" -> "Bu hesap devre dışı bırakılmış."
        "TOO_MANY_ATTEMPTS_TRY_LATER" -> "Çok fazla deneme yapıldı. Biraz sonra tekrar dene."
        "OPERATION_NOT_ALLOWED" -> "E-posta ile giriş Firebase'de açılmamış (Authentication → E-posta/Şifre)."
        "TOKEN_EXPIRED", "INVALID_ID_TOKEN", "USER_NOT_FOUND", "INVALID_REFRESH_TOKEN" -> "Oturumun sona erdi. Yeniden giriş yap."
        "CREDENTIAL_TOO_OLD_LOGIN_AGAIN" -> "Güvenlik için yeniden giriş yapıp tekrar dene."
        "PERMISSION_DENIED" -> "Bu işlem için iznin yok."
        "ALREADY_EXISTS" -> "Bu kayıt zaten var."
        "RESOURCE_EXHAUSTED" -> "Sunucunun günlük ücretsiz kotası doldu. Biraz sonra tekrar dene."
        "FAILED_PRECONDITION", "ABORTED" -> "Aynı anda başka bir değişiklik oldu, tekrar dene."
        else -> if (status == 429) "Sunucu şu an yoğun ya da günlük kota doldu. Biraz sonra tekrar dene." else if (status >= 500) "Sunucuya ulaşılamadı, sonra tekrar dene." else "İşlem başarısız ($status)."
    }
}
