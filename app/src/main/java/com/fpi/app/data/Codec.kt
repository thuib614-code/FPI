package com.fpi.app.data

import com.fpi.engine.heatmap.HeatZone
import com.fpi.engine.model.Metric
import com.fpi.engine.model.StatKey
import java.util.Locale

/** Encodage texte simple, stable et lisible des structures stockées en base. */
object Codec {
    fun encodeStats(stats: Map<StatKey, Double>): String =
        stats.entries.sortedBy { it.key.ordinal }.joinToString(";") { "${it.key.name}=${it.value}" }

    fun decodeStats(s: String): Map<StatKey, Double> = s.split(';').filter { it.contains('=') }.mapNotNull {
        val (k, v) = it.split('=', limit = 2)
        val key = StatKey.fromName(k) ?: return@mapNotNull null
        v.toDoubleOrNull()?.let { d -> key to d }
    }.toMap()

    fun encodeTargets(t: Map<Metric, Double>): String = t.entries.joinToString(";") { "${it.key.name}=${it.value}" }

    fun decodeTargets(s: String): Map<Metric, Double> = s.split(';').filter { it.contains('=') }.mapNotNull {
        val (k, v) = it.split('=', limit = 2)
        val m = Metric.fromName(k) ?: return@mapNotNull null
        v.toDoubleOrNull()?.let { d -> m to d }
    }.toMap()

    fun encodeZones(z: List<HeatZone>): String =
        z.joinToString(";") { String.format(Locale.ROOT, "%.4f,%.4f,%d,%.4f", it.x, it.y, it.intensity, it.radius) }

    fun decodeZones(s: String): List<HeatZone> = s.split(';').filter { it.isNotBlank() }.mapNotNull {
        val p = it.split(',')
        if (p.size < 3) return@mapNotNull null
        val x = p[0].toDoubleOrNull() ?: return@mapNotNull null
        val y = p[1].toDoubleOrNull() ?: return@mapNotNull null
        val i = p[2].toIntOrNull() ?: return@mapNotNull null
        HeatZone(x.coerceIn(0.0, 1.0), y.coerceIn(0.0, 1.0), i.coerceIn(1, 3), p.getOrNull(3)?.toDoubleOrNull() ?: HeatZone.DEFAULT_RADIUS)
    }

    fun encodeSet(values: Collection<Enum<*>>): String = values.joinToString(",") { it.name }
    inline fun <reified E : Enum<E>> decodeSet(s: String): Set<E> =
        s.split(',').filter { it.isNotBlank() }.mapNotNull { n -> enumValues<E>().firstOrNull { it.name == n } }.toSet()

    inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
