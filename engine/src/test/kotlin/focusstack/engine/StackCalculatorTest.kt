package focusstack.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StackCalculatorTest {

    private val sensor = Presets.canonEosR7
    private val lens = Presets.canonRf100Macro

    private fun input(
        aperture: Double = 5.6, m: Double = 1.0, depth: Double = 5.0,
        overlap: Double = 0.3, margin: Double = 0.0, sensorP: SensorProfile = sensor,
    ) = StackInput(sensorP, lens, aperture, m, depth, overlap, margin)

    @Test fun resultMatchesHandFormula() {
        val i = input(aperture = 4.0, m = 1.0, depth = 5.0, overlap = 0.3)
        val r = StackCalculator.compute(i)
        val nEff = 8.0
        // Critère pixel (2 px) contre flou de diffraction 2·λ·N_eff : le plus grand l'emporte.
        val blur = maxOf(2 * sensor.pixelPitchMm, 2 * 0.00055 * nEff)
        val usable = 2 * nEff * blur
        assertEquals(StackStatus.OK, r.status)
        assertTrue(abs(usable - r.usableDofMm) < 1e-12)
        val expectedN = kotlin.math.ceil((5.0 - usable) / (usable * 0.7)).toInt() + 1
        assertEquals(expectedN, r.numberOfShots)
        assertEquals(expectedN, r.shots.size)
    }

    @Test fun singleShotWhenSubjectShallowerThanDof() {
        val r = StackCalculator.compute(input(aperture = 8.0, m = 0.2, depth = 0.5))
        assertEquals(1, r.numberOfShots)
        assertEquals(0.0, r.totalTravelMm)
        assertTrue(r.shots[0].sharpStartMm <= 0.0 && r.shots[0].sharpEndMm >= 0.5)
    }

    @Test fun closingApertureNeverCollapsesDepthOfField() {
        // Ancien modèle : f/8 à 1:1 sur R7 donnait « aucune prise ». La DOF doit croître avec N.
        val dofs = standardAperturesFor(lens).map { StackCalculator.compute(input(aperture = it, m = 1.0)).usableDofMm }
        for (k in 1 until dofs.size) assertTrue(dofs[k] > dofs[k - 1], "DOF non croissante")
        val f8 = StackCalculator.compute(input(aperture = 8.0, m = 1.0))
        assertEquals(StackStatus.OK, f8.status)
        assertTrue(f8.diffractionDominated)
        val f32 = StackCalculator.compute(input(aperture = 32.0, m = 2.0, depth = 2.0))
        assertEquals(StackStatus.OK, f32.status)
        assertTrue(f32.warnings.any { it.contains("diffraction") })
    }

    @Test fun printCriterionIsLooserThanPixelCriterion() {
        val pix = StackCalculator.compute(input(aperture = 2.8))
        val print = StackCalculator.compute(input(aperture = 2.8).copy(criterion = SharpnessCriterion.PRINT))
        assertTrue(print.numberOfShots < pix.numberOfShots)
    }

    @Test fun recommendedApertureAt1to1OnR7() {
        // λ·N_eff ≤ 2 px -> N_eff ≤ 11,65 -> N ≤ 5,8 à 1:1 -> f/5,6.
        assertEquals(5.6, StackCalculator.compute(input()).recommendedMaxAperture)
    }

    @Test fun railStepIsWholeMultipleAndKeepsCoverage() {
        for (q in listOf(0.001, 0.005, 0.01, 0.05)) for (d in listOf(0.5, 3.0, 12.0)) for (o in listOf(0.1, 0.3, 0.5)) {
            val r = StackCalculator.compute(input(depth = d, overlap = o).copy(railStepMm = q))
            if (r.status == StackStatus.RAIL_TOO_COARSE) continue
            assertEquals(StackStatus.OK, r.status)
            if (r.numberOfShots > 1) {
                val k = r.effectiveStepMm / q
                assertTrue(abs(k - Math.round(k)) < 1e-6, "pas non multiple du rail")
                assertEquals(Math.round(k).toInt(), r.railStepsPerMove)
            }
            assertCoverage(r)
        }
    }

    @Test fun railTooCoarseIsReported() {
        val r = StackCalculator.compute(input(aperture = 2.8, m = 2.0).copy(railStepMm = 1.0))
        assertEquals(StackStatus.RAIL_TOO_COARSE, r.status)
    }

    @Test fun hugeSequenceIsFlagged() {
        val r = StackCalculator.compute(input(aperture = 5.6, m = 1.4, depth = 1_000_000.0, overlap = 0.5))
        assertEquals(StackStatus.TOO_MANY_SHOTS, r.status)
    }

    @Test fun marginsExtendCoverage() {
        val without = StackCalculator.compute(input(depth = 5.0, margin = 0.0))
        val with = StackCalculator.compute(input(depth = 5.0, margin = 1.0))
        assertTrue(with.numberOfShots >= without.numberOfShots)
        assertTrue(with.shots.first().sharpStartMm <= -1.0 + 1e-9)
        assertTrue(with.shots.last().sharpEndMm >= 6.0 - 1e-9)
    }

    @Test fun extremeParametersKeepCoverageGuarantee() {
        val apertures = listOf(2.8, 4.0, 5.6, 8.0, 11.0, 16.0)
        val mags = listOf(0.1, 0.25, 0.5, 1.0, 1.4, 2.0, 3.0)
        val overlaps = listOf(0.0, 0.1, 0.3, 0.5, 0.9, 0.95)
        val depths = listOf(0.01, 0.3, 1.0, 5.0, 12.3, 30.0)
        val margins = listOf(0.0, 0.2, 2.0)
        val sensors = listOf(
            sensor,
            SensorProfile("Plein format", 36.0, 24.0, 6000, 4000, 0.030),
            SensorProfile("MFT", 17.3, 13.0, 5184, 3888, 0.015),
        )
        var checked = 0
        for (s in sensors) for (n in apertures) for (m in mags) for (o in overlaps)
            for (d in depths) for (mg in margins) {
                val r = StackCalculator.compute(input(n, m, d, o, mg, s))
                if (r.status != StackStatus.OK) continue
                checked++
                assertCoverage(r)
            }
        assertTrue(checked > 1000, "Trop peu de cas valides testés : $checked")
    }

    private fun assertCoverage(r: StackResult) {
        val eps = 1e-7 * maxOf(1.0, r.totalCoverageMm)
        val m = r.input.safetyMarginMm
        val d = r.input.subjectDepthMm
        val first = r.shots.first()
        val last = r.shots.last()
        assertTrue(first.sharpStartMm <= -m + eps, "début non couvert")
        assertTrue(last.sharpEndMm >= d + m - eps, "fin non couverte")
        for (k in 1 until r.shots.size) {
            val a = r.shots[k - 1]
            val b = r.shots[k]
            assertTrue(b.sharpStartMm <= a.sharpEndMm + eps, "trou entre ${a.index} et ${b.index}")
            assertTrue(b.focusPositionMm > a.focusPositionMm)
            assertTrue(b.coverageStartMm <= b.coverageEndMm + eps)
            assertTrue(abs((b.focusPositionMm - a.focusPositionMm) - r.effectiveStepMm) < eps)
        }
        // Le chevauchement effectif ne descend jamais sous le chevauchement demandé.
        if (r.numberOfShots > 1) assertTrue(r.effectiveOverlap >= r.input.overlap - 1e-7)
        // Le pas réel ne dépasse jamais le pas recommandé.
        assertTrue(r.effectiveStepMm <= r.requestedStepMm + eps)
    }

    @Test fun numberOfShotsIsMinimal() {
        val r = StackCalculator.compute(input(aperture = 5.6, m = 1.0, depth = 7.0, overlap = 0.3))
        if (r.numberOfShots > 2) {
            // Avec une prise de moins au pas recommandé, la couverture serait insuffisante.
            val reach = r.usableDofMm + (r.numberOfShots - 2) * r.requestedStepMm
            assertTrue(reach < r.totalCoverageMm + 1e-9)
        }
    }

    @Test fun shotTableIsConsistent() {
        val r = StackCalculator.compute(input(depth = 6.0, margin = 0.5))
        assertEquals(1, r.shots.first().index)
        assertEquals(null, r.shots.first().overlapWithPreviousMm)
        assertEquals(-0.5, r.shots.first().coverageStartMm, 1e-12)
        assertEquals(6.5, r.shots.last().coverageEndMm, 1e-9)
        for (k in 1 until r.shots.size) {
            assertEquals(r.shots[k - 1].coverageEndMm, r.shots[k].coverageStartMm, 1e-9)
            assertEquals(r.effectiveOverlap * 100.0, r.shots[k].overlapWithPreviousPct!!, 1e-6)
        }
        assertEquals(r.totalTravelMm, r.shots.last().cumulativeTravelMm, 1e-9)
    }

    @Test fun moreOverlapMeansMoreShots() {
        val a = StackCalculator.compute(input(overlap = 0.1)).numberOfShots
        val b = StackCalculator.compute(input(overlap = 0.5)).numberOfShots
        assertTrue(b > a)
    }

    @Test fun smallerApertureMeansFewerShotsButLessResolution() {
        val open = StackCalculator.compute(input(aperture = 2.8, m = 0.5, depth = 10.0))
        val closed = StackCalculator.compute(input(aperture = 8.0, m = 0.5, depth = 10.0))
        assertTrue(closed.numberOfShots < open.numberOfShots)
        assertTrue(closed.retainedResolutionPct < open.retainedResolutionPct)
    }

    @Test fun warningsForOutOfRangeSettings() {
        val r = StackCalculator.compute(input(aperture = 2.0, m = 2.0, depth = 1.0))
        assertTrue(r.warnings.any { it.contains("plage") })
        assertTrue(r.warnings.any { it.contains("maximum") })
    }

    @Test fun timeEstimateOnlyWhenProvided() {
        assertEquals(null, StackCalculator.compute(input()).estimatedSeconds)
        val r = StackCalculator.compute(input().copy(secondsPerShot = 2.0))
        assertEquals(2.0 * r.numberOfShots, r.estimatedSeconds!!, 1e-9)
    }

    @Test fun invalidInputsRejected() {
        assertFailsWith<IllegalArgumentException> { input(overlap = 1.0) }
        assertFailsWith<IllegalArgumentException> { input(m = 0.0) }
        assertFailsWith<IllegalArgumentException> { input(depth = 0.0) }
        assertFailsWith<IllegalArgumentException> { input(margin = -1.0) }
    }
}
