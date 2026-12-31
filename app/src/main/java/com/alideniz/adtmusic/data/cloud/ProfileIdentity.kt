package com.alideniz.adtmusic.data.cloud

/** Only trusted, separate Firestore documents provide labels. No profile field grants authority. */
data class ProfileIdentity(val role: String? = null, val verified: Boolean = false, val title: String = "") {
    companion object {
        const val MAX_TITLE = 32
        fun cleanTitle(value: String): String =
            value.filterNot { Character.isISOControl(it) || Character.getType(it) == Character.FORMAT.toInt() }.trim().take(MAX_TITLE)
        fun fromCloud(admin: Map<String, Any?>?, badge: Map<String, Any?>?) = ProfileIdentity(
            role = admin?.let { if (it["role"] == "owner") "Uygulama sahibi" else "Yönetici" },
            verified = badge?.get("verified") == true,
            title = cleanTitle(badge?.get("title") as? String ?: ""),
        )
    }
}
