package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.platform.Base64
import com.alideniz.adtmusic.platform.Context
import com.alideniz.adtmusic.platform.getSharedPreferences
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Backup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Hatayı kullanıcıya gösterilecek Türkçe cümleye çevirir. */
fun cloudMessage(e: Throwable): String = when (e) {
    is FirebaseApi.CloudException -> e.message ?: "İşlem başarısız"
    is java.io.IOException -> "İnternet bağlantını kontrol et."
    else -> com.alideniz.adtmusic.util.friendlyError(e)
}

/**
 * Hesap: isteğe bağlı. Giriş yapılmadıysa uygulama misafir olarak tamamen cihazda çalışır.
 * Giriş yapılınca kütüphane (beğeniler, listeler, sanatçılar, anılar) buluta yedeklenir
 * ve başka cihazda giriş yapınca geri gelir. Misafirken biriken veriler kaybolmaz:
 * hesap açılınca bulutla birleştirilir.
 */
class Account(context: Context, private val app: AppContainer) {

    val api = FirebaseApi(app.httpClient)
    private val prefs = context.getSharedPreferences("adt_account", Context.MODE_PRIVATE)
    private val tokenLock = Mutex()
    private val syncLock = Mutex()

    private val _user = MutableStateFlow(load())
    /** Giriş yapmış kullanıcı; misafirse null. */
    val user: StateFlow<FirebaseApi.Session?> = _user.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _lastSync = MutableStateFlow(prefs.getLong("last_sync", 0L))
    val lastSync: StateFlow<Long> = _lastSync.asStateFlow()

    /** Açılıştaki "Hesap aç / Misafir devam et" ekranı gösterildi mi? */
    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) { prefs.edit().putBoolean("onboarded", v).apply() }

    val available: Boolean get() = api.configured
    val signedIn: Boolean get() = _user.value != null

    // ------------------------------------------------------------ oturum

    private fun load(): FirebaseApi.Session? {
        val uid = prefs.getString("uid", null) ?: return null
        return FirebaseApi.Session(
            uid = uid,
            idToken = prefs.getString("id_token", "") ?: "",
            refreshToken = prefs.getString("refresh_token", "") ?: "",
            expiresAt = prefs.getLong("expires_at", 0L),
            email = prefs.getString("email", "") ?: "",
            name = prefs.getString("name", "") ?: "",
        )
    }

    private fun save(s: FirebaseApi.Session?) {
        prefs.edit().apply {
            if (s == null) {
                listOf("uid", "id_token", "refresh_token", "expires_at", "email", "name", "last_hash", "last_sync").forEach(::remove)
            } else {
                putString("uid", s.uid); putString("id_token", s.idToken); putString("refresh_token", s.refreshToken)
                putLong("expires_at", s.expiresAt); putString("email", s.email); putString("name", s.name)
            }
        }.apply()
        _user.value = s
        if (s == null) _lastSync.value = 0L
        // Mixtape kartındaki ad hesap adıyla aynı olsun
        if (s != null && s.name.isNotBlank()) app.settings.profileName.set(s.name)
    }

    /** Geçerli kimlik jetonu (gerekirse yenilenir). Misafirse hata verir. */
    suspend fun token(): String = tokenLock.withLock {
        val s = _user.value ?: throw FirebaseApi.CloudException("NOT_SIGNED_IN", 401, "Önce giriş yap.")
        if (System.currentTimeMillis() < s.expiresAt - 60_000) return s.idToken
        val fresh = try {
            api.refresh(s)
        } catch (e: FirebaseApi.CloudException) {
            if (e.status in 400..403) save(null) // oturum geçersiz: misafire dön, yerel veri kalır
            throw e
        }
        save(fresh)
        fresh.idToken
    }

    val uid: String? get() = _user.value?.uid

    suspend fun signUp(name: String, email: String, password: String) {
        val s = api.signUp(email.trim(), password, name.trim())
        save(s)
        onboarded = true
        afterSignIn()
    }

    suspend fun signIn(email: String, password: String) {
        val s = api.signIn(email.trim(), password)
        save(s)
        onboarded = true
        afterSignIn()
    }

    suspend fun resetPassword(email: String) = api.sendPasswordReset(email.trim())

    suspend fun rename(name: String) {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return
        api.updateName(token(), clean)
        _user.value?.let { save(it.copy(name = clean)) }
        runCatching { app.social.setName(clean) }
        runCatching { app.blends.refreshMyTaste() }
    }

    /** Çıkış: yerel kütüphane cihazda kalır, yalnızca oturum kapanır. */
    fun signOut() {
        app.listen.stop(silent = true)
        app.social.clear()
        save(null)
        HistorySync.reset(app)
    }

    /** Hesabı ve buluttaki tüm verisini siler. Yerel kütüphane cihazda kalır. */
    /**
     * Hesabı ve buluttaki tüm verisini siler. Firebase silme için taze giriş istediğinden önce
     * şifreyle yeniden giriş yapılır; şifre yanlışsa hiçbir şey silinmez. Yerel kütüphane cihazda kalır.
     */
    suspend fun deleteAccount(password: String) {
        val cur = _user.value ?: return
        val fresh = api.signIn(cur.email, password) // yanlışsa burada durur, veri silinmez
        save(fresh.copy(name = cur.name.ifBlank { fresh.name }))
        val uid = fresh.uid
        app.listen.stop(silent = true)
        runCatching { app.blends.leaveAll() }
        runCatching { app.social.deleteProfile() }
        runCatching { api.delete(token(), "users/$uid/data/library") }
        runCatching { api.delete(token(), "users/$uid") }
        try {
            api.deleteAccount(token())
        } catch (e: Exception) {
            // Veriler silindi ama hesabın kendisi silinemedi: tekrar denemek güvenli (adımlar tekrarlanabilir)
            throw FirebaseApi.CloudException("DELETE_PARTIAL", 0, "Verilerin silindi ama hesap silme tamamlanamadı. İnternetini kontrol edip \"Hesabı sil\"e tekrar bas.")
        }
        signOut()
    }

    private suspend fun afterSignIn() {
        runCatching { app.social.ensureProfile() }
        runCatching { sync(force = true) }
        runCatching { app.blends.refreshMyTaste() }
    }

    // ------------------------------------------------------------ kütüphane eşitleme

    /**
     * Bulut ↔ cihaz eşitleme: önce buluttaki kütüphane cihazdakiyle birleştirilir
     * (hiçbir şey silinmez, aynı öğe çoğalmaz), sonra birleşmiş hâli buluta yazılır.
     * Böylece telefon ve başka cihaz birbirinin verisini ezmez.
     */
    suspend fun sync(pullFirst: Boolean = true, force: Boolean = false) {
        if (!available || !signedIn) return
        syncLock.withLock {
            _syncing.value = true
            try {
                val uid = uid ?: return
                val path = "users/$uid/data/library"
                if (pullFirst) {
                    api.get(token(), path)?.let { doc ->
                        val text = unzip(doc.str("gz"))
                        if (text.isNotBlank()) Backup.import(app, text)
                    }
                }
                val json = Backup.export(app, pretty = false)
                val hash = json.hashCode().toString()
                if (force || prefs.getString("last_hash", null) != hash) {
                    api.set(
                        token(), path,
                        mapOf("gz" to zip(json), "updatedAt" to System.currentTimeMillis(), "app" to "ADT Music"),
                    )
                    prefs.edit().putString("last_hash", hash).apply()
                }
                // Dinleme geçmişi (telefon ↔ masaüstü): kütüphaneden ayrı belgede
                runCatching { HistorySync.sync(app, api, uid) { token() } }
                val now = System.currentTimeMillis()
                prefs.edit().putLong("last_sync", now).apply()
                _lastSync.value = now
            } finally {
                _syncing.value = false
            }
        }
    }

    private var lastAutoSync = 0L

    /** Uygulama arka plana geçince / açılınca: en fazla 2 dakikada bir sessizce eşitle. */
    suspend fun autoSync() {
        val now = System.currentTimeMillis()
        if (now - lastAutoSync < 120_000) return
        lastAutoSync = now
        runCatching { sync() }
    }

    private fun zip(text: String): String {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(text.toByteArray()) }
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    private fun unzip(b64: String): String = runCatching {
        if (b64.isBlank()) return ""
        GZIPInputStream(ByteArrayInputStream(Base64.decode(b64, Base64.NO_WRAP))).use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrDefault("")
}
