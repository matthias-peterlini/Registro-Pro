package registropro.scanner

class Link(val href: String, val text: String)

/** Sceglie quali pagine aprire da sola l'app quando cerca voti e compiti. */
object Navigator {
    // Mai toccare link che potrebbero fare qualcosa: l'app deve solo leggere.
    private val DANGEROUS = Regex(
        "log-?_?out|log-?_?off|sign-?_?out|\\besci\\b|disconn|elimin|delete|cancell|rimuov|giustific|firma|conferm|prenot|pag[ao]ment|modific|invia|salva|download|\\.pdf",
    )

    fun usefulLinks(links: List<Link>, currentUrl: String, limit: Int = 8): List<Link> {
        val site = siteOf(currentUrl) ?: return emptyList()
        return links.asSequence()
            .filter { it.href.startsWith("https://") && siteOf(it.href) == site }
            .filter { !DANGEROUS.containsMatchIn("${it.text} ${it.href}".lowercase()) }
            .filter { l -> l.text.length <= 60 && Topic.of(l.text)?.useful == true }
            .distinctBy { it.href.substringBefore('#').ifEmpty { it.href } + it.href.substringAfter('#', "") }
            .filter { it.href != currentUrl }
            .take(limit).toList()
    }

    /** Le ultime due parti del dominio: "web.spaggiari.eu" e "api.spaggiari.eu" sono lo stesso sito. */
    fun siteOf(url: String): String? {
        val host = hostOf(url) ?: return null
        val parts = host.split('.')
        val n = if (parts.size > 2 && parts[parts.size - 2] in setOf("edu", "gov", "co", "com")) 3 else 2
        return parts.takeLast(n).joinToString(".")
    }

    fun hostOf(url: String): String? = Regex("^https://([a-z0-9.-]+)(?::\\d+)?(?:[/?#]|$)").find(url.lowercase())?.groupValues?.get(1)

    /** Quello che scrive l'utente, ripulito. Solo https: ci passa una password. */
    fun normalize(input: String): String? {
        val t = input.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val url = when {
            t.startsWith("https://", true) -> "https://" + t.substring(8)
            t.startsWith("http://", true) -> "https://" + t.substring(7)
            "://" in t -> return null
            else -> "https://$t"
        }
        val host = hostOf(url) ?: return null
        return url.takeIf { '.' in host.trim('.') && !host.startsWith('.') }
    }
}
