package com.loganscott.tamrielledger.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipInputStream

/**
 * Downloads Tamriel Trade Centre's daily price table (the same file their PC add-on uses).
 * It's a ~3 MB zip, so the app only fetches it when asked or once a day.
 */
object TtcClient {

    suspend fun fetchPrices(server: Server, wanted: Set<Int>): Map<Int, Double> = withContext(Dispatchers.IO) {
        val conn = URL("https://${server.host}/download/PriceTable").openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.setRequestProperty("User-Agent", "TamrielLedger/1.0 (Android; personal price tracker)")
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Trade Centre answered ${conn.responseCode}")
            }
            ZipInputStream(BufferedInputStream(conn.inputStream)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name.startsWith("PriceTable") && entry.name.endsWith(".lua")) {
                        val text = zip.readBytes().toString(Charsets.UTF_8)
                        return@withContext PriceTableParser.parse(text, wanted)
                    }
                }
            }
            throw IOException("No price table inside the download")
        } finally {
            conn.disconnect()
        }
    }

    /** Web page listing current trader offers for an item. */
    fun searchUrl(server: Server, resource: Resource): String {
        val name = URLEncoder.encode(resource.name, "UTF-8")
        val id = resource.ttcId?.let { "ItemID=$it&" } ?: ""
        return "https://${server.host}/pc/Trade/SearchResult?${id}ItemNamePattern=$name&SortBy=Price&SortDirection=Ascending"
    }
}
