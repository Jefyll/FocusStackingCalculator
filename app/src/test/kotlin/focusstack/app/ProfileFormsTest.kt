package focusstack.app

import focusstack.data.DefaultLibrary
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProfileFormsTest {
    private val validSensor = SensorForm(
        name = " Mon boîtier ", widthMm = "22,3", heightMm = "14,8",
        widthPx = "6960", heightPx = "4640", coc = "0,019",
    )

    @Test fun sensorFormBuildsDto() {
        val dto = validSensor.toDto()
        assertEquals("Mon boîtier", dto.name)
        assertEquals(22.3, dto.widthMm)
        assertEquals(6960, dto.widthPx)
        assertEquals(0.019, dto.circleOfConfusionMm)
        assertTrue(dto.id.startsWith("u-"))
    }

    @Test fun sensorFormErrorsAreReadable() {
        val e1 = assertFailsWith<IllegalArgumentException> { validSensor.copy(widthPx = "abc").toDto() }
        assertTrue(e1.message!!.contains("entier"))
        val e2 = assertFailsWith<IllegalArgumentException> { validSensor.copy(name = " ").toDto() }
        assertTrue(e2.message!!.contains("nom"))
        val e3 = assertFailsWith<IllegalArgumentException> { validSensor.copy(coc = "").toDto() }
        assertTrue(e3.message!!.contains("Cercle"))
    }

    @Test fun suggestedCocIsDiagonalOver1400() {
        val c = validSensor.suggestedCoc()!!
        assertTrue(abs(c - 0.0191) < 1e-4, "obtenu $c")
        assertEquals(null, SensorForm().suggestedCoc())
    }

    @Test fun presetsRoundTripThroughForms() {
        val lib = DefaultLibrary.create()
        val s = lib.sensors.first()
        assertEquals(s, SensorForm.from(s).toDto())
        val l = lib.lenses.first()
        assertEquals(l, LensForm.from(l).toDto())
    }

    @Test fun lensFormOptionalMagnification() {
        val base = LensForm(name = "Objectif", focalMm = "60", maxAperture = "2,8")
        assertEquals(null, base.toDto().maxMagnification)
        assertEquals(1.0, base.copy(maxMagnification = "1").toDto().maxMagnification)
        assertEquals(32.0, base.toDto().minAperture)
    }

    @Test fun plainNumbers() {
        assertEquals("22,3", plain(22.3))
        assertEquals("0,019", plain(0.019))
        assertEquals("32", plain(32.0))
        assertEquals("1", plain(1.0))
    }

    @Test fun newProfilesCanBeSelectedInCalculator() {
        var ws = focusstack.data.Workspace()
        ws = ws.upsertSensor(validSensor.toDto())
        ws = ws.upsertLens(LensForm(name = "60 mm macro", focalMm = "60", maxAperture = "2,8", maxMagnification = "1").toDto())
        val s = ws.library.sensors.last()
        val l = ws.library.lenses.last()
        val c = FormParser.compute(FormFields(sensorId = s.id, lensId = l.id), ws.library)
        assertTrue(c is Computation.Success)
    }
}
