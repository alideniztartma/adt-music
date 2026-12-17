package com.alideniz.adtmusic.data

/** Android'deki BuildConfig'in karşılığı. Sürüm bilgisi pakete gömülen dosyadan okunur. */
object BuildInfo {
    private val props by lazy {
        java.util.Properties().apply {
            runCatching { BuildInfo::class.java.getResourceAsStream("/build-info.properties")?.use { load(it) } }
        }
    }
    val VERSION_NAME: String get() = props.getProperty("version", "1.7.0")
    val VERSION_CODE: Int get() = props.getProperty("code", "10").toIntOrNull() ?: 10
    /** Hesap için Firebase anahtarları (derlemede gelir; boşsa uygulama misafir modunda çalışır). */
    val FIREBASE_API_KEY: String get() = props.getProperty("firebaseApiKey", "")
    val FIREBASE_PROJECT_ID: String get() = props.getProperty("firebaseProjectId", "")
    val BUILD_NUMBER: Int get() = props.getProperty("build", "0").toIntOrNull() ?: 0
}
