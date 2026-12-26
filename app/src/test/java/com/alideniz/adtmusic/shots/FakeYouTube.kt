package com.alideniz.adtmusic.shots

import com.alideniz.adtmusic.data.ArtistRef
import com.alideniz.adtmusic.data.CollectionDetail
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.CollectionRef
import com.alideniz.adtmusic.data.Comment
import com.alideniz.adtmusic.data.CommentPage
import com.alideniz.adtmusic.data.SearchCursor
import com.alideniz.adtmusic.data.SearchFilter
import com.alideniz.adtmusic.data.SearchItem
import com.alideniz.adtmusic.data.SearchPage
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.YouTubeRepository
import org.schabi.newpipe.extractor.Page

/** Ağsız YouTube: arama, albüm, sanatçı ve yorum ekranlarını örnek veriyle açar. */
class FakeYouTube : YouTubeRepository() {
    private val s = Samples.songs
    var failing = false
    val asked = mutableListOf<String>()

    private val lale = s.filter { it.artist == "Lale Sokağı" } + (1..14).map { i ->
        Song("lale%07d".format(i), listOf("Gökyüzü", "Son Vapur", "Eylül", "Kıyıda", "Yağmurdan Sonra", "Bir Masal", "Uzakta")[i % 7] + if (i > 7) " (Canlı)" else "", "Lale Sokağı", Samples.cover(i), 170L + i * 9)
    }
    private val albums = listOf("Vapur Saatleri", "Dolunay", "Kıyı", "Gece Yarısı").mapIndexed { i, t ->
        CollectionRef("alb$i", t, "Lale Sokağı", Samples.cover(i + 5), CollectionKind.ALBUM, 10)
    }

    private fun check(what: String) { asked += what; if (failing) throw java.net.UnknownHostException("yok") }

    override suspend fun search(query: String, filter: SearchFilter): SearchPage {
        check("ara:$filter:$query")
        val items: List<SearchItem> = when (filter) {
            SearchFilter.SONGS, SearchFilter.VIDEOS -> lale.map { SearchItem.SongItem(it) }
            SearchFilter.ALBUMS -> albums.map { SearchItem.CollectionItem(it) }
            SearchFilter.PLAYLISTS -> Samples.feed.featured.map { SearchItem.CollectionItem(it) }
            SearchFilter.ARTISTS -> listOf(SearchItem.ArtistItem(ArtistRef("u", "Lale Sokağı", Samples.cover(2), 412_000)))
        }
        return SearchPage(items, null, null)
    }
    override suspend fun searchMore(cursor: SearchCursor, filter: SearchFilter) = SearchPage(emptyList(), null, null)
    override suspend fun suggestions(query: String) = listOf("$query akustik", "$query konser", "$query yeni albüm")
    override suspend fun trending(): List<Song> { check("trend"); return s.reversed() }
    override suspend fun radio(seedId: String): List<Song> { check("radyo:$seedId"); return s }
    override suspend fun song(id: String): Song { check("şarkı:$id"); return (s + lale).firstOrNull { it.id == id } ?: error("yok") }
    override suspend fun collection(url: String, maxSongs: Int): CollectionDetail {
        check("liste:$url")
        val a = albums.firstOrNull { it.url == url } ?: albums[0]
        return CollectionDetail(url, a.title, a.subtitle, a.thumbnail, lale.drop(2).take(10).map { it.copy(thumbnail = a.thumbnail) }, 10)
    }
    override suspend fun comments(id: String): CommentPage {
        check("yorum:$id")
        fun y(i: Int, who: String, text: String, likes: Int, replies: Int = 0, pinned: Boolean = false, hearted: Boolean = false) =
            Comment("y$i", who, null, text, likes, "${i + 1} ay önce", replies, pinned, hearted, byUploader = pinned, verified = pinned, repliesPage = null)
        return CommentPage(listOf(
            y(0, "Lale Sokağı", "Dinlediğiniz için teşekkürler! Konser tarihleri yakında.", 1840, 42, pinned = true),
            y(1, "Ece D.", "Bu şarkı çıktığında lisedeydim. Hâlâ aynı yerdeyim, aynı pencereden bakıyorum.", 963, 12, hearted = true),
            y(2, "vapurcu34", "1:23'teki geçişi kulaklıkla dinleyin, tüyler diken diken", 412, 3),
            y(3, "Mert Y.", "2026'da dinleyen var mı?", 88),
        ), null, total = 1204)
    }
    override suspend fun moreComments(id: String, page: Page) = CommentPage(emptyList(), null)
}
