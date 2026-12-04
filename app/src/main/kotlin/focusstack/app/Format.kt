package focusstack.app

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/** Formatage français indépendant de la locale : virgule décimale, pas de séparateur de milliers. */
fun fmt(value: Double, decimals: Int = 2): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    val factor = 10.0.pow(decimals)
    val scaled = round(abs(value) * factor).toLong()
    val unit = factor.toLong()
    val intPart = scaled / unit
    val negative = value < 0 && scaled != 0L
    val sign = if (negative) "-" else ""
    if (decimals == 0) return "$sign$intPart"
    val frac = (scaled % unit).toString().padStart(decimals, '0')
    return "$sign$intPart,$frac"
}

/** Pas « rond » (1, 2, 5 × 10^k) proche de [raw], pour les graduations d'axe. */
fun niceStep(raw: Double): Double {
    if (raw <= 0 || !raw.isFinite()) return 1.0
    val pow = 10.0.pow(floor(log10(raw)))
    val f = raw / pow
    val nice = when {
        f <= 1.0 -> 1.0
        f <= 2.0 -> 2.0
        f <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * pow
}

fun tickDecimals(step: Double): Int =
    if (step >= 1.0) 0 else minOf(4, kotlin.math.ceil(-log10(step) - 1e-9).toInt())

fun formatSeconds(seconds: Double): String {
    val total = round(seconds).toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return when {
        h > 0 -> "$h h ${m.toString().padStart(2, '0')} min"
        m > 0 -> "$m min ${s.toString().padStart(2, '0')} s"
        else -> "$s s"
    }
}

/** Nombre pour champ de saisie : virgule décimale, zéros inutiles supprimés (22,3 ; 0,019 ; 32). */
fun plain(value: Double, maxDecimals: Int = 4): String {
    val s = fmt(value, maxDecimals)
    return if (s.contains(',')) s.trimEnd('0').trimEnd(',') else s
}
