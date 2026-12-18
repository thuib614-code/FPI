package com.fpi.engine.util

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToLong

fun clamp(v: Double, lo: Double, hi: Double): Double = if (v < lo) lo else if (v > hi) hi else v

fun round1(v: Double): Double = (v * 10.0).roundToLong() / 10.0

/** Formatage français ; « 12,0 » devient « 12 ». */
fun fmt(v: Double, decimals: Int = 1): String {
    val s = String.format(Locale.FRANCE, "%.${decimals}f", v)
    // Zéros décimaux inutiles retirés : 9,80 → 9,8 ; 1,00 → 1.
    return if (decimals > 0) s.trimEnd('0').trimEnd(',') else s
}

fun signed(v: Double, decimals: Int = 1): String = (if (v > 0) "+" else "") + fmt(v, decimals)

/** Le FPI Match Rating est calculé sur 100 mais affiché sur 10 (57,3 → « 5,7 »). */
fun rating10(v: Double): String = String.format(Locale.FRANCE, "%.1f", v / 10.0)

/** Toutes les notes FPI sont calculées sur 100 et affichées sur 10 : 73 → « 7,3/10 ». */
fun n10(v: Double): String = rating10(v) + "/10"

/** Écart de note affiché sur 10 (+4,2 pts /100 → « +0,4 »). */
fun signed10(delta: Double): String = (if (delta > 0) "+" else "") + String.format(Locale.FRANCE, "%.1f", delta / 10.0)

/** Minuscules sans accents, pour les comparaisons textuelles robustes. */
fun normalizeText(s: String): String =
    Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").trim()

/** Date au format français jj/mm/aaaa. */
fun frDate(d: java.time.LocalDate): String = d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
