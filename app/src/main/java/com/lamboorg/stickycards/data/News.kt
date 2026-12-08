package com.lamboorg.stickycards.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

class NewsItem(val title: String, val description: String, val link: String, val time: Long)

/** Japanese headlines (ニュース) from public RSS feeds. */
object News {
    val sources = listOf(
        "BBC" to "https://feeds.bbci.co.uk/japanese/rss.xml",
        "NHK" to "https://www.nhk.or.jp/rss/news/cat0.xml",
    )

    suspend fun fetch(url: String): List<NewsItem> = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "StickyCards/1.0 (Android)")
        try {
            conn.inputStream.use { parse(it) }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(input: java.io.InputStream): List<NewsItem> {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)
        val out = ArrayList<NewsItem>()
        var inItem = false
        var title = ""
        var desc = ""
        var link = ""
        var date = ""
        var tag = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    tag = p.name
                    if (tag == "item" || tag == "entry") {
                        inItem = true; title = ""; desc = ""; link = ""; date = ""
                    }
                    if (inItem && tag == "link") {
                        val href = p.getAttributeValue(null, "href")
                        if (!href.isNullOrEmpty()) link = href
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inItem) {
                    val t = p.text ?: ""
                    when (tag) {
                        "title" -> title += t
                        "description", "summary" -> desc += t
                        "link" -> if (t.isNotBlank()) link += t.trim()
                        "pubDate", "updated", "published" -> date += t
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (p.name == "item" || p.name == "entry") {
                        inItem = false
                        out += NewsItem(clean(title), clean(desc), link.trim(), parseDate(date.trim()))
                    }
                    tag = ""
                }
            }
            ev = p.next()
        }
        return out
    }

    private fun clean(s: String) = s.replace(Regex("<[^>]+>"), "").replace("&nbsp;", " ").replace("&amp;", "&")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").trim()

    private fun parseDate(s: String): Long {
        val fmts = listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz", "yyyy-MM-dd'T'HH:mm:ssXXX")
        for (f in fmts) {
            val t = try {
                SimpleDateFormat(f, Locale.US).parse(s)?.time
            } catch (e: Exception) {
                null
            }
            if (t != null) return t
        }
        return 0L
    }
}
