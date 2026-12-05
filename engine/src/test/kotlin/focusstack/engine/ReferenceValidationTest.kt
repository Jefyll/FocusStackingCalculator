package focusstack.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Validation contre un modèle de référence INDÉPENDANT : la formule exacte de lentille mince
 * (distance hyperfocale H = f²/(N·c) + f ; Dnear = s(H-f)/(H+s-2f) ; Dfar = s(H-f)/(H-s)).
 * Le moteur utilise l'approximation macro 2·N·c·(1+m)/m² (cas P = 1).
 */
class ReferenceValidationTest {

    private fun exactDof(n: Double, m: Double, c: Double, f: Double): Double {
        val s = f * (1 + m) / m
        val h = f * f / (n * c) + f
        require(s < h)
        val near = s * (h - f) / (h + s - 2 * f)
        val far = s * (h - f) / (h - s)
        return far - near
    }

    private fun engineDof(n: Double, m: Double, c: Double) =
        Optics.conventionalDofMm(Optics.effectiveAperture(n, m, 1.0), c, m)

    @Test fun approximationMatchesExactThinLensWithinHalfPercent() {
        var count = 0
        for (n in listOf(2.8, 4.0, 5.6, 8.0, 11.0, 16.0, 22.0))
            for (m in listOf(0.1, 0.25, 0.5, 1.0, 1.4, 2.0))
                for (c in listOf(0.015, 0.019, 0.030)) {
                    val exact = exactDof(n, m, c, 100.0)
                    val rel = abs(engineDof(n, m, c) / exact - 1.0)
                    assertTrue(rel < 0.005, "N=$n m=$m c=$c : écart relatif $rel")
                    count++
                }
        assertTrue(count == 126)
    }

    @Test fun hardCodedReferenceValues() {
        // Valeurs calculées hors du moteur (modèle exact, f = 100 mm, c = 0,019 mm).
        assertTrue(abs(engineDof(8.0, 1.0, 0.019) - 0.608001) < 0.001)
        assertTrue(abs(engineDof(5.6, 0.5, 0.019) - 1.276806) < 0.01)
        assertTrue(abs(engineDof(2.8, 1.4, 0.019) - 0.130286) < 0.001)
        assertTrue(abs(engineDof(16.0, 0.25, 0.019) - 12.161798) < 0.05)
    }

    @Test fun airyReferenceValues() {
        // Rayon d'Airy 1,22·λ·N : à λ = 550 nm et N_eff = 11,2 -> 7,5152 µm, soit un diamètre de 15,0304 µm.
        val d = Optics.airyDiskDiameterMm(11.2, 0.00055)
        assertTrue(abs(d - 0.0150304) < 1e-9)
    }

    /** Le cercle de confusion n'intervient qu'avec le critère « tirage » (le critère pixel dépend du pas de pixel). */
    @Test fun reducingSensorCocIncreasesShotCount() {
        val lens = Presets.canonRf100Macro
        fun shots(c: Double) = StackCalculator.compute(
            StackInput(SensorProfile("x", 22.3, 14.8, 6960, 4640, c), lens, 4.0, 1.0, 10.0, 0.3, criterion = SharpnessCriterion.PRINT),
        ).numberOfShots
        assertTrue(shots(0.015) > shots(0.030))
    }
}
