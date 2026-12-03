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
        val limited = FormParser.compute(base.copy(aperture = "32", magnification = "2"), library) as Computation.Success
        assertEquals(StackStatus.DIFFRACTION_LIMITED, limited.result.status)
        assertTrue(explain(limited.result).contains("Ouvrez le diaphragme"))
    }
}
