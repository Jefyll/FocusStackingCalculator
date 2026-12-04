package focusstack.engine

import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BracketingTest {
    private val system = BracketingSystem("canon-fb", "Canon", "Canon Focus Bracketing", 1, 10)
    private val result = StackCalculator.compute(
        StackInput(Presets.canonEosR7, Presets.canonRf100Macro, 4.0, 1.0, 5.0, 0.3),
    )
    private val cam = Presets.canonEosR7.name
    private val lens = Presets.canonRf100Macro.name

    private fun cal(setting: Int, step: Double, m: Double = 1.0, ap: Double = 4.0, id: String = "c$setting", lensName: String = lens, sys: String = system.id) =
        StepCalibration(id, sys, cam, lensName, ap, m, setting, step, "mesure test", Reliability.USER_MEASURED)

    @Test fun withoutCalibrationNothingIsInvented() {
        val plan = BracketingPlanner.plan(result, system, emptyList(), cam, lens)
        assertTrue(plan is BracketingPlan.NotCalibrated)
        assertEquals(result.numberOfShots, plan.theoreticalShots)
        assertTrue(plan.reason.contains("Aucune calibration"))
    }

    @Test fun otherEquipmentCalibrationsAreNeverReused() {
        val others = listOf(
            cal(3, 0.17, lensName = "Un autre objectif"),
            cal(3, 0.17, sys = "autre-systeme"),
            cal(3, 0.17, ap = 8.0),
            cal(3, 0.17, m = 2.0),
        )
        assertTrue(BracketingPlanner.plan(result, system, others, cam, lens) is BracketingPlan.NotCalibrated)
    }

    @Test fun picksLargestMeasuredStepNotExceedingRequested() {
        val cals = listOf(cal(1, 0.05), cal(2, 0.10), cal(3, 0.17), cal(4, 0.30))
        val plan = BracketingPlanner.plan(result, system, cals, cam, lens) as BracketingPlan.Calibrated
        assertTrue(result.requestedStepMm > 0.17 && result.requestedStepMm < 0.30)
        assertEquals(3, plan.setting)
        assertTrue(plan.meetsRequestedOverlap)
        val expected = ceil((result.totalCoverageMm - result.usableDofMm) / 0.17 - 1e-9).toInt() + 1
        assertEquals(expected, plan.shots)
        assertTrue(plan.overlap >= result.input.overlap - 1e-9)
        assertEquals(4, plan.matchingCalibrations)
    }

    @Test fun whenAllStepsAreTooLargeItSaysSoAndUsesTheSmallest() {
        val plan = BracketingPlanner.plan(result, system, listOf(cal(5, 0.40), cal(6, 0.60)), cam, lens) as BracketingPlan.Calibrated
        assertEquals(5, plan.setting)
        assertTrue(!plan.meetsRequestedOverlap)
        assertTrue(plan.overlap < result.input.overlap)
    }

    @Test fun magnificationToleranceIsRelative() {
        val c = listOf(cal(3, 0.17, m = 1.0))
        val near = StackCalculator.compute(StackInput(Presets.canonEosR7, Presets.canonRf100Macro, 4.0, 1.05, 5.0, 0.3))
        val far = StackCalculator.compute(StackInput(Presets.canonEosR7, Presets.canonRf100Macro, 4.0, 1.2, 5.0, 0.3))
        assertTrue(BracketingPlanner.plan(near, system, c, cam, lens) is BracketingPlan.Calibrated)
        assertTrue(BracketingPlanner.plan(far, system, c, cam, lens) is BracketingPlan.NotCalibrated)
    }

    @Test fun namesMatchIgnoringCaseAndSpaces() {
        val plan = BracketingPlanner.plan(result, system, listOf(cal(3, 0.17)), " ${cam.uppercase()} ", lens.lowercase())
        assertTrue(plan is BracketingPlan.Calibrated)
    }

    @Test fun settingsOutsideTheSystemRangeAreIgnored() {
        val plan = BracketingPlanner.plan(result, system, listOf(cal(11, 0.17)), cam, lens)
        assertTrue(plan is BracketingPlan.NotCalibrated)
    }

    @Test fun shotsForStepCoversTheZone() {
        for (step in listOf(0.05, 0.1, 0.17, 0.25)) {
            val n = BracketingPlanner.shotsForStep(result, step)
            assertTrue(result.usableDofMm + (n - 1) * step >= result.totalCoverageMm - 1e-9)
            if (n > 2) assertTrue(result.usableDofMm + (n - 2) * step < result.totalCoverageMm + 1e-9)
        }
        val shallow = StackCalculator.compute(StackInput(Presets.canonEosR7, Presets.canonRf100Macro, 8.0, 0.2, 0.5, 0.3))
        assertEquals(1, BracketingPlanner.shotsForStep(shallow, 0.1))
    }

    @Test fun nonComputableSequenceGivesNoPlan() {
        val bad = StackCalculator.compute(StackInput(Presets.canonEosR7, Presets.canonRf100Macro, 32.0, 2.0, 2.0, 0.3))
        assertTrue(BracketingPlanner.plan(bad, system, listOf(cal(3, 0.17)), cam, lens) is BracketingPlan.NotCalibrated)
    }
}
