package registropro.scanner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SupportTest {
    @Test fun seguePagineUtiliMaNonAzioni() {
        val links = listOf(
            Link("https://web.scuola.example/voti", "Voti"), Link("https://api.scuola.example/agenda", "Agenda"),
            Link("https://web.scuola.example/logout?da=voti", "Voti"), Link("https://web.scuola.example/x", "Giustifica compiti"),
            Link("https://altro.test/voti", "Voti"), Link("http://web.scuola.example/voti2", "Voti"),
            Link("https://web.scuola.example/assenze", "Assenze"), Link("https://web.scuola.example/voti", "Voti"),
        )
        assertEquals(listOf("https://web.scuola.example/voti", "https://api.scuola.example/agenda"),
            Navigator.usefulLinks(links, "https://web.scuola.example/home").map { it.href })
    }

    @Test fun ripulisceIlLink() {
        assertEquals("https://web.scuola.example/x", Navigator.normalize(" web.scuola.example/x "))
        assertEquals("https://scuola.example", Navigator.normalize("http://scuola.example"))
        for (bad in listOf("", "ciao", "javascript://a.it", "due parole.it", "file:///etc/x")) assertNull(Navigator.normalize(bad), bad)
    }

    @Test fun conti() {
        fun g(s: String, v: Double?, counts: Boolean = true) = Item(Kind.GRADE, s, Day(2026, 10, 1), "", "x", v, counts, 1.0)
        val m = listOf(g("Mate", 6.0), g("Mate", 7.0), g("Mate", 2.0, false), g("Mate", null))
        assertEquals(6.5, Stats.average(m))
        assertEquals(8.0, Stats.needed(m, 7.0))
        assertEquals(7.75, Stats.overall(m + g("Storia", 9.0)))
        assertNull(Stats.average(emptyList()))
    }

    @Test fun laStrutturaNonContieneDati() {
        val html = Capture("https://a.example/voti?sid=segreto1", "text/html", "<table><tr><th>Voto</th></tr><tr><td class='v'>Mario Rossi 7½</td></tr></table>")
        val json = Capture("https://a.example/api", "application/json", """{"voti":{"Matematica":[{"nome":"Mario","v":7}]}}""")
        val out = Anonymizer.describe(listOf(html, json))
        for (secret in listOf("Mario", "Rossi", "7", "segreto1", "Matematica")) assertFalse(secret in out, "$secret in $out")
        assertTrue("class=v" in out && "\"voti\"" in out && "[voto]" in out, out)
    }
}
