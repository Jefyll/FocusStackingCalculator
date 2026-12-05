package focusstack.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DistanceCalculatorTest {
    private val r7 = Presets.canonEosR7
    private val rf100 = Presets.canonRf100Macro
    private val rf24 = LensProfile("24 mm", 24.0, 1.8, 22.0, 0.5)

    private fun input(near: Double, far: Double, n: Double = 8.0, o: Double = 0.3, lens: LensProfile = rf24) =
        DistanceInput(r7, lens, n, near, far, o)

    private fun assertCoverage(r: DistanceResult) {
        val s = r.shots
        assertTrue(s.first().sharpNearMm <= r.input.nearMm * (1 + 1e-9), "avant non couvert")
        assertTrue(s.last().sharpFarMm >= r.input.farMm * (1 - 1e-9), "fond non couvert")
        for (k in 1 until s.size) {
            assertTrue(s[k].focusDistanceMm > s[k - 1].focusDistanceMm, "ordre proche -> lointain")
            assertTrue(s[k].sharpNearMm <= s[k - 1].sharpFarMm * (1 + 1e-9), "trou entre ${k} et ${k + 1}")
        }
        if (r.numberOfShots > 1) assertTrue(r.effectiveOverlap >= r.input.overlap - 1e-9)
    }

    @Test fun landscapeToInfinityIsCovered() {
        val r = DistanceCalculator.compute(input(500.0, Double.POSITIVE_INFINITY))
        assertEquals(StackStatus.OK, r.status)
        assertTrue(r.numberOfShots > 1)
        assertTrue(r.shots.last().sharpFarMm.isInfinite())
        assertCoverage(r)
    }

    @Test fun productSceneIsCovered() {
        val r = DistanceCalculator.compute(input(600.0, 900.0, n = 5.6, lens = rf100))
        assertEquals(StackStatus.OK, r.status)
        assertCoverage(r)
    }

    @Test fun manyCombinationsKeepCoverage() {
        var checked = 0
        for (lens in listOf(rf24, rf100)) for (n in listOf(2.8, 5.6, 8.0, 11.0, 16.0)) for (o in listOf(0.0, 0.3, 0.6))
            for (near in listOf(450.0, 800.0, 2000.0, 10000.0)) for (far in listOf(1.5, 3.0, 20.0, Double.POSITIVE_INFINITY)) {
                if (near < 4 * lens.focalLengthMm) continue
                val r = DistanceCalculator.compute(input(near, near * far, n, o, lens))
                if (r.status != StackStatus.OK) continue
                assertCoverage(r); checked++
            }
        assertTrue(checked > 200)
    }

    @Test fun lastLandscapeShotIsNearHyperfocal() {
        val r = DistanceCalculator.compute(input(500.0, Double.POSITIVE_INFINITY, n = 11.0))
        val last = r.shots.last().focusDistanceMm
        assertTrue(abs(last / r.hyperfocalMm - 1.0) < 0.05, "dernière mise au point $last vs H ${r.hyperfocalMm}")
    }

    @Test fun matchesMacroCalculatorForSameMagnification() {
        // Même scène décrite des deux façons : profondeurs de champ identiques à ~1 % près.
        val u = 300.0 // m = 100/200 = 0,5
        val d = Optics.sensorDistanceFromObjectDistance(u, 100.0)
        val macro = StackCalculator.compute(StackInput(r7, rf100, 5.6, 0.5, 1.0, 0.3))
        val dist = DistanceCalculator.compute(input(d, d + 0.05, n = 5.6, lens = rf100))
        val s = dist.shots.first()
        assertEquals(1, dist.numberOfShots)
        // Les distances du résultat sont mesurées depuis le capteur : on revient aux distances objet.
        val dofObject = Optics.objectDistanceFromSensorDistance(s.sharpFarMm, 100.0) -
            Optics.objectDistanceFromSensorDistance(s.sharpNearMm, 100.0)
        assertTrue(abs(dofObject / macro.usableDofMm - 1.0) < 0.01, "distance $dofObject vs macro ${macro.usableDofMm}")
    }

    @Test fun tooCloseIsRejected() {
        assertFailsWith<IllegalArgumentException> { input(300.0, 1000.0, lens = rf100) }
        assertFailsWith<IllegalArgumentException> { input(1000.0, 900.0) }
    }
}
