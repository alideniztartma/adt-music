# Yalnız deneme dalında: "klip" adresi bilgisayardaki deneme videosuna gider, gerçek şarkıda asıl yol çalışır.
def sub(p,a,b):
    s=open(p).read(); assert a in s,(p,a); open(p,"w").write(s.replace(a,b,1))
B="app/src/main/java/com/alideniz/adtmusic/"
sub(B+"data/Clips.kt","    open suspend fun find(song: Song): Clip? = withContext(Dispatchers.IO) {","    open suspend fun find(song: Song): Clip? = withContext(Dispatchers.IO) {\n        known(song.id)?.let { return@withContext it.clip }\n        if (song.title.startsWith(\"Gece Vapuru\")) return@withContext Clip(\"klipnormal1\", 213)\n        if (song.title.startsWith(\"Kırık Plak\")) return@withContext Clip(\"klipsabit11\", 213)\n        android.util.Log.i(\"ADTKLIP\", \"gerçek arama: \" + song.title)")
sub(B+"data/Clips.kt","        val pick = ClipMatch","        android.util.Log.i(\"ADTKLIP\", \"bulunan: \" + found.take(4))\n        val pick = ClipMatch")
sub(B+"data/YouTubeRepository.kt","    open fun resolveClip(videoId: String, maxHeight: Int): ResolvedStream {","    open fun resolveClip(videoId: String, maxHeight: Int): ResolvedStream {\n        if (videoId.startsWith(\"klip\")) return ResolvedStream(\"http://10.0.2.2:8099/$videoId.mp4\", null, 0, Long.MAX_VALUE)\n        android.util.Log.i(\"ADTKLIP\", \"gerçek akış: $videoId\")")
sub(B+"playback/ChunkedDataSource.kt",'!host.endsWith("googlevideo.com")','!host.endsWith("googlevideo.com") && host != "10.0.2.2"')
sub("app/src/main/AndroidManifest.xml","<application","<application android:usesCleartextTraffic=\"true\"")
sub(B+"ui/screens/LiveCover.kt","            override fun onPlayerError(error: PlaybackException) { failed = true }","            override fun onPlayerError(error: PlaybackException) { failed = true; android.util.Log.e(\"ADTKLIP\", \"klip hatası\", error) }")
sub(B+"ui/screens/LiveCover.kt","            bars = ClipLook.bars(frames, LOOK_W, LOOK_H)\n            if","            bars = ClipLook.bars(frames, LOOK_W, LOOK_H)\n            android.util.Log.i(\"ADTKLIP\", \"bant $bars hareket \" + frames.zipWithNext { a, b -> ClipLook.change(a, b) })\n            if")
