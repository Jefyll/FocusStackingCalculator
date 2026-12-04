package focusstack.app

import focusstack.data.DefaultLibrary
import focusstack.data.LensDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApertureOptionsTest {
    private val rf100 = DefaultLibrary.create().lenses.first { it.id == DefaultLibrary.RF100_ID }

    @Test fun onlyRealApertureValuesOfTheLensAreOffered() {
        val c = apertureChoices(rf100)
        assertEquals(2.8, c.first())
        assertEquals(32.0, c.last())
        assertTrue(5.6 in c && 11.0 in c)
        assertTrue(2.5 !in c && 3.0 !in c && 1.4 !in c && 40.0 !in c)
    }

    @Test fun fastLensExposesItsWideApertures() {
        val lens = DefaultLibrary.create().lenses.first { it.id == "preset-canon-rf50-f12" }
        val c = apertureChoices(lens)
        assertEquals(1.2, c.first())
        assertEquals(16.0, c.last())
    }

    @Test fun snapsToNearestAvailableAperture() {
        val c = apertureChoices(rf100)
        assertEquals("5,6", snapAperture("5,5", c))
        assertEquals("32", snapAperture("40", c))
        assertEquals("2,8", snapAperture("1,2", c))
        assertEquals("5,6", snapAperture("abc", c))
        assertEquals("8", snapAperture("8", c))
    }

    @Test fun everyChoiceIsStableThroughSnapping() {
        val c = apertureChoices(rf100)
        c.forEach { assertEquals(plain(it, 1), snapAperture(plain(it, 1), c)) }
    }

    @Test fun noLensMeansFullStandardScale() {
        assertTrue(apertureChoices(null as LensDto?).size > 20)
    }
}
