package focusstack.engine

import kotlin.math.abs
import kotlin.math.sqrt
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

    @Test fun usableDofIsSmallerThanConventionalWhenDiffractionPresent() {
        val nEff = 8.0
        val airy = Optics.airyDiskDiameterMm(nEff, 0.00055)
        val usable = Optics.usableDofMm(nEff, 0.019, airy, 1.0)
        assertTrue(usable < Optics.conventionalDofMm(nEff, 0.019, 1.0))
        close(2 * nEff * sqrt(0.019 * 0.019 - airy * airy), usable, 1e-12)
    }

    @Test fun usableDofIsZeroWhenDiffractionExceedsBudget() =
        close(0.0, Optics.usableDofMm(40.0, 0.019, 0.05, 2.0))

    @Test fun usableDofApproachesConventionalWithoutDiffraction() =
        close(Optics.conventionalDofMm(8.0, 0.019, 1.0), Optics.usableDofMm(8.0, 0.019, 0.0, 1.0))

    @Test fun invalidInputsAreRejected() {
        assertFailsWith<IllegalArgumentException> { Optics.conventionalDofMm(8.0, 0.019, 0.0) }
        assertFailsWith<IllegalArgumentException> { Optics.effectiveAperture(-1.0, 1.0) }
    }

    @Test fun presetR7PixelPitchIsAbout3point2Microns() {
        close(3.2, Presets.canonEosR7.pixelPitchMm * 1000.0, 0.01)
        close(32.3, Presets.canonEosR7.megapixels, 0.1)
    }
}
