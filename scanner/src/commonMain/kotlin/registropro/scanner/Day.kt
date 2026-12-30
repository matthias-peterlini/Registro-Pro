package registropro.scanner

import kotlinx.serialization.Serializable

/** Una data del calendario, senza orario. */
@Serializable
data class Day(val year: Int, val month: Int, val day: Int) : Comparable<Day> {
    override fun compareTo(other: Day) = compareValuesBy(this, other, Day::year, Day::month, Day::day)
    override fun toString() =
        "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

    /** Giorni dal 1970-01-01 (algoritmo civil-from-days di Howard Hinnant). */
    fun toEpochDay(): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = y.floorDiv(400L)
        val yoe = y - era * 400
        val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
        return era * 146097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719468
    }

    fun plusDays(n: Int) = ofEpochDay(toEpochDay() + n)

    companion object {
        fun of(y: Int, m: Int, d: Int): Day? {
            if (y !in 2000..2099 || m !in 1..12 || d < 1) return null
            val leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
            val len = when (m) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
            return if (d <= len) Day(y, m, d) else null
        }

        fun ofEpochDay(epoch: Long): Day {
            val z = epoch + 719468
            val era = z.floorDiv(146097L)
            val doe = z - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
            return Day((yoe + era * 400 + (if (m <= 2) 1 else 0)).toInt(), m, (doy - (153 * mp + 2) / 5 + 1).toInt())
        }

        /** Il giorno in Italia per un istante UTC, ora legale compresa. */
        fun inItaly(epochSeconds: Long): Day {
            val year = ofEpochDay(epochSeconds.floorDiv(86400L)).year
            fun change(month: Int): Long { // ultima domenica del mese, 01:00 UTC
                val last = Day(year, month, 31).toEpochDay()
                return (last - (last + 4).mod(7L)) * 86400 + 3600
            }
            val summer = epochSeconds >= change(3) && epochSeconds < change(10)
            return ofEpochDay((epochSeconds + if (summer) 7200 else 3600).floorDiv(86400L))
        }
    }
}
