package focusstack.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OpticsTest {
    private fun close(expected: Double, actual: Double, tol: Double = 1e-9) =
        assertTrue(abs(expected - actual) <= tol, "attendu $expected, obtenu $actual")

    @Test fun effectiveApertureAt1to1IsDoubleNominal() = close(16.0, Optics.effectiveAperture(8.0, 1.0))

    @Test fun effectiveApertureAtInfinityEqualsNominal() = close(5.6, Optics.effectiveAperture(5.6, 0.0))

    @Test fun effectiveApertureWithPupilRatio() = close(8.0 * 1.5, Optics.effectiveAperture(8.0, 1.0, 2.0))

    @Test fun conventionalDofAt1to1() {
        // N=8, m=1 -> N_eff=16 ; DOF = 2*16*0.019/1 = 0.608 mm
        close(0.608, Optics.conventionalDofMm(16.0, 0.019, 1.0))
    }

    @Test fun conventionalDofScalesWithInverseSquareOfMagnification() {
        val a = Optics.conventionalDofMm(10.0, 0.019, 1.0)
        val b = Optics.conventionalDofMm(10.0, 0.019, 2.0)
        close(a / 4.0, b)
    }

    @Test fun airyDiskDiameter() {
        // 2.44 * 0.00055 * 16 = 0.021472 mm
        close(0.021472, Optics.airyDiskDiameterMm(16.0, 0.00055), 1e-12)
    }

    @Test fun usableBlurIsCriterionOrDiffractionWhicheverIsLarger() {
        close(0.0064, Optics.usableBlurMm(0.0064, 0.0050), 1e-15)
        close(0.0176, Optics.usableBlurMm(0.0064, Optics.diffractionBlurMm(16.0, 0.00055)), 1e-12)
    }

    @Test fun diffractionDofMatchesRayleighDepthOfFocus() {
        // Limite diffraction : DOF objet = 4·λ·N_eff²/m² (profondeur de foyer ±2·λ·N_eff² ramenée côté sujet).
        val nEff = 16.0
        val dof = Optics.usableDofMm(nEff, Optics.diffractionBlurMm(nEff, 0.00055), 1.0)
        close(4 * 0.00055 * nEff * nEff, dof, 1e-12)
    }

    @Test fun magnificationFromField() = close(0.5, Optics.magnificationFromFieldWidth(22.3, 44.6))

    @Test fun sensorAndObjectDistancesRoundTrip() {
        for (d in listOf(400.0, 1000.0, 5000.0, 100000.0)) {
            val u = Optics.objectDistanceFromSensorDistance(d, 100.0)
            close(d, Optics.sensorDistanceFromObjectDistance(u, 100.0), 1e-6)
        }
        // À 4f (400 mm pour 100 mm) : u = v = 2f, grossissement 1:1.
        close(1.0, Optics.magnificationAtObjectDistance(Optics.objectDistanceFromSensorDistance(400.0, 100.0), 100.0), 1e-9)
    }

    @Test fun invalidInputsAreRejected() {
        assertFailsWith<IllegalArgumentException> { Optics.conventionalDofMm(8.0, 0.019, 0.0) }
        assertFailsWith<IllegalArgumentException> { Optics.effectiveAperture(-1.0, 1.0) }
    }

    @Test fun presetR7PixelPitchIsAbout3point2Microns() {
        close(3.2, Presets.canonEosR7.pixelPitchMm * 1000.0, 0.01)
        close(32.3, Presets.canonEosR7.megapixels, 0.1)
    }
}
