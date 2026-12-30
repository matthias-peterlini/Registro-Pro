package registropro.scanner

/** Riconoscimento dei singoli valori: date, voti, materie, genere di impegno. */
internal class Found<T>(val value: T, val range: IntRange)

internal class Dates(private val today: Day) {
    /** La data, solo se il testo intero è una data. */
    fun whole(text: String): Day? {
        val t = text.trim().trim('(', ')', '.', ',', ':').trim()
        if (t.isEmpty() || t.length > 40) return null
        when (t.lowercase()) {
            "oggi" -> return today
            "ieri" -> return today.plusDays(-1)
            "domani" -> return today.plusDays(1)
        }
        EPOCH.matchEntire(t)?.let { m ->
            val n = m.groupValues[1].toLong()
            return Day.inItaly(if (m.groupValues[1].length >= 12) n / 1000 else n).takeIf { it.year in 2015..2060 }
        }
        val f = find(t) ?: return null
        val rest = t.removeRange(f.range).trim().lowercase()
        return f.value.takeIf { REST.matches(rest) }
    }

    /** La data più probabile dentro un testo libero; "per il ..." vince su "assegnato il ...". */
    fun find(text: String): Found<Day>? {
        val all = (iso(text) + numeric(text) + words(text)).sortedBy { it.range.first }
        return all.firstOrNull { DUE.containsMatchIn(text.substring(0, it.range.first).lowercase()) } ?: all.firstOrNull()
    }

    private fun iso(t: String) = ISO.findAll(t).mapNotNull { m ->
        val (y, mo, d, h, mi, z) = m.destructured
        val day = Day.of(y.toInt(), mo.toInt(), d.toInt())
        val shifted = if (day != null && z.isNotEmpty() && h.isNotEmpty()) {
            val offset = if (z == "Z") 0 else (if (z[0] == '-') -1 else 1) * (z.substring(1, 3).toInt() * 60 + z.takeLast(2).toInt())
            Day.inItaly(day.toEpochDay() * 86400 + (h.toInt() * 60 + mi.toInt() - offset) * 60L)
        } else day
        shifted?.let { Found(it, m.range) }
    }.toList()

    private fun numeric(t: String) = NUMERIC.findAll(t).mapNotNull { m ->
        val (d, _, mo, y) = m.destructured
        date(d.toInt(), mo.toInt(), y)?.let { Found(it, m.range) }
    }.toList()

    private fun words(t: String) = WORDS.findAll(t.lowercase()).mapNotNull { m ->
        val (d, mo, y) = m.destructured
        date(d.toInt(), MONTHS.indexOf(mo.take(3)) + 1, y)?.let { Found(it, m.range) }
    }.toList()

    /** Senza anno si usa l'anno scolastico in corso: settembre-dicembre, poi gennaio-agosto. */
    private fun date(d: Int, m: Int, y: String): Day? {
        val start = if (today.month >= 9) today.year else today.year - 1
        val year = when (y.length) { 0 -> if (m >= 9) start else start + 1; 2 -> 2000 + y.toInt(); else -> y.toInt() }
        return Day.of(year, m, d)
    }

    private companion object {
        val MONTHS = listOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic")
        const val WEEKDAY = "(?:(?:lun|mar|mer|gio|ven|sab|dom)[a-zì]*\\.?,?\\s+)?"
        val EPOCH = Regex("""(?:/Date\()?(1\d{9}|1\d{12})(?:[+-]\d{4})?(?:\)/)?""")
        val ISO = Regex("""(20\d\d)-(\d\d)-(\d\d)(?:[T ](\d\d):(\d\d)(?::\d\d(?:\.\d+)?)?(Z|[+-]\d\d:?\d\d)?)?""")
        val NUMERIC = Regex("""(?<![\d/.\-])(\d{1,2})([/.\-])(\d{1,2})(?:\2(20\d\d|\d\d))?(?![\d/])""")
        val WORDS = Regex(WEEKDAY + """(?<!\d)(\d{1,2})°?\s+(gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre|gen|feb|mar|apr|mag|giu|lug|ago|sett?|ott|nov|dic)(?![a-z])\.?(?:\s+(20\d\d))?""")
        val DUE = Regex("""(?:^|\s)(?:per|entro|consegna|scadenza)(?:\s+(?:il|la|l'|di|entro))*[\s:]*$""")
        val REST = Regex("""(?:lun|mar|mer|gio|ven|sab|dom)?[a-zì]{0,6}\.?,?\s*(?:il|del|per)?\s*(?:(?:ore|alle)?\s*\d\d:\d\d(?::\d\d)?)?""")
    }
}

internal class Grade(val raw: String, val value: Double?, val sure: Boolean = true)

internal object Grades {
    private val NUMBER = Regex("""(10|\d)(?:[.,](\d{1,2}))?\s*(\+|-|−|–|½|¼|¾|1/2| e mezzo| e 1/2)?""")
    private val PAIR = Regex("""(\d{1,2}) ?/ ?(\d{1,2})""")
    private val JUDGEMENT = Regex(
        """(?:gravemente |non |quasi |più che )?(?:ottimo|distinto|buono|discreto|sufficiente|insufficiente|eccellente)|""" +
            """n\.?c\.?|non classificato|assente|impreparato|giustificat[oa]|avanzato|intermedio|base|iniziale|in via di (?:prima )?acquisizione""",
    )

    fun parse(text: String): Grade? {
        val t = text.trim().lowercase()
        if (t.isEmpty() || t.length > 40) return null
        PAIR.matchEntire(t)?.let { m ->
            val (a, b) = m.destructured.toList().map { it.toInt() }
            return when {
                a == 9 && b == 10 -> Grade(text.trim(), null, sure = false) // nove su dieci, o fra il 9 e il 10?
                b == a + 1 && b <= 10 -> Grade(text.trim(), a + 0.5)
                b == 10 && a <= 10 -> Grade(text.trim(), a.toDouble())
                else -> null
            }
        }
        NUMBER.matchEntire(t)?.let { m ->
            val (whole, dec, mark) = m.destructured
            if (dec.isNotEmpty() && mark.isNotEmpty()) return null
            val add = when (mark.trim()) { "" -> 0.0; "+", "¼" -> 0.25; "-", "−", "–" -> -0.25; "¾" -> 0.75; else -> 0.5 }
            val v = "$whole.${dec.ifEmpty { "0" }}".toDouble() + add
            return if (v in 0.0..10.0) Grade(text.trim(), v) else null
        }
        return if (JUDGEMENT.matches(t)) Grade(text.trim(), null) else null
    }

    /** Il primo pezzo di un testo misto ("7½ - orale - 12 nov") che è un voto. */
    fun inside(text: String): Grade? = text.split(Regex("""\s+[-–|·•]\s+|\s*[|·•;:]\s*|\s{2,}""")).takeIf { it.size > 1 }
        ?.firstNotNullOfOrNull(::parse)
}

internal object Subjects {
    private const val NAMES =
        "matematica|italiano|lingua e letteratura italiana|lingua italiana|storia dell'arte|storia e geografia|storia|geografia|geostoria|" +
            "inglese|lingua inglese|francese|lingua francese|spagnolo|lingua spagnola|tedesco|lingua tedesca|latino|lingua e cultura latina|" +
            "greco|lingua e cultura greca|filosofia|fisica|scienze motorie e sportive|scienze motorie|scienze naturali|scienze umane|scienze|" +
            "chimica|biologia|informatica|sistemi e reti|tpsit|t\\.p\\.s\\.i\\.t\\.|telecomunicazioni|gestione progetto|elettronica|elettrotecnica|" +
            "meccanica|disegno e storia dell'arte|disegno|arte e immagine|arte|musica|tecnologia|religione cattolica|religione|irc|" +
            "educazione civica|ed\\. civica|educazione fisica|economia aziendale|economia politica|economia|diritto ed economia|diritto|" +
            "psicologia|topografia|laboratorio di [a-zàèéìòù]+"
    private val ANY = Regex("""(?<![a-zàèéìòù])(?:$NAMES)(?![a-zàèéìòù])""")
    private val WHOLE = Regex("""(?:$NAMES)(?: [a-zàèéìòù. ]{1,25})?""")

    fun isKnown(text: String) = text.length <= 60 && WHOLE.matches(text.trim().lowercase())

    /** Una materia usata come etichetta: all'inizio di un testo o fra due separatori, non dentro una frase. */
    fun inside(text: String): Found<String>? = ANY.findAll(text.lowercase()).firstOrNull { m ->
        val before = text.substring(0, m.range.first).trimEnd()
        val after = text.substring(m.range.last + 1).trimStart()
        (before.isEmpty() || before.last() in "-–:|·,)") && (after.isEmpty() || after.first() in "-–:|·,(")
    }?.let { Found(text.substring(it.range), it.range) }
}

internal object Kinds {
    private val TEST = Regex("""^\W*(?:verific[ah]e?|compit[oi] in classe|interrogazion[ei]|test|prova|prove|simulazione|esame)(?![a-z])""")
    private val WORK = Regex(
        """(?<![a-z])(?:studiare|leggere|esercizi[o]?|ese?\.|pag(?:ina|ine|g)?\.?|ripassare|completare|svolgere|finire|fare|scrivere|""" +
            """portare|consegnare|consegna|preparare|imparare|riassunto|compit[oi]|tradurre|rispondere|guardare)(?![a-z])""",
    )

    fun ofText(text: String): Kind? {
        val t = text.lowercase()
        return when { TEST.containsMatchIn(t) -> Kind.TEST; WORK.containsMatchIn(t) -> Kind.HOMEWORK; else -> null }
    }

    /** Il significato di una casella "Tipo" scritta a parole. */
    fun ofLabel(label: String): Kind? {
        val t = label.lowercase()
        return when {
            TEST.containsMatchIn(t) -> Kind.TEST
            Regex("compit|homework|assignment").containsMatchIn(t) -> Kind.HOMEWORK
            Regex("event|uscita|assemblea|annotazion|promemoria").containsMatchIn(t) -> Kind.EVENT
            else -> null
        }
    }
}

/** Di cosa parla una sezione. L'elenco è chiuso: nella mappa finisce solo il nome, mai il titolo letto. */
internal enum class Topic(pattern: String, val useful: Boolean = true) {
    AVERAGES("medi[ae]\\b|scrutin|pagell|average", false),
    LESSONS("argoment|lezion|lesson|orario|timetable", false),
    ABSENCES("assenz|ritard|absence", false),
    NOTICES("comunicazion|circolar|bachec|avvis|notice|note disciplinar", false),
    AGENDA("agenda|diario|planner|compiti e verifiche|verifiche e compiti|impegni"),
    TESTS("prossime verifiche|verifiche|compiti in classe|interrogazioni"),
    HOMEWORK("compiti|homework|da fare|assegn"),
    GRADES("vot[oi]\\b|valutazion|grade|evaluation");

    private val regex = Regex(pattern)

    companion object {
        fun of(text: String): Topic? = text.lowercase().let { t -> entries.firstOrNull { it.regex.containsMatchIn(t) } }
    }
}
