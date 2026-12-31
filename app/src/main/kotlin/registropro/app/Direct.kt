package registropro.app

import android.webkit.CookieManager
import registropro.scanner.Capture
import registropro.scanner.Navigator
import registropro.scanner.Scanner
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Aggiornamento senza WebView: una semplice richiesta GET per ogni indirizzo che aveva dati,
 * con i cookie dell'accesso già fatto. Molto più veloce e leggero, ma non va con tutti i registri:
 * al minimo dubbio restituisce null e si apre il sito come prima.
 */
object Direct {
    fun interface Get { fun get(url: String): Capture? }

    fun update(saved: Saved, get: Get, now: Long, today: LocalDate = LocalDate.now()): Saved? {
        val site = Navigator.siteOf(saved.startUrl) ?: return null
        if (saved.sources.isEmpty() || saved.problem != null || saved.sources.any { Navigator.siteOf(it) != site }) return null
        val captures = saved.sources.map { get.get(it) ?: return null }
        val result = Scanner(today.toDay()).read(saved.map, captures)
        // Meno roba di prima può essere giusto, ma da qui non si distingue da una pagina sbagliata.
        val fewer = result.items.count { it.isGrade } < saved.items.count { it.isGrade } || result.items.size < saved.items.size
        if (result.items.isEmpty() || fewer || result.unread > 0 || result.broken.isNotEmpty()) return null
        return saved.copy(items = result.items, updatedAt = now)
    }

    fun http(userAgent: String): Get = Get { start ->
        runCatching {
            var url = start
            val cookies = CookieManager.getInstance()
            repeat(4) {
                val c = URL(url).openConnection() as HttpURLConnection
                try {
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 20_000
                    c.readTimeout = 20_000
                    c.setRequestProperty("User-Agent", userAgent)
                    c.setRequestProperty("Accept", "text/html,application/json")
                    cookies.getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
                    val code = c.responseCode
                    c.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }.forEach { e -> e.value.forEach { cookies.setCookie(url, it) } }
                    if (code in 300..399) {
                        val next = URL(URL(url), c.getHeaderField("Location")).toString()
                        if (Navigator.siteOf(next) != Navigator.siteOf(start)) return@runCatching null
                        url = next
                    } else {
                        if (code != 200) return@runCatching null
                        val bytes = c.inputStream.use { it.readNBytesCompat(3_000_000) } ?: return@runCatching null
                        val type = c.contentType.orEmpty()
                        val charset = Regex("charset=([A-Za-z0-9_-]+)").find(type)?.groupValues?.get(1)
                        return@runCatching Capture(start, type.ifEmpty { "text/html" }, String(bytes, charset(charset ?: "UTF-8")))
                    }
                } finally { c.disconnect() }
            }
            null
        }.getOrNull()
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > max) return null
        }
    }
}
