package focusstack.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RiskTest {
    private fun compute(n: Double, m: Double, d: Double, o: Double, margin: Double) = StackCalculator.compute(
        StackInput(Presets.canonEosR7, Presets.canonRf100Macro, n, m, d, o, margin),
    )

    private val grid = buildList {
        for (n in listOf(4.0, 8.0, 11.0)) for (m in listOf(0.5, 1.0, 2.0)) for (o in listOf(0.1, 0.3, 0.5))
            for (d in listOf(0.3, 2.0, 5.0, 12.0)) for (mg in listOf(0.0, 0.2, 1.0)) {
                val r = compute(n, m, d, o, mg)
                if (r.status == StackStatus.OK) add(r)
            }
    }

    @Test fun exactPredictionLeavesNoGap() {
        assertTrue(grid.size > 100)
        grid.forEach { assertTrue(CoverageRisk.scenario(it, 0.0).gaps.isEmpty()) }
    }

    @Test fun toleranceIsExactlyTheBoundary() {
        var checked = 0
        for (r in grid) {
            val tol = CoverageRisk.toleratedDofErrorPct(r)
            if (tol < 0.5 || tol > 98.0) continue
            checked++
            assertTrue(CoverageRisk.scenario(r, tol - 1e-3).gaps.isEmpty(), "trou juste sous la tolérance ($tol %)")
            assertTrue(CoverageRisk.scenario(r, tol + 0.5).gaps.isNotEmpty(), "pas de trou au-delà de la tolérance ($tol %)")
        }
        assertTrue(checked > 50, "trop peu de cas : $checked")
    }

    @Test fun uncoveredLengthNeverDecreasesWithError() {
        for (r in grid.take(80)) {
            var previous = -1.0
            for (e in listOf(0.0, 5.0, 10.0, 20.0, 40.0, 70.0, 95.0)) {
                val u = CoverageRisk.scenario(r, e).uncoveredMm
                assertTrue(u >= previous - 1e-9)
                previous = u
            }
        }
    }

    @Test fun withoutMarginBothEndsLoseHalfTheShrinkage() {
        val r = compute(5.6, 1.0, 5.0, 0.5, 0.0)
        assertTrue(r.numberOfShots > 2)
        val s = CoverageRisk.scenario(r, 5.0)
        assertEquals(2, s.gaps.size)
        assertTrue(abs(s.uncoveredMm - r.usableDofMm * 0.05) < 1e-9)
    }

    @Test fun marginAbsorbsSmallErrors() {
        val r = compute(5.6, 1.0, 5.0, 0.5, 1.0)
        assertTrue(CoverageRisk.scenario(r, 10.0).gaps.isEmpty())
    }

    @Test fun riskLevelFollowsTolerance() {
        assertEquals(RiskLevel.LOW, CoverageRisk.level(compute(5.6, 1.0, 5.0, 0.5, 1.0)))
        val tight = grid.first { CoverageRisk.toleratedDofErrorPct(it) < 10.0 }
        assertEquals(RiskLevel.HIGH, CoverageRisk.level(tight))
    }

    @Test fun nonComputableResultIsHighRisk() {
        val r = compute(32.0, 2.0, 2.0, 0.3, 0.0)
        assertEquals(StackStatus.DIFFRACTION_LIMITED, r.status)
        assertEquals(RiskLevel.HIGH, CoverageRisk.level(r))
        assertEquals(0.0, CoverageRisk.toleratedDofErrorPct(r))
    }

    @Test fun invalidErrorRejected() {
        val r = compute(5.6, 1.0, 5.0, 0.3, 0.0)
        assertFailsWith<IllegalArgumentException> { CoverageRisk.scenario(r, -1.0) }
        assertFailsWith<IllegalArgumentException> { CoverageRisk.scenario(r, 100.0) }
    }

    @Test fun singleShotToleranceIsSubjectOverDof() {
        val r = compute(8.0, 0.2, 0.5, 0.3, 0.0)
        assertEquals(1, r.numberOfShots)
        val tol = CoverageRisk.toleratedDofErrorPct(r)
        assertTrue(abs(tol - 100.0 * (1.0 - 0.5 / r.usableDofMm)) < 1e-4, "obtenu $tol")
    }

    @Test fun veryOpenEffectiveApertureIsFlagged() {
        val r = compute(2.8, 0.2, 5.0, 0.3, 0.0)
        assertTrue(r.warnings.any { it.contains("paraxiales") })
    }

    @Test fun toleranceIsAtLeastTheClosedFormBound() {
        for (r in grid) {
            val closed = if (r.numberOfShots == 1) 1.0 - r.input.subjectDepthMm / r.usableDofMm
            else minOf(r.effectiveOverlap, 2.0 * r.input.safetyMarginMm / r.usableDofMm)
            assertTrue(CoverageRisk.toleratedDofErrorPct(r) >= 100.0 * closed.coerceIn(0.0, 1.0) - 1e-4)
        }
    }

    @Test fun shallowSubjectInsideWideMarginsToleratesMore() {
        val r = compute(4.0, 0.5, 0.3, 0.1, 1.0)
        assertTrue(r.numberOfShots > 1)
        val closed = 100.0 * minOf(r.effectiveOverlap, 2.0 * 1.0 / r.usableDofMm)
        val exact = CoverageRisk.toleratedDofErrorPct(r)
        assertTrue(exact > closed + 1.0, "exact=$exact closed=$closed")
        assertTrue(CoverageRisk.scenario(r, exact - 0.01).gaps.isEmpty())
        assertTrue(CoverageRisk.scenario(r, exact + 0.5).gaps.isNotEmpty())
    }
}
