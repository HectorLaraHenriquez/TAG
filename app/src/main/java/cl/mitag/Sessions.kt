package cl.mitag

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val LOCALE_CL: Locale = Locale("es", "CL")

/**
 * Sesión de manejo: de "Iniciar" a "Detener". Pertenece al día en que partió ([day]),
 * aunque termine pasada la medianoche. Sus pasadas son las que caen entre [start] y [end].
 */
data class Session(
    val id: Long,
    val start: Long,
    var end: Long? = null,
    var meters: Double = 0.0,
    var kmPerL: Double = 0.0,
    var fuelPrice: Double = 0.0,
    var lastT: Long = start,
) {
    val day: String get() = dayKey(start)
    val km: Double get() = meters / 1000.0
    fun contains(t: Long, now: Long = System.currentTimeMillis()) = t >= start && t <= (end ?: now)

    /** Bencina estimada: km recorridos / rendimiento (km/l) x precio por litro. */
    fun fuelCost(): Double = if (kmPerL > 0 && fuelPrice > 0) km / kmPerL * fuelPrice else 0.0
}

/** Ingreso ingresado a mano. [session] null = ingreso del día, fuera de una sesión. */
data class Income(val id: Long, val t: Long, val day: String, val session: Long?, var amount: Double, var note: String)

/** Totales de una sesión (o del grupo "sin sesión" de un día, con [session] null). */
class Block(
    val session: Session?,
    val passes: List<Pass>,
    val incomes: List<Income>,
    val tag: Double,
    val fuel: Double,
    val income: Double,
) {
    val net: Double get() = income - tag - fuel
    val km: Double get() = session?.km ?: 0.0
}

class DaySummary(val day: String, val blocks: List<Block>) {
    val tag get() = blocks.sumOf { it.tag }
    val fuel get() = blocks.sumOf { it.fuel }
    val income get() = blocks.sumOf { it.income }
    val net get() = income - tag - fuel
    val km get() = blocks.sumOf { it.km }
    val passCount get() = blocks.sumOf { it.passes.size }
    val sessionCount get() = blocks.count { it.session != null }
}

/** Agrupa todo por día: sesiones (por día de inicio) y, aparte, pasadas e ingresos sin sesión. */
fun summarizeDays(
    sessions: List<Session>,
    passes: List<Pass>,
    incomes: List<Income>,
    price: (Pass) -> Double?,
    now: Long = System.currentTimeMillis(),
): Map<String, DaySummary> {
    val sorted = sessions.sortedBy { it.start }
    val bySession = HashMap<Long, MutableList<Pass>>()
    val loose = HashMap<String, MutableList<Pass>>()
    for (p in passes) {
        val s = sorted.lastOrNull { it.contains(p.t, now) }
        if (s != null) bySession.getOrPut(s.id) { ArrayList() }.add(p)
        else loose.getOrPut(dayKey(p.t)) { ArrayList() }.add(p)
    }
    val incBySession = incomes.filter { it.session != null && sorted.any { s -> s.id == it.session } }.groupBy { it.session!! }
    val incLoose = incomes.filter { it.session == null || sorted.none { s -> s.id == it.session } }.groupBy { it.day }
    val days = (sorted.map { it.day } + loose.keys + incLoose.keys).toSortedSet()
    val out = LinkedHashMap<String, DaySummary>()
    for (d in days) {
        val blocks = ArrayList<Block>()
        for (s in sorted.filter { it.day == d }) {
            val ps = bySession[s.id].orEmpty().sortedBy { it.t }
            val inc = incBySession[s.id].orEmpty().sortedBy { it.t }
            blocks.add(Block(s, ps, inc, ps.sumOf { price(it) ?: 0.0 }, s.fuelCost(), inc.sumOf { it.amount }))
        }
        val lp = loose[d].orEmpty().sortedBy { it.t }
        val li = incLoose[d].orEmpty().sortedBy { it.t }
        if (lp.isNotEmpty() || li.isNotEmpty()) blocks.add(Block(null, lp, li, lp.sumOf { price(it) ?: 0.0 }, 0.0, li.sumOf { it.amount }))
        out[d] = DaySummary(d, blocks)
    }
    return out
}

/**
 * Cuenta los metros recorridos a partir de posiciones GPS. Ignora el ruido estando detenido
 * (desplazamientos menores a la precisión) y los saltos imposibles (> 250 km/h).
 */
class Odometer {
    private var anchor: Fix? = null

    fun reset() { anchor = null }

    fun feed(f: Fix, accuracy: Float = 10f): Double {
        val a = anchor ?: run { anchor = f; return 0.0 }
        val dt = f.t - a.t
        if (dt <= 0) return 0.0
        val d = haversine(a, f)
        if (d < maxOf(10.0, accuracy.toDouble())) return 0.0
        anchor = f
        return if (d / (dt / 1000.0) > 70.0) 0.0 else d
    }
}

fun formatKm(km: Double): String = String.format(LOCALE_CL, "%.1f km", km)

/** "sábado 29 de noviembre de 2026" */
fun dayTitle(day: String): String = try {
    LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", LOCALE_CL))
        .replaceFirstChar { it.titlecase(LOCALE_CL) }
} catch (e: Exception) { day }

fun hhmm(t: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
    return "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
}
