package registropro.scanner

/** Conti sui voti. Medie semplici: i pesi dei singoli registri non sono noti. */
object Stats {
    private fun values(items: List<Item>) = items.filter { it.kind == Kind.GRADE && it.countsForAverage && !it.needsCheck }.mapNotNull { it.gradeValue }

    fun average(items: List<Item>): Double? = values(items).takeIf { it.isNotEmpty() }?.average()

    /** Media delle medie di ogni materia, come in pagella. */
    fun overall(items: List<Item>): Double? =
        items.filter { it.kind == Kind.GRADE }.groupBy { it.subject?.lowercase() }.values.mapNotNull(::average).takeIf { it.isNotEmpty() }?.average()

    /** Il voto che serve al prossimo colpo per avere almeno [target]; sopra 10 non basta un voto solo. */
    fun needed(items: List<Item>, target: Double): Double = values(items).let { target * (it.size + 1) - it.sum() }
}
