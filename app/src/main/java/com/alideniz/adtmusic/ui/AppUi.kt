package com.alideniz.adtmusic.ui

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.Song

sealed interface SheetSpec {
    data class SongOptions(
        val song: Song,
        val playlistId: Long? = null,
        val queueIndex: Int? = null,
        /** Doluysa menüde "Birden çok seç" görünür. */
        val onSelect: (() -> Unit)? = null,
        /** Geçmiş ya da "Tekrar dinle"den açıldıysa menüde "Geçmişten çıkar" görünür. */
        val fromHistory: Boolean = false,
    ) : SheetSpec
    data class AddToPlaylist(val songs: List<Song>, val onDone: () -> Unit = {}) : SheetSpec
    data object SleepTimer : SheetSpec
    /** Şarkıyla uyan; [song] verilirse alarmın şarkısı o olur. */
    data class Wake(val song: Song? = null) : SheetSpec
    data object Speed : SheetSpec
    data object Queue : SheetSpec
    data class AddMoment(val song: Song, val positionMs: Long) : SheetSpec
    data class Capsule(val row: com.alideniz.adtmusic.data.db.MomentRow) : SheetSpec
    data object Update : SheetSpec
    data object News : SheetSpec
    data class SongInfo(val song: Song) : SheetSpec
    data class Comments(val song: Song) : SheetSpec
    /** Listeyi elle ya da ada/sanatçıya göre sıralama. */
    data class SortPlaylist(val id: Long, val name: String) : SheetSpec
    /** [fromLibrary]: liste sayfası açık değilken çal/karıştır da görünür. */
    data class PlaylistMenu(val id: Long, val fromLibrary: Boolean = false, val onDeleted: () -> Unit = {}) : SheetSpec
    /** Beğenilenler ve İndirilenler'in sırası; seçilen [pref]'te saklanır. */
    data class SortSongs(val pref: com.alideniz.adtmusic.data.Settings.Pref<String>) : SheetSpec
    data class EditPlaylist(val id: Long, val name: String, val description: String) : SheetSpec
    data class PlaylistCover(
        val id: Long,
        val name: String,
        val songCount: Int,
        val covers: List<String?>,
        val hasCustom: Boolean,
    ) : SheetSpec
    /** "Bir daha önerme" denen şarkılar. */
    data object NotWanted : SheetSpec
    /** Sözlerin zamanını kaydırma ve başka söz seçme. */
    data class LyricsTools(val song: Song) : SheetSpec
    /** [lines]: şarkının boş olmayan bütün satırları; [index]: dokunulan. Kartta yanındaki satırlar eklenebilir. */
    data class LyricCard(val song: Song, val lines: List<String>, val index: Int) : SheetSpec {
        companion object {
            /** [at]: boş satırlar da sayılarak dokunulan satır. */
            fun of(song: Song, all: List<com.alideniz.adtmusic.data.LyricLine>, at: Int): LyricCard =
                LyricCard(song, all.map { it.text.trim() }.filter { it.isNotEmpty() }, all.take(at).count { it.text.isNotBlank() })
        }
    }
    data class Recommend(val song: Song) : SheetSpec
    /** Hikâyelik görsel ya da bağlantı. */
    data class ShareSong(val song: Song) : SheetSpec
    data class Input(
        val title: String,
        val initial: String,
        val confirm: String,
        val placeholder: String = "Ad yaz",
        val password: Boolean = false,
        /** Panel bir şarkıyla ilgiliyse: başlığın üstünde kapağıyla görünür. */
        val song: Song? = null,
        val onConfirm: (String) -> Unit,
    ) : SheetSpec
    /** Profilde sabitlenmiş liste: şarkıları gösterir, çalar, kendi listelerine ekletir. */
    data class SharedList(val name: String, val owner: String, val songs: List<Song>) : SheetSpec
    /** Arkadaş sayfasının ⋯ menüsü. [loved]: Sevgilim diye işaretli mi (yalnızca bu telefonda). */
    data class FriendMenu(val name: String, val loved: Boolean, val loveTheme: Boolean, val onLoved: () -> Unit, val onTheme: () -> Unit, val onRemove: () -> Unit) : SheetSpec
    data class Confirm(
        val title: String,
        val message: String,
        val confirm: String,
        val onConfirm: () -> Unit,
    ) : SheetSpec
}

/** Ekranlar arası paylaşılan arayüz durumu: açık sayfa, oynatıcı, alt panel. */
@Stable
class AppUi(
    private val navigateImpl: (String) -> Unit,
    private val backImpl: () -> Unit,
    /** Ekran döndürülünce oynatıcı açık kalsın: yeni ekran bu hâlde başlar. */
    startExpanded: Boolean = false,
    startLyrics: Boolean = false,
) {
    var sheet by mutableStateOf<SheetSpec?>(null)
        private set
    /** Oynatıcı açık olsun mu (hedef). Ekrandaki yeri [player] içinde, parmağı izleyerek değişir. */
    var playerExpanded by mutableStateOf(startExpanded)
    var lyricsMode by mutableStateOf(startLyrics)
    /** Tam ekran oynatıcının açılma durumu ve kapağın yeri. */
    val player = PlayerSheetState(startExpanded)

    /** Etkin sekmeye yeniden basınca artar: o sekmenin listesi başa döner. */
    var scrollTop by mutableStateOf(0)

    /** Kısayoldan "Ara" açılınca klavye hemen gelsin. */
    var focusSearch = false

    fun show(spec: SheetSpec) {
        sheet = spec
    }

    fun dismiss() {
        sheet = null
    }

    fun navigate(route: String) {
        playerExpanded = false
        sheet = null
        navigateImpl(route)
    }

    fun back() = backImpl()

    fun openPlayer(lyrics: Boolean = false) {
        lyricsMode = lyrics
        playerExpanded = true
    }
}

val LocalAppUi = staticCompositionLocalOf<AppUi> { error("AppUi sağlanmadı") }

/** Mini oynatıcı ve alt menünün kapladığı yükseklik; listelerin sonuna boşluk olarak eklenir. */
val LocalBottomInset = staticCompositionLocalOf { 0.dp }

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val LIKED = "liked"
    const val DOWNLOADS = "downloads"
    const val HISTORY = "history"
    const val STATS = "stats"
    /** Bütün kullanıcıların isimsiz toplamları; sunucu yalnızca geliştiriciye verir. */
    const val USAGE = "usage"
    const val SETTINGS = "settings"
    const val EQUALIZER = "equalizer"
    const val WRAPPED = "wrapped"
    const val GUESS = "guess"
    const val FOLLOWING = "following"
    const val MOMENTS = "moments"
    const val BADGES = "badges"
    const val IMPORT = "import"
    const val ACCOUNT = "account?mode={mode}"
    const val BLENDS = "blends"
    const val BLEND = "blend/{code}"
    const val FRIENDS = "friends"
    /** Kendi profilim; misafire hesabın ne işe yaradığını anlatır. */
    const val PROFILE = "profile"
    const val PROFILE_EDIT = "profile/edit"
    const val PROFILE_SECTIONS = "profile/sections"
    const val SHOWCASE = "profile/showcase"
    const val FAVORITES = "profile/favorites"
    /** Haftanın şarkısını seçme */
    const val WEEK = "profile/week"
    /** Arkadaşla tahmin yarışı; [duel] doluysa onun davetine yanıt */
    const val DUEL = "duel/{uid}?game={game}"
    fun duel(uid: String, game: String? = null) = "duel/$uid" + if (game != null) "?game=${Uri.encode(game)}" else ""
    const val FRIEND = "friend/{uid}"
    fun friend(uid: String) = "friend/$uid"
    const val CHAT = "chat/{uid}"
    fun chat(uid: String) = "chat/$uid"
    const val MIX = "mix/{kind}"

    /** [mode]: "login" ya da "signup" */
    fun account(mode: String = "login") = "account?mode=$mode"
    fun blend(code: String) = "blend/$code"
    const val SMART = "smart/{kind}"

    fun mix(kind: String) = "mix/$kind"
    fun smart(kind: String) = "smart/$kind"
    const val COLLECTION = "collection?url={url}&kind={kind}"
    const val ARTIST = "artist?name={name}&thumb={thumb}"
    const val PLAYLIST = "playlist/{id}"
    const val MOOD = "mood?label={label}&query={query}"

    fun collection(url: String, kind: CollectionKind) = "collection?url=${Uri.encode(url)}&kind=${kind.name}"
    fun artist(name: String, thumb: String?) = "artist?name=${Uri.encode(name)}&thumb=${Uri.encode(thumb ?: "")}"
    fun playlist(id: Long) = "playlist/$id"
    fun mood(label: String, query: String) = "mood?label=${Uri.encode(label)}&query=${Uri.encode(query)}"
}
