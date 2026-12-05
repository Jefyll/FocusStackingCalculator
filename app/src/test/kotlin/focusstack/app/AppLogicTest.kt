package focusstack.app

import focusstack.data.DefaultLibrary
import focusstack.engine.StackStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppLogicTest {
    private val library = DefaultLibrary.create()
    private val base = FormFields(sensorId = DefaultLibrary.R7_ID, lensId = DefaultLibrary.RF100_ID)

    @Test fun formatsWithFrenchDecimalComma() {
        assertEquals("1,50", fmt(1.5, 2))
        assertEquals("0,000", fmt(0.0001234, 3))
        assertEquals("0,00", fmt(-0.004, 2))
        assertEquals("-2,0", fmt(-2.0, 1))
        assertEquals("12346", fmt(12345.678, 0))
        assertEquals("12345,7", fmt(12345.678, 1))
        assertEquals("—", fmt(Double.NaN))
    }

    @Test fun niceSteps() {
        assertEquals(1.0, niceStep(0.8))
        assertEquals(2.0, niceStep(1.7))
        assertEquals(5.0, niceStep(3.2))
        assertEquals(10.0, niceStep(7.0))
        assertEquals(0, tickDecimals(1.0))
        assertEquals(1, tickDecimals(0.5))
        assertEquals(2, tickDecimals(0.05))
    }

    @Test fun formatsDurations() {
        assertEquals("45 s", formatSeconds(45.0))
        assertEquals("2 min 05 s", formatSeconds(125.0))
        assertEquals("1 h 01 min", formatSeconds(3660.0))
    }

    @Test fun parsesCommaAndDotDecimals() {
        assertEquals(5.6, FormParser.parseNumber("5,6"))
        assertEquals(5.6, FormParser.parseNumber(" 5.6 "))
        assertEquals(null, FormParser.parseNumber("abc"))
        assertEquals(null, FormParser.parseNumber(""))
    }

    @Test fun validFormProducesResult() {
        val c = FormParser.compute(base, library)
        assertTrue(c is Computation.Success)
        assertEquals(StackStatus.OK, c.result.status)
        assertEquals(0.3, c.result.input.overlap, 1e-12)
    }

    @Test fun invalidFieldsGiveReadableMessages() {
        val c1 = FormParser.compute(base.copy(aperture = "x"), library)
        assertTrue(c1 is Computation.Invalid && c1.message.contains("Ouverture"))
        val c2 = FormParser.compute(base.copy(overlapPct = "100"), library)
        assertTrue(c2 is Computation.Invalid)
        val c3 = FormParser.compute(base.copy(sensorId = "nope"), library)
        assertTrue(c3 is Computation.Invalid)
        val c4 = FormParser.compute(base.copy(magnification = "0"), library)
        assertTrue(c4 is Computation.Invalid)
    }

    @Test fun advancedFieldsOnlyCountInAdvancedMode() {
        val simple = FormParser.compute(base.copy(wavelengthNm = "zzz"), library)
        assertTrue(simple is Computation.Success)
        val adv = FormParser.compute(base.copy(advanced = true, wavelengthNm = "zzz"), library)
        assertTrue(adv is Computation.Invalid)
        val timed = FormParser.compute(base.copy(advanced = true, secondsPerShot = "2,5"), library)
        assertTrue(timed is Computation.Success && timed.result.estimatedSeconds != null)
    }

    @Test fun explanationMentionsShotCount() {
        val c = FormParser.compute(base, library) as Computation.Success
        assertTrue(explain(c.result).contains("${c.result.numberOfShots} prises"))
        // f/32 à 2× : la diffraction domine, mais le calcul aboutit (plus de « aucune prise »).
        val closed = FormParser.compute(base.copy(aperture = "32", magnification = "2"), library) as Computation.Success
        assertEquals(StackStatus.OK, closed.result.status)
        assertTrue(explain(closed.result).contains("diffraction"))
    }

    @Test fun macroProcedureGivesConcreteRailMoves() {
        val c = FormParser.compute(base.copy(railStepMm = "0,01"), library) as Computation.Success
        val steps = procedureMacro(c.result)
        assertTrue(steps.any { it.contains("Point de départ") })
        assertTrue(steps.any { it.contains("${c.result.numberOfShots} prises") && it.contains("pas du rail") })
    }

    @Test fun fieldWidthReplacesMagnification() {
        // Champ de 44,6 mm sur un capteur de 22,3 mm -> 0,5×.
        val c = FormParser.compute(base.copy(fieldWidthMm = "44,6", magnification = "9"), library) as Computation.Success
        assertEquals(0.5, c.result.input.magnification, 1e-9)
    }

    @Test fun distanceModeForProductAndLandscape() {
        val product = FormParser.compute(base.copy(mode = ShootingMode.DISTANCE, nearM = "0,6", farM = "0,9"), library)
        assertTrue(product is Computation.DistanceSuccess && product.result.numberOfShots >= 1)
        val landscape = FormParser.compute(base.copy(mode = ShootingMode.DISTANCE, nearM = "3", toInfinity = true, aperture = "8"), library)
        assertTrue(landscape is Computation.DistanceSuccess)
        assertTrue(landscape.result.shots.last().sharpFarMm.isInfinite())
        assertTrue(procedureDistance(landscape.result).any { it.contains("⦵") })
        val tooClose = FormParser.compute(base.copy(mode = ShootingMode.DISTANCE, nearM = "0,2"), library)
        assertTrue(tooClose is Computation.Invalid)
    }

    @Test fun distancesAreReadable() {
        assertEquals("0,612 m", fmtDistance(612.0))
        assertEquals("3,50 m", fmtDistance(3500.0))
        assertEquals("∞", fmtDistance(Double.POSITIVE_INFINITY))
    }
}
