package registropro.scanner

/**
 * Impara da solo dove un registro tiene voti, compiti e verifiche.
 *
 * [learn] produce una [RegisterMap] che si può salvare e riusare; [read] la applica.
 * [today] serve per le date senza anno e per "oggi" e "domani".
 */
class Scanner(today: Day) {
    private val dates = Dates(today)
    private val extractor = Extractor(dates)

    fun learn(captures: List<Capture>): RegisterMap {
        val groups = captures.flatMap(extractor::extract).filter { it.topic?.useful != false }
        val candidates = merge(groups).filter { it.records.size >= 2 }.mapNotNull { g -> classify(g)?.let { g to it } }
            // A parità di righe e di campi vince il blocco più interno: uno esterno ("la giornata")
            // oggi può contenere un solo impegno e domani due.
            .sortedWith(
                compareByDescending<Pair<Group, Rule>> { it.first.records.size }.thenByDescending { it.second.roles.size }
                    .thenByDescending { it.first.locator.count { ch -> ch == '>' } },
            )
        val kept = mutableListOf<Pair<Group, Rule>>()
        for (c in candidates) if (kept.none { overlap(it.first, c.first) }) kept += c
        return RegisterMap(rules = kept.map { it.second })
    }

    fun read(map: RegisterMap, captures: List<Capture>): ScanResult {
        val perPage = captures.map { c -> extractor.extract(c).associateBy { it.locator } }
        val missing = mutableListOf<Rule>()
        val broken = mutableListOf<Rule>()
        val batches = mutableListOf<List<Item>>()
        var unread = 0
        for (rule in map.rules) {
            val found = perPage.mapNotNull { it[rule.locator] }
            if (found.isEmpty()) { missing += rule; continue }
            var total = 0
            var ok = 0
            for (g in found) {
                val items = g.records.mapNotNull { toItem(it, rule, g.topic) }
                total += g.records.size
                ok += items.size
                batches += items
            }
            unread += total - ok
            if (ok < total * 0.7) broken += rule
        }
        // Quello che lo studente ha insegnato a mano vale più di quello indovinato.
        val taught = dedupe(map.taught.flatMap { rule -> captures.map { Teach.read(rule, it, dates) } })
        val kinds = map.taught.mapTo(HashSet()) { it.kind }
        val guessed = dedupe(batches).filter { g -> g.kind !in kinds && taught.none { it.date == g.date && it.kind != Kind.GRADE && g.kind != Kind.GRADE && it.text == g.text } }
        return ScanResult((guessed + taught).sortedBy { it.date }, missing, broken, unread)
    }

    private fun merge(groups: List<Group>) = groups.groupBy { it.locator }.map { (k, v) ->
        Group(k, v.first().topic, v.flatMapTo(mutableListOf()) { it.records })
    }

    private fun overlap(a: Group, b: Group): Boolean {
        val inA = a.records.mapNotNullTo(HashSet()) { it.element }
        val inB = b.records.mapNotNullTo(HashSet()) { it.element }
        return inB.any { e -> generateSequence(e) { it.parent() }.any { it in inA } } ||
            inA.any { e -> generateSequence(e) { it.parent() }.any { it in inB } }
    }

    // ---- Apprendimento ----

    private inner class Column(val key: String, records: List<Record>) {
        val values = records.mapNotNull { read(it, key) }
        val coverage = values.size.toDouble() / records.size
        /** Le parole usate dal registro, senza i nomi interni dello scanner ("^date", "~subject"). */
        val words = (if (key in setOf(CTX_DATE, CTX_SUBJECT, CTX_HEADING)) "" else key.substringBefore('~')).replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase()
        fun share(test: (String) -> Boolean) = if (values.isEmpty()) 0.0 else values.count(test).toDouble() / values.size
        fun named(regex: Regex) = regex.containsMatchIn(words)
    }

    private fun classify(g: Group): Rule? {
        val base = g.records.flatMapTo(LinkedHashSet()) { it.fields.keys }
        val keys = base + base.filter { !it.startsWith("^") }.flatMap { listOf("$it$IN_DATE", "$it$IN_SUBJECT", "$it$IN_GRADE") }
        val cols = keys.map { Column(it, g.records) }.filter { it.values.isNotEmpty() }
        val roles = LinkedHashMap<Role, String>()

        // Prima il voto: "7/8" può essere anche una data, decide l'insieme della colonna.
        val gradeCols = cols.filter { it.coverage >= 0.8 && it.share { v -> Grades.parse(v) != null } >= 0.8 && !it.named(NOT_GRADE) }
            .associateWith { gradeScore(it, g.topic) }.filterValues { it >= 0.5 }.toList().sortedByDescending { it.second }
        val date = cols.filter { c -> c.coverage >= 0.8 && gradeCols.none { it.first.key == c.key } && c.share { dates.whole(it) != null } >= 0.9 }
            .maxByOrNull(::dateScore) ?: return null
        roles[Role.DATE] = date.key

        val subject = cols.filter { it !== date && it.coverage >= 0.5 && gradeCols.none { g -> g.first === it } }
            .associateWith(::subjectScore).filterValues { it >= 0.5 }.maxByOrNull { it.value }
        subject?.let { roles[Role.SUBJECT] = it.key.key }

        val grades = gradeCols.isNotEmpty() && g.topic !in setOf(Topic.AGENDA, Topic.HOMEWORK, Topic.TESTS)
        if (grades) {
            if (subject == null) return null
            roles[Role.GRADE] = gradeCols.first().first.key
            gradeCols.drop(1).firstOrNull { (c, _) -> c.share { Regex("[\\d.,]+").matches(it) } == 1.0 }?.let { roles[Role.GRADE_NUMBER] = it.first.key }
            cols.firstOrNull { c -> c.named(Regex("media|average")) && c.share { flag(it) != null } == 1.0 }?.let { roles[Role.COUNTS] = it.key }
        }

        val used = roles.values.map { it.substringBefore('~') }.toSet()
        cols.firstOrNull { c -> isType(c) && c.key !in used }?.let { roles[Role.TYPE] = it.key }
        // Un testo da cui si è presa la data resta comunque il testo dell'impegno.
        cols.filter { c -> '~' !in c.key && !c.key.startsWith("^") && c.key !in roles.values && '@' !in c.key && !c.named(NOT_TEXT) }
            .filter { c -> c.share { v -> v.any(Char::isLetter) && dates.whole(v) == null } >= 0.8 }
            .maxByOrNull { c -> c.values.sumOf { it.length }.toDouble() / g.records.size + (if (c.named(TEXT)) 15 else 0) -
                // Una riga che contiene la data è spesso "Orale · 12/11 · Prof. Rossi": va bene solo se non c'è altro.
                if (c.share { dates.find(it) != null } >= 0.8) 40 else 0 }
            ?.let { roles[Role.TEXT] = it.key }

        if (grades) {
            val conf = 0.45 + 0.35 * minOf(1.0, gradeCols.first().second) + 0.2 * minOf(1.0, subject!!.value)
            return Rule(g.locator, true, roles, confidence = conf)
        }

        val textKey = roles[Role.TEXT] ?: return null
        val texts = g.records.mapNotNull { r -> read(r, textKey)?.let { body(it) } }
        val evidence = (if (g.topic in setOf(Topic.AGENDA, Topic.HOMEWORK, Topic.TESTS)) 0.5 else 0.0) +
            0.4 * texts.count { Kinds.ofText(it) != null } / texts.size.coerceAtLeast(1) + if (subject != null) 0.2 else 0.0
        if (evidence < 0.5) return null
        val codes = roles[Role.TYPE]?.let { learnCodes(g, it, textKey) }.orEmpty()
        return Rule(g.locator, false, roles, codes, minOf(1.0, 0.4 + 0.6 * evidence))
    }

    private fun gradeScore(c: Column, topic: Topic?): Double {
        var s = 0.3
        if (c.named(GRADE)) s += 0.4
        if (topic == Topic.GRADES) s += 0.3
        if (c.share { !Regex("\\d+").matches(it) } > 0.1) s += 0.25 // "7+" e "6½" esistono solo per i voti
        if (c.share { Regex("[\\d.,]+").matches(it) } < 1.0) s += 0.1 // meglio il voto com'è scritto del suo numero
        return s
    }

    private fun dateScore(c: Column): Double =
        (if (c.named(DUE)) 1.0 else 0.0) - (if (c.named(CREATED)) 2.0 else 0.0) - (if ('~' in c.key) 0.5 else 0.0) - (if (c.key.startsWith("^")) 0.4 else 0.0)

    private fun subjectScore(c: Column): Double {
        if (c.share { it.any(Char::isLetter) && it.length <= 60 && dates.whole(it) == null } < 0.9) return 0.0
        val known = c.share(Subjects::isKnown)
        val named = c.named(SUBJECT)
        // Il titolo sopra le righe conta anche se la materia non è nel vocabolario.
        val heading = c.key == CTX_HEADING && known >= 0.3
        return known * 0.8 + (if (named) 0.5 else 0.0) + (if (heading) 0.7 else 0.0) + c.coverage * 0.1 -
            (if ('~' in c.key) 0.2 else 0.0) // il campo intero accetta anche materie sconosciute
    }

    private fun isType(c: Column) = c.values.distinct().size <= 8 && c.values.all { it.length <= 25 } &&
        (c.named(Regex("tipo|type|categ|kind")) || c.share { Kinds.ofLabel(it) != null } >= 0.8)

    private fun learnCodes(g: Group, typeKey: String, textKey: String): Map<String, Kind> =
        g.records.mapNotNull { r -> read(r, typeKey)?.let { it to read(r, textKey) } }
            .filter { (code, _) -> code.length <= 3 && Kinds.ofLabel(code) == null }
            .groupBy({ it.first }, { it.second?.let(Kinds::ofText) ?: Kind.EVENT })
            .mapValues { (_, kinds) -> kinds.groupingBy { it }.eachCount().maxBy { it.value } }
            .mapValues { it.value.key }

    // ---- Lettura ----

    private fun read(r: Record, key: String): String? = when {
        '~' !in key -> r.fields[key]
        else -> r.fields[key.substringBefore('~')]?.let { text ->
            when ("~" + key.substringAfter('~')) {
                IN_DATE -> dates.find(text)?.value?.toString()?.takeIf { dates.whole(text) == null }
                IN_SUBJECT -> Subjects.inside(text)?.value
                else -> Grades.inside(text)?.raw
            }
        }
    }

    private fun toItem(r: Record, rule: Rule, topic: Topic?): Item? {
        fun value(role: Role) = rule.roles[role]?.let { read(r, it) }
        val date = value(Role.DATE)?.let(dates::whole) ?: return null
        val subject = value(Role.SUBJECT)
        val text = value(Role.TEXT).orEmpty()
        if (rule.grades) {
            val grade = value(Role.GRADE)?.let(Grades::parse) ?: return null
            val number = value(Role.GRADE_NUMBER)?.let(Grades::parse)?.value
            val agree = number == null || grade.value == null || kotlin.math.abs(number - grade.value) <= 0.5
            val excluded = value(Role.COUNTS)?.let(::flag) == false || r.fields.values.any { NO_AVERAGE.containsMatchIn(it.lowercase()) }
            val gradeValue = number ?: grade.value
            val conf = when { !agree -> 0.3; !grade.sure && number == null -> 0.4; subject == null -> 0.5; else -> rule.confidence }
            return Item(Kind.GRADE, subject, date, text, grade.raw, gradeValue, gradeValue != null && !excluded, conf)
        }
        val content = body(text)
        val type = value(Role.TYPE)
        val byType = type?.let { rule.typeCodes[it] ?: Kinds.ofLabel(it) }
        val byTopic = when (topic) { Topic.TESTS -> Kind.TEST; Topic.HOMEWORK -> Kind.HOMEWORK; else -> null }
        val byText = Kinds.ofText(content)
        val kind = byType ?: byTopic ?: byText ?: Kind.EVENT
        val doubtful = (byType == null && byTopic == null && byText == null) || (kind != Kind.TEST && byText == Kind.TEST)
        return Item(kind, subject, date, content, confidence = if (doubtful) minOf(0.6, rule.confidence) else rule.confidence)
    }

    /** Il testo dell'impegno senza la data e la materia messe davanti. */
    private fun body(text: String): String {
        var t = text
        dates.find(t)?.let { f -> if (f.range.first <= 25) t = t.removeRange(f.range).replace(Regex("^\\s*(?:per|entro)(?:\\s+il)?\\s*(?=[:\\-–])"), "") }
        t = t.trimStart(*SEPARATORS)
        Subjects.inside(t)?.let { f -> if (f.range.first == 0) t = t.removeRange(f.range).trimStart(*SEPARATORS) }
        return t.trim().ifEmpty { text }
    }

    private fun flag(s: String): Boolean? = when (s.lowercase()) {
        "sì", "si", "true", "1", "s", "x" -> true
        "no", "false", "0", "n" -> false
        else -> null
    }

    /** Lo stesso voto può apparire in due pagine; due voti uguali nella stessa pagina invece sono due voti. */
    private fun dedupe(batches: List<List<Item>>): List<Item> {
        val best = LinkedHashMap<List<Any?>, List<Item>>()
        for (b in batches) for ((k, v) in b.groupBy { listOf(it.kind, it.subject?.lowercase(), it.date, it.gradeRaw ?: it.text.lowercase()) }) {
            if (v.size > (best[k]?.size ?: 0)) best[k] = v
        }
        return best.values.flatten().sortedBy { it.date }
    }

    private companion object {
        const val IN_DATE = "~date"
        const val IN_SUBJECT = "~subject"
        const val IN_GRADE = "~grade"
        val SEPARATORS = charArrayOf(' ', '-', '–', ':', '|', '·', ',')
        val NOT_GRADE = Regex("""(?:^|[^a-z])(?:or[ae]|hour|id|peso|weight|tipo|type|media|average|period\w*|class\w*|quadrimestre|num\w*|pos\w*)(?:$|[^a-z])""")
        val GRADE = Regex("vot[oi]|grade|valut|(?:^|[^a-z])(?:val|value|label|mark)(?:$|[^a-z])|giudizi")
        val DUE = Regex("scaden|consegn|due|data|date|giorno|(?:^|[^a-z])(?:dt|day|per)(?:$|[^a-z])")
        val CREATED = Regex("inserit|pubblic|creat|modific|insert|update|assegnat")
        val SUBJECT = Regex("materia|subject|disciplin|insegnament|(?:^|[^a-z])mat(?:$|[^a-z])")
        val TEXT = Regex("testo|descr|note|comment|text|content|dettagl")
        val NOT_TEXT = Regex("docente|prof|teacher|author|autore|tipo|type|materia|subject|url|(?:^|[^a-z])mat(?:$|[^a-z])")
        val NO_AVERAGE = Regex("non fa media|non conta|esclus[oa] dalla media")
    }
}
