package focusstack.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlannerTest {
    private val base = StackInput(Presets.canonEosR7, Presets.canonRf100Macro, 5.6, 1.0, 5.0, 0.3)

    @Test fun compareKeepsOrderAndLabels() {
        val out = Planner.compare(
            base,
            listOf(Variant("A", 4.0, 0.2), Variant("B", 5.6, 0.3), Variant("C", 8.0, 0.3), Variant("D", 11.0, 0.4)),
        )
        assertEquals(listOf("A", "B", "C", "D"), out.map { it.label })
        assertEquals(4.0, out[0].result.input.aperture)
        assertEquals(0.4, out[3].result.input.overlap)
    }

    @Test fun reverseSearchRespectsMaxShots() {
        val found = Planner.findConfigurations(base, maxShots = 30)
        assertTrue(found.isNotEmpty())
        assertTrue(found.all { it.result.numberOfShots <= 30 && it.result.status == StackStatus.OK })
    }

    @Test fun reverseSearchSortedByRetainedResolution() {
        val found = Planner.findConfigurations(base, maxShots = 60)
        val values = found.map { it.result.retainedResolutionPct }
        assertEquals(values.sortedDescending(), values)
    }

    @Test fun reverseSearchReturnsEmptyWhenImpossible() {
        assertTrue(Planner.findConfigurations(base.copy(subjectDepthMm = 500.0), maxShots = 2).isEmpty())
    }

    @Test fun standardAperturesFollowLensRange() {
        val list = standardAperturesFor(Presets.canonRf100Macro)
        assertEquals(2.8, list.first())
        assertEquals(32.0, list.last())
    }

    @Test fun aperturesIncludeLensOwnLimitsAndOnlyThose() {
        val fast = LensProfile("50 f/1.2", 50.0, 1.2, 16.0)
        val list = standardAperturesFor(fast)
        assertEquals(1.2, list.first())
        assertEquals(16.0, list.last())
        assertTrue(list.none { it < 1.2 || it > 16.0 })
        val odd = standardAperturesFor(LensProfile("odd", 50.0, 2.95, 22.0))
        assertEquals(2.95, odd.first())
        assertEquals(odd.sorted(), odd)
        assertEquals(odd.distinct(), odd)
    }
}
