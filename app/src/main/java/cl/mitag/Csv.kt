package cl.mitag

import java.time.Instant
import java.time.ZoneId

fun dayKey(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate().toString()

fun buildCsv(passes: List<Pass>, gantry: (Long) -> Gantry?, price: (Pass) -> Double?): String {
    fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    val rows = ArrayList<String>()
    rows.add("fecha,hora,portico,via,concesionaria,tarifa")
    for (p in passes) {
        val g = gantry(p.id)
        val time = Instant.ofEpochMilli(p.t).atZone(ZoneId.systemDefault()).toLocalTime().withNano(0).toString()
            .let { if (it.length == 5) "$it:00" else it }
        val pr = price(p)
        rows.add(
            listOf(
                dayKey(p.t), time,
                q(g?.name?.ifEmpty { null } ?: p.id.toString()), q(g?.road ?: ""), q(g?.op ?: ""),
                pr?.let { Math.round(it).toString() } ?: "",
            ).joinToString(",")
        )
    }
    return "﻿" + rows.joinToString("\n")
}

/** Separa una línea CSV respetando comillas. */
fun splitCsvLine(line: String, sep: Char = ','): List<String> {
    val out = ArrayList<String>()
    val sb = StringBuilder()
    var q = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            q && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
            c == '"' -> q = !q
            !q && c == sep -> { out.add(sb.toString()); sb.setLength(0) }
            else -> sb.append(c)
        }
        i++
    }
    out.add(sb.toString())
    return out
}

/**
 * Lee el CSV de "Exportar registros" (fecha,hora,portico,via,concesionaria,tarifa) para recuperar
 * las pasadas al reinstalar. El pórtico se busca por id, o por nombre y vía.
 * La tarifa exportada se conserva como el monto de la pasada.
 */
fun parseRecordsCsv(text: String, gantries: List<Gantry>): List<Pass> {
    val lines = text.removePrefix("﻿").split(Regex("\r?\n")).filter { it.isNotBlank() }
    if (lines.isEmpty()) return emptyList()
    val head = splitCsvLine(lines[0]).map { it.trim().lowercase() }
    val iF = head.indexOf("fecha"); val iH = head.indexOf("hora"); val iP = head.indexOf("portico")
    val iV = head.indexOf("via"); val iT = head.indexOf("tarifa")
    if (iF < 0 || iH < 0 || iP < 0) throw IllegalArgumentException("No es un CSV de registros de TAG TRACKER")
    val byId = gantries.associateBy { it.id }
    val out = ArrayList<Pass>()
    for (ln in lines.drop(1)) {
        val c = splitCsvLine(ln)
        val t = try {
            java.time.LocalDateTime.parse(c[iF].trim() + "T" + c[iH].trim())
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) { continue }
        val name = c.getOrNull(iP)?.trim().orEmpty()
        val via = if (iV >= 0) c.getOrNull(iV)?.trim().orEmpty() else ""
        val id = name.toLongOrNull()?.takeIf { byId.containsKey(it) }
            ?: gantries.firstOrNull { it.name == name && it.road == via }?.id
            ?: gantries.filter { it.name == name }.singleOrNull()?.id
            ?: continue
        val price = if (iT >= 0) c.getOrNull(iT)?.trim()?.toDoubleOrNull() else null
        out.add(Pass(t, id, price))
    }
    return out.sortedBy { it.t }
}
