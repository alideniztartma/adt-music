package com.alideniz.adtmusic.shots

import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.cloud.Account
import com.alideniz.adtmusic.data.cloud.FirebaseApi
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.TreeMap

/**
 * Bellekte çalışan küçük bir Firestore: arkadaş, sohbet, birlikte dinleme ve Mixtape ekranları
 * internetsiz ve hesapsız sınansın diye. Uygulamanın kullandığı istekleri bilir, başka her adrese "bağlantı yok" der.
 */
class FakeCloud : Interceptor {
    private class Entry(val fields: JSONObject, val updated: String)
    private val docs = java.util.Collections.synchronizedMap(TreeMap<String, Entry>())
    private var clock = System.currentTimeMillis()
    private var nextId = 0

    @Synchronized private fun stamp(): String { clock = maxOf(clock + 1, System.currentTimeMillis()); return Instant.ofEpochMilli(clock).toString() }

    /** Düz Kotlin değerleriyle belge ekler. */
    fun put(path: String, vararg fields: Pair<String, Any?>) { docs[path] = Entry(JSONObject().apply { fields.forEach { put(it.first, enc(it.second)) } }, stamp()) }
    /** Açıkken her istek "bağlantı yok" der. */
    @Volatile var offline = false
    fun has(path: String) = path in docs
    fun text(path: String): String = docs[path]?.fields?.toString().orEmpty()
    fun removeWhere(test: (String) -> Boolean) { docs.keys.filter(test).forEach { docs.remove(it) } }
    /** Sıradan kullanıcı: kullanım toplamlarını okuyamaz. */
    var denyStats = false
    fun count(collection: String) = docs.keys.count { it.substringBeforeLast('/') == collection }

    private fun enc(v: Any?): JSONObject = when (v) {
        null -> JSONObject().put("nullValue", JSONObject.NULL)
        is String -> JSONObject().put("stringValue", v)
        is Boolean -> JSONObject().put("booleanValue", v)
        is Int, is Long -> JSONObject().put("integerValue", v.toString())
        is Number -> JSONObject().put("doubleValue", v.toDouble())
        is List<*> -> JSONObject().put("arrayValue", JSONObject().put("values", JSONArray(v.map { enc(it) })))
        is Map<*, *> -> JSONObject().put("mapValue", JSONObject().put("fields", JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), enc(x)) } }))
        else -> error("$v")
    }

    private fun raw(o: JSONObject?): Any? = when {
        o == null -> null
        o.has("integerValue") -> o.getString("integerValue").toLong()
        o.has("stringValue") -> o.getString("stringValue")
        else -> o.toString()
    }

    private fun json(path: String, e: Entry) = JSONObject()
        .put("name", "projects/deneme/databases/(default)/documents/$path").put("fields", e.fields).put("updateTime", e.updated)

    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        if (offline || req.url.host != "firestore.googleapis.com") throw java.io.IOException("çevrimdışı deneme: ${req.url.host}")
        val body = req.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }?.takeIf { it.isNotBlank() }?.let(::JSONObject)
        val path = java.net.URLDecoder.decode(req.url.encodedPath.substringAfter("/documents", ""), "UTF-8").trimStart('/')
        fun reply(code: Int, text: String) = Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(text.toResponseBody("application/json".toMediaType())).build()
        fun fail(code: Int, status: String) = reply(code, JSONObject().put("error", JSONObject().put("status", status).put("message", status)).toString())

        if (path == ":commit") {
            // Yalnızca sayaç artırma (kullanım sayıları)
            val w = body!!.getJSONArray("writes").getJSONObject(0)
            val doc = w.getJSONObject("update").getString("name").substringAfter("/documents/")
            val f = JSONObject(docs[doc]?.fields?.toString() ?: "{}")
            val add = w.getJSONArray("updateTransforms")
            for (i in 0 until add.length()) add.getJSONObject(i).let { a ->
                val key = a.getString("fieldPath")
                f.put(key, enc((raw(f.optJSONObject(key)) as? Long ?: 0L) + a.getJSONObject("increment").getString("integerValue").toLong()))
            }
            docs[doc] = Entry(f, stamp())
            return reply(200, "{}")
        }
        if (denyStats && body?.toString()?.contains("\"stats\"") == true) return fail(403, "PERMISSION_DENIED")
        if (path.endsWith(":runQuery")) return reply(200, query(path.removeSuffix(":runQuery").trimEnd('/'), body!!.getJSONObject("structuredQuery")).toString())
        val isDoc = path.count { it == '/' } % 2 == 1
        return when (req.method) {
            "GET" -> if (isDoc) docs[path]?.let { reply(200, json(path, it).toString()) } ?: fail(404, "NOT_FOUND")
            else reply(200, JSONObject().put("documents", JSONArray(docs.entries.filter { it.key.substringBeforeLast('/') == path }.map { json(it.key, it.value) })).toString())
            "POST" -> {
                val id = req.url.queryParameter("documentId") ?: "oto${"%06d".format(++nextId)}"
                if ("$path/$id" in docs) fail(409, "ALREADY_EXISTS")
                else { val e = Entry(body!!.getJSONObject("fields"), stamp()); docs["$path/$id"] = e; reply(200, json("$path/$id", e).toString()) }
            }
            "PATCH" -> {
                val old = docs[path]
                val mask = req.url.queryParameterValues("updateMask.fieldPaths").filterNotNull()
                val at = req.url.queryParameter("currentDocument.updateTime")
                if (req.url.queryParameter("currentDocument.exists") == "true" && old == null) return fail(404, "NOT_FOUND")
                if (at != null && old?.updated != at) return fail(400, "FAILED_PRECONDITION")
                val new = body!!.getJSONObject("fields")
                val merged = if (mask.isEmpty()) new else JSONObject(old?.fields?.toString() ?: "{}").apply { mask.forEach { merge(this, new, it.split('.')) } }
                val e = Entry(merged, stamp()); docs[path] = e; reply(200, json(path, e).toString())
            }
            "DELETE" -> { docs.remove(path); reply(200, "{}") }
            else -> fail(400, "BAD")
        }
    }

    private fun merge(into: JSONObject, from: JSONObject?, keys: List<String>) {
        val k = keys[0]
        if (keys.size == 1) { val v = from?.optJSONObject(k); if (v == null) into.remove(k) else into.put(k, v); return }
        val inner = into.optJSONObject(k) ?: JSONObject().put("mapValue", JSONObject()).also { into.put(k, it) }
        val map = inner.getJSONObject("mapValue")
        val f = map.optJSONObject("fields") ?: JSONObject().also { map.put("fields", it) }
        merge(f, from?.optJSONObject(k)?.optJSONObject("mapValue")?.optJSONObject("fields"), keys.drop(1))
    }

    @Suppress("UNCHECKED_CAST")
    private fun query(parent: String, q: JSONObject): JSONArray {
        val col = q.getJSONArray("from").getJSONObject(0).getString("collectionId")
        val base = if (parent.isEmpty()) col else "$parent/$col"
        fun test(path: String, e: Entry, f: JSONObject): Boolean {
            val name = f.getJSONObject("field").getString("fieldPath"); val v = f.getJSONObject("value"); val op = f.getString("op")
            if (name == "__name__") { val ref = v.getString("referenceValue").substringAfter("/documents/"); return if (op == "LESS_THAN") path < ref else path >= ref }
            val mine = e.fields.optJSONObject(name)
            return when (op) {
                "ARRAY_CONTAINS" -> { val a = mine?.optJSONObject("arrayValue")?.optJSONArray("values") ?: return false; (0 until a.length()).any { raw(a.getJSONObject(it)) == raw(v) } }
                "GREATER_THAN" -> ((raw(mine) as? Long) ?: return false) > raw(v) as Long
                else -> error(op)
            }
        }
        var hits = docs.entries.toList().filter { it.key.substringBeforeLast('/') == base }
        q.optJSONObject("where")?.let { w ->
            val filters = w.optJSONObject("fieldFilter")?.let { listOf(it) }
                ?: w.getJSONObject("compositeFilter").getJSONArray("filters").let { a -> (0 until a.length()).map { a.getJSONObject(it).getJSONObject("fieldFilter") } }
            hits = hits.filter { h -> filters.all { test(h.key, h.value, it) } }
        }
        q.optJSONArray("orderBy")?.getJSONObject(0)?.let { o ->
            val name = o.getJSONObject("field").getString("fieldPath")
            if (name != "__name__") hits = hits.filter { it.value.fields.has(name) }.sortedBy { raw(it.value.fields.optJSONObject(name)) as Long }
            if (o.optString("direction") == "DESCENDING") hits = hits.reversed()
        }
        return JSONArray(hits.take(q.optInt("limit", 100)).map { JSONObject().put("document", json(it.key, it.value)) })
    }

    companion object {
        /** Uygulamanın ağ istemcisini bellekteki buluta bağlar. */
        fun install(app: AppContainer): FakeCloud = FakeCloud().also { cloud ->
            AppContainer::class.java.getDeclaredField("httpClient\$delegate").apply { isAccessible = true }
                .set(app, lazyOf(OkHttpClient.Builder().addInterceptor(cloud).build()))
        }

        /** Şifresiz giriş: hangi kullanıcıysak o. */
        @Suppress("UNCHECKED_CAST")
        fun signIn(app: AppContainer, uid: String, name: String) {
            (Account::class.java.getDeclaredField("_user").apply { isAccessible = true }.get(app.account) as MutableStateFlow<FirebaseApi.Session?>)
                .value = FirebaseApi.Session(uid, "jeton-$uid", "yenile", Long.MAX_VALUE, "$uid@ornek.test", name)
        }
    }
}
