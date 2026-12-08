package com.lamboorg.stickycards.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** One audio file for a word. kind: s = standard-accent recording, k = Kansai-accent recording, v = VOICEVOX, K = kanji readings. */
class VoiceClip(val kind: Char, val pack: String, val file: String)

class PackInfo(val id: String, val name: String, val file: String, val bytes: Long, val files: Int, val words: Int)

/**
 * Real pronunciation audio (Kanji alive + WaniKani recordings, VOICEVOX for the rest), downloaded as packs
 * from the repo's `audio` branch. Every clip's reading was checked against the dictionary when the packs were built.
 */
class Voice(private val ctx: Context) {
    companion object {
        const val BASE = "https://raw.githubusercontent.com/Lamboorg/sticky-cards/audio/"
    }

    private val dir = File(ctx.filesDir, "audio").apply { mkdirs() }

    @Volatile
    private var index: Map<String, List<VoiceClip>>? = null

    var packs by mutableStateOf<List<PackInfo>>(emptyList())
        private set
    var voiceCredit by mutableStateOf<String?>(null)
        private set

    /** Bumped when packs are installed or removed, so screens refresh. */
    var installedRev by mutableStateOf(0)
        private set

    private var player: MediaPlayer? = null

    init {
        try {
            loadLocal()
        } catch (e: Exception) {
            // no packs yet
        }
    }

    private fun hira(s: String) = Kana.toHiragana(s).replace('～', '〜')
    private fun norm(s: String) = s.replace('～', '〜').trim()
    private fun key(word: String, reading: String) = norm(word) + "\t" + hira(reading)

    private fun loadLocal() {
        val m = File(dir, "manifest.json")
        if (m.exists()) parseManifest(m.readText())
        val f = File(dir, "index.tsv")
        if (f.exists()) {
            val map = HashMap<String, MutableList<VoiceClip>>()
            f.forEachLine { line ->
                val p = line.split('\t')
                if (p.size >= 5 && p[2].isNotEmpty()) {
                    val k = if (p[2] == "K") "K\t" + p[0] else p[0] + "\t" + p[1]
                    map.getOrPut(k) { ArrayList() } += VoiceClip(p[2][0], p[3], p[4])
                }
            }
            index = map
        }
    }

    private fun parseManifest(text: String) {
        val o = JSONObject(text)
        voiceCredit = o.optString("voice").takeIf { it.isNotEmpty() && it != "null" }
        val a = o.optJSONArray("packs") ?: return
        packs = (0 until a.length()).map { i ->
            val p = a.getJSONObject(i)
            PackInfo(p.getString("id"), p.optString("name"), p.getString("file"), p.optLong("bytes"), p.optInt("files"), p.optInt("words"))
        }
    }

    val hasIndex: Boolean get() = index != null

    fun isInstalled(pack: String) = File(dir, "$pack/.done").exists()

    private fun get(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "StickyCards")
        if (c.responseCode !in 200..299) {
            c.disconnect()
            throw java.io.IOException("HTTP ${c.responseCode}")
        }
        return c
    }

    /** Fetches the pack list and the word index (small). */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val manifest = get(BASE + "manifest.json").let { c -> try { c.inputStream.readBytes().toString(Charsets.UTF_8) } finally { c.disconnect() } }
        val tmp = File(dir, "index.tsv.tmp")
        get(BASE + "index.tsv").let { c -> try { c.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } } } finally { c.disconnect() } }
        tmp.renameTo(File(dir, "index.tsv"))
        File(dir, "manifest.json").writeText(manifest)
        loadLocal()
    }

    suspend fun download(p: PackInfo, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val target = File(dir, p.id)
        val zip = File(dir, p.id + ".zip.part")
        val c = get(BASE + p.file)
        try {
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else p.bytes
            c.inputStream.use { inp ->
                zip.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var n = 0L
                    while (true) {
                        val r = inp.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        n += r
                        if (total > 0) onProgress((n.toFloat() / total).coerceAtMost(0.99f))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        target.deleteRecursively()
        target.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = File(e.name).name
                if (e.isDirectory || name.isEmpty()) continue
                File(target, name).outputStream().use { z.copyTo(it) }
            }
        }
        zip.delete()
        File(target, ".done").writeText(p.bytes.toString())
        onProgress(1f)
        withContext(Dispatchers.Main) { installedRev++ }
    }

    fun delete(p: PackInfo) {
        File(dir, p.id).deleteRecursively()
        installedRev++
    }

    fun installedBytes(): Long = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private fun pick(clips: List<VoiceClip>, kansai: Boolean): List<VoiceClip> {
        val order = if (kansai) "skv" else "sv"
        return clips.filter { it.kind in order }.sortedBy { order.indexOf(it.kind) }
    }

    /** Clips for a word, best first. forms = other spellings of the same dictionary entry. */
    fun clipsFor(word: String, reading: String, forms: List<String>, kansai: Boolean): List<VoiceClip> {
        val idx = index ?: return emptyList()
        val r = reading.ifEmpty { word }
        val keys = LinkedHashSet<String>()
        keys += key(word, r)
        keys += key(word.trimStart('〜'), r.trimStart('〜'))
        for (f in forms) keys += key(f, r)
        val all = keys.flatMap { idx[it].orEmpty() }.distinctBy { it.file }
        return pick(all, kansai)
    }

    fun kanjiClip(ch: String): VoiceClip? = index?.get("K\t$ch")?.firstOrNull()

    fun fileOf(c: VoiceClip): File? = File(dir, "${c.pack}/${c.file}.ogg").takeIf { it.exists() }

    fun packOf(c: VoiceClip): PackInfo? = packs.firstOrNull { it.id == c.pack }

    fun play(f: File, times: Int) {
        stop()
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            mp.setDataSource(f.path)
            var left = times.coerceAtLeast(1)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener {
                left--
                if (left > 0) {
                    it.seekTo(0)
                    it.start()
                } else {
                    it.release()
                    if (player === it) player = null
                }
            }
            mp.setOnErrorListener { p, _, _ ->
                p.release()
                if (player === p) player = null
                true
            }
            player = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            mp.release()
        }
    }

    fun stop() {
        try {
            player?.release()
        } catch (e: Exception) {
            // already released
        }
        player = null
    }
}
