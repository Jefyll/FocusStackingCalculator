package focusstack.engine

import kotlin.math.max
import kotlin.math.min

/** Zone du sujet (en mm, axe du sujet : 0 = premier plan) qui ne serait couverte par aucune image. */
data class UncoveredZone(val startMm: Double, val endMm: Double) {
    val lengthMm: Double get() = endMm - startMm
}

/** Résultat d'une simulation : que se passe-t-il si la profondeur de champ réelle est inférieure à la prévision ? */
data class RiskScenario(
    val dofErrorPct: Double,
    val actualDofMm: Double,
    val gaps: List<UncoveredZone>,
    val subjectDepthMm: Double,
) {
    val uncoveredMm: Double get() = gaps.sumOf { it.lengthMm }
    val coveredPct: Double get() = if (subjectDepthMm > 0) 100.0 * (1.0 - uncoveredMm / subjectDepthMm) else 100.0
}

enum class RiskLevel { LOW, MODERATE, HIGH }

/**
 * Risque de zones non couvertes du SUJET [0 ; profondeur] (les marges de sécurité servent à absorber l'erreur).
 * Le modèle suppose que la profondeur de champ réelle est celle du calcul réduite d'un pourcentage d'erreur.
 */
object CoverageRisk {
    private const val EPS = 1e-9

    /** @param dofErrorPct de 0 (prévision exacte) à moins de 100. */
    fun scenario(r: StackResult, dofErrorPct: Double): RiskScenario {
        require(dofErrorPct >= 0.0 && dofErrorPct < 100.0) { "Erreur de profondeur de champ hors de [0 ; 100[" }
        val depth = r.input.subjectDepthMm
        if (r.shots.isEmpty()) return RiskScenario(dofErrorPct, 0.0, listOf(UncoveredZone(0.0, depth)), depth)

        val actual = r.usableDofMm * (1.0 - dofErrorPct / 100.0)
        val half = actual / 2.0
        val gaps = mutableListOf<UncoveredZone>()
        var cursor = 0.0
        for (s in r.shots) {
            val start = s.focusPositionMm - half
            val end = s.focusPositionMm + half
            if (start > cursor + EPS) gaps += UncoveredZone(cursor, min(start, depth))
            cursor = max(cursor, end)
            if (cursor >= depth) {
                cursor = depth
                break
            }
        }
        if (cursor < depth - EPS) gaps += UncoveredZone(cursor, depth)
        return RiskScenario(dofErrorPct, actual, gaps, depth)
    }

    /**
     * Plus grande erreur (en %) sur la profondeur de champ réelle pour laquelle le sujet reste entièrement couvert.
     * Plusieurs images : min(recouvrement effectif ; 2 × marge / profondeur de champ). Une seule image : 1 − sujet / profondeur de champ.
     */
    fun toleratedDofErrorPct(r: StackResult): Double {
        if (r.shots.isEmpty()) return 0.0
        val u = r.usableDofMm
        val frac = if (r.numberOfShots == 1) {
            1.0 - r.input.subjectDepthMm / u
        } else {
            min(r.effectiveOverlap, 2.0 * r.input.safetyMarginMm / u)
        }
        return 100.0 * frac.coerceIn(0.0, 1.0)
    }

    /** Niveau indicatif (seuils heuristiques) : élevé sous 10 % de tolérance, modéré sous 20 %. */
    fun level(r: StackResult): RiskLevel {
        if (r.shots.isEmpty()) return RiskLevel.HIGH
        val tol = toleratedDofErrorPct(r)
        return when {
            tol < 10.0 -> RiskLevel.HIGH
            tol < 20.0 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
    }
}
